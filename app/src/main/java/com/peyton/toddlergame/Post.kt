package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.*
import kotlin.random.Random

internal enum class Shape(val color: Color) { CIRCLE(Color(0xFFFF5D5D)), SQUARE(Color(0xFF3FA9F5)), TRIANGLE(Color(0xFF45C46B)), STAR(Color(0xFFFFC928)), HEART(Color(0xFFF15BB5)) }
internal class Parcel(val shape: Shape, val slot: Int) { var x = 0f; var y = 0f; var gx = 0f; var gy = 0f; var finger = -1L; var travel = 0f
  /** Sliding into its hole since then, from where it was let go. */
  var postAt: Float? = null; var fx = 0f; var fy = 0f; var inside = false; var wiggleAt = -10f }

/** Shape post box (v16, PostTest): blocks and a box with a hole for each shape. A block let go near its own hole slides in with a clunk; at
 *  another hole it doesn't fit, wobbles and floats back while its own hole glows. A tap posts it by itself. When everything is in, a friend
 *  comes out with the post. Two holes, then three, then four, and five for older children. */
internal class PostModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  companion object { const val PIECES = 4; const val SLIDE = 0.4f; const val PARTY = 3.2f; const val SNAP = 0.95f; const val REACH = 0.7f; const val TAP_TRAVEL = 0.3f; const val IDLE = 8f; const val GLOW = 1.8f }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  var round = 0; private set; var roundAt = 0f; private set
  var holes: List<Shape> = emptyList(); private set
  var parcels: List<Parcel> = emptyList(); private set
  val glowAt = FloatArray(Shape.entries.size) { -10f }; val thudAt = FloatArray(Shape.entries.size) { -10f }
  var friend = Critter.DOG; private set; var doneAt: Float? = null; private set
  var box = Rect.Zero; private set; private var tray = Rect.Zero; private var holeRects: List<Rect> = emptyList(); private var homes: List<Rect> = emptyList()
  val parts = Particles(200); internal val tune = TuneBits(sink)
  private val bag = Bag(Critter.entries.toList(), rnd); private val fold = FoldWatch(); private val guide = Guide(); private var lastTouch = 0f; private var lastHint = 0f

  fun count() = if (PlayOptions.adaptive) Ages.most(2 + guide.level.coerceAtMost(3)) else Ages.steps(round, 2, 2, 4) + Ages.extra(round)
  /** Half the size of a block, in the tray and in the box alike: it has to look as if it fits. */
  var r = 1f; private set
  fun hole(i: Int) = holeRects.getOrNull(i)?.center ?: box.center
  fun home(slot: Int) = homes.getOrNull(slot)?.center ?: tray.center

  fun resize(width: Float, height: Float) {
    if (!(width >= 2f && height >= 2f)) return
    if (width == w && height == h) return
    w = width; h = height
    if (parcels.isEmpty()) next() else lay()
    fold.check(w, h) { kx, ky, _ -> for (p in parcels) { p.x *= kx; p.y *= ky; p.fx *= kx; p.fy *= ky } }
    for (p in parcels) if (p.finger < 0 && p.postAt == null) { val c = home(p.slot); p.x = c.x; p.y = c.y }
  }
  private fun lay() {
    val wide = w > h
    if (wide) { val bw = min(w * 0.42f, h * 0.95f); val bh = min(h * 0.72f, bw * 1.05f); box = Rect(w * 0.27f - bw / 2 + w * 0.02f, h * 0.95f - bh, w * 0.27f + bw / 2 + w * 0.02f, h * 0.95f); tray = Rect(w * 0.54f, h * 0.06f, w * 0.98f, h * 0.96f) }
    else { val bw = min(w * 0.8f, h * 0.46f); val bh = min(h * 0.4f, bw * 0.95f); box = Rect(w / 2 - bw / 2, h * 0.56f - bh, w / 2 + bw / 2, h * 0.56f); tray = Rect(w * 0.03f, h * 0.6f, w * 0.97f, h * 0.98f) }
    val g = box.width * 0.05f; val face = Rect(box.left, box.top + box.height * 0.12f, box.right, box.bottom - box.height * 0.04f)
    holeRects = Layout.grid(holes.size, face.width, face.height, g, square = true, tidy = false).map { it.translate(face.left, face.top) }
    homes = Layout.grid(parcels.size.coerceAtLeast(1), tray.width, tray.height, g, square = true, tidy = true).map { it.translate(tray.left, tray.top) }
    r = min(holeRects.minOf { it.width } * 0.4f, homes.minOf { it.width } * 0.42f).coerceAtMost(min(w, h) * 0.13f)
  }
  private fun next() {
    val n = count().coerceIn(2, Shape.entries.size); holes = Shape.entries.shuffled(rnd).take(n)
    val all = (holes + List(max(0, PIECES - n)) { holes[it % n] }).shuffled(rnd); parcels = all.mapIndexed { i, s -> Parcel(s, i) }
    lay(); for (p in parcels) { val c = home(p.slot); p.x = c.x; p.y = c.y }
    friend = bag.next(); doneAt = null; roundAt = t; lastHint = t; lastTouch = t
  }
  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt); tune.step(dt); if (parcels.isEmpty()) return
    val k = 1f - exp(-9f * dt)
    for (p in parcels) { val at = p.postAt
      if (at != null) { if (p.inside) continue; val e = ((t - at) / SLIDE).coerceIn(0f, 1f); val to = hole(holes.indexOf(p.shape)); p.x = p.fx + (to.x - p.fx) * e; p.y = p.fy + (to.y - p.fy) * e - sin(e * PI.toFloat()) * r * 0.8f; if (e >= 1f) land(p) }
      else if (p.finger < 0) { val c = home(p.slot); p.x += (c.x - p.x) * k; p.y += (c.y - p.y) * k } }
    doneAt?.let { if (t - it >= PARTY) { round++; next() } }
    if (doneAt == null && t - max(lastTouch, lastHint) > IDLE) { lastHint = t; parcels.firstOrNull { it.postAt == null }?.let { it.wiggleAt = t; glowAt[it.shape.ordinal] = t } }
  }
  private fun land(p: Parcel) {
    p.inside = true; val i = holes.indexOf(p.shape); thudAt[p.shape.ordinal] = t; val c = hole(i); val n = parcels.count { it.inside }
    sink.play(Sfx.tom, 0.45f); sink.play(Sfx.comboNotes[(n * 2 - 1).coerceIn(0, Sfx.comboNotes.size - 1)], 0.45f); sink.haptic(true)
    parts.burst(c.x, c.y, 12, listOf(p.shape.color, Color.White, Pal.sun), kind = 1, speed = r * 6f, size = r * 0.18f, up = r * 2.5f, decay = 1f)
    if (n == parcels.size) { doneAt = t; sink.play(Sfx.twinkle, 0.3f); sink.animal(friend, 0.9f, 500); tune.next(); if (sink === GameSound) Finds.award?.invoke("post") }
  }
  private fun post(p: Parcel) { p.postAt = t; p.fx = p.x; p.fy = p.y }
  fun down(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t
    if (doneAt != null) { if (box.inflate(r).contains(p)) { sink.play(Sfx.giggle, 0.3f); sink.haptic() }; return }
    val q = parcels.filter { it.postAt == null && it.finger < 0 }.minByOrNull { hypot(it.x - p.x, it.y - p.y) }?.takeIf { hypot(it.x - p.x, it.y - p.y) < r * (1f + REACH) * Ease.reach }
    if (q != null) { q.finger = id; q.gx = q.x - p.x; q.gy = q.y - p.y; q.travel = 0f; sink.play(Sfx.plip, 0.4f); sink.haptic(); return }
    // a hole that is touched knocks, and shows which blocks belong there
    val i = holeRects.indices.minByOrNull { (hole(it) - p).getDistance() } ?: return
    if (box.contains(p) && t - thudAt[holes[i].ordinal] > 0.25f) { thudAt[holes[i].ordinal] = t; sink.play(Sfx.boings[i.coerceAtMost(4)], 0.35f); sink.haptic(); parcels.filter { it.shape == holes[i] && it.postAt == null }.forEach { it.wiggleAt = t } }
  }
  fun move(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t; val q = parcels.firstOrNull { it.finger == id } ?: return
    val nx = (p.x + q.gx).coerceIn(0f, w); val ny = (p.y + q.gy).coerceIn(0f, h); q.travel += hypot(nx - q.x, ny - q.y); q.x = nx; q.y = ny
  }
  fun up(id: Long) {
    lastTouch = t; val q = parcels.firstOrNull { it.finger == id } ?: return
    q.finger = -1L; val own = holes.indexOf(q.shape); val here = Offset(q.x, q.y); fun off(i: Int) = (hole(i) - here).getDistance() / (r * 2f)
    val near = holes.indices.minByOrNull { off(it) }!!
    when {
      q.travel < r * TAP_TRAVEL -> { sink.play(Sfx.wheee, 0.22f); post(q) }
      // her own hole wins a drop between two
      off(own) < SNAP && off(own) < off(near) * 1.5f + 0.05f -> { guide.hit(true); post(q) }
      box.inflate(r * 0.5f).contains(here) -> { guide.hit(false); q.wiggleAt = t; thudAt[holes[near].ordinal] = t; glowAt[q.shape.ordinal] = t; sink.play(Sfx.boing, 0.35f); sink.haptic() }
      else -> { sink.play(Sfx.swish, 0.3f); glowAt[q.shape.ordinal] = t }
    }
  }
}

