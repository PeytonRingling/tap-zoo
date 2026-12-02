package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

/** v13.6 Balloons feel: forgiving taps (near the balloon or on its string), pops that never repeat the same pitch, and a pop's puff
 *  that nudges the neighbours without popping them. */
class BalloonsPolishTest {
  private val W = 2208f; private val H = 1840f
  private val sizes = ArrayList<Float>()
  private fun model(seed: Int = 1): Pair<BalloonModel, FakeSink> {
    val s = FakeSink(); val m = BalloonModel(s, Random(seed), { sizes += it; Sfx.balloonPop }, stream = false); m.w = W; m.h = H; return m to s
  }
  private fun BalloonModel.run(secs: Float) { var k = 0f; while (k < secs) { t += 1 / 60f; step(1 / 60f); k += 1 / 60f } }
  private fun BalloonModel.only(x: Float, y: Float): Balloon { run(0.1f); balloons.clear(); return make(x, y, kind = BKind.ROUND).also { it.vx = 0f; it.vy = 0f; it.born = -1f } }

  @Test fun aTapJustOutsideTheBalloonOrOnItsStringPopsIt() {
    for (p in listOf(Offset(1.38f, 0f), Offset(0f, 1.6f), Offset(0.3f, 2.8f))) {   // beside it, on the string under the knot, lower down the string
      val (m, _) = model(); val b = m.only(W * 0.5f, H * 0.35f); m.t += 1f
      m.tap(Offset(b.x + p.x * b.r, b.y + p.y * b.r)); assertTrue("$p pops it", b.popAt >= 0f); assertEquals("and doesn't blow up a new one", 1, m.balloons.size)
    }
  }

  @Test fun clearlyEmptySkyStillBlowsUpANewBalloonAndADragDoesntPopByTheString() {
    val (m, s) = model(); val b = m.only(W * 0.5f, H * 0.3f); m.t += 1f
    m.tap(Offset(b.x + b.r * 2.2f, b.y)); assertTrue(b.live); assertEquals("new balloon", 2, m.balloons.size); assertTrue(s.plays.any { it.data === Sfx.inflate })
    m.t += 1f; m.drag(Offset(b.x, b.y + b.r * 2f)); assertTrue("sliding past the string doesn't pop", b.live)
    m.tap(Offset(Float.NaN, 3f)); m.drag(Offset(1f, Float.POSITIVE_INFINITY)); assertTrue(b.live)
  }

  @Test fun popsNeverPlayTheSamePitchTwiceInARow() {
    val (m, _) = model(); m.run(0.1f); m.balloons.clear(); sizes.clear()
    repeat(60) { k -> m.t += 0.3f; val b = m.make(W * 0.5f, H * 0.5f, kind = BKind.ROUND); b.born = -1f; m.pop(b); m.step(0.1f) }
    assertEquals(60, sizes.size); sizes.zipWithNext().forEach { (a, b) -> assertNotEquals("pitch repeated", a, b, 1e-4f) }
    assertTrue("they use many steps", sizes.map { Math.round(it * (Samples.POP_STEPS - 1)) }.toSet().size >= 5)
    assertTrue(sizes.all { it in 0f..1f })
  }

  @Test fun aPopNudgesCloseNeighboursAwayAndMakesThemWobbleButNeverPopsThem() {
    val (m, _) = model(); val b = m.only(W * 0.5f, H * 0.5f)
    val near = m.make(b.x + b.r * 2.2f, b.y, kind = BKind.ROUND).apply { vx = 0f; vy = 0f; born = -1f }
    val far = m.make(W * 0.08f, H * 0.2f, kind = BKind.ROUND).apply { vx = 0f; vy = 0f; born = -1f }
    m.t += 1f; m.pop(b); m.run(BalloonModel.SQUASH + 0.02f)
    assertTrue("near one drifts away: ${near.vx}", near.vx > 0f); assertTrue(near.bumpAt > 0f); assertTrue(near.live)
    assertTrue("far one untouched", far.bumpAt < 0f); assertTrue(far.live)
    m.run(3f); assertTrue("stays on screen", m.balloons.all { it.x in 0f..W && it.y in 0f..H })
  }
}
