package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.*
import kotlin.random.Random

/** A place at the table: [cup] how full (0..1), [cake] whether a slice lies on the plate. The first one is hers. */
internal class Seat(val k: Critter?) {
  var cup = 0f; var filling = false; var cake = false; var drinks = 0; var bites = 0
  var pourAt = -10f; var sipAt = -10f; var cakeAt = -10f; var biteAt = -10f
}

/** Tea party (v15, TeaTest): three friends and a place for her. A tap on an empty cup pours tea, a tap on the cake shares it out ("one for
 *  you, one for me"), a tap on a full cup or a slice (or on the friend) and it is enjoyed. The teapot can also be carried from cup to cup.
 *  When everyone has had tea and cake there is a cheer and new friends come. Any order is fine. */
internal class TeaModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  companion object { const val SEATS = 4; const val POUR = 1.1f; const val SIP = 0.9f; const val CHEER = 3.2f; const val IDLE = 8f; const val FLY = 0.5f }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  private val bag = Bag(Critter.entries.filter { it !in listOf(Critter.TURKEY, Critter.ROOSTER) }, rnd)
  var seats: List<Seat> = emptyList(); private set
  var partyAt = 0f; private set; var cheerAt: Float? = null; private set
  /** The teapot: where it is and whose finger carries it. */
  var pot = Offset.Zero; private set; private var potFinger = -1L; private var potFrom = Offset.Zero; private var potMoved = false
  /** The cup the pot is standing over by itself, or -1. */
  var pouring = -1; private set
  var hintAt = -10f; private set; private var lastTouch = 0f
  var slices = 0; private set
  val parts = Particles(200)
  private val fold = FoldWatch(); internal val tune = TuneBits(sink)

  val m get() = min(w, h)
  val wide get() = w > h
  /** Size of a cup; faces are as big as fits. */
  val s get() = if (wide) min(w * 0.095f, h * 0.17f) else min(w * 0.17f, h * 0.085f)
  /** Friends sit along the far side of the table, she sits at the near side. */
  fun face(i: Int) = if (wide) Offset(w * (0.2f + 0.3f * (i - 1)), h * 0.27f) else Offset(w * (0.19f + 0.29f * (i - 1)), h * 0.24f)
  val faceR get() = if (wide) min(w * 0.1f, h * 0.165f) else min(w * 0.115f, h * 0.085f)
  val table get() = Rect(w * 0.02f, h * (if (wide) 0.42f else 0.33f), w * 0.98f, h * 0.98f)
  fun cup(i: Int) = if (i == 0) Offset(w * (if (wide) 0.4f else 0.3f), h * (if (wide) 0.86f else 0.84f)) else if (wide) Offset(face(i).x - s * 0.62f, h * 0.52f) else Offset(face(i).x, h * 0.4f)
  fun plate(i: Int) = if (i == 0) Offset(w * (if (wide) 0.58f else 0.7f), h * (if (wide) 0.86f else 0.84f)) else if (wide) Offset(face(i).x + s * 0.68f, h * 0.53f) else Offset(face(i).x, h * 0.4f + s * 1.12f)   // under the cup: there is no room beside it
  val cake get() = Offset(w * (if (wide) 0.62f else 0.68f), h * (if (wide) 0.68f else 0.62f))
  val potHome get() = Offset(w * (if (wide) 0.36f else 0.3f), h * (if (wide) 0.68f else 0.62f))

  fun resize(width: Float, height: Float) {
    if (!(width >= 2f && height >= 2f)) return
    w = width; h = height
    if (seats.isEmpty()) sit()
    fold.check(w, h) { _, _, _ -> potFinger = -1L; pot = if (pouring >= 0) spout(pouring) else potHome }
    if (pot == Offset.Zero) pot = potHome
  }
  private fun sit() { val ks = ArrayList<Critter>(); repeat(SEATS - 1) { ks += bag.next(ks) }; seats = listOf(Seat(null)) + ks.map { Seat(it) }; partyAt = t; cheerAt = null; slices = 0; lastTouch = t }
  /** Where the pot is held to pour into cup [i]. */
  private fun spout(i: Int) = cup(i) + Offset(s * 1.35f, -s * 1.15f)

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt); tune.step(dt)
    if (w == 0f) return
    val k = 1f - exp(-9f * dt)
    if (potFinger < 0) { val to = if (pouring >= 0) spout(pouring) else potHome; pot += (to - pot) * k }
    seats.forEachIndexed { i, e -> if (e.filling) { e.cup = min(1f, e.cup + dt / POUR); if (e.cup >= 1f) { e.filling = false; if (pouring == i) pouring = -1; sink.play(Sfx.plip, 0.4f); parts.burst(cup(i).x, cup(i).y - s * 0.4f, 5, listOf(Color.White), speed = s * 1.2f, size = s * 0.09f, up = s * 1.3f, decay = 0.9f) } }
      else if (e.cup > 0f && t - e.sipAt < SIP) e.cup = max(0f, e.cup - dt / SIP) else if (t - e.sipAt in SIP..SIP + 0.2f) e.cup = 0f }
    val c = cheerAt
    if (c == null) { if (seats.all { it.drinks > 0 && it.bites > 0 } && seats.all { t - it.sipAt > SIP && t - it.biteAt > 0.6f }) cheer() }
    else if (t - c >= CHEER) sit()
    if (cheerAt == null && t - max(lastTouch, hintAt) > IDLE) hintAt = t
  }
  private fun cheer() {
    cheerAt = t; sink.play(Sfx.twinkle, 0.35f); sink.play(Sfx.giggle, 0.35f); sink.haptic(true); tune.next()
    for (i in 1 until SEATS) parts.burst(face(i).x, face(i).y, 10, Pal.vivid, kind = 2, speed = m * 0.6f, size = m * 0.02f, up = m * 0.35f, decay = 0.7f)
    if (sink === GameSound) Finds.award?.invoke("tea")
  }
  fun pour(i: Int) { val e = seats[i]; if (e.filling || e.cup > 0.05f) return; e.filling = true; e.pourAt = t; if (potFinger < 0) pouring = i; sink.play(Sfx.pour, 0.5f); sink.haptic() }
  private fun sip(i: Int) { val e = seats[i]; if (e.filling || e.cup < 0.95f || t - e.sipAt < SIP) return; e.sipAt = t; e.drinks++; sink.play(Sfx.slurp, 0.5f); sink.haptic(); e.k?.let { if (e.drinks == 1) sink.animal(it, 0.6f, 900) } }
  private fun bite(i: Int) { val e = seats[i]; if (!e.cake || t - e.cakeAt < FLY) return; e.cake = false; e.biteAt = t; e.bites++; sink.play(Sfx.chomp, 0.45f); sink.haptic(); val p = plate(i); parts.burst(p.x, p.y, 7, listOf(Color(0xFFFFD9A0), Pal.pink), speed = s * 2f, size = s * 0.08f, up = s, decay = 1.3f) }
  /** The next plate without cake gets a slice: the friends first, then hers, and round again. */
  private fun share() { val order = listOf(1, 0, 2, 3); val i = order.firstOrNull { !seats[it].cake && seats[it].bites == 0 } ?: order.firstOrNull { !seats[it].cake } ?: run { sink.play(Sfx.boings[3], 0.25f); return }
    seats[i].cake = true; seats[i].cakeAt = t; slices++; sink.play(Sfx.xylo[(slices * 2) % 10], 0.45f); sink.haptic() }

  fun down(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || w == 0f) return
    lastTouch = t
    if (cheerAt != null) { sink.play(Sfx.bells[rnd.nextInt(10)], 0.3f); parts.burst(p.x, p.y, 5, Pal.vivid, kind = 1, speed = m * 0.4f, size = m * 0.018f, up = m * 0.2f, decay = 1f); return }
    // whichever thing is nearest, measured in its own size, so a finger between two still does something
    var best = 1.35f; var act: (() -> Unit)? = null
    fun near(c: Offset, r: Float, what: () -> Unit) { val d = (p - c).getDistance() / r; if (d < best) { best = d; act = what } }
    if (potFinger < 0 && pouring < 0) near(pot, s * 1.15f) { potFinger = id; potFrom = p; potMoved = false; sink.play(Sfx.plip, 0.4f); sink.haptic() }
    near(cake, s * 1.25f) { share() }
    for (i in seats.indices) { near(cup(i), s * 0.8f) { if (seats[i].cup > 0.05f) sip(i) else pour(i) }; near(plate(i), s * 0.8f) { if (seats[i].cake) bite(i) else share() }
      if (i > 0) near(face(i), faceR * 1.1f) { val e = seats[i]; if (e.cake && t - e.cakeAt >= FLY) bite(i) else if (e.cup >= 0.95f) sip(i) else sink.animal(e.k!!, 0.8f) } }
    act?.invoke() ?: sink.play(Sfx.plip, 0.2f)
  }
  fun move(id: Long, p: Offset) {
    if (id != potFinger || !p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t; if ((p - potFrom).getDistance() > s * 0.3f) potMoved = true
    pot = Offset(p.x.coerceIn(0f, w), p.y.coerceIn(0f, h))
    if (potMoved) { val tip = pot + Offset(-s * 1.1f, s * 0.7f); seats.indices.firstOrNull { seats[it].cup <= 0.05f && !seats[it].filling && min((tip - cup(it)).getDistance(), (pot - cup(it)).getDistance()) < s * 1.1f }?.let { pour(it) } }
  }
  fun up(id: Long) {
    if (id != potFinger) return
    potFinger = -1L; lastTouch = t
    if (!potMoved) seats.indices.sortedBy { if (it == 0) 1.5f else it.toFloat() }.firstOrNull { seats[it].cup <= 0.05f && !seats[it].filling }?.let { pour(it) }   // a tap on the pot fills the next cup
  }
}

