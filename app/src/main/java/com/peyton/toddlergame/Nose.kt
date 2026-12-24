package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import kotlin.math.*
import kotlin.random.Random

internal enum class Part(val word: String) { NOSE("nose"), EYES("eyes"), EARS("ears"), TUMMY("tummy"), TOES("toes") }

/** Where's my nose? (v14.9, NoseTest): one big friend asks for its nose, eyes, ears, tummy or toes. The right place gets a giggle; another
 *  one says what it is ("That's my ear!") and the question comes again, softly. [PER_FRIEND] questions, then the friend dances and a new one
 *  comes. Nothing can go wrong. The bubble shows the part close up, so the game works on a phone without a voice; [say] is that voice:
 *  a part, and whether it is the question or the answer. */
internal class NoseModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default, private val say: (Part, Boolean) -> Unit = { _, _ -> }) {
  companion object {
    /** Friends whose ears and nose are easy to find. */
    val FRIENDS = listOf(Critter.DOG, Critter.CAT, Critter.PIG, Critter.MONKEY, Critter.ELEPHANT, Critter.LION, Critter.COW, Critter.HORSE, Critter.DONKEY, Critter.SHEEP)
    const val PER_FRIEND = 3
    const val HELLO = 1.5f; const val SPEAK = 1.5f; const val LAUGH = 2.1f; const val AGAIN = 0.4f; const val DANCE = 2.6f
    const val IDLE = 7f; const val MAX_IDLE = 3
    /** The asked part wins a tap between two parts, up to this many times farther away than the other one. */
    const val BIAS = 1.6f
    private fun ears(k: Critter) = when (k) { Critter.DOG -> 0.95f to -0.15f; Critter.CAT -> 0.68f to -0.85f; Critter.PIG -> 0.72f to -0.8f; Critter.LION -> 0.72f to -0.8f; Critter.COW -> 1.15f to -0.4f
      Critter.MONKEY -> 1.05f to -0.15f; Critter.ELEPHANT -> 1.15f to -0.25f; Critter.HORSE -> 0.62f to -0.95f; Critter.DONKEY -> 0.55f to -1.2f; else -> 1.05f to -0.25f }
    private fun nose(k: Critter) = when (k) { Critter.ELEPHANT -> 0.7f; Critter.COW -> 0.45f; Critter.PIG -> 0.35f; Critter.HORSE, Critter.DONKEY -> 0.32f; else -> 0.24f }
    /** Where each part is, in head sizes from the middle of the face, and how big. */
    fun spots(k: Critter, p: Part): List<Pair<Offset, Float>> = when (p) {
      Part.NOSE -> listOf(Offset(0f, nose(k)) to 0.18f)
      Part.EYES -> listOf(Offset(-0.35f, -0.15f) to 0.2f, Offset(0.35f, -0.15f) to 0.2f)
      Part.EARS -> ears(k).let { (x, y) -> listOf(Offset(-x, y) to 0.26f, Offset(x, y) to 0.26f) }
      Part.TUMMY -> listOf(Offset(0f, 1.75f) to 0.6f)
      Part.TOES -> listOf(Offset(-0.5f, 2.72f) to 0.3f, Offset(0.5f, 2.72f) to 0.3f)
    }
    fun word(k: Critter, p: Part) = if (k == Critter.ELEPHANT && p == Part.NOSE) "trunk" else p.word
    fun question(k: Critter, p: Part) = if (p == Part.NOSE || p == Part.TUMMY) "Where's my ${word(k, p)}?" else "Where are my ${word(k, p)}?"
    fun answer(k: Critter, p: Part) = if (p == Part.NOSE || p == Part.TUMMY) "That's my ${word(k, p)}!" else "Those are my ${word(k, p)}!"
  }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  /** Head size, and the middle of the face. */
  var r = 1f; private set; var face = Offset.Zero; private set
  var bubble = Rect.Zero; private set
  /** The smallest a target may be, from its middle (px). */
  var reach = 0f; private set
  private val bag = Bag(FRIENDS, rnd)
  var friend = bag.next(); private set
  var friendAt = 0f; private set
  private var queue = ArrayList<Part>()
  var asked: Part? = null; private set
  var askedAt = -10f; private set
  /** The last part she touched, right or not: it wiggles. */
  var touched: Part? = null; private set
  var touchedAt = -10f; private set
  var foundAt: Float? = null; private set
  var danceAt: Float? = null; private set
  var hintAt = -10f; private set
  var asks = 0; private set
  private var askAt: Float? = null; private var idle = 0; private var lastTouch = 0f
  val parts = Particles(200)

