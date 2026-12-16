package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import kotlin.math.*

/** Rainbow piano for an 18-month-old: 8 big glowing rainbow keys (C major, low to high), each with its own animal singer that pops
 *  up and sings while its note rings. Slide a finger across: a glissando, one note per key crossed. Up to 5 fingers. A key only
 *  stays lit while a finger is on it: a lifted, cancelled or vanished finger always lets go (the Fireworks lesson), and the notes
 *  are one-shot bells, so nothing can get stuck. Left alone for [DEMO_IDLE] s it plays "Twinkle Twinkle" (public domain) once,
 *  lighting the keys; any touch stops it at once. No text, nothing to win or lose. */
internal class PianoModel(private val sink: SoundSink = GameSound) {
  companion object {
    const val KEYS = 8; const val RETRIGGER = 0.06f
    const val DEMO_IDLE = 8f; const val DEMO_AGAIN = 30f; const val MAX_DEMOS = 2
    val SINGERS = listOf(Critter.COW, Critter.PIG, Critter.SHEEP, Critter.DUCK, Critter.FROG, Critter.CAT, Critter.CHICK, Critter.OWL)
    /** Twinkle Twinkle Little Star, first line (key index, beats); a beat is [BEAT] s. */
    val TWINKLE = listOf(0 to 1, 0 to 1, 4 to 1, 4 to 1, 5 to 1, 5 to 1, 4 to 2, 3 to 1, 3 to 1, 2 to 1, 2 to 1, 1 to 1, 1 to 1, 0 to 2)
    const val BEAT = 0.42f
  }
  var w = 1f; var h = 1f; var t = 0f; var lastTouch = 0f
  /** Room left at the top for the home button (px); the keys start below it. */
  var inset = 0f
  /** Which key each finger is on. */
  val held = HashMap<Long, Int>()
  val hitAt = FloatArray(KEYS) { -10f }
  val parts = Particles(160)
  /** Demo: index of the next note (-1 = not playing), when it's due, how many played since the last touch. */
  var demoNote = -1; private set
  private var demoDue = 0f; var demos = 0; private set
  private var lastDemoEnd = -100f
  /** Every note played (tests). */
  val played = ArrayList<Int>()

  /** Tall screens (Fold folded) stack the keys bottom (low) to top (high); otherwise they run left (low) to right (high). */
  fun vertical() = h > w * 1.3f
  private var kw = -1f; private var kh = -1f; private var ki = -1f; private var keysCache: List<Rect> = emptyList()
  /** Cached per size: asked for every frame and on every finger move. */
  fun keys(): List<Rect> { if (w != kw || h != kh || inset != ki) { keysCache = layoutKeys(); kw = w; kh = h; ki = inset }; return keysCache }
  private fun layoutKeys(): List<Rect> { val m = min(w, h); val gap = m * 0.015f; val pad = m * 0.03f; val top = max(m * 0.12f, inset)
    return List(KEYS) { i ->
      if (vertical()) { val kh = (h - top - pad - gap * (KEYS - 1)) / KEYS; val y = h - pad - (i + 1) * kh - i * gap; Rect(pad, y, w - pad, y + kh) }
      else { val kw = (w - pad * 2 - gap * (KEYS - 1)) / KEYS; val x = pad + i * (kw + gap); Rect(x, top, x + kw, h - pad) }
    } }
  fun keyAt(p: Offset): Int { if (!p.x.isFinite() || !p.y.isFinite()) return -1
    val ks = keys(); val i = ks.indexOfFirst { it.contains(p) }; if (i >= 0) return i
    // in a gap or the margin: the nearest key along the keyboard, so a slide never drops a note
    if (p.x < 0f || p.y < 0f || p.x > w || p.y > h) return -1
    return ks.indices.minBy { val c = ks[it].center; if (vertical()) abs(c.y - p.y) else abs(c.x - p.x) } }
  fun lit(i: Int) = held.containsValue(i)

  val guide = Guide()
  var next = 0
  fun target() = TWINKLE[next].first
  fun phraseLength() = min(TWINKLE.size, 3 + guide.level * 3)
  private fun play(i: Int, fromDemo: Boolean = false) {
    if (i !in 0 until KEYS || (!fromDemo && t - hitAt[i] < RETRIGGER)) return
    if (PlayOptions.adaptive && !fromDemo) {
      if (i == target()) {
        next++
        if (next >= phraseLength()) {
          next = 0; guide.hit(true); sink.play(Sfx.twinkle, 0.35f)
          if (sink === GameSound) Finds.award?.invoke("song")
        }
      } else guide.hit(false)
    }
    hitAt[i] = t; played += i
    sink.play(Sfx.piano[i], if (fromDemo) 0.45f else 0.7f); if (!fromDemo) sink.haptic()
    val k = keys()[i]; val m = min(w, h)
    parts.burst(k.center.x, if (vertical()) k.center.y else k.top + k.height * 0.25f, 4, listOf(RAINBOW[i], Color.White), kind = 1, speed = m * 0.25f, size = m * 0.02f, up = m * 0.2f, decay = 0.9f)
  }
  private fun touched() { lastTouch = t; demoNote = -1; demos = 0 }

