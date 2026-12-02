package com.peyton.toddlergame

import android.view.Surface
import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.random.Random

/** Ball pit: physics, taps, flings, tilt, the boing budget and the ball cap, through [FakeSink] with a seeded Random. */
class BallPitTest {
  private val W = 2208f; private val H = 1840f; private val FW = 1233f; private val FH = 2391f
  private fun model(w: Float = W, h: Float = H, seed: Int = 1): Pair<BallPitModel, FakeSink> {
    val s = FakeSink(); val m = BallPitModel(s, Random(seed)); m.w = w; m.h = h; return m to s
  }
  private fun BallPitModel.run(secs: Float, each: () -> Unit = {}) { var k = 0f; while (k < secs) { t += 1 / 60f; step(1 / 60f); each(); k += 1 / 60f } }
  private fun BallPitModel.onScreen() = balls.all { it.x in it.r - 0.5f..w - it.r + 0.5f && it.y in it.r - 0.5f..h - it.r + 0.5f }

  @Test fun ballsFallBounceAndSettleOnTheFloorOnBothFolds() {
    for ((w, h) in listOf(W to H, FW to FH)) { val (m, s) = model(w, h); m.run(0.05f)
      assertEquals(BallPitModel.START, m.balls.size); assertEquals("one animal-face ball to start", 1, m.balls.count { it.critter != null })
      m.balls.forEach { assertTrue("big enough to hit: ${it.r / min(w, h)}", it.r >= min(w, h) * 0.06f) }
      m.run(1.5f); assertTrue("landing boings", s.plays.any { p -> Sfx.boings.any { it === p.data } })
      m.run(10f); assertTrue(m.onScreen())
      assertTrue("they come to rest in the bottom half", m.balls.all { it.y > h * 0.4f && abs(it.vy) < min(w, h) * 0.3f })
      s.clear(); m.run(3f); assertTrue("a settled pile is quiet: ${s.plays.size}", s.plays.size <= 2) }
  }

  @Test fun tapMakesABallJumpWithABoingPitchedBySize() {
    val (m, s) = model(); m.run(8f); s.clear()
    val big = m.balls.first { it.size == 0 && it.critter == null }; val small = m.balls.first { it.size == 2 && it.critter == null }
    m.down(1L, Offset(big.x, big.y)); assertSame(Sfx.boings[0], s.plays.last().data); assertEquals(1, s.haptics.size)
    m.up(1L); assertTrue("jumps up", big.vy < -m.m())
    m.down(2L, Offset(small.x, small.y)); assertSame("small balls are higher", Sfx.boings[4], s.plays.last().data); m.up(2L)
    m.run(0.3f); assertTrue(big.y < H - big.r * 1.5f)
  }

  @Test fun theAnimalBallGiggles() {
    val (m, s) = model(); m.run(6f); s.clear()
    val f = m.balls.first { it.critter != null }; m.down(1L, Offset(f.x, f.y)); m.up(1L)
    assertTrue(s.plays.any { it.data === Sfx.giggle })
  }

  @Test fun dragAndLetGoFlingsWithACappedSpeed() {
    val (m, s) = model(); m.run(6f)
    val b = m.balls.filter { it.critter == null }.maxBy { it.x }; val start = Offset(b.x, b.y)
    m.down(1L, start)
    for (i in 1..6) { m.move(1L, start + Offset(-i * W * 0.03f, -i * H * 0.03f)); m.t += 1 / 60f; m.step(1 / 60f) }
    assertEquals("held: follows the finger", start.x - 6 * W * 0.03f, b.x, 2f)
    s.clear(); m.up(1L)
    assertTrue("thrown up-left: ${b.vx}, ${b.vy}", b.vx < 0f && b.vy < 0f)
    assertTrue("capped", hypot(b.vx, b.vy) <= BallPitModel.MAX_FLING * m.m() + 1f)
    m.down(2L, Offset(b.x, b.y)); repeat(3) { m.move(2L, Offset(b.x + 1e7f, b.y)); m.step(1e-4f) }; m.up(2L)
    assertTrue("a wild finger can't throw it past the cap or off screen", hypot(b.vx, b.vy) <= BallPitModel.MAX_FLING * m.m() + 1f && m.onScreen())
  }