internal fun DrawScope.drawTeapot(c: Offset, s: Float, tilt: Float) = rotate(tilt, c) {
  val col = Pal.sky; val dark = col.darken(0.15f)
  drawArc(dark, -90f, 180f, false, c + Offset(s * 0.35f, -s * 0.34f), Size(s * 0.75f, s * 0.7f), style = Stroke(s * 0.16f, cap = StrokeCap.Round))
  drawPath(tmpPath().apply { moveTo(c.x - s * 0.5f, c.y + s * 0.2f); quadraticTo(c.x - s * 0.95f, c.y + s * 0.1f, c.x - s * 1.1f, c.y - s * 0.38f); lineTo(c.x - s * 0.9f, c.y - s * 0.42f); quadraticTo(c.x - s * 0.8f, c.y - s * 0.1f, c.x - s * 0.5f, c.y - s * 0.12f); close() }, dark)
  drawOval(softRadial(listOf(col.lighten(0.35f), col, dark), c - Offset(s * 0.25f, s * 0.25f), s * 1.1f), c - Offset(s * 0.68f, s * 0.52f), Size(s * 1.36f, s * 1.1f))
  drawArc(col.lighten(0.2f), 180f, 180f, true, c + Offset(-s * 0.36f, -s * 0.68f), Size(s * 0.72f, s * 0.42f)); drawCircle(Pal.sun, s * 0.1f, c - Offset(0f, s * 0.72f)); drawHeart(c + Offset(0f, s * 0.04f), s * 0.17f, Color.White)
}
internal fun DrawScope.drawCup(c: Offset, s: Float, tea: Float, color: Color, t: Float) {
  drawOval(Pal.shadow.copy(alpha = 0.12f), c + Offset(-s * 0.55f, s * 0.24f), Size(s * 1.1f, s * 0.26f)); drawOval(Color.White, c + Offset(-s * 0.52f, s * 0.2f), Size(s * 1.04f, s * 0.24f))
  drawArc(color.darken(0.12f), -80f, 160f, false, c + Offset(s * 0.2f, -s * 0.2f), Size(s * 0.4f, s * 0.36f), style = Stroke(s * 0.09f))
  drawPath(tmpPath().apply { moveTo(c.x - s * 0.42f, c.y - s * 0.3f); quadraticTo(c.x - s * 0.36f, c.y + s * 0.32f, c.x, c.y + s * 0.32f); quadraticTo(c.x + s * 0.36f, c.y + s * 0.32f, c.x + s * 0.42f, c.y - s * 0.3f); close() }, color)
  drawOval(color.lighten(0.45f), c + Offset(-s * 0.42f, -s * 0.4f), Size(s * 0.84f, s * 0.22f))
  if (tea > 0.02f) { val k = 0.45f + 0.5f * tea; drawOval(Color(0xFFC9813F), c + Offset(-s * 0.38f * k, -s * 0.29f - s * 0.085f * k), Size(s * 0.76f * k, s * 0.17f * k)) }
  if (tea > 0.9f) for (i in -1..1) { val a = (t * 0.6f + i * 0.33f + 1f) % 1f; drawLine(Color.White.copy(alpha = 0.7f * (1 - a)), c + Offset(i * s * 0.16f, -s * (0.5f + 0.35f * a)), c + Offset(i * s * 0.16f + sin(t * 4f + i) * s * 0.06f, -s * (0.66f + 0.35f * a)), s * 0.05f, StrokeCap.Round) }
}
internal fun DrawScope.drawSlice(c: Offset, s: Float) {
  drawPath(tmpPath().apply { moveTo(c.x - s * 0.36f, c.y + s * 0.02f); lineTo(c.x + s * 0.34f, c.y - s * 0.16f); lineTo(c.x + s * 0.34f, c.y + s * 0.16f); lineTo(c.x - s * 0.36f, c.y + s * 0.2f); close() }, Color(0xFFFFD9A0))
  drawPath(tmpPath().apply { moveTo(c.x - s * 0.38f, c.y - s * 0.02f); lineTo(c.x + s * 0.36f, c.y - s * 0.26f); lineTo(c.x + s * 0.36f, c.y - s * 0.12f); lineTo(c.x - s * 0.38f, c.y + s * 0.07f); close() }, Pal.pink.lighten(0.25f)); drawCircle(Pal.coral, s * 0.09f, c + Offset(s * 0.2f, -s * 0.28f))
}
internal fun DrawScope.drawTeaCake(c: Offset, s: Float) {
  drawOval(Pal.shadow.copy(alpha = 0.14f), c + Offset(-s * 1.1f, s * 0.35f), Size(s * 2.2f, s * 0.5f)); drawOval(Color.White, c + Offset(-s * 1.05f, s * 0.25f), Size(s * 2.1f, s * 0.5f))
  drawRoundRect(Color(0xFFFFD9A0), c + Offset(-s * 0.8f, -s * 0.25f), Size(s * 1.6f, s * 0.78f), CornerRadius(s * 0.22f)); drawRoundRect(Color(0xFFFFF3E2), c + Offset(-s * 0.8f, s * 0.08f), Size(s * 1.6f, s * 0.12f)); drawOval(Pal.pink.lighten(0.25f), c + Offset(-s * 0.84f, -s * 0.55f), Size(s * 1.68f, s * 0.56f))
  for (i in 0 until 6) drawCircle(Pal.pink.lighten(0.25f), s * 0.12f, c + Offset(s * (-0.66f + 0.265f * i), -s * 0.12f + s * 0.1f * (i % 2))); for (i in 0 until 5) drawCircle(Pal.coral, s * 0.1f, c + Offset(s * (-0.56f + 0.28f * i), -s * (0.36f - 0.07f * (i % 2))))
}

