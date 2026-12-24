package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.*
import kotlin.random.Random

/** symbol: 0 none, 1 star, 2 heart, 3 smiley. */
fun DrawScope.drawBalloon(c: Offset, r: Float, color: Color, t: Float, phase: Float, symbol: Int = 0, string: Boolean = true) {
  val knot = c + Offset(0f, r * 1.17f)
  if (string) {
    val p = Path(); p.moveTo(knot.x, knot.y)
    p.cubicTo(knot.x + sin(t * 2f + phase) * r * 0.3f, knot.y + r * 0.8f, knot.x - sin(t * 2.3f + phase) * r * 0.3f, knot.y + r * 1.6f, knot.x + sin(t * 1.7f + phase) * r * 0.22f, knot.y + r * 2.4f)
    drawPath(p, Color(0xFF9A93B8).copy(alpha = 0.8f), style = Stroke(max(2f, r * 0.03f), cap = StrokeCap.Round))
  }
  softShadow(Rect(c.x - r * 0.6f + r * 0.25f, c.y - r * 0.5f + r * 0.35f, c.x + r * 0.6f + r * 0.25f, c.y + r * 1.05f + r * 0.35f), r * 0.6f, r * 0.35f, Pal.shadow.copy(alpha = 0.13f))
  val body = Path().apply {
    moveTo(c.x, c.y - r * 1.1f)
    cubicTo(c.x + r * 1.25f, c.y - r * 1.1f, c.x + r * 1.15f, c.y + r * 0.5f, c.x + r * 0.1f, c.y + r * 1.08f)
    lineTo(c.x - r * 0.1f, c.y + r * 1.08f)
    cubicTo(c.x - r * 1.15f, c.y + r * 0.5f, c.x - r * 1.25f, c.y - r * 1.1f, c.x, c.y - r * 1.1f); close()
  }
  drawPath(body, softRadial(listOf(color.lighten(0.5f), color, color.darken(0.28f)), c + Offset(-r * 0.35f, -r * 0.5f), r * 1.75f))
  drawPath(body, softRadial(listOf(Color.Transparent, color.lighten(0.3f).copy(alpha = 0.35f)), c + Offset(r * 0.25f, r * 0.55f), r * 0.7f))
  if (PlayOptions.contrast) drawPath(body, Pal.ink, style = Stroke(r * 0.06f))
  drawPath(tmpPath().apply { moveTo(c.x - r * 0.15f, c.y + r * 1.24f); lineTo(c.x + r * 0.15f, c.y + r * 1.24f); lineTo(c.x, c.y + r * 1.04f); close() }, color.darken(0.2f))
  rotate(-28f, c + Offset(-r * 0.42f, -r * 0.5f)) { drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.75f), Color.White.copy(alpha = 0.1f)), c.y - r * 0.85f, c.y - r * 0.2f), c + Offset(-r * 0.58f, -r * 0.85f), Size(r * 0.32f, r * 0.62f)) }
  drawCircle(Color.White.copy(alpha = 0.85f), r * 0.065f, c + Offset(-r * 0.12f, -r * 0.86f))
  val sc = Color.White.copy(alpha = 0.92f); val sp = c + Offset(0f, -r * 0.02f)
  when (symbol) {
    1 -> drawStar(sp, r * 0.42f, sc)
    2 -> drawHeart(sp, r * 0.32f, sc)
    3 -> { drawCircle(sc, r * 0.08f, sp + Offset(-r * 0.24f, -r * 0.12f)); drawCircle(sc, r * 0.08f, sp + Offset(r * 0.24f, -r * 0.12f))
      drawArc(sc, 20f, 140f, false, sp + Offset(-r * 0.3f, -r * 0.15f), Size(r * 0.6f, r * 0.45f), style = Stroke(r * 0.08f, cap = StrokeCap.Round)) }
  }
}

/** ANIMAL: looks like any other balloon; popping it reveals an animal (v13.9). BIG: a rare big balloon with a star that splits into 3 when popped. */
internal enum class BKind { ROUND, ANIMAL, BIG }

internal class Balloon(var x: Float, var y: Float, var r: Float, val color: Color, val phase: Float, var vx: Float, var vy: Float,
                       val kind: BKind = BKind.ROUND, val critter: Critter = Critter.CAT) {
  var born = 0f; var leaving = false
  /** When a neighbour's pop last bumped it (it wobbles for a moment). */
  var bumpAt = -10f
  /** Time the squash started (tap), -1 while intact. It bursts [BalloonModel.SQUASH] s later. */
  var popAt = -1f
  val live get() = !leaving && popAt < 0f
}
internal class SoapBubble(var x: Float, var y: Float, val r: Float, val phase: Float, var vy: Float) { var born = 0f }
/** An animal that just popped out of a surprise balloon: it springs out big and says its sound and name for [BalloonModel.REVEAL_SECS],
 *  then floats down on a [Parachute]. */
