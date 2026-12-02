package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** Block tower: taps build, a full tower (or a tap on it) tumbles with a giggle and the friend's call, then the floor clears. */
class BlocksTest {
  private val W = 2208f; private val H = 1840f; private val FW = 1233f; private val FH = 2391f
  private fun model(w: Float = W, h: Float = H): Pair<BlocksModel, FakeSink> { val s = FakeSink(); val m = BlocksModel(s, Random(2)); m.w = w; m.h = h; return m to s }
  private fun BlocksModel.run(secs: Float) { var k = 0f; while (k < secs) { t += 1 / 60f; step(1 / 60f); k += 1 / 60f } }
  private fun BlocksModel.sky() = Offset(w * 0.15f, h * 0.3f)

  @Test fun everyTapDropsABlockOntoTheTowerWithANoteThatClimbsOnBothFolds() {
    for ((w, h) in listOf(W to H, FW to FH)) { val (m, s) = model(w, h)
      assertTrue("tall enough to be fun, short enough to fit: ${m.height()}", m.height() in 5..BlocksModel.MAX_HEIGHT)
      for (i in 0 until m.height() - 1) { s.clear(); m.tap(m.sky()); m.run(0.6f)   // snappy: lands within 0.6 s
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

  @Test fun aFullTowerTumblesWithAGiggleAndTheFriendsCallThenClearsAndBuildsAgain() {
    val (m, s) = model(); val friend = m.friend
    repeat(m.height()) { m.tap(m.sky()); m.run(1f) }
    assertTrue("it tumbled", m.tower.isEmpty()); assertEquals(m.height(), m.loose.size); assertEquals(1, m.rounds)
    assertTrue(s.plays.any { it.data === Sfx.giggle }); assertEquals(friend, s.animals.last().first); assertNotEquals("a new friend next round", friend, m.friend)
    m.run(0.8f); assertTrue("they fly out to the side", m.loose.any { kotlin.math.abs(it.x - m.towerX()) > m.size() * 2f })
    assertTrue("and stay on screen", m.loose.all { it.x in 0f..m.w && it.y <= m.floor() })
    m.run(BlocksModel.CLEAR_AFTER); assertTrue("floor clears", m.loose.isEmpty())
    m.tap(m.sky()); m.run(1f); assertEquals(1, m.tower.size)
  }

  @Test fun tappingTheTowerKnocksItOverOnceItHasThreeBlocks() {
    val (m, s) = model()
    repeat(2) { m.tap(m.sky()); m.run(1f) }
    m.tap(Offset(m.towerX(), m.slotY(0))); m.run(1f); assertEquals("two blocks: a tap on it just adds one", 3, m.tower.size); assertEquals(0, m.rounds)
    s.clear(); m.tap(Offset(m.towerX() - 5f, m.slotY(1))); assertEquals(1, m.rounds); assertTrue(m.tower.isEmpty())
    m.run(0.5f); assertTrue("knocked from the left: falls right", m.loose.map { it.x }.average() > m.towerX())
    val b = m.loose.first(); m.run(1.2f); val vy = b.vy; m.tap(Offset(b.x, b.y)); assertTrue("a tumbling block can be kicked", b.vy < vy - m.size())
  }

  @Test fun badInputAndOddScreensAreHarmless() {
    val (m, _) = model()
    m.tap(Offset(Float.NaN, 1f)); m.tap(Offset(1f, Float.POSITIVE_INFINITY)); m.step(Float.NaN); m.step(-1f); m.step(100f); assertTrue(m.tower.isEmpty())
    val (tiny, _) = model(1f, 1f); tiny.tap(Offset(0f, 0f)); tiny.run(1f); assertTrue(tiny.tower.isEmpty())
    val (flat, _) = model(2400f, 700f); assertTrue("a short screen gets a shorter tower: ${flat.height()}", flat.height() in BlocksModel.KNOCK_MIN until BlocksModel.MAX_HEIGHT)
    repeat(flat.height() - 1) { flat.tap(flat.sky()); flat.run(0.6f) }; assertTrue("its top fits", flat.tower.last().y - flat.size() * 1.4f > 0f)
    repeat(3) { flat.tap(flat.sky()); flat.run(0.6f) }; assertTrue(flat.rounds >= 1)
    val (r, _) = model(); repeat(5) { r.tap(r.sky()); r.run(1f) }; r.tap(Offset(r.towerX(), r.slotY(2))); r.w = FW; r.h = FH * 0.6f; r.run(3f)
    assertTrue("resized mid-tumble: still sane", r.loose.all { it.x.isFinite() && it.y.isFinite() })
  }
}
