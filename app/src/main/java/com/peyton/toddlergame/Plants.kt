package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.*
import kotlin.random.Random

/** What grows in a pot. */
internal enum class Plant(val color: Color) { SUNFLOWER(Color(0xFFFFC928)), TULIP(Color(0xFFFF5D73)), DAISY(Color(0xFFFFFFFF)), BLUEBELL(Color(0xFF6D8BFF)), POPPY(Color(0xFFFF7A3D)), STRAWBERRY(Color(0xFFE8304A)) }
/** [stage] 0 = a seed under the soil … [PlantModel.BLOOM] = in flower. [day] is the last day it grew. */
internal class Pot(var plant: Plant? = null, var stage: Int = 0, var day: Long = 0L) { var wet = 0f; var grewAt = -10f; var tapAt = -10f }

/** Little garden (v16, PlantsTest): four pots that remember. A tap on an empty one plants a seed; the watering can follows her finger. A
 *  seed sprouts with its first water, and after that a plant grows one step a day, when it is watered. Nothing ever wilts: a plant that is
 *  left alone waits. A flower in bloom that gets water on a later day moves to the meadow behind, and its pot is free for the next seed.
 *  Every touch answers, watered already or not: wiggles, bees, a splash. [today] is the day number; [save] keeps the garden. */
internal class PlantModel(saved: String = "", private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default, private val today: () -> Long, private val save: (String) -> Unit = {}) {
  companion object { const val POTS = 4; const val BLOOM = 4; const val MEADOW = 24; const val SOAK = 0.55f; const val TAP_POUR = 0.9f; const val IDLE = 7f }
  val pots = List(POTS) { Pot() }
  /** Flowers that have moved out of their pots, oldest first. */
  val meadow = ArrayList<Plant>()
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  /** The can: where its rose is, whether water comes out, and whose finger holds it. */
  var can = Offset.Zero; private set; var pourUntil = -1f; private set; private var finger = -1L
  val pouring get() = t < pourUntil || finger >= 0
  var beeAt = -10f; private set; var bee = 0; private set
  private var pourSound = -10f; private var lastTouch = 0f; var hintAt = -10f; private set
  val parts = Particles(220); private val bag = Bag(Plant.entries.toList(), rnd); private val fold = FoldWatch()

  init { try {
    val (a, b) = saved.take(1000).split('|').let { it[0] to it.getOrElse(1) { "" } }
    a.split(';').take(POTS).forEachIndexed { i, row -> val f = row.split(','); val k = Plant.entries.find { it.name == f[0] }; if (k != null) pots[i].let { it.plant = k; it.stage = f[1].toInt().coerceIn(0, BLOOM); it.day = f[2].toLong() } }
    b.split(',').mapNotNull { n -> Plant.entries.find { it.name == n } }.takeLast(MEADOW).let { meadow += it }
  } catch (_: Exception) {} }   // a damaged garden is just an emptier one
  fun saved() = pots.joinToString(";") { p -> p.plant?.let { "${it.name},${p.stage},${p.day}" } ?: "-" } + "|" + meadow.joinToString(",") { it.name }

