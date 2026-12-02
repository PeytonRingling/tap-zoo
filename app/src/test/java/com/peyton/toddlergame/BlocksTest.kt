package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** Block tower: taps build, a 2+ tower tumbles on a tap or a swipe, and the blocks stay on the floor to drag, fling and restack. */
class BlocksTest {
  private val W = 2208f; private val H = 1840f; private val FW = 1233f; private val FH = 2391f
  private fun model(w: Float = W, h: Float = H): Pair<BlocksModel, FakeSink> { val s = FakeSink(); val m = BlocksModel(s, Random(2)); m.w = w; m.h = h; return m to s }
  private fun BlocksModel.run(secs: Float) { var k = 0f; while (k < secs) { t += 1 / 60f; step(1 / 60f); k += 1 / 60f } }
  private fun BlocksModel.sky() = Offset(w * 0.15f, h * 0.3f)
  private fun BlocksModel.build(n: Int) { repeat(n) { tap(sky()); run(0.6f) } }

  @Test fun everyTapDropsABlockOntoTheTowerWithANoteThatClimbsOnBothFolds() {
    for ((w, h) in listOf(W to H, FW to FH)) { val (m, s) = model(w, h)
      assertTrue("tall enough to be fun, short enough to fit: ${m.height()}", m.height() in 5..BlocksModel.MAX_HEIGHT)
      for (i in 0 until m.height() - 1) { s.clear(); m.tap(m.sky()); m.run(0.6f)
        val b = m.tower[i]; assertFalse(b.falling); assertEquals(m.slotY(i), b.y, 0.5f)
        assertTrue("note $i", s.plays.any { it.data === Sfx.comboNotes[i] }); assertEquals(1, s.haptics.size) }
      val top = m.tower.last(); assertTrue("top block and the friend on it stay on screen", top.y - m.size() * 1.4f > 0f)
      assertTrue("stacked in one column", m.tower.all { kotlin.math.abs(it.x - m.towerX()) < m.size() * 0.1f })
    }
  }

  @Test fun tapsWhileABlockFallsWaitTheirTurnInsteadOfBeingLost() {
    val (m, _) = model(); m.tap(m.sky()); m.tap(m.sky()); m.tap(m.sky()); m.tap(m.sky())
    assertEquals(1, m.tower.size); assertEquals("at most 2 wait", 2, m.queued)
    m.run(3f); assertEquals(3, m.tower.size); assertTrue(m.tower.none { it.falling }); assertEquals(0, m.queued)
  }

  @Test fun aFullTowerTumblesWithAGiggleAndTheFriendsCallAndTheBlocksStay() {
    val (m, s) = model(); val friend = m.friend
    m.build(m.height())
    assertTrue("it tumbled", m.tower.isEmpty()); assertEquals(m.height(), m.loose.size); assertEquals(1, m.rounds)
    assertTrue(s.plays.any { it.data === Sfx.giggle }); assertEquals(friend, s.animals.last().first); assertNotEquals("a new friend next round", friend, m.friend)
    m.run(0.8f); assertTrue("they fly out to the side", m.loose.any { kotlin.math.abs(it.x - m.towerX()) > m.size() * 2f })
    assertTrue("and stay on screen", m.loose.all { it.x in 0f..m.w && it.y <= m.floor() })
    m.run(3f); assertEquals("the floor does not auto-clear", m.height(), m.loose.size)
    m.tap(m.sky()); m.run(1f); assertEquals(1, m.tower.size); assertEquals("old blocks are still there", m.height(), m.loose.size)
  }

  @Test fun tappingTheTowerKnocksItOverOnceItHasTwoBlocks() {
    val (m, s) = model()
    m.build(1)
    m.tap(Offset(m.towerX(), m.slotY(0))); m.run(0.6f); assertEquals("one block: a tap on it just adds one", 2, m.tower.size); assertEquals(0, m.rounds)
    s.clear(); m.tap(Offset(m.towerX() - 5f, m.slotY(1))); assertEquals(1, m.rounds); assertTrue(m.tower.isEmpty())
    assertTrue(s.plays.any { it.data === Sfx.giggle }); assertEquals(1, s.animals.size)
    m.run(0.5f); assertTrue("knocked from the left: falls right", m.loose.map { it.x }.average() > m.towerX())
  }

  @Test fun aSidewaysSwipeKnocksATowerOfTwoButAWobbleDoesNot() {
    val (m, _) = model(); m.build(2)
    val mid = Offset(m.towerX() - m.size() * 1.6f, m.slotY(0))
    m.down(2L, mid); m.t += 0.05f; m.move(2L, mid + Offset(m.w * 0.04f, 0f)); m.up(2L)
    assertEquals("a wobble is not a swipe", 0, m.rounds); assertEquals(2, m.tower.size)
    m.down(3L, mid); m.t += 0.05f; m.move(3L, mid + Offset(m.w * 0.2f, 10f)); m.up(3L)
    assertEquals(1, m.rounds); assertTrue(m.tower.isEmpty()); assertEquals(2, m.loose.size)
    m.run(0.4f); assertTrue("swiped right: falls right", m.loose.map { it.x }.average() > m.towerX())
  }

