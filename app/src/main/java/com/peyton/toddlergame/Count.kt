package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.*

/** One duckling: on the bank, hopping since [hopAt], then on the water as number [number] (1, 2, 3...). */
internal class CountDuck(val slot: Int) { var hopAt = -1f; var number = 0; var landedAt = -10f; var quackAt = -10f }

/** Counting ducks (v14.8, CountTest): ducklings wait on the bank; every tap sends the next one hopping into the pond. It splashes down on a
 *  note one step higher than the last, a dot lights up, and the phone's own voice says its number. When all are in, they are counted
 *  once more together and swim off. Three at first, later four and five. Tapping a duckling on the water says its number again. Nothing
 *  can go wrong: any touch counts. [say] speaks a number (silent on a phone without an offline voice; the notes still count). */
internal class CountModel(private val sink: SoundSink = GameSound, private val say: (Int) -> Unit = {}) {
  companion object {
    const val EASY_ROUNDS = 3; const val MID_ROUNDS = 6; const val MAX = 5
    const val HOP = 0.55f; const val GAP = 0.75f; const val PARTY_WAIT = 1.1f; const val STEP = 0.7f; const val LEAVE = 2.2f; const val IDLE = 6f
  }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  var round = 0; private set
  var roundAt = 0f; private set
  var ducks: List<CountDuck> = emptyList(); private set
  /** All in: the recount starts here. Which duck it is at (0-based), or -1. */
  var fullAt: Float? = null; private set
  var recount = -1; private set
  var leaveAt: Float? = null; private set
  var lastTouch = 0f; private set
  val parts = Particles(200).apply { gravity = 1500f }
  private var queued = 0; private var lastHop = -10f
  private val fold = FoldWatch()

  fun goal() = if (round < EASY_ROUNDS) 3 else if (round < MID_ROUNDS) 4 else MAX
  val m get() = min(w, h)
  val tall get() = h > w * 1.1f
  val r get() = min(m * 0.11f, w / (max(3, ducks.size) * 3f))
  /** Where the water starts, from the top: the bank with the waiting ducklings is above it. */
  val shore get() = h * 0.42f
  fun bank(slot: Int): Offset { val n = max(1, ducks.size); return Offset(w * (0.5f + (slot - (n - 1) / 2f) * min(0.22f, 0.84f / n)), shore - r * 0.35f) }
  fun water(i: Int): Offset { val n = max(1, ducks.size)
    return Offset(w * (0.5f + (i - (n - 1) / 2f) * min(0.24f, 0.86f / n)), h * (0.68f + 0.07f * (if (i % 2 == 0) 1 else -1) * (if (tall) 1.4f else 1f))) }
  val inWater get() = ducks.count { it.number > 0 }

  fun resize(width: Float, height: Float) {
    if (!(width >= 2f && height >= 2f)) return
    w = width; h = height
    if (ducks.isEmpty()) newRound()
    fold.check(w, h) { kx, ky, _ -> parts.list.forEach { it.x *= kx; it.y *= ky } }
  }
  private fun newRound() { ducks = List(goal()) { CountDuck(it) }; roundAt = t; fullAt = null; recount = -1; leaveAt = null; queued = 0 }

  /** Where duck [d] is now, whatever it is doing. */
  fun at(d: CountDuck): Offset {
    val away = leaveAt?.let { val k = ((t - it) / LEAVE).coerceIn(0f, 1f); k * k * w * 1.1f } ?: 0f
    val from = bank(d.slot); val to = water(d.slot)
    if (d.hopAt < 0f) return from
    val k = ((t - d.hopAt) / HOP).coerceIn(0f, 1f)
    return Offset(from.x + (to.x - from.x) * k + away, from.y + (to.y - from.y) * k - sin(k * PI.toFloat()) * m * 0.22f)
  }

  private fun hop() {
    val d = ducks.firstOrNull { it.hopAt < 0f } ?: return
    d.hopAt = t; lastHop = t; sink.play(Sfx.boings[2], 0.3f); sink.haptic()
  }
  private fun land(d: CountDuck) {
    d.number = inWater + 1; d.landedAt = t; val p = water(d.slot)
    sink.play(Sfx.plops[d.number % Sfx.plops.size], 0.4f); sink.play(Sfx.xylo[(d.number - 1).coerceAtMost(9)], 0.5f); sink.haptic(true); say(d.number)
    parts.burst(p.x, p.y + r * 0.4f, 14, listOf(Color(0xFFBFEFFF), Color.White), speed = m * 0.8f, size = m * 0.012f, up = m * 0.8f, decay = 1.6f)
    if (d.number == ducks.size) fullAt = t
  }

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt)
    for (d in ducks) if (d.hopAt >= 0f && d.number == 0 && t - d.hopAt >= HOP) land(d)
    if (queued > 0 && t - lastHop >= GAP) { queued--; hop() }
    fullAt?.let { f ->
      val i = floor((t - f - PARTY_WAIT) / STEP).toInt()
      if (i > recount && recount < ducks.size - 1 && i >= 0) { recount++; val d = ducks.first { it.number == recount + 1 }; d.quackAt = t
        sink.play(Sfx.xylo[recount], 0.4f); say(recount + 1)
        if (recount == ducks.size - 1 && sink === GameSound) Finds.award?.invoke("count") }
      if (leaveAt == null && t - f > PARTY_WAIT + STEP * ducks.size + 0.5f) { leaveAt = t; sink.animal(Critter.DUCK, 0.8f); sink.play(Sfx.giggle, 0.3f) }
    }
    leaveAt?.let { if (t - it >= LEAVE) { round++; newRound() } }
  }

  fun touch(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || ducks.isEmpty()) return
    lastTouch = t
    val d = ducks.filter { it.number > 0 }.minByOrNull { (at(it) - p).getDistance() }?.takeIf { (at(it) - p).getDistance() < r * 1.5f }
    if (d != null || fullAt != null) {   // a duckling on the water says its number again
      if (d != null && fullAt == null && t - d.quackAt > 0.5f) { d.quackAt = t; sink.play(Sfx.xylo[(d.number - 1).coerceIn(0, 9)], 0.4f); say(d.number); sink.haptic() }
      else if (d != null && t - d.quackAt > 0.5f) { d.quackAt = t; sink.animal(Critter.DUCK, 0.6f) }
      return
    }
    // one at a time, so every number is heard; quick taps wait their turn
    if (t - lastHop >= GAP && queued == 0) hop() else if (queued < ducks.count { it.hopAt < 0f }) queued++
  }
}

