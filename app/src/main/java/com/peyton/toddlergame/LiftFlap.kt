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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.*
import kotlin.random.Random

/** 0 window (two shutters), 1 barn door (swings from its left hinge), 2 haystack (tips aside). */
internal class Flap(val kind: Int) {
  var critter: Critter? = null
  /** When it started opening and when it starts closing again (-10 = never). */
  var openAt = -10f; var closeAt = -10f; var giggleAt = -10f; var wiggleAt = -10f
}

/** Lift the flap, for an 18-month-old: a red barn with windows, doors and haystacks. A tap swings one open and an animal is behind it,
 *  saying its real sound + name (the Animals clips; dog and cat as they are). After its clip plus a moment, the flap swings shut.
 *  Each opening shows a new animal: all 18 before any repeats, never one that's showing now ([Bag]). Opening every flap at least once
 *  brings a small celebration (confetti + chime), then it starts over. Nothing to win or lose. */
internal class FlapModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  companion object {
    const val SWING = 0.35f; const val VOICE_DELAY = 0.3f; const val HOLD = 1.0f; const val MIN_OPEN = 2.4f
    /** Grid order: top row window, loft door, window; bottom row haystack, big door, haystack (3x2), and the same order in 2x3. */
    val KINDS = intArrayOf(0, 1, 0, 2, 1, 2)
  }
  private val bag = Bag(Critter.entries, rnd)
  val flaps = KINDS.map { Flap(it) }
  val parts = Particles(300)
  var w = 1f; var h = 1f; var t = 0f; var lastTouch = 0f; private var nextHint = 6f
  /** Flaps opened in this round; all of them = celebrate. */
  val opened = HashSet<Int>()
  var cheerAt = -10f; private set
  var rounds = 0; private set
  /** Every animal shown, in order (tests). */
  val shown = ArrayList<Critter>()

  /** The barn's front wall (the grid sits on it), leaving sky for the roof. */
  fun barn(): Rect { val m = min(w, h); val top = h * (if (w > h) 0.2f else 0.16f); return Rect(m * 0.06f, top, w - m * 0.06f, h - m * 0.04f) }
  private var kw = -1f; private var kh = -1f; private var rectsCache: List<Rect> = emptyList()
  /** Cached per size: asked for every frame and every tap. */
  fun rects(): List<Rect> { if (w != kw || h != kh) { val b = barn(); rectsCache = Layout.grid(flaps.size, b.width, b.height, min(w, h) * 0.05f).map { it.translate(b.topLeft) }; kw = w; kh = h }; return rectsCache }
  fun isOpen(f: Flap) = t >= f.openAt && t < f.closeAt + SWING
  /** 0 shut .. 1 wide open. */
  fun openness(f: Flap): Float = when {
    t < f.openAt || t >= f.closeAt + SWING -> 0f
    t < f.openAt + SWING -> ((t - f.openAt) / SWING).let { 1 - (1 - it) * (1 - it) }
    t < f.closeAt -> 1f
    else -> 1f - ((t - f.closeAt) / SWING).let { it * it }
  }

  fun tap(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || w < 2f || h < 2f) return
    lastTouch = t
    val rs = rects(); val i = rs.indexOfFirst { it.contains(p) }
    if (i < 0) { parts.burst(p.x, p.y, 5, kind = 1, speed = 300f, size = min(w, h) * 0.012f); return }
    val f = flaps[i]; val rc = rs[i]
    if (!isOpen(f)) {
      val k = bag.next(flaps.filter { isOpen(it) }.mapNotNull { it.critter })
      f.critter = k; f.openAt = t; f.closeAt = t + max(MIN_OPEN, SWING + VOICE_DELAY + AnimalSounds.talkSecs(k) + HOLD); shown += k
      sink.play(if (f.kind == 2) Sfx.swish else Sfx.whoosh, 0.3f); sink.animal(k, 0.9f, (VOICE_DELAY * 1000).toLong()); sink.haptic(true)
      parts.burst(rc.center.x, rc.center.y, 14, kind = if (f.kind == 2) 0 else 1, speed = min(rc.width, rc.height) * 2.5f, size = min(rc.width, rc.height) * 0.035f,
        colors = if (f.kind == 2) listOf(Color(0xFFF2C84B), Color(0xFFE0A93A)) else RAINBOW)
      opened += i
      if (opened.size == flaps.size) celebrate()
    } else if (t - f.openAt > SWING && t - f.giggleAt > 0.6f) {   // tap the animal: a giggle, and it stays a bit longer
      f.giggleAt = t; f.closeAt = max(f.closeAt, t + 1.2f); sink.play(Sfx.giggle, 0.45f); sink.haptic()
      parts.burst(p.x, p.y, 8, kind = 2, speed = 500f, size = min(rc.width, rc.height) * 0.04f)
    }
  }

  private fun celebrate() {
    opened.clear(); rounds++; cheerAt = t; val m = min(w, h)
    sink.play(Sfx.chime, 0.55f); sink.play(Sfx.twinkle, 0.35f)
    for (k in 0 until 4) parts.burst(w * (0.15f + 0.23f * k), h * 0.1f, 18, kind = 4, speed = m * 0.5f, size = m * 0.018f, up = 0f, decay = 0.45f)
  }

  fun step(dt: Float) {
    val idle = t - lastTouch
    if (idle > 6f && idle < 90f && t > nextHint) { nextHint = t + 5f; flaps.filter { !isOpen(it) }.randomOrNull(rnd)?.wiggleAt = t }
    parts.step(if (dt.isNaN()) 0f else dt.coerceIn(0f, 0.1f))
  }
}