  val m get() = min(w, h)
  /** One row where there is width for it, else two by two. */
  fun pot(i: Int): Rect { val one = w > h * 0.95f; val cols = if (one) POTS else 2; val pw = min(w / cols * 0.7f, if (one) h * 0.36f else h * 0.21f); val ph = pw * 0.68f
    val base = if (one) h * 0.92f else if (i < 2) h * 0.56f else h * 0.95f; val x = w * (i % cols + 0.5f) / cols
    return Rect(x - pw / 2, base - ph, x + pw / 2, base) }
  /** How tall a grown plant may be, above its pot. */
  val tall get() = pot(0).width * if (w > h * 0.95f && pot(0).top > pot(0).width * 1.9f) 1.55f else 1.2f
  fun reach(i: Int) = pot(i).let { Rect(it.left - it.width * 0.25f, it.top - tall, it.right + it.width * 0.25f, it.bottom + it.height * 0.2f) }
  fun at(p: Offset): Int = pots.indices.firstOrNull { reach(it).contains(p) } ?: -1
  fun resize(width: Float, height: Float) { if (!(width >= 2f && height >= 2f)) return; w = width; h = height; fold.check(w, h) { kx, ky, _ -> can = Offset(can.x * kx, can.y * ky); finger = -1L }; if (can == Offset.Zero) can = Offset(w * 0.5f, h * 0.3f) }
  /** Would water make this one grow today? */
  fun thirsty(p: Pot) = p.plant != null && (p.stage == 0 || p.day != today())

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt); if (w == 0f) return
    if (pouring) {
      if (t - pourSound > 0.95f) { pourSound = t; sink.play(Sfx.pour, 0.35f) }
      if (rnd.nextFloat() < dt * 26f) parts.burst(can.x + (rnd.nextFloat() - 0.5f) * m * 0.06f, can.y, 1, listOf(Color(0xFF6CC7F5), Color(0xFFB4E6FF)), speed = m * 0.12f, size = m * 0.011f, up = -m * 0.1f, decay = 1.2f)
      val i = at(can); if (i >= 0) { val p = pots[i]; if (p.plant != null && p.wet < 1f) { p.wet = min(1f, p.wet + dt / SOAK); if (p.wet >= 1f) watered(p, i) } }
    } else for (p in pots) if (p.wet > 0f) p.wet = max(0f, p.wet - dt * 0.12f)
    if (t - max(lastTouch, hintAt) > IDLE) { hintAt = t }
  }
  private fun watered(p: Pot, i: Int) {
    val c = pot(i); val d = today()
    if (!thirsty(p)) { p.tapAt = t; sink.play(Sfx.plops[i % 3], 0.35f); return }
    p.grewAt = t; sink.haptic(true)
    if (p.stage >= BLOOM) { // seeds blow over to the meadow and the pot is free
      meadow += p.plant!!; if (meadow.size > MEADOW) meadow.removeAt(0)
      p.plant = null; p.stage = 0; p.day = 0L; p.wet = 0f; sink.play(Sfx.twinkle, 0.4f); sink.play(Sfx.wheee, 0.25f)
      parts.burst(c.center.x, c.top - tall * 0.7f, 22, Pal.vivid, kind = 5, speed = m * 0.7f, size = m * 0.018f, up = m * 0.4f, decay = 0.5f)
    } else {
      p.stage++; p.day = d; sink.play(Sfx.xylo[p.stage * 2], 0.5f); sink.play(if (p.stage == BLOOM) Sfx.twinkle else Sfx.inflate, 0.35f)
      parts.burst(c.center.x, c.top - tall * 0.2f * p.stage, if (p.stage == BLOOM) 24 else 10, kind = 1, speed = m * 0.5f, size = m * 0.018f, up = m * 0.3f, decay = 0.8f)
      if (p.stage == BLOOM && sink === GameSound) Finds.award?.invoke("garden")
    }
    save(saved())
  }
  fun down(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || w == 0f) return
    lastTouch = t; val i = at(p)
    if (i >= 0 && pots[i].plant == null) { // a seed
      val o = pots[i]; o.plant = bag.next(pots.mapNotNull { it.plant }); o.stage = 0; o.day = today(); o.grewAt = t; o.wet = 0f; sink.play(Sfx.plip, 0.5f); sink.play(Sfx.boings[1], 0.3f); sink.haptic(); val c = pot(i)
      parts.burst(c.center.x, c.top, 8, listOf(Color(0xFF9A6A3A), Color(0xFF7A5230)), speed = m * 0.3f, size = m * 0.012f, up = m * 0.2f, decay = 1.4f); save(saved()); return }
    if (finger >= 0) return
    finger = id; pourSound = -10f; pourUntil = t + TAP_POUR; hold(p); sink.haptic()
    if (i >= 0) { pots[i].tapAt = t; if (pots[i].stage == BLOOM && t - beeAt > 1.5f) { beeAt = t; bee = i; sink.play(Sfx.swish, 0.2f) } }
  }
  /** The can hangs a little above the finger, where she can see it pour; over a pot it waters that pot. */
  private fun hold(p: Offset) { can = Offset(p.x.coerceIn(0f, w), (p.y - m * 0.03f).coerceIn(m * 0.12f, h)) }
  fun move(id: Long, p: Offset) { if (id == finger && p.x.isFinite() && p.y.isFinite()) { lastTouch = t; hold(p) } }
  fun up(id: Long) { if (id == finger) finger = -1L }
}