  fun resize(width: Float, height: Float, dp: Float) {
    if (!(width >= 2f && height >= 2f) || (width == w && height == h)) return
    val first = w == 0f; w = width; h = height; reach = 46f * dp
    var b = max(reach * 1.05f, min(w, h) * 0.12f)
    // beside the friend where there's room, else above it
    r = min(h / 4.95f, w / 3.4f)
    if (w / 2 - r * 1.5f >= b * 2.4f) { face = Offset(w / 2, r * 1.72f); bubble = Rect(Offset(w / 2 + r * 1.5f + b * 1.2f, max(b * 1.15f, r * 0.9f)), b) }
    else { b = max(b, min(w, h) * 0.16f); r = min((h - b * 2.3f) / 4.95f, w / 3.4f); val top = (h - r * 4.95f + b * 2.3f) / 2; face = Offset(w / 2, top + r * 1.72f); bubble = Rect(Offset(w / 2, top - b * 1.25f), b) }
    if (first) arrive()
  }
  fun at(p: Part): List<Pair<Offset, Float>> = spots(friend, p).map { (o, s) -> face + o * r to s * r }

  private fun arrive() {
    if (friendAt > 0f || danceAt != null) friend = bag.next()
    friendAt = t; danceAt = null; foundAt = null; asked = null; touched = null; idle = 0
    queue = ArrayList(Part.entries.shuffled(rnd).take(PER_FRIEND))
    sink.animal(friend, 0.8f); askAt = t + max(HELLO, AnimalSounds.talkSecs(friend) + 0.3f)
  }
  private fun ask() {
    askAt = null
    if (asked == null || foundAt != null) { asked = queue.removeAt(0); foundAt = null; idle = 0 }
    askedAt = t; asks++
    sink.play(Sfx.xylo[4], 0.22f); say(asked!!, true)
  }

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt)
    if (w == 0f) return
    askAt?.let { if (t >= it) ask() }
    foundAt?.let { f -> if (danceAt == null && askAt == null && t - f >= LAUGH) { if (queue.isEmpty()) dance() else askAt = t } }
    danceAt?.let { if (t - it >= DANCE) arrive() }
    if (asked != null && foundAt == null && askAt == null && idle < MAX_IDLE && t - max(askedAt, lastTouch) > IDLE) { idle++; hintAt = t; ask() }
  }
  private fun dance() {
    danceAt = t; asked = null
    sink.play(Sfx.twinkle, 0.4f); sink.haptic(true); sink.animal(friend, 0.8f, 500)
    if (sink === GameSound) Finds.award?.invoke("nose")
    for (i in 0..2) parts.burst(w * (0.3f + 0.2f * i), h * 0.3f, 10, Pal.vivid, kind = 1 + i % 2, speed = r * 5f, size = r * 0.14f, up = r * 2f, decay = 0.6f)
  }

  /** How far [p] is from a part, 0 on it. */
  private fun away(p: Offset, part: Part) = at(part).minOf { (o, s) -> max(0f, (p - o).getDistance() - s) }
  /** What a tap at [p] means: the asked part gets the benefit of the doubt, but a finger right on an eye is on the eye. */
  fun hit(p: Offset): Part? {
    val near = Part.entries.minBy { away(p, it) }; val d = away(p, near)
    val a = asked
    if (a != null && foundAt == null) { val da = away(p, a); if (da <= reach && da <= d * BIAS) return a }
    return near.takeIf { d <= reach }
  }

  fun touch(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || w == 0f) return
    lastTouch = t
    if (danceAt != null) { sink.play(Sfx.bells[rnd.nextInt(10)], 0.3f); parts.burst(p.x, p.y, 6, Pal.vivid, kind = 1, speed = r * 3f, size = r * 0.12f, up = r, decay = 0.9f); return }
    val a = asked
    if ((p - bubble.center).getDistance() <= bubble.width * 0.62f) { if (a != null && foundAt == null && t - askedAt > SPEAK) ask(); sink.haptic(); return }
    val hit = hit(p)
    if (hit == null) { sink.play(Sfx.plip, 0.25f); return }
    if (foundAt != null) { if (t - touchedAt > 0.4f) { touched = hit; touchedAt = t; sink.play(Sfx.boings[2], 0.25f) }; return }   // still laughing: it wiggles, no more words
    touched = hit; touchedAt = t; sink.haptic(hit == a)
    if (a == null) { askAt = t + SPEAK + AGAIN; say(hit, false); sink.play(Sfx.boings[2], 0.25f); return }   // before the first question
    if (hit == a) {
      foundAt = t; askAt = null; hintAt = -10f
      sink.play(Sfx.giggle, 0.55f); say(a, false)
      for ((o, _) in at(a)) parts.burst(o.x, o.y, 9, listOf(Pal.pink, Pal.sun, Color.White), kind = 2, speed = r * 2.6f, size = r * 0.13f, up = r * 1.2f, decay = 0.8f)
    } else { sink.play(Sfx.boings[2], 0.25f); say(hit, false); askAt = t + SPEAK + AGAIN; if (idle < MAX_IDLE) hintAt = t + SPEAK }
  }
}

