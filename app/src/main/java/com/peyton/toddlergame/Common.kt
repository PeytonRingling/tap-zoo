package com.peyton.toddlergame

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.*
import kotlin.random.Random

val RAINBOW = listOf(0xFFFF6B6B, 0xFFFF9F43, 0xFFFFD43B, 0xFF94D82D, 0xFF38D9A9, 0xFF4CC9F0, 0xFF5B7CFA, 0xFF9B5DE5).map { Color(it) }

/** Every screen a child can be in. [tile] = shown on the menu. Bedtime is a tile again since v13.9 (it winds down by itself), and a
 *  parent can still start it from Parent settings. */
enum class Mode(val tile: Boolean = true) {
  // Default menu order (also the tie-break for Favorites first): the two she plays most, then the rest.
  BALLOONS, ANIMALS, BUBBLES, PAINT, AQUARIUM, DRUMS, PEEKABOO, FIREWORKS, FEED, WASH, POND, BALLPIT, FLAP, PIANO, BLOCKS, WHERE, FAMILY, BEDTIME, TRAIN, ZOO, HIDE, SHADOW, SORT,
  WORDS, TOGETHER, COUNT, DRESS, BARN, NOSE,
  // v15
  PHONE, PUZZLE, CARE, PARROT, TEA,
  // v16
  MEMORY, FACES, PLANTS, POST, BAND, WORDBOOK,
  /** v14 sticker book: not a tile; opened from the world's book or the tile menu's book button. */
  BOOK(tile = false),
  /** v15 birthday cake: only there on a family birthday ([Birthdays]). */
  CAKE(tile = false);
  companion object { val TILES = entries.filter { it.tile } }
}

