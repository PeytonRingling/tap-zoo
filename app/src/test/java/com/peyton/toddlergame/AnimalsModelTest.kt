package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.min
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The soundboard: every animal once, and a tap makes it hop, glow and "talk" for as long as its clip plays. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnimalsModelTest {
  private val W = 2208f; private val H = 1840f; private val FW = 1233f; private val FH = 2391f

  @Test fun threeHabitatsOfSixShowEveryAnimalExactlyOnceFavouritesFirst() {
    val all = Habitat.entries.flatMap { it.animals }
    assertEquals(18, all.size); assertEquals(Critter.entries.toSet(), all.toSet())
    Habitat.entries.forEach { assertEquals(6, it.animals.size) }
    assertTrue("dog and cat are on the first page", Habitat.HOME.animals.containsAll(listOf(Critter.DOG, Critter.CAT)))
    for ((w, h) in listOf(W to H, FW to FH)) { val m = AnimalsModel(); m.w = w; m.h = h
      val rs = m.rects(); assertEquals(6, rs.size)
      val (l, r) = m.arrows()
      rs.forEach { assertTrue("tile inside the screen", it.left >= 0f && it.right <= w && it.top >= 0f && it.bottom <= h)
        assertFalse("tiles clear of the arrows", it.contains(l) || it.contains(r)) }
      assertTrue("tiles stay big (${rs[0].width / min(w, h)})", rs[0].width > min(w, h) * 0.25f) }
  }

  @Test fun tappingATileMakesItHopGlowAndTalkForTheLengthOfItsClipOnEveryPage() {
    val m = AnimalsModel(); m.w = W; m.h = H; m.t = 5f
    val seen = HashSet<Critter>()
    repeat(3) {
      for ((i, r) in m.rects().withIndex()) { m.t += 4f; m.tap(r.center); val f = m.pageFriends()[i]; seen += f.k
        assertEquals("$i talks for its clip", m.t + AnimalSounds.talkSecs(f.k), f.talkUntil, 0.001f); assertEquals(m.t, f.hit, 0.001f); assertEquals(0, f.variant) }
      m.t += 1f; m.tap(m.arrows().second)
    }
    assertEquals(Critter.entries.toSet(), seen); assertEquals("three turns come back round", 0, m.page)
    val f0 = m.pageFriends().last(); m.t += 4f; m.tap(m.rects().last().center); val until = f0.talkUntil; m.t += 0.1f; m.tap(m.rects().last().center); assertEquals("a repeat tap inside 0.25 s doesn't restart the talk", until, f0.talkUntil, 0.001f)
    m.tap(Offset(-5f, -5f)); m.tap(Offset(W + 5, H + 5)); m.tap(Offset(Float.NaN, 1f))   // misses are harmless
  }

  @Test fun aQuickSecondTapPlaysTheSecondCallOnlyWhereThereIsOne() {
    val m = AnimalsModel(); m.w = W; m.h = H; m.t = 5f
    m.tap(m.arrows().second)   // FARM: sheep + goat have a second call, horse doesn't
    val sheep = m.pageFriends().indexOfFirst { it.k == Critter.SHEEP }; val horse = m.pageFriends().indexOfFirst { it.k == Critter.HORSE }
    val sc = m.rects()[sheep].center; val s = m.pageFriends()[sheep]
    m.t += 1f; m.tap(sc); assertEquals(0, s.variant)
    m.t += 1f; m.tap(sc); assertEquals("second tap: the other call", 1, s.variant); assertEquals(m.t + AnimalSounds.VARIANT_SECS.getValue(Critter.SHEEP), s.talkUntil, 0.001f)
    m.t += 1f; m.tap(sc); assertEquals("and back again", 2, s.variant); assertEquals(m.t + AnimalSounds.talkSecs(Critter.SHEEP), s.talkUntil, 0.001f)
    m.t += AnimalsModel.SECOND_TAP + 0.5f; m.tap(sc); assertEquals("after a pause it starts with the usual call", 0, s.variant)
    val hc = m.rects()[horse].center; val hf = m.pageFriends()[horse]
    m.t += 1f; m.tap(hc); m.t += 1f; m.tap(hc); assertEquals("no second recording: always the usual one", 0, hf.variant)
    for ((k, n) in AnimalSounds.VARIANTS) { assertTrue(n.startsWith("animal_")); assertTrue(AnimalSounds.VARIANT_SECS.getValue(k) in 1f..3f) }
  }

  @Test fun swipesTurnPagesButTapsAndScrollsDont() {
    val m = AnimalsModel(); m.w = W; m.h = H; m.t = 5f
    fun swipe(dx: Float, dy: Float = 0f) { m.t += 1f; val a = Offset(W * 0.5f, H * 0.5f); m.down(1L, a); m.move(1L, a + Offset(dx, dy)); m.up(1L) }
    swipe(-W * 0.3f); assertEquals("swipe left: next habitat", 1, m.page)
    swipe(W * 0.3f); swipe(W * 0.3f); assertEquals("swipe right wraps to the last", 2, m.page)
    swipe(W * 0.05f); assertEquals("a wobble is a tap", 2, m.page)
    swipe(-W * 0.2f, H * 0.4f); assertEquals("mostly up-and-down isn't a swipe", 2, m.page)
    m.up(99L); m.down(2L, Offset(1f, 1f)); m.down(2L, Offset(2f, 2f)); m.up(2L); m.up(2L)   // stray / doubled events are harmless
    m.t += 1f; m.tap(m.arrows().first); assertEquals("left arrow goes back", 1, m.page)
  }

  @Test fun animalsBlinkAndWiggleOnTheirOwnNowAndThen() {
    val m = AnimalsModel(); m.w = W; m.h = H
    repeat(60 * 15) { m.t += 1 / 60f; m.step(1 / 60f) }
    assertTrue("everyone has blinked and wiggled in 15 s", m.friends.all { it.blinkAt > 0f && it.wiggleAt > 0f })
  }

  @Test fun everyTapIsHeardEvenQuickOnesOnDifferentAnimalsAndTheSecondCallIsAskedFor() {
    val s = FakeSink(); val m = AnimalsModel(s); m.w = W; m.h = H; m.t = 5f
    val rs = m.rects(); val page = m.pageFriends()
    for (i in rs.indices) { m.t += 0.1f; m.tap(rs[i].center) }   // six animals in 0.6 s
    assertEquals("each one plays, none dropped", page.map { it.k to 0 }, s.taps); assertEquals(6, s.haptics.size)
    s.clear(); m.t += 0.05f; m.tap(rs[5].center); assertTrue("a doubled touch inside 0.25 s doesn't restart it", s.taps.isEmpty())
    m.tap(m.arrows().second); val goat = m.pageFriends().indexOfFirst { it.k == Critter.GOAT }
    s.clear(); m.t += 1f; m.tap(m.rects()[goat].center); m.t += 1f; m.tap(m.rects()[goat].center)
    assertEquals("the second quick tap asks for the goat's second call", listOf(Critter.GOAT to 0, Critter.GOAT to 1), s.taps)
  }

  @Test fun aTapInTheGapBetweenTilesGoesToTheNearestAnimalButFarMissesDont() {
    for ((w, h) in listOf(W to H, FW to FH)) { val s = FakeSink(); val m = AnimalsModel(s); m.w = w; m.h = h; m.t = 5f
      val rs = m.rects(); val a = rs[0]; val b = rs[1]
      val gapPoint = if (b.left > a.right) androidx.compose.ui.geometry.Offset((a.right + b.left) / 2f - 1f, a.center.y) else androidx.compose.ui.geometry.Offset(a.center.x, (a.bottom + b.top) / 2f - 1f)
      assertEquals("between tile 0 and 1, nearer 0", 0, m.tileAt(gapPoint))
      m.tap(gapPoint); assertEquals(listOf(m.pageFriends()[0].k to 0), s.taps)
      assertEquals("a far miss", -1, m.tileAt(androidx.compose.ui.geometry.Offset(2f, 2f))); assertEquals(-1, m.tileAt(androidx.compose.ui.geometry.Offset(Float.NaN, 5f))) }
  }
}