@Composable
fun TeaScreen() = TeaScreenFor(remember { TeaModel() })

@Composable
internal fun TeaScreenFor(m: TeaModel) {
  val time = rememberTicker { dt, _ -> m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat()) }.multiTouch(Unit, onDown = { id, p -> m.down(id, p) }, onMove = { id, p -> m.move(id, p) }, onUp = { m.up(it) })) {
    m.resize(size.width, size.height)
    val t = time.value; val mt = m.t; val s = m.s; val cheer = m.cheerAt != null; val cols = listOf(Pal.sun, Pal.coral, Pal.mint, Pal.grape)
    modeBackdrop(Color(0xFFDDF6E3), Color(0xFFFFE8EF), t)
    // bunting
    for (i in 0 until 9) { val x = size.width * (i + 0.5f) / 9; val y = m.m * (0.02f + 0.035f * sin((i + 0.5f) / 9 * PI.toFloat())); val b = min(size.width / 22f, m.m * 0.05f); drawPath(tmpPath().apply { moveTo(x - b * 0.7f, y); lineTo(x + b * 0.7f, y); lineTo(x + sin(t * 2f + i) * b * 0.15f, y + b * 1.3f); close() }, RAINBOW[i % 8].lighten(0.2f)) }
    val pop = min(1f, (mt - m.partyAt) * 2.6f).coerceAtLeast(0.02f)
    for (i in 1 until TeaModel.SEATS) { val e = m.seats[i]; val f = m.face(i); val r = m.faceR; val sip = mt - e.sipAt < TeaModel.SIP; val eat = mt - e.biteAt < 0.7f; val hop = if (cheer) abs(sin(t * 6f + i)) * r * 0.25f else 0f
      scale(pop, pop, f + Offset(0f, r)) { drawOval(e.k!!.body.darken(0.08f), f + Offset(-r * 0.95f, r * 0.45f - hop), Size(r * 1.9f, r * 2f)); drawCritter(e.k, f - Offset(0f, hop), r, Offset(if (sip) -0.5f else sin(t * 0.7f + i) * 0.5f, 0.6f), if (sip || (t + i) % 3.5f < 0.14f) 1f else 0f, if (eat) abs(sin(t * 16f)) else if (sip) 0.35f else if (cheer) 0.8f else 0f) } }
    val tb = m.table; clayRect(tb, m.m * 0.1f, Color(0xFFFFFBF4)); drawRoundRect(Pal.pink.lighten(0.5f), tb.topLeft + Offset(m.m * 0.025f, m.m * 0.025f), Size(tb.width - m.m * 0.05f, tb.height - m.m * 0.05f), CornerRadius(m.m * 0.08f), style = Stroke(m.m * 0.012f))
    // her own place, with a heart mat
    val mat = Rect(min(m.cup(0).x, m.plate(0).x) - s * 1.05f, m.cup(0).y - s * 0.75f, max(m.cup(0).x, m.plate(0).x) + s * 1.05f, m.cup(0).y + s * 0.72f); clayRect(mat, s * 0.3f, Pal.sun.lighten(0.6f), 0.3f); drawHeart(mat.center, s * 0.2f, Pal.pink)
    drawTeaCake(m.cake, s)
    val hint = mt - m.hintAt < 2.6f
    m.seats.forEachIndexed { i, e -> val p = m.plate(i); val c = m.cup(i)
      drawOval(Pal.shadow.copy(alpha = 0.12f), p + Offset(-s * 0.56f, -s * 0.1f), Size(s * 1.12f, s * 0.5f)); drawOval(Color.White, p + Offset(-s * 0.55f, -s * 0.14f), Size(s * 1.1f, s * 0.48f)); drawOval(cols[i].copy(alpha = 0.6f), p + Offset(-s * 0.46f, -s * 0.09f), Size(s * 0.92f, s * 0.38f), style = Stroke(s * 0.04f))
      if (e.cake) { val k = ((mt - e.cakeAt) / TeaModel.FLY).coerceIn(0f, 1f); val o = m.cake + (p - m.cake) * k - Offset(0f, sin(k * PI.toFloat()) * m.m * 0.12f); drawSlice(o - Offset(0f, s * 0.05f), s) }
      // the friend's cup goes up to its mouth while it drinks
      val q = ((mt - e.sipAt) / TeaModel.SIP); val lift = if (q in 0f..1f) sin(q * PI.toFloat()) else 0f; val to = if (i == 0) c - Offset(0f, s * 0.7f) else m.face(i) + Offset(0f, m.faceR * 0.6f); val at = c + (to - c) * lift
      if (hint && e.drinks == 0 && !e.filling) drawCircle(softRadial(listOf(Pal.sun.copy(alpha = 0.8f), Color.Transparent), c, s), s, c)
      rotate(lift * 22f, at) { drawCup(at, s, e.cup, cols[i], t) } }
    val over = m.seats.indexOfFirst { it.filling }; val pots = m.pot
    if (over >= 0) { val c = m.cup(over); val tip = pots + Offset(-s * 1.12f, s * 0.12f); drawLine(Color(0xFFC9813F), tip, Offset(c.x, c.y - s * 0.28f), s * 0.09f, StrokeCap.Round) }
    drawTeapot(pots, s, if (over >= 0) -24f else sin(t * 1.5f) * 1.5f)
    m.parts.draw(this)
    if (hint) drawHand((if (m.seats.any { it.drinks == 0 && it.cup < 0.1f }) m.pot else m.cake) + Offset(s * 0.1f, s * 0.2f), m.m * 0.05f, abs(sin(t * 3f)))
  }
}
