package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.*
import kotlin.random.Random

/** One ball to sort. [color] indexes [SortModel.COLORS]; [slot] = where it waits. */
internal class SortBall(val color: Int, val slot: Int) {
  var x = 0f; var y = 0f; var gx = 0f; var gy = 0f; var finger = -1L; var travel = 0f
  /** Hopping from ([fx], [fy]) since [hopAt]: into its bucket ([into]) or back to its place. */
  var hopAt = -1f; var fx = 0f; var fy = 0f; var into = false; var inside = false
}

/** Color sorting (SortTest): bright balls and a bucket for each color (each color has its own shape too, so it doesn't hang on seeing
 *  color alone). Drop a ball in its bucket and it lands with a rising note. In another bucket it boings and hops back out, giggling:
 *  that's fun too. A tap makes a ball hop into its bucket by itself. Two buckets, later three. No score, no fail state. */
internal class SortModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  companion object {
    val COLORS = listOf(Color(0xFFFF5D5D), Color(0xFF3FA9F5), Color(0xFFFFC928), Color(0xFF45C46B))
    const val EACH = 2; const val EASY_ROUNDS = 2; const val HOP = 0.45f; const val DANCE = 2.2f; const val REACH = 1.6f; const val TAP_TRAVEL = 0.4f; const val IDLE = 8f
  }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  var round = 0; private set
  var roundAt = 0f; private set
  var doneAt: Float? = null; private set
  /** The color of each bucket this round, left to right. */
  var buckets: List<Int> = emptyList(); private set
  var balls: List<SortBall> = emptyList(); private set
  /** When each bucket last bounced, laughed (a ball that lives elsewhere) or glowed as a hint. */
  val bounceAt = FloatArray(COLORS.size) { -10f }; val laughAt = FloatArray(COLORS.size) { -10f }; val glowAt = FloatArray(COLORS.size) { -10f }
  val parts = Particles(200)
  /** Each finished round plays the next line of a song. */
  internal val tune = TuneBits(sink)
  private val guide = Guide(); private val fold = FoldWatch(); private var lastTouch = 0f; private var lastHint = 0f

  fun count() = if (PlayOptions.adaptive) Ages.most((2 + guide.level / 2).coerceAtMost(COLORS.size)) else Ages.steps(round, 2, EASY_ROUNDS) + Ages.extra(round)
  val m get() = min(w, h)
  /** Ball radius: big, but never so big that a row of six touches. */
  val r get() = min(m * 0.1f, w / cols() * 0.38f)
  private fun cols(): Int { val n = max(1, balls.size); return if (w > h) n else (n + 1) / 2 }
  fun bucket(i: Int): Rect { val n = max(1, buckets.size); val bw = min(w / n * 0.8f, m * 0.42f); val c = w * (i + 0.5f) / n
    return Rect(c - bw / 2, h * 0.94f - min(h * 0.3f, bw * 0.85f), c + bw / 2, h * 0.94f) }
  fun home(slot: Int): Offset { val n = max(1, balls.size); val cols = cols(); val rows = (n + cols - 1) / cols
    val top = h * (if (rows > 1) 0.2f else 0.3f)
    return Offset(w * (slot % cols + 0.5f) / cols, top + (slot / cols) * r * 2.7f) }
  fun inBucket(i: Int) = balls.count { it.inside && it.color == buckets[i] }

  fun resize(width: Float, height: Float) {
    if (!(width >= 2f && height >= 2f)) return
    w = width; h = height
    if (balls.isEmpty()) newRound() else fold.check(w, h) { kx, ky, _ -> for (b in balls) {
      if (b.finger < 0 && b.hopAt < 0f) { val c = home(b.slot); b.x = c.x; b.y = c.y } else { b.x *= kx; b.y *= ky; b.fx *= kx; b.fy *= ky } } }
  }
  private fun newRound() {
    fold.check(w, h) { _, _, _ -> }
    buckets = COLORS.indices.shuffled(rnd).take(count())
    val order = buckets.flatMap { c -> List(EACH) { c } }.shuffled(rnd)
    balls = order.mapIndexed { i, c -> SortBall(c, i) }
    balls.forEach { val c = home(it.slot); it.x = c.x; it.y = c.y }
    doneAt = null; roundAt = t; lastHint = t
  }

  private fun hop(b: SortBall, into: Boolean) { b.hopAt = t; b.fx = b.x; b.fy = b.y; b.into = into }
  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt)
    if (tune.step(dt)) parts.burst(w * 0.5f, h * 0.45f, 3, Pal.vivid, kind = 3, speed = min(w, h) * 0.6f, size = min(w, h) * 0.03f, up = min(w, h) * 0.5f, decay = 0.7f)
    for (b in balls) if (b.hopAt >= 0f) {
      val i = buckets.indexOf(b.color); val to = if (b.into) bucket(i).let { Offset(it.center.x, it.top + r * 0.4f) } else home(b.slot)
      val k = ((t - b.hopAt) / HOP).coerceIn(0f, 1f)
      b.x = b.fx + (to.x - b.fx) * k; b.y = b.fy + (to.y - b.fy) * k - sin(k * PI.toFloat()) * m * 0.12f
      if (k >= 1f) { b.hopAt = -1f; if (b.into) land(b, i) }
    }
    doneAt?.let { if (t - it >= DANCE) { round++; newRound() } }
    if (doneAt == null && t - max(lastTouch, lastHint) > IDLE) { lastHint = t; balls.firstOrNull { !it.inside }?.let { glowAt[buckets.indexOf(it.color)] = t } }
  }
  private fun land(b: SortBall, i: Int) {
    b.inside = true; bounceAt[i] = t; val n = balls.count { it.inside }; val rc = bucket(i)
    sink.play(Sfx.comboNotes[(n - 1).coerceIn(0, Sfx.comboNotes.size - 1)], 0.5f); sink.play(Sfx.plops[i % Sfx.plops.size], 0.35f); sink.haptic(true)
    parts.burst(rc.center.x, rc.top, 14, listOf(COLORS[b.color], Color.White, Pal.sun), kind = 1, speed = m * 0.7f, size = m * 0.02f, up = m * 0.4f, decay = 1f)
    if (n == balls.size) { doneAt = t; sink.play(Sfx.twinkle, 0.3f); sink.play(Sfx.giggle, 0.25f); tune.next()
      if (sink === GameSound) Finds.award?.invoke("sort") }
  }

  fun down(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t
    val b = balls.filter { !it.inside && it.finger < 0 && it.hopAt < 0f }.minByOrNull { hypot(it.x - p.x, it.y - p.y) }?.takeIf { hypot(it.x - p.x, it.y - p.y) < r * REACH * Ease.reach }
    if (b != null) { b.finger = id; b.gx = b.x - p.x; b.gy = b.y - p.y; b.travel = 0f; sink.play(Sfx.xylo[b.color * 2], 0.35f); sink.haptic(); return }
    val i = buckets.indices.firstOrNull { bucket(it).inflate(r * 0.4f).contains(p) } ?: return
    bounceAt[i] = t; sink.play(Sfx.boings[i + 1], 0.4f); sink.haptic()
  }
  fun move(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t
    val b = balls.firstOrNull { it.finger == id } ?: return
    val nx = (p.x + b.gx).coerceIn(0f, w); val ny = (p.y + b.gy).coerceIn(0f, h)
    b.travel += hypot(nx - b.x, ny - b.y); b.x = nx; b.y = ny
  }
  fun up(id: Long) {
    lastTouch = t
    val b = balls.firstOrNull { it.finger == id } ?: return
    b.finger = -1L
    if (b.travel < r * TAP_TRAVEL) { sink.play(Sfx.wheee, 0.25f); hop(b, into = true); return }
    // let go anywhere near or over a bucket counts as dropping it in
    val i = buckets.indices.firstOrNull { val rc = bucket(it); b.x in rc.left - r * 0.5f..rc.right + r * 0.5f && b.y > rc.top - r * 2f }
    when {
      i == null -> hop(b, into = false)
      buckets[i] == b.color -> { guide.hit(true); hop(b, into = true) }
      else -> { guide.hit(false); laughAt[i] = t; bounceAt[i] = t; glowAt[buckets.indexOf(b.color)] = t
        sink.play(Sfx.boing, 0.4f); sink.play(Sfx.giggle, 0.3f); sink.haptic(); hop(b, into = false) }
    }
  }
}

