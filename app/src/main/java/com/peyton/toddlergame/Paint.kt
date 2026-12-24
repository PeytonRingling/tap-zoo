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
  companion object {
    /** What "keep it" puts in the picture: the strokes of the last [INK_SECS] seconds, at most [INK_POINTS] points. */
    const val INK_SECS = 90f; const val INK_POINTS = 3000
    /** A dot or two isn't a painting yet. */
    const val KEEP_POINTS = 12
    const val SHOW = 2.6f
  }
  /** Copies of the strokes that don't fade, for [keep]; the ones on screen are [trails]. */
  val ink = ArrayList<Trail>(); private val inkOf = HashMap<Long, Trail>()
  /** The picture just kept: it shows for [SHOW] seconds, then flies off to the art corner. */
  var keptAt = -10f; private set
  val canKeep get() = t - keptAt > SHOW && ink.sumOf { it.pts.size } >= KEEP_POINTS
  /** The strokes to paint into the picture, or null when there is nothing (new) to keep. Starts a fresh sheet. */
  fun keep(): List<Trail>? {
    if (!canKeep) { sink.play(Sfx.plip, 0.25f); return null }
    val all = ArrayList(ink); ink.clear(); inkOf.clear(); keptAt = t; lastTouch = t
    sink.play(Sfx.twinkle, 0.45f); sink.haptic(true)
    return all
  }
  private fun ink(id: Long, tr: Trail, p: Pt) {
    val copy = inkOf[id]?.takeIf { it.style == tr.style } ?: Trail(tr.hue, tr.style).also { inkOf[id] = it; ink += it }
    copy.pts += p
    var n = ink.sumOf { it.pts.size }
    while (ink.size > 1 && (n > INK_POINTS || t - ink[0].pts.last().t > INK_SECS)) n -= ink.removeAt(0).pts.size
    if (n > INK_POINTS) copy.pts.subList(0, n - INK_POINTS).clear()
  }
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
    inkOf.remove(id); ink(id, tr, tr.pts.last())
    note(tr, p); sink.haptic(); parts.burst(p.x, p.y, 10, kind = 1, speed = 350f, size = 14f, up = 0f, decay = 1.2f)
  }
  fun move(id: Long, p: Offset) {
    lastTouch = t
    val tr = active[id] ?: return
    val last = tr.pts.lastOrNull()
    if (last == null) {
      // Held still past the fade, or displaced by another finger at the point cap.
      tr.pts += Pt(p.x, p.y, t, tr.hue); ink(id, tr, tr.pts.last())
      note(tr, p)
      return
    }
    val d = hypot(p.x - last.x, p.y - last.y); if (d < 5f) return
    tr.hue = (tr.hue + d * 0.3f) % 360f; tr.pts += Pt(p.x, p.y, t, tr.hue); ink(id, tr, tr.pts.last())
    if (hypot(p.x - tr.noteX, p.y - tr.noteY) > min(w, h) * 0.08f && t - tr.lastNoteT > 0.11f) note(tr, p)
    if (rnd.nextFloat() < 0.35f) parts.burst(p.x, p.y, 1, listOf(Color.hsv(tr.hue, 0.5f, 1f), Color.White), kind = 1, speed = 120f, size = 10f, up = 0f, decay = 1.3f)
    if (tr.style > 0 && rnd.nextFloat() < 0.5f) parts.burst(p.x, p.y, 1, listOf(Color(0xFFFFE680), Color.White), kind = 1, speed = 200f, size = 13f, up = 0f, decay = 1.1f)   // sparkle trail
  }
  fun up(id: Long) { active.remove(id)?.done = true; inkOf.remove(id) }
  private val fold = FoldWatch()
  fun step(dt: Float) {
    // folding or opening the phone: the sheet for "keep it" is stretched to the new screen
    fold.check(w, h) { kx, ky, _ -> for (tr in ink) for (i in tr.pts.indices) tr.pts[i] = tr.pts[i].let { Pt(it.x * kx, it.y * ky, it.t, it.hue) } }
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
fun PaintScreen() { val ctx = androidx.compose.ui.platform.LocalContext.current; PaintScreenFor(remember { PaintModel() }) { Paintings.keep(ctx, it) } }

@Composable
internal fun PaintScreenFor(m: PaintModel, onKeep: (androidx.compose.ui.graphics.ImageBitmap) -> Unit = {}) {
  val mix = remember { MixModel() }; var mixing by remember { mutableStateOf(false) }
  // the round button (top right) turns the canvas into a mixing palette and back
  val side = 92f * androidx.compose.ui.platform.LocalDensity.current.density
  fun button() = androidx.compose.ui.geometry.Rect(m.w - side * 1.08f, side * 0.08f, m.w - side * 0.08f, side * 1.08f)
  // beside it: keep this picture
  fun keepButton() = button().translate(Offset(-side * 1.12f, 0f))
  var kept by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
  val time = rememberTicker { dt, t -> m.t = t; m.step(dt); if (kept != null && t - m.keptAt > PaintModel.SHOW) kept = null; if (mixing) mix.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.w = it.width.toFloat(); m.h = it.height.toFloat() }.multiTouch(Unit, onDown = { id, p ->
    if (button().contains(p)) { m.active.keys.toList().forEach(m::up); mix.drop(); mixing = !mixing; m.lastTouch = m.t; GameSound.play(Sfx.chime, 0.4f); GameSound.haptic() }
    else if (!mixing && keepButton().contains(p)) m.keep()?.let { ink -> val img = Paintings.picture(ink, m.w, m.h); kept = img; onKeep(img) }
    else if (mixing) mix.down(id, p) else m.down(id, p)
  }, onMove = { id, p -> if (mixing) mix.move(id, p) else if (id in m.active) m.move(id, p) }, onUp = { m.up(it); mix.up(it) })) {
    val t = time.value; m.w = size.width; m.h = size.height; mix.resize(size.width, size.height, side * 1.1f)
    if (mixing) { drawMixing(mix); drawMixButton(button(), true, t); return@Canvas }
    modeBackdrop(Color(0xFF0B0B2E), Color(0xFF3A0F4F), t, night = true, calm = true)   // nothing moving behind her drawing
    m.stars.forEachIndexed { i, s -> drawCircle(Color.White.copy(alpha = 0.25f + 0.25f * sin(t * 2f + i)), 2.5f + (i % 3), Offset(s.x * size.width, s.y * size.height)) }
    val base = min(size.width, size.height) * 0.035f
    for (tr in m.trails) drawTrail(tr, base, 1f, t) { at -> (1f - (t - at - 2.5f) / 1.5f).coerceIn(0f, 1f) }
    m.parts.draw(this)
    if (t - m.lastTouch > 6f) { val c = Offset(size.width / 2 + cos(t * 1.5f) * base * 6, size.height / 2 + sin(t * 3f) * base * 3)
      drawCircle(Color.hsv((t * 60f) % 360f, 0.7f, 1f).copy(alpha = 0.5f), base, c); drawHand(c, base * 1.6f, 1f) }
    drawMixButton(button(), false, t); drawKeepButton(keepButton(), m.canKeep, t)
    // the picture she kept, framed: a look at it, then it flies away through the keep button
    kept?.let { img -> val k = t - m.keptAt; val go = ((k - 1.8f) / 0.8f).coerceIn(0f, 1f).let { it * it }
      val pop = min(1f, k * 5f) * (1f + 0.08f * exp(-k * 5f) * sin(k * 20f)) * (1f - 0.9f * go)
      drawRect(Color.Black.copy(alpha = 0.35f * min(1f, k * 4f) * (1f - go)))
      if (pop > 0.01f) drawPainting(img, center + (keepButton().center - center) * go, size.width * 0.72f * pop, size.height * 0.66f * pop, -2f + 4f * sin(k * 2f)) }
  }
}
