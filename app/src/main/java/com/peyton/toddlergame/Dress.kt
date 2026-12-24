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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.*
import kotlin.random.Random

/** Where something is worn; one thing per place. */
internal enum class Wear { HEAD, EYES, NECK, FEET }
internal enum class Cloth(val wear: Wear) { PARTY(Wear.HEAD), CROWN(Wear.HEAD), STRAW(Wear.HEAD), ROUND(Wear.EYES), STARS(Wear.EYES), SCARF(Wear.NECK), RAIN(Wear.FEET), SNEAKERS(Wear.FEET) }
/** A piece of clothing: in the wardrobe at its place, in her hand, on its way, or worn. */
internal class Piece(val cloth: Cloth) { var x = 0f; var y = 0f; var gx = 0f; var gy = 0f; var finger = -1L; var travel = 0f; var worn = false; var wornAt = -10f }

/** Dress-up (v14.8, DressTest): hats, glasses, a scarf and boots for a friend in front of the mirror. Drop something anywhere near the friend and
 *  it goes on where it belongs; a tap sends it by itself. Any mix works, and something new in the same place swaps with the old. A tap on
 *  the friend makes it dance in whatever it wears; with every place filled it dances by itself, and then the next friend comes. */
internal class DressModel(private val sink: SoundSink = GameSound, rnd: Random = Random.Default) {
  companion object {
    const val DANCE = 4f; const val TWIRL = 1.8f; const val TAP_TRAVEL = 0.35f; const val IDLE = 7f
    val FRIENDS = listOf(Critter.DOG, Critter.CAT, Critter.PIG, Critter.MONKEY, Critter.COW, Critter.FROG, Critter.LION, Critter.DUCK, Critter.HORSE, Critter.SHEEP, Critter.ELEPHANT)
  }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  private val bag = Bag(FRIENDS, rnd)
  var friend = bag.next(); private set
  var friendAt = 0f; private set
  val pieces = Cloth.entries.map { Piece(it) }
  /** Dancing until then; [finale] = everything is on and the next friend comes after it. */
  var danceUntil = -1f; private set; var danceFrom = 0f; private set; var finale = false; private set
  var lastTouch = 0f; private set
  val parts = Particles(220)
  private var corner = 0f; private val fold = FoldWatch(); private var places: List<Rect> = emptyList()
  val dancing get() = t < danceUntil
  val worn get() = pieces.filter { it.worn }

  val m get() = min(w, h)
  val wide get() = w > h * 1.15f
  /** The friend's head radius and centre; the body hangs below it. */
  val r get() = if (wide) min(h * 0.165f, w * 0.12f) else min(w * 0.19f, h * 0.115f)
  val head get() = if (wide) Offset(w / 2, h * 0.4f) else Offset(w / 2, h * 0.27f)
  /** Size of a thing in the wardrobe. */
  var unit = 1f; private set
  fun place(c: Cloth): Offset = places.getOrNull(c.ordinal)?.center ?: Offset.Zero
  /** Where each kind sits on the friend. */
  fun spot(wear: Wear): Offset = head + when (wear) {
    // a frog's eyes sit on top of its head: glasses go up there, and the hat above them
    Wear.HEAD -> Offset(0f, -r * (if (friend == Critter.FROG) 1.38f else 0.95f)); Wear.EYES -> Offset(0f, -r * (if (friend == Critter.FROG) 0.74f else 0.12f)); Wear.NECK -> Offset(0f, r * 1.05f); Wear.FEET -> Offset(0f, r * 2.62f) }