  @Test fun tappingEmptySpaceAddsABallUpToTheCapThenEveryoneHops() {
    val (m, s) = model(); m.run(6f)
    var k = 0
    while (m.balls.size < BallPitModel.MAX_BALLS) { m.down(10L + k, Offset(W * 0.5f, 10f)); m.up(10L + k); k++; m.run(0.4f); assertTrue(k < 40) }
    assertEquals(BallPitModel.MAX_BALLS, m.balls.size); assertTrue("at most one animal ball", m.balls.count { it.critter != null } <= 1)
    val ys = m.balls.map { it.vy }; s.clear(); m.down(99L, Offset(W * 0.5f, 5f)); m.up(99L)
    assertEquals("never more than the cap", BallPitModel.MAX_BALLS, m.balls.size)
    assertTrue("full: they all hop", m.balls.zip(ys).all { (b, v) -> b.vy < v }); assertFalse(s.plays.isEmpty())
  }

  @Test fun tiltRollsTheBallsAndOffMeansDown() {
    val (m, _) = model(); m.run(4f)
    repeat(30) { m.tilt(9.81f, 0f) }   // phone on its side: "down" is the right edge
    m.run(6f); assertTrue("rolled right", m.balls.all { it.x > W * 0.6f })
    m.tiltOff(); m.run(6f); assertTrue("back down", m.balls.all { it.y > H * 0.4f })
    repeat(30) { m.tilt(0f, 0f) }; m.run(2f); assertTrue("flat on a table: they stay on screen", m.onScreen())
    m.tilt(Float.NaN, 1f); m.tilt(Float.POSITIVE_INFINITY, 0f); m.tilt(1e9f, -1e9f); m.run(1f); assertTrue(m.balls.all { it.x.isFinite() && it.y.isFinite() })
  }

  private fun BallPitModel.still(secs: Float, each: () -> Unit = {}): Float { val start = balls.map { it.x to it.y }; run(secs, each)
    return balls.zip(start).maxOf { (b, p) -> hypot(b.x - p.first, b.y - p.second) } }

  @Test fun lyingFlatTheBallsSettleAndStayPutEvenWithSensorBiasAndJitter() {
    val (m, s) = model(); m.run(4f)
    val rnd = Random(3)
    // a phone on a table: a small bias (0.6 m/s², about 3.5°) plus hand/table jitter
    val flat = { m.tilt(0.6f + (rnd.nextFloat() - 0.5f) * 0.8f, -0.4f + (rnd.nextFloat() - 0.5f) * 0.8f) }
    repeat(30) { flat() }; assertEquals("inside the dead zone: no pull", 0f, hypot(m.gx, m.gy), 1e-6f)
    m.balls.forEach { it.vx = m.m() * 2f; it.vy = -m.m() * 1.5f }   // set them rolling
    m.run(2f, flat)
    assertTrue("rolling stops within 2 s", m.balls.all { it.vx == 0f && it.vy == 0f })
    s.clear(); val moved = m.still(5f, flat)
    assertTrue("then nothing drifts: moved $moved px in 5 s", moved < 1f); assertTrue("and it's quiet", s.plays.isEmpty())
    // a tap still works on a flat phone: the ball hops and slides to a stop
    val b = m.balls.first { it.critter == null }; val p0 = b.x to b.y; m.down(1L, Offset(b.x, b.y)); m.up(1L)
    m.run(3f, flat); assertTrue("it moved", hypot(b.x - p0.first, b.y - p0.second) > m.m() * 0.05f); assertTrue("and stopped", b.vx == 0f && b.vy == 0f)
  }