/** The plant in its pot; [g] = growing height 0..1 of [tall] for a smooth step up. */
internal fun DrawScope.drawPlant(k: Plant, stage: Float, foot: Offset, tall: Float, sway: Float) {
  val green = Color(0xFF4CAF50); val dark = Color(0xFF3B8F40)
  if (stage < 0.05f) return
  val hgt = tall * (0.1f + 0.62f * (stage / PlantModel.BLOOM).coerceIn(0f, 1f)) * if (k == Plant.STRAWBERRY) 0.7f else 1f; val top = foot + Offset(sway * hgt * 0.16f, -hgt); val s = tall * 0.1f
  drawPath(tmpPath().apply { moveTo(foot.x, foot.y); quadraticTo(foot.x, foot.y - hgt * 0.5f, top.x, top.y) }, green, style = Stroke(tall * 0.035f, cap = StrokeCap.Round))
  val pairs = min(3, ceil(stage).toInt())
  for (i in 0 until pairs) { val y = foot.y - hgt * (0.22f + 0.24f * i); val q = s * (0.75f + 0.35f * min(1f, stage / 2f)) * (1f - 0.15f * i); for (d in listOf(-1f, 1f)) rotate(d * 28f + sway * 8f, Offset(foot.x, y)) { drawOval(if (d < 0) green else dark, Offset(foot.x + (if (d < 0) -q * 1.9f else 0f), y - q * 0.45f), Size(q * 1.9f, q * 0.9f)) } }
  if (stage < 2.5f) { drawCircle(Color(0xFF8BD98E), s * 0.4f, top); return }
  val open = ((stage - 3f)).coerceIn(0f, 1f); val r = s * (0.75f + 1.05f * open)
  if (open <= 0f) { drawOval(k.color.let { if (k == Plant.DAISY) Color(0xFFF7E9FF) else it }, top - Offset(s * 0.5f, s * 0.95f), Size(s, s * 1.3f)); drawArc(dark, 0f, 180f, true, top - Offset(s * 0.55f, s * 0.35f), Size(s * 1.1f, s * 0.9f)); return }
  when (k) {
    Plant.SUNFLOWER -> { for (i in 0 until 14) rotate(i * 360f / 14 + sway * 10f, top) { drawOval(if (i % 2 == 0) k.color else k.color.darken(0.08f), top + Offset(-r * 0.2f, -r * 1.25f), Size(r * 0.4f, r * 0.85f)) }; drawCircle(Color(0xFF7A4B24), r * 0.55f, top); smile(top, r * 0.5f, Color(0xFFFFE9B8)) }
    Plant.DAISY, Plant.POPPY -> { val n = if (k == Plant.DAISY) 10 else 6; for (i in 0 until n) rotate(i * 360f / n + sway * 10f, top) { val wide = if (k == Plant.DAISY) 0.42f else 0.9f; drawOval(if (k == Plant.DAISY) Color.White else if (i % 2 == 0) k.color else k.color.darken(0.07f), top + Offset(-r * wide / 2, -r * 1.1f), Size(r * wide, r * 0.95f)) }
      drawCircle(if (k == Plant.DAISY) Pal.sun else Color(0xFF4A2B45), r * 0.42f, top); smile(top, r * 0.4f, if (k == Plant.DAISY) Pal.ink else Color(0xFFFFE9B8)) }
    Plant.TULIP -> { drawPath(tmpPath().apply { moveTo(top.x - r * 0.75f, top.y - r * 0.9f); lineTo(top.x - r * 0.35f, top.y - r * 0.5f); lineTo(top.x, top.y - r * 1.15f); lineTo(top.x + r * 0.35f, top.y - r * 0.5f); lineTo(top.x + r * 0.75f, top.y - r * 0.9f); quadraticTo(top.x + r * 0.95f, top.y + r * 0.6f, top.x, top.y + r * 0.6f); quadraticTo(top.x - r * 0.95f, top.y + r * 0.6f, top.x - r * 0.75f, top.y - r * 0.9f); close() }, k.color); smile(top, r * 0.45f, Color.White) }
    Plant.BLUEBELL -> for (i in 0 until 4) { val c = top + Offset((if (i % 2 == 0) -1 else 1) * r * 0.55f, (i - 1) * r * 0.5f); drawArc(k.color.lighten(0.08f * (i % 2)), 180f, 180f, true, c - Offset(r * 0.42f, r * 0.42f), Size(r * 0.84f, r * 1.1f)); for (d in -1..1) drawCircle(k.color, r * 0.15f, c + Offset(d * r * 0.27f, r * 0.13f)); if (i == 2) smile(c - Offset(0f, r * 0.02f), r * 0.24f, Color.White) }
    Plant.STRAWBERRY -> for (i in 0 until 3) { val c = top + Offset((i - 1) * r * 1.0f, r * (if (i == 1) -0.2f else 0.5f)); drawPath(tmpPath().apply { moveTo(c.x - r * 0.5f, c.y - r * 0.25f); quadraticTo(c.x, c.y - r * 0.55f, c.x + r * 0.5f, c.y - r * 0.25f); quadraticTo(c.x + r * 0.42f, c.y + r * 0.45f, c.x, c.y + r * 0.72f); quadraticTo(c.x - r * 0.42f, c.y + r * 0.45f, c.x - r * 0.5f, c.y - r * 0.25f); close() }, k.color)
      for (d in -1..1) rotate(d * 40f, c - Offset(0f, r * 0.38f)) { drawOval(dark, c + Offset(-r * 0.1f, -r * 0.62f), Size(r * 0.2f, r * 0.32f)) }; if (i == 1) smile(c, r * 0.34f, Color.White) else for (q in 0 until 4) drawCircle(Color(0xFFFFE08A), r * 0.045f, c + Offset((q % 2 - 0.5f) * r * 0.35f, (q / 2 - 0.3f) * r * 0.32f)) }
  }
}
private fun DrawScope.smile(c: Offset, r: Float, ink: Color) { for (s in listOf(-1f, 1f)) drawCircle(ink, r * 0.13f, c + Offset(s * r * 0.36f, -r * 0.12f)); drawArc(ink, 20f, 140f, false, c - Offset(r * 0.34f, r * 0.22f), Size(r * 0.68f, r * 0.62f), style = Stroke(r * 0.12f, cap = StrokeCap.Round)) }