  fun resize(width: Float, height: Float, corner: Float = 0f) {
    if (!(width >= 2f && height >= 2f)) return
    if (width == w && height == h && corner == this.corner) return
    w = width; h = height; this.corner = corner
    val n = pieces.size
    places = if (wide) { // half on each side, below the home button
      val side = (w / 2 - r * 1.7f); val top = corner * 0.9f; val g = m * 0.02f
      listOf(0f, w - side).flatMap { x -> Layout.grid(n / 2, side, h - top, g, square = true, tidy = true).map { it.translate(Offset(x, top)) } }
    } else { val top = head.y + r * 3.1f; Layout.grid(n, w, h - top, m * 0.02f, square = true, tidy = true).map { it.translate(Offset(0f, top)) } }
    unit = places.minOf { it.width }
    var first = false; fold.check(w, h) { kx, ky, _ -> first = true; for (p in pieces) if (p.finger >= 0) { p.x *= kx; p.y *= ky } }
    for (p in pieces) if (p.finger < 0) { val to = home(p); p.x = to.x; p.y = to.y }
    if (first) parts.list.clear()
  }
  fun home(p: Piece) = if (p.worn) spot(p.cloth.wear) else place(p.cloth)
  /** 0 in the wardrobe, 1 on the friend: things grow to the friend's size on the way. */
  fun near(p: Piece): Float { val a = place(p.cloth); val b = spot(p.cloth.wear); val d = (b - a).getDistance().coerceAtLeast(1f); return (1f - (b - Offset(p.x, p.y)).getDistance() / d).coerceIn(0f, 1f) }

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt)
    val k = 1f - exp(-10f * dt)
    for (p in pieces) if (p.finger < 0) { val to = home(p); p.x += (to.x - p.x) * k; p.y += (to.y - p.y) * k }
    if (finale && !dancing) { finale = false; pieces.forEach { it.worn = false }; friend = bag.next(); friendAt = t; sink.play(Sfx.whoosh, 0.25f); sink.animal(friend, 0.8f, 500) }
  }

  private fun putOn(p: Piece) {
    pieces.firstOrNull { it !== p && it.worn && it.cloth.wear == p.cloth.wear }?.worn = false   // swaps with what was there
    p.worn = true; p.wornAt = t; val n = worn.size; val c = spot(p.cloth.wear)
    sink.play(Sfx.xylo[(n * 2).coerceAtMost(9)], 0.45f); sink.play(Sfx.boings[2], 0.25f); sink.haptic(true)
    parts.burst(c.x, c.y, 12, kind = 1, speed = r * 5f, size = r * 0.13f, up = r * 1.5f, decay = 1f)
    if (n == Wear.entries.size) { finale = true; dance(DANCE); if (sink === GameSound) Finds.award?.invoke("dress") }
  }
  private fun dance(secs: Float) { danceFrom = t; danceUntil = t + secs; sink.play(Sfx.march, 0.4f); if (secs > TWIRL) sink.play(Sfx.giggle, 0.3f) }

  fun touchesFriend(p: Offset) = Rect(head.x - r * 1.5f, head.y - r * 1.5f, head.x + r * 1.5f, head.y + r * 3f).contains(p)
  fun down(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || places.isEmpty()) return
    lastTouch = t
    if (finale) return   // the big dance: enjoy it
    val free = pieces.filter { !it.worn && it.finger < 0 }.minByOrNull { hypot(it.x - p.x, it.y - p.y) }?.takeIf { hypot(it.x - p.x, it.y - p.y) < unit * 0.6f * Ease.reach }
    if (free != null) { free.finger = id; free.gx = free.x - p.x; free.gy = free.y - p.y; free.travel = 0f; sink.play(Sfx.plip, 0.35f); sink.haptic(); return }
    if (!touchesFriend(p) || dancing) return
    if (worn.isEmpty()) { sink.animal(friend, 0.85f); danceFrom = t; danceUntil = t + 0.8f } else { dance(TWIRL); sink.animal(friend, 0.8f, 300) }
    sink.haptic()
  }
  fun move(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t; val q = pieces.firstOrNull { it.finger == id } ?: return
    val nx = (p.x + q.gx).coerceIn(0f, w); val ny = (p.y + q.gy).coerceIn(0f, h); q.travel += hypot(nx - q.x, ny - q.y); q.x = nx; q.y = ny
  }
  fun up(id: Long) {
    lastTouch = t; val q = pieces.firstOrNull { it.finger == id } ?: return
    q.finger = -1L
    if (finale) return
    if (q.travel < unit * TAP_TRAVEL || touchesFriend(Offset(q.x, q.y))) putOn(q) else sink.play(Sfx.swish, 0.3f)
  }
}