private val BARN = Color(0xFFD9483B); private val BARN_DARK = Color(0xFFB23A30); private val TRIM = Color(0xFFFFF7EC)
private val HAY = Color(0xFFF2C84B); private val HAY_DARK = Color(0xFFD9A93A)

private fun DrawScope.drawFlapFront(f: Flap, rc: Rect, open: Float, t: Float, wig: Float) {
  val wq = rc.width; val hq = rc.height; val trim = min(wq, hq) * 0.06f
  when (f.kind) {
    0 -> {   // window: two shutters fold out to the sides
      for (side in listOf(-1f, 1f)) {
        val hinge = if (side < 0) rc.left else rc.right; val pw = wq / 2 * (1 - open * 0.85f)
        val x0 = if (side < 0) hinge else hinge - pw
        rotate(wig * side, Offset(hinge, rc.center.y)) {
          drawRect(BARN_DARK.lighten(0.1f + 0.15f * open), Offset(x0, rc.top), Size(pw, hq))
          drawRect(TRIM, Offset(x0, rc.top), Size(pw, hq), style = Stroke(trim * 0.7f))
          if (pw > trim * 2) drawLine(TRIM, Offset(x0, rc.top), Offset(x0 + pw, rc.bottom), trim * 0.5f)
        }
      }
    }
    1 -> {   // barn door: swings from the left hinge (narrows as it turns), white X brace
      val pw = wq * (1 - open * 0.88f)
      rotate(wig, Offset(rc.left, rc.center.y)) {
        drawRect(BARN.lighten(0.05f + 0.12f * open), rc.topLeft, Size(pw, hq))
        drawRect(TRIM, rc.topLeft, Size(pw, hq), style = Stroke(trim))
        drawLine(TRIM, rc.topLeft, Offset(rc.left + pw, rc.bottom), trim * 0.8f); drawLine(TRIM, Offset(rc.left, rc.bottom), Offset(rc.left + pw, rc.top), trim * 0.8f)
      }
    }
    else -> {   // haystack: tips over to the right and slides down out of the way
      val pivot = Offset(rc.right, rc.bottom)
      val a = 1f - 0.75f * open   // and fades, so it never hides the animal it uncovered
      rotate(open * 80f + wig, pivot) { scale(1f - 0.35f * open, 1f - 0.35f * open, pivot) {
        val top = rc.top + hq * 0.15f
        drawRoundRect(Brush.verticalGradient(listOf(HAY.lighten(0.15f), HAY, HAY_DARK), top, rc.bottom), Offset(rc.left, top), Size(wq, rc.bottom - top), CornerRadius(wq * 0.45f, wq * 0.35f), alpha = a)
        for (i in 0 until 7) { val x = rc.left + wq * (0.15f + i * 0.12f); drawLine(HAY_DARK, Offset(x, top + hq * 0.2f), Offset(x + wq * 0.04f, rc.bottom - hq * 0.1f), trim * 0.25f, alpha = a) } }
      }
    }
  }
}