object Prefs {
  /** What is saved, as the child who is playing sees it ([Kids]). */
  internal var sp: android.content.SharedPreferences? = null
    private set
  /** The same store without anyone's glasses on: the first child's and the family's names. */
  internal var base: android.content.SharedPreferences? = null
    private set
  internal fun view() { sp = of(Kids.now) }
  internal fun of(child: Int) = base?.let { if (child == 1) ChildPrefs(it) else it }
  /** Counts restored backups: screens that remember a setting read it again when this changes. */
  internal var loaded by androidx.compose.runtime.mutableIntStateOf(0)
    private set
  /** After [Progress.restore]: everything saved applies at once. */
  internal fun reload() { Kids.load(); view(); PlayOptions.load(); Birthdays.load(); Fx.haptics = haptics; PlayOptions.applyVolume(); loaded++ }
  fun init(c: Context) {
    base = c.getSharedPreferences("toddler", Context.MODE_PRIVATE)
    Kids.load(); view()
    PlayOptions.load(); Birthdays.load()
    // Music volume used to be the single volume: pin it once so changing sound effects later doesn't move the music.
    sp?.let { p -> if (!p.contains("mvol")) p.edit().putInt("mvol", volume).apply() }
  }
  var volume: Int get() = sp?.getInt("vol", 4) ?: 4; set(v) { sp?.edit()?.putInt("vol", v)?.apply() }
  var haptics: Boolean get() = sp?.getBoolean("hap", true) ?: true; set(v) { sp?.edit()?.putBoolean("hap", v)?.apply() }
  /** Menu tiles a parent left on. Names saved by older versions (Garden, Music pads, Night sky, Bedtime) are dropped; if nothing
   *  is left, every tile shows, so the menu is never empty. */
  var enabled: Set<Mode>
    get() = enabledFrom(sp?.getStringSet("modes", null), sp?.getStringSet("modeknown", null))
    set(v) { sp?.edit()?.putStringSet("modes", v.map { it.name }.toSet())?.putStringSet("modeknown", Mode.TILES.map { it.name }.toSet())?.apply() }
  /** Where music plays. First read migrates the old `mmus`/`bmus` switches (see [MusicDirector.migrate]); they're no longer written. */
  var musicSlots: Set<MusicSlot>
    get() { val p = sp ?: return MusicSlot.entries.toSet()
      return MusicDirector.migrate(p.getStringSet("musslots", null),
        if (p.contains("mmus")) p.getBoolean("mmus", true) else null, if (p.contains("bmus")) p.getBoolean("bmus", true) else null,
        p.getStringSet("musknown", null)) }
    set(v) { sp?.edit()?.putStringSet("musslots", v.map { it.name }.toSet())?.putStringSet("musknown", MusicSlot.entries.map { it.name }.toSet())?.apply() }
  /** Music volume 0..5. Until a parent sets it, it follows the old single volume so loudness doesn't change on update. */
  var musicVolume: Int get() = sp?.getInt("mvol", volume) ?: volume; set(v) { sp?.edit()?.putInt("mvol", v)?.apply() }
  var bedtimeMinutes: Int get() = sp?.getInt("bedmin", 15) ?: 15; set(v) { sp?.edit()?.putInt("bedmin", v)?.apply() }
  /** v14 stars and stickers, kept on the device. Bad saved values can only mean less, never a crash (StarsTest). */
  fun starBank() = StarBank(sp?.getInt("stars", 0) ?: 0, sp?.getFloat("starsecs", 0f) ?: 0f, sp?.getLong("starday", 0L) ?: 0L, sp?.getInt("startoday", 0) ?: 0)
  fun saveStars(b: StarBank, discovery: String? = null) {
    val edit = sp?.edit() ?: return
    if (discovery != null) edit.putBoolean("found.$discovery", true)
    edit.putInt("stars", b.stars).putFloat("starsecs", b.secs)
      .putLong("starday", b.day).putInt("startoday", b.today).apply()
  }
  var stickersSeen: Int get() = sp?.getInt("stkseen", 0) ?: 0; set(v) { sp?.edit()?.putInt("stkseen", v)?.apply() }
  /** Home screen (v14): the play world (default) or the classic tile menu, chosen in Parent settings. */
  var homeMap: Boolean get() = sp?.getBoolean("homemap", true) ?: true; set(v) { sp?.edit()?.putBoolean("homemap", v)?.apply() }
  /** Whether Parent settings has asked for the microphone before (v13.9 family voices); tells "denied for good" from "never asked". */
  var micAsked: Boolean get() = sp?.getBoolean("micasked", false) ?: false; set(v) { sp?.edit()?.putBoolean("micasked", v)?.apply() }
  var kidLock: Boolean get() = sp?.getBoolean("klock", true) ?: true; set(v) { sp?.edit()?.putBoolean("klock", v)?.apply() }
  /** Balloons: a gentle stream keeps 5-7 on screen (default) vs classic "only what you make, they stay until popped". */
  /** Ball pit: gravity follows the phone's tilt (default) vs always straight down. */
  var ballTilt: Boolean get() = sp?.getBoolean("btilt", true) ?: true; set(v) { sp?.edit()?.putBoolean("btilt", v)?.apply() }
  var balloonStream: Boolean get() = sp?.getBoolean("bstream", true) ?: true; set(v) { sp?.edit()?.putBoolean("bstream", v)?.apply() }
  /** Seconds played per game and day, for the parent summary ([PlayLog]). */
  internal var playLog: PlayLog get() = playLogOf(Kids.now); set(v) = savePlayLog(Kids.now, v)
  internal fun playLogOf(child: Int) = try { PlayLog.parse(of(child)?.getString("playlog", null)) } catch (_: Exception) { PlayLog() }
  internal fun savePlayLog(child: Int, v: PlayLog) { of(child)?.edit()?.putString("playlog", v.format())?.apply() }
  /** Times each mode was opened from the menu ("BALLOONS=12,..."), see [Favorites]. Local only; bad or missing data reads as empty. */
  var playCounts: Map<Mode, Int>
    get() = try { Favorites.parse(sp?.getString("plays", null)) } catch (_: Exception) { emptyMap() }
    set(v) { sp?.edit()?.putString("plays", Favorites.format(v))?.apply() }
  fun recordPlay(mode: Mode) { playCounts = Favorites.bump(playCounts, mode) }
  fun resetFavorites() { sp?.edit()?.remove("plays")?.apply() }
  /** Parent switch: menu ordered by most played (default) or always in the default order. */
  var favoritesFirst: Boolean get() = try { sp?.getBoolean("favfirst", true) ?: true } catch (_: Exception) { true }; set(v) { sp?.edit()?.putBoolean("favfirst", v)?.apply() }
  fun volumeGain(v: Int) = v / 5f * if (PlayOptions.car) 0.32f else if (PlayOptions.calm) 0.55f else 1f
}

/** The tiles v12 had, for sets saved before `modeknown` was written. */
private val V12_TILES = setOf("BALLOONS", "ANIMALS", "AQUARIUM", "BUBBLES", "VEHICLES", "DRUMS", "PEEKABOO", "PAINT", "FIREWORKS", "FEED", "WASH", "STICKERS")

