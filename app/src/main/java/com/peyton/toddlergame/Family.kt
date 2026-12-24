package com.peyton.toddlergame

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.*

/** Family voices (v13.9, FamilyTest): each family photo can have one short recording made by a parent with the mic. Everything is
 *  app-private (filesDir/photos, filesDir/voices) and nothing leaves the phone. A voice is named after its photo, so deleting the
 *  photo deletes the voice and a voice without a photo is cleaned up. */
internal class FamilyStore(private val root: File, private val replaceVoice: (File, File) -> Unit = { from, to ->
  // Both files live in voices/. If atomic replacement isn't supported, keep the original.
  java.nio.file.Files.move(from.toPath(), to.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE,
    java.nio.file.StandardCopyOption.REPLACE_EXISTING)
}) {
  companion object {
    const val MAX_MS = 4000
    /** Anything smaller than this is a failed or empty recording (an AAC header alone is ~1 KB). */
    const val MIN_BYTES = 1500L
  }
  val photos = File(root, "photos"); val voices = File(root, "voices")
  /** The same photos' second voice: the word in her other language (My words). Goes with the photo, like the first. */
  val second: FamilyStore by lazy { FamilyStore(File(root, "second"), replaceVoice) }
  fun voiceFor(photo: File) = File(voices, photo.nameWithoutExtension + ".m4a")
  fun tmpFor(photo: File) = File(voices, photo.nameWithoutExtension + ".tmp")
  fun hasVoice(photo: File) = voiceFor(photo).let { it.isFile && it.length() >= MIN_BYTES }
  /** A finished recording replaces the old voice only if it's real; a too-short or empty one is dropped and the old voice kept. */
  fun commit(photo: File): TakeResult {
    val tmp = tmpFor(photo)
    if (!tmp.isFile) return TakeResult.STORAGE
    if (tmp.length() < MIN_BYTES) { tmp.delete(); return TakeResult.SHORT }
    return try {
      replaceVoice(tmp, voiceFor(photo))
      TakeResult.SAVED
    } catch (_: java.io.IOException) {
      tmp.delete()
      TakeResult.STORAGE
    }
  }
  fun discard(photo: File) { tmpFor(photo).delete() }
  fun deleteVoice(photo: File) { voiceFor(photo).delete(); tmpFor(photo).delete() }
  fun removePhoto(photo: File): Boolean {
    if (!photo.delete()) return false
    deleteVoice(photo); second.deleteVoice(photo)
    return true
  }
  /** Deletes leftover recordings (a crash mid-recording) and voices whose photo is gone. Returns how many files went. */
  fun cleanOrphans(): Int {
    val entries = photos.listFiles() ?: return 0
    val names = entries.map { it.nameWithoutExtension }.toSet()
    return listOf(voices, second.voices).sumOf { d -> d.listFiles()?.count { f -> (f.extension == "tmp" || f.nameWithoutExtension !in names) && f.delete() } ?: 0 }
  }
}

/** What Parent settings shows for the mic. Pure, so every path is tested: never asked → ask; denied once → explain and ask again;
 *  denied for good (the system won't show the dialog any more) → explain and offer the app's settings page. */
internal enum class Mic { GRANTED, ASK, ASK_AGAIN, BLOCKED;
  companion object {
    fun state(granted: Boolean, askedBefore: Boolean, showRationale: Boolean) = when {
      granted -> GRANTED; !askedBefore -> ASK; showRationale -> ASK_AGAIN; else -> BLOCKED
    }
  }
  /** Parent-facing hint, or null when nothing needs saying. */
  val hint: String? get() = when (this) {
    GRANTED, ASK -> null
    ASK_AGAIN -> "Tap Record again and allow the microphone to record family voices. Photos work without it."
    BLOCKED -> "The microphone is off for Tap Zoo. Turn it on in the phone's Settings › Apps › Tap Zoo › Permissions to record voices. Photos still work."
  }
}

