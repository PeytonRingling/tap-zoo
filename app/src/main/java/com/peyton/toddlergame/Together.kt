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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.*
import kotlin.random.Random

internal enum class Turn { BALL, BALLOON }

/** Play together (v14.8, TogetherTest): two players, one on each side of the open phone. First they roll a ball: a touch anywhere on the
 *  ball's side sends it across, and the friend there laughs. After [ROLLS] rolls a balloon rises in the middle: every touch pumps it, but
 *  each side can only fill its own half, so it takes both. Full = pop, confetti, and the ball is back. On a tall screen the sides are top
 *  and bottom, and the top friend looks at the player up there. One player can do both sides; nobody wins or loses. */
internal class TogetherModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  companion object {
    const val ROLLS = 6; const val ROLL = 1.05f; const val PUMPS = 5; const val PARTY = 2.8f; const val IDLE = 6f; const val PUMP_GAP = 0.12f
    val COLORS = listOf(Color(0xFFFF7A6B), Color(0xFF3FA9F5))
  }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  var turn = Turn.BALL; private set
  /** The side the ball rests on or rolls to: 0 = left / bottom, 1 = right / top. */
  var side = 0; private set
  var rollAt = -10f; private set
  private var from = 0.3f; private var fromAcross = 0.5f; private var across = 0.5f
  var rolls = 0; private set; var games = 0; private set
  val pumps = IntArray(2); val pumpAt = FloatArray(2) { -10f }; val laughAt = FloatArray(2) { -10f }
  var popAt: Float? = null; private set
  var turnAt = 0f; private set
  var lastTouch = 0f; private set
  private var landed = true; private val bag = Bag(listOf(Critter.DOG, Critter.CAT, Critter.PIG, Critter.FROG, Critter.LION, Critter.MONKEY, Critter.DUCK, Critter.COW), rnd)
  var friends = listOf(bag.next(), bag.next()); private set
  val parts = Particles(260)
  private var corner = 0f; private val fold = FoldWatch()

  val tall get() = h > w
  val m get() = min(w, h)
  val ballR get() = m * 0.1f
  val friendR get() = m * 0.13f
  /** A point at [along] (0 = side 0's edge, 1 = side 1's edge) and [across] the other way. */
  fun point(along: Float, across: Float) = if (tall) Offset(w * across, h * (1 - along)) else Offset(w * along, h * across)
  fun sideOf(p: Offset) = if (tall) (if (p.y > h / 2) 0 else 1) else (if (p.x < w / 2) 0 else 1)
  /** [px] in from side [s]'s edge, as a fraction of the way across. */
  private fun inward(s: Int, px: Float): Float { val k = (px / max(1f, max(w, h))).coerceAtMost(0.45f); return if (s == 0) k else 1f - k }
  fun friend(s: Int) = point(inward(s, friendR * 1.25f), if (tall) 0.5f else 0.55f)
  /** The ball waits just in front of the friend; each side's dots do too while the balloon fills. */
  private fun rest(s: Int) = inward(s, friendR * 2.35f + ballR * 1.1f)
  fun dot(s: Int, i: Int) = point(inward(s, friendR * 2.65f), (if (tall) 0.5f else 0.55f) + (i - (PUMPS - 1) / 2f) * m * 0.075f / min(w, h))
  private fun k() = ((t - rollAt) / ROLL).coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) }
  /** How far along the ball is, 0..1. */
  fun along() = from + (rest(side) - from) * k()
  fun ball() = point(along(), fromAcross + (across - fromAcross) * k())
  val rolling get() = t - rollAt < ROLL
  fun full(s: Int) = pumps[s] >= PUMPS
  /** 0 empty .. 1 ready to pop. */
  fun fill() = (pumps[0] + pumps[1]) / (2f * PUMPS)

  fun resize(width: Float, height: Float, corner: Float = 0f) {
    if (!(width >= 2f && height >= 2f)) return
    w = width; h = height; this.corner = corner   // everything is kept as fractions, so folding moves it along
    fold.check(w, h) { _, _, _ -> parts.list.clear() }
  }

  private fun roll(to: Int, aim: Float) {
    from = along(); fromAcross = fromAcross + (across - fromAcross) * k()
    side = to; across = aim.coerceIn(0.3f, 0.7f); rollAt = t; landed = false
    sink.play(Sfx.boings[(rolls % 3) + 1], 0.4f); sink.haptic(true)
  }

  fun touch(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || w < 2f) return
    lastTouch = t; val s = sideOf(p); val f = friend(s)
    if ((p - f).getDistance() < friendR * 1.2f && t - laughAt[s] > 0.6f) { laughAt[s] = t; sink.animal(friends[s], 0.8f); if (turn == Turn.BALL && (s != side || rolling)) return }
    if (popAt != null) return
    if (turn == Turn.BALLOON) { pump(s); return }
    val near = (p - ball()).getDistance() < ballR * 1.8f; val mine = if (along() < 0.5f) 0 else 1
    if (s == mine && (!rolling || near)) {
      if (rolling && side != s) return   // it has only just left
      // aimed away from the finger: touch it low and it rolls up a little
      val b = ball(); val off = if (tall) (b.x - p.x) / w else (b.y - p.y) / h
      roll(1 - s, 0.5f + if (near) off * 1.6f else (rnd.nextFloat() - 0.5f) * 0.25f)
    } else if (!near) { sink.play(Sfx.plip, 0.25f); parts.burst(p.x, p.y, 4, listOf(COLORS[s], Color.White), kind = 1, speed = m * 0.3f, size = m * 0.015f, up = 0f, decay = 1.4f) }
  }
  private fun pump(s: Int) {
    if (t - pumpAt[s] < PUMP_GAP) return
    pumpAt[s] = t; sink.haptic()
    if (full(s)) { sink.play(Sfx.plip, 0.2f); return }   // this half is full: the other side's friend is waiting
    pumps[s]++; sink.play(Sfx.inflate, 0.35f); sink.play(Sfx.xylo[(pumps[0] + pumps[1] - 1).coerceIn(0, 9)], 0.35f)
    if (full(0) && full(1)) { popAt = t + 0.35f }
  }

  private var popped = false
  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt)
    if (turn == Turn.BALL && !landed && !rolling) {
      landed = true; rolls++; laughAt[side] = t; sink.play(Sfx.xylo[(rolls + 1).coerceAtMost(9)], 0.4f); sink.play(Sfx.giggle, 0.25f)
      if (rolls >= ROLLS) { turn = Turn.BALLOON; turnAt = t; pumps.fill(0); sink.play(Sfx.wheee, 0.3f) }
    }
    popAt?.let { a ->
      if (!popped && t >= a) { popped = true; sink.play(Sfx.balloonPop, 0.5f); sink.play(Sfx.twinkle, 0.4f); sink.haptic(true); laughAt.fill(t)
        repeat(2) { s -> sink.animal(friends[s], 0.7f, 350L + 900L * s) }
        parts.burst(w / 2, h / 2, 70, Pal.vivid, kind = 4, speed = m * 1.4f, size = m * 0.02f, up = m * 0.4f, decay = 0.5f)
        if (sink === GameSound) Finds.award?.invoke("together") }
      if (t - a >= PARTY) { popAt = null; popped = false; games++; turn = Turn.BALL; turnAt = t; rolls = 0; side = 1 - side; from = rest(side); fromAcross = 0.5f; across = 0.5f; rollAt = -10f; landed = true
        friends = List(2) { bag.next(friends) } }
    }
  }
}

