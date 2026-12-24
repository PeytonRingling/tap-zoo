package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.*
import kotlin.random.Random

/** An animal asleep in the dark, at a fraction of the screen. */
internal class Sleeper(val k: Critter, val fx: Float, val fy: Float) { var seen = 0f; var awakeAt: Float? = null; var talkAt = -10f }

/** Flashlight (v14.8, BarnTest): it's evening in the barn and her finger is the light. Sleepy animals wake when it finds them: eyes open, a
 *  call, a soft glow that stays. When all are awake the lamp comes on and everyone dances, then a new barn. The dark is a warm dusk, never
 *  black: every sleeper shows as a soft outline, breathing, so nobody is lost. Left alone, one of them stirs and glimmers. */
internal class BarnModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  companion object { const val WAKE = 0.3f; const val LINGER = 1.4f; const val DANCE = 4.5f; const val IDLE = 6f; const val DARK = 0.7f; const val STIR = 2.2f }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  var round = 0; private set
  var animals: List<Sleeper> = emptyList(); private set
  var doneAt: Float? = null; private set
  var stirAt = -10f; private set; var stirring = -1; private set
  /** The light of each finger; one that was lifted fades over [LINGER]. */
  class Light(var p: Offset) { var liftedAt: Float? = null }
  val lights = HashMap<Long, Light>()
  val parts = Particles(200)
  private val bag = Bag(Critter.entries, rnd); private var lastTouch = 0f; private var corner = 0f
  private val fold = FoldWatch()

  fun count() = if (round < 2) 3 else if (round < 5) 4 else 5
  val m get() = min(w, h)
  val r get() = min(m * 0.12f, sqrt(w * h) * 0.1f)
  val beam get() = m * 0.24f
  fun at(a: Sleeper) = Offset(a.fx * w, a.fy * h)
  fun glow(l: Light) = l.liftedAt?.let { 1f - ((t - it) / LINGER).coerceIn(0f, 1f) } ?: 1f
  /** 1 = dusk, 0 = the lamp is on. */
  fun dark() = doneAt?.let { val s = t - it; if (s < DANCE - 0.6f) (1f - s / 0.7f).coerceIn(0f, 1f) else ((s - DANCE + 0.6f) / 0.6f).coerceIn(0f, 1f) } ?: 1f

  fun resize(width: Float, height: Float, corner: Float = 0f) {
    if (!(width >= 2f && height >= 2f)) return
    w = width; h = height; this.corner = corner
    if (animals.isEmpty()) newBarn()
    fold.check(w, h) { kx, ky, _ -> for (l in lights.values) l.p = Offset(l.p.x * kx, l.p.y * ky) }
  }
  private fun newBarn() {
    // a loose grid of nests: apart from each other, below the home button on every screen (they are fractions, so folding keeps them apart)
    val n = count(); val nests = listOf(0.17f to 0.42f, 0.5f to 0.34f, 0.83f to 0.42f, 0.3f to 0.78f, 0.7f to 0.78f).shuffled(rnd).take(n)
    animals = nests.map { (x, y) -> Sleeper(bag.next(), x + (rnd.nextFloat() - 0.5f) * 0.05f, y + (rnd.nextFloat() - 0.5f) * 0.05f) }
    doneAt = null; stirring = -1
  }

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt)
    lights.entries.removeAll { glow(it.value) <= 0f }
    if (doneAt == null) for (a in animals) if (a.awakeAt == null) {
      val lit = lights.values.any { glow(it) > 0.5f && (it.p - at(a)).getDistance() < beam * 0.8f }
      a.seen = if (lit) a.seen + dt else max(0f, a.seen - dt)
      if (a.seen >= WAKE) wake(a)
    }
    doneAt?.let { if (t - it >= DANCE) { round++; newBarn() } }
    if (doneAt == null && lights.isEmpty() && t - max(lastTouch, stirAt) > IDLE) { stirAt = t; stirring = animals.indexOfFirst { it.awakeAt == null } }
  }
  private fun wake(a: Sleeper) {
    a.awakeAt = t; a.talkAt = t; val n = animals.count { it.awakeAt != null }; val p = at(a)
    sink.play(Sfx.xylo[(n * 2 - 1).coerceAtMost(9)], 0.4f); sink.animal(a.k, 0.85f, 200); sink.haptic(true)
    parts.burst(p.x, p.y, 14, listOf(Pal.sun, Color.White), kind = 1, speed = r * 5f, size = r * 0.15f, up = r * 2f, decay = 0.9f)
    if (n == animals.size) { doneAt = t + 0.6f; sink.play(Sfx.twinkle, 0.35f); if (sink === GameSound) Finds.award?.invoke("barn") }
  }

  fun down(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t; lights[id] = Light(p)
    val a = animals.firstOrNull { it.awakeAt != null && (at(it) - p).getDistance() < r * 1.4f * Ease.reach }
    if (a != null) { if (t - a.talkAt > 0.6f) { a.talkAt = t; sink.animal(a.k, 0.8f); sink.haptic() } } else sink.play(Sfx.plip, 0.2f)
  }
  fun move(id: Long, p: Offset) { if (!p.x.isFinite() || !p.y.isFinite()) return; lastTouch = t; val l = lights[id]; if (l == null) lights[id] = Light(p) else { l.p = p; l.liftedAt = null } }
  fun up(id: Long) { lastTouch = t; lights[id]?.liftedAt = t }
}

