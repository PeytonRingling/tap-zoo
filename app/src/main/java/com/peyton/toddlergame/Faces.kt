package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.*
import kotlin.random.Random

/** Where a piece belongs on a face; one of each makes it whole. */
/** [tray] = how big it is drawn on its disc: a nose next to a face is small, but on its own it has to be easy to see. */
internal enum class Feature(val tray: Float) { EYES(0.56f), NOSE(0.9f), MOUTH(0.78f) }
internal enum class Bit(val part: Feature) { ROUND(Feature.EYES), LASHES(Feature.EYES), HAPPY(Feature.EYES), GOGGLE(Feature.EYES), BUTTON(Feature.NOSE), SNOUT(Feature.NOSE), CLOWN(Feature.NOSE), CARROT(Feature.NOSE),
  SMILE(Feature.MOUTH), TONGUE(Feature.MOUTH), TEETH(Feature.MOUTH), KISS(Feature.MOUTH) }
internal class FaceBit(val bit: Bit) { var x = 0f; var y = 0f; var gx = 0f; var gy = 0f; var finger = -1L; var travel = 0f; var on = false; var onAt = -10f
  /** Where it sits on the face, in face sizes from its middle. */
  var at = Offset.Zero }

/** Build a face (v16, FacesTest): a friend without eyes, nose or mouth, and a few of each to choose from. A tap sends a piece where it
 *  belongs, and a drop anywhere on the friend does the same; a new one swaps with the old. On a family photo a dropped piece stays exactly
 *  where it lands, so faces get as silly as she likes. With all three on, the face wakes up and speaks, and then the next one comes.
 *  [photos] = how many family photos there are, [say] = plays photo i's voice and returns its seconds. */
internal class FacesModel(val photos: Int = 0, private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default, private val say: (Int) -> Float? = { null }) {
  companion object {
    val FRIENDS = listOf(Critter.DOG, Critter.CAT, Critter.PIG, Critter.COW, Critter.LION, Critter.SHEEP, Critter.HORSE, Critter.DONKEY, Critter.MONKEY, Critter.DUCK, Critter.OWL, Critter.GOAT)
    /** Every third face is one of the family. */
    const val PHOTO_EVERY = 3; const val ALIVE = 4.2f; const val TAP_TRAVEL = 0.35f; const val NEAR = 1.15f
  }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  var round = 0; private set; var faceAt = 0f; private set
  var friend = Critter.DOG; private set
  /** The family photo being decorated, or -1. */
  var photo = -1; private set
  var bits: List<FaceBit> = emptyList(); private set
  var aliveAt: Float? = null; private set; var talkUntil = -10f; private set; private var alive = ALIVE
  var pokeAt = -10f; private set
  private var corner = 0f; private var places: List<Rect> = emptyList(); private val fold = FoldWatch()
  private val bag = Bag(FRIENDS, rnd); private val people = Bag((0 until max(1, photos)).toList(), rnd); private val kinds = Feature.entries.associateWith { p -> Bag(Bit.entries.filter { it.part == p }, rnd) }
  val parts = Particles(200)

  val m get() = min(w, h); val wide get() = w > h * 1.1f
  val r get() = if (wide) min(h * 0.33f, w * 0.17f) else min(w * 0.34f, h * 0.19f)
  val face get() = if (wide) Offset(w / 2, h * 0.53f) else Offset(w / 2, max(corner * 0.55f, h * 0.02f) + r * 1.32f)
  var unit = 1f; private set
  val on get() = bits.filter { it.on }
  fun spot(p: Feature): Offset = if (photo >= 0) when (p) { Feature.EYES -> Offset(0f, -0.12f); Feature.NOSE -> Offset(0f, 0.14f); Feature.MOUTH -> Offset(0f, 0.44f) }
    else when (p) { Feature.EYES -> Offset(0f, -0.17f); Feature.NOSE -> Offset(0f, 0.2f); Feature.MOUTH -> Offset(0f, 0.6f) }