/** The soundboard: one big framed face per family photo; a tap plays that person's voice. A face with no voice (or one that can't be
 *  played) gives a gentle chime and a bounce instead, so a tap always answers. [play] returns how long the voice lasts in seconds,
 *  or null if it couldn't play. Sound effects only through [SoundSink]. */
internal class FamilyBoard(private val sink: SoundSink = GameSound, private val play: (Int) -> Float?) {
  companion object { const val CHIME_GAIN = 0.3f; const val BOUNCE_SECS = 0.6f; const val MAX_FACES = Photos.MAX }
  var t = 0f; private set
  var count = 0; private set
  var rects: List<Rect> = emptyList(); private set
  private var w = 0f; private var h = 0f
  val bounceAt = HashMap<Int, Float>(); val talkUntil = HashMap<Int, Float>()
  var speaking = -1; private set

  private var corner = 0f
  /** [corner]: the home button's size in px and [least] the smallest a face may get to make room for it. */
  fun setup(n: Int, width: Float, height: Float, corner: Float = 0f, least: Float = 0f) {
    if (n == count && width == w && height == h && corner == this.corner) return
    if (n != count) { bounceAt.clear(); talkUntil.clear() }
    count = n.coerceIn(0, MAX_FACES); w = width; h = height; this.corner = corner
    // tidy rows look calmer for a few faces; with many, the biggest faces win
    rects = if (count == 0 || !(w > 0f && h > 0f)) emptyList() else Layout.clearOfHome(w, h, corner, least) { aw, ah ->
      Layout.grid(count, aw, ah, min(w, h) * 0.05f, square = true, tidy = count <= 9) }
    if (speaking >= count) speaking = -1
  }
  fun step(dt: Float) { if (dt.isFinite() && dt > 0f) t += min(dt, 0.1f); if (speaking >= 0 && t >= (talkUntil[speaking] ?: 0f)) speaking = -1 }
  fun hit(p: Offset) = rects.indexOfFirst { it.contains(p) }
  fun tap(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    val i = hit(p); if (i < 0) return
    bounceAt[i] = t
    if (speaking >= 0) talkUntil[speaking] = t
    val secs = runCatching { play(i) }.getOrNull()
    if (secs != null && secs > 0f) { speaking = i; talkUntil[i] = t + secs.coerceAtMost(FamilyStore.MAX_MS / 1000f + 0.5f) }
    else { speaking = -1; sink.play(Sfx.chime, CHIME_GAIN); sink.haptic(false) }
  }
}

/** One MediaPlayer for family voices: a new tap stops the last voice. Returns the length in seconds, or null if the file is missing
 *  or can't be played (the board then chimes). */
internal object VoicePlayer {
  private var mp: MediaPlayer? = null
  /** [gain] softens it further (bedtime). */
  fun play(f: File, gain: Float = 1f): Float? {
    stop()
    if (!f.isFile) return null
    return try {
      val p = MediaPlayer(); mp = p; p.setDataSource(f.path); p.prepare()
      val v = (Audio.volume * gain).coerceIn(0f, 1f); p.setVolume(v, v)
      p.setOnCompletionListener { it.release(); if (mp === it) mp = null }
      p.start()
      (p.duration / 1000f).takeIf { it > 0f } ?: 1f
    } catch (_: Exception) { stop(); null }
  }
  fun stop() { mp?.let { runCatching { it.stop() }; runCatching { it.release() } }; mp = null }
}

internal enum class TakeResult(val message: String?) {
  SAVED(null), REVIEW(null),
  SHORT("That was too short. Tap Record, say the name, then tap Stop."),
  STORAGE("Couldn't save the recording. Check available storage and try again."),
  FAILED("Recording stopped unexpectedly. Please try again.")
}

internal fun <T : Any> finishIfCurrent(source: T, active: T?, finish: () -> Unit) {
  if (source === active) finish()
}

