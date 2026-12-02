package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.*
import kotlin.random.Random

enum class Critter(val body: Color) {
  DOG(Color(0xFFC68642)), CAT(Color(0xFFFFA94D)), PIG(Color(0xFFFFB3C6)), COW(Color(0xFFF7F7F7)),
  FROG(Color(0xFF7BD66B)), LION(Color(0xFFFFD166)), CHICK(Color(0xFFFFE45E)), DUCK(Color(0xFFFFFFFF)),
  // v13.3: real recordings (public domain / CC0 / CC BY, see SOUND_CREDITS.md)
  HORSE(Color(0xFFC08A5B)), SHEEP(Color(0xFFFFF6EA)), ROOSTER(Color(0xFFFFFBF2)), OWL(Color(0xFFB58A62)), DONKEY(Color(0xFFB4ACA6)),
  // v13.4
  ELEPHANT(Color(0xFFB4BCC8)), GOAT(Color(0xFFF0E7D8)), HEN(Color(0xFFE2A25E)), TURKEY(Color(0xFFA06E48)), MONKEY(Color(0xFF9D6C45))
}

private val INK = Color(0xFF3B2A20)

private fun lighter(c: Color) = Color(min(1f, c.red + 0.15f), min(1f, c.green + 0.15f), min(1f, c.blue + 0.15f))
private fun darker(c: Color, k: Float = 0.75f) = Color(c.red * k, c.green * k, c.blue * k)
private fun DrawScope.tri(a: Offset, b: Offset, c: Offset, color: Color) { drawPath(tmpPath().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); close() }, color) }