internal fun shapePath(p: Path, s: Shape, c: Offset, r: Float): Path = p.apply { when (s) {
  Shape.CIRCLE -> addOval(Rect(c, r)); Shape.SQUARE -> addRoundRect(RoundRect(Rect(c, r * 0.88f), CornerRadius(r * 0.16f)))
  Shape.TRIANGLE -> { moveTo(c.x, c.y - r * 1.02f); lineTo(c.x + r * 1.04f, c.y + r * 0.78f); lineTo(c.x - r * 1.04f, c.y + r * 0.78f); close() }
  Shape.STAR -> { for (i in 0 until 10) { val q = if (i % 2 == 0) r * 1.12f else r * 0.56f; val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5; if (i == 0) moveTo(c.x + cos(a) * q, c.y + sin(a) * q) else lineTo(c.x + cos(a) * q, c.y + sin(a) * q) }; close() }
  Shape.HEART -> { val q = r * 0.98f; moveTo(c.x, c.y + q * 0.95f); cubicTo(c.x - q * 1.7f, c.y - q * 0.15f, c.x - q * 0.7f, c.y - q * 1.45f, c.x, c.y - q * 0.45f); cubicTo(c.x + q * 0.7f, c.y - q * 1.45f, c.x + q * 1.7f, c.y - q * 0.15f, c.x, c.y + q * 0.95f); close() } } }