/** A whole friend: the usual face on a round body with arms and feet. [face] = middle of the face, [r] = head size. [tummy] and [toes] wiggle 0..1. */
internal fun DrawScope.drawWholeFriend(k: Critter, face: Offset, r: Float, t: Float, blink: Float, mouth: Float, look: Offset = Offset.Zero, tummy: Float = 0f, toes: Float = 0f, arms: Float = 0f) {
  fun o(x: Float, y: Float) = face + Offset(x * r, y * r)
  val body = if (k == Critter.COW || k == Critter.SHEEP) k.body.darken(0.06f) else k.body.darken(0.05f); val dark = body.darken(0.16f)
  val belly = if (k == Critter.PIG) Color(0xFFFFD9E3) else if (k == Critter.COW) Color(0xFFFFE3E8) else body.lighten(0.5f)
  drawOval(Pal.shadow.copy(alpha = 0.13f), o(-1.15f, 2.82f), Size(r * 2.3f, r * 0.32f))
  if (k != Critter.SHEEP) rotate(sin(t * 3f) * 10f, o(0.85f, 2.2f)) {
    drawPath(tmpPath().apply { moveTo(o(0.7f, 2.4f).x, o(0.7f, 2.4f).y); quadraticTo(o(1.3f, 2.5f).x, o(1.3f, 2.5f).y, o(1.38f, 1.98f).x, o(1.38f, 1.98f).y) }, dark, style = Stroke(r * 0.15f, cap = StrokeCap.Round)) }   // tail
  for (s in listOf(-1f, 1f)) rotate(s * (-28f - 45f * arms) + sin(t * 2f + s) * 4f, o(s * 0.75f, 1.25f)) { drawOval(dark, o(s * 0.75f - 0.2f, 1.15f), Size(r * 0.4f, r * 1.05f)) }   // arms
  val sx = 1f + 0.06f * tummy * sin(t * 24f)
  scale(sx, 2f - sx, o(0f, 1.8f)) {
    if (k == Critter.SHEEP) for (i in 0 until 12) { val a = i * PI.toFloat() / 6; drawCircle(Color(0xFFF1E7DA), r * 0.34f, o(cos(a) * 0.78f, 1.75f + sin(a) * 0.82f)) }
    drawOval(softRadial(listOf(body.lighten(0.18f), body, dark), o(-0.3f, 1.3f), r * 1.7f), o(-0.95f, 0.75f), Size(r * 1.9f, r * 2.05f))
    if (k == Critter.COW) { drawCircle(Color(0xFF3A3A3A), r * 0.24f, o(-0.62f, 1.35f)); drawCircle(Color(0xFF3A3A3A), r * 0.2f, o(0.68f, 2.1f)) }
    drawOval(belly, o(-0.6f, 1.12f), Size(r * 1.2f, r * 1.42f))
    drawArc(dark, 200f, 250f, false, o(-0.07f, 1.8f), Size(r * 0.14f, r * 0.14f), style = Stroke(r * 0.035f, cap = StrokeCap.Round))   // the navel
  }
  for (s in listOf(-1f, 1f)) rotate(toes * sin(t * 26f + s) * 9f, o(s * 0.5f, 2.72f)) {
    drawOval(dark, o(s * 0.5f - 0.42f, 2.46f), Size(r * 0.84f, r * 0.52f)); drawOval(dark.lighten(0.18f), o(s * 0.5f - 0.36f, 2.48f), Size(r * 0.72f, r * 0.38f))
    for (i in -1..1) drawCircle(belly, r * 0.085f, o(s * 0.5f + i * 0.21f, 2.78f - abs(i) * 0.04f))
  }
  drawCritter(k, face, r, look, blink, mouth)
}