/** The inside of the barn, lit. */
private fun DrawScope.drawBarn(mm: Float) {
  drawRect(Brush.verticalGradient(listOf(Color(0xFFD98C5F), Color(0xFFB9693F))))
  val n = max(6, (size.width / (mm * 0.17f)).toInt())
  for (i in 1 until n) drawLine(Color(0x33502A18), Offset(size.width * i / n, 0f), Offset(size.width * i / n, size.height * 0.88f), mm * 0.006f)
  for (y in listOf(0.13f, 0.56f)) { drawRect(Color(0xFF8E4A2B), Offset(0f, size.height * y), Size(size.width, mm * 0.045f)); drawRect(Color(0x33FFFFFF), Offset(0f, size.height * y), Size(size.width, mm * 0.01f)) }
  val win = Rect(Offset(size.width * 0.5f, mm * 0.02f), mm * 0.1f)
  drawCircle(Color(0xFF8E4A2B), mm * 0.12f, win.center); drawCircle(Color(0xFF3C4C8C), mm * 0.1f, win.center); drawCircle(Color(0xFFFFF1B8), mm * 0.035f, win.center + Offset(mm * 0.02f, mm * 0.03f))
  drawRect(Color(0xFFE8C06A), Offset(0f, size.height * 0.88f), Size(size.width, size.height * 0.12f))
  for (i in 0 until 40) { val x = size.width * ((i * 0.618f) % 1f); val y = size.height * (0.88f + 0.1f * ((i * 0.37f) % 1f)); drawLine(Color(0xFFCB9B3E), Offset(x, y), Offset(x + mm * 0.04f * (if (i % 2 == 0) 1 else -1), y - mm * 0.02f), mm * 0.006f) }
}
private fun DrawScope.drawNest(c: Offset, r: Float) {
  drawOval(Color(0xFFCB9B3E), Offset(c.x - r * 1.4f, c.y + r * 0.45f), Size(r * 2.8f, r * 0.95f)); drawOval(Color(0xFFEBC871), Offset(c.x - r * 1.3f, c.y + r * 0.42f), Size(r * 2.6f, r * 0.75f))
  for (i in 0 until 9) { val x = c.x + r * (-1.2f + 0.3f * i); drawLine(Color(0xFFD9AC4C), Offset(x, c.y + r * 1.1f), Offset(x + r * 0.2f * (if (i % 2 == 0) 1 else -1), c.y + r * 0.6f), r * 0.06f) }
}