/** Hand-drawn critter face. look: -1..1 direction pupils point, blink 0..1, mouth 0..1 open. */
fun DrawScope.drawCritter(k: Critter, c: Offset, r: Float, look: Offset, blink: Float, mouth: Float) {
  val body = k.body
  fun o(x: Float, y: Float) = c + Offset(x * r, y * r)
  // ears / mane behind head
  when (k) {
    Critter.DOG -> for (s in listOf(-1f, 1f)) rotate(s * -18f, o(s * 0.85f, -0.5f)) { drawOval(darker(body, 0.6f), o(s * 0.85f - 0.28f, -0.75f), Size(r * 0.56f, r * 1.25f)) }
    Critter.CAT -> for (s in listOf(-1f, 1f)) { tri(o(s * 0.85f, -0.35f), o(s * 0.85f, -1.2f), o(s * 0.2f, -0.85f), body); tri(o(s * 0.75f, -0.5f), o(s * 0.78f, -1.0f), o(s * 0.38f, -0.8f), Color(0xFFFF9EB5)) }
    Critter.PIG -> for (s in listOf(-1f, 1f)) tri(o(s * 0.9f, -0.4f), o(s * 0.95f, -1.1f), o(s * 0.3f, -0.85f), darker(body, 0.9f))
    Critter.COW -> for (s in listOf(-1f, 1f)) { drawOval(Color(0xFFE8D2A6), o(s * 0.55f - 0.12f, -1.15f), Size(r * 0.24f, r * 0.5f)); drawOval(Color(0xFF4A4A4A), o(if (s < 0) -1.45f else 0.85f, -0.55f), Size(r * 0.6f, r * 0.32f)) }
    Critter.FROG -> for (s in listOf(-1f, 1f)) drawCircle(body, r * 0.34f, o(s * 0.42f, -0.75f))
    Critter.LION -> { drawCircle(Color(0xFFD9741A), r * 1.3f, c); for (i in 0 until 14) { val a = i * 2 * PI / 14; drawCircle(Color(0xFFE88A2A), r * 0.36f, o((cos(a) * 1.2).toFloat(), (sin(a) * 1.2).toFloat())) }
      for (s in listOf(-1f, 1f)) drawCircle(darker(body, 0.85f), r * 0.24f, o(s * 0.72f, -0.78f)) }
    Critter.DUCK -> drawOval(Color(0xFFEDEDF5), o(-0.12f, -1.25f), Size(r * 0.24f, r * 0.4f))
    Critter.CHICK -> for (i in -1..1) rotate(i * 25f, o(0f, -0.95f)) { drawOval(Color(0xFFFFC300), o(-0.08f, -1.35f), Size(r * 0.16f, r * 0.45f)) }
    Critter.HORSE -> for (s in listOf(-1f, 1f)) { tri(o(s * 0.42f, -0.7f), o(s * 0.62f, -1.35f), o(s * 0.82f, -0.55f), darker(body, 0.85f)); tri(o(s * 0.52f, -0.72f), o(s * 0.62f, -1.15f), o(s * 0.72f, -0.65f), Color(0xFFF2B8A0)) }
    Critter.SHEEP -> { for (i in 0 until 12) { val a = i * 2 * PI / 12; drawCircle(Color(0xFFF1E7DA), r * 0.38f, o((cos(a) * 1.0).toFloat(), (sin(a) * 0.95).toFloat())) }
      for (s in listOf(-1f, 1f)) rotate(s * 20f, o(s * 1.05f, -0.25f)) { drawOval(Color(0xFF8A6E5C), o(s * 1.05f - 0.28f, -0.4f), Size(r * 0.56f, r * 0.3f)) } }
    Critter.ROOSTER -> { for (i in -1..1) drawCircle(Color(0xFFE63946), r * (0.26f - abs(i) * 0.04f), o(i * 0.24f, -1.0f + abs(i) * 0.08f))
      for (s in listOf(-1f, 1f)) drawOval(Color(0xFFFFB347), o(if (s < 0) -1.25f else 0.85f, -0.05f), Size(r * 0.4f, r * 0.55f)) }
    Critter.OWL -> for (s in listOf(-1f, 1f)) tri(o(s * 0.45f, -0.75f), o(s * 0.85f, -1.25f), o(s * 0.9f, -0.45f), darker(body, 0.78f))
    Critter.DONKEY -> for (s in listOf(-1f, 1f)) rotate(s * 12f, o(s * 0.45f, -0.75f)) {
      drawOval(darker(body, 0.9f), o(s * 0.45f - 0.2f, -1.75f), Size(r * 0.4f, r * 1.2f)); drawOval(Color(0xFFF4C2C2), o(s * 0.45f - 0.1f, -1.55f), Size(r * 0.2f, r * 0.8f)) }
    Critter.ELEPHANT -> for (s in listOf(-1f, 1f)) { drawOval(darker(body, 0.88f), o(if (s < 0) -1.58f else 0.7f, -0.9f), Size(r * 0.88f, r * 1.3f)); drawOval(Color(0xFFF2B8C6), o(if (s < 0) -1.38f else 0.88f, -0.62f), Size(r * 0.5f, r * 0.76f)) }
    Critter.GOAT -> for (s in listOf(-1f, 1f)) { rotate(s * 14f, o(s * 0.45f, -0.85f)) { drawOval(Color(0xFFD9CFBF), o(s * 0.45f - 0.1f, -1.55f), Size(r * 0.2f, r * 0.8f)) }
      rotate(s * 70f, o(s * 0.95f, -0.2f)) { drawOval(darker(body, 0.92f), o(s * 0.95f - 0.3f, -0.34f), Size(r * 0.6f, r * 0.3f)) } }
    Critter.HEN -> { for (i in -1..1) drawCircle(Color(0xFFE63946), r * (0.17f - abs(i) * 0.03f), o(i * 0.17f, -1.0f + abs(i) * 0.06f))
      for (s in listOf(-1f, 1f)) drawOval(Color(0xFFC77D3A), o(if (s < 0) -1.22f else 0.84f, -0.05f), Size(r * 0.38f, r * 0.55f)) }
    Critter.TURKEY -> { val fan = listOf(Color(0xFFC1440E), Color(0xFFE8772E), Color(0xFFF2B134), Color(0xFF3FA796), Color(0xFFF2B134), Color(0xFFE8772E), Color(0xFFC1440E))
      for (i in fan.indices) rotate(-60f + i * 20f, o(0f, 0.1f)) { drawOval(fan[i], o(-0.26f, -1.8f), Size(r * 0.52f, r * 1.2f)); drawOval(Color.White.copy(alpha = 0.35f), o(-0.1f, -1.65f), Size(r * 0.2f, r * 0.6f)) } }
    Critter.MONKEY -> for (s in listOf(-1f, 1f)) { drawCircle(darker(body, 0.9f), r * 0.42f, o(s * 1.0f, -0.15f)); drawCircle(Color(0xFFF2C7A5), r * 0.26f, o(s * 1.0f, -0.15f)) }
  }
  // head with soft shading
  drawCircle(Brush.radialGradient(listOf(lighter(body), body, darker(body, 0.9f)), center = o(-0.3f, -0.35f), radius = r * 1.6f), r, c)
  if (k == Critter.COW) clipPath(tmpPath().apply { addOval(Rect(c, r)) }) {
    drawCircle(Color(0xFF3A3A3A), r * 0.35f, o(0.7f, -0.55f)); drawCircle(Color(0xFF3A3A3A), r * 0.25f, o(-0.85f, 0.15f))
  }
  when (k) {
    Critter.HORSE -> { drawOval(Color.White.copy(alpha = 0.9f), o(-0.1f, -0.75f), Size(r * 0.2f, r * 0.55f))   // blaze
      for (i in 0..2) drawCircle(Color(0xFF6B3E26), r * 0.17f, o(-0.2f + i * 0.2f, -0.92f + abs(i - 1) * 0.06f)) }   // forelock
    Critter.OWL -> for (s in listOf(-1f, 1f)) drawCircle(Color(0xFFF3DFC1), r * 0.36f, o(s * 0.35f, -0.15f))   // eye discs
    Critter.DONKEY -> for (i in 0..2) drawCircle(Color(0xFF5E5651), r * 0.14f, o(-0.16f + i * 0.16f, -0.93f + abs(i - 1) * 0.05f))
    Critter.MONKEY -> { for (s in listOf(-1f, 1f)) drawCircle(Color(0xFFF5D7B8), r * 0.4f, o(s * 0.33f, -0.15f)); drawOval(Color(0xFFF5D7B8), o(-0.6f, 0.0f), Size(r * 1.2f, r * 0.95f)) }   // face patch
    Critter.ELEPHANT -> for (s in listOf(-1f, 1f)) tri(o(s * 0.5f, 0.35f), o(s * 0.74f, 0.35f), o(s * 0.68f, 0.82f), Color(0xFFFFFAEE))   // tusks
    else -> {}
  }
  // cheeks
  for (s in listOf(-1f, 1f)) drawCircle(Color(0xFFFF6F91).copy(alpha = 0.35f), r * 0.15f, o(s * 0.62f, 0.25f))
  // eyes
  val eyeY = if (k == Critter.FROG) -0.75f else -0.15f; val er = r * (if (k == Critter.FROG) 0.24f else 0.2f)
  for (s in listOf(-1f, 1f)) {
    val p = o(s * (if (k == Critter.FROG) 0.42f else 0.35f), eyeY)
    val h = er * 2 * (1 - blink).coerceAtLeast(0.08f)
    if (blink < 0.6f) {
      drawOval(Color.White, Offset(p.x - er, p.y - h / 2), Size(er * 2, h))
      val pr = er * 0.58f; val lp = p + Offset(look.x * er * 0.42f, look.y * er * 0.42f * (1 - blink))
      drawCircle(Color(0xFF1E1E2A), pr * (1 - blink * 0.5f), lp); drawCircle(Color.White, pr * 0.35f, lp + Offset(-pr * 0.3f, -pr * 0.35f))
    } else drawArc(INK, 200f, 140f, false, Offset(p.x - er, p.y - er * 0.5f), Size(er * 2, er * 1.3f), style = Stroke(er * 0.3f, cap = StrokeCap.Round))
  }
  // snout / nose
  var mouthY = 0.55f
  when (k) {
    Critter.DOG -> { drawOval(Color(0xFFF2D3A9), o(-0.42f, 0.08f), Size(r * 0.84f, r * 0.62f)); drawOval(INK, o(-0.17f, 0.12f), Size(r * 0.34f, r * 0.22f)); mouthY = 0.52f }
    Critter.CAT -> { tri(o(-0.12f, 0.18f), o(0.12f, 0.18f), o(0f, 0.32f), Color(0xFFFF7FA0))
      for (s in listOf(-1f, 1f)) for (j in 0..1) drawLine(INK.copy(alpha = 0.6f), o(s * 0.3f, 0.3f + j * 0.1f), o(s * 0.95f, 0.22f + j * 0.2f), r * 0.03f, StrokeCap.Round); mouthY = 0.45f }
    Critter.PIG -> { drawOval(darker(body, 0.88f), o(-0.36f, 0.12f), Size(r * 0.72f, r * 0.46f)); for (s in listOf(-1f, 1f)) drawOval(Color(0xFFB0506E), o(s * 0.14f - 0.06f, 0.24f), Size(r * 0.12f, r * 0.2f)); mouthY = 0.7f }
    Critter.COW -> { drawOval(Color(0xFFFFC2CF), o(-0.6f, 0.22f), Size(r * 1.2f, r * 0.62f)); for (s in listOf(-1f, 1f)) drawOval(Color(0xFFB0506E), o(s * 0.28f - 0.07f, 0.35f), Size(r * 0.14f, r * 0.18f)); mouthY = 0.66f }
    Critter.FROG -> mouthY = 0.35f
    Critter.LION -> { drawOval(Color(0xFFFFF0C8), o(-0.38f, 0.12f), Size(r * 0.76f, r * 0.55f)); tri(o(-0.15f, 0.14f), o(0.15f, 0.14f), o(0f, 0.3f), Color(0xFF7A4A2A)); mouthY = 0.5f }
    Critter.DUCK -> { drawOval(Color(0xFFFF9F1C), o(-0.4f, 0.1f), Size(r * 0.8f, r * 0.34f)); drawOval(Color(0xFFE8850A), o(-0.32f, 0.3f), Size(r * 0.64f, r * 0.18f)); for (sd in listOf(-1f, 1f)) drawCircle(Color(0xFFB0600A), r * 0.035f, o(sd * 0.1f, 0.18f)); mouthY = 0.62f }
    Critter.CHICK -> { tri(o(-0.2f, 0.12f), o(0.2f, 0.12f), o(0f, 0.4f), Color(0xFFFF8C1A)); mouthY = 0.48f }
    Critter.HORSE -> { drawOval(Color(0xFFE8C9A4), o(-0.55f, 0.08f), Size(r * 1.1f, r * 0.72f)); for (s in listOf(-1f, 1f)) drawOval(Color(0xFF7A4A2A), o(s * 0.26f - 0.07f, 0.2f), Size(r * 0.14f, r * 0.2f)); mouthY = 0.7f }
    Critter.SHEEP -> { for (i in 0 until 5) drawCircle(Color(0xFFF1E7DA), r * 0.2f, o(-0.4f + i * 0.2f, -0.82f + abs(i - 2) * 0.05f))
      drawOval(Color(0xFF8A6E5C), o(-0.13f, 0.18f), Size(r * 0.26f, r * 0.16f)); mouthY = 0.55f }
    Critter.ROOSTER -> { tri(o(-0.2f, 0.1f), o(0.2f, 0.1f), o(0f, 0.38f), Color(0xFFFF9F1C)); drawOval(Color(0xFFE63946), o(-0.09f, 0.34f), Size(r * 0.18f, r * 0.3f)); mouthY = 0.78f }
    Critter.OWL -> { tri(o(-0.11f, 0.08f), o(0.11f, 0.08f), o(0f, 0.32f), Color(0xFFE09F3E)); mouthY = 0.6f }
    Critter.DONKEY -> { drawOval(Color(0xFFEDE6DE), o(-0.58f, 0.1f), Size(r * 1.16f, r * 0.72f)); for (s in listOf(-1f, 1f)) drawOval(Color(0xFF5E5651), o(s * 0.26f - 0.07f, 0.22f), Size(r * 0.14f, r * 0.2f)); mouthY = 0.72f }
    Critter.ELEPHANT -> mouthY = 2f   // no mouth: the trunk does the talking (drawn below)
    Critter.GOAT -> { drawOval(Color(0xFFFFF7EA), o(-0.45f, 0.1f), Size(r * 0.9f, r * 0.66f)); for (s in listOf(-1f, 1f)) drawOval(Color(0xFF8A7566), o(s * 0.2f - 0.05f, 0.2f), Size(r * 0.1f, r * 0.15f))
      tri(o(-0.2f, 0.88f), o(0.2f, 0.88f), o(0f, 1.4f), Color(0xFFE5DACA)); mouthY = 0.68f }   // beard
    Critter.HEN -> { tri(o(-0.2f, 0.1f), o(0.2f, 0.1f), o(0f, 0.36f), Color(0xFFFF9F1C)); drawOval(Color(0xFFE63946), o(-0.08f, 0.32f), Size(r * 0.16f, r * 0.22f)); mouthY = 0.76f }
    Critter.TURKEY -> { tri(o(-0.17f, 0.08f), o(0.17f, 0.08f), o(0f, 0.34f), Color(0xFFFFC233)); drawOval(Color(0xFFD62839), o(-0.1f, 0.3f), Size(r * 0.2f, r * 0.42f))
      for (i in 0..1) drawCircle(Color(0xFFD62839), r * 0.1f, o(-0.15f + i * 0.3f, -0.85f)); mouthY = 0.8f }
    Critter.MONKEY -> { for (s in listOf(-1f, 1f)) drawCircle(Color(0xFF5B3A24), r * 0.035f, o(s * 0.08f, 0.2f)); mouthY = 0.6f }
  }
  val mw = if (k == Critter.FROG) 0.9f else 0.46f
  if (k == Critter.ELEPHANT) {   // the trunk hangs down and swings up into a trumpet while it "talks"
    val up = mouth.coerceIn(0f, 1f); val tr = Path().apply { moveTo(c.x, c.y + r * 0.15f); quadraticBezierTo(c.x + r * 0.05f, c.y + r * (0.9f - 0.4f * up), c.x + r * 0.3f * up, c.y + r * (1.15f - 1.35f * up)) }
    drawPath(tr, darker(body, 0.93f), style = Stroke(r * 0.4f, cap = StrokeCap.Round)); drawPath(tr, lighter(body), style = Stroke(r * 0.1f, cap = StrokeCap.Round))
    for (i in 1..3) { val y = c.y + r * (0.55f + i * 0.12f - 0.3f * up); drawLine(darker(body, 0.78f), Offset(c.x - r * 0.15f, y), Offset(c.x + r * 0.15f, y), r * 0.03f, StrokeCap.Round) }
  } else if (mouth < 0.1f) drawArc(INK, 20f, 140f, false, o(-mw / 2, mouthY - 0.2f), Size(r * mw, r * 0.28f), style = Stroke(r * 0.06f, cap = StrokeCap.Round))
  else {
    val mh = r * (0.1f + 0.32f * mouth)
    drawOval(Color(0xFF8B1E3F), o(-mw * 0.38f, mouthY - 0.06f), Size(r * mw * 0.76f, mh))
    drawOval(Color(0xFFFF7A8A), Offset(c.x - r * mw * 0.2f, c.y + r * (mouthY - 0.06f) + mh * 0.55f), Size(r * mw * 0.4f, mh * 0.4f))
  }
}