internal class Reveal(var x: Float, var y: Float, val critter: Critter, val t0: Float, val r: Float)
/** An animal that popped out of a balloon, floating down on a little parachute. */
internal class Parachute(var x: Float, var y: Float, val critter: Critter, val t0: Float, val r: Float, val color: Color)
internal class PhotoFloat(var x: Float, var y: Float, val img: androidx.compose.ui.graphics.ImageBitmap, val t0: Float, val s: Float)
internal class Flash(val x: Float, val y: Float, val r: Float, val t0: Float, val color: Color)

private val BY_SIZE = Comparator<Balloon> { a, b -> a.r.compareTo(b.r) }

/** Balloons, sized for an 18-month-old: a calm sky with 5-7 big, slow, plain round balloons (a gentle stream rises from the
 *  bottom), or with the parent option off, classic "only what you make, they stay until popped". Touching empty sky blows one
 *  up under the finger. Every pop squashes then bursts with a cartoon POP and confetti; quick pops add a soft note that climbs
 *  the scale. About one balloon in [ANIMAL_ODDS] is a surprise: it looks like the rest, and popping it reveals one of the 18 animals,
 *  which says its sound and name (its Animals clip), then parachutes down. Nothing to win or lose. */
internal class BalloonModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default,
                            private val popSound: (Float) -> FloatArray = Samples::balloonPop,
                            val stream: Boolean = Prefs.balloonStream, val theme: Int = 0,
                            /** Shuffles the surprise animals; apart from [rnd] so it can't change what spawns. */
                            private val surpriseRnd: Random = Random.Default) {
  companion object {
    const val SQUASH = 0.06f; const val COMBO_GAP = 1.2f; const val COMBO_GAIN = 0.15f
    const val MIN_LIVE = 5; const val MAX_LIVE = 7; const val HARD_CAP = 10
    const val R_MIN = 0.125f; const val R_SPAN = 0.06f
    const val ANIMAL_ODDS = 15; const val MAX_PARACHUTES = 3
    /** How long a revealed animal stays big where its balloon was before it floats down; its size in balloon radii. */
    const val REVEAL_SECS = 1.4f; const val REVEAL_R = 0.85f
    const val IDLE_HINT = 5f; const val IDLE_GIVE_UP = 90f
    /** A gentle reward (sparkle shower, chime, every balloon does a little wiggle) after this many pops. Never a score, never shown as a number. */
    const val REWARD_EVERY = 10
    /** Every this-many rising balloons is a BIG one (count-based, so it never touches [rnd]); popping it lets out [SPLIT] small ones. */
    const val BIG_EVERY = 12; const val BIG_R = 0.24f; const val SPLIT = 3
    /** Tap reach in balloon radii (a small finger lands near, not on); the string just under the knot counts too. */
    const val TAP_REACH = 1.45f; const val STRING_LEN = 2.3f
    /** A pop nudges balloons within this many of its radii away, a little, and they wobble. */
    const val BUMP_RANGE = 3.2f; const val BUMP_SPEED = 0.07f
    /** One gentle color theme per visit: rainbow, candy, sunset, sea. Each balloon still differs from the one before. */
    val THEMES = listOf(Pal.vivid,
      listOf(Color(0xFFFF8FC7), Color(0xFFC59BFF), Color(0xFF7FE3C9), Color(0xFFFFB3D9), Color(0xFF9FC6FF), Color(0xFFFFD27A)),
      listOf(Color(0xFFFF8A5B), Color(0xFFFFC23D), Color(0xFFFF5E8A), Color(0xFFFFA07A), Color(0xFFE86AD0), Color(0xFFFFE066)),
      listOf(Color(0xFF3FC1E8), Color(0xFF4DD9A6), Color(0xFF6C8CFF), Color(0xFF9BE86A), Color(0xFF30D5D0), Color(0xFFA98BFF)))
  }
  private val fold = FoldWatch()
  private val colors = THEMES[theme.mod(THEMES.size)]
  private var risers = 0
  val balloons = ArrayList<Balloon>(); internal val drawOrder = ArrayList<Balloon>(); val bubbles = ArrayList<SoapBubble>(); val parachutes = ArrayList<Parachute>(); val reveals = ArrayList<Reveal>()
  val photos = ArrayList<PhotoFloat>(); val flashes = ArrayList<Flash>()
  val parts = Particles(600).apply { gravity = 700f }
  var w = 1f; var h = 1f; var t = 0f; var lastTouch = 0f; var pops = 0; var lastSpawn = 0f; var emptySince = 0f; var started = false
  /** Pops in the current quick run (resets after [COMBO_GAP] s without a pop). Never shown. */
  var streak = 0; private set
  private var lastPopT = -10f
  private var lastStream = 0f; private var streamGap = 2f
  // idle attract: a gentle wiggle (+ a soft squeak the first few times); nothing pops by itself
  var wiggle: Balloon? = null; private set
  var wiggleAt = -10f; private set
  private var squeaks = 0
  /** Looks only (pop pitch wobble), kept apart from [rnd] so it can't change what spawns. */
  private val fx = Random(7)
  /** The pop pitch step used last ([Samples.POP_STEPS]); the next pop never repeats it, so a run of pops never sounds identical. */
  var lastPopStep = -1; private set
  var rewards = 0; private set
  var cheerAt = -10f; private set
  private var colorIdx = rnd.nextInt(9) % colors.size
  /** Surprise animals come out of a shuffled bag of all 18, so every animal turns up before any repeats (and never twice in a row). */
  private val bag = ArrayList<Critter>(); private var lastRevealed: Critter? = null
  internal fun nextSurprise(): Critter {
    if (bag.isEmpty()) { bag += Critter.entries.shuffled(surpriseRnd); if (bag.size > 1 && bag.last() == lastRevealed) bag.add(0, bag.removeAt(bag.size - 1)) }
    return bag.removeAt(bag.size - 1).also { lastRevealed = it }
  }
  /** Room for big balloons: Fold inner (squarish) 6, folded (tall) 9, never under [MIN_LIVE] or over [HARD_CAP]. */
  val cap get() = (w * h / (min(w, h) * min(w, h) * 0.2f)).toInt().coerceIn(MIN_LIVE, HARD_CAP)
  /** Most the stream keeps on screen. */
  val targetMax get() = min(MAX_LIVE, cap)
  fun liveCount() = balloons.count { it.live }

  private fun riserKind(): BKind { val k = pickKind(); return if (++risers % BIG_EVERY == 0 && k == BKind.ROUND && balloons.none { it.live && it.kind == BKind.BIG }) BKind.BIG else k }
  private fun pickKind() =
    if (rnd.nextInt(ANIMAL_ODDS) == 0 && balloons.none { it.live && it.kind == BKind.ANIMAL }) BKind.ANIMAL else BKind.ROUND

  fun make(x: Float, y: Float, rising: Boolean = false, kind: BKind = pickKind()): Balloon {
    val m = min(w, h)
    val r = m * max(Ease.size, if (PlayOptions.adaptive && guide.level < 2) 1.18f else 1f) * (R_MIN + rnd.nextFloat() * R_SPAN).let { if (kind == BKind.BIG) BIG_R else it }
    colorIdx = (colorIdx + 1 + rnd.nextInt(3)) % colors.size   // never the same color twice in a row
    val color = colors[colorIdx]   // a surprise balloon looks like the rest
    val anyCritter = Critter.entries.random(rnd)
    val cx = x.coerceIn(r, max(r, w - r)); val cy = y.coerceIn(r * 1.2f, max(r * 1.2f, h - r * 1.3f))
    val b = Balloon(cx, if (rising) h + r * 1.5f else cy, r, color, rnd.nextFloat() * 6f,
      (rnd.nextFloat() - 0.5f) * m * 0.035f, if (rising) -h * (if (PlayOptions.adaptive && guide.level < 2) 0.16f else 0.23f) else -m * (0.007f + rnd.nextFloat() * 0.013f),
      kind, if (kind == BKind.ANIMAL) nextSurprise() else anyCritter).also { it.born = t }
    balloons += b
    trim(if (stream) targetMax + 1 else cap)
    lastSpawn = t
    return b
  }
  /** Over [limit] live balloons: the oldest plain one drifts off the top (an animal stays, it's the treat). */
  private fun trim(limit: Int) {
    while (liveCount() > min(limit, HARD_CAP)) {
      val live = balloons.filter { it.live }
      (live.filter { it.kind == BKind.ROUND }.ifEmpty { live }).minByOrNull { it.born }?.leaving = true
    }
  }
  fun bubble(x: Float, y: Float) { val m = min(w, h)
    bubbles += SoapBubble(x + (rnd.nextFloat() - 0.5f) * m * 0.2f, y + (rnd.nextFloat() - 0.5f) * m * 0.1f, m * (0.035f + rnd.nextFloat() * 0.035f), rnd.nextFloat() * 6f, -m * (0.08f + rnd.nextFloat() * 0.06f)).also { it.born = t }
    if (bubbles.size > 10) bubbles.removeAt(0) }

  private fun start() {
    started = true
    if (stream) {
      val n = targetMax
      for (i in 0 until n) make(w * (0.08f + 0.84f * (i + 0.5f) / n) + (rnd.nextFloat() - 0.5f) * w * 0.04f, h * (0.25f + rnd.nextFloat() * 0.5f), kind = BKind.ROUND)
    } else { make(w * 0.5f, h * 0.5f, kind = BKind.ROUND); make(w * 0.25f, h * 0.62f, kind = BKind.ROUND); make(w * 0.75f, h * 0.4f, kind = BKind.ROUND) }
    balloons.forEach { it.born = -1f }
  }

  fun step(dtIn: Float) {
    if (w < 2f || h < 2f) return
    val dt = if (dtIn.isNaN()) 0f else dtIn.coerceIn(0f, 0.1f)
    fold.check(w, h) { kx, ky, km ->
      for (b in balloons) { b.x *= kx; b.y *= ky; b.r *= km; b.vx *= km; b.vy *= km }
      for (u in bubbles) { u.x *= kx; u.y *= ky }; for (r in reveals) { r.x *= kx; r.y *= ky }
      for (p in parachutes) { p.x *= kx; p.y *= ky }; for (p in photos) { p.x *= kx; p.y *= ky }
    }
    if (!started) start()
    if (balloons.any { it.popAt >= 0f && t - it.popAt >= SQUASH }) balloons.filter { it.popAt >= 0f && t - it.popAt >= SQUASH }.forEach { burst(it) }
    val m = min(w, h)
    if (stream) {
      val live = liveCount()
      if ((live < MIN_LIVE && t - lastStream > 0.4f) || (live < targetMax && t - lastStream > streamGap)) {
        make(w * (0.12f + rnd.nextFloat() * 0.76f), h * 0.5f, rising = true, kind = riserKind()); lastStream = t; streamGap = 1.8f + rnd.nextFloat() * 1.2f
      }
    } else {
      // Classic: never leave the toddler staring at an empty sky: a fresh balloon floats up and settles.
      if (balloons.none { !it.leaving }) { if (emptySince < 0f) emptySince = t; if (t - emptySince > 2.5f) { make(w * (0.25f + rnd.nextFloat() * 0.5f), h * 0.5f, rising = true); emptySince = -1f } } else emptySince = -1f
    }
    for (b in balloons) {
      if (b.popAt >= 0f) continue
      if (b.leaving) { b.vy -= h * 0.3f * dt; b.y += b.vy * dt; continue }
      if (b.vy < -m * 0.02f && b.y < h * 0.65f) b.vy += (-(m * 0.01f) - b.vy) * min(1f, dt * 1.6f)   // risers slow to a hover
      b.x += (b.vx + sin(t * 0.6f + b.phase) * m * 0.018f) * dt; b.y += (b.vy + cos(t * 0.8f + b.phase) * m * 0.014f) * dt
      // soft walls: steer away from the sides and top before touching them, so a balloon eases around instead of bouncing
      val edge = m * 0.12f
      if (b.x < b.r + edge) b.vx += (b.r + edge - b.x) / edge * m * 0.08f * dt; if (b.x > w - b.r - edge) b.vx -= (b.x - (w - b.r - edge)) / edge * m * 0.08f * dt
      if (b.y < b.r * 1.2f + edge) b.vy += (b.r * 1.2f + edge - b.y) / edge * m * 0.05f * dt
      b.vx = b.vx.coerceIn(-m * 0.08f, m * 0.08f)
      if (b.x < b.r) { b.x = b.r; b.vx = abs(b.vx) }; if (b.x > w - b.r) { b.x = w - b.r; b.vx = -abs(b.vx) }
      if (b.y < b.r * 1.2f) { b.y = b.r * 1.2f; b.vy = abs(b.vy) * 0.6f + m * 0.007f }
      if (b.y > h - b.r * 1.3f && b.vy > 0f && b.y < h + b.r) b.vy = -abs(b.vy)
    }
    // soft separation so balloons don't stack on one spot
    for (i in balloons.indices) for (j in i + 1 until balloons.size) { val a = balloons[i]; val c = balloons[j]; if (!a.live || !c.live) continue
      val dx = c.x - a.x; val dy = c.y - a.y; val d = hypot(dx, dy); val md = (a.r + c.r) * 0.95f
      if (d in 0.01f..md) { val p = (md - d) / d * 0.5f * min(1f, dt * 2.5f); a.x -= dx * p; a.y -= dy * p; c.x += dx * p; c.y += dy * p } }
    balloons.removeAll { it.y < -it.r * 4f }
    for (u in bubbles) { u.y += u.vy * dt; u.x += sin(t * 2f + u.phase) * u.r * 1.2f * dt }; bubbles.removeAll { it.y < -it.r * 2f }
    for (p in parachutes) { p.y += h * 0.075f * dt; p.x += sin((t - p.t0) * 1.6f) * p.r * 0.5f * dt }
    parachutes.removeAll { it.y > h + it.r * 3f || t - it.t0 > 20f }
    if (reveals.any { t - it.t0 >= REVEAL_SECS }) reveals.filter { t - it.t0 >= REVEAL_SECS }.forEach { rv -> reveals.remove(rv)
      parachutes += Parachute(rv.x, rv.y, rv.critter, t, rv.r * 0.6f, Pal.vivid[(colorIdx + 4) % Pal.vivid.size]); if (parachutes.size > MAX_PARACHUTES) parachutes.removeAt(0) }
    for (p in photos) { p.y -= h * 0.06f * dt; p.x += sin((t - p.t0) * 1.5f) * p.s * 0.15f * dt }; photos.removeAll { it.y < -it.s * 2f }
    flashes.removeAll { t - it.t0 > 0.35f }
    idle()
    parts.step(dt)
  }

  private fun idle() {
    val idle = t - lastTouch
    if (idle >= IDLE_GIVE_UP) return   // nobody's there: stay quiet
    if (idle >= IDLE_HINT && t - wiggleAt >= 4f) {
      wiggle = balloons.filter { it.live }.maxByOrNull { it.r }
      if (wiggle != null) { wiggleAt = t; if (squeaks < 3) { squeaks++; sink.play(Sfx.squeak, 0.22f) } }
    }
  }

  /** Squash now (with the sound, so it feels instant), burst [SQUASH] s later. */
  val guide = Guide()
  var wanted: Balloon? = null
  fun updateGoal() {
    if (PlayOptions.adaptive && wanted?.live != true)
      wanted = balloons.firstOrNull { it.live && it.y < h && it.y > 0f }
  }
  fun pop(b: Balloon) {
    if (!b.live) return
    if (PlayOptions.adaptive) {
      val match = wanted?.color == b.color
      guide.hit(match)
      if (match) { wanted = null; sink.play(Sfx.twinkle, 0.35f) }
    }
    if (pops == 4 && sink === GameSound) Finds.award?.invoke("balloons")
    b.popAt = t; pops++
    val m = min(w, h)
    sink.play(popSound(popPitch((((b.r / m - R_MIN) / R_SPAN) + (fx.nextFloat() - 0.5f) * 0.35f).coerceIn(0f, 1f))), 0.85f)   // a BIG one clamps to the deepest pop
    if (b.kind == BKind.BIG) sink.play(Sfx.boing, 0.4f)   // size sets the pitch, a little wobble keeps every pop fresh
    streak = if (t - lastPopT <= COMBO_GAP) streak + 1 else 1
    lastPopT = t
    sink.play(Sfx.comboNotes[(streak - 1) % Sfx.comboNotes.size], COMBO_GAIN)
    sink.haptic(true)
    if (pops % REWARD_EVERY == 0) reward()
    if (b.kind == BKind.ANIMAL) sink.animal(b.critter, 0.9f)
    else if (Photos.images.isNotEmpty() && pops % 4 == 3 && photos.size < 2) { photos += PhotoFloat(b.x, b.y, Photos.images.random(rnd).second, t, m * 0.3f); sink.play(Sfx.chime, 0.4f) }
  }

  /** Size 0..1 (1 = biggest) to one of the [Samples.POP_STEPS] pitch steps, never the same step as the pop before. */
  private fun popPitch(size01: Float): Float {
    val top = Samples.POP_STEPS - 1
    var step = ((1f - size01) * top).roundToInt()
    if (step == lastPopStep) step = if (step == 0 || (step < top && fx.nextBoolean())) step + 1 else step - 1
    lastPopStep = step
    return 1f - step.toFloat() / top
  }

  /** Every [REWARD_EVERY] pops: a soft chime, a few stars drifting down from the top, and the balloons give a happy wiggle. */
  private fun reward() {
    rewards++; cheerAt = t; val m = min(w, h)
    sink.play(Sfx.chime, 0.45f)
    for (k in 0 until 3) parts.burst(w * (0.2f + 0.3f * k), h * 0.07f, 6, listOf(Pal.sun, Color.White, Pal.pink), kind = 1, speed = m * 0.3f, size = m * 0.022f, up = 0f, decay = 0.5f)
  }

  private fun burst(b: Balloon) {
    balloons.remove(b)
    val m = min(w, h)
    val k = if (parts.list.size > 400) 0.5f else 1f   // storm of pops: lighter bursts, keeps the Fold smooth
    fun n(x: Int) = max(1, (x * k).toInt())
    flashes += Flash(b.x, b.y, b.r, t, b.color)
    val scrap = listOf(b.color, b.color.darken(0.1f))
    parts.burst(b.x, b.y, n(14), scrap, kind = 5, speed = b.r * 9f, size = b.r * 0.16f, up = 50f, decay = 1.6f)
    parts.burst(b.x, b.y, n(10), listOf(b.color.lighten(0.35f), b.color, Color.White), kind = 0, speed = b.r * 7f, size = b.r * 0.07f, up = 0f, decay = 1.9f)   // quick round droplets in its own color
    parts.burst(b.x, b.y, n(30), Pal.vivid, kind = 4, speed = b.r * 11f, size = min(b.r, m * 0.13f) * 0.1f, up = b.r * 3f, decay = 0.55f)
    parts.burst(b.x, b.y, n(8), listOf(Color.White, Pal.sun), kind = 1, speed = b.r * 6f, size = min(b.r, m * 0.13f) * 0.13f, up = 100f, decay = 1.2f)
    bump(b)
    if (b.kind == BKind.BIG) split(b)
    if (b.kind == BKind.ANIMAL) { reveals += Reveal(b.x, b.y, b.critter, t, b.r * REVEAL_R)
      parts.burst(b.x, b.y, n(10), listOf(Pal.sun, Color.White), kind = 1, speed = b.r * 4f, size = b.r * 0.12f, up = 60f, decay = 1f) }
  }

  /** The pop's puff of air: balloons close by drift a little away from it (sideways and up) and wobble (closer = more). Never pops anything. */
  private fun bump(b: Balloon) {
    val m = min(w, h)
    for (o in balloons) { if (!o.live || o === b) continue
      val dx = o.x - b.x; val dy = o.y - b.y; val d = hypot(dx, dy); val range = (b.r + o.r) * BUMP_RANGE / 2f
      if (d < 0.01f || d > range || o.y > h - o.r) continue   // (a riser still coming up from below is left alone)
      // sideways and up only: a push down could sink a balloon off the bottom
      val k = 1f - d / range; o.vx += dx / d * m * BUMP_SPEED * k; o.vy += min(0f, dy / d) * m * BUMP_SPEED * 0.6f * k; o.bumpAt = t }
  }

  /** Three small balloons fan out of a popped BIG one; the oldest plain balloon drifts off so the sky stays as calm as before. */
  private fun split(b: Balloon) {
    val m = min(w, h)
    for (i in 0 until SPLIT) {
      val a = (-0.5f + i * 0.5f)   // left, up, right
      make(b.x + a * b.r, b.y, kind = BKind.ROUND).apply { vx = a * m * 0.07f; vy = -m * (0.03f + 0.01f * (1 - abs(a))); born = t }
    }
    trim(if (stream) targetMax + 1 else cap)
  }

  fun popBubble(u: SoapBubble) { bubbles.remove(u); sink.play(Sfx.bubblePop, 0.45f); sink.haptic()
    parts.burst(u.x, u.y, 8, listOf(Color.White, Color(0xFFBFE6FF), Color(0xFFFFD6F5)), kind = 0, speed = u.r * 8f, size = u.r * 0.12f, up = 20f, decay = 2f) }

  fun touched() { lastTouch = t; squeaks = 0; wiggle = null }

  /** The balloon under [p]: within [reach] radii of its middle, or (for taps) on its string just under the knot. Nearest wins. */
  fun hit(p: Offset, reach: Float = TAP_REACH * Ease.reach, string: Boolean = true) = balloons.filter { it.live && (hypot(it.x - p.x, (it.y - p.y) * 0.85f) < it.r * reach ||
    (string && abs(p.x - it.x) < it.r * 0.45f && p.y - it.y in it.r * 1.1f..it.r * (1.1f + STRING_LEN))) }.minByOrNull { hypot(it.x - p.x, it.y - p.y) }

  fun tap(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    touched()
    val b = hit(p)
    if (b != null) { pop(b); return }
    val u = bubbles.firstOrNull { hypot(it.x - p.x, it.y - p.y) < it.r * 1.6f }
    if (u != null) { popBubble(u); return }
    if (t - lastSpawn < 0.12f || w < 2f) return
    make(p.x, p.y); sink.play(Sfx.inflate, 0.4f); sink.haptic()
    if (rnd.nextInt(3) == 0) repeat(1 + rnd.nextInt(2)) { bubble(p.x, p.y) }
  }
  /** A finger sliding across the sky pops what it touches (but doesn't inflate). */
  fun drag(p: Offset) { if (!p.x.isFinite() || !p.y.isFinite()) return; touched(); hit(p, 0.9f, string = false)?.let { pop(it) } }
}

