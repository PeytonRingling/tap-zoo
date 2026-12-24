package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.*
import kotlin.random.Random

/** Daily helpers (v15, CareTest): a friend brushes its teeth or washes its hands along with her. The song lasts as long as the real thing
 *  should: [TEETH] seconds for teeth, [HANDS] for hands (twenty of them rubbing). It runs by itself, because her own hands are busy; a touch on
 *  the phone only adds foam. Two big pictures choose; nothing is counted down in numbers and nothing can go wrong. */
internal class CareModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  enum class Scene { CHOOSE, TEETH, HANDS, DONE }
  enum class Step { WET, RUB, RINSE, DRY }
  companion object {
    const val TEETH = 120f; const val ZONES = 4
    const val HANDS = 33f; private val STEPS = listOf(Step.WET to 4f, Step.RUB to 20f, Step.RINSE to 5f, Step.DRY to 4f)
    const val PARTY = 4f; const val STARS = 8; const val BEAT = 0.46f
    fun step(s: Float): Step { var left = s; for ((k, d) in STEPS) { if (left < d) return k; left -= d }; return Step.DRY }
    val FRIENDS = listOf(Critter.DOG, Critter.CAT, Critter.PIG, Critter.MONKEY, Critter.LION, Critter.COW, Critter.HORSE, Critter.DONKEY)
  }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  var scene = Scene.CHOOSE; private set; var since = 0f; private set
  /** What was just finished (for the picture of the party). */
  var last = Scene.TEETH; private set
  private val bag = Bag(FRIENDS, rnd); var friend = bag.next(); private set
  val parts = Particles(220).apply { gravity = 300f }
  internal val song = SongLoop(sink)
  private var foamAt = -10f; private var stars = 0
  val secs get() = if (scene == Scene.TEETH) TEETH else HANDS
  val done get() = when (scene) { Scene.CHOOSE -> 0f; Scene.DONE -> 1f; else -> ((t - since) / secs).coerceIn(0f, 1f) }
  /** Teeth are brushed a quarter of the mouth at a time: top left, top right, bottom left, bottom right. */
  val zone get() = (done * ZONES).toInt().coerceIn(0, ZONES - 1)

  fun resize(width: Float, height: Float) { if (width >= 2f && height >= 2f) { if (w > 0f && (width != w || height != h)) parts.list.forEach { it.x *= width / w; it.y *= height / h }; w = width; h = height } }
  fun choice(i: Int): Rect { val s = if (w > h) min(h * 0.66f, w * 0.4f) else min(w * 0.72f, h * 0.38f)
    return Rect(if (w > h) Offset(w * (0.28f + 0.44f * i), h * 0.53f) else Offset(w * 0.5f, h * (0.3f + 0.43f * i)), s / 2) }
  fun start(s: Scene) { scene = s; since = t; stars = 0; song.start(); sink.play(Sfx.chime, 0.5f); sink.haptic(true); sink.animal(friend, 0.6f, 300) }

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt)
    when (scene) {
      Scene.CHOOSE -> {}
      Scene.DONE -> if (t - since >= PARTY) { scene = Scene.CHOOSE; since = t; friend = bag.next(listOf(friend)) }
      else -> { song.step(dt)
        val n = (done * STARS).toInt(); if (n > stars) { stars = n; if (n < STARS) sink.play(Sfx.twinkle, 0.16f) }
        if (done >= 1f) finish() }
    }
  }
  private fun finish() {
    last = scene; scene = Scene.DONE; since = t; song.stop()
    sink.play(Sfx.twinkle, 0.4f); sink.play(Sfx.giggle, 0.35f); sink.animal(friend, 0.8f, 900); sink.haptic(true)
    for (i in 0..2) parts.burst(w * (0.25f + 0.25f * i), h * 0.4f, 12, Pal.vivid, kind = 1, speed = min(w, h) * 0.8f, size = min(w, h) * 0.025f, up = min(w, h) * 0.3f, decay = 0.6f)
    if (sink === GameSound) Finds.award?.invoke("care")
  }
  /** [moving] = a rub: quieter and less often than a tap. */
  fun touch(p: Offset, moving: Boolean = false) {
    if (!p.x.isFinite() || !p.y.isFinite() || w == 0f) return
    val m = min(w, h)
    when (scene) {
      Scene.CHOOSE -> if (!moving) { val i = (0..1).firstOrNull { choice(it).contains(p) }; if (i != null) start(if (i == 0) Scene.TEETH else Scene.HANDS) else sink.play(Sfx.plip, 0.25f) }
      Scene.DONE -> if (!moving) { sink.play(Sfx.bells[rnd.nextInt(10)], 0.3f); parts.burst(p.x, p.y, 6, Pal.vivid, kind = 1, speed = m * 0.5f, size = m * 0.02f, up = m * 0.2f, decay = 1f) }
      else -> if (t - foamAt >= (if (moving) 0.22f else 0.08f)) { foamAt = t; sink.play(if (scene == Scene.TEETH) Sfx.scrub else Sfx.bubblePop, if (moving) 0.14f else 0.25f)
        parts.burst(p.x, p.y, if (moving) 3 else 7, listOf(Color.White, Color(0xFFDDF3FF)), speed = m * 0.3f, size = m * 0.022f, up = m * 0.15f, decay = 0.9f) }
    }
  }
}