/** Parses saved menu tiles: unknown or non-tile names are ignored, and an empty result means "all tiles". [known] = the tiles that
 *  existed when [stored] was saved (null = saved by v12 or older): a tile added since then (Splash pond) starts on, so a parent's
 *  custom menu doesn't silently hide a new mode after an update. */
fun enabledFrom(stored: Set<String>?, known: Set<String>? = null): Set<Mode> {
  val kept = stored?.mapNotNull { n -> Mode.entries.firstOrNull { it.name == n && it.tile } }?.toSet()?.ifEmpty { null } ?: return Mode.TILES.toSet()
  val seen = known ?: V12_TILES
  return kept + Mode.TILES.filter { it.name !in seen }
}

object Fx {
  var vib: Vibrator? = null
  var haptics = true
  fun tap(strong: Boolean = false) {
    if (!haptics || PlayOptions.car) return
    val v = vib ?: return
    try {
      if (Build.VERSION.SDK_INT >= 29) v.vibrate(VibrationEffect.createPredefined(if (strong) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_CLICK))
      else v.vibrate(VibrationEffect.createOneShot(if (strong) 40 else 20, 200))
    } catch (_: Exception) {}
  }
}

/** Frame loop: calls [step] every vsync and returns elapsed seconds as state (forces redraw, in the draw phase only).
 *  Runs only while the screen's lifecycle is RESUMED: paused (screen-pin prompt, permission dialog) or backgrounded, no frames are
 *  asked for at all, so a hidden screen costs no CPU or battery. Time pauses with it: after a pause the first frame's dt is 0, not a jump. */
@Composable
fun rememberTicker(step: (dt: Float, t: Float) -> Unit = { _, _ -> }): State<Float> {
  val time = remember { mutableFloatStateOf(0f) }
  val cb = rememberUpdatedState(step)
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(lifecycle) {
    var t = 0f
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      var last = -1L
      while (true) withFrameNanos { n ->
        val dt = frameDt(last, n) * if (PlayOptions.calm && PlayOptions.slowMotion) 0.72f else 1f; last = n; t += dt; cb.value(dt, t); time.floatValue = t
      }
    }
  }
  return time
}

/** Seconds between two vsync timestamps, 0 for the first frame and capped at 50 ms so a hiccup can't teleport anything. */
internal fun frameDt(last: Long, now: Long): Float = if (last < 0 || now <= last) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)

/** Raw multi-touch: every finger handled independently; extra fingers beyond 5 ignored. Each finger-down also counts toward
 *  the [Parade]. Every finger that got [onDown] is guaranteed an [onUp], even if its release is missed or the gesture is cancelled
 *  (system gesture, app paused, screen left): see [FingerTracker]. */
fun Modifier.multiTouch(key: Any?, onDown: (Long, Offset) -> Unit, onMove: (Long, Offset) -> Unit = { _, _ -> }, onUp: (Long) -> Unit = {}) =
  pointerInput(key) {
    val fingers = FingerTracker(onDown = { id, p -> Parade.onFingerDown(); onDown(id, p) }, onMove = onMove, onUp = onUp)
    try {
      awaitPointerEventScope {
        while (true) {
          val e = awaitPointerEvent()
          fingers.event(e.changes.map { FingerChange(it.id.value, it.position, it.pressed, it.previousPressed, it.positionChanged()) })
          e.changes.forEach { it.consume() }
        }
      }
    } finally { fingers.releaseAll() }
  }

internal class FingerChange(val id: Long, val p: Offset, val pressed: Boolean, val wasPressed: Boolean, val moved: Boolean)

/** Turns pointer changes into down/move/up per finger (pure, unit-tested). A finger it reported down is reported up when it is
 *  released, when an event no longer lists it as pressed, or on [releaseAll] — so a lost release can't leave a finger "held". */
internal class FingerTracker(private val onDown: (Long, Offset) -> Unit, private val onMove: (Long, Offset) -> Unit, private val onUp: (Long) -> Unit,
                             private val maxFingers: Int = 5) {
  private val down = LinkedHashSet<Long>()
  fun held(): Set<Long> = down
  fun event(changes: List<FingerChange>) {
    val pressed = changes.count { it.pressed }
    for (ch in changes) when {
      ch.pressed && !ch.wasPressed -> if (pressed <= maxFingers && down.add(ch.id)) onDown(ch.id, ch.p)
      !ch.pressed -> if (down.remove(ch.id)) onUp(ch.id)
      ch.moved && ch.id in down -> onMove(ch.id, ch.p)
    }
    val still = changes.filter { it.pressed }.map { it.id }.toSet()
    down.filter { it !in still }.forEach { down.remove(it); onUp(it) }
  }
  fun releaseAll() { val ids = down.toList(); down.clear(); ids.forEach(onUp) }
}