  fun resize(width: Float, height: Float, home: Float = 0f) {
    if (!(width >= 2f && height >= 2f) || (width == w && height == h && home == corner)) return
    w = width; h = height; corner = home; val first = bits.isEmpty()
    if (first) next() else lay()
    fold.check(w, h) { kx, ky, _ -> for (b in bits) if (b.finger >= 0) { b.x *= kx; b.y *= ky } }
    for (b in bits) if (b.finger < 0) { val c = home(b); b.x = c.x; b.y = c.y }
  }
  private fun lay() {
    val n = bits.size; val g = m * 0.03f
    places = if (wide) { val side = w / 2 - r * 1.45f; val top = corner * 0.9f; listOf(0f, w - side).flatMap { x -> Layout.grid(n / 2, side, h - top, g, square = true, tidy = true).map { it.translate(x, top) } } }
      else { val top = face.y + r * 1.3f; Layout.grid(n, w, h - top, g, square = true, tidy = true).map { it.translate(0f, top) } }
    unit = places.minOf { it.width }
  }
  private fun next() {
    photo = if (photos > 0 && round % PHOTO_EVERY == PHOTO_EVERY - 1) people.next() else -1
    if (photo < 0) friend = bag.next()
    // eyes, nose, mouth, and the same again: one of each on either side of a wide screen
    val first = Feature.entries.map { kinds.getValue(it).next() }
    bits = (first + Feature.entries.map { kinds.getValue(it).next(first) }).map { FaceBit(it) }
    aliveAt = null; faceAt = t; lay(); for (b in bits) { val c = home(b); b.x = c.x; b.y = c.y }
  }
  fun place(b: FaceBit): Offset = places.getOrNull(bits.indexOf(b))?.center ?: Offset.Zero
  fun home(b: FaceBit): Offset = if (b.on) face + b.at * r else place(b)
  /** 0 in the tray, 1 on the face: a piece grows on its way. */
  fun near(b: FaceBit): Float { val d = (place(b) - face).getDistance() - r; return if (d <= 1f) 1f else (1f - ((Offset(b.x, b.y) - face).getDistance() - r) / d).coerceIn(0f, 1f) }

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt); if (bits.isEmpty()) return
    val k = 1f - exp(-10f * dt); for (b in bits) if (b.finger < 0) { val c = home(b); b.x += (c.x - b.x) * k; b.y += (c.y - b.y) * k }
    aliveAt?.let { if (t - it >= alive && bits.none { b -> b.finger >= 0 }) { round++; next(); sink.play(Sfx.whoosh, 0.25f) } }
  }
  private fun put(b: FaceBit, at: Offset) {
    bits.firstOrNull { it !== b && it.on && it.bit.part == b.bit.part }?.on = false
    b.on = true; b.onAt = t; b.at = at; val c = face + at * r
    sink.play(Sfx.xylo[(on.size * 2 + b.bit.part.ordinal).coerceAtMost(9)], 0.45f); sink.play(Sfx.boings[b.bit.part.ordinal + 1], 0.25f); sink.haptic(true)
    parts.burst(c.x, c.y, 10, kind = 1, speed = r * 2.4f, size = r * 0.06f, up = r, decay = 1f)
    if (on.size == Feature.entries.size && aliveAt == null) {
      aliveAt = t; val secs = if (photo >= 0) say(photo) else null
      if (secs == null) { if (photo < 0) sink.animal(friend, 1f, 250) else sink.play(Sfx.giggle, 0.5f) }
      talkUntil = t + (secs ?: if (photo < 0) AnimalSounds.talkSecs(friend) + 0.25f else 0.8f); alive = max(ALIVE, talkUntil - t + 1.4f)
      sink.play(Sfx.twinkle, 0.3f); if (sink === GameSound) Finds.award?.invoke("faces")
    }
  }
  fun down(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || bits.isEmpty()) return
    val b = bits.filter { it.finger < 0 && (!it.on || photo >= 0) }.minByOrNull { hypot(it.x - p.x, it.y - p.y) }?.takeIf { hypot(it.x - p.x, it.y - p.y) < if (it.on) r * 0.3f else unit * 0.62f * Ease.reach }
    if (b != null) { b.finger = id; b.gx = b.x - p.x; b.gy = b.y - p.y; b.travel = 0f; sink.play(Sfx.plip, 0.35f); sink.haptic(); return }
    if ((p - face).getDistance() > r * 1.2f || t - pokeAt < 0.35f) return
    pokeAt = t; sink.haptic(); if (aliveAt != null) sink.play(Sfx.giggle, 0.4f) else if (photo < 0) sink.animal(friend, 0.8f) else sink.play(Sfx.boing, 0.35f)
  }
  fun move(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    val b = bits.firstOrNull { it.finger == id } ?: return
    val nx = (p.x + b.gx).coerceIn(0f, w); val ny = (p.y + b.gy).coerceIn(0f, h); b.travel += hypot(nx - b.x, ny - b.y); b.x = nx; b.y = ny
  }
  fun up(id: Long) {
    val b = bits.firstOrNull { it.finger == id } ?: return
    b.finger = -1L; val d = (Offset(b.x, b.y) - face) / r; val part = b.bit.part
    when {
      b.travel < unit * TAP_TRAVEL -> if (!b.on) put(b, spot(part)) else sink.play(Sfx.boings[part.ordinal + 1], 0.3f)
      d.getDistance() < NEAR -> put(b, if (photo >= 0) d * min(1f, 0.92f / d.getDistance().coerceAtLeast(0.01f)) else spot(part))
      b.on -> { b.on = false; sink.play(Sfx.swish, 0.3f) }   // taken off a photo again
      else -> sink.play(Sfx.swish, 0.3f)
    }
  }
}