internal fun DrawScope.drawPot(b: Rect, color: Color, wet: Float) {
  drawOval(Pal.shadow.copy(alpha = 0.16f), Offset(b.left, b.bottom - b.height * 0.1f), Size(b.width, b.height * 0.2f))
  drawPath(tmpPath().apply { moveTo(b.left + b.width * 0.06f, b.top + b.height * 0.2f); lineTo(b.right - b.width * 0.06f, b.top + b.height * 0.2f); lineTo(b.right - b.width * 0.2f, b.bottom); lineTo(b.left + b.width * 0.2f, b.bottom); close() }, Brush.horizontalGradient(listOf(color.lighten(0.2f), color, color.darken(0.12f)), b.left, b.right))
  clayRect(Rect(b.left, b.top, b.right, b.top + b.height * 0.28f), b.height * 0.1f, color.lighten(0.08f), 0.3f)
  drawOval(Color(0xFF8A5F3A).let { Color(it.red * (1 - 0.35f * wet), it.green * (1 - 0.35f * wet), it.blue * (1 - 0.3f * wet)) }, Offset(b.left + b.width * 0.07f, b.top - b.height * 0.05f), Size(b.width * 0.86f, b.height * 0.2f))
}
/** The can with its rose at [tip]. */
internal fun DrawScope.drawCan(tip: Offset, s: Float, tilt: Float, color: Color = Pal.sky) = rotate(tilt, tip) {
  val b = Rect(tip.x + s * 0.55f, tip.y - s * 0.75f, tip.x + s * 1.35f, tip.y + s * 0.05f)
  drawArc(color.darken(0.2f), -70f, 160f, false, Offset(b.right - s * 0.3f, b.top + s * 0.05f), Size(s * 0.6f, s * 0.62f), style = Stroke(s * 0.1f, cap = StrokeCap.Round))
  drawLine(color.darken(0.1f), Offset(b.left + s * 0.05f, b.bottom - s * 0.18f), tip + Offset(s * 0.08f, -s * 0.08f), s * 0.14f, StrokeCap.Round); drawOval(color.darken(0.22f), tip - Offset(s * 0.14f, s * 0.16f), Size(s * 0.24f, s * 0.26f))
  clayRect(b, s * 0.14f, color, 0.4f); drawHeart(b.center + Offset(0f, s * 0.02f), s * 0.14f, Color.White)
}

