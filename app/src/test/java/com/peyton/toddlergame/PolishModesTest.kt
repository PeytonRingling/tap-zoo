package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.min
import kotlin.random.Random

/** v13.5 polish of Peekaboo, Drums, Feed, Wash, Fireworks, Pond and Aquarium: what a toddler hears and sees after a touch. */
class PolishModesTest {
  private val W = 2208f; private val H = 1840f

  // ---------------------------------------------------------------- shuffle bag
  @Test fun bagGivesEveryAnimalOnceBeforeAnyRepeat() {
    val bag = Bag(Critter.entries, Random(5)); val first = List(18) { bag.next() }
    assertEquals(Critter.entries.toSet(), first.toSet())
    val more = List(18 * 6) { bag.next() }; val all = first + more
    for (i in 1 until all.size) assertNotEquals("never twice in a row at $i", all[i - 1], all[i])
    all.chunked(18).forEach { assertEquals("each round of 18 has them all", 18, it.toSet().size) }
  }

  @Test fun bagAvoidsWhatsOnScreenWhenItCan() {
    val bag = Bag(listOf(1, 2, 3), Random(1)); val got = List(3) { bag.next(avoid = listOf(1)) }
    assertEquals(setOf(1, 2, 3), got.toSet()); assertEquals("avoided until it's the only one left", 1, got.last())
    assertEquals("a one-item bag still answers", 7, Bag(listOf(7), Random(1)).next(avoid = listOf(7)))
  }

  // ---------------------------------------------------------------- Peekaboo
  private fun peek(seed: Int = 3): Pair<PeekModel, FakeSink> { val s = FakeSink(); val m = PeekModel(s, Random(seed)); m.w = W; m.h = H; return m to s }

  @Test fun peekabooShowsEveryAnimalBeforeRepeating() {
    val (m, _) = peek()
    var i = 0
    while (m.shown.size < 18) { val rc = m.rects()[i % 4]; m.tap(rc.center); i++; repeat(20) { m.t += 0.25f; m.step(0.25f) } }
    assertEquals(Critter.entries.toSet(), m.shown.toSet())
    assertEquals("the four on screen at the start are all different", 4, m.spots.map { it.critter }.toSet().size)
  }

  @Test fun theCoverStaysOpenForTheWholeClip() {
    val (m, s) = peek(); val spot = m.spots[0]; spot.critter = Critter.DONKEY
    m.t = 10f; m.tap(m.rects()[0].center)
    val need = PeekModel.VOICE_DELAY + AnimalSounds.talkSecs(Critter.DONKEY)
    assertTrue("open long enough for the 3.1 s donkey: ${spot.openFor}", spot.openFor >= need + 0.3f)
    assertEquals(Critter.DONKEY to 650L, s.animals.single())
    m.t = 10f + need; m.step(0.016f); assertTrue("still up when the name ends", m.open(spot)); assertEquals(Critter.DONKEY, spot.critter)
    m.t = 10f + spot.openFor + PeekModel.SINK + 0.1f; m.step(0.016f); assertFalse(m.open(spot)); assertNotEquals("a new friend hides there now", Critter.DONKEY, spot.critter)
    // a short clip keeps the old 3.2 s
    val (m2, _) = peek(); m2.spots[1].critter = Critter.CHICK; m2.t = 5f; m2.tap(m2.rects()[1].center); assertEquals(PeekModel.OPEN, m2.spots[1].openFor, 0.001f)
  }

  @Test fun peekabooTapsSoundAndMissesAreHarmless() {
    val (m, s) = peek(); m.t = 5f; m.tap(m.rects()[2].center)
    assertTrue(s.plays.any { it.data === Sfx.peekaboo }); assertTrue(s.plays.any { it.data === Sfx.boing }); assertEquals(listOf(true), s.haptics)
    m.t += 0.8f; m.tap(m.rects()[2].center); assertTrue("a tap on the shown animal giggles", s.plays.any { it.data === Sfx.giggle })
    s.clear(); m.tap(Offset(-1f, -1f)); m.tap(Offset(Float.NaN, 3f)); assertTrue(s.plays.isEmpty())
  }

  // ---------------------------------------------------------------- Drums
  private fun drums(): Pair<DrumModel, FakeSink> { val s = FakeSink(); val m = DrumModel(s); m.w = W; m.h = H; return m to s }
  private val kit get() = listOf(Sfx.tom, Sfx.kick, Sfx.snare, Sfx.cymbal)

  @Test fun slidingAcrossTheDrumsPlaysEachOnceLikeTheBars() {
    val (m, s) = drums(); val d = m.drums()
    m.hit(1, d[0].first, true)
    for (k in 1..20) m.hit(1, d[0].first + Offset(k.toFloat(), 0f), false)   // wiggling on one drum: no repeats
    assertEquals(1, s.plays.count { it.data in kit })
    for (i in 1..3) { m.hit(1, Offset((d[i - 1].first.x + d[i].first.x) / 2, d[i].first.y - d[i].second * 3f), false); m.hit(1, d[i].first, false) }
    assertEquals("a roll across all four", listOf(Sfx.tom, Sfx.kick, Sfx.snare, Sfx.cymbal), s.plays.filter { it.data in kit }.map { it.data })
    m.hit(1, Offset(d[3].first.x, d[3].first.y - d[3].second * 3f), false); m.hit(1, d[3].first, false)
    assertEquals("off and back on again plays again", 5, s.plays.count { it.data in kit })
    m.up(1); assertFalse(1L in m.finger)
  }

