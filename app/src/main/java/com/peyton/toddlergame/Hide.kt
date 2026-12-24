package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.*
import kotlin.random.Random

/** Who's hiding? (HideTest): an animal calls from behind one of the bushes and its bush rustles; she taps where it came from and out
 *  it jumps. A different bush lets out a butterfly (a treat, not a mistake) and the animal calls again. Each call lets it peek out a
 *  bit further, so it is always found in the end. No score, no timer, no fail state; 3 bushes at first, then 4. */
internal class HideModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  companion object {
    const val EASY = 3; const val HARD = 4; const val EASY_ROUNDS = 3
    const val FIRST_CALL = 0.9f; const val QUIET = 5f; const val AFTER_BUTTERFLY = 1.1f
    /** Calls in a row without a touch before it waits quietly (a phone left alone shouldn't keep mooing). */
    const val MAX_IDLE_CALLS = 4
    const val RUSTLE = 0.9f; const val FLUTTER = 2.6f; const val JUMP = 0.5f; const val REST = 0.9f
    const val MAX_PEEK = 3
  }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  var round = 0; private set
  var rects: List<Rect> = emptyList(); private set
  var where = 0; private set
  private val bag = Bag(Critter.entries, rnd)
  var animal = bag.next(); private set
  /** Calls so far this round; it peeks out further with each one after the first. */
  var calls = 0; private set
  var calledAt = -10f; private set
  var foundAt: Float? = null; private set
  var giggleAt = -10f; private set
  /** When each bush last let out a butterfly. */
  val flutterAt = FloatArray(HARD) { -10f }
  val parts = Particles(160)
  var roundAt = 0f; private set
  private var idle = 0; private var callAt = FIRST_CALL; private var voiceUntil = 0f; private var lastTouch = 0f
  private var corner = 0f
  private val guide = Guide()
  fun count() = if (PlayOptions.adaptive) Ages.most((2 + guide.level).coerceAtMost(HARD)) else Ages.steps(round, EASY, EASY_ROUNDS)
  /** 0 = only the rustle gives it away .. 1 = ears and eyes well out of the bush. */
  val peek get() = if (foundAt != null) 1f else ((calls - 1).coerceIn(0, MAX_PEEK)) / MAX_PEEK.toFloat()

  /** [corner]: the home button's size in px; the bushes start below it. */
  fun resize(width: Float, height: Float, corner: Float = 0f) {
    if (!(width > 0f && height > 0f) || (width == w && height == h && corner == this.corner)) return
    val first = rects.isEmpty()
    w = width; h = height; this.corner = corner; if (first) n = count(); layout(); if (first) where = rnd.nextInt(n)
  }
  /** Bushes this round (a fold mid-round must not add or remove one). */
  private var n = EASY
  private fun layout() { val top = max(corner, min(w, h) * 0.08f)
    rects = Layout.grid(n, w, h - top, min(w, h) * 0.05f, square = true, tidy = true).map { it.translate(0f, top) } }

  private fun newRound() {
    round++; animal = bag.next(); calls = 0; idle = 0; foundAt = null; roundAt = t; flutterAt.fill(-10f)
    n = count(); layout(); where = rnd.nextInt(n); callAt = t + FIRST_CALL
  }
  private fun call() {
    calls++; calledAt = t; callAt = Float.MAX_VALUE; voiceUntil = t + AnimalSounds.talkSecs(animal)
    sink.animal(animal, 0.9f)
  }

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt)
    if (rects.isEmpty()) return
    foundAt?.let { if (t >= voiceUntil + REST) newRound(); return }
    if (t >= callAt) call()
    else if (callAt == Float.MAX_VALUE && idle < MAX_IDLE_CALLS && t - max(voiceUntil, lastTouch) > QUIET) { idle++; call() }
  }

  fun touch(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || rects.isEmpty()) return
    lastTouch = t; idle = 0
    val i = rects.indexOfFirst { it.contains(p) }
    val f = foundAt
    if (i < 0) { sink.play(Sfx.plip, 0.3f); parts.burst(p.x, p.y, 4, listOf(Pal.sun, Color.White, Pal.pink), kind = 1, speed = min(w, h) * 0.3f, size = min(w, h) * 0.012f); return }
    val r = rects[i]
    if (f != null) {   // already out: a tap on it tickles
      if (i == where && t - giggleAt > 0.5f) { giggleAt = t; sink.play(Sfx.giggle, 0.4f); sink.haptic(false) }
      return
    }
    if (i == where) {
      foundAt = t; callAt = Float.MAX_VALUE; guide.hit(calls <= 2)
      if (sink === GameSound) Finds.award?.invoke("hide")
      sink.play(Sfx.boing, 0.4f); sink.play(Sfx.chime, 0.35f); sink.haptic(true)
      // still saying its name? let it finish: one voice at a time
      if (t >= voiceUntil) { sink.animal(animal, 1f, 350); voiceUntil = t + 0.35f + AnimalSounds.talkSecs(animal) }
      parts.burst(r.center.x, r.center.y, 26, kind = 1, speed = r.width * 1.7f, size = r.width * 0.045f, up = r.width * 0.5f, decay = 0.8f)
    } else if (t - flutterAt[i] > 0.6f) {
      flutterAt[i] = t; guide.hit(false)
      sink.play(Sfx.twinkle, 0.3f); sink.haptic(false)
      callAt = max(t + AFTER_BUTTERFLY, voiceUntil + 0.3f)
    }
  }
}