internal val NUMBERS = listOf("One", "Two", "Three", "Four", "Five")

@Composable
fun CountScreen() { val speaker = rememberSpeaker(); val ctx = androidx.compose.ui.platform.LocalContext.current
  // the parent's own numbers first ([Message]), then the phone's voice
  CountScreenFor(remember { CountModel(say = { n -> if (Message.number(n)?.play(ctx) == null) NUMBERS.getOrNull(n - 1)?.let { speaker.value?.say(it) } }) })
  DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } } }

@Composable
internal fun CountScreenFor(m: CountModel) {
  val time = rememberTicker { dt, _ -> m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat()) }.multiTouch(Unit, onDown = { _, p -> m.touch(p) })) {
    m.resize(size.width, size.height)
    val t = time.value; val mm = m.m; val r = m.r; val sh = m.shore
    modeBackdrop(Color(0xFFD5F1FF), Color(0xFFBFE8A8), t)
    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF6CD0EC), Color(0xFF2F8FC4)), sh, size.height), Offset(0f, sh), Size(size.width, size.height - sh))
    drawOval(Color(0xFF8FD16F), Offset(-size.width * 0.1f, sh - mm * 0.12f), Size(size.width * 1.2f, mm * 0.2f)); drawOval(Color(0xFFA9DE85), Offset(-size.width * 0.1f, sh - mm * 0.13f), Size(size.width * 1.2f, mm * 0.16f))
    for (i in 0 until 8) { val y = sh + mm * 0.14f + (size.height - sh - mm * 0.14f) * i / 8f; val x = (sin(t * 0.4f + i * 1.7f) * 0.5f + 0.5f) * size.width
      drawLine(Color.White.copy(alpha = 0.22f), Offset(x - mm * 0.07f, y), Offset(x + mm * 0.07f, y), mm * 0.008f) }
    // a dot for every duckling: it lights up as that one lands
    val n = m.ducks.size; val dr = mm * 0.035f; val y = mm * 0.1f
    clayRect(Rect(size.width / 2 - n * dr * 1.5f - dr, y - dr * 2f, size.width / 2 + n * dr * 1.5f + dr, y + dr * 2f), dr * 2f, Color.White.copy(alpha = 0.85f), 0.4f)
    for (i in 0 until n) { val c = Offset(size.width / 2 + (i - (n - 1) / 2f) * dr * 3f, y); val lit = i < m.inWater; val now = m.recount == i && m.leaveAt == null
      if (lit) clayCircle(c, dr * (if (now) 1.35f else 1f), RAINBOW[i], false) else drawCircle(Color(0xFFC9D6E2), dr, c, style = Stroke(dr * 0.25f)) }
    val next = m.ducks.firstOrNull { it.hopAt < 0f }; val waiting = t - m.lastTouch > CountModel.IDLE
    val pop = min(1f, (m.t - m.roundAt) * 3f).coerceAtLeast(0.02f)
    for (d in m.ducks) {
      val on = d.number > 0; val q = m.t - d.quackAt; val hop = if (q in 0f..0.5f) sin(q / 0.5f * PI.toFloat()) * mm * 0.06f else 0f
      val land = m.t - d.landedAt; if (on && land < 1.4f) { val k = land / 1.4f; val rr = r * (0.8f + 1.8f * k); val c = m.water(d.slot) + Offset(0f, r * 0.35f)
        drawOval(Color.White.copy(alpha = 0.8f * (1 - k)), c - Offset(rr, rr * 0.4f), Size(rr * 2, rr * 0.8f), style = Stroke(mm * 0.01f)) }
      val bob = if (on) sin(m.t * 2f + d.slot) * r * 0.08f else if (d === next && waiting) -abs(sin(m.t * 5f)) * r * 0.3f else 0f
      drawDuck(m.at(d) + Offset(0f, bob - hop), r * 0.9f * pop, 1f, if (q in 0f..0.5f || land in 0f..0.4f) 1f else 0.25f, Critter.CHICK.body)
    }
    m.parts.draw(this)
    if (next != null && waiting) drawHand(m.bank(next.slot) + Offset(r * 0.4f, 0f), mm * 0.05f, abs(sin(t * 3f)))
  }
}