  @Test fun barsStillGlissAndTwoFingersAreIndependent() {
    val (m, s) = drums(); val b = m.bars()
    m.hit(1, b[0].center, true); for (r in b.drop(1)) m.hit(1, r.center, false)
    assertEquals((1..8).map { Sfx.xylo[it] }, s.plays.map { it.data })
    s.clear(); m.hit(2, m.drums()[0].first, true); m.hit(3, m.drums()[0].first, true)
    assertEquals("two fingers on one drum = two hits", 2, s.plays.size)
    m.hit(9, Offset(Float.NaN, 1f), true); m.up(42)   // nonsense is harmless
  }

  // ---------------------------------------------------------------- Feed
  @Test fun fastFeedingClimbsALittleTuneAndAPauseStartsItAgain() {
    val s = FakeSink(); val m = FeedModel(s, Random(1)); m.w = W; m.h = H; m.step(0.016f)
    fun feed() { m.down(1, Offset(W * 0.9f, H * 0.05f)); m.up(1); repeat(40) { m.t += 0.016f; m.step(0.016f) } }
    repeat(4) { feed() }
    val notes = s.plays.filter { p -> Sfx.comboNotes.any { it === p.data } }.map { p -> Sfx.comboNotes.indexOfFirst { it === p.data } }
    assertEquals(listOf(0, 1, 2, 3), notes)
    m.t += 3f; s.clear(); feed()
    assertEquals("after a pause it starts at the bottom", 0, Sfx.comboNotes.indexOfFirst { it === s.plays.first { p -> Sfx.comboNotes.any { n -> n === p.data } }.data })
  }

  // ---------------------------------------------------------------- Wash
  @Test fun aSplatScrubbedCleanTingsOnce() {
    val s = FakeSink(); val m = WashModel(s, Random(2), WashAnimal.PIG); m.w = W; m.h = H
    repeat(120) { m.t += 0.016f; m.step(0.016f) }
    val sp = m.splats.first(); val p = m.splatAt(sp)
    repeat(WashModel.RUBS + 3) { m.t += 0.2f; m.down(it.toLong(), p); m.up(it.toLong()) }
    assertEquals(0, sp.dirt); assertTrue(m.spotless >= 1)
    val tings = s.plays.count { it.data === Sfx.twinkle }; assertEquals("one ting per clean splat", m.spotless, tings)
  }

  // ---------------------------------------------------------------- Fireworks
  @Test fun aBuiltUpBurstCracklesAndAPlainOneDoesNot() {
    val s = FakeSink(); val m = FireworksModel(s, Random(1)); m.w = W; m.h = H; m.step(0.016f)
    m.t = 1f; m.down(1, Offset(W / 2, H / 3)); m.up(1); m.t += 0.5f; m.step(0.016f)
    val plainCrackles = s.plays.count { it.data === Sfx.crackle }
    s.clear(); m.t = 5f
    repeat(3) { m.down(it.toLong() + 2, Offset(W / 2, H / 3)); m.up(it.toLong() + 2); m.t += 0.2f; m.step(0.016f) }
    m.t += 0.5f; m.step(0.016f)
    assertTrue("built-up (power 2+) crackles", s.plays.count { it.data === Sfx.crackle } > 0)
    assertTrue(plainCrackles <= 1)
  }

  // ---------------------------------------------------------------- Pond
  @Test fun pondPlopsLowOnTheLeftAndHighOnTheRight() {
    val m = PondModel(FakeSink(), Random(1)); m.w = W; m.h = H
    assertEquals(0, m.plopIndex(0f)); assertEquals(Sfx.plops.size - 1, m.plopIndex(W)); assertEquals(Sfx.plops.size - 1, m.plopIndex(W * 5))
    assertEquals(0, m.plopIndex(-50f)); assertEquals((0 until W.toInt() step 50).map { m.plopIndex(it.toFloat()) }.sorted(), (0 until W.toInt() step 50).map { m.plopIndex(it.toFloat()) })
  }

  // ---------------------------------------------------------------- Aquarium
  @Test fun aTappedFishShowsALittleHeart() {
    val s = FakeSink(); val m = AquaModel(s, Random(1)); m.w = W; m.h = H; repeat(30) { m.t += 0.016f; m.step(0.016f) }
    val f = m.fish.first(); val before = m.parts.list.count { it.kind == 2 }
    m.tap(Offset(f.x, f.y))
    assertTrue(m.parts.list.count { it.kind == 2 } > before); assertSame(Sfx.blubs[f.voice], s.plays.first().data)
  }
}