/** A chunky wooden block with a face. */
internal fun DrawScope.drawParcel(s: Shape, c: Offset, r: Float, held: Boolean = false) {
  drawPath(shapePath(tmpPath(), s, c + Offset(0f, r * (if (held) 0.22f else 0.12f)), r), s.color.darken(0.28f)); drawPath(shapePath(tmpPath(), s, c, r), s.color)
  drawPath(shapePath(tmpPath(), s, c, r * 0.8f), Color.White.copy(alpha = 0.2f)); val f = c + Offset(0f, if (s == Shape.TRIANGLE) r * 0.28f else 0f)
  for (d in listOf(-1f, 1f)) drawCircle(Pal.ink, r * 0.085f, f + Offset(d * r * 0.24f, -r * 0.06f)); drawArc(Pal.ink, 20f, 140f, false, f - Offset(r * 0.2f, r * 0.06f), Size(r * 0.4f, r * 0.32f), style = Stroke(r * 0.07f, cap = StrokeCap.Round))
}

@Composable fun PostScreen() = PostScreenFor(remember { PostModel() })

@Composable internal fun PostScreenFor(m: PostModel) {
  val time = rememberTicker { dt, _ -> m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat()) }
    .multiTouch(Unit, onDown = { id, p -> m.down(id, p) }, onMove = { id, p -> m.move(id, p) }, onUp = { m.up(it) })) {
    m.resize(size.width, size.height)
    val t = time.value; val mt = m.t; val r = m.r; val b = m.box; val (c1, c2) = MODE_BG.getValue(Mode.POST); modeBackdrop(c1, c2, t); val done = m.doneAt?.let { mt - it } ?: -1f
    val red = Color(0xFFE5484D); val out = if (done >= 0f) (done / 0.4f).coerceAtMost(1f).let { it * it * (3 - 2 * it) } else 0f; val s = b.width
    drawOval(Pal.shadow.copy(alpha = 0.15f), Offset(b.left - s * 0.03f, b.bottom - s * 0.035f), Size(s * 1.06f, s * 0.09f))
    // the friend with the post comes up behind the box
    if (out > 0f) { val c = Offset(b.center.x, b.top + s * 0.1f - s * 0.24f * out); val talk = if (done in 0.5f..0.5f + AnimalSounds.talkSecs(m.friend)) 0.4f + 0.3f * abs(sin(done * 11f)) else 0f
      rotate(sin(done * 6f) * 5f, c) { drawCritter(m.friend, c, s * 0.17f, Offset(0f, 0.4f), 0f, talk); val e = Rect(c + Offset(s * 0.26f, s * 0.02f), s * 0.09f); clayRect(Rect(e.left, e.top + s * 0.025f, e.right, e.bottom - s * 0.025f), s * 0.015f, Color.White, 0.3f); drawHeart(e.center, s * 0.035f, Pal.coral) } }
    clayRect(b, s * 0.09f, red); clayRect(Rect(b.left - s * 0.03f, b.top - s * 0.02f, b.right + s * 0.03f, b.top + s * 0.075f), s * 0.035f, red.lighten(0.12f), 0.4f)
    m.holes.forEachIndexed { i, sh -> val c = m.hole(i); val g = mt - m.glowAt[sh.ordinal]; val th = mt - m.thudAt[sh.ordinal]; val k = 1f + if (th in 0f..0.5f) 0.08f * exp(-th * 7f) * sin(th * 30f) else 0f
      if (g in 0f..PostModel.GLOW) { val a = sin(g / PostModel.GLOW * PI.toFloat()); drawPath(shapePath(tmpPath(), sh, c, r * 1.42f), Pal.sun.copy(alpha = a)) }
      drawPath(shapePath(tmpPath(), sh, c, r * 1.2f * k), red.lighten(0.35f)); drawPath(shapePath(tmpPath(), sh, c, r * 1.08f * k), Color(0xFF6A1F2B)) }
    val pop = min(1f, (mt - m.roundAt) * 3.5f).coerceAtLeast(0.01f)
    for (p in m.parcels.sortedBy { it.finger >= 0 }) if (!p.inside) { val c = Offset(p.x, p.y); val held = p.finger >= 0; val wi = mt - p.wiggleAt; val e = p.postAt?.let { ((mt - it) / PostModel.SLIDE).coerceIn(0f, 1f) } ?: 0f
      val turn = (if (wi in 0f..0.6f) sin(wi * 34f) * 10f * (1f - wi / 0.6f) else 0f) + if (!held && p.postAt == null) sin(mt * 1.6f + p.slot) * 2.5f else 0f
      rotate(turn, c) { drawParcel(p.shape, c, r * pop * (if (held) 1.1f else 1f) * (1f - 0.35f * max(0f, e - 0.7f) / 0.3f), held) } }
    m.parts.draw(this)
    if (m.round == 0 && m.parcels.none { it.postAt != null || it.finger >= 0 } && mt > 2.5f) m.parcels.firstOrNull()?.let { p -> val k = (mt * 0.45f % 1.3f).coerceAtMost(1f); val e = k * k * (3 - 2 * k); val a = Offset(p.x, p.y); drawHand(a + (m.hole(m.holes.indexOf(p.shape)) - a) * e, size.minDimension * 0.055f, if (k < 1f) 1f else 0f) }
  }
}