@Composable fun PlantsScreen() {
  val m = remember { PlantModel(Prefs.sp?.getString("garden", "").orEmpty(), today = { java.time.LocalDate.now().toEpochDay() }, save = { Prefs.sp?.edit()?.putString("garden", it)?.apply() }) }
  PlantsScreenFor(m)
}

@Composable internal fun PlantsScreenFor(m: PlantModel) {
  val time = rememberTicker { dt, _ -> m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat()) }
    .multiTouch(Unit, onDown = { id, p -> m.down(id, p) }, onMove = { id, p -> m.move(id, p) }, onUp = { m.up(it) })) {
    m.resize(size.width, size.height)
    val t = time.value; val mt = m.t; val mm = size.minDimension; val (c1, c2) = MODE_BG.getValue(Mode.PLANTS); modeBackdrop(c1, c2, t)
    val sky = if (m.pot(0).bottom < size.height * 0.7f) 0.3f else 0.4f; val sun = Offset(size.width * 0.8f, size.height * 0.13f)
    for (i in 0 until 10) rotate(i * 36f + t * 5f, sun) { drawLine(Color(0x66FFD54A), sun - Offset(0f, mm * 0.095f), sun - Offset(0f, mm * 0.125f), mm * 0.014f, StrokeCap.Round) }
    drawCircle(Color(0xFFFFDD6E), mm * 0.075f, sun)
    hills(Color(0xFFB9E59C), size.height * sky, size.height * 0.05f, 0f); hills(Color(0xFFA3DA86), size.height * (sky + 0.18f), size.height * 0.04f, 1f)
    // the meadow: what has already flowered here
    m.meadow.forEachIndexed { i, k -> val row = i % 3; val f = Offset(size.width * (0.04f + 0.92f * ((i * 0.381966f + 0.13f) % 1f)), size.height * (sky + 0.03f + 0.045f * row)); drawPlant(k, 4f, f, mm * (0.17f + 0.03f * row), sin(t * 1.3f + i) * 0.7f) }
    val cols = listOf(Color(0xFFE58A5B), Color(0xFF7FA8F0), Color(0xFFF2B441), Color(0xFFB78BE8))
    m.pots.forEachIndexed { i, p -> val b = m.pot(i); val g = ((mt - p.grewAt) / 0.7f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }; val tap = mt - p.tapAt; val wob = if (tap in 0f..1f) sin(tap * 18f) * (1f - tap) else 0f
      drawPot(b, cols[i], p.wet); val foot = Offset(b.center.x, b.top + b.height * 0.04f)
      val k = p.plant
      if (k == null) { val hint = mt - m.hintAt; val a = if (hint in 0f..2f) sin(hint / 2f * PI.toFloat()) else 0f; val q = b.width * (0.13f + 0.02f * sin(t * 2.4f + i) + 0.04f * a)   // a seed waiting above an empty pot
        val c = foot - Offset(0f, b.width * 0.24f + sin(t * 2f + i) * b.width * 0.02f); drawCircle(Color.White.copy(alpha = 0.55f), q * 1.5f, c); rotate(24f, c) { drawOval(Color(0xFF9A6A3A), c - Offset(q * 0.5f, q * 0.75f), Size(q, q * 1.5f)); drawOval(Color(0xFFC79A66), c - Offset(q * 0.28f, q * 0.5f), Size(q * 0.24f, q * 0.6f)) } }
      else {
        if (p.stage == 0) for (d in -1..1) drawCircle(Color(0xFF6E4A2B), b.width * 0.03f, foot + Offset(d * b.width * 0.09f, -b.width * 0.015f * (1 - abs(d))))
        drawPlant(k, if (g < 1f && p.stage > 0) p.stage - 1 + g else p.stage.toFloat(), foot, m.tall, sin(t * 1.4f + i * 1.7f) * 0.5f + wob * 2f)
        if (m.thirsty(p) && !m.pouring) { val c = foot + Offset(b.width * 0.42f, -b.width * (0.2f + 0.03f * sin(t * 3f + i))); val q = b.width * 0.085f   // a drop: it could use some water
          drawCircle(Color.White.copy(alpha = 0.8f), q * 1.9f, c); drawPath(tmpPath().apply { moveTo(c.x, c.y - q * 1.3f); quadraticTo(c.x + q * 1.5f, c.y + q * 0.9f, c.x, c.y + q); quadraticTo(c.x - q * 1.5f, c.y + q * 0.9f, c.x, c.y - q * 1.3f); close() }, Color(0xFF46B1EE)) }
      } }
    val bee = mt - m.beeAt; if (bee in 0f..3f) { val b = m.pot(m.bee); val c = Offset(b.center.x + sin(bee * 3.2f) * b.width * 0.55f, b.top - m.tall * 0.72f + cos(bee * 4.3f) * b.width * 0.16f - max(0f, bee - 2.2f) * mm); val q = mm * 0.022f
      for (d in listOf(-1f, 1f)) drawOval(Color.White.copy(alpha = 0.75f), c + Offset(-q * 0.4f + d * q * 0.45f, -q * (1.7f + 0.3f * sin(t * 60f))), Size(q * 0.9f, q * 1.3f)); drawOval(Pal.sun, c - Offset(q * 1.2f, q * 0.8f), Size(q * 2.4f, q * 1.6f)); for (d in 0..1) drawLine(Pal.ink, c + Offset(-q * 0.3f + d * q * 0.7f, -q * 0.65f), c + Offset(-q * 0.3f + d * q * 0.7f, q * 0.65f), q * 0.3f); drawCircle(Pal.ink, q * 0.16f, c + Offset(-q * 0.8f, -q * 0.15f)) }
    m.parts.draw(this)
    val s = mm * 0.2f
    if (m.pouring) { for (i in -1..1) drawLine(Color(0xAA6CC7F5), m.can + Offset(i * s * 0.09f, s * 0.05f), m.can + Offset(i * s * 0.16f, s * 0.42f), s * 0.035f, StrokeCap.Round); drawCan(m.can, s, -22f + sin(t * 8f) * 3f) }
    else { val c = Offset(size.width * 0.5f, max(size.height * 0.2f, s)) + Offset(-s * 0.7f, sin(t * 1.7f) * s * 0.05f); drawCan(c, s, 6f) }
  }
}
