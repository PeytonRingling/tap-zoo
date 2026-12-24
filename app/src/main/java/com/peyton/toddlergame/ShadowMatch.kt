package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.*
import kotlin.random.Random

/** An animal to put on its shadow. [spot] = which shadow is its own, [slot] = where it waits. */
internal class ShadowPiece(val k: Critter, val spot: Int, val slot: Int) {
  var x = 0f; var y = 0f; var gx = 0f; var gy = 0f; var finger = -1L; var travel = 0f
  var placed = false; var placedAt = -10f; var glowAt = -10f; var talkAt = -10f
}

/** Shadow match (ShadowTest): drag an animal onto its shadow. It snaps in from anywhere near; dropped elsewhere it just floats back
 *  and its shadow glows, so nothing is ever wrong. A tap makes the animal say its name and its shadow glow. Two animals at first, then
 *  three, then four where there's room. When all are home they dance and new friends come. */
internal class ShadowModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  companion object {
    const val EASY_ROUNDS = 2; const val MID_ROUNDS = 5
    const val REACH = 1.6f; const val SNAP = 1.7f; const val TAP_TRAVEL = 0.35f
    const val DANCE = 2.4f; const val GLOW = 1.8f; const val IDLE = 8f
    /** Animals whose outlines a toddler can tell apart; at most one from each group in a round. */
    val GROUPS = listOf(listOf(Critter.LION, Critter.SHEEP), listOf(Critter.TURKEY), listOf(Critter.ELEPHANT), listOf(Critter.CAT, Critter.PIG, Critter.OWL), listOf(Critter.DOG),
      listOf(Critter.DONKEY, Critter.HORSE), listOf(Critter.COW, Critter.GOAT), listOf(Critter.MONKEY), listOf(Critter.FROG), listOf(Critter.CHICK, Critter.DUCK), listOf(Critter.ROOSTER, Critter.HEN))
  }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  var round = 0; private set
  var roundAt = 0f; private set
  var doneAt: Float? = null; private set
  var pieces: List<ShadowPiece> = emptyList(); private set
  val parts = Particles(200)
  /** Each finished round plays the next line of a song. */
  internal val tune = TuneBits(sink)
  private val guide = Guide(); private val fold = FoldWatch(); private val groups = Bag(GROUPS, rnd); private var lastTouch = 0f; private var lastHint = 0f

  /** Four only fit side by side at a good size on a wide screen. */
  fun count(): Int { val room = if (w > h) 4 else 3
    return min(room, if (PlayOptions.adaptive) Ages.most(2 + guide.level) else Ages.steps(round, 2, EASY_ROUNDS, MID_ROUNDS)) }
  val r get() = min(w / (max(1, pieces.size) * 3.3f), h * 0.13f)
  fun shadow(i: Int) = Offset(w * (i + 0.5f) / max(1, pieces.size), h * 0.33f)
  fun home(slot: Int) = Offset(w * (slot + 0.5f) / max(1, pieces.size), h * 0.76f)

  fun resize(width: Float, height: Float) {
    if (!(width >= 2f && height >= 2f)) return
    w = width; h = height
    if (pieces.isEmpty()) newRound() else fold.check(w, h) { kx, ky, _ -> for (p in pieces) { p.x *= kx; p.y *= ky } }
  }
  private fun newRound() {
    fold.check(w, h) { _, _, _ -> }
    val n = count(); val gs = ArrayList<List<Critter>>(); repeat(n) { gs += groups.next(gs) }; val kinds = gs.map { it.random(rnd) }; val slots = (0 until n).shuffled(rnd)
    pieces = kinds.mapIndexed { i, k -> ShadowPiece(k, i, slots[i]) }
    pieces.forEach { val c = home(it.slot); it.x = c.x; it.y = c.y }
    doneAt = null; roundAt = t; lastHint = t
  }

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt)
    if (tune.step(dt)) parts.burst(w * 0.5f, h * 0.55f, 3, Pal.vivid, kind = 3, speed = min(w, h) * 0.6f, size = min(w, h) * 0.03f, up = min(w, h) * 0.5f, decay = 0.7f)
    val k = 1f - exp(-9f * dt)
    for (p in pieces) if (p.finger < 0) { val to = if (p.placed) shadow(p.spot) else home(p.slot); p.x += (to.x - p.x) * k; p.y += (to.y - p.y) * k }
    doneAt?.let { if (t - it >= DANCE) { round++; newRound() } }
    if (doneAt == null && t - max(lastTouch, lastHint) > IDLE) { lastHint = t; pieces.firstOrNull { !it.placed }?.glowAt = t }
  }

  fun down(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t
    val q = pieces.filter { it.finger < 0 }.minByOrNull { hypot(it.x - p.x, it.y - p.y) }?.takeIf { hypot(it.x - p.x, it.y - p.y) < r * REACH * Ease.reach }
    if (q == null) {   // an empty shadow: a soft note, and whoever belongs there gives a glow
      pieces.firstOrNull { !it.placed && (shadow(it.spot) - p).getDistance() < r * REACH }?.let { it.glowAt = t; sink.play(Sfx.plip, 0.4f); sink.haptic() }
      return
    }
    if (t - q.talkAt > 0.5f) { q.talkAt = t; sink.animal(q.k, 0.85f) }
    sink.haptic()
    if (q.placed) return
    q.finger = id; q.gx = q.x - p.x; q.gy = q.y - p.y; q.travel = 0f
  }
  fun move(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t
    val q = pieces.firstOrNull { it.finger == id } ?: return
    val nx = (p.x + q.gx).coerceIn(0f, w); val ny = (p.y + q.gy).coerceIn(0f, h)
    q.travel += hypot(nx - q.x, ny - q.y); q.x = nx; q.y = ny
  }
  fun up(id: Long) {
    lastTouch = t
    val q = pieces.firstOrNull { it.finger == id } ?: return
    q.finger = -1L
    val own = shadow(q.spot)
    if ((own - Offset(q.x, q.y)).getDistance() < r * SNAP) { place(q); return }
    q.glowAt = t   // a tap or a near miss: show where it lives
    if (q.travel > r * TAP_TRAVEL) { sink.play(Sfx.swish, 0.3f)
      if (pieces.any { it !== q && (shadow(it.spot) - Offset(q.x, q.y)).getDistance() < r * SNAP }) { guide.hit(false); sink.play(Sfx.boings[2], 0.25f) } }
  }
  private fun place(q: ShadowPiece) {
    q.placed = true; q.placedAt = t; guide.hit(true)
    val n = pieces.count { it.placed }; val c = shadow(q.spot)
    sink.play(Sfx.comboNotes[(n * 2 - 1).coerceIn(0, Sfx.comboNotes.size - 1)], 0.5f); sink.haptic(true)
    parts.burst(c.x, c.y, 18, kind = 1, speed = r * 6f, size = r * 0.16f, up = r * 2f, decay = 0.9f)
    if (n == pieces.size) { doneAt = t; sink.play(Sfx.twinkle, 0.3f); sink.play(Sfx.giggle, 0.25f); tune.next()
      if (sink === GameSound) Finds.award?.invoke("shadow") }
  }
}