@Composable
fun BarnScreen() = BarnScreenFor(remember { BarnModel() })

@Composable
internal fun BarnScreenFor(m: BarnModel) {
  val time = rememberTicker { dt, _ -> m.step(dt) }
  val veil = remember { Paint() }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat()) }
    .multiTouch(Unit, onDown = { id, p -> m.down(id, p) }, onMove = { id, p -> m.move(id, p) }, onUp = { m.up(it) })) {
    m.resize(size.width, size.height)
    val t = time.value.let { m.t }; val mm = m.m; val r = m.r; val done = m.doneAt
    drawBarn(mm)
    val lampOn = 1f - m.dark()
    for ((i, a) in m.animals.withIndex()) {
      val up = a.awakeAt; val p = m.at(a); drawNest(p, r)
      val talk = t - a.talkAt; val hop = if (done != null && t > done) -abs(sin((t - done) * 6f + i)) * r * 0.35f else if (up != null && t - up < 0.5f) -sin((t - up) / 0.5f * PI.toFloat()) * r * 0.4f else 0f
      val breathe = 1f + 0.025f * sin(t * 1.5f + i)
      rotate(if (done != null && t > done) sin((t - done) * 7f + i) * 9f else if (up == null) 8f * (if (i % 2 == 0) 1 else -1) else 0f, p) {
        drawCritter(a.k, p + Offset(0f, hop + if (up == null) r * 0.18f else 0f), r * breathe, Offset(0f, if (up == null) 0.3f else 0f), if (up == null) 1f else if (((t + i) % 3.3f) < 0.14f) 1f else 0f,
          if (up != null && talk in 0.2f..1.4f) 0.4f + 0.5f * abs(sin(t * 12f)) else if (done != null) 0.6f else 0f) }
      if (up == null) { val z = (t * 0.35f + i * 0.4f) % 1f; drawStar(p + Offset(r * (0.8f + 0.3f * z), -r * (0.6f + z)), r * 0.12f, Color.White.copy(alpha = 0.7f * (1 - z)), 0f, 4) }
    }
    m.parts.draw(this)
    val dark = m.dark()
    if (dark > 0f) drawIntoCanvas { cv ->
      // the dusk is one layer with soft holes: her light, and a small glow around everyone who is awake
      cv.saveLayer(Rect(Offset.Zero, size), veil)
      drawRect(Color(0xFF16205C).copy(alpha = BarnModel.DARK * dark))
      fun hole(c: Offset, rad: Float, a: Float) = drawCircle(softRadial(listOf(Color.Black.copy(alpha = a), Color.Black.copy(alpha = a * 0.92f), Color.Transparent), c, rad), rad, c, blendMode = BlendMode.DstOut)
      for (l in m.lights.values) hole(l.p, m.beam, m.glow(l))
      for (a in m.animals) { val up = a.awakeAt; if (up != null) hole(m.at(a), r * 1.9f, 0.75f * ((t - up) * 2f).coerceIn(0f, 1f)) }
      val s = m.animals.getOrNull(m.stirring); val k = (t - m.stirAt) / BarnModel.STIR
      if (s != null && s.awakeAt == null && k in 0f..1f) hole(m.at(s), r * 1.6f, 0.5f * sin(k * PI.toFloat()))
      cv.restore()
    }
    for (l in m.lights.values) drawCircle(softRadial(listOf(Color(0x33FFF3B0), Color(0x22FFF3B0), Color.Transparent), l.p, m.beam), m.beam, l.p, alpha = m.glow(l) * dark)
    if (lampOn > 0f) drawCircle(softRadial(listOf(Color(0xFFFFF3B0).copy(alpha = 0.45f * lampOn), Color.Transparent), Offset(size.width / 2, 0f), mm * 0.9f), mm * 0.9f, Offset(size.width / 2, 0f))
  }
}
