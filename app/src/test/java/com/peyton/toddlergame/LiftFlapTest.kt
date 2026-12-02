package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.min
import kotlin.random.Random

/** Lift the flap: swing open + real clip, swing shut, no repeats until every animal has shown, a celebration for every flap opened. */
class LiftFlapTest {
  private val W = 2208f; private val H = 1840f; private val FW = 1233f; private val FH = 2391f
  private fun model(w: Float = W, h: Float = H, seed: Int = 1): Pair<FlapModel, FakeSink> { val s = FakeSink(); val m = FlapModel(s, Random(seed)); m.w = w; m.h = h; return m to s }
  private fun FlapModel.run(secs: Float) { var k = 0f; while (k < secs) { t += 1 / 30f; step(1 / 30f); k += 1 / 30f } }

  @Test fun sixBigFlapsOnTheBarnOnBothFolds() {
    for ((w, h) in listOf(W to H, FW to FH)) { val (m, _) = model(w, h); val rs = m.rects()
      assertEquals(6, rs.size); assertEquals(listOf(0, 1, 0, 2, 1, 2), m.flaps.map { it.kind })
      val b = m.barn(); rs.forEach { assertTrue("on the barn", it.left >= b.left - 1 && it.right <= b.right + 1 && it.top >= b.top - 1 && it.bottom <= b.bottom + 1)
        assertTrue("big: ${min(it.width, it.height) / min(w, h)}", min(it.width, it.height) > min(w, h) * 0.2f) }
      for (i in rs.indices) for (j in i + 1 until rs.size) assertFalse(rs[i].overlaps(rs[j])) }
  }

  @Test fun aTapSwingsItOpenTheAnimalSpeaksThenItShuts() {
    val (m, s) = model(); m.t = 5f
    val rc = m.rects()[4]; m.tap(rc.center); val f = m.flaps[4]; val k = f.critter!!
    assertEquals("its real clip, after the swing starts", listOf(k to (FlapModel.VOICE_DELAY * 1000).toLong()), s.animals)
    assertTrue(s.haptics.isNotEmpty()); assertTrue(m.isOpen(f))
    m.run(FlapModel.SWING + 0.05f); assertEquals(1f, m.openness(f), 0.001f)
    val openFor = f.closeAt - f.openAt
    assertTrue("open for the whole clip and a moment: $openFor", openFor >= FlapModel.VOICE_DELAY + AnimalSounds.talkSecs(k) + FlapModel.HOLD && openFor >= FlapModel.MIN_OPEN)
    m.run(openFor + FlapModel.SWING + 0.1f); assertFalse("shut again", m.isOpen(f)); assertEquals(0f, m.openness(f), 0f)
  }

  @Test fun tappingAnOpenFlapGigglesAndKeepsItOpenButNeverReopens() {
    val (m, s) = model(); m.t = 5f; val c = m.rects()[0].center
    m.tap(c); val k = m.flaps[0].critter; m.run(0.5f); s.clear()
    m.tap(c); assertTrue(s.plays.any { it.data === Sfx.giggle }); assertTrue("no new animal", s.animals.isEmpty()); assertEquals(k, m.flaps[0].critter)
    m.tap(c); assertEquals("giggles are spaced", 1, s.plays.count { it.data === Sfx.giggle })
    assertEquals(1, m.shown.size)
  }

  @Test fun everyAnimalShowsOnceBeforeAnyRepeatAndNeverTwiceAtOnce() {
    val (m, _) = model(seed = 9); m.t = 5f
    var i = 0
    while (m.shown.size < 18 * 2) { m.tap(m.rects()[i % 6].center); i++; m.run(0.4f)
      val showing = m.flaps.filter { m.isOpen(it) }.mapNotNull { it.critter }; assertEquals("no twins on screen", showing.size, showing.toSet().size); assertTrue(i < 400) }
    assertEquals(Critter.entries.toSet(), m.shown.take(18).toSet()); assertEquals(Critter.entries.toSet(), m.shown.drop(18).take(18).toSet())
    assertTrue("dog and cat are in", Critter.DOG in m.shown && Critter.CAT in m.shown)
  }

  @Test fun openingEveryFlapCelebratesOnceThenStartsOver() {
    val (m, s) = model(); m.t = 5f
    for (i in 0 until 5) { m.tap(m.rects()[i].center); m.run(0.1f) }
    assertEquals(0, m.rounds); assertFalse(s.plays.any { it.data === Sfx.chime })
    m.tap(m.rects()[0].center); assertEquals("re-opening one doesn't count twice", 0, m.rounds)
    m.run(8f); m.tap(m.rects()[0].center); assertEquals(0, m.rounds)
    m.tap(m.rects()[5].center); assertEquals(1, m.rounds); assertTrue(s.plays.any { it.data === Sfx.chime }); assertTrue(m.opened.isEmpty())
    m.run(8f); for (i in 0 until 6) m.tap(m.rects()[i].center); assertEquals("and again", 2, m.rounds)
  }

  @Test fun idleHintsWiggleAShutFlapThenStopQuietly() {
    val (m, s) = model(); m.run(7f); assertTrue(m.flaps.any { it.wiggleAt > 0f }); assertTrue("hints are silent", s.plays.isEmpty() && s.animals.isEmpty())
    m.run(100f); val last = m.flaps.maxOf { it.wiggleAt }; m.run(10f); assertEquals("gives up after a while", last, m.flaps.maxOf { it.wiggleAt }, 0f)
  }

  @Test fun missesAndBadInputAreHarmless() {
    val (m, s) = model(); m.t = 5f
    m.tap(Offset(2f, 2f)); m.tap(Offset(Float.NaN, 1f)); m.tap(Offset(-1e9f, 1e9f)); assertTrue(s.animals.isEmpty())
    m.step(Float.NaN); m.step(-1f); m.step(1e6f)
    val (tiny, ts) = model(1f, 1f); tiny.tap(Offset(0.5f, 0.5f)); assertTrue(ts.animals.isEmpty())
  }
}
