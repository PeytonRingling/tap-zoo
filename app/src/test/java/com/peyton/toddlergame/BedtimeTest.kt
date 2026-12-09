package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** v13.9 Bedtime: drifting stars, soft twinkles on tap that get quieter, and a gradual dim of the picture, the phone and the lullaby,
 *  ending asleep (dim, silent, taps ignored). Nothing sudden. */
class BedtimeTest {
  private fun model(min: Int = 10): Pair<BedtimeModel, FakeSink> { val s = FakeSink(); return BedtimeModel(min, s, Random(3)).apply { w = 2208f; h = 1840f } to s }
  private fun BedtimeModel.run(secs: Float, dt: Float = 0.1f) { var k = 0f; while (k < secs) { step(dt); k += dt } }

  @Test fun starsDriftSlowlyAndWrapAround() {
    val (m, _) = model(); val x0 = m.stars.map { it.x }
    m.run(10f)
    val moved = m.stars.mapIndexed { i, s -> (x0[i] - s.x + 1.04f) % 1.04f }
    assertTrue("every star drifted", moved.all { it > 0f })
    assertTrue("slowly: under 5% of the width in 10 s", moved.all { it < 0.05f })
    m.run(600f, dt = 0.1f); assertTrue("they wrap instead of leaving", m.stars.all { it.x in -0.03f..1.03f })
  }

  @Test fun everythingDimsGraduallyAndNeverBrightensBack() {
    val (m, _) = model(10)
    var lastDim = m.dim(); var lastMusic = m.musicFade(); var lastBright = m.windowBrightness(0.8f)!!
    assertEquals(1f, lastDim, 1e-4f); assertEquals(1f, lastMusic, 1e-4f); assertEquals(0.8f, lastBright, 1e-4f)
    while (!m.asleep) {
      m.step(0.1f)
      val d = m.dim(); val mu = m.musicFade(); val b = m.windowBrightness(0.8f)!!
      assertTrue("dim never jumps or brightens at ${m.t}", d <= lastDim + 1e-5f && lastDim - d < 0.02f)
      assertTrue("music only fades", mu <= lastMusic + 1e-5f && lastMusic - mu < 0.02f)
      assertTrue("phone only dims", b <= lastBright + 1e-5f)
      lastDim = d; lastMusic = mu; lastBright = b
    }
    assertEquals(0.25f, m.dim(), 1e-4f); assertEquals(0f, m.musicFade(), 0f); assertEquals(0.02f, m.windowBrightness(0.8f)!!, 0f)
  }

  @Test fun musicIsFullForTheFirstTwoThirds() {
    val (m, _) = model(15); m.run(15 * 60 * 0.6f); assertEquals(1f, m.musicFade(), 1e-4f)
    m.run(15 * 60 * 0.2f); assertTrue(m.musicFade() in 0.1f..0.9f)
  }

  @Test fun tapsMakeSoftTwinklesThatGetQuieter() {
    val (m, s) = model(10)
    m.tap(Offset(300f, 400f)); assertEquals(1, m.twinkles.size)
    val first = s.plays.single(); assertTrue("soft", first.gain <= BedtimeModel.TWINKLE_GAIN)
    m.run(9 * 60f); m.tap(Offset(300f, 400f))
    assertTrue("quieter late in the night", s.plays.last().gain < first.gain * 0.6f)
    m.run(BedtimeModel.TWINKLE_SECS + 0.2f); assertTrue("twinkles fade away", m.twinkles.isEmpty())
  }

  @Test fun aTapStormStaysSoftAndCapped() {
    val (m, s) = model()
    repeat(50) { m.tap(Offset(10f * it, 300f)); m.step(0.02f) }
    assertTrue("twinkles capped", m.twinkles.size <= BedtimeModel.MAX_TWINKLES)
    assertTrue("bells throttled: ${s.plays.size}", s.plays.size <= 50 * 0.02f / BedtimeModel.SOUND_GAP + 2)
  }

  @Test fun asleepIsQuietAndIgnoresTaps() {
    val (m, s) = model(1); m.run(61f); assertTrue(m.asleep)
    m.tap(Offset(100f, 100f)); assertTrue(m.twinkles.isEmpty()); assertTrue(s.plays.isEmpty())
  }

  @Test fun badInputsAreSafe() {
    assertEquals("bad timer falls back to 15 min", 15 * 60f, BedtimeModel(0).total, 0f)
    assertEquals(15 * 60f, BedtimeModel(-5).total, 0f); assertEquals(15 * 60f, BedtimeModel(999).total, 0f)
    val (m, s) = model()
    m.step(Float.NaN); m.step(-1f); assertEquals(0f, m.t, 0f)
    m.tap(Offset(Float.NaN, 3f)); assertTrue(m.twinkles.isEmpty() && s.plays.isEmpty())
    assertNull("unknown phone brightness: leave it alone", m.windowBrightness(null)); assertNull(m.windowBrightness(-1f))
    assertEquals("a very dim phone never gets brighter", 0.04f, m.run(30f).let { m.windowBrightness(0.04f)!! }, 0.001f)
  }
}