private fun DrawScope.butterfly(c: Offset, r: Float, t: Float, color: Color) {
  val flap = 0.35f + 0.65f * abs(sin(t * 11f))
  for (s in listOf(-1f, 1f)) { drawOval(color, c + Offset(if (s < 0) -r * flap * 1.05f else r * 0.05f, -r * 0.75f), Size(r * flap, r * 0.85f))
    drawOval(color.lighten(0.3f), c + Offset(if (s < 0) -r * flap * 0.8f else r * 0.05f, -r * 0.05f), Size(r * flap * 0.75f, r * 0.6f)) }
  drawOval(Pal.ink, c - Offset(r * 0.07f, r * 0.6f), Size(r * 0.14f, r * 1.1f))
}

/** A big round bush, drawn over whoever is behind it. */
internal fun DrawScope.drawBush(r: Rect, tone: Color, sway: Float) = rotate(sway, Offset(r.center.x, r.bottom)) {
  val w = r.width; val top = r.top; val h = r.height
  softShadow(Rect(r.left + w * 0.08f, r.bottom - h * 0.1f, r.right - w * 0.08f, r.bottom + h * 0.04f), h * 0.05f, h * 0.05f)
  for ((x, y, s) in listOf(Triple(0.2f, 0.62f, 0.21f), Triple(0.8f, 0.62f, 0.21f), Triple(0.5f, 0.42f, 0.27f), Triple(0.32f, 0.72f, 0.24f), Triple(0.68f, 0.72f, 0.24f)))
    clayCircle(Offset(r.left + w * x, top + h * y), w * s, if (s > 0.25f) tone.lighten(0.1f) else tone, shadow = false)
  for (i in 0 until 5) { val c = Offset(r.left + w * (0.2f + i * 0.15f), top + h * (0.5f + (i * 2 % 3) * 0.15f))
    for (k in 0 until 5) { val a = k * 1.2566f; drawCircle(Color.White, w * 0.018f, c + Offset(cos(a), sin(a)) * (w * 0.022f)) }; drawCircle(Pal.sun, w * 0.015f, c) }
}

@Composable
fun HideScreen() = HideScreenFor(remember { HideModel() })

