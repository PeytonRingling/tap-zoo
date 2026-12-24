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

/** Someone she can call: a family photo with a recorded voice ([face] = its place in the list), or an animal. */
internal data class Caller(val critter: Critter?, val face: Int = -1)

/** Pretend phone (v15, PhoneTest): big round faces; a tap rings one, they pick up and talk, a tap on them makes them talk again, and the
 *  red button hangs up. After a quiet while someone rings her instead, at most [MAX_CALLS] times until she plays again. Family members
 *  answer with the voice a parent recorded. [voice] plays it and returns its length, or null. Nothing here ever calls anyone for real. */
internal class PhoneModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default, private val voice: (Int) -> Float? = { null }) {
  enum class State { HOME, RINGING, TALKING, CALLED }
  companion object {
    const val FACES = 6; const val MAX_FAMILY = 4
    const val RING = 1.7f; const val BYE = 9f; const val IDLE = 11f; const val MAX_CALLS = 2; const val RINGS = 3
  }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  var state = State.HOME; private set
  var since = 0f; private set
  var callers: List<Caller> = emptyList(); private set
  var with: Caller? = null; private set
  var talkUntil = 0f; private set
  var pressed = -1; private set; var pressedAt = -10f; private set
  var rects: List<Rect> = emptyList(); private set
  /** The big face, the red button and the green one (only when someone rings her). */
  var face = Rect.Zero; private set; var red = Rect.Zero; private set; var green = Rect.Zero; private set
  private val bag = Bag(Critter.entries.toList(), rnd); private var family = 0; private var ringAt = 0f; private var rings = 0
  private var lastTouch = 0f; private var calls = 0
  val parts = Particles(120)

  /** [family] = how many family members have a voice; [corner] keeps faces out from under the home button. */
  fun setup(width: Float, height: Float, corner: Float, family: Int) {
    if (!(width >= 2f && height >= 2f)) return
    if (width == w && height == h && family == this.family && callers.isNotEmpty()) return
    if (family != this.family || callers.isEmpty()) { this.family = family; deal() }
    w = width; h = height
    rects = Layout.clearOfHome(w, h, corner) { aw, ah -> Layout.grid(FACES, aw, ah, min(w, h) * 0.05f, square = true, tidy = true) }
    val m = min(w, h); val b = max(m * 0.2f, corner * 1.25f)
    if (w > h) { val f = min(h * 0.74f, w * 0.44f); face = Rect(Offset(w * 0.42f, h * 0.5f), f / 2); val x = min(w - b * 0.75f, face.right + (w - face.right) * 0.5f); red = Rect(Offset(x, h * 0.7f), b / 2); green = Rect(Offset(x, h * 0.3f), b / 2) }
    else { val f = min(w * 0.8f, h * 0.5f); face = Rect(Offset(w * 0.5f, max(h * 0.4f, corner + f / 2)), f / 2); red = Rect(Offset(w * 0.7f, h * 0.84f), b / 2); green = Rect(Offset(w * 0.3f, h * 0.84f), b / 2) }
  }
  private fun deal() {
    val people = (0 until family).shuffled(rnd).take(MAX_FAMILY).map { Caller(null, it) }; val used = ArrayList<Critter>()
    callers = (people + List(FACES - people.size) { Caller(bag.next(used).also { used += it }) }).shuffled(rnd)
  }
  private fun to(s: State) { state = s; since = t }
  private fun ring() { ringAt = t; rings++; sink.play(Sfx.ring, if (state == State.CALLED) 0.32f else 0.4f) }
  fun call(c: Caller) { with = c; rings = 0; to(State.RINGING); ring() }
  private fun talk() {
    val c = with ?: return
    val secs = if (c.critter != null) { sink.animal(c.critter, 0.95f); AnimalSounds.talkSecs(c.critter) } else voice(c.face) ?: run { sink.play(Sfx.chime, 0.4f); 0.8f }
    talkUntil = t + secs; sink.haptic()
  }
  private fun answer() { to(State.TALKING); sink.play(Sfx.plip, 0.4f); lastTouch = t; talk(); if (sink === GameSound) Finds.award?.invoke("phone") }
  private fun hang() { sink.play(Sfx.hangUp, 0.35f); to(State.HOME); with = null; deal() }

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt)
    if (w == 0f) return
    when (state) {
      State.HOME -> if (calls < MAX_CALLS && t - max(since, lastTouch) > IDLE) { calls++; with = callers.random(rnd); rings = 0; to(State.CALLED); ring() }
      State.RINGING -> if (t - since >= RING) answer()
      State.CALLED -> if (t - ringAt >= 2.4f) { if (rings < RINGS) ring() else { with = null; to(State.HOME) } }
      State.TALKING -> if (t - max(talkUntil, lastTouch) > BYE) hang()
    }
  }
  fun touch(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || w == 0f) return
    lastTouch = t; calls = 0
    fun on(r: Rect) = (p - r.center).getDistance() <= r.width * 0.62f
    when (state) {
      State.HOME -> { val i = rects.indexOfFirst { it.contains(p) }; if (i < 0) { sink.play(Sfx.plip, 0.25f); return }
        pressed = i; pressedAt = t; sink.haptic(); call(callers[i]) }
      State.RINGING -> if (on(red)) hang()
      State.CALLED -> if (on(red)) hang() else { sink.haptic(true); answer() }
      State.TALKING -> if (on(red)) { sink.haptic(); hang() } else if (t > talkUntil - 0.1f || t - since > 0.6f && t - pressedAt > 0.8f) {
        pressedAt = t; talk(); parts.burst(p.x, p.y, 6, listOf(Pal.pink, Pal.sun), kind = 2, speed = min(w, h) * 0.5f, size = min(w, h) * 0.02f, up = min(w, h) * 0.3f, decay = 1.1f) }
    }
  }
}