/** [k] as a flat shadow. */
internal fun DrawScope.drawShadowOf(k: Critter, c: Offset, r: Float, color: Color) {
  drawIntoCanvas { cv -> cv.saveLayer(Rect(c, r * 2f), Paint().apply { colorFilter = ColorFilter.tint(color, BlendMode.SrcIn) }) }
  drawCritter(k, c, r, Offset.Zero, 0f, 0f)
  drawIntoCanvas { it.restore() }
}

@Composable
fun ShadowScreen() = ShadowScreenFor(remember { ShadowModel() })

@Composable
internal fun ShadowScreenFor(m: ShadowModel) {
  val time = rememberTicker { dt, _ -> m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat()) }
    .multiTouch(Unit, onDown = { id, p -> m.down(id, p) }, onMove = { id, p -> m.move(id, p) }, onUp = { m.up(it) })) {
    m.resize(size.width, size.height)
    val t = time.value; val mt = m.t; val r = m.r; val done = m.doneAt
    modeBackdrop(Color(0xFFFFF4DC), Color(0xFFDCD3FF), t)
    // a soft shelf for the animals that are still waiting
    clayRect(Rect(size.width * 0.03f, m.home(0).y - r * 1.45f, size.width * 0.97f, m.home(0).y + r * 1.45f), r * 0.5f, Color(0xFFFFFFFF).copy(alpha = 0.75f), 0.5f)
    val pop = min(1f, (mt - m.roundAt) * 4f).coerceAtLeast(0.01f)
    for (p in m.pieces) if (!p.placed || mt - p.placedAt < 0.25f) { val c = m.shadow(p.spot)
      val g = mt - p.glowAt
      if (g in 0f..ShadowModel.GLOW) { val a = sin(g / ShadowModel.GLOW * PI.toFloat())
        drawCircle(softRadial(listOf(Pal.sun.copy(alpha = 0.75f * a), Color.Transparent), c, r * 1.7f), r * 1.7f, c)
        drawCircle(Pal.sun.copy(alpha = a), r * (1.35f + 0.06f * sin(mt * 9f)), c, style = Stroke(r * 0.08f)) }
      drawShadowOf(p.k, c, r * pop, Color(0xFF6A5F9C)) }
    for (p in m.pieces.sortedBy { it.finger >= 0 }) {
      val held = p.finger >= 0; val a = mt - p.placedAt
      val hop = if (done != null) -abs(sin((mt - done) * 6f + p.spot)) * r * 0.25f else if (!p.placed && !held) sin(mt * 2f + p.slot * 1.7f) * r * 0.04f else 0f
      val s = r * pop * (if (held) 1.12f else if (p.placed && a < 0.5f) 1f + 0.2f * exp(-a * 6f) * sin(a * 24f) else 1f)
      val c = Offset(p.x, p.y + hop); val talk = mt - p.talkAt
      if (held) softShadow(Rect(c.x - r * 0.8f, c.y + r * 1.1f, c.x + r * 0.8f, c.y + r * 1.35f), r * 0.2f, r * 0.2f)
      rotate(if (done != null) sin((mt - done) * 8f + p.spot) * 8f else 0f, c) {
        drawCritter(p.k, c, s, Offset(0f, if (held) -0.4f else 0.1f), if (((mt + p.spot) % 3.3f) < 0.14f) 1f else 0f, if (talk in 0f..AnimalSounds.talkSecs(p.k)) 0.4f + 0.6f * abs(sin(mt * 12f)) else if (done != null) 0.7f else 0f) }
    }
    m.parts.draw(this)
  }
}