@Composable
fun LiftFlapScreen() {
  val m = remember { FlapModel() }
  val time = rememberTicker { dt, t -> m.t = t; m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.w = it.width.toFloat(); m.h = it.height.toFloat() }.multiTouch(Unit, onDown = { _, p -> m.tap(p) })) {
    val t = time.value; m.w = size.width; m.h = size.height; val mm = size.minDimension
    drawRect(Brush.verticalGradient(listOf(Color(0xFF9ED8FF), Color(0xFFDDF2FF))))
    for (i in 0 until 2) softCloud(Offset(((t * 10f + i * size.width / 1.8f) % (size.width * 1.4f)) - size.width * 0.2f, size.height * 0.06f), mm * 0.05f, 0.85f)
    val b = m.barn()
    // roof + wall + grass
    val roofTop = max(mm * 0.02f, b.top - mm * 0.2f)
    drawPath(tmpPath().apply { moveTo(b.left - mm * 0.03f, b.top + mm * 0.02f); lineTo(b.center.x, roofTop); lineTo(b.right + mm * 0.03f, b.top + mm * 0.02f); close() }, Color(0xFF8A3B32))
    drawRect(Brush.verticalGradient(listOf(BARN, BARN_DARK), b.top, b.bottom), b.topLeft, b.size)
    for (i in 1 until 10) { val x = b.left + b.width * i / 10f; drawLine(BARN_DARK.copy(alpha = 0.5f), Offset(x, b.top), Offset(x, b.bottom), mm * 0.004f) }
    drawRect(Color(0xFF8ED16F), Offset(0f, size.height - mm * 0.05f), Size(size.width, mm * 0.05f))
    val cheer = t - m.cheerAt
    m.rects().forEachIndexed { i, rc ->
      val f = m.flaps[i]; val o = m.openness(f); val r = min(rc.width, rc.height) * 0.36f
      // inside: a warm dark opening (window/door) or just the wall (haystack), the animal pops up as the flap opens
      if (f.kind != 2) { drawRect(Color(0xFF4A2A22), rc.topLeft, rc.size); drawRect(Color(0xFFFFE6A8).copy(alpha = 0.18f * o), rc.topLeft, rc.size) }
      val k = f.critter
      if (k != null && o > 0f) {
        val pop = if (t - f.openAt < 0.5f) ((t - f.openAt) / 0.5f).coerceIn(0f, 1f).let { x -> 1 + 0.25f * sin(x * PI.toFloat()) } else 1f
        val g = t - f.giggleAt; val wob = if (g < 0.6f) sin(g * 30f) * 10f * (1 - g / 0.6f) else 0f
        val talking = t - f.openAt in 0.3f..(0.3f + AnimalSounds.talkSecs(k)); val syl = abs(sin((t - f.openAt) * 11f))
        val c = Offset(rc.center.x, rc.center.y + r * 0.15f + (1 - o) * r * 0.6f)
        clipRect(rc.left, rc.top, rc.right, rc.bottom) { rotate(wob, c) { scale(o * pop, o * pop, c) {
          drawCritter(k, c, r, Offset(0f, 0.3f), if (g < 0.6f) 0.8f else 0f, if (talking) 0.2f + 0.8f * syl else 0.15f)
        } } }
      }
      val wt = t - f.wiggleAt; val hint = if (wt in 0f..0.9f) sin(wt * 25f) * 4f * (1 - wt / 0.9f) else 0f
      val party = if (cheer in 0f..1.2f) sin(cheer * 20f + i) * 5f * (1 - cheer / 1.2f) else 0f
      drawFlapFront(f, rc, o, t, hint + party)
      if (f.kind != 2) drawRect(TRIM, rc.topLeft, rc.size, style = Stroke(mm * 0.012f))
      if (wt in 0f..0.9f && t - m.lastTouch > 6f) drawHand(rc.center, mm * 0.045f, abs(sin(t * 3f)))
    }
    m.parts.draw(this)
  }
}