/** [c] = the spot it is worn at, [r] = the head radius it is made for. */
internal fun DrawScope.drawCloth(k: Cloth, c: Offset, r: Float) {
  fun o(x: Float, y: Float) = c + Offset(x * r, y * r)
  when (k) {
    Cloth.PARTY -> { val tip = o(0f, -1.15f)
      drawPath(tmpPath().apply { moveTo(tip.x, tip.y); lineTo(c.x + r * 0.55f, c.y + r * 0.12f); quadraticTo(c.x, c.y + r * 0.3f, c.x - r * 0.55f, c.y + r * 0.12f); close() }, Pal.grape)
      for ((x, y, col) in listOf(Triple(-0.2f, -0.05f, Pal.sun), Triple(0.18f, -0.18f, Pal.mint), Triple(-0.04f, -0.5f, Pal.pink))) drawCircle(col, r * 0.1f, o(x, y))
      drawStar(tip, r * 0.24f, Pal.sun) }
    Cloth.CROWN -> { drawPath(tmpPath().apply { moveTo(c.x - r * 0.62f, c.y + r * 0.2f); lineTo(c.x - r * 0.72f, c.y - r * 0.55f); lineTo(c.x - r * 0.34f, c.y - r * 0.2f); lineTo(c.x, c.y - r * 0.75f)
        lineTo(c.x + r * 0.34f, c.y - r * 0.2f); lineTo(c.x + r * 0.72f, c.y - r * 0.55f); lineTo(c.x + r * 0.62f, c.y + r * 0.2f); close() }, Color(0xFFFFC933))
      drawRoundRect(Color(0xFFE8A413), o(-0.64f, 0.02f), Size(r * 1.28f, r * 0.24f), CornerRadius(r * 0.1f))
      for ((x, col) in listOf(-0.36f to Pal.coral, 0f to Pal.sky, 0.36f to Pal.mint)) drawCircle(col, r * 0.09f, o(x, 0.14f)); for ((x, y) in listOf(-0.72f to -0.55f, 0f to -0.75f, 0.72f to -0.55f)) drawCircle(Color.White, r * 0.1f, o(x, y)) }
    Cloth.STRAW -> { drawOval(Color(0xFFD9A441), o(-1.15f, -0.1f), Size(r * 2.3f, r * 0.5f)); drawOval(Color(0xFFF2C766), o(-1.12f, -0.14f), Size(r * 2.24f, r * 0.42f))
      drawRoundRect(Color(0xFFF2C766), o(-0.58f, -0.68f), Size(r * 1.16f, r * 0.78f), CornerRadius(r * 0.4f)); drawRoundRect(Pal.coral, o(-0.58f, -0.2f), Size(r * 1.16f, r * 0.2f), CornerRadius(r * 0.06f)) }
    Cloth.ROUND -> { drawLine(Pal.ink, o(-0.95f, -0.08f), o(-0.7f, 0f), r * 0.08f, StrokeCap.Round); drawLine(Pal.ink, o(0.95f, -0.08f), o(0.7f, 0f), r * 0.08f, StrokeCap.Round); drawLine(Pal.ink, o(-0.12f, -0.04f), o(0.12f, -0.04f), r * 0.09f)
      for (s in listOf(-1f, 1f)) { drawCircle(Color(0x6699E2FF), r * 0.3f, o(s * 0.4f, 0f)); drawCircle(Pal.coral, r * 0.3f, o(s * 0.4f, 0f), style = Stroke(r * 0.1f)) } }
    Cloth.STARS -> { drawLine(Pal.ink, o(-0.95f, -0.05f), o(0.95f, -0.05f), r * 0.07f, StrokeCap.Round)
      for (s in listOf(-1f, 1f)) { drawStar(o(s * 0.42f, 0f), r * 0.46f, Pal.sun); drawStar(o(s * 0.42f, 0f), r * 0.3f, Color(0xFF3B3F7A)); drawCircle(Color.White.copy(alpha = 0.7f), r * 0.05f, o(s * 0.42f - 0.08f, -0.08f)) } }
    Cloth.SCARF -> { rotate(8f, o(0.35f, 0.3f)) { drawRoundRect(Pal.coral.darken(0.12f), o(0.2f, 0.05f), Size(r * 0.36f, r * 0.95f), CornerRadius(r * 0.1f)); for (i in 0..2) drawRect(Color.White.copy(alpha = 0.85f), o(0.2f, 0.32f + 0.22f * i), Size(r * 0.36f, r * 0.09f)) }
      drawRoundRect(Pal.coral, o(-0.85f, -0.2f), Size(r * 1.7f, r * 0.42f), CornerRadius(r * 0.21f)); for (i in 0..5) drawLine(Color.White.copy(alpha = 0.85f), o(-0.6f + 0.24f * i, -0.18f), o(-0.66f + 0.24f * i, 0.2f), r * 0.07f) }
    Cloth.RAIN, Cloth.SNEAKERS -> for (s in listOf(-1f, 1f)) { val rain = k == Cloth.RAIN; val x = s * 0.46f
      if (rain) { drawRoundRect(Color(0xFFFFC928), o(x - 0.27f, -0.42f), Size(r * 0.54f, r * 0.72f), CornerRadius(r * 0.12f)); drawRoundRect(Color(0xFFFFC928), o(if (s < 0) x - 0.48f else x - 0.27f, -0.02f), Size(r * 0.75f, r * 0.36f), CornerRadius(r * 0.18f))
        drawRoundRect(Color(0xFFE79A12), o(x - 0.3f, -0.46f), Size(r * 0.6f, r * 0.14f), CornerRadius(r * 0.07f)) }
      else { drawRoundRect(Color(0xFF3FA9F5), o(if (s < 0) x - 0.48f else x - 0.27f, -0.12f), Size(r * 0.75f, r * 0.4f), CornerRadius(r * 0.18f)); drawRoundRect(Color(0xFF3FA9F5), o(x - 0.25f, -0.28f), Size(r * 0.5f, r * 0.4f), CornerRadius(r * 0.1f)) }
      drawRoundRect(if (rain) Color(0xFFE79A12) else Color.White, o(if (s < 0) x - 0.5f else x - 0.29f, 0.22f), Size(r * 0.79f, r * 0.13f), CornerRadius(r * 0.06f))
      if (!rain) drawStar(o(x, 0.02f), r * 0.13f, Color.White) }
  }
}
/** The middle of what [drawCloth] paints, so a thing can sit centred in the wardrobe. */
private fun Cloth.middle() = when (this) { Cloth.PARTY -> Offset(0f, -0.5f); Cloth.CROWN -> Offset(0f, -0.28f); Cloth.STRAW -> Offset(0f, -0.2f); Cloth.SCARF -> Offset(0f, 0.35f); Cloth.RAIN -> Offset(0f, -0.05f); else -> Offset.Zero }

