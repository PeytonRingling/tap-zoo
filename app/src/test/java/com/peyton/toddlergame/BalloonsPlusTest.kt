package com.peyton.toddlergame

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** v13.5 Balloons extras: a rare BIG star balloon that splits into three, and one gentle color theme per visit. */
class BalloonsPlusTest {
  private val W = 2208f; private val H = 1840f
  private fun model(seed: Int = 1, stream: Boolean = true, theme: Int = 0): Pair<BalloonModel, FakeSink> {
    val s = FakeSink(); val m = BalloonModel(s, Random(seed), { Sfx.balloonPop }, stream = stream, theme = theme); m.w = W; m.h = H; return m to s
  }
  private fun BalloonModel.busy(secs: Float, each: () -> Unit = {}) { var k = 0f; while (k < secs) { t += 1 / 60f; step(1 / 60f); touched(); each(); k += 1 / 60f } }

  @Test fun aBigBalloonComesUpNowAndThenAndSplitsIntoThreeWithoutCrowdingTheSky() {
    val (m, s) = model(); m.busy(1f)
    var big: Balloon? = null; var k = 0
    m.busy(240f) { if (big == null) { big = m.balloons.firstOrNull { it.kind == BKind.BIG && it.live && it.y < H * 0.8f }
        if (big == null && ++k % 40 == 0) m.balloons.firstOrNull { it.live && it.kind == BKind.ROUND && it.y < H }?.let { m.pop(it) } } }
    val b = assertNotNullAndGet(big)
    assertEquals("clearly bigger than any plain one", BalloonModel.BIG_R, b.r / H, 0.001f); assertTrue(BalloonModel.BIG_R > (BalloonModel.R_MIN + BalloonModel.R_SPAN) * 1.2f)
    assertEquals("only one big at a time", 1, m.balloons.count { it.kind == BKind.BIG && it.live })
    val before = m.balloons.filter { it.live }.toSet(); s.clear()
    m.pop(b); m.busy(0.1f)
    val kids = m.balloons.filter { it.live && it !in before && it.y < H && kotlin.math.hypot(it.x - b.x, it.y - b.y) < b.r * 1.2f }   // (a stream riser may come up from the bottom meanwhile)
    assertEquals(kids.joinToString { "${it.kind} ${it.x.toInt()},${it.y.toInt()} r${it.r.toInt()} born${it.born}" } + " big ${b.x.toInt()},${b.y.toInt()} t${m.t}", BalloonModel.SPLIT, kids.size); assertTrue(kids.all { it.kind == BKind.ROUND })
    assertTrue("a soft boing with the pop", s.plays.any { it.data === Sfx.boing })
    assertTrue("sky stays calm: ${m.liveCount()}", m.liveCount() <= m.targetMax + 1)
  }

  @Test fun classicModeAndHandMadeBalloonsAreNeverBig() {
    val (m, _) = model(stream = false); m.busy(1f)
    repeat(200) { m.t += 0.2f; m.tap(androidx.compose.ui.geometry.Offset(W * ((it * 37) % 100) / 100f, H * 0.5f)); m.step(0.2f) }
    assertTrue(m.balloons.none { it.kind == BKind.BIG })
  }

  @Test fun eachVisitUsesOneThemeAndNeverTheSameColorTwiceInARow() {
    for (th in listOf(0, 1, 2, 3, 7, -1)) { val (m, _) = model(theme = th); m.busy(1f)
      val pal = BalloonModel.THEMES[th.mod(BalloonModel.THEMES.size)].toSet()
      val made = (0 until 30).map { m.make(W * 0.5f, H * 0.5f, kind = BKind.ROUND).color }
      assertTrue("theme $th", made.all { it in pal }); made.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) } }
    assertEquals(4, BalloonModel.THEMES.size); BalloonModel.THEMES.forEach { assertTrue(it.size >= 5) }
  }

  private fun <T> assertNotNullAndGet(v: T?): T { assertNotNull("a big balloon showed up", v); return v!! }
}