@Composable
internal fun HideScreenFor(m: HideModel) {
  val time = rememberTicker { dt, _ -> m.step(dt) }
  val corner = Layout.HOME_DP * androidx.compose.ui.platform.LocalDensity.current.density
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat(), corner) }.multiTouch(Unit, onDown = { _, p -> m.touch(p) })) {
    m.resize(size.width, size.height, corner)
    val t = time.value; val mt = m.t; val found = m.foundAt
    modeBackdrop(Color(0xFFCDEEFF), Color(0xFFBFE6A8), t)
    hills(Color(0xFFCBEBB6), size.height * 0.3f, size.height * 0.04f, 0f)
    hills(Color(0xFFB4E09C), size.height * 0.6f, size.height * 0.04f, 1f)
    val tones = listOf(Color(0xFF4DB35A), Color(0xFF3FA66E), Color(0xFF63B94B), Color(0xFF46A85A))
    m.rects.forEachIndexed { i, r ->
      val mine = i == m.where; val bush = Rect(r.left, r.top + r.height * 0.3f, r.right, r.bottom)
      val rustle = if (mine && mt - m.calledAt < HideModel.RUSTLE && found == null) sin(mt * 34f) * 4f * (1f - (mt - m.calledAt) / HideModel.RUSTLE) else 0f
      val since = mt - m.flutterAt[i]
      val poke = if (since < 0.4f) sin(since * 30f) * 4f * (1f - since / 0.4f) else 0f
      if (mine) {
        val cr = r.width * 0.2f
        // y of its middle: fully behind the leaves, then further out with each call, then (found) springing right up
        val hidden = bush.top + r.width * 0.36f; val up = bush.top - r.width * 0.07f
        fun at(k: Float) = if (k <= 0f) hidden else bush.top + r.width * (0.25f - 0.2f * k)   // ears over the top at the second call, eyes by the fourth
        val rise = ((mt - m.calledAt) / 0.5f).coerceIn(0f, 1f); val before = at(m.peek - 1f / HideModel.MAX_PEEK)
        val peeking = if (m.calls > HideModel.MAX_PEEK + 1) at(1f) else before + (at(m.peek) - before) * rise
        val y = if (found == null) { if (m.calls > 1) peeking + sin(mt * 2.2f) * cr * 0.08f else hidden }
          else { val k = ((mt - found) / HideModel.JUMP).coerceIn(0f, 1f); hidden + (up - hidden) * (1f - exp(-k * 5f) * cos(k * 9f)) - abs(sin((mt - found) * 5f)) * cr * 0.18f }
        val g = mt - m.giggleAt; val wob = if (g < 0.6f) sin(g * 30f) * 9f * (1f - g / 0.6f) else 0f
        clipRect(r.left - r.width * 0.2f, 0f, r.right + r.width * 0.2f, bush.bottom - bush.height * 0.12f) { rotate(wob, Offset(r.center.x, y)) {
          val talking = found != null && mt - found > 0.35f && mt - found < 0.35f + AnimalSounds.talkSecs(m.animal)
          drawCritter(m.animal, Offset(r.center.x, y), cr, Offset(0f, 0.3f), if ((mt % 3.1f) < 0.14f) 1f else 0f, if (talking) 0.4f + 0.6f * abs(sin(mt * 12f)) else 0f) } }
      }
      val low = if (mine && found != null) bush.translate(0f, r.height * 0.06f * min(1f, (mt - found) * 5f)) else bush
      drawBush(low, tones[i % tones.size], rustle + poke + sin(t * 1.1f + i) * 0.8f)
      if (since in 0f..HideModel.FLUTTER) { val k = since / HideModel.FLUTTER
        butterfly(Offset(r.center.x + sin(since * 3.2f + i) * r.width * 0.25f, bush.top + bush.height * 0.35f - k * r.height * 0.75f), r.width * 0.1f * min(1f, since * 5f) * (1f - k * k * 0.6f), mt, Pal.vivid[(i * 2 + 5) % Pal.vivid.size]) }
      if (mine && found == null && m.calls > HideModel.MAX_PEEK) drawHand(Offset(r.center.x, bush.center.y), r.width * 0.09f, abs(sin(t * 3f)))
    }
    m.parts.draw(this)
  }
}