private fun Cloth.shelf() = when (this) { Cloth.PARTY -> 0.42f; Cloth.CROWN, Cloth.RAIN, Cloth.SNEAKERS -> 0.46f; Cloth.ROUND, Cloth.STARS -> 0.45f; Cloth.SCARF -> 0.42f; Cloth.STRAW -> 0.37f }

@Composable
fun DressScreen() = DressScreenFor(remember { DressModel() })

@Composable
internal fun DressScreenFor(m: DressModel) {
  val corner = Layout.HOME_DP * LocalDensity.current.density
  val time = rememberTicker { dt, _ -> m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat(), corner) }
    .multiTouch(Unit, onDown = { id, p -> m.down(id, p) }, onMove = { id, p -> m.move(id, p) }, onUp = { m.up(it) })) {
    m.resize(size.width, size.height, corner)
    time.value; val t = m.t; val r = m.r; val hd = m.head; val body = m.friend.body
    modeBackdrop(Color(0xFFFFEAF3), Color(0xFFE3DCFF), t)
    // a round rug and a mirror-like glow behind the friend
    drawCircle(Color.White.copy(alpha = 0.55f), r * 2.35f, hd + Offset(0f, r * 0.75f)); drawOval(Color(0xFFBFA6F2).copy(alpha = 0.7f), Offset(hd.x - r * 2f, hd.y + r * 2.45f), Size(r * 4f, r * 0.85f))
    for (c in Cloth.entries) { val p = m.place(c); drawCircle(Color.White.copy(alpha = 0.9f), m.unit * 0.46f, p) }
    val d = t - m.danceFrom; val dancing = m.dancing; val beat = d * 7f
    val hop = if (dancing) -abs(sin(beat)) * r * 0.22f else 0f; val sway = if (dancing) sin(beat) * 7f else sin(t * 1.4f) * 1.2f
    val pop = ((t - m.friendAt) * 3f).coerceIn(0f, 1f); val floor = hd + Offset(0f, r * 2.9f)
    scale(0.4f + 0.6f * pop, 0.4f + 0.6f * pop, floor) { rotate(sway, floor) {
      val c = hd + Offset(0f, hop)
      // arms wave while it dances
      for (s in listOf(-1f, 1f)) { val a = if (dancing) -0.7f + 0.6f * sin(beat + s) else 0.75f; val sh = c + Offset(s * r * 0.72f, r * 1.35f)
        drawLine(body.darken(0.08f), sh, sh + Offset(s * cos(a), sin(a)) * (r * 0.62f), r * 0.34f, StrokeCap.Round) }
      for (s in listOf(-1f, 1f)) drawLine(body.darken(0.12f), c + Offset(s * r * 0.42f, r * 2.1f), c + Offset(s * r * 0.46f, r * 2.6f), r * 0.42f, StrokeCap.Round)
      drawOval(body.darken(0.04f), Offset(c.x - r * 0.88f, c.y + r * 0.7f), Size(r * 1.76f, r * 1.75f)); drawOval(body.lighten(0.45f), Offset(c.x - r * 0.52f, c.y + r * 1.1f), Size(r * 1.04f, r * 1.15f))
      val feet = m.worn.firstOrNull { it.cloth.wear == Wear.FEET && m.near(it) > 0.98f }; if (feet == null) for (s in listOf(-1f, 1f)) drawOval(body.darken(0.18f), Offset(c.x + s * r * 0.5f - r * 0.36f, c.y + r * 2.5f), Size(r * 0.72f, r * 0.36f))
      drawCritter(m.friend, c, r, Offset(if (dancing) sin(beat) * 0.6f else 0f, 0.1f), if ((t % 3.4f) < 0.14f) 1f else 0f, if (dancing) 0.7f else 0.1f)
      // what is on moves with the friend
      for (p in m.worn.sortedBy { it.cloth.wear.ordinal.let { o -> if (o == Wear.HEAD.ordinal) 9 else o } }) if (m.near(p) > 0.98f) { val a = t - p.wornAt
        val sc = if (a < 0.6f) 1f + 0.2f * exp(-a * 6f) * sin(a * 24f) else 1f; val at = m.spot(p.cloth.wear) + Offset(0f, hop); scale(sc, sc, at) { drawCloth(p.cloth, at, r) } }
    } }
    val wait = t - m.lastTouch > DressModel.IDLE && !dancing
    for (p in m.pieces.sortedBy { it.finger >= 0 }) if (!p.worn || m.near(p) <= 0.98f) { val k = m.near(p); val held = p.finger >= 0
      val rr = m.unit * p.cloth.shelf() * (1 - k) + r * k; val at = Offset(p.x, p.y + if (!held && !p.worn) sin(t * 1.8f + p.cloth.ordinal) * m.unit * 0.02f else 0f)
      drawCloth(p.cloth, at - p.cloth.middle() * (rr * (1 - k)), rr * if (held) 1.1f else 1f) }
    m.parts.draw(this)
    if (wait) m.pieces.firstOrNull { !it.worn }?.let { drawHand(Offset(it.x, it.y), m.unit * 0.22f, abs(sin(t * 3f))) }
  }
}