internal class Friend(val k: Critter) { var hit = -10f; var talkUntil = -10f; var nextBlink = 1f + Random.nextFloat() * 3f; var blinkAt = -10f
  var nextWiggle = 3f + Random.nextFloat() * 5f; var wiggleAt = -10f; var variant = 0 }

/** Three habitats of six big tiles: the old favourites first. Every animal is on exactly one page. */
internal enum class Habitat(val animals: List<Critter>, val sky: Color, val ground: Color) {
  HOME(listOf(Critter.DOG, Critter.CAT, Critter.COW, Critter.PIG, Critter.DUCK, Critter.CHICK), Color(0xFFC4E8FF), Color(0xFFB4E3A0)),
  FARM(listOf(Critter.HORSE, Critter.SHEEP, Critter.GOAT, Critter.DONKEY, Critter.ROOSTER, Critter.HEN), Color(0xFFFFE7C2), Color(0xFFD9C27A)),
  WILD(listOf(Critter.LION, Critter.ELEPHANT, Critter.MONKEY, Critter.FROG, Critter.OWL, Critter.TURKEY), Color(0xFFCFF5E0), Color(0xFF6FC27A))
}

/** Animals soundboard: one habitat of 6 big tiles at a time. Big arrow buttons at the sides (or a swipe) go to the next habitat, round
 *  and round. A tap plays the animal's clip (sound + name); tapping it again soon plays its second call where it has one. */
