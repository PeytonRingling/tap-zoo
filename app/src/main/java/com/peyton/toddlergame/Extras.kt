package com.peyton.toddlergame

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import java.io.File
import java.util.UUID
import kotlin.math.*
import kotlin.random.Random

/** Looping background music (which track where: [MusicDirector]). Ducks smoothly under tap sounds ([Ducker]).
 *  Tracks are loaded by resource name, so a missing file is silence, never a crash. Main thread only, except [duck]. */
object BgMusic {
  private var mp: MediaPlayer? = null
  /** Resource name of the current track ("" = none). Read by tests. */
  var currentName = ""; private set
  private var base = 0.25f; private var fadeK = 1f
  /** Music volume (Parent settings), separate from the sound-effects volume in [Audio.volume]. */
  @Volatile var musicGain = 0.8f
  internal val ducker = Ducker()
  private val h by lazy { Handler(Looper.getMainLooper()) }
  private var lastTick = 0L; private var ticking = false
  private val tick = object : Runnable { override fun run() {
    val now = SystemClock.uptimeMillis()
    val more = ducker.step(now, (now - lastTick).toFloat()); lastTick = now; apply()
    if (more) h.postDelayed(this, 16) else ticking = false
  } }

  /** False between onPause and onResume: a track picked then is loaded but not started, so music never plays in the background. */
  @Volatile var foreground = true; private set
  /** True while a parent records a family voice: the music would end up in the recording. */
  @Volatile var held = false; private set
  fun hold(on: Boolean) { if (on == held) return; held = on
    try { if (on) mp?.pause() else if (foreground && currentName.isNotEmpty()) mp?.start() } catch (_: Exception) {} }
  fun has(c: Context, name: String) = name.isNotEmpty() && c.resources.getIdentifier(name, "raw", c.packageName) != 0

  internal fun play(c: Context, pick: MusicPick) {
    ducker.depth = pick.duckDepth
    if (currentName == pick.name && mp != null) { base = pick.level; apply(); try { if (foreground && !held && mp?.isPlaying == false) mp?.start() } catch (_: Exception) {}; return }
    stop(); fadeK = 1f; ducker.reset()
    val id = c.resources.getIdentifier(pick.name, "raw", c.packageName)
    mp = if (id == 0) null else try { MediaPlayer.create(c, id)?.apply { isLooping = true } } catch (_: Exception) { null }
    currentName = pick.name; base = pick.level; apply(); try { if (foreground && !held) mp?.start() } catch (_: Exception) {}
  }
  fun stop() { try { mp?.release() } catch (_: Exception) {}; mp = null; currentName = "" }
  fun pause() { foreground = false; try { mp?.pause() } catch (_: Exception) {} }
  fun resume() { foreground = true; try { if (!held && currentName.isNotEmpty()) mp?.start() } catch (_: Exception) {} }
  /** Whether the player is actually playing (tests). */
  internal fun isPlaying() = try { mp?.isPlaying == true } catch (_: Exception) { false }
  fun setFade(f: Float) { fadeK = f; apply() }
  internal fun fade() = fadeK
  /** Called from any thread whenever a sound effect starts. */
  fun duck() { h.post { ducker.duck(SystemClock.uptimeMillis()); if (!ticking) { ticking = true; lastTick = SystemClock.uptimeMillis(); h.post(tick) } } }
  fun refresh() = apply()
  /** Volume actually sent to the player, for tests. */
  internal fun level() = (base * ducker.k * fadeK * musicGain).coerceIn(0f, 1f)
  private fun apply() { val v = level(); try { mp?.setVolume(v, v) } catch (_: Exception) {} }
}

/** Family photos chosen by a parent via the system Photo Picker; copied into app-private storage, never uploaded. */
object Photos : PhotoShelf("", 20) {
  /** At most this many family photos (v13.9: so every face on the Family board stays at least 90 dp, even folded). */
  const val MAX = 20
}
/** Photos of her own things for "My words" (v14.8), in their own folder: they never float out of balloons or hide in Peekaboo. */
internal object WordPhotos : PhotoShelf("words", 12) { const val LIMIT = 12 }

/** The family's own story (v14.9): four pages at most, in the order they are shown, each with a line a parent reads aloud. */
internal object StoryPhotos : PhotoShelf("story", 4) { const val LIMIT = 4; const val LINE_MS = 10_000; const val WORDS = 60 }