/** The tunes of [Tunes] one after another, soft and steady, for as long as something takes. */
internal class SongLoop(private val sink: SoundSink, private val gain: Float = 0.3f) {
  private val notes = Tunes.SONGS.flatMap { s -> s.flatMapIndexed { i, l -> l + if (i == s.lastIndex) listOf(-1 to 2) else emptyList() } }
  private var i = 0; private var due = 0f; var playing = false; private set
  var last = -1; private set
  fun start() { i = 0; due = 0.8f; playing = true }
  fun stop() { playing = false }
  fun step(dt: Float) { if (!playing) return; due -= dt; if (due > 0f) return
    val (k, b) = notes[i % notes.size]; i++; due += b * CareModel.BEAT; last = k; if (k >= 0) sink.play(Sfx.piano[k], gain) }
}

internal fun DrawScope.drawToothbrush(c: Offset, s: Float, color: Color, turn: Float) = rotate(turn, c) {
  drawRoundRect(color, c + Offset(-s * 0.06f, 0f), Size(s * 1.5f, s * 0.17f), CornerRadius(s * 0.08f))
  drawRoundRect(color.darken(0.12f), c + Offset(-s * 0.32f, -s * 0.03f), Size(s * 0.5f, s * 0.19f), CornerRadius(s * 0.07f))
  for (i in 0 until 5) drawRoundRect(if (i % 2 == 0) Color.White else Color(0xFFBFE6FF), c + Offset(-s * 0.28f + i * s * 0.088f, -s * 0.2f), Size(s * 0.075f, s * 0.19f), CornerRadius(s * 0.03f))
}
internal fun DrawScope.drawTap(c: Offset, s: Float, water: Boolean, t: Float) {
  val steel = Color(0xFFB9C6D6)
  if (water) { drawRoundRect(Color(0xFF7FD0F5).copy(alpha = 0.85f), c + Offset(s * 0.34f, s * 0.05f), Size(s * 0.18f, s * 1.1f), CornerRadius(s * 0.08f)); for (i in 0..2) drawLine(Color.White.copy(alpha = 0.7f), c + Offset(s * (0.39f + i * 0.04f), s * (0.15f + ((t * 2f + i * 0.33f) % 1f) * 0.7f)), c + Offset(s * (0.39f + i * 0.04f), s * (0.3f + ((t * 2f + i * 0.33f) % 1f) * 0.7f)), s * 0.02f, StrokeCap.Round) }
  drawArc(steel, 180f, 180f, false, c + Offset(-s * 0.43f, -s * 0.5f), Size(s * 0.86f, s * 0.95f), style = Stroke(s * 0.22f))
  drawRoundRect(steel, c + Offset(-s * 0.55f, -s * 0.05f), Size(s * 0.25f, s * 0.6f), CornerRadius(s * 0.05f)); drawRoundRect(steel.darken(0.1f), c + Offset(s * 0.29f, -s * 0.06f), Size(s * 0.28f, s * 0.12f), CornerRadius(s * 0.05f))
  clayCircle(c + Offset(-s * 0.43f, -s * 0.62f), s * 0.14f, Pal.coral, false)
}
/** An open mouth with two rows of teeth; [clean] 0..1 for each quarter turns them from yellowish to white. */
internal fun DrawScope.drawTeeth(b: Rect, clean: (Int) -> Float, t: Float) {
  val r = b.height * 0.42f; drawRoundRect(Color(0xFF7A2B3A), b.topLeft, b.size, CornerRadius(r)); drawOval(Color(0xFFF2788F), Offset(b.center.x - b.width * 0.26f, b.top + b.height * 0.56f), Size(b.width * 0.52f, b.height * 0.36f))
  clipPath(tmpPath().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(b, CornerRadius(r))) }) {
    val n = 8; val tw = b.width * 0.86f / n
    for (row in 0..1) for (i in 0 until n) { val z = row * 2 + (if (i < n / 2) 0 else 1); val k = clean(z); val x = b.left + b.width * 0.07f + i * tw; val th = b.height * 0.3f
      val col = Color(1f, 0.93f + 0.07f * k, 0.68f + 0.32f * k); drawRoundRect(col, Offset(x + tw * 0.04f, if (row == 0) b.top - th * 0.15f else b.bottom - th * 0.85f), Size(tw * 0.92f, th), CornerRadius(tw * 0.28f))
      if (k >= 1f && (t * 1.3f + i * 0.37f + row) % 2f < 0.35f) drawStar(Offset(x + tw * 0.5f, if (row == 0) b.top + th * 0.45f else b.bottom - th * 0.45f), tw * 0.3f, Color.White, t * 40f, 4) }
  }
  drawRoundRect(Color(0xFFD9566E), b.topLeft, b.size, CornerRadius(r), style = Stroke(b.height * 0.05f))
}
/** Two paws rubbing each other, [foam] 0..1. */
private fun DrawScope.drawPaws(c: Offset, s: Float, body: Color, t: Float, rub: Boolean, foam: Float, dirt: Float) {
  val dx = if (rub) sin(t * 7f) * s * 0.12f else s * 0.02f
  for (k in listOf(-1f, 1f)) { val p = c + Offset(k * (s * 0.2f - dx), k * (if (rub) cos(t * 7f) * s * 0.05f else 0f))
    drawRoundRect(body.darken(0.12f), p + Offset(if (k < 0) -s * 1.1f else 0f, -s * 0.16f), Size(s * 1.1f, s * 0.36f), CornerRadius(s * 0.18f))
    clayCircle(p, s * 0.32f, body, false); for (i in -1..1) drawCircle(body.lighten(0.35f), s * 0.07f, p + Offset(i * s * 0.13f, -s * 0.16f + abs(i) * s * 0.04f)); drawOval(body.lighten(0.35f), p + Offset(-s * 0.12f, -s * 0.02f), Size(s * 0.24f, s * 0.18f))
    if (dirt > 0f) for (i in 0..2) drawCircle(Color(0xFF8A5A33).copy(alpha = 0.8f * dirt), s * (0.05f + 0.015f * i), p + Offset(s * (-0.14f + 0.13f * i), s * (0.1f - 0.09f * (i % 2)))) }
  if (foam > 0f) for (i in 0 until 9) drawFoam(c + Offset(cos(i * 2.4f + t * 0.8f) * s * 0.42f, sin(i * 1.9f + t) * s * 0.24f), s * (0.09f + 0.03f * (i % 3)), foam)
}
/** Shown on the choices and in the menu. */
internal fun DrawScope.drawCareChoice(teeth: Boolean, k: Critter, c: Offset, s: Float, t: Float) {
  if (teeth) { drawCritter(k, c + Offset(0f, -s * 0.06f), s * 0.3f, Offset(0f, 0.3f), 0f, 0f); drawTeeth(Rect(c.x - s * 0.17f, c.y + s * 0.04f, c.x + s * 0.17f, c.y + s * 0.2f), { 1f }, t); drawToothbrush(c + Offset(s * 0.04f + sin(t * 7f) * s * 0.06f, s * 0.13f), s * 0.22f, Pal.sky, 12f) }
  else { drawTap(c + Offset(-s * 0.1f, -s * 0.12f), s * 0.28f, true, t); drawPaws(c + Offset(s * 0.02f, s * 0.2f), s * 0.34f, k.body, t, true, 1f, 0f) }
}