  @Test fun heldUpTiltStillRollsAndTheDeadZoneHasNoJump() {
    val (m, _) = model(); m.run(4f)
    repeat(40) { m.tilt(9.81f * 0.5f, 9.81f * 0.866f) }   // held at 60° from flat, tipped 30° to the right
    assertTrue("held up: strong pull (${hypot(m.gx, m.gy)})", hypot(m.gx, m.gy) > 0.9f); assertTrue(m.gx > 0.4f)
    m.run(6f); assertTrue("rolled right", m.balls.count { it.x > W * 0.5f } >= m.balls.size - 1)
    // gentle tilt just past the dead zone: a gentle, continuous pull (no step at the edge)
    val (n, _) = model(); n.run(1f)
    val pulls = listOf(0.15f, 0.18f, 0.2f, 0.25f, 0.4f).map { f -> repeat(60) { n.tilt(9.81f * f, 0f) }; n.gx }
    assertEquals(0f, pulls[0], 1e-6f); assertTrue("ramps up: $pulls", pulls.zipWithNext().all { (a, b) -> b > a && b - a < 0.2f })
    n.tiltOff(); assertEquals(0f, n.gx, 0f); assertEquals(1f, n.gy, 0f); assertEquals(0f, n.flatness(), 0f)
  }

  @Test fun tiltAxesFollowTheScreenRotation() {
    assertEquals(-1f to 2f, tiltToScreen(1f, 2f, Surface.ROTATION_0))
    assertEquals(2f to 1f, tiltToScreen(1f, 2f, Surface.ROTATION_90))
    assertEquals(1f to -2f, tiltToScreen(1f, 2f, Surface.ROTATION_180))
    assertEquals(-2f to -1f, tiltToScreen(1f, 2f, Surface.ROTATION_270))
    assertEquals("unknown rotation = natural", -1f to 2f, tiltToScreen(1f, 2f, 42))
  }

  @Test fun aPileUpNeverGetsNoisyAndNothingEscapes() {
    val (m, s) = model(); m.run(1f)
    repeat(4) { k -> m.balls.forEach { it.vy = -m.m() * 6f; it.vx = (if (k % 2 == 0) 1 else -1) * m.m() * 5f } }
    s.clear(); m.run(3f)
    val boings = s.plays.count { p -> Sfx.boings.any { it === p.data } }
    assertTrue("at most ${BallPitModel.MAX_BOINGS}/s: $boings in 3 s", boings <= BallPitModel.MAX_BOINGS * 3 + 1)
    assertTrue(m.onScreen())
  }

  @Test fun cancelledOrStrayFingersAndBadInputAreHarmless() {
    val (m, _) = model(); m.run(4f)
    val b = m.balls[0]; m.down(5L, Offset(b.x, b.y)); m.up(5L); m.up(5L); m.up(123L); m.move(77L, Offset(1f, 1f))
    assertTrue("released", m.balls.all { it.finger < 0 })
    m.down(1L, Offset(Float.NaN, 1f)); m.move(1L, Offset(Float.NaN, 1f)); m.step(Float.NaN); m.step(-1f); m.step(10f)
    assertTrue(m.onScreen())
    val (tiny, _) = model(1f, 1f); tiny.run(1f); tiny.down(1L, Offset(0f, 0f)); assertTrue(tiny.balls.isEmpty())
    val (resized, _) = model(); resized.run(2f); resized.w = FW; resized.h = FH * 0.5f; resized.run(1f); assertTrue("shrunk screen: balls pushed back in", resized.onScreen())
  }

  @Test fun stepAllocatesNothingPerFrame() {
    val (m, _) = model(); m.run(3f)
    val mx = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
    val get = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
    fun now() = get.invoke(mx, Thread.currentThread().id) as Long
    m.run(1f); val a = now(); m.run(5f); val per = (now() - a) / 300.0
    assertTrue("bytes/frame $per", per < 200)
  }
}