/** One set of photos in the app's private files ([folder] under filesDir, "" = the family). */
open class PhotoShelf internal constructor(private val home: String, private val max: Int) {
  internal open val folder get() = home
  val images = mutableStateListOf<Pair<File, ImageBitmap>>()
  /** Photos on disk that can't be decoded (v13.9): kept so their voice still plays in Family and a parent can delete them. */
  val broken = mutableStateListOf<File>()
  internal fun root(c: Context) = if (folder.isEmpty()) c.filesDir else File(c.filesDir, folder)
  private fun dir(c: Context) = File(root(c), "photos").apply { mkdirs() }
  private var revision = 0
  internal suspend fun loadAsync(c: Context) {
    if (images.isNotEmpty() || broken.isNotEmpty()) return
    val ticket = ++revision
    val batch = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
      FamilyStore(root(c)).cleanOrphans()
      dir(c).listFiles().orEmpty().filter { it.isFile }.sortedBy { it.lastModified() }
        .take(max).map { it to decode(it) }
    }
    if (ticket != revision) return
    for ((file, image) in batch) {
      if (images.any { it.first == file } || file in broken) continue
      if (image == null) broken += file else images += file to image
    }
  }
  fun load(c: Context) {
    if (images.isNotEmpty() || broken.isNotEmpty()) return
    FamilyStore(root(c)).cleanOrphans()
    dir(c).listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() }?.forEach { f -> val img = decode(f); if (img != null) images += f to img else broken += f }
  }
  /** Swaps a photo with the one before it. The order is the files' times, so they all get new ones, a second apart. */
  internal fun earlier(f: File) {
    val i = images.indexOfFirst { it.first == f }; if (i < 1) return
    images.add(i - 1, images.removeAt(i)); keepOrder()
  }
  private fun keepOrder() { val now = System.currentTimeMillis(); images.forEachIndexed { i, (f, _) -> f.setLastModified(now - (images.size - i) * 1000L) } }
  /** Every photo, the ones that can't be shown (null) last. */
  internal fun faces(): List<Pair<File, ImageBitmap?>> = images.map { it.first to it.second } + broken.map { it to null }
  /** Forget what's loaded (tests, or after files changed outside the app). */
  internal fun reset() { revision++; images.clear(); broken.clear() }
  private fun decode(f: File): ImageBitmap? = try { BitmapFactory.decodeFile(f.path)?.asImageBitmap() } catch (_: Exception) { null }
  /** How the camera was held (EXIF). The copy we keep is re-encoded without it, so [upright] must turn the pixels themselves. */
  internal fun orientation(s: java.io.InputStream): Int =
    try { ExifInterface(s).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) } catch (_: Exception) { ExifInterface.ORIENTATION_NORMAL }
  internal fun upright(b: Bitmap, orientation: Int): Bitmap {
    val turn = when (orientation) { ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSPOSE -> 90f
      ExifInterface.ORIENTATION_ROTATE_180 -> 180f
      ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSVERSE -> 270f; else -> 0f }
    val mirror = orientation == ExifInterface.ORIENTATION_FLIP_HORIZONTAL || orientation == ExifInterface.ORIENTATION_TRANSPOSE || orientation == ExifInterface.ORIENTATION_TRANSVERSE
    val upsideDown = orientation == ExifInterface.ORIENTATION_FLIP_VERTICAL
    if (turn == 0f && !mirror && !upsideDown) return b
    val m = android.graphics.Matrix().apply { postRotate(turn); if (mirror) postScale(-1f, 1f); if (upsideDown) postScale(1f, -1f) }
    return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
  }
  fun add(c: Context, uris: List<Uri>) {
    Thread {
      val room = (max - images.size - broken.size).coerceAtLeast(0)
      val added = uris.take(room).mapNotNull { u ->
        try {
          val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          c.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bounds) }
          var s = 1; while (kotlin.math.max(bounds.outWidth, bounds.outHeight) / (s * 2) >= 700) s *= 2
          val bmp = c.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
            ?.let { upright(it, c.contentResolver.openInputStream(u)?.use(::orientation) ?: 0) } ?: return@mapNotNull null
          val f = File(dir(c), UUID.randomUUID().toString() + ".jpg"); f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
          f to bmp.asImageBitmap()
        } catch (_: Exception) { null }
      }
      Handler(Looper.getMainLooper()).post { images += added }
    }.start()
  }
  /** Deletes the photo and its family voice (v13.9). Needs the photos dir's parent. */
  fun remove(f: File): Boolean {
    val root = f.parentFile?.parentFile ?: return false
    if (!FamilyStore(root).removePhoto(f)) return false
    images.removeAll { it.first == f }
    broken.remove(f)
    return true
  }
}

