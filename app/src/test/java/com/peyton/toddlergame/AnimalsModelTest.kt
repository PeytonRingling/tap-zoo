package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The soundboard: every animal on one page, and a tap makes it hop, glow and "talk" for as long as its clip plays. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnimalsModelTest {
  private val W = 2208f; private val H = 1840f; private val FW = 1233f; private val FH = 2391f
  private val screens = listOf("unfolded land" to (W to H), "unfolded port" to (H to W), "folded port" to (FW to FH), "folded land" to (FH to FW))
  private fun cols(rs: List<androidx.compose.ui.geometry.Rect>) = rs.count { it.top == rs[0].top }

  @Test fun allEighteenTilesFitOnePageOnEveryFoldScreen() {
    assertEquals(18, ANIMALS_BOARD.size); assertEquals(Critter.entries.toSet(), ANIMALS_BOARD.toSet())
    assertEquals("favourites lead", listOf(Critter.DOG, Critter.CAT), ANIMALS_BOARD.take(2))
    for ((name, size) in screens) {
      val (w, h) = size; val m = AnimalsModel(); m.w = w; m.h = h; val rs = m.rects()
      assertEquals("$name has all 18", 18, rs.size)
      rs.forEach { assertTrue("$name tile inside the screen $it", it.left >= 0f && it.right <= w && it.top >= 0f && it.bottom <= h) }
      for (i in rs.indices) for (j in i + 1 until rs.size) assertFalse("$name overlap $i $j", rs[i].overlaps(rs[j].deflate(1f)))
      val c = cols(rs); val rows = rs.map { it.top }.distinct().size
      if (w > h) assertTrue("$name landscape is wide ($c x $rows)", c > rows) else assertTrue("$name portrait is tall ($c x $rows)", rows > c)
      assertEquals("$name fills every row", 0, 18 % c)
      assertTrue("$name tiles are big enough (${rs[0].width})", rs[0].width >= 120f)
    }
    fun c(w: Float, h: Float): Int { val m = AnimalsModel(); m.w = w; m.h = h; return cols(m.rects()) }
    assertEquals("unfolded land is 6 wide", 6, c(W, H)); assertEquals("unfolded port is 3 wide", 3, c(H, W))
    assertEquals("folded port is 3 wide", 3, c(FW, FH)); assertEquals("folded land is 6 wide", 6, c(FH, FW))
  }

  @Test fun everyAnimalOnThePageIsTappableAndTalksForItsClip() {
    for ((name, size) in screens) {
      val (w, h) = size; val s = FakeSink(); val m = AnimalsModel(s); m.w = w; m.h = h; m.t = 5f
      val seen = HashSet<Critter>()
      for ((i, r) in m.rects().withIndex()) { m.t += 4f; m.tap(r.center); val f = m.friends[i]; seen += f.k
        assertEquals("$name $i talks for its clip", m.t + AnimalSounds.talkSecs(f.k), f.talkUntil, 0.001f); assertEquals(m.t, f.hit, 0.001f); assertEquals(0, f.variant) }
      assertEquals(name, Critter.entries.toSet(), seen); assertEquals(18, s.taps.size)
    }
    val m = AnimalsModel(); m.w = W; m.h = H; m.t = 5f
    val f0 = m.friends.last(); m.tap(m.rects().last().center); val until = f0.talkUntil; m.t += 0.1f; m.tap(m.rects().last().center)
    assertEquals("a repeat tap inside 0.25 s doesn't restart the talk", until, f0.talkUntil, 0.001f)
    m.tap(Offset(-5f, -5f)); m.tap(Offset(W + 5, H + 5)); m.tap(Offset(Float.NaN, 1f))   // misses are harmless
  }

  @Test fun aQuickSecondTapPlaysTheSecondCallOnlyWhereThereIsOne() {
    val m = AnimalsModel(); m.w = W; m.h = H; m.t = 5f
    val sheep = m.friends.indexOfFirst { it.k == Critter.SHEEP }; val horse = m.friends.indexOfFirst { it.k == Critter.HORSE }
    val sc = m.rects()[sheep].center; val sf = m.friends[sheep]
    m.t += 1f; m.tap(sc); assertEquals(0, sf.variant)
    m.t += 1f; m.tap(sc); assertEquals("second tap: the other call", 1, sf.variant); assertEquals(m.t + AnimalSounds.VARIANT_SECS.getValue(Critter.SHEEP), sf.talkUntil, 0.001f)
    m.t += 1f; m.tap(sc); assertEquals("and back again", 2, sf.variant); assertEquals(m.t + AnimalSounds.talkSecs(Critter.SHEEP), sf.talkUntil, 0.001f)
    m.t += AnimalsModel.SECOND_TAP + 0.5f; m.tap(sc); assertEquals("after a pause it starts with the usual call", 0, sf.variant)
    val hc = m.rects()[horse].center; val hf = m.friends[horse]
    m.t += 1f; m.tap(hc); m.t += 1f; m.tap(hc); assertEquals("no second recording: always the usual one", 0, hf.variant)
    for ((k, n) in AnimalSounds.VARIANTS) { assertTrue(n.startsWith("animal_")); assertTrue(AnimalSounds.VARIANT_SECS.getValue(k) in 1f..3f) }
  }

  @Test fun aSwipeLeavesEveryTileOnThePage() {
    val m = AnimalsModel(); m.w = W; m.h = H; m.t = 5f
    val before = m.friends.map { it.k }
    fun swipe(dx: Float, dy: Float = 0f) { m.t += 1f; val a = Offset(W * 0.5f, H * 0.5f); m.down(1L, a); m.move(1L, a + Offset(dx, dy)); m.up(1L) }
    swipe(-W * 0.3f); swipe(W * 0.3f); swipe(-W * 0.2f, H * 0.4f)
    assertEquals(before, m.friends.map { it.k }); assertEquals(18, m.rects().size)
    m.up(99L); m.down(2L, Offset(1f, 1f)); m.down(2L, Offset(2f, 2f)); m.up(2L); m.up(2L)   // stray / doubled events are harmless
  }

  @Test fun animalsBlinkAndWiggleOnTheirOwnNowAndThen() {
    val m = AnimalsModel(); m.w = W; m.h = H
    repeat(60 * 15) { m.t += 1 / 60f; m.step(1 / 60f) }
    assertTrue("everyone has blinked and wiggled in 15 s", m.friends.all { it.blinkAt > 0f && it.wiggleAt > 0f })
  }

  @Test fun everyTapIsHeardEvenQuickOnesOnDifferentAnimalsAndTheSecondCallIsAskedFor() {
    val s = FakeSink(); val m = AnimalsModel(s); m.w = W; m.h = H; m.t = 5f
    val rs = m.rects()
    for (i in rs.indices) { m.t += 0.1f; m.tap(rs[i].center) }   // all 18 in 1.8 s
    assertEquals("each one plays, none dropped", m.friends.map { it.k to 0 }, s.taps); assertEquals(18, s.haptics.size)
    s.clear(); m.t += 0.05f; m.tap(rs.last().center); assertTrue("a doubled touch inside 0.25 s doesn't restart it", s.taps.isEmpty())
    val goat = m.friends.indexOfFirst { it.k == Critter.GOAT }
    s.clear(); m.t += AnimalsModel.SECOND_TAP + 0.5f; m.tap(m.rects()[goat].center); m.t += 1f; m.tap(m.rects()[goat].center)
    assertEquals("the second quick tap asks for the goat's second call", listOf(Critter.GOAT to 0, Critter.GOAT to 1), s.taps)
  }

  @Test fun aTapInTheGapBetweenTilesGoesToTheNearestAnimalButFarMissesDont() {
    for ((name, size) in screens) { val (w, h) = size; val s = FakeSink(); val m = AnimalsModel(s); m.w = w; m.h = h; m.t = 5f
      val rs = m.rects(); val a = rs[0]; val b = rs[1]
      val gapPoint = if (b.left > a.right) Offset((a.right + b.left) / 2f - 1f, a.center.y) else Offset(a.center.x, (a.bottom + b.top) / 2f - 1f)
      assertEquals("$name: between tile 0 and 1, nearer 0", 0, m.tileAt(gapPoint))
      m.tap(gapPoint); assertEquals(listOf(m.friends[0].k to 0), s.taps)
      assertEquals("$name: a far miss", -1, m.tileAt(Offset(-50f, -50f))); assertEquals(-1, m.tileAt(Offset(w + 50f, h + 50f))); assertEquals(-1, m.tileAt(Offset(Float.NaN, 5f))) }
  }
}