internal class AnimalsModel(private val sink: SoundSink = GameSound) {
  companion object { const val SECOND_TAP = 3f; const val SWIPE = 0.12f; const val ARROW = 0.12f; const val SLIDE = 0.35f }
  val friends = Critter.entries.map { Friend(it) }
  val parts = Particles()
  var w = 1f; var h = 1f; var t = 0f; var lastTouch = 0f
  var page = 0; private set
  /** When the last page change happened and from which side (for the slide-in). */
  var pageAt = -10f; private set
  var pageDir = 0; private set
  val touches = HashMap<Long, Offset>(); private val downAt = HashMap<Long, Offset>()
  fun habitat() = Habitat.entries[page]
  private val pages = Habitat.entries.map { hb -> hb.animals.map { k -> friends.first { it.k == k } } }
  fun pageFriends() = pages[page]
  fun arrowW() = w * ARROW
  /** The left/right arrow buttons (centres + radius). */
  fun arrows(): Pair<Offset, Offset> = Offset(arrowW() * 0.5f, h * 0.55f) to Offset(w - arrowW() * 0.5f, h * 0.55f)
  fun arrowR() = min(max(arrowW() * 0.4f, min(w, h) * 0.07f), arrowW() * 0.48f)
  private var kw = -1f; private var kh = -1f; private var rectsCache: List<Rect> = emptyList()
  /** The 6 tiles between the arrows; cached per size (asked for every frame and every tap). */
  fun rects(): List<Rect> { if (w != kw || h != kh) { rectsCache = Layout.grid(6, w - arrowW() * 2, h, min(w, h) * 0.05f, square = true, tidy = true).map { it.translate(Offset(arrowW(), 0f)) }; kw = w; kh = h }; return rectsCache }
  fun turn(dir: Int) { page = (page + dir).mod(Habitat.entries.size); pageAt = t; pageDir = dir; sink.play(Sfx.whoosh, 0.35f); sink.haptic() }
  fun down(id: Long, p: Offset) { touches[id] = p; downAt[id] = p; tap(p) }
  fun move(id: Long, p: Offset) { touches[id] = p; lastTouch = t }
  /** A finger that travelled far sideways is a swipe: the page follows it. */
  fun up(id: Long) {
    val b = touches.remove(id); val a = downAt.remove(id); if (a == null || b == null) return
    val dx = b.x - a.x; val dy = b.y - a.y
    if (abs(dx) > w * SWIPE && abs(dx) > abs(dy) * 1.5f) turn(if (dx < 0) 1 else -1)
  }
  fun tap(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t
    val (l, r) = arrows(); val ar = arrowR() * 1.3f
    if ((p - l).getDistance() < ar) { turn(-1); return }
    if ((p - r).getDistance() < ar) { turn(1); return }
    val i = tileAt(p)
    val rs = rects()
    if (i < 0) { parts.burst(p.x, p.y, 6, kind = 1, speed = 300f, size = 12f); return }
    val f = pageFriends()[i]; val rc = rs[i]
    if (t - f.hit > 0.25f) {
      f.variant = if (t - f.hit < SECOND_TAP && f.k in AnimalSounds.VARIANTS) f.variant + 1 else 0
      sink.animalTap(f.k, f.variant); sink.haptic(); f.talkUntil = t + AnimalSounds.talkSecs(f.k, f.variant)
    }
    f.hit = t
    parts.burst(rc.center.x, rc.center.y - rc.height * 0.2f, 18, kind = if (i % 2 == 0) 2 else 1, speed = 900f, size = rc.width * 0.04f)
  }
  /** The tile under [p]; a tap in the gap between tiles goes to the nearest one (small fingers land between). -1 = no tile near. */
  fun tileAt(p: Offset): Int {
    val rs = rects(); val gap = min(w, h) * 0.05f
    var best = -1; var bd = Float.MAX_VALUE
    for ((i, r) in rs.withIndex()) {
      if (r.contains(p)) return i
      if (!r.inflate(gap).contains(p)) continue
      val d = (p - r.center).getDistance(); if (d < bd) { bd = d; best = i }
    }
    return best
  }
  /** Idle life: blinks and a little head-tilt now and then, at random times per animal. */
  fun step(dt: Float) {
    for (f in friends) { if (t > f.nextBlink) { f.blinkAt = t; f.nextBlink = t + 2f + Random.nextFloat() * 4f }
      if (t > f.nextWiggle) { f.wiggleAt = t; f.nextWiggle = t + 4f + Random.nextFloat() * 6f } }
    parts.step(dt)
  }
}