/** Notices a fold, unfold or rotation. The activity isn't recreated for those, so a model that keeps absolute positions calls [check]
 *  every step and moves its things to the new screen: by [kx]/[ky] across it, and [km] for sizes and speeds (the short side). */
internal class FoldWatch {
  var w = 0f; var h = 0f
  inline fun check(nw: Float, nh: Float, moved: (kx: Float, ky: Float, km: Float) -> Unit) {
    if (nw < 2f || nh < 2f || (nw == w && nh == h)) return
    val ow = w; val oh = h; w = nw; h = nh
    if (ow >= 2f) moved(nw / ow, nh / oh, min(nw, nh) / min(ow, oh))
  }
}

object Layout {
  /** The home button's corner (padding 22 + 54 dp), which takes its own touches: nothing she taps may sit under it. */
  const val HOME_DP = 76f
  /** [make] lays things out in a given width and height. If the result would sit under the home button ([corner] px, 0 = none), it is
   *  laid out again below or beside it, whichever leaves the bigger tiles, unless they would get smaller than [least] px. */
  fun clearOfHome(w: Float, h: Float, corner: Float, least: Float = 0f, make: (Float, Float) -> List<Rect>): List<Rect> {
    val full = make(w, h); val home = Rect(0f, 0f, corner, corner)
    if (corner <= 0f || full.none { it.overlaps(home) }) return full
    // only as far as needed: the margin around the grid already covers part of the corner
    fun shifted(down: Boolean): List<Rect> { var rs = full
      for (i in 1..20) { val by = corner * i / 20f
        rs = (if (down) make(w, h - by) else make(w - by, h)).map { if (down) it.translate(0f, by) else it.translate(by, 0f) }
        if (rs.none { it.overlaps(home) }) break }
      return rs }
    val best = listOf(shifted(true), shifted(false)).maxByOrNull { it.firstOrNull()?.width ?: 0f }!!
    return if (best.any { it.overlaps(home) } || (best.firstOrNull()?.width ?: 0f) < least) full else best
  }
  /** Lays out n cells in the grid that maximizes cell size for the given screen (folded or unfolded). */
  fun grid(n: Int, w: Float, h: Float, gap: Float, square: Boolean = false, tidy: Boolean = false): List<Rect> {
    var cols = 1; var best = 0f
    fun cell(c: Int): Float { val r = (n + c - 1) / c; return min((w - gap * (c + 1)) / c, (h - gap * (r + 1)) / r) }
    for (c in 1..n) { val cell = cell(c); if (cell > best) { best = cell; cols = c } }
    // tidy: a column count that fills every row (no short last row) wins when its tiles are within 25% of the biggest possible
    if (tidy) (1..n).filter { n % it == 0 && cell(it) >= best * 0.75f }.maxByOrNull { cell(it) }?.let { cols = it }
    val rows = (n + cols - 1) / cols
    var cw = (w - gap * (cols + 1)) / cols; var ch = (h - gap * (rows + 1)) / rows
    if (square) { cw = min(cw, ch); ch = cw }
    val totalH = rows * ch + (rows - 1) * gap; val top = (h - totalH) / 2
    return (0 until n).map { i ->
      val row = i / cols; val col = i % cols
      val inRow = if (row == rows - 1) n - row * cols else cols
      val rowW = inRow * cw + (inRow - 1) * gap; val left = (w - rowW) / 2
      Rect(left + col * (cw + gap), top + row * (ch + gap), left + col * (cw + gap) + cw, top + row * (ch + gap) + ch)
    }
  }
}

class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, var color: Color, var size: Float, var kind: Int,
               var life: Float, var decay: Float, var rot: Float, var spin: Float)

