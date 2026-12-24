package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.*
import kotlin.random.Random

/** A blob of paint. [mix] says which of the three paints are in it: 1 red, 2 yellow, 4 blue. */
internal class Blob(val mix: Int, var x: Float, var y: Float) { var vx = 0f; var vy = 0f; var finger = -1L; var gx = 0f; var gy = 0f; var bornAt = 0f; var travel = 0f; val count get() = Integer.bitCount(mix) }

/** Color mixing in Paint (v14.8, MixTest): red, yellow and blue blobs of paint. Push two together and they squish into one new color, and
 *  something in that color comes to look: a carrot, a frog, a balloon, or a muddy monkey for all three. A tap on a mixed blob, or a quiet
 *  while, lets it wobble apart again, so there is always something to mix. */
internal class MixModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  companion object {
    const val R = 0.13f; const val LOOK = 3.2f; const val APART = 9f; const val IDLE = 7f; const val YOUNG = 0.5f
    fun color(mix: Int) = when (mix) { 1 -> Color(0xFFF2413B); 2 -> Color(0xFFFFD21F); 4 -> Color(0xFF2F7DF0); 3 -> Color(0xFFFF8A1F); 5 -> Color(0xFF9348D6); 6 -> Color(0xFF3DBB55); else -> Color(0xFF9A6238) }
    /** The note of each color, low to high as more paint goes in. */
    fun note(mix: Int) = when (mix) { 1 -> 0; 2 -> 2; 4 -> 4; 3 -> 5; 5 -> 6; 6 -> 7; else -> 3 }
  }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  val blobs = ArrayList<Blob>()
  /** The color that was just made, and when. */
  var made = 0; private set; var madeAt = -10f; private set
  var lastTouch = 0f; private set
  val parts = Particles(160)
  private val fold = FoldWatch(); private var top = 0f

  val m get() = min(w, h)
  fun r(b: Blob) = m * R * sqrt(b.count.toFloat()).coerceAtMost(1.6f)
  private fun home(i: Int) = Offset(w * (0.22f + 0.28f * i), h * (if (i == 1) 0.72f else 0.6f))

  fun resize(width: Float, height: Float, top: Float = 0f) {
    if (!(width >= 2f && height >= 2f)) return
    w = width; h = height; this.top = top
    if (blobs.isEmpty()) for (i in 0..2) blobs += Blob(1 shl i, home(i).x, home(i).y)
    fold.check(w, h) { kx, ky, _ -> for (b in blobs) { b.x *= kx; b.y *= ky; b.vx = 0f; b.vy = 0f; keep(b) } }
  }
  private fun keep(b: Blob) { val q = r(b); b.x = b.x.coerceIn(q, max(q, w - q)); b.y = b.y.coerceIn(min(top + q, h / 2), max(h / 2, h - q)) }

  private fun merge(a: Blob, b: Blob) {
    val c = Blob(a.mix or b.mix, (a.x + b.x) / 2, (a.y + b.y) / 2).apply { bornAt = t; val f = if (a.finger >= 0) a else b; if (f.finger >= 0) { finger = f.finger; gx = 0f; gy = 0f } }
    blobs.remove(a); blobs.remove(b); blobs += c; keep(c); made = c.mix; madeAt = t
    sink.play(Sfx.plops[c.count - 1], 0.6f); sink.play(Sfx.xylo[note(c.mix)], 0.5f); sink.haptic(true)
    when (c.mix) { 6 -> sink.animal(Critter.FROG, 0.7f, 350); 7 -> { sink.play(Sfx.giggle, 0.35f); sink.animal(Critter.MONKEY, 0.7f, 350) }; 3 -> sink.play(Sfx.crunch, 0.25f); else -> sink.play(Sfx.twinkle, 0.3f) }
    parts.burst(c.x, c.y, 18, listOf(color(a.mix), color(b.mix), color(c.mix)), speed = m * 0.8f, size = m * 0.02f, up = m * 0.3f, decay = 1.2f)
    if (sink === GameSound) Finds.award?.invoke("mix")
  }
  private fun split(b: Blob) {
    if (b.count < 2) return
    blobs.remove(b); val one = (0..2).filter { b.mix and (1 shl it) != 0 }; val a0 = rnd.nextFloat() * 6.28f
    one.forEachIndexed { i, k -> val a = a0 + i * 2 * PI.toFloat() / one.size; val d = r(b) * 0.9f
      blobs += Blob(1 shl k, b.x + cos(a) * d, b.y + sin(a) * d).apply { bornAt = t; vx = cos(a) * m * 1.6f; vy = sin(a) * m * 1.6f; keep(this) } }
    sink.play(Sfx.boing, 0.35f); sink.play(Sfx.bubblePop, 0.4f); sink.haptic()
  }

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.05f) else 0f
    t += dt; parts.step(dt)
    for (b in blobs) if (b.finger < 0) { b.x += b.vx * dt; b.y += b.vy * dt; val k = exp(-4f * dt); b.vx *= k; b.vy *= k; keep(b) }
    // one squish at a time; freshly split blobs need a moment before they stick again
    for (i in blobs.indices) for (j in i + 1 until blobs.size) { val a = blobs[i]; val b = blobs[j]
      if (t - a.bornAt < YOUNG && a.bornAt > 0f || t - b.bornAt < YOUNG && b.bornAt > 0f) { apart(a, b, dt); continue }
      if (hypot(a.x - b.x, a.y - b.y) < (r(a) + r(b)) * 0.82f && (a.finger >= 0 || b.finger >= 0)) { merge(a, b); return }
      if (a.finger < 0 && b.finger < 0) apart(a, b, dt) }
    blobs.firstOrNull { it.count > 1 && it.finger < 0 && t - max(it.bornAt, lastTouch) > APART }?.let { split(it) }
  }
  /** Resting blobs drift out of each other instead of overlapping. */
  private fun apart(a: Blob, b: Blob, dt: Float) {
    val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy).coerceAtLeast(1f); val want = (r(a) + r(b)) * 1.12f; if (d >= want) return
    val p = (want - d) * min(1f, dt * 6f) / 2; if (a.finger < 0) { a.x -= dx / d * p; a.y -= dy / d * p; keep(a) }; if (b.finger < 0) { b.x += dx / d * p; b.y += dy / d * p; keep(b) }
  }

  fun down(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t
    val b = blobs.filter { it.finger < 0 }.minByOrNull { hypot(it.x - p.x, it.y - p.y) / r(it) }?.takeIf { hypot(it.x - p.x, it.y - p.y) < r(it) * 1.35f } ?: return
    b.finger = id; b.gx = b.x - p.x; b.gy = b.y - p.y; b.travel = 0f; b.vx = 0f; b.vy = 0f; sink.play(Sfx.xylo[note(b.mix)], 0.4f); sink.haptic()
  }
  fun move(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t; val b = blobs.firstOrNull { it.finger == id } ?: return
    val x = b.x; val y = b.y; b.x = p.x + b.gx; b.y = p.y + b.gy; keep(b); b.travel += hypot(b.x - x, b.y - y)
  }
  fun up(id: Long) {
    lastTouch = t; val b = blobs.firstOrNull { it.finger == id } ?: return
    b.finger = -1L; if (b.travel < m * 0.03f && b.count > 1 && t - b.bornAt > YOUNG) split(b)
  }
  fun drop() { for (b in blobs) b.finger = -1L }
}