/** A piece at [c] for a face of radius [r]. [blink] closes the eyes and [talk] opens the mouth. */
internal fun DrawScope.drawFaceBit(b: Bit, c: Offset, r: Float, blink: Float = 0f, talk: Float = 0f, look: Offset = Offset.Zero) {
  fun o(x: Float, y: Float) = c + Offset(x * r, y * r)
  val ink = Pal.ink; val sides = listOf(-1f, 1f)
  fun line(x0: Float, y0: Float, x1: Float, y1: Float, wide: Float, col: Color = ink) = drawLine(col, o(x0, y0), o(x1, y1), r * wide, StrokeCap.Round)
  when (b) {
    Bit.ROUND, Bit.LASHES, Bit.GOGGLE -> for ((i, s) in sides.withIndex()) {
      val e = if (b == Bit.GOGGLE) (if (i == 0) 0.32f else 0.23f) else 0.24f; val x = s * (if (b == Bit.GOGGLE) 0.33f else 0.35f)
      if (blink > 0.6f) drawArc(ink, 20f, 140f, false, o(x - e, -e * 0.6f), Size(r * e * 2, r * e), style = Stroke(r * 0.06f, cap = StrokeCap.Round))
      else { drawCircle(ink, r * (e + 0.025f), o(x, 0f)); drawCircle(Color.White, r * e, o(x, 0f)); val q = o(x + look.x * e * 0.4f, look.y * e * 0.4f)
        drawCircle(if (b == Bit.LASHES) Color(0xFF3E8E5A) else Color(0xFF1E1E2A), r * e * 0.6f, q); if (b == Bit.LASHES) drawCircle(Color(0xFF1E1E2A), r * e * 0.34f, q); drawCircle(Color.White, r * e * 0.2f, q + Offset(-r * e * 0.2f, -r * e * 0.22f)) }
      if (b == Bit.LASHES) for (k in -1..1) { val a = (-90f + k * 32f + s * 12f) * PI.toFloat() / 180f; line(x + cos(a) * e, sin(a) * e, x + cos(a) * (e + 0.13f), sin(a) * (e + 0.13f), 0.045f) }
    }
    Bit.HAPPY -> for (s in sides) drawArc(ink, 200f, 140f, false, o(s * 0.35f - 0.22f, -0.14f), Size(r * 0.44f, r * 0.42f), style = Stroke(r * 0.09f, cap = StrokeCap.Round))
    Bit.BUTTON -> { drawOval(ink, o(-0.17f, -0.12f), Size(r * 0.34f, r * 0.24f)); drawOval(Color.White.copy(alpha = 0.6f), o(-0.1f, -0.09f), Size(r * 0.12f, r * 0.06f)) }
    Bit.SNOUT -> { clayRect(Rect(o(-0.32f, -0.2f), o(0.32f, 0.2f)), r * 0.2f, Color(0xFFF58FB0), 0.2f); for (s in sides) drawOval(Color(0xFFB0506E), o(s * 0.13f - 0.055f, -0.09f), Size(r * 0.11f, r * 0.18f)) }
    Bit.CLOWN -> clayCircle(c, r * 0.21f, Pal.coral, false)
    Bit.CARROT -> { drawPath(tmpPath().apply { val a = o(-0.12f, -0.13f); val e = o(0.52f, 0.1f); val d = o(-0.12f, 0.15f); moveTo(a.x, a.y); lineTo(e.x, e.y); lineTo(d.x, d.y); quadraticTo(o(-0.24f, 0f).x, o(-0.24f, 0f).y, a.x, a.y); close() }, Color(0xFFFF8A2B)); for (k in 0..1) line(0.03f + k * 0.16f, -0.06f + k * 0.04f, 0.05f + k * 0.16f, 0.02f + k * 0.04f, 0.03f, Color(0xFFD9660F)) }
    Bit.SMILE -> if (talk > 0.1f) mouth(c, r, 0.3f, talk) else { drawArc(ink, 15f, 150f, false, o(-0.36f, -0.3f), Size(r * 0.72f, r * 0.46f), style = Stroke(r * 0.075f, cap = StrokeCap.Round)) }
    Bit.TONGUE -> { mouth(c, r, 0.3f, 0.45f + talk * 0.5f); drawRoundRect(Color(0xFFFF6F8C), o(-0.03f, 0.03f), Size(r * 0.24f, r * (0.26f + 0.08f * talk)), CornerRadius(r * 0.12f)); line(0.09f, 0.08f, 0.09f, 0.2f, 0.02f, Color(0xFFD84E6E)) }
    Bit.TEETH -> { val hgt = 0.26f + 0.12f * talk; val m = Rect(o(-0.36f, -0.12f), o(0.36f, -0.12f + hgt)); drawRoundRect(ink, m.topLeft - Offset(r * 0.03f, r * 0.03f), Size(m.width + r * 0.06f, m.height + r * 0.06f), CornerRadius(r * 0.14f)); drawRoundRect(Color.White, m.topLeft, m.size, CornerRadius(r * 0.12f))
      for (k in 1..3) line(-0.36f + k * 0.18f, -0.09f, -0.36f + k * 0.18f, -0.15f + hgt, 0.02f, Color(0xFFB9BBCB)); line(-0.32f, -0.12f + hgt / 2, 0.32f, -0.12f + hgt / 2, 0.02f, Color(0xFFB9BBCB)) }
    Bit.KISS -> { val k = 1f + 0.35f * talk; drawHeart(c - Offset(0f, r * 0.02f), r * 0.17f * k, Color(0xFFE8395F)); line(-0.15f, 0f, 0.15f, 0f, 0.03f, Color(0xFFA81E40)) }
  }
}
private fun DrawScope.mouth(c: Offset, r: Float, wide: Float, open: Float) { val hgt = r * (0.12f + 0.3f * open)
  drawArc(Color(0xFF8B1E3F), 0f, 180f, true, Offset(c.x - r * wide, c.y - r * 0.1f - hgt), Size(r * wide * 2, hgt * 2)); drawArc(Color(0xFFFF7A8A), 0f, 180f, true, Offset(c.x - r * wide * 0.55f, c.y - r * 0.1f), Size(r * wide * 1.1f, hgt * 0.9f)) }

