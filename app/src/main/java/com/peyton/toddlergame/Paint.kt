package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import kotlin.math.*
import kotlin.random.Random

internal class Pt(val x: Float, val y: Float, val t: Float, val hue: Float)
/** style 0 rainbow (hue drifts as you draw), 1 gold sparkle, 2 pearl sparkle. */
internal class Trail(var hue: Float, val style: Int = 0) { val pts = ArrayList<Pt>(); var lastNoteT = -1f; var noteX = 0f; var noteY = 0f; var done = false }

internal class PaintModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  val trails = ArrayList<Trail>(); val active = HashMap<Long, Trail>()
  val parts = Particles().apply { gravity = -60f }
  val stars = List(70) { Offset(rnd.nextFloat(), rnd.nextFloat()) }
  var w = 1f; var h = 1f; var t = 0f; var lastTouch = 0f; var hueSeed = 0f; var strokes = 0
  /** Every stroke is a rainbow one except the 4th and 8th of each 8: gold sparkle, then pearl sparkle. */
  fun styleFor(n: Int) = when ((n - 1).mod(8)) { 3 -> 1; 7 -> 2; else -> 0 }
  fun note(tr: Trail, p: Offset) {
    val idx = ((1 - p.y / h) * Sfx.PENTA.size).toInt().coerceIn(0, Sfx.PENTA.size - 1)
    sink.play(Sfx.bells[idx], 0.35f); tr.lastNoteT = t; tr.noteX = p.x; tr.noteY = p.y
  }
  fun down(id: Long, p: Offset) {
    lastTouch = t; hueSeed = (hueSeed + 47f) % 360f
    strokes++; val tr = Trail(hueSeed, styleFor(strokes)); tr.pts += Pt(p.x, p.y, t, tr.hue); trails += tr; active[id] = tr
    note(tr, p); sink.haptic(); parts.burst(p.x, p.y, 10, kind = 1, speed = 350f, size = 14f, up = 0f, decay = 1.2f)
  }
  fun move(id: Long, p: Offset) {
    lastTouch = t
    val tr = active[id] ?: return
    val last = tr.pts.lastOrNull()
    if (last == null) {
      // Held still past the fade, or displaced by another finger at the point cap.
      tr.pts += Pt(p.x, p.y, t, tr.hue)
      note(tr, p)
      return
    }
    val d = hypot(p.x - last.x, p.y - last.y); if (d < 5f) return
    tr.hue = (tr.hue + d * 0.3f) % 360f; tr.pts += Pt(p.x, p.y, t, tr.hue)
    if (hypot(p.x - tr.noteX, p.y - tr.noteY) > min(w, h) * 0.08f && t - tr.lastNoteT > 0.11f) note(tr, p)
    if (rnd.nextFloat() < 0.35f) parts.burst(p.x, p.y, 1, listOf(Color.hsv(tr.hue, 0.5f, 1f), Color.White), kind = 1, speed = 120f, size = 10f, up = 0f, decay = 1.3f)
    if (tr.style > 0 && rnd.nextFloat() < 0.5f) parts.burst(p.x, p.y, 1, listOf(Color(0xFFFFE680), Color.White), kind = 1, speed = 200f, size = 13f, up = 0f, decay = 1.1f)   // sparkle trail
  }
  fun up(id: Long) { active.remove(id)?.done = true }
  fun step(dt: Float) {
    var total = 0
    for (tr in trails) {
      var expired = 0
      while (expired < tr.pts.size && t - tr.pts[expired].t > 4f) expired++
      if (expired > 0) tr.pts.subList(0, expired).clear()
      total += tr.pts.size
    }
    for (tr in trails) {
      if (total <= 1800) break
      val drop = min(total - 1800, tr.pts.size)
      tr.pts.subList(0, drop).clear()
      total -= drop
    }
    trails.removeAll { it.done && it.pts.isEmpty() }
    parts.step(dt)
  }
}

@Composable
fun PaintScreen() {
  val m = remember { PaintModel() }; val mix = remember { MixModel() }; var mixing by remember { mutableStateOf(false) }
  // the round button (top right) turns the canvas into a mixing palette and back
  val side = 92f * androidx.compose.ui.platform.LocalDensity.current.density
  fun button() = androidx.compose.ui.geometry.Rect(m.w - side * 1.08f, side * 0.08f, m.w - side * 0.08f, side * 1.08f)
  val time = rememberTicker { dt, t -> m.t = t; m.step(dt); if (mixing) mix.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.w = it.width.toFloat(); m.h = it.height.toFloat() }.multiTouch(Unit, onDown = { id, p ->
    if (button().contains(p)) { m.active.keys.toList().forEach(m::up); mix.drop(); mixing = !mixing; m.lastTouch = m.t; GameSound.play(Sfx.chime, 0.4f); GameSound.haptic() }
    else if (mixing) mix.down(id, p) else m.down(id, p)
  }, onMove = { id, p -> if (mixing) mix.move(id, p) else if (id in m.active) m.move(id, p) }, onUp = { m.up(it); mix.up(it) })) {
    val t = time.value; m.w = size.width; m.h = size.height; mix.resize(size.width, size.height, side * 1.1f)
    if (mixing) { drawMixing(mix); drawMixButton(button(), true, t); return@Canvas }
    modeBackdrop(Color(0xFF0B0B2E), Color(0xFF3A0F4F), t, night = true, calm = true)   // nothing moving behind her drawing
    m.stars.forEachIndexed { i, s -> drawCircle(Color.White.copy(alpha = 0.25f + 0.25f * sin(t * 2f + i)), 2.5f + (i % 3), Offset(s.x * size.width, s.y * size.height)) }
    val base = min(size.width, size.height) * 0.035f
    for (tr in m.trails) {
      val pts = tr.pts
      for (i in 1 until pts.size) {
        val a = pts[i - 1]; val b = pts[i]; val age = t - b.t
        val al = (1f - (age - 2.5f) / 1.5f).coerceIn(0f, 1f)
        val col = when (tr.style) { 1 -> Color.hsv(40f + (i % 6) * 3f, 0.78f, 1f); 2 -> Color.hsv(b.hue, 0.28f, 1f); else -> Color.hsv(b.hue, 0.85f, 1f) }
        val s = Offset(a.x, a.y); val e = Offset(b.x, b.y)
        drawLine(col.copy(alpha = 0.12f * al), s, e, base * 2.6f, StrokeCap.Round)
        drawLine(col.copy(alpha = 0.4f * al), s, e, base * 1.3f, StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.9f * al), s, e, base * 0.4f, StrokeCap.Round)
        if (tr.style > 0 && i % 5 == 0) drawStar(e, base * (0.5f + 0.5f * abs(sin(t * 9f + i))), Color.White.copy(alpha = 0.9f * al), t * 40f, points = 4)
      }
      if (pts.size == 1) drawCircle(Color.hsv(pts[0].hue, 0.85f, 1f).copy(alpha = 0.5f), base * 1.3f, Offset(pts[0].x, pts[0].y))
    }
    m.parts.draw(this)
    if (t - m.lastTouch > 6f) { val c = Offset(size.width / 2 + cos(t * 1.5f) * base * 6, size.height / 2 + sin(t * 3f) * base * 3)
      drawCircle(Color.hsv((t * 60f) % 360f, 0.7f, 1f).copy(alpha = 0.5f), base, c); drawHand(c, base * 1.6f, 1f) }
    drawMixButton(button(), false, t)
  }
}
