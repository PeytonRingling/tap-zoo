package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

/** v13.4 polish of Balloons, Bubbles, Paint and the Animals grid. Looks change; what the kid hears and what spawns must not. */
class PolishTest {
  private val W = 2208f; private val H = 1840f   // Pixel Fold inner screen, px

  // ---------------------------------------------------------------- Balloons
  private fun balloons(seed: Int = 1, pop: (Float) -> FloatArray = Samples::balloonPop): Pair<BalloonModel, FakeSink> {
    val s = FakeSink(); val m = BalloonModel(s, Random(seed), pop, stream = false); m.w = W; m.h = H; return m to s
  }
  private fun BalloonModel.advance(secs: Float, dt: Float = 1 / 60f) { var k = 0f; while (k < secs) { t += dt; step(dt); k += dt } }
  private fun BalloonModel.popOne() { pop(balloons.firstOrNull { it.live } ?: make(W * 0.5f, H * 0.4f, kind = BKind.ROUND)) }

  @Test fun theTenthPopGivesAGentleRewardAndSoDoesTheTwentieth() {
    val (m, s) = balloons(); m.advance(0.3f)
    repeat(9) { m.popOne(); m.t += 2f }
    assertEquals(0, m.rewards)
    val chimes = { s.plays.count { it.data === Sfx.chime } }
    val before = chimes(); val parts = m.parts.list.size
    m.popOne()
    assertEquals(1, m.rewards); assertEquals("a soft chime", before + 1, chimes()); assertTrue("stars fall", m.parts.list.size > parts + 10)
    assertEquals(m.t, m.cheerAt, 0.001f)
    repeat(9) { m.t += 2f; m.popOne() }; assertEquals(1, m.rewards); m.t += 2f; m.popOne(); assertEquals(2, m.rewards)
    assertEquals(20, m.pops)
  }

  @Test fun noRewardWithoutPops() { val (m, s) = balloons(); m.advance(30f); assertEquals(0, m.rewards); assertTrue(s.plays.none { it.data === Sfx.chime }) }

  @Test fun popPitchWobblesAroundTheSizeButStaysInRange() {
    val sizes = ArrayList<Float>(); val (m, _) = balloons(3) { sizes += it; FloatArray(10) }; m.advance(0.3f)
    val bases = ArrayList<Float>()
    repeat(40) { val b = m.make(W * 0.5f, H * 0.4f, kind = BKind.ROUND); bases += ((b.r / min(W, H) - BalloonModel.R_MIN) / BalloonModel.R_SPAN).coerceIn(0f, 1f); m.pop(b) }
    assertEquals(40, sizes.size); sizes.forEach { assertTrue("$it in 0..1", it in 0f..1f) }
    val off = sizes.indices.map { abs(sizes[it] - bases[it]) }
    // wobble (±0.175) + rounding to one of the 7 steps (±1/12) + v13.6's never-the-same-step-twice nudge (one step, 1/6)
    assertTrue("never far from the balloon's size: ${off.max()}", off.all { it <= 0.175f + 1f / 12 + 1f / 6 + 0.001f })
    assertTrue("and it does wobble", off.count { it > 0.02f } >= 15)
  }

  @Test fun wobbleDoesNotChangeWhatSpawns() {
    val (a, _) = balloons(9); val (b, _) = balloons(9); a.advance(1f); b.advance(1f)
    repeat(5) { a.popOne(); b.popOne() }   // same pops either way; the wobble uses its own Random
    a.advance(5f); b.advance(5f)
    assertEquals(a.balloons.map { it.color to it.r }, b.balloons.map { it.color to it.r })
  }

  @Test fun balloonsEaseAwayFromTheSideWallsAndStayOnScreen() {
    val (m, _) = balloons(5); m.advance(0.3f); val mm = min(W, H)
    val b = m.make(W * 0.06f, H * 0.5f, kind = BKind.ROUND); b.vx = -mm * 0.05f
    var maxV = 0f; var minX = Float.MAX_VALUE; var turned = -1f
    repeat(600) { m.t += 1 / 60f; m.step(1 / 60f); if (b in m.balloons) { maxV = maxOf(maxV, abs(b.vx)); minX = minOf(minX, b.x); if (turned < 0 && b.vx > 0) turned = m.t } }
    assertTrue("sideways speed is capped ($maxV)", maxV <= mm * 0.08f + 0.01f)
    assertTrue("turned around before the edge (min x $minX, r ${b.r}); turned at $turned", turned > 0 && minX >= 0f)
    m.balloons.filter { it.live && !it.leaving }.forEach { assertTrue("on screen: ${it.x}", it.x in 0f..W) }
  }

  // ---------------------------------------------------------------- Bubbles
  private fun bubbles(seed: Int = 1): Pair<BubbleModel, FakeSink> { val s = FakeSink(); val m = BubbleModel(s, Random(seed)); m.w = W; m.h = H; return m to s }

  @Test fun anOccasionalBigBubbleAndNeverTwo() {
    val (m, _) = bubbles(2); var sawBig = 0; var maxAtOnce = 0; var prev = false
    repeat(60 * 600) { m.t += 1 / 60f; m.step(1 / 60f); val n = m.bubs.count { it.big }; maxAtOnce = maxOf(maxAtOnce, n); if (n > 0 && !prev) sawBig++; prev = n > 0
      m.bubs.filter { it.big }.forEach { assertEquals("big is big", min(W, H) * BubbleModel.BIG_R, it.r, 0.5f); assertFalse(it.golden) } }
    assertEquals(1, maxAtOnce); assertTrue("big ones show up (saw $sawBig in 10 min)", sawBig in 2..60)
  }