/** Records one voice (AAC in .m4a, mono, at most [FamilyStore.MAX_MS] unless it is a story line or a lullaby) to the photo's temp file; [stop] keeps it only if it's real. */
internal class VoiceRecorder(private val c: Context, private val store: FamilyStore) {
  private var rec: MediaRecorder? = null; private var photo: File? = null
  val recording get() = rec != null
  var storageError = false; private set
  /** False if the mic couldn't start (busy, no mic); nothing is left behind. [onAutoStop] runs when the time limit stops it. */
  fun start(p: File, maxMs: Int = FamilyStore.MAX_MS, onAutoStop: (TakeResult) -> Unit): Boolean {
    stopQuietly()
    val tmp = store.tmpFor(p)
    storageError = try {
      store.voices.mkdirs()
      tmp.delete()
      !tmp.createNewFile()
    } catch (_: java.io.IOException) { true }
    if (storageError) return false
    return try {
      val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(c) else @Suppress("DEPRECATION") MediaRecorder()
      rec = r; photo = p
      r.setAudioSource(MediaRecorder.AudioSource.MIC); r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
      r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC); r.setAudioChannels(1); r.setAudioSamplingRate(44100); r.setAudioEncodingBitRate(64000)
      r.setMaxDuration(maxMs); r.setOutputFile(tmp.path)
      r.setOnInfoListener { _, what, _ ->
        if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
          Handler(Looper.getMainLooper()).post { finishIfCurrent(r, rec) { onAutoStop(stop()) } }
        }
      }
      r.prepare(); r.start(); true
    } catch (e: Exception) { storageError = e is java.io.IOException; stopQuietly(); store.discard(p); false }
  }
  fun stop(): TakeResult {
    val r = rec ?: return TakeResult.FAILED
    val p = photo ?: return TakeResult.FAILED
    rec = null; photo = null
    val ok = try { r.stop(); true } catch (_: Exception) { false } finally { runCatching { r.release() } }
    if (ok && store.tmpFor(p).length() >= FamilyStore.MIN_BYTES) return TakeResult.REVIEW
    if (ok) return store.commit(p)
    store.discard(p)
    return TakeResult.FAILED
  }
  fun stopQuietly() { rec?.let { runCatching { it.stop() }; runCatching { it.release() } }; photo?.let { store.discard(it) }; rec = null; photo = null }
}

/** Faces for the board and settings: every decodable photo, plus photos that exist but can't be decoded (shown as a friendly
 *  placeholder face so their voice still plays and a parent can delete them). */
internal fun familyFaces(): List<Pair<File, ImageBitmap?>> = Photos.faces()

@Composable
fun FamilyScreen() {
  val ctx = LocalContext.current
  val store = remember { FamilyStore(ctx.filesDir) }
  val faces = familyFaces(); val current = rememberUpdatedState(faces)
  val board = remember { FamilyBoard { i -> current.value.getOrNull(i)?.let { (f, _) -> if (store.hasVoice(f)) VoicePlayer.play(store.voiceFor(f)) else null } } }
  DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }
  FamilyScreenFor(board, faces)
}

// Dropping below RESUMED cancels a scheduled prompt. Resume with a fresh delay.
internal suspend fun Lifecycle.familyPrompt(delayMs: Long, hintMs: Long, ask: () -> Unit, hint: () -> Unit) {
  repeatOnLifecycle(Lifecycle.State.RESUMED) {
    kotlinx.coroutines.delay(delayMs)
    ask()
    kotlinx.coroutines.delay(hintMs)
    hint()
  }
}

internal suspend fun Lifecycle.undoCountdown(onTick: (Int) -> Unit, remove: () -> Unit) {
  var remaining = 10
  repeatOnLifecycle(Lifecycle.State.RESUMED) {
    while (remaining > 0) {
      kotlinx.coroutines.delay(1000)
      onTick(--remaining)
      if (remaining == 0) remove()
    }
  }
}