@Composable
fun CareScreen() = CareScreenFor(remember { CareModel() })

@Composable
internal fun CareScreenFor(m: CareModel) {
  val time = rememberTicker { dt, _ -> m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat()) }.multiTouch(Unit, onDown = { _, p -> m.touch(p) }, onMove = { _, p -> m.touch(p, true) })) {
    m.resize(size.width, size.height)
    val t = time.value; val mm = size.minDimension; val c = center; val k = m.friend; val blink = if (t % 3.3f < 0.14f) 1f else 0f
    modeBackdrop(Color(0xFFD8F4F8), Color(0xFFC6DCFF), t)
    // bathroom tiles, very faint
    val tile = mm * 0.16f; for (i in 0..(size.width / tile).toInt()) drawLine(Color.White.copy(alpha = 0.35f), Offset(i * tile, 0f), Offset(i * tile, size.height), mm * 0.005f); for (i in 0..(size.height / tile).toInt()) drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, i * tile), Offset(size.width, i * tile), mm * 0.005f)
    when (m.scene) {
      CareModel.Scene.CHOOSE -> for (i in 0..1) { val r = m.choice(i); val q = 1f + 0.012f * sin(t * 1.8f + i * 2f)
        scale(q, q, r.center) { clayRect(r, r.width * 0.16f, if (i == 0) Color(0xFFFFF3D6) else Color(0xFFE3F6FF)); drawCareChoice(i == 0, k, r.center, r.width * 0.95f, t) } }
      CareModel.Scene.TEETH -> { val r = min(mm * 0.33f, size.width * 0.3f); val f = Offset(c.x, size.height * 0.55f); drawCritter(k, f - Offset(0f, r * 0.22f), r, Offset(0f, 0.5f), blink, 0f)
        val b = Rect(f.x - r * 0.72f, f.y - r * 0.02f, f.x + r * 0.72f, f.y + r * 0.66f); val z = m.zone; val part = m.done * CareModel.ZONES - z
        drawTeeth(b, { q -> if (q < z) 1f else if (q == z) part else 0f }, t)
        val at = Offset(b.left + b.width * (0.27f + 0.46f * (z % 2)) + sin(t * 7f) * r * 0.17f, b.top + b.height * (0.2f + 0.6f * (z / 2)))
        for (i in 0 until 6) drawFoam(at + Offset(cos(i * 1.7f + t) * r * 0.22f, sin(i * 2.3f + t * 1.3f) * r * 0.1f), r * 0.06f, 0.9f)
        drawToothbrush(at, r * 0.62f, Pal.sky, if (z / 2 == 0) 14f else -8f) }
      CareModel.Scene.HANDS -> { val s = min(mm * 0.42f, size.width * 0.3f); val step = CareModel.step(m.done * CareModel.HANDS); val top = Offset(c.x, size.height * 0.5f)
        drawCritter(k, top - Offset(s * 0.95f, s * 0.42f), s * 0.42f, Offset(0.6f, 0.7f), blink, if (m.song.last >= 0) 0.3f + 0.3f * abs(sin(t * 6f)) else 0f)
        clayRect(Rect(c.x - s * 1.5f, top.y + s * 0.62f, c.x + s * 1.5f, top.y + s * 1.12f), s * 0.24f, Color.White); drawOval(Color(0xFFBFE6FA), Offset(c.x - s * 1.25f, top.y + s * 0.6f), Size(s * 2.5f, s * 0.24f))
        drawTap(top + Offset(s * 0.02f, -s * 0.42f), s * 0.62f, step == CareModel.Step.WET || step == CareModel.Step.RINSE, t)
        drawPaws(top + Offset(s * 0.22f, s * 0.42f), s * 0.62f, k.body, t, step != CareModel.Step.DRY, if (step == CareModel.Step.RUB) 1f else 0f, (1f - m.done * 2.2f).coerceIn(0f, 1f))
        if (step == CareModel.Step.RUB) { val b = top + Offset(s * 1.05f, s * 0.5f); clayRect(Rect(b.x - s * 0.17f, b.y - s * 0.2f, b.x + s * 0.17f, b.y + s * 0.14f), s * 0.05f, Pal.pink); drawRoundRect(Color.White, b + Offset(-s * 0.05f, -s * 0.36f), Size(s * 0.1f, s * 0.16f), CornerRadius(s * 0.03f)) }
        if (step == CareModel.Step.DRY) rotate(sin(t * 8f) * 5f, top + Offset(s * 0.2f, s * 0.4f)) { clayRect(Rect(top.x - s * 0.3f, top.y + s * 0.3f, top.x + s * 0.75f, top.y + s * 0.82f), s * 0.08f, Pal.sun); for (i in 0..2) drawLine(Color.White, Offset(top.x - s * 0.3f, top.y + s * (0.42f + 0.12f * i)), Offset(top.x + s * 0.75f, top.y + s * (0.42f + 0.12f * i)), s * 0.03f) } }
      CareModel.Scene.DONE -> { val r = min(size.height / 5.6f, size.width / 3.4f); val hop = abs(sin(t * 6f)) * r * 0.2f
        drawWholeFriend(k, Offset(c.x, size.height * 0.5f - r * 0.75f - hop), r, t, 0f, if (m.last == CareModel.Scene.TEETH) 0f else 0.7f, arms = 1f)
        if (m.last == CareModel.Scene.TEETH) drawTeeth(Rect(c.x - r * 0.42f, size.height * 0.5f - r * 0.48f - hop, c.x + r * 0.42f, size.height * 0.5f - r * 0.12f - hop), { 1f }, t)
        for (i in 0 until 6) { val a = i * PI.toFloat() / 3 + t * 0.7f; drawStar(Offset(c.x + cos(a) * r * 2f, size.height * 0.45f + sin(a) * r * 1.7f), r * 0.16f, RAINBOW[i], t * 50f, 4) } }
    }
    // how far along: a row of stars, no numbers
    if (m.scene == CareModel.Scene.TEETH || m.scene == CareModel.Scene.HANDS) { val r = min(mm * 0.032f, size.width * 0.028f); val n = CareModel.STARS; val y = mm * 0.075f; val x0 = max(c.x, (Layout.HOME_DP * density) + n * r * 1.6f)
      clayRect(Rect(x0 - n * r * 1.45f - r, y - r * 1.9f, x0 + n * r * 1.45f + r, y + r * 1.9f), r * 1.9f, Color.White.copy(alpha = 0.85f), 0.4f)
      for (i in 0 until n) { val o = Offset(x0 + (i - (n - 1) / 2f) * r * 2.9f, y); val f = (m.done * n - i).coerceIn(0f, 1f); drawStar(o, r * 1.25f, Color(0xFFD5DCEA)); if (f > 0f) drawStar(o, r * 1.25f * f, Pal.sun, if (f < 1f) t * 60f else 0f) } }
    m.parts.draw(this)
  }
}