  @Test fun aLooseBlockCanBeDraggedAndFlung() {
    val (m, _) = model(); m.build(2); m.tap(Offset(m.towerX(), m.slotY(1))); m.run(1.2f)
    val b = m.loose[0]; val start = Offset(b.x, b.y)
    m.down(5L, start); assertEquals("picks up the block under the finger", b, m.held)
    val dest = Offset(m.w * 0.28f, m.floor() - m.size() * 1.4f)
    m.t += 1 / 30f; m.move(5L, dest); assertEquals(dest.x, b.x, 1f); assertEquals(dest.y, b.y, 1f); assertEquals(b, m.held)
    m.up(5L); assertNull(m.held)
    // fling to the right, where there is room to travel
    val a = Offset(b.x, b.y)
    m.down(6L, a); m.t += 1 / 30f; m.move(6L, a + Offset(120f, -20f)); m.t += 1 / 30f; m.move(6L, a + Offset(240f, -30f))
    m.up(6L); assertTrue("released with a rightward fling (${b.vx})", b.vx > m.size() * 2f)
    val x = b.x; m.run(0.35f); assertTrue("it keeps travelling: $x -> ${b.x}", b.x > x + m.size() * 0.5f)
    m.run(2f); assertTrue("settles on the floor, still on screen", b.y >= m.floor() - m.size() * 0.6f && b.x in 0f..m.w)
  }

  @Test fun aBlockDroppedOnTheTowerRestacks() {
    val (m, s) = model(); m.build(2); m.tap(Offset(m.towerX(), m.slotY(1))); m.run(1.4f)
    val b = m.loose[0]; val above = Offset(m.towerX(), m.slotY(0) - m.size() * 1.2f)
    m.down(7L, Offset(b.x, b.y)); m.t += 0.08f; m.move(7L, above); m.t += 0.15f; m.move(7L, above)   // pause so it is a place, not a fling
    m.up(7L); m.run(0.6f)
    assertTrue("it joined the tower", b in m.tower && !b.loose); assertEquals(0, b.slot)
    assertTrue("landing still plays a note", s.plays.any { it.data === Sfx.comboNotes[0] })
  }

  @Test fun theOldestLooseBlockFadesWhenThereAreMoreThanTwelve() {
    val (m, _) = model()
    m.build(m.height()); val oldest = m.loose.minBy { it.born }; assertEquals(m.height(), m.loose.size)
    m.build(m.height()); assertEquals("two tumbles stay on the floor", m.height() * 2, m.loose.size)
    val before = m.live()
    repeat(BlocksModel.MAX_BLOCKS) { m.tap(m.sky()); m.run(0.6f) }
    assertTrue(m.live() <= BlocksModel.MAX_BLOCKS)
    assertTrue("the oldest loose block was faded", oldest.fading() || oldest !in m.loose)
    assertTrue("never more than a couple fading at once: ${m.loose.size}", m.tower.size + m.loose.size <= BlocksModel.MAX_BLOCKS + 2)
    val faded = m.loose.filter { it.fading() }
    m.run(BlocksModel.FADE_SECS + 0.1f); assertTrue("a faded block is gone", faded.none { it in m.loose })
    assertTrue(before >= m.height())
  }

  @Test fun badInputAndOddScreensAreHarmless() {
    val (m, _) = model()
    m.tap(Offset(Float.NaN, 1f)); m.tap(Offset(1f, Float.POSITIVE_INFINITY)); m.step(Float.NaN); m.step(-1f); m.step(100f)
    m.down(1L, Offset(Float.NaN, 0f)); m.move(1L, Offset(1f, Float.NaN)); m.up(1L); m.up(99L); assertTrue(m.tower.isEmpty())
    val (tiny, _) = model(1f, 1f); tiny.tap(Offset(0f, 0f)); tiny.run(1f); assertTrue(tiny.tower.isEmpty())
    val (flat, _) = model(2400f, 700f); assertTrue("a short screen gets a shorter tower: ${flat.height()}", flat.height() in BlocksModel.KNOCK_MIN until BlocksModel.MAX_HEIGHT)
    repeat(flat.height() - 1) { flat.tap(flat.sky()); flat.run(0.6f) }; assertTrue("its top fits", flat.tower.last().y - flat.size() * 1.4f > 0f)
    repeat(3) { flat.tap(flat.sky()); flat.run(0.6f) }; assertTrue(flat.rounds >= 1)
    val (r, _) = model(); r.build(2); r.tap(Offset(r.towerX(), r.slotY(1))); r.w = FW; r.h = FH * 0.6f; r.run(3f)
    assertTrue("resized mid-tumble: still sane", r.loose.all { it.x.isFinite() && it.y.isFinite() })
  }
}
