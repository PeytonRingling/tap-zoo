package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.min

/** Rainbow piano: notes, glissando, multitouch that can't get stuck, and the Twinkle demo, through [FakeSink]. */
class PianoTest {
  private val W = 2208f; private val H = 1840f; private val FW = 1233f; private val FH = 2391f
  private fun model(w: Float = W, h: Float = H): Pair<PianoModel, FakeSink> { val s = FakeSink(); val m = PianoModel(s); m.w = w; m.h = h; m.inset = 84f * 3; return m to s }
  private fun PianoModel.run(secs: Float) { var k = 0f; while (k < secs) { t += 1 / 60f; step(1 / 60f); k += 1 / 60f } }

  @Test fun eightBigRainbowKeysLowToHighOnBothFolds() {
    for ((w, h) in listOf(W to H, FW to FH)) { val (m, _) = model(w, h); val ks = m.keys()
      assertEquals(8, ks.size); assertEquals(8, Sfx.piano.size); assertEquals(8, PianoModel.SINGERS.size)
      ks.forEach { assertTrue("on screen, below the home button", it.left >= 0f && it.top >= m.inset - 0.5f && it.right <= w && it.bottom <= h)
        assertTrue("big: ${min(it.width, it.height)}", min(it.width, it.height) >= 80f * 3 * 0.55f) }
      for (i in 0 until 7) { assertFalse(ks[i].overlaps(ks[i + 1]))
        if (m.vertical()) assertTrue("low at the bottom", ks[i].top > ks[i + 1].top) else assertTrue("low on the left", ks[i].left < ks[i + 1].left) } }
    assertTrue("folded is vertical", model(FW, FH).first.vertical()); assertFalse(model().first.vertical())
    for (i in 1 until 8) assertTrue(Sfx.PIANO_KEY[i] > Sfx.PIANO_KEY[i - 1]); assertEquals(12, Sfx.PIANO_KEY.last() - Sfx.PIANO_KEY.first())
    Sfx.piano.forEach { n -> assertTrue(n.isNotEmpty() && n.all { it.isFinite() && kotlin.math.abs(it) <= 1.2f }) }
  }

  @Test fun eachKeyPlaysItsOwnNoteAndLightsWhileHeld() {
    val (m, s) = model(); m.t = 1f
    m.keys().forEachIndexed { i, k -> m.down(i.toLong(), k.center); assertSame(Sfx.piano[i], s.plays.last().data); assertTrue(m.lit(i)) }
    assertEquals(8, s.plays.size); assertEquals(8, s.haptics.size)
    for (i in 0 until 8) { m.up(i.toLong()); assertFalse(m.lit(i)) }
    assertTrue(m.held.isEmpty())
  }

  @Test fun slidingAcrossPlaysAGlissandoWithNoSkippedKeys() {
    val (m, s) = model(); m.t = 1f; val ks = m.keys()
    m.down(1L, ks[0].center)
    for (i in 1 until 8) { m.t += 0.1f; m.move(1L, ks[i].center) }
    assertEquals((0 until 8).toList(), m.played)
    s.clear(); m.t += 0.1f; m.move(1L, ks[0].center); assertEquals("a fast swipe back plays every key it crossed", (7 downTo 0).toList(), m.played.takeLast(8))
    assertEquals(7, s.plays.size)
    m.t += 0.01f; val before = m.played.size; m.move(1L, ks[0].center + Offset(3f, 0f)); assertEquals("wiggling on one key doesn't retrigger", before, m.played.size)
    m.move(1L, Offset((ks[2].right + ks[3].left) / 2, ks[2].center.y)); assertTrue("a gap counts as the nearest key", m.held[1L] in 2..3)
    m.up(1L); assertTrue(m.held.isEmpty())
  }

  @Test fun fiveFingersAndACancelledGestureNeverLeaveAStuckKey() {
    val (m, _) = model(); m.t = 1f; val ks = m.keys()
    val f = FingerTracker(onDown = m::down, onMove = m::move, onUp = m::up)
    f.event((0 until 5).map { FingerChange(it.toLong(), ks[it].center, true, false, false) })
    assertEquals(5, m.held.size)
    f.event((0 until 5).map { FingerChange(it.toLong(), ks[it + 3].center, true, true, true) })
    assertTrue(m.lit(7)); f.releaseAll()   // pointer stream cancelled (screen left mid-chord)
    assertTrue("nothing held", m.held.isEmpty()); for (i in 0 until 8) assertFalse(m.lit(i))
    f.event(listOf(FingerChange(9, ks[1].center, true, false, false))); f.event(listOf(FingerChange(10, ks[2].center, true, false, false)))   // finger 9 vanished without an up
    assertFalse("a finger missing from the next event lets go", 9L in m.held)
    m.up(10L); m.up(10L); m.up(77L); m.move(55L, ks[0].center); assertTrue(m.held.isEmpty())
    m.down(1L, ks[0].center); m.releaseAll(); assertTrue(m.held.isEmpty())
  }

  @Test fun leftAloneItPlaysTwinkleTwinkleThenStopsAndATouchCutsItShort() {
    val (m, s) = model(); m.t = 0f
    m.run(PianoModel.DEMO_IDLE - 0.5f); assertTrue("quiet before", s.plays.isEmpty())
    m.run(PianoModel.TWINKLE.sumOf { it.second } * PianoModel.BEAT + 1.5f)
    assertEquals(PianoModel.TWINKLE.map { it.first }, m.played); assertEquals(1, m.demos); assertTrue("no buzz for a demo", s.haptics.isEmpty())
    m.run(PianoModel.DEMO_AGAIN + 10f); assertEquals(2, m.demos)
    m.run(200f); assertEquals("only twice while nobody's there", PianoModel.MAX_DEMOS, m.demos)
    m.played.clear(); m.down(1L, m.keys()[3].center); m.up(1L)
    m.run(PianoModel.DEMO_IDLE + 1.0f); assertTrue("after a touch it can demo again", m.demoNote > 0)
    val n = m.played.size; m.down(2L, m.keys()[7].center); assertEquals(-1, m.demoNote); m.run(3f); assertEquals("a touch stops it at once", n + 1, m.played.size)
  }

  @Test fun badInputIsHarmless() {
    val (m, s) = model(); m.t = 1f
    m.down(1L, Offset(Float.NaN, 1f)); m.down(2L, Offset(-50f, -50f)); m.down(3L, Offset(W + 1, H + 1)); assertTrue(s.plays.isEmpty() && m.held.isEmpty())
    m.down(4L, m.keys()[0].center); m.move(4L, Offset(-10f, -10f)); assertFalse("slid off the screen: let go", 4L in m.held)
    m.step(Float.NaN); m.step(-1f)
    val (tiny, ts) = model(1f, 1f); tiny.down(1L, Offset(0.5f, 0.5f)); assertTrue(ts.plays.isEmpty())
  }
}