@Composable fun FacesScreen() {
  val ctx = LocalContext.current; val store = remember { FamilyStore(ctx.filesDir) }; val people = remember { Photos.images.toList() }
  val m = remember { FacesModel(people.size, say = { i -> people.getOrNull(i)?.let { VoicePlayer.play(store.voiceFor(it.first)) } }) }
  DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }
  FacesScreenFor(m) { people[it].second }
}

@Composable internal fun FacesScreenFor(m: FacesModel, photo: (Int) -> ImageBitmap) {
  val time = rememberTicker { dt, _ -> m.step(dt) }; val home = Layout.HOME_DP * LocalDensity.current.density
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat(), home) }
    .multiTouch(Unit, onDown = { id, p -> m.down(id, p) }, onMove = { id, p -> m.move(id, p) }, onUp = { m.up(it) })) {
    m.resize(size.width, size.height, home)
    val t = time.value; val mt = m.t; val (c1, c2) = MODE_BG.getValue(Mode.FACES); modeBackdrop(c1, c2, t); val r = m.r
    val alive = m.aliveAt?.let { mt - it } ?: -1f; val pop = min(1f, (mt - m.faceAt) * 3f).coerceAtLeast(0.01f); val poke = mt - m.pokeAt
    val hop = if (alive >= 0f) -abs(sin(alive * 5f)) * r * 0.1f * exp(-alive * 0.4f) else 0f; val sq = if (poke in 0f..0.6f) 0.1f * exp(-poke * 6f) * sin(poke * 26f) else 0f
    val talk = if (mt < m.talkUntil) 0.35f + 0.4f * abs(sin(mt * 11f)) else 0f; val blink = if (alive >= 0f && mt % 2.6f < 0.14f) 1f else 0f
    val held = m.bits.firstOrNull { it.finger >= 0 && !it.on }
    val look = held?.let { val d = Offset(it.x, it.y) - m.face; d / max(1f, d.getDistance()) } ?: Offset(sin(t * 0.7f) * 0.5f, 0f)
    if (held != null) { val q = r * (1.28f + 0.03f * sin(t * 6f)); drawCircle(Color.White.copy(alpha = 0.6f), q, m.face) }
    drawOval(Pal.shadow.copy(alpha = 0.14f), Offset(m.face.x - r * 0.8f, m.face.y + r * 1.05f), Size(r * 1.6f, r * 0.2f))
    translate(0f, hop) { scale(pop * (1f + sq), pop * (1f - sq), m.face) {
      if (m.photo >= 0) { drawCircle(Color.White, r * 1.06f, m.face); drawRoundPhoto(photo(m.photo), m.face, r) } else drawCritter(m.friend, m.face, r, Offset.Zero, 0f, 0f, bare = true)
      // where the missing ones go, when she isn't sure
      if (m.photo < 0) for (p in Feature.entries) if (m.bits.none { it.on && it.bit.part == p } && (held == null || held.bit.part == p)) { val a = if (held != null) 0.55f + 0.25f * sin(t * 6f) else 0.22f; val c = m.face + m.spot(p) * r
        if (p == Feature.EYES) for (s in listOf(-1f, 1f)) drawCircle(Color.White.copy(alpha = a), r * 0.22f, c + Offset(s * r * 0.35f, 0f)) else drawOval(Color.White.copy(alpha = a), c - Offset(r * 0.26f, r * 0.13f), Size(r * 0.52f, r * 0.26f)) }
      for (b in m.bits.sortedBy { it.bit.part.ordinal }) if (b.on && b.finger < 0) { val a = mt - b.onAt; val k = 1f + if (a in 0f..0.6f) 0.25f * exp(-a * 7f) * sin(a * 24f + 1f) else 0f; drawFaceBit(b.bit, Offset(b.x, b.y), r * k, blink, talk, look) }
    } }
    for (b in m.bits.sortedBy { it.finger >= 0 }) if (!b.on || b.finger >= 0) { val c = Offset(b.x, b.y); val n = if (b.finger >= 0) max(0.5f, m.near(b)) else m.near(b); val small = m.unit * b.bit.part.tray
      if (n < 0.98f) clayCircle(c, m.unit * 0.47f * pop, Color.White.copy(alpha = 1f - n * 0.9f), n < 0.1f)
      drawFaceBit(b.bit, c, (small + (r - small) * n) * pop * if (b.finger >= 0) 1.06f else 1f) }
    m.parts.draw(this)
    if (m.round == 0 && m.on.isEmpty() && held == null && mt > 2.5f) m.bits.firstOrNull()?.let { drawHand(Offset(it.x, it.y), size.minDimension * 0.055f, abs(sin(mt * 2.4f))) }
  }
}