@Composable
internal fun FamilyScreenFor(board: FamilyBoard, faces: List<Pair<File, ImageBitmap?>>) {
  var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
  val time = rememberTicker { dt, _ -> board.step(dt) }
  val guide = remember { Guide() }
  val folder = LocalContext.current.filesDir
  val voices = remember { FamilyStore(folder) }
  val voiced = remember(faces) { faces.indices.filter { voices.hasVoice(faces[it].first) } }
  var asked by remember { mutableIntStateOf(-1) }
  var turn by remember { mutableIntStateOf(0) }
  var hint by remember { mutableStateOf(false) }
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(lifecycle, turn, faces, PlayOptions.adaptive) {
    asked = -1; hint = false
    if (PlayOptions.adaptive && voiced.size >= 2) {
      lifecycle.familyPrompt(if (turn == 0) 800L else 4500L, 1200L + guide.level * 800L, {
        hint = false
        asked = voiced[turn % voiced.size]
        VoicePlayer.play(voices.voiceFor(faces[asked].first))
      }, { hint = true })
    }
  }
  val density = androidx.compose.ui.platform.LocalDensity.current.density
  board.setup(faces.size, size.width.toFloat(), size.height.toFloat(), Layout.HOME_DP * density, 90f * density)
  Box(Modifier.fillMaxSize()) {
    Canvas(Modifier.fillMaxSize().onSizeChanged { size = it }.multiTouch(Unit, onDown = { _, p ->
      val hit = board.hit(p)
      board.tap(p)
      if (asked >= 0 && hit >= 0) {
        guide.hit(hit == asked)
        if (hit == asked) { Finds.award?.invoke("family"); asked = -1; turn++ } else hint = true
      }
    })) {
      val t = time.value; val mm = min(this.size.width, this.size.height)
      modeBackdrop(Color(0xFFFFEEF4), Color(0xFFEAF6FF), t)
      for (i in 0 until 7) drawHeart(Offset(this.size.width * ((i * 37 % 100) / 100f), this.size.height * (((i * 53 + (t * 2).toInt()) % 100) / 100f)), mm * 0.03f, Pal.pink.copy(alpha = 0.12f))
      if (faces.isEmpty()) { drawHeart(Offset(this.size.width / 2, this.size.height * 0.36f), mm * 0.22f * (1 + 0.04f * sin(t * 2f)), Pal.pink.copy(alpha = 0.8f)); return@Canvas }
      board.rects.forEachIndexed { i, r ->
        val (_, img) = faces.getOrNull(i) ?: return@forEachIndexed
        val b = board.bounceAt[i]?.let { t - it }?.takeIf { it in 0f..FamilyBoard.BOUNCE_SECS }?.let { 1f + 0.08f * sin(it / FamilyBoard.BOUNCE_SECS * PI.toFloat()) } ?: 1f
        if (i == asked && hint) drawCircle(Pal.sun, r.width * 0.54f, r.center)
        val talking = board.speaking == i
        scale(b, b, r.center) {
          if (talking) drawCircle(softRadial(listOf(Pal.sun.copy(alpha = 0.55f), Color.Transparent), r.center, r.width * 0.62f), r.width * 0.62f, r.center)
          if (img != null) drawFramedPhoto(img, r.center, r.width * 0.92f, ((i % 3) - 1) * 2.5f) else drawPlaceholderFace(r.center, r.width * 0.92f)
          if (talking) for (k in 0 until 3) { val a = (t * 1.5f + k / 3f) % 1f
            drawArc(Pal.coral.copy(alpha = (1 - a) * 0.8f), -40f, 80f, false, Offset(r.right - r.width * 0.25f + a * r.width * 0.12f, r.top + r.height * 0.1f), androidx.compose.ui.geometry.Size(r.width * 0.12f, r.width * 0.2f), style = Stroke(mm * 0.008f)) }
        }
      }
    }
    faces.forEachIndexed { i, pair ->
      val r = board.rects.getOrNull(i)
      val name = faceName(pair.first)
      if (r != null && name.isNotBlank()) FaceCaption(r, name)
    }
    if (faces.isEmpty()) BasicText("Add family photos and record their voices in Parent settings (the gear on the menu).",
      style = TextStyle(fontSize = 22.sp, color = Color(0xFF5A4A6A), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
      modifier = Modifier.align(Alignment.Center).padding(top = 220.dp).widthIn(max = 420.dp).padding(24.dp).testTag("family_empty"))
  }
}

/** A friendly face for a photo that can't be shown (deleted outside the app or unreadable). */
internal fun DrawScope.drawPlaceholderFace(c: Offset, s: Float) {
  clayRect(Rect(c.x - s / 2, c.y - s / 2, c.x + s / 2, c.y + s / 2), s * 0.1f, Color.White, 0.8f)
  drawCircle(Color(0xFFFFD9B8), s * 0.3f, c)
  for (dx in listOf(-0.1f, 0.1f)) drawCircle(Pal.ink, s * 0.03f, c + Offset(dx * s, -s * 0.05f))
  drawArc(Pal.ink, 20f, 140f, false, c + Offset(-s * 0.12f, -s * 0.02f), androidx.compose.ui.geometry.Size(s * 0.24f, s * 0.16f), style = Stroke(s * 0.025f))
  drawHeart(Offset(c.x + s * 0.4f, c.y + s * 0.4f), s * 0.07f, Pal.pink)
}

/** One recording at a time for all of Parent settings (family voices, "My words", goodnight and goodbye): asks for the mic only when Record
 *  is tapped, holds the music, and lets the parent listen before saving. A take belongs to a [FamilyStore] and the file it is named after. */
internal class Recording(private val ctx: Context, private val ask: () -> Unit) {
  data class Take(val store: FamilyStore, val file: File, val maxMs: Int = FamilyStore.MAX_MS)
  /** Being recorded now / waiting to be kept or dropped. */
  var now by mutableStateOf<Take?>(null); private set
  var review by mutableStateOf<Take?>(null); private set
  var note by mutableStateOf<String?>(null); private set
  /** The store the last note is about, so it shows in the right section. */
  var about by mutableStateOf<FamilyStore?>(null); private set
  var blocked by mutableStateOf(false); private set
  /** Goes up whenever a voice may have changed. */
  var version by mutableIntStateOf(0); private set
  private var pending: Take? = null; private var recorder: VoiceRecorder? = null
  val idle get() = now == null && review == null
  fun isNow(store: FamilyStore, f: File) = now?.let { it.store === store && it.file == f } == true

  private val permission = android.Manifest.permission.RECORD_AUDIO
  private fun granted() = androidx.core.content.ContextCompat.checkSelfPermission(ctx, permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
  private fun rationale() = (ctx as? android.app.Activity)?.shouldShowRequestPermissionRationale(permission) ?: false

  fun toggle(store: FamilyStore, f: File, maxMs: Int = FamilyStore.MAX_MS) {
    if (review != null) return
    if (isNow(store, f)) { recorder?.let { finished(it.stop()) }; return }
    if (now != null) { recorder?.stopQuietly(); end() }
    val take = Take(store, f, maxMs); about = store
    when (val m = Mic.state(granted(), Prefs.micAsked, rationale())) {
      Mic.GRANTED -> start(take)
      Mic.ASK, Mic.ASK_AGAIN -> { Prefs.micAsked = true; pending = take; ask() }
      Mic.BLOCKED -> { note = m.hint; blocked = true }
    }
  }
  fun answered(ok: Boolean) {
    val take = pending; pending = null
    if (ok && take != null) start(take) else { val m = Mic.state(false, true, rationale()); note = m.hint; blocked = m == Mic.BLOCKED }
  }
  private fun start(take: Take) {
    VoicePlayer.stop(); BgMusic.hold(true)   // or the menu music is in the recording for good
    val r = VoiceRecorder(ctx, take.store); recorder = r
    if (r.start(take.file, take.maxMs) { finished(it) }) { now = take; note = null; blocked = false }
    else { BgMusic.hold(false); note = if (r.storageError) TakeResult.STORAGE.message else "Couldn't start the microphone (another app may be using it). Try again in a moment." }
  }
  private fun end() { if (now != null) BgMusic.hold(false); now = null }
  private fun finished(result: TakeResult) { if (result == TakeResult.REVIEW) review = now; end(); version++; note = result.message }
  fun listen() { review?.let { VoicePlayer.play(it.store.tmpFor(it.file)) } }
  fun keep() { val t = review ?: return; VoicePlayer.stop(); review = null; version++; note = t.store.commit(t.file).message }
  fun drop() { val t = review ?: return; VoicePlayer.stop(); t.store.discard(t.file); review = null }
  fun delete(store: FamilyStore, f: File) { if (!idle) return; VoicePlayer.stop(); store.deleteVoice(f); version++ }
  /** Leaving settings: nothing half-recorded stays behind. */
  fun close() { recorder?.stopQuietly(); end(); VoicePlayer.stop(); drop() }
}

@Composable
internal fun rememberRecording(): Recording {
  val ctx = LocalContext.current
  var answer by remember { mutableStateOf<(Boolean) -> Unit>({}) }
  val askMic = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { answer(it) }
  val rec = remember { Recording(ctx) { askMic.launch(android.Manifest.permission.RECORD_AUDIO) } }
  SideEffect { answer = rec::answered }
  DisposableEffect(rec) { onDispose { rec.close() } }
  rec.review?.let {
    FamilyDialog("Listen before saving", { rec.drop() }, "Discard") {
      Chip("Preview") { rec.listen() }
      Chip("Save recording", true) { rec.keep() }
    }
  }
  return rec
}

internal val SMALL = TextStyle(fontSize = 14.sp, color = Color(0xFF666677))

/** Record / Redo / Stop, and Play once there is a voice. */
@Composable
internal fun RecordButtons(rec: Recording, store: FamilyStore, f: File, tag: String, enabled: Boolean = true, maxMs: Int = FamilyStore.MAX_MS, mark: String = "") {
  val has = remember(f, rec.version) { store.hasVoice(f) }; val on = rec.isNow(store, f)
  Pill(if (on) "■ Stop" else (if (has) "● Redo" else "● Record") + mark, if (on) Color(0xFFFF5D5D) else Color(0xFFFFE3E3), if (on) Color.White else Color(0xFFD03030), Modifier.testTag(tag)) { if (enabled) rec.toggle(store, f, maxMs) }
  if (has && !on) Pill("▶ Play", Color(0xFFE3F6E8), Color(0xFF2E8B57)) { if (rec.idle) VoicePlayer.play(store.voiceFor(f)) }
}

/** A small round button in Parent settings. */
@Composable
internal fun Pill(text: String, back: Color, ink: Color, modifier: Modifier = Modifier, click: () -> Unit) {
  Box(modifier.background(back, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).clickable(onClick = click).padding(horizontal = 10.dp, vertical = 6.dp)) {
    BasicText(text, style = SMALL.copy(color = ink, fontWeight = FontWeight.Bold)) }
}

/** What the mic or the storage has to say, in the section it belongs to. */
@Composable
internal fun RecordingNote(rec: Recording, store: FamilyStore, say: String) {
  val ctx = LocalContext.current
  if (rec.now?.store === store) rec.now?.let { BasicText("Recording… $say (up to ${if (it.maxMs < 60_000) "${it.maxMs / 1000} seconds" else "${it.maxMs / 60_000} minutes"}), then tap Stop.", style = SMALL) }
  if (rec.about !== store) return
  rec.note?.let { BasicText(it, style = SMALL.copy(color = Color(0xFFB04040)), modifier = Modifier.testTag("family_note")) }
  if (rec.blocked) Box(Modifier.background(Color(0xFFE4E2F2), androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).clickable {
      runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", ctx.packageName, null))) } }
    .padding(horizontal = 14.dp, vertical = 8.dp)) { BasicText("Open app settings", style = SMALL.copy(color = Color(0xFF333344), fontWeight = FontWeight.Bold)) }
}

/** Parent settings › Family: add photos (system photo picker, no storage permission), record one short voice per photo, play it
 *  back, delete. The mic is asked for only when Record is tapped; a denial leaves photos working and explains how to allow it. */
@Composable
internal fun FamilySettings(label: TextStyle, rec: Recording, onAdd: () -> Unit) {
  BasicText("Family photos and voices stay on this phone unless you export a backup. Tap a face in Family to hear its voice; photos also float out of balloons.", style = label)
  ShelfSettings(Photos, Photos.MAX, "family", "Name", "say the name", label, rec, onAdd = onAdd)
}

/** Photos with a name and a voice each: the family, or her own things ([WordPhotos]). */
@Composable
internal fun ShelfSettings(shelf: PhotoShelf, max: Int, tag: String, hint: String, say: String, label: TextStyle, rec: Recording,
                           second: Boolean = false, ordered: Boolean = false, maxMs: Int = FamilyStore.MAX_MS, nameMax: Int = 24, onAdd: () -> Unit) {
  val ctx = LocalContext.current
  val store = remember(shelf) { FamilyStore(shelf.root(ctx)) }
  var confirm by remember { mutableStateOf<File?>(null) }
  var undo by remember { mutableStateOf<File?>(null) }
  var trouble by remember { mutableStateOf(false) }
  androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top,
    modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState())) {
    if (shelf.faces().size < max) Box(Modifier.size(72.dp).background(Color(0xFFE4F1FF), androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).clickable { onAdd() }.testTag("${tag}_add"), contentAlignment = Alignment.Center) {
      BasicText("+ Add", style = label.copy(color = Color(0xFF4D7CFE))) }
    shelf.faces().filter { it.first != undo }.take(max).forEach { (f, img) ->
      androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(72.dp)) {
          Canvas(Modifier.fillMaxSize()) { if (img != null) drawFramedPhoto(img, center, size.minDimension * 0.95f, 0f) else drawPlaceholderFace(center, size.minDimension * 0.95f) }
          Box(Modifier.align(Alignment.TopEnd).size(26.dp).background(Color(0xFFFF5D5D), androidx.compose.foundation.shape.RoundedCornerShape(13.dp))
            .clickable { if (rec.idle && undo == null) confirm = f }, contentAlignment = Alignment.Center) {
            BasicText("✕", style = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)) }
        }
        FamilyName(f, hint, nameMax)
        RecordButtons(rec, store, f, tag + "_record", enabled = undo == null, maxMs = maxMs)
        if (second) RecordButtons(rec, store.second, f, tag + "_second", enabled = undo == null, mark = " 2nd")
        if (ordered && f != shelf.images.firstOrNull()?.first && img != null) Pill("◀ Earlier", Color(0xFFE4E2F2), Color(0xFF333344), Modifier.testTag(tag + "_earlier")) { if (rec.idle && undo == null) shelf.earlier(f) }
      }
    }
  }
  confirm?.let { file ->
    FamilyDialog("Remove this photo and its voice?", { confirm = null }) {
      Chip("Remove") { VoicePlayer.stop(); confirm = null; trouble = false; undo = file }
    }
  }
  undo?.let { file ->
    var remaining by remember(file) { mutableIntStateOf(10) }
    Chip("Undo removal ($remaining s)", true) { undo = null }
    BasicText("Leaving settings during the countdown cancels removal.")
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(file, lifecycle) {
      lifecycle.undoCountdown({ remaining = it }) {
        if (undo == file) {
          if (shelf.remove(file)) Prefs.sp?.edit()?.remove(nameKey(file))?.apply() else trouble = true
          undo = null
        }
      }
    }
  }
  if (trouble) BasicText("Couldn’t delete this photo. Please try again.", style = SMALL.copy(color = Color(0xFFB04040)))
  RecordingNote(rec, store, say)
  if (second) RecordingNote(rec, store.second, "$say in the other language")
}