/** kind: 0 dot, 1 star, 2 heart, 3 music note */
class Particles(private val max: Int = 450) {
  val list = ArrayList<Particle>(max)
  /** Dead particles kept for reuse, so a burst doesn't allocate once the screen has warmed up. Never more than [max]. */
  private val free = ArrayList<Particle>(max)
  internal fun pooled() = free.size
  var gravity = 900f
  fun burst(x: Float, y: Float, n: Int, colors: List<Color> = RAINBOW, kind: Int = 0, speed: Float = 700f, size: Float = 14f, up: Float = 250f, decay: Float = 0.9f) {
    repeat(if (PlayOptions.calm || PlayOptions.still) (n + 2) / 3 else n) {
      if (list.size >= max) return
      val a = Random.nextFloat() * 2 * PI.toFloat(); val s = speed * (0.3f + Random.nextFloat() * 0.7f)
      val vx = cos(a) * s; val vy = sin(a) * s - up; val col = colors.random(); val sz = size * (0.6f + Random.nextFloat() * 0.8f)
      val dc = decay * (0.7f + Random.nextFloat() * 0.6f); val rot = Random.nextFloat() * 360f; val spin = (Random.nextFloat() - 0.5f) * 400f
      val p = if (free.isEmpty()) Particle(x, y, vx, vy, col, sz, kind, 1f, dc, rot, spin)
        else free.removeAt(free.size - 1).apply { this.x = x; this.y = y; this.vx = vx; this.vy = vy; color = col; this.size = sz; this.kind = kind; life = 1f; this.decay = dc; this.rot = rot; this.spin = spin }
      list += p
    }
  }
  /** In-place compaction (no iterator, no O(n) remove per dead particle); the dead go to [free]. */
  fun step(dt: Float) {
    var j = 0
    for (i in 0 until list.size) {
      val p = list[i]
      p.x += p.vx * dt; p.y += p.vy * dt; p.vy += gravity * dt; p.vx *= (1 - dt * 0.8f)
      p.life -= p.decay * dt; p.rot += p.spin * dt
      if (p.life > 0f) { if (j != i) list[j] = p; j++ } else if (free.size < max) free += p
    }
    while (list.size > j) list.removeAt(list.size - 1)
  }
  fun draw(d: DrawScope) = with(d) {
    for (p in list) {
      val c = p.color.copy(alpha = p.life.coerceIn(0f, 1f)); val o = Offset(p.x, p.y)
      when (p.kind) { 1 -> drawStar(o, p.size, c, p.rot); 2 -> drawHeart(o, p.size, c); 3 -> drawNote(o, p.size, c)
        4 -> { val fw = p.size * 2f * abs(cos(p.rot * 0.03f)).coerceAtLeast(0.15f); rotate(p.rot, o) { drawRect(c, Offset(o.x - fw / 2, o.y - p.size * 0.45f), Size(fw, p.size * 0.9f)) } }
        5 -> rotate(p.rot, o) { drawOval(c, Offset(o.x - p.size * 0.8f, o.y - p.size * 0.3f), Size(p.size * 1.6f, p.size * 0.6f)) }
        else -> drawCircle(c, p.size * p.life.coerceIn(0.3f, 1f), o) }
    }
  }
}

/** One reusable Path for the small shapes drawn many times a frame (stars, hearts): the draw thread is the main thread, and a
 *  recorded drawPath keeps its own copy, so reusing it saves an allocation per star per frame. */
private val scratch = Path()
/** The shared scratch Path, emptied. Only for a path that is drawn or clipped right away (drawPath(tmpPath().apply { ... }) or
 *  clipPath(tmpPath().apply { ... })): the next tmpPath() call reuses it. */