@Composable
fun AnimalsScreen() {
  val m = remember { AnimalsModel() }
  val time = rememberTicker { dt, t -> m.t = t; m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.w = it.width.toFloat(); m.h = it.height.toFloat() }.multiTouch(Unit, onDown = { id, p -> m.down(id, p) }, onMove = { id, p -> m.move(id, p) }, onUp = { m.up(it) })) {
    val t = time.value; m.w = size.width; m.h = size.height
    val hab = m.habitat()
    meshBg(hab.sky, hab.ground.lighten(0.45f), listOf(Pal.blush to Offset(0.1f, 0.2f), Color(0xFFFFF3C4) to Offset(0.9f, 0.05f)), t)
    for (i in 0 until 3) softCloud(Offset(((t * 12f + i * size.width / 2.3f) % (size.width * 1.5f)) - size.width * 0.25f, size.height * (0.06f + 0.05f * i)), size.minDimension * 0.06f, 0.7f)
    hills(hab.ground.lighten(0.25f), size.height * 0.62f, size.height * 0.06f, 0f)
    drawRect(Brush.verticalGradient(listOf(hab.ground, hab.ground.darken(0.1f)), size.height * 0.62f, size.height), Offset(0f, size.height * 0.62f), Size(size.width, size.height * 0.38f))
    val finger = m.touches.values.lastOrNull()
    val rects = m.rects(); val idle = t - m.lastTouch > 7f; val page = m.pageFriends(); val attract = ((t / 2.5f).toInt()) % page.size
    // a new page slides in from the side it was asked for
    val slide = ((t - m.pageAt) / AnimalsModel.SLIDE).coerceIn(0f, 1f); val shift = (1 - slide) * (1 - slide) * size.width * 0.4f * m.pageDir
    page.forEachIndexed { i, f ->
      val rc = rects[i]; val r = rc.width * 0.34f; var c = Offset(rc.center.x + shift, rc.center.y + rc.height * 0.04f)
      val bt = t - f.blinkAt; val blink = if (bt < 0.18f) sin(bt / 0.18f * PI.toFloat()) else 0f
      val since = t - f.hit; val react = (1 - since / 0.9f).coerceIn(0f, 1f)
      // bouncy tap: a damped spring hop with a squash on every landing, then a soft idle breathing
      val hop = if (since < 1.2f) -abs(sin(since * 13f)) * exp(-since * 4.2f) * r * 0.6f else 0f
      val talking = t < f.talkUntil && since < 4f; val syl = abs(sin(since * 11f))   // the animal "talks" for as long as its clip plays
      val sq = if (since < 1.2f) 0.2f * exp(-since * 5f) * sin(since * 26f) + (if (talking) 0.035f * syl else 0f) else if (talking) 0.035f * syl else 0.025f * sin(t * 2.2f + i)
      val mouthOpen = if (talking) (0.15f + 0.85f * syl) else if (since < 0.8f) react else 0f
      val wt = t - f.wiggleAt; val tilt = if (wt < 0.7f) 9f * sin(wt * 18f) * (1 - wt / 0.7f) else 0f   // idle head tilt / ear wiggle
      val wig = (if (idle && i == attract) 8f * sin(t * 14f) else 0f) + tilt
      val target = finger ?: Offset(c.x + cos(t * 0.6f + i) * r * 3, c.y + sin(t * 0.8f + i * 2) * r * 2)
      val d = target - c; val len = max(d.getDistance(), r)
      softShadow(Rect(c.x - r * 0.75f * (1 + hop / r * 0.3f), c.y + r * 0.98f, c.x + r * 0.75f * (1 + hop / r * 0.3f), c.y + r * 1.22f), r * 0.2f, r * 0.12f, Pal.shadow.copy(alpha = 0.2f))
      c += Offset(0f, hop)
      if (react > 0f) { val gc = Pal.vivid[(Habitat.entries.indexOf(m.habitat()) * 6 + i) % Pal.vivid.size]
        drawCircle(Brush.radialGradient(listOf(gc.copy(alpha = 0.45f * react), Color.Transparent), c, r * 1.6f), r * 1.6f, c)
        val ring = (since / 0.6f).coerceIn(0f, 1f); if (ring < 1f) drawCircle(gc.copy(alpha = 0.5f * (1 - ring)), r * (1.1f + 0.7f * ring), c, style = Stroke(r * 0.07f * (1 - ring) + 1f)) }
      rotate(wig, Offset(c.x, c.y + r)) { scale(1 + sq, 1 - sq, c) {
        drawCritter(f.k, c, r, Offset(d.x / len, d.y / len), if (since < 0.6f) 0.75f else blink, mouthOpen)
      } }
      if (talking) {   // sound waves: two soft arcs ripple out on both sides for as long as it calls
        val wc = Pal.vivid[(Habitat.entries.indexOf(m.habitat()) * 6 + i) % Pal.vivid.size]
        for (j in 0..1) { val ph = (since * 1.4f + j * 0.5f) % 1f; val rr = r * (1.2f + 0.45f * ph)
          for (sd in listOf(-1f, 1f)) drawArc(wc.copy(alpha = 0.6f * (1 - ph)), if (sd > 0) -30f else 150f, 60f, false, Offset(c.x - rr, c.y - rr), Size(rr * 2, rr * 2),
            style = Stroke(r * 0.07f, cap = StrokeCap.Round)) } }
      if (idle && i == attract) drawHand(c + Offset(r * 0.4f, r * 0.4f), r * 0.35f, abs(sin(t * 3f)))
    }
    // big round arrows with a peek at the next habitat's first animal; dots show where we are
    val (la, ra) = m.arrows(); val ar = m.arrowR()
    for ((dir, c) in listOf(-1 to la, 1 to ra)) {
      val pulse = 1f + 0.04f * sin(t * 3f + dir)
      drawCircle(Color.White.copy(alpha = 0.85f), ar * pulse, c); drawCircle(Pal.ink.copy(alpha = 0.08f), ar * pulse, c, style = Stroke(ar * 0.06f))
      val next = Habitat.entries[(Habitat.entries.indexOf(m.habitat()) + dir).mod(Habitat.entries.size)].animals[0]
      drawCritter(next, c + Offset(0f, -ar * 0.12f), ar * 0.42f, Offset(-dir * 0.5f, 0f), 0f, 0f)
      val tip = c + Offset(dir * ar * 0.62f, ar * 0.45f)
      drawPath(tmpPath().apply { moveTo(tip.x, tip.y); lineTo(tip.x - dir * ar * 0.32f, tip.y - ar * 0.22f); lineTo(tip.x - dir * ar * 0.32f, tip.y + ar * 0.22f); close() }, Pal.coral)
    }
    for (i in Habitat.entries.indices) drawCircle(if (i == Habitat.entries.indexOf(m.habitat())) Pal.coral else Color.White.copy(alpha = 0.7f), size.minDimension * 0.012f,
      Offset(size.width / 2 + (i - 1) * size.minDimension * 0.045f, size.height - size.minDimension * 0.035f))
    m.parts.draw(this)
  }
}