private fun DrawScope.drawParachute(p: Parachute, t: Float) {
  val age = t - p.t0; val open = (age / 0.4f).coerceIn(0f, 1f); val c = Offset(p.x, p.y)
  rotate(sin(age * 1.6f) * 10f, c + Offset(0f, -p.r * 2.6f)) {
    val cw = p.r * 2.6f * (0.3f + 0.7f * open); val top = c + Offset(0f, -p.r * 3.3f)
    for (s in listOf(-1f, 0f, 1f)) drawLine(Color(0xFF9A93B8), c + Offset(s * p.r * 0.5f, -p.r * 0.6f), top + Offset(s * cw * 0.48f, p.r * 0.35f), max(1.5f, p.r * 0.05f))
    val rect = Rect(top.x - cw / 2, top.y - cw * 0.45f, top.x + cw / 2, top.y + cw * 0.45f)
    for (i in 0 until 4) drawArc(if (i % 2 == 0) p.color else Color.White, 180f + i * 45f, 45f, true, rect.topLeft, rect.size)
    drawCritter(p.critter, c, p.r, Offset(0f, 0.4f), 0f, 0.5f + 0.5f * abs(sin(age * 3f)))
  }
}

/** The surprise: the animal springs out of the pop (a little overshoot), glows, and talks; near the end it shrinks to its parachute size. */
private fun DrawScope.drawReveal(rv: Reveal, t: Float) {
  val a = t - rv.t0; val k = (a / 0.32f).coerceIn(0f, 1f)
  val spring = 1f + 0.18f * sin(k * PI.toFloat()) * (1f - k * 0.3f)
  val shrink = 1f - 0.4f * ((a - (BalloonModel.REVEAL_SECS - 0.3f)) / 0.3f).coerceIn(0f, 1f)
  val r = rv.r * (0.2f + 0.8f * k) * spring * shrink; val c = Offset(rv.x, rv.y - rv.r * 0.15f * k)
  drawCircle(softRadial(listOf(Color(0x99FFF6C9), Color(0x00FFF6C9)), c, r * 1.9f), r * 1.9f, c)
  for (i in 0 until 6) { val ang = i * PI.toFloat() / 3f + a * 0.8f; val d = r * (1.15f + 0.25f * k)
    drawStar(c + Offset(cos(ang) * d, sin(ang) * d), r * 0.09f, Color.White.copy(alpha = 0.85f * (1f - a / BalloonModel.REVEAL_SECS).coerceIn(0f, 1f)), a * 60f) }
  drawCritter(rv.critter, c, r, Offset(0f, 0.2f), 0f, 0.35f + 0.45f * abs(sin(a * 9f)))
}