private fun DrawScope.drawPaintBlob(c: Offset, r: Float, col: Color, t: Float, seed: Float) {
  val p = tmpPath(); val n = 8
  // a wobbly circle through soft curves
  fun at(i: Int): Offset { val a = i * 2 * PI.toFloat() / n; val rr = r * (1.05f + 0.045f * sin(t * 2.2f + i * 1.9f + seed)); return c + Offset(cos(a), sin(a)) * rr }
  val first = (at(0) + at(1)) / 2f; p.moveTo(first.x, first.y)
  for (i in 1..n) { val q = at(i % n); val e = (at(i % n) + at((i + 1) % n)) / 2f; p.quadraticBezierTo(q.x, q.y, e.x, e.y) }
  p.close(); drawPath(p, col); drawCircle(softRadial(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent), c - Offset(r * 0.35f, r * 0.4f), r * 0.9f), r * 0.9f, c - Offset(r * 0.05f, r * 0.05f))
  drawOval(Color.White.copy(alpha = 0.55f), c - Offset(r * 0.6f, r * 0.68f), Size(r * 0.45f, r * 0.26f))
}

internal fun DrawScope.drawMixing(m: MixModel) {
  val t = m.t; val mm = m.m
  modeBackdrop(Color(0xFFFFFBF0), Color(0xFFF3E9DC), t, calm = true)
  // a wooden palette
  drawOval(Color(0xFFD9AE7C), Offset(size.width * 0.04f, size.height * 0.33f), Size(size.width * 0.92f, size.height * 0.62f)); drawOval(Color(0xFFE9C497), Offset(size.width * 0.05f, size.height * 0.325f), Size(size.width * 0.9f, size.height * 0.6f))
  // two close blobs reach for each other
  for (i in m.blobs.indices) for (j in i + 1 until m.blobs.size) { val a = m.blobs[i]; val b = m.blobs[j]; val d = hypot(a.x - b.x, a.y - b.y); val reach = (m.r(a) + m.r(b)) * 1.35f
    if (d < reach && (a.finger >= 0 || b.finger >= 0)) { val k = 1f - ((d - reach * 0.6f) / (reach * 0.4f)).coerceIn(0f, 1f); val mid = Offset((a.x + b.x) / 2, (a.y + b.y) / 2); val th = min(m.r(a), m.r(b)) * 0.9f * k
      drawLine(MixModel.color(a.mix), Offset(a.x, a.y), mid, th); drawLine(MixModel.color(b.mix), mid, Offset(b.x, b.y), th) } }
  for (b in m.blobs.sortedBy { it.finger >= 0 }) { val age = if (b.bornAt > 0f) t - b.bornAt else 9f; val sq = if (age < 0.9f) 0.22f * exp(-age * 5f) * sin(age * 22f) else 0f
    val c = Offset(b.x, b.y); scale(1f + sq, 1f - sq, c) { drawPaintBlob(c, m.r(b) * if (b.finger >= 0) 1.06f else 1f, MixModel.color(b.mix), t, b.mix.toFloat()) } }
  // something in the new color looks in from the top
  val a = t - m.madeAt
  if (a in 0f..MixModel.LOOK) { val k = min(1f, a * 3f) * min(1f, (MixModel.LOOK - a) * 3f); val s = mm * 0.12f; val c = Offset(size.width / 2, size.height * 0.17f + (1 - k) * -size.height * 0.35f + sin(t * 5f) * s * 0.06f)
    drawCircle(Color.White.copy(alpha = 0.8f * k), s * 1.5f, c)
    when (m.made) { 3 -> drawFood(FoodKind.CARROT, c, s, sin(t * 4f) * 8f); 5 -> drawBalloon(c - Offset(0f, s * 0.2f), s * 0.8f, MixModel.color(5), t, 0f, 0); 6 -> drawCritter(Critter.FROG, c, s * 0.95f, Offset(0f, 0.5f), 0f, 0.6f); else -> drawCritter(Critter.MONKEY, c, s * 0.9f, Offset(0f, 0.5f), 0f, 0.7f) } }
  m.parts.draw(this)
  if (t - m.lastTouch > MixModel.IDLE) { val b = m.blobs.first(); val o = m.blobs.getOrNull(1); if (o != null) { val k = (t * 0.6f) % 1f; drawHand(Offset(b.x + (o.x - b.x) * k, b.y + (o.y - b.y) * k), mm * 0.06f, 1f) } }
}

/** The round button that switches between drawing and mixing: two blobs meeting, or a rainbow squiggle to go back. */
internal fun DrawScope.drawMixButton(rc: Rect, mixing: Boolean, t: Float) {
  val c = rc.center; val r = rc.width / 2; clayCircle(c, r, Color.White.copy(alpha = 0.92f))
  if (mixing) { var prev: Offset? = null; for (i in 0..16) { val p = c + Offset(r * (-0.6f + 1.2f * i / 16f), sin(i * 0.6f + t * 2f) * r * 0.3f); prev?.let { drawLine(Color.hsv(i * 20f, 0.8f, 1f), it, p, r * 0.17f, androidx.compose.ui.graphics.StrokeCap.Round) }; prev = p } }
  else { val d = r * (0.3f + 0.08f * sin(t * 2f)); drawCircle(MixModel.color(1), r * 0.36f, c - Offset(d, 0f)); drawCircle(MixModel.color(2), r * 0.36f, c + Offset(d, 0f)); drawOval(MixModel.color(3), c - Offset(r * 0.13f, r * 0.26f), Size(r * 0.26f, r * 0.52f)) }
}