internal fun DrawScope.drawPlayBall(c: Offset, r: Float, turn: Float) {
  softShadow(Rect(c.x - r * 0.8f, c.y + r * 0.8f, c.x + r * 0.8f, c.y + r * 1.15f), r * 0.2f, r * 0.2f)
  rotate(turn, c) { clayCircle(c, r, Color.White, false)
    for (i in 0 until 3) drawArc(listOf(Pal.coral, Pal.sun, Pal.sky)[i], i * 120f, 60f, true, c - Offset(r, r), Size(r * 2, r * 2)); drawCircle(Color.White, r * 0.28f, c) }
  drawOval(Color.White.copy(alpha = 0.5f), c - Offset(r * 0.6f, r * 0.75f), Size(r * 0.5f, r * 0.3f))
}

@Composable
fun TogetherScreen() = TogetherScreenFor(remember { TogetherModel() })

@Composable
internal fun TogetherScreenFor(m: TogetherModel) {
  val corner = Layout.HOME_DP * LocalDensity.current.density
  val time = rememberTicker { dt, _ -> m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat(), corner) }.multiTouch(Unit, onDown = { _, p -> m.touch(p) })) {
    m.resize(size.width, size.height, corner)
    time.value; val t = m.t; val mm = m.m; val r = m.friendR
    modeBackdrop(Color(0xFFFFF7E3), Color(0xFFDFF5E1), t)
    // each player's half in their own colour, with a soft seam between
    for (s in 0..1) { val a = m.point(if (s == 0) 0f else 0.5f, 0f); val b = m.point(if (s == 0) 0.5f else 1f, 1f)
      drawRect(TogetherModel.COLORS[s].copy(alpha = 0.16f + if (m.turn == Turn.BALLOON && !m.full(s) && m.popAt == null) 0.08f * (1 + sin(t * 4f)) else 0f), Offset(min(a.x, b.x), min(a.y, b.y)), Size(abs(a.x - b.x), abs(a.y - b.y))) }
    for (i in 0 until 12) drawCircle(Color.White.copy(alpha = 0.8f), mm * 0.008f, m.point(0.5f, (i + 0.5f) / 12))
    for (s in 0..1) { val c = m.friend(s); val l = t - m.laughAt[s]; val laugh = l in 0f..1.1f; val pump = t - m.pumpAt[s]
      val hop = if (laugh) abs(sin(l * 9f)) * r * 0.22f * (1 - l / 1.1f) else 0f; val wait = m.turn == Turn.BALL && m.side == s && !m.rolling && t - m.lastTouch > TogetherModel.IDLE
      val sq = if (pump in 0f..0.25f) 0.12f * sin(pump / 0.25f * PI.toFloat()) else 0f
      rotate(if (m.tall && s == 1) 180f else 0f, c) { scale(1 + sq, 1 - sq, c) {
        drawCircle(Color.White.copy(alpha = 0.7f), r * 1.35f, c)
        val b = m.ball() - c; val d = b.getDistance().coerceAtLeast(1f); val look = if (m.tall && s == 1) Offset(-b.x / d, -b.y / d) else b / d
        drawCritter(m.friends[s], c - Offset(0f, hop), r, look, if (((t + s) % 3.7f) < 0.14f) 1f else 0f, if (laugh || wait) 0.4f + 0.4f * abs(sin(t * 9f)) else 0.1f) } } }
    val grow = ((t - m.turnAt) * 2f).coerceIn(0f, 1f)
    if (m.turn == Turn.BALL) { val b = m.ball(); val idle = !m.rolling && t - m.lastTouch > TogetherModel.IDLE
      drawPlayBall(b + Offset(0f, if (idle) -abs(sin(t * 4f)) * mm * 0.03f else 0f), m.ballR * (0.3f + 0.7f * grow), m.along() * 900f)
      if (idle) rotate(if (m.tall && m.side == 1) 180f else 0f, b) { drawHand(b, mm * 0.055f, abs(sin(t * 3f))) } }
    else if (m.popAt?.let { t < it } != false) { val c = Offset(size.width / 2, size.height / 2); val f = m.fill(); val br = mm * (0.1f + 0.14f * f) * grow * (1f + 0.04f * exp(-max(0f, t - max(m.pumpAt[0], m.pumpAt[1])) * 5f) * sin(t * 30f))
      drawBalloon(c, br, androidx.compose.ui.graphics.lerp(Pal.sun, Pal.tangerine, f), t, 0f, 0)
      // how much air each side has given: dots in front of its friend that light up
      for (s in 0..1) for (i in 0 until TogetherModel.PUMPS) { val p = m.dot(s, i)
        if (i < m.pumps[s]) clayCircle(p, mm * 0.026f, TogetherModel.COLORS[s], false) else drawCircle(Color.White, mm * 0.02f, p) } }
    m.parts.draw(this)
  }
}