/** Comic "POP!" starburst, no text: spiky, quick, then gone. */
private fun DrawScope.drawStarburst(c: Offset, r: Float, k: Float) {
  if (k >= 1f) return
  val grow = (k / 0.35f).coerceAtMost(1f); val a = (1f - k).coerceIn(0f, 1f)
  val p = Path()
  for (i in 0 until 20) { val rr = r * (if (i % 2 == 0) 1.35f else 0.8f) * (0.4f + 0.6f * grow); val ang = i * PI / 10
    val x = c.x + (cos(ang) * rr).toFloat(); val y = c.y + (sin(ang) * rr).toFloat(); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }
  p.close()
  drawPath(p, Color(0xFFFFF6B8).copy(alpha = 0.7f * a)); drawPath(p, Color.White.copy(alpha = 0.95f * a), style = Stroke(max(2f, r * 0.06f)))
}

@Composable
fun BalloonsScreen() { BalloonsScreenFor(remember { BalloonModel(theme = Random.nextInt(BalloonModel.THEMES.size)) }) }

@Composable
internal fun BalloonsScreenFor(m: BalloonModel) {
  val time = rememberTicker { dt, t -> m.t = t; m.step(dt); m.updateGoal() }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.w = it.width.toFloat(); m.h = it.height.toFloat() }
    .multiTouch(Unit, onDown = { _, p -> m.tap(p) }, onMove = { _, p -> m.drag(p) })) {
    val t = time.value; m.w = size.width; m.h = size.height; val mm = min(size.width, size.height)
    modeBackdrop(Color(0xFF3FA9F5), Color(0xFFC6E9FF), t, calm = true)   // v14 house backdrop, kept uncluttered: colours and edge only
    val sunC = Offset(size.width * 0.85f, size.height * 0.13f)
    drawCircle(softRadial(listOf(Color(0x99FFF6C9), Color(0x00FFF6C9)), sunC, mm * 0.28f), mm * 0.28f, sunC)
    drawCircle(softRadial(listOf(Color(0xFFFFF8D6), Color(0xFFFFD45C)), sunC - Offset(mm * 0.03f, mm * 0.03f), mm * 0.12f), mm * 0.085f, sunC)
    for (i in 0 until 3) softCloud(Offset(((t * 9f + i * size.width / 2.2f) % (size.width * 1.5f)) - size.width * 0.25f, size.height * (0.12f + 0.1f * i)), mm * 0.06f, 0.7f)
    for (i in 0 until 3) softCloud(Offset(((t * 18f + i * size.width / 1.6f + 300f) % (size.width * 1.5f)) - size.width * 0.25f, size.height * (0.55f + 0.14f * i)), mm * 0.1f, 0.95f)
    if (PlayOptions.adaptive) m.wanted?.let { target ->
      drawCircle(Color.White, mm * 0.065f, sunC)
      drawCircle(target.color, mm * 0.052f, sunC)
      if (m.guide.level < 2) drawCircle(Color.White, target.r * 1.32f, Offset(target.x, target.y))
    }
    for (u in m.bubbles) { val g = ((t - u.born) / 0.25f).coerceIn(0f, 1f); val r = u.r * g * (1 + 0.04f * sin(t * 5f + u.phase)); val c = Offset(u.x, u.y)
      drawCircle(softRadial(listOf(Color.White.copy(alpha = 0.05f), Color(0xFFBFE6FF).copy(alpha = 0.25f), Color(0xFFFFC6F0).copy(alpha = 0.55f)), c, r), r, c)
      drawCircle(Color.White.copy(alpha = 0.7f), r, c, style = Stroke(max(1.5f, r * 0.05f)))
      drawOval(Color.White.copy(alpha = 0.8f), c + Offset(-r * 0.55f, -r * 0.6f), Size(r * 0.4f, r * 0.25f)) }
    m.drawOrder.clear(); for (i in m.balloons.indices) m.drawOrder += m.balloons[i]; m.drawOrder.sortWith(BY_SIZE)   // small behind big, no new list per frame
    for (b in m.drawOrder) {
      val age = t - b.born
      val grow = if (b.born < 0f || b.y > m.h) 1f else (age / 0.3f).coerceIn(0f, 1f).let { k -> (0.15f + 0.85f * k) * (1f + 0.22f * sin(k * PI.toFloat())) }
      val sq = 0.025f * sin(t * 2.4f + b.phase)
      // squash before the burst: wider and flatter, like it's about to give
      val pk = if (b.popAt >= 0f) ((t - b.popAt) / BalloonModel.SQUASH).coerceIn(0f, 1f) else 0f
      val wig = (t - b.bumpAt).let { a -> if (a in 0f..0.6f) sin(a * 22f + b.phase) * 7f * (1f - a / 0.6f) else 0f } + (if (b === m.wiggle) (t - m.wiggleAt).let { a -> if (a < 0.8f) sin(a * 28f) * 9f * (1f - a / 0.8f) else 0f } else 0f) +
        (t - m.cheerAt).let { a -> if (a in 0f..1.1f) sin(a * 18f + b.phase) * 5f * (1f - a / 1.1f) else 0f }
      val pivot = Offset(b.x, b.y + b.r)
      rotate(sin(t * 0.9f + b.phase) * 6f + wig, pivot) { scale((1 + sq + 0.22f * pk) * grow, (1 - sq - 0.16f * pk) * grow, pivot) {
        val c = Offset(b.x, b.y)
        if (b.kind == BKind.BIG) { drawCircle(softRadial(listOf(Color.White.copy(alpha = 0.25f + 0.1f * sin(t * 3f)), Color.Transparent), c, b.r * 1.7f), b.r * 1.7f, c)
          drawBalloon(c, b.r, b.color, t, b.phase, symbol = 1) }
        else drawBalloon(c, b.r, b.color, t, b.phase)
      } }
    }
    for (f in m.flashes) { val k = (t - f.t0) / 0.35f
      drawCircle(softRadial(listOf(Color.White.copy(alpha = 0.6f * (1 - k)), Color.Transparent), Offset(f.x, f.y), f.r * (0.6f + k)), f.r * (0.6f + k), Offset(f.x, f.y))
      drawStarburst(Offset(f.x, f.y), min(f.r, mm * 0.14f), (t - f.t0) / 0.25f)
      drawCircle(f.color.copy(alpha = (0.6f * (1 - k)).coerceIn(0f, 1f)), f.r * (0.7f + k * 0.9f), Offset(f.x, f.y), style = Stroke(f.r * 0.08f * (1 - k) + 1f)) }
    for (p in m.parachutes) drawParachute(p, t)
    for (rv in m.reveals) drawReveal(rv, t)
    for (p in m.photos) { val age = t - p.t0; val sc = (age / 0.45f).coerceIn(0f, 1f); val c = Offset(p.x, p.y)
      scale(sc, sc, c) { drawLine(Color(0xFF9A93B8), c + Offset(0f, -p.s * 0.5f), c + Offset(0f, -p.s * 0.85f), 3f)
        drawBalloon(c + Offset(0f, -p.s * 1.05f), p.s * 0.2f, Pal.pink, t, 0f, 2, string = false)
        drawFramedPhoto(p.img, c, p.s, sin(age * 1.3f) * 6f) } }
    m.parts.draw(this)
    if (t - m.lastTouch > BalloonModel.IDLE_HINT && t - m.lastTouch < BalloonModel.IDLE_GIVE_UP)
      (m.wiggle?.takeIf { it.live } ?: m.balloons.filter { it.live }.maxByOrNull { it.r })?.let { drawHand(Offset(it.x, it.y), mm * 0.05f, abs(sin(t * 3f))) }
  }
}