@Composable
fun NoseScreen() { val speaker = rememberSpeaker(); val ctx = androidx.compose.ui.platform.LocalContext.current
  // a parent's own words first ([Message]), then the phone's voice
  val m = remember { lateinit var n: NoseModel; n = NoseModel(say = { p, ask -> if ((if (ask) Message.question(p) else Message.answer(p)).play(ctx) == null)
    speaker.value?.say(if (ask) NoseModel.question(n.friend, p) else NoseModel.answer(n.friend, p)) }); n }
  DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }
  NoseScreenFor(m) }

@Composable
internal fun NoseScreenFor(m: NoseModel) {
  val dp = 1.dp; val density = androidx.compose.ui.platform.LocalDensity.current.density
  val time = rememberTicker { dt, _ -> m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat(), density) }.multiTouch(Unit, onDown = { _, p -> m.touch(p) })) {
    m.resize(size.width, size.height, dp.toPx())
    val t = time.value; val r = m.r; val mm = size.minDimension
    modeBackdrop(Color(0xFFFFE9C9), Color(0xFFFFC7B8), t)
    // a round rug under the friend
    val feet = m.face + Offset(0f, r * 2.95f)
    drawOval(Color(0xFFF7A58F).copy(alpha = 0.55f), feet - Offset(r * 2.2f, r * 0.42f), Size(r * 4.4f, r * 0.84f)); drawOval(Color(0xFFFFE3D0).copy(alpha = 0.7f), feet - Offset(r * 1.8f, r * 0.32f), Size(r * 3.6f, r * 0.64f))

    val since = m.t - m.touchedAt; val wig = if (since in 0f..0.9f) 1f - since / 0.9f else 0f
    val laugh = m.foundAt?.let { (1f - (m.t - it) / NoseModel.LAUGH).coerceIn(0f, 1f) } ?: 0f
    val dance = m.danceAt != null; val asking = m.t - m.askedAt < 1.3f
    fun w(p: Part) = if (m.touched == p) wig else 0f
    // the part to find glows after a quiet while
    val hint = m.t - m.hintAt
    fun glow(p: Part, a: Float) { for ((o, s) in m.at(p)) drawCircle(softRadial(listOf(Pal.sun.copy(alpha = a), Pal.sun.copy(alpha = a * 0.6f), Color.Transparent), o, (s + r * 0.35f)), s + r * 0.35f, o) }
    val pop = (1f - exp(-(m.t - m.friendAt) * 7f) * cos((m.t - m.friendAt) * 11f)).coerceIn(0.02f, 1.15f)
    val hop = if (dance) abs(sin(t * 6f)) * r * 0.22f else 0f
    translate(0f, -hop) { scale(pop, pop, feet) { rotate((if (dance) sin(t * 6f) * 6f else 0f) + w(Part.EARS) * sin(t * 26f) * 7f, m.face + Offset(0f, r * 1.4f)) {
      val nose = 1f + 0.12f * w(Part.NOSE) * sin(t * 22f)
      scale(nose, 2f - nose, m.face) {
        drawWholeFriend(m.friend, m.face, r, t, if (w(Part.EYES) > 0f) (if (sin(t * 18f) > 0f) 1f else 0f) else if (laugh > 0.3f || (t % 3.3f) < 0.14f) 1f else 0f,
          if (laugh > 0f || dance) 0.5f + 0.5f * abs(sin(t * 11f)) else if (asking) 0.25f + 0.5f * abs(sin(t * 9f)) else 0f,
          Offset(sin(t * 0.7f) * 0.5f, 0.15f), w(Part.TUMMY), w(Part.TOES), if (dance || laugh > 0f) 1f else 0f)
      }
      val a = m.asked
      if (a != null && m.foundAt == null && hint in 0f..2.6f) { glow(a, 0.75f * sin(hint / 2.6f * PI.toFloat())); for ((o, s) in m.at(a)) drawCircle(Pal.sun, s + r * (0.16f + 0.04f * sin(t * 6f)), o, style = Stroke(r * 0.045f), alpha = sin(hint / 2.6f * PI.toFloat())) }
    } } }
    m.asked?.let { drawPartBubble(m, it, t, asking) }
    m.parts.draw(this)
    if (m.asked != null && m.foundAt == null && hint in 0.4f..2.4f) m.at(m.asked!!).last().let { (o, _) -> drawHand(o + Offset(r * 0.06f, r * 0.08f), mm * 0.055f, abs(sin(t * 3f))) }
  }
}