  @Test fun bigBubbleIsSlowerAndPopsLikeAnyOtherWithAnExtraSparkle() {
    val (m, s) = bubbles(); m.step(0.016f); m.bubs.clear()
    m.bubs += Bub(W / 2, H / 2, min(W, H) * 0.21f, Color.Red, 1f, false, H * 0.05f, true)
    m.bubs += Bub(W / 8, H / 2, min(W, H) * 0.2f, Color.Red, 1f, false, H * 0.07f, false)
    val big = m.bubs[0]; val n0 = m.parts.list.size
    m.pop(big, 0); assertEquals("the same pop sound as always", 1, s.plays.size)
    assertTrue("sparkles", m.parts.list.size - n0 > 30); assertEquals(2, m.rings.size)
  }

  @Test fun bubbleSoundsAreStillThePopsAndChime() {
    val (m, s) = bubbles(4); m.step(0.016f)
    val b = m.bubs.first { !it.golden && !it.big }; m.pop(b, 0)
    val expected = Sfx.pop(1500.0 * Math.sqrt(min(W, H) * 0.08 / b.r)); assertEquals(expected.size, s.plays.single().data.size)
    assertEquals(0.6f, s.plays.single().gain, 0f)
  }

  // ---------------------------------------------------------------- Paint
  private fun paint(): Pair<PaintModel, FakeSink> { val s = FakeSink(); val m = PaintModel(s, Random(1)); m.w = W; m.h = H; return m to s }

  @Test fun everyFourthStrokeIsGoldAndEveryEighthIsPearlTheRestRainbow() {
    val (m, _) = paint()
    assertEquals((1..16).map { when (it) { 4, 12 -> 1; 8, 16 -> 2; else -> 0 } }, (1..16).map { m.styleFor(it) })
    val styles = (1..16).map { i -> m.down(i.toLong(), Offset(100f, 100f)); m.up(i.toLong()); m.trails.last().style }
    assertEquals((1..16).map { m.styleFor(it) }, styles); assertEquals(16, m.strokes)
  }

  @Test fun fingerTrailKeepsItsNotesAndOnlyAddsSparkles() {
    val (m, s) = paint(); val plain = ArrayList<Int>(); val sparkle = ArrayList<Int>()
    for (i in 1..8) { s.clear(); m.down(i.toLong(), Offset(500f, 900f)); for (k in 1..30) { m.t += 0.03f; m.move(i.toLong(), Offset(500f + k * 20f, 900f - k * 8f)); m.step(0.03f) }; m.up(i.toLong())
      (if (m.styleFor(i) == 0) plain else sparkle) += s.plays.size }
    assertEquals("every stroke plays the same notes, sparkle or not: $plain $sparkle", 1, (plain + sparkle).toSet().size); assertEquals(6, plain.size); assertEquals(2, sparkle.size)
    assertTrue(s.plays.all { p -> Sfx.bells.any { it === p.data } })
    assertEquals(8, m.strokes)
  }

  @Test fun anEarlyBadStrokeNeverCrashes() {
    val (m, _) = paint(); m.move(99, Offset(1f, 1f)); m.up(99); m.step(0.5f); m.down(1, Offset(-50f, -50f)); m.move(1, Offset(W * 2, H * 2)); m.up(1); m.step(1f)
    assertEquals(1, m.strokes)
  }

  // ---------------------------------------------------------------- Animals grid
  private fun fits(rects: List<Rect>, w: Float, h: Float) {
    rects.forEach { assertTrue("$it inside ${w}x$h", it.left >= 0f && it.top >= 0f && it.right <= w + 0.01f && it.bottom <= h + 0.01f) }
    for (i in rects.indices) for (j in i + 1 until rects.size) assertFalse("tiles $i and $j overlap", rects[i].overlaps(rects[j]))
  }

  @Test fun eighteenAnimalsFitBothFoldScreensInFullRows() {
    for ((w, h, cols) in listOf(Triple(2208f, 1840f, 6), Triple(1080f, 2092f, 3), Triple(2208f, 1600f, 6))) {
      val r = Layout.grid(18, w, h, min(w, h) * 0.04f, square = true, tidy = true)
      assertEquals(18, r.size); fits(r, w, h)
      assertEquals("full rows only", cols, r.count { it.top == r[0].top })
      assertTrue("tiles at least 120 px (a toddler can hit it): ${r[0].width}", r[0].width >= 120f)
      assertEquals("all the same size", 1, r.map { (it.width * 10).toInt() }.distinct().size)
    }
  }

  @Test fun tidyOnlyChangesLayoutsWithAShortLastRow() {
    for (n in 1..20) for ((w, h) in listOf(2208f to 1840f, 1080f to 2092f)) {
      val a = Layout.grid(n, w, h, min(w, h) * 0.04f, square = true); val b = Layout.grid(n, w, h, min(w, h) * 0.04f, square = true, tidy = true)
      assertEquals(n, b.size); fits(b, w, h)
      if (n % a.count { it.top == a[0].top } == 0) assertEquals("n=$n already tidy: nothing changes", a, b)
      else if (b != a) { assertEquals("n=$n fills every row", 0, n % b.count { it.top == b[0].top }); assertTrue("n=$n tiles shrink by at most 25%: ${a[0].width} -> ${b[0].width}", b[0].width >= a[0].width * 0.74f) }
    }
    assertEquals("the menu and other screens don't use tidy", Layout.grid(11, 2208f, 1840f, 70f, square = true), Layout.grid(11, 2208f, 1840f, 70f, square = true, tidy = false))
  }

  @Test fun glowColourWrapsForEveryTile() { for (i in 0 until 40) assertNotNull(Pal.vivid[i % Pal.vivid.size]) }
}