/** Each color's own shape, on the ball and on its bucket. */
private fun DrawScope.sortMark(color: Int, c: Offset, r: Float) = when (color) {
  0 -> drawHeart(c, r * 0.8f, Color.White)
  1 -> drawCircle(Color.White, r * 0.75f, c)
  2 -> drawStar(c, r, Color.White)
  else -> drawRoundRect(Color.White, c - Offset(r * 0.7f, r * 0.7f), Size(r * 1.4f, r * 1.4f), CornerRadius(r * 0.3f))
}
internal fun DrawScope.drawSortBall(color: Int, c: Offset, r: Float) { clayCircle(c, r, SortModel.COLORS[color]); sortMark(color, c, r * 0.45f) }
internal fun DrawScope.drawSortBucket(rc: Rect, color: Int, smile: Float) {
  val col = SortModel.COLORS[color]; val w = rc.width
  drawPath(tmpPath().apply { moveTo(rc.left, rc.top); lineTo(rc.right, rc.top); lineTo(rc.right - w * 0.12f, rc.bottom); lineTo(rc.left + w * 0.12f, rc.bottom); close() }, col)
  drawPath(tmpPath().apply { moveTo(rc.left + w * 0.06f, rc.top); lineTo(rc.left + w * 0.2f, rc.top); lineTo(rc.left + w * 0.26f, rc.bottom); lineTo(rc.left + w * 0.15f, rc.bottom); close() }, Color.White.copy(alpha = 0.25f))
  clayRect(Rect(rc.left - w * 0.04f, rc.top - rc.height * 0.07f, rc.right + w * 0.04f, rc.top + rc.height * 0.1f), rc.height * 0.08f, col.lighten(0.2f), 0.5f)
  sortMark(color, Offset(rc.center.x, rc.top + rc.height * 0.34f), w * 0.11f)
  for (s in listOf(-1f, 1f)) drawCircle(Pal.ink, w * 0.028f, Offset(rc.center.x + s * w * 0.13f, rc.top + rc.height * 0.62f))
  val sw = w * (0.12f + 0.06f * smile)
  drawArc(Pal.ink, 10f, 160f, smile > 0.3f, Offset(rc.center.x - sw / 2, rc.top + rc.height * 0.62f), Size(sw, rc.height * (0.14f + 0.12f * smile)), style = if (smile > 0.3f) androidx.compose.ui.graphics.drawscope.Fill else androidx.compose.ui.graphics.drawscope.Stroke(w * 0.022f))
}