  fun down(id: Long, p: Offset) { if (w < 2f || h < 2f) return; touched(); val i = keyAt(p); if (i < 0) return; held[id] = i; play(i) }
  /** A finger sliding onto another key plays it: a glissando. */
  fun move(id: Long, p: Offset) { val cur = held[id] ?: return; touched(); val i = keyAt(p); if (i < 0) { held.remove(id); return }
    if (i != cur) { held[id] = i
      val step = if (i > cur) 1 else -1; var k = cur + step   // a fast swipe skips keys between frames: play the ones it crossed too
      while (k != i) { play(k); k += step }; play(i) } }
  fun up(id: Long) { held.remove(id) }
  /** Lifecycle pause / pointer stream gone: let go of everything. */
  fun releaseAll() { held.clear() }

  fun step(dt: Float) {
    if (held.isEmpty() && demoNote < 0 && demos < MAX_DEMOS && t - lastTouch >= (if (PlayOptions.adaptive && demos == 0) 2f else DEMO_IDLE) && t - lastDemoEnd >= (if (demos == 0) 0f else DEMO_AGAIN)) { demoNote = 0; demoDue = t; next = 0 }
    if (demoNote >= 0 && t >= demoDue) {
      val (k, beats) = TWINKLE[demoNote]; play(k, fromDemo = true); demoDue = t + beats * BEAT; demoNote++
      if (demoNote >= (if (PlayOptions.adaptive) phraseLength() else TWINKLE.size)) { demoNote = -1; demos++; lastDemoEnd = t }
    }
    parts.step(if (dt.isNaN()) 0f else dt.coerceIn(0f, 0.1f))
  }
}

@Composable
fun PianoScreen() {
  val m = remember { PianoModel() }
  val time = rememberTicker { dt, t -> m.t = t; m.step(dt) }
  DisposableEffect(Unit) { onDispose { m.releaseAll() } }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.w = it.width.toFloat(); m.h = it.height.toFloat() }
    .multiTouch(Unit, onDown = { id, p -> m.down(id, p) }, onMove = { id, p -> m.move(id, p) }, onUp = { m.up(it) })) {
    val t = time.value; m.w = size.width; m.h = size.height; m.inset = 84.dp.toPx(); val mm = size.minDimension
    modeBackdrop(Color(0xFF2B2160), Color(0xFF15123A), t, night = true)
    for (i in 0 until 14) drawStar(Offset(size.width * ((i * 37 % 100) / 100f), size.height * ((i * 53 % 100) / 100f)), mm * 0.008f, Color.White.copy(alpha = 0.25f + 0.2f * sin(t * 1.5f + i)))
    if (PlayOptions.adaptive) {
      val key = m.keys().getOrNull(m.target())
      if (key != null) drawStar(Offset(size.width * 0.5f, m.inset * 0.5f), mm * 0.045f, RAINBOW[m.target()])
    }
    val vert = m.vertical()
    m.keys().forEachIndexed { i, k ->
      val since = t - m.hitAt[i]; val ring = (1 - since / 1.1f).coerceIn(0f, 1f); val on = m.lit(i)
      val glow = max(ring, if (on) 0.8f else 0f); val col = RAINBOW[i]
      val press = if (on) 0.03f else 0.03f * ring * ring
      scale(1 - press, 1 - press, k.center) {
        val rad = min(k.width, k.height) * 0.22f
        if (glow > 0f) drawRoundRect(col.copy(alpha = 0.35f * glow), Offset(k.left - mm * 0.012f, k.top - mm * 0.012f), Size(k.width + mm * 0.024f, k.height + mm * 0.024f), CornerRadius(rad * 1.2f))
        drawRoundRect(Brush.verticalGradient(listOf(col.lighten(0.35f + 0.3f * glow), col, col.darken(0.15f - 0.1f * glow)), k.top, k.bottom), k.topLeft, k.size, CornerRadius(rad))
        drawRoundRect(Color.White.copy(alpha = 0.25f + 0.4f * glow), k.topLeft, k.size, CornerRadius(rad), style = Stroke(mm * 0.006f))
        // the singer: sits on the key, hops up and opens its mouth while its note rings
        val r = min(k.width, k.height) * (if (vert) 0.32f else 0.36f)
        val hop = ring * ring * r * 0.5f
        val c = if (vert) Offset(k.left + r * 1.3f + hop, k.center.y) else Offset(k.center.x, k.top + r * 1.3f - hop)
        val sing = if (since < 0.9f) (0.3f + 0.7f * abs(sin(since * 12f))) * ring else 0f
        if (PlayOptions.adaptive && i == m.target()) drawStar(k.center, r * (0.75f + 0.1f * sin(t * 4f)), Color.White)
        drawCritter(PianoModel.SINGERS[i], c, r, Offset(0f, 0.3f), 0f, sing)
        if (ring > 0.2f) drawNote(c + Offset(r * 0.9f, -r * (0.8f + (1 - ring) * 1.5f)), r * 0.45f, Color.White.copy(alpha = ring))
      }
    }
    m.parts.draw(this)
  }
}