/** A telephone handset, [turn] degrees round. */
internal fun DrawScope.drawHandset(c: Offset, r: Float, color: Color, turn: Float) = rotate(turn, c) {
  drawArc(color, 200f, 140f, false, c + Offset(-r * 0.72f, -r * 0.42f), Size(r * 1.44f, r * 1.2f), style = Stroke(r * 0.36f, cap = StrokeCap.Round))
  for (s in listOf(-1f, 1f)) rotate(s * -18f, c + Offset(s * r * 0.68f, r * 0.16f)) { drawRoundRect(color, c + Offset(s * r * 0.68f - r * 0.27f, -r * 0.12f), Size(r * 0.54f, r * 0.56f), CornerRadius(r * 0.16f)) }
}
internal fun DrawScope.drawCallButton(rc: Rect, up: Boolean, t: Float) {
  val c = rc.center; val r = rc.width / 2 * (if (up) 1f + 0.06f * sin(t * 9f) else 1f)
  clayCircle(c, r, if (up) Color(0xFF43C465) else Color(0xFFF2545B)); drawHandset(c + Offset(0f, r * 0.06f), r * 0.55f, Color.White, if (up) -35f + 10f * sin(t * 18f) else 0f)
}

@Composable
fun PhoneScreen() {
  val ctx = LocalContext.current; val store = remember { FamilyStore(ctx.filesDir) }; val faces = familyFaces()
  val heard = remember(faces) { faces.filter { store.hasVoice(it.first) } }; val now = rememberUpdatedState(heard)
  val m = remember { PhoneModel(voice = { i -> now.value.getOrNull(i)?.let { VoicePlayer.play(store.voiceFor(it.first)) } }) }
  DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }
  PhoneScreenFor(m, heard.map { it.second })
}

@Composable
internal fun PhoneScreenFor(m: PhoneModel, family: List<ImageBitmap?>) {
  val time = rememberTicker { dt, _ -> m.step(dt) }; val d = LocalDensity.current.density
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.setup(it.width.toFloat(), it.height.toFloat(), Layout.HOME_DP * d, family.size) }.multiTouch(Unit, onDown = { _, p -> m.touch(p) })) {
    m.setup(size.width, size.height, Layout.HOME_DP * d, family.size)
    val t = time.value; val mm = size.minDimension
    modeBackdrop(Color(0xFFD9F7EA), Color(0xFFBFE3FF), t)
    fun who(c: Caller, at: Offset, r: Float, talking: Boolean) {
      if (c.critter != null) { drawCircle(softRadial(listOf(Color.White, c.critter.body.lighten(0.45f)), at, r * 1.1f), r, at)
        clipPath(tmpPath().apply { addOval(Rect(at, r)) }) { drawCritter(c.critter, at + Offset(0f, r * 0.12f), r * 0.62f, Offset(sin(t * 0.9f + at.x) * 0.5f, 0f), if ((t + at.y * 0.01f) % 3.4f < 0.14f) 1f else 0f, if (talking) 0.3f + 0.6f * abs(sin(t * 11f)) else 0f) } }
      else family.getOrNull(c.face)?.let { drawRoundPhoto(it, at, r) } ?: drawPlaceholderFace(at, r * 1.6f)
    }
    val c = m.with
    if (m.state == PhoneModel.State.HOME || c == null) m.rects.forEachIndexed { i, r -> val who = m.callers.getOrNull(i) ?: return@forEachIndexed
      val a = m.t - m.since; val k = min(1f, 0.6f + a * 2.5f) * (1f + 0.012f * sin(t * 1.7f + i)); val q = r.width / 2 * 0.9f * k
      clayCircle(r.center, q, Color.White); who(who, r.center, q * 0.9f, false)
      drawCallButton(Rect(r.center + Offset(q * 0.68f, q * 0.68f), q * 0.27f), true, t * 0.35f + i) }
    else {
      val talking = m.state == PhoneModel.State.TALKING && m.t < m.talkUntil; val rings = m.state != PhoneModel.State.TALKING
      val f = m.face; val shake = if (rings) sin(t * 34f) * mm * 0.006f * (if ((m.t - m.since) % 2.4f < 1.3f) 1f else 0f) else 0f; val at = f.center + Offset(shake, 0f); val r = f.width / 2 * 0.92f
      if (rings || talking) for (i in 0..2) { val k = ((t * 0.8f + i / 3f) % 1f); drawCircle((if (rings) Color(0xFF43C465) else Pal.sun).copy(alpha = (1 - k) * 0.55f), r * (1f + 0.3f * k), at, style = Stroke(mm * 0.012f)) }
      clayCircle(at, r, Color.White); who(c, at, r * 0.92f * (if (talking) 1f + 0.02f * sin(t * 14f) else 1f), talking)
      if (m.state == PhoneModel.State.CALLED) drawCallButton(m.green, true, t)
      drawCallButton(m.red, false, t)
      if (m.state == PhoneModel.State.CALLED && m.t - m.since > 1.2f) drawHand(m.green.center + Offset(m.green.width * 0.12f, m.green.width * 0.16f), mm * 0.05f, abs(sin(t * 3f)))
    }
    m.parts.draw(this)
  }
}