@Composable
fun SortScreen() = SortScreenFor(remember { SortModel() })

@Composable
internal fun SortScreenFor(m: SortModel) {
  val time = rememberTicker { dt, _ -> m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat()) }
    .multiTouch(Unit, onDown = { id, p -> m.down(id, p) }, onMove = { id, p -> m.move(id, p) }, onUp = { m.up(it) })) {
    m.resize(size.width, size.height)
    val t = time.value; val mt = m.t; val r = m.r; val done = m.doneAt
    modeBackdrop(Color(0xFFEAF6FF), Color(0xFFFFE3C9), t)
    val pop = min(1f, (mt - m.roundAt) * 4f).coerceAtLeast(0.01f)
    m.buckets.forEachIndexed { i, col ->
      val rc = m.bucket(i); val b = mt - m.bounceAt[i]; val sq = if (b < 0.6f) 0.14f * exp(-b * 6f) * sin(b * 24f) else 0f
      val hop = if (done != null) -abs(sin((mt - done) * 6f + i)) * rc.height * 0.12f else 0f
      val g = mt - m.glowAt[i]
      if (g in 0f..1.8f) { val a = sin(g / 1.8f * PI.toFloat()); drawCircle(softRadial(listOf(Pal.sun.copy(alpha = 0.8f * a), Color.Transparent), rc.center, rc.width * 0.95f), rc.width * 0.95f, rc.center) }
      scale(1f + sq, 1f - sq, Offset(rc.center.x, rc.bottom)) {
        val n = m.inBucket(i)
        for (j in 0 until n) drawSortBall(col, Offset(rc.center.x + (j - (n - 1) / 2f) * r * 1.5f, rc.top - r * 0.25f + hop), r * 0.85f)
        val laugh = max(1f - (mt - m.laughAt[i]) / 1.2f, if (done != null) 1f else 0f).coerceIn(0f, 1f)
        drawSortBucket(rc.translate(0f, hop), col, laugh) }
    }
    for (b in m.balls.sortedBy { it.finger >= 0 }) if (!b.inside) {
      val held = b.finger >= 0; val c = Offset(b.x, b.y + if (!held && b.hopAt < 0f) sin(mt * 2f + b.slot) * r * 0.06f else 0f)
      rotate(if (b.hopAt >= 0f) (mt - b.hopAt) * 500f else 0f, c) { drawSortBall(b.color, c, r * pop * if (held) 1.12f else 1f) }
    }
    m.parts.draw(this)
  }
}