/** Center-cropped photo in a rounded white frame. */
fun DrawScope.drawFramedPhoto(img: ImageBitmap, c: Offset, s: Float, tilt: Float) = rotate(tilt, c) {
  val outer = Rect(c.x - s / 2, c.y - s / 2, c.x + s / 2, c.y + s / 2)
  clayRect(outer, s * 0.1f, Color.White, 0.8f)
  val inner = outer.deflate(s * 0.06f)
  val side = min(img.width, img.height); val src = IntOffset((img.width - side) / 2, (img.height - side) / 2)
  clipPath(tmpPath().apply { addRoundRect(RoundRect(inner, CornerRadius(s * 0.07f))) }) {
    drawImage(img, src, IntSize(side, side), IntOffset(inner.left.toInt(), inner.top.toInt()), IntSize(inner.width.toInt(), inner.height.toInt()))
  }
  drawHeart(Offset(outer.right - s * 0.1f, outer.bottom - s * 0.1f), s * 0.07f, Pal.pink)
}

/** The middle of a photo in a circle. */
internal fun DrawScope.drawRoundPhoto(img: ImageBitmap, c: Offset, r: Float) {
  val side = min(img.width, img.height); val src = IntOffset((img.width - side) / 2, (img.height - side) / 2)
  clipPath(tmpPath().apply { addOval(Rect(c, r)) }) { drawImage(img, src, IntSize(side, side), IntOffset((c.x - r).toInt(), (c.y - r).toInt()), IntSize(ceil(r * 2).toInt().coerceAtLeast(1), ceil(r * 2).toInt().coerceAtLeast(1))) }
}

/** When the animal parade is earned: every [every]th real finger-down, but never sooner than [cooldown] s after the last one
 *  started. Pure (time is passed in) so it's unit-tested. */
internal class ParadeGate(val every: Int = 45, val cooldown: Double = 120.0) {
  var taps = 0; private set
  private var lastStart = Double.NEGATIVE_INFINITY
  /** One finger touching down at [now] s. True = start a parade now. */
  fun tap(now: Double): Boolean {
    taps++
    if (taps < every || now - lastStart < cooldown) return false
    taps = 0; lastStart = now; return true
  }
}

/** Reward: after lots of taps an animal parade marches across. Counted from finger-downs in [multiTouch] only, not from haptics
 *  or sounds: those fire on every rub, drag step and auto-launch, which made the parade run almost nonstop in Wash and Fireworks. */
object Parade {
  internal var gate = ParadeGate(); var pending by mutableStateOf(false)
  internal var clock: () -> Double = { System.nanoTime() / 1e9 }
  fun onFingerDown() { if (gate.tap(clock())) pending = true }
}

@Composable
fun ParadeOverlay() {
  var start by remember { mutableFloatStateOf(-100f) }
  val parts = remember { Particles(300) }
  val time = rememberTicker { dt, t -> parts.step(dt); if (Parade.pending) { Parade.pending = false; start = t; Audio.play(Sfx.march, 0.6f) } }
  // on for the 8 s of a parade only: read outside the drawing, the clock would recompose this over every game, every frame
  val on by remember { derivedStateOf { time.value - start in 0f..8f } }
  if (!on) return
  Canvas(Modifier.fillMaxSize()) {
    val p = time.value - start
    val mm = min(size.width, size.height); val r = mm * 0.075f; val base = size.height - r * 1.6f
    val crits = Critter.entries
    val lead = -r * 2 + (size.width + crits.size * r * 2.6f + r * 4) * (p / 8f)
    crits.forEachIndexed { i, k ->
      val x = lead - i * r * 2.6f; if (x < -r * 2 || x > size.width + r * 2) return@forEachIndexed
      val hop = -abs(sin(p * 7f + i)) * r * 0.5f; val c = Offset(x, base + hop)
      softShadow(Rect(x - r * 0.7f, base + r * 0.95f, x + r * 0.7f, base + r * 1.15f), r * 0.2f, r * 0.12f)
      drawLine(Color(0xFF9A93B8), c + Offset(r * 0.6f, 0f), c + Offset(r * 0.8f, -r * 1.8f), r * 0.06f)
      drawPath(tmpPath().apply { moveTo(c.x + r * 0.8f, c.y - r * 1.8f); lineTo(c.x + r * 1.5f, c.y - r * 1.6f); lineTo(c.x + r * 0.8f, c.y - r * 1.35f); close() }, Pal.vivid[i % 9])
      rotate(sin(p * 7f + i) * 8f, c) { drawCritter(k, c, r, Offset(1f, 0f), 0f, if (sin(p * 3f + i) > 0.5f) 0.6f else 0f) }
    }
    if (Random.nextFloat() < 0.3f) parts.burst(lead, base - r, 2, Pal.vivid, kind = 4, speed = 400f, size = r * 0.12f, up = 300f, decay = 0.6f)
    parts.draw(this)
  }
}