internal fun tmpPath(): Path = scratch.apply { reset() }
fun DrawScope.drawStar(c: Offset, r: Float, color: Color, rot: Float = 0f, points: Int = 5) {
  val p = tmpPath()
  for (i in 0 until points * 2) {
    val rr = if (i % 2 == 0) r else r * 0.45f
    val a = (rot - 90f) * PI / 180 + i * PI / points
    val x = c.x + (cos(a) * rr).toFloat(); val y = c.y + (sin(a) * rr).toFloat()
    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
  }
  p.close(); drawPath(p, color)
}
fun DrawScope.drawHeart(c: Offset, s: Float, color: Color) {
  val p = tmpPath()
  p.moveTo(c.x, c.y + s * 0.9f)
  p.cubicTo(c.x - s * 1.6f, c.y - s * 0.2f, c.x - s * 0.6f, c.y - s * 1.3f, c.x, c.y - s * 0.4f)
  p.cubicTo(c.x + s * 0.6f, c.y - s * 1.3f, c.x + s * 1.6f, c.y - s * 0.2f, c.x, c.y + s * 0.9f)
  drawPath(p, color)
}
fun DrawScope.drawNote(c: Offset, s: Float, color: Color) {
  drawOval(color, Offset(c.x - s * 0.5f, c.y - s * 0.35f), Size(s, s * 0.7f))
  drawLine(color, Offset(c.x + s * 0.42f, c.y), Offset(c.x + s * 0.42f, c.y - s * 1.8f), s * 0.18f)
  drawLine(color, Offset(c.x + s * 0.42f, c.y - s * 1.8f), Offset(c.x + s * 1.0f, c.y - s * 1.35f), s * 0.18f, StrokeCap.Round)
}
fun DrawScope.drawCloud(c: Offset, s: Float, color: Color) {
  drawCircle(color, s * 0.5f, c + Offset(-s * 0.55f, s * 0.1f)); drawCircle(color, s * 0.7f, c + Offset(0f, -s * 0.15f))
  drawCircle(color, s * 0.5f, c + Offset(s * 0.6f, s * 0.1f)); drawOval(color, c + Offset(-s * 1.05f, 0f), Size(s * 2.1f, s * 0.6f))
}
/** Friendly glove pointing at [tip]; [press] 0..1 makes it tap. */
fun DrawScope.drawHand(tip: Offset, s: Float, press: Float) {
  val t = tip + Offset(s * 0.25f * (1 - press), s * 0.35f * (1 - press))
  val palm = t + Offset(s * 0.7f, s * 1.05f)
  val edge = Color(0xFF555566)
  drawLine(edge, t, palm, s * 0.42f, StrokeCap.Round); drawCircle(edge, s * 0.62f, palm)
  drawLine(Color.White, t, palm, s * 0.32f, StrokeCap.Round); drawCircle(Color.White, s * 0.56f, palm)
  if (press > 0.6f) drawCircle(Color.White.copy(alpha = (press - 0.6f) * 1.5f), s * 0.6f * press, tip, style = Stroke(s * 0.08f))
}

/** Small corner button that only acts after a continuous 3-second hold (parents only). */
@Composable
fun HoldButton(modifier: Modifier, gear: Boolean, seconds: Float = if (gear) 3f else 1.5f, onTrigger: () -> Unit) {
  var holding by remember { mutableStateOf(false) }
  var progress by remember { mutableFloatStateOf(0f) }
  val trig by rememberUpdatedState(onTrigger)
  LaunchedEffect(holding) {
    if (holding) {
      val start = withFrameNanos { it }
      while (true) {
        val n = withFrameNanos { it }
        progress = (n - start) / (seconds * 1e9f)
        if (progress >= 1f) { holding = false; progress = 0f; Fx.tap(true); trig(); break }
      }
    } else progress = 0f
  }
  Canvas(modifier.padding(22.dp).size(54.dp).pointerInput(Unit) {
    awaitEachGesture {
      val first = awaitFirstDown()
      first.consume()
      holding = true
      try {
        while (holding) {
          val event = awaitPointerEvent()
          val finger = event.changes.firstOrNull { it.id == first.id } ?: break
          if (!finger.pressed || finger.isConsumed || !insideHold(finger.position, size.width, size.height)) break
          finger.consume()
        }
      } finally { holding = false }
    }
  }) {
    val r = size.minDimension / 2; val c = center
    drawCircle(Color.White.copy(alpha = if (holding) 0.92f else 0.38f), r); drawCircle(Color.White.copy(alpha = 0.5f), r, style = Stroke(r * 0.06f))
    val ic = Color(0xFF445566).copy(alpha = if (holding) 1f else 0.55f)
    if (gear) {
      for (i in 0 until 8) { val a = i * PI / 4; drawLine(ic, c, c + Offset((cos(a) * r * 0.6f).toFloat(), (sin(a) * r * 0.6f).toFloat()), r * 0.2f, StrokeCap.Round) }
      drawCircle(ic, r * 0.42f, c); drawCircle(Color.White, r * 0.17f, c)
    } else {
      val p = Path().apply { moveTo(c.x, c.y - r * 0.55f); lineTo(c.x + r * 0.55f, c.y - r * 0.02f); lineTo(c.x + r * 0.38f, c.y - r * 0.02f)
        lineTo(c.x + r * 0.38f, c.y + r * 0.48f); lineTo(c.x - r * 0.38f, c.y + r * 0.48f); lineTo(c.x - r * 0.38f, c.y - r * 0.02f); lineTo(c.x - r * 0.55f, c.y - r * 0.02f); close() }
      drawPath(p, ic)
    }
    if (progress > 0f) drawArc(Color(0xFF4D96FF), -90f, 360f * progress, false, Offset(r * 0.09f, r * 0.09f), Size(size.width - r * 0.18f, size.height - r * 0.18f), style = Stroke(r * 0.18f, cap = StrokeCap.Round))
  }
}