/** The question without words: a bubble with the part close up. */
private fun DrawScope.drawPartBubble(m: NoseModel, p: Part, t: Float, asking: Boolean) {
  val c = m.bubble.center; val b = m.bubble.width / 2 * (1f + (if (asking) 0.05f * sin(t * 9f) else 0f))
  val to = m.face + Offset(m.r * 0.5f, -m.r * 0.4f); val d = (to - c).let { it / max(1f, it.getDistance()) }
  for (i in 0..1) drawCircle(Color.White, b * (0.17f - 0.06f * i), c + d * (b * (1.14f + 0.26f * i)))
  softShadow(Rect(c + Offset(0f, b * 0.08f), b), b, b * 0.14f, Pal.shadow.copy(alpha = 0.18f))
  drawCircle(Color.White, b, c)
  val spots = NoseModel.spots(m.friend, p); val pair = p == Part.EYES || p == Part.TOES
  val mid = if (pair) Offset(0f, spots[0].first.y) else spots.last().first
  val r = b * when (p) { Part.TUMMY -> 0.85f; Part.TOES -> 0.72f; Part.EYES -> 1.15f; else -> 1.35f }
  clipPath(tmpPath().apply { addOval(Rect(c, b * 0.88f)) }) {
    drawRect(Color(0xFFDDF3FF), c - Offset(b, b), Size(b * 2, b * 2))
    drawWholeFriend(m.friend, c - mid * r, r, 0.3f, 0f, 0f)
  }
  if (m.foundAt != null) drawCircle(Color(0xFF6BCB77), b * 0.95f, c, style = Stroke(b * 0.1f))
}
