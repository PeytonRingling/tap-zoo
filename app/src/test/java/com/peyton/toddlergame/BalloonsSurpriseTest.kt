package com.peyton.toddlergame

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** v13.9 animal balloons: now and then a balloon that looks like all the others pops to reveal one of the 18 animals, which plays its
 *  Animals clip (its sound + the Jessica name), springs out big for a moment, then parachutes down. The star balloon stays. */
class BalloonsSurpriseTest {
  private val W = 2208f; private val H = 1840f
  private fun model(seed: Int = 1, surprise: Int = 3): Pair<BalloonModel, FakeSink> {
    val s = FakeSink(); val m = BalloonModel(s, Random(seed), stream = true, surpriseRnd = Random(surprise)); m.w = W; m.h = H; return m to s
  }
  private fun BalloonModel.busy(secs: Float, dt: Float = 1 / 60f) { var k = 0f; while (k < secs) { touched(); t += dt; step(dt); k += dt } }

  @Test fun aSurpriseBalloonLooksLikeTheOthers() {
    for (theme in BalloonModel.THEMES.indices) {
      val m = BalloonModel(FakeSink(), Random(theme), stream = true, theme = theme); m.w = W; m.h = H; m.busy(0.5f)
      val b = m.make(W / 2, H / 2, kind = BKind.ANIMAL)
      assertTrue("theme colour, not the old see-through blue", b.color in BalloonModel.THEMES[theme])
    }
  }

  @Test fun popRevealsTheAnimalWhichSaysItsNameThenParachutes() {
    val (m, s) = model(); m.busy(1f)
    val b = m.make(W * 0.4f, H * 0.3f, kind = BKind.ANIMAL); s.clear(); m.parachutes.clear()
    m.pop(b); m.pop(b)
    assertEquals("its Animals clip (sound + name), once", listOf(b.critter to 0L), s.animals)
    m.busy(0.1f)
    val rv = m.reveals.single(); assertEquals(b.critter, rv.critter); assertEquals(b.x, rv.x, 1f); assertEquals(b.y, rv.y, 1f)
    assertTrue("bigger than a parachute rider", rv.r > b.r * 0.6f)
    m.busy(BalloonModel.REVEAL_SECS - 0.3f); assertEquals(1, m.reveals.size); assertTrue(m.parachutes.isEmpty())
    m.busy(0.4f); assertTrue(m.reveals.isEmpty()); assertEquals(b.critter, m.parachutes.single().critter)
    assertEquals("no second voice when it floats down", 1, s.animals.size)
  }

  @Test fun everyOneOfThe18TurnsUpBeforeAnyRepeat() {
    val (m, _) = model(surprise = 9)
    val draws = List(18 * 4) { m.nextSurprise() }
    for (k in 0 until 4) assertEquals("round $k", Critter.entries.toSet(), draws.subList(k * 18, k * 18 + 18).toSet())
    assertTrue("never the same animal twice in a row", draws.zipWithNext().none { (a, b) -> a == b })
  }

  @Test fun stillRareAndTheStarBalloonStays() {
    val (m, _) = model(seed = 5); m.busy(1f)
    var animals = 0; var stars = 0; val total = 2400
    repeat(total) {
      m.balloons.filter { it.live }.forEach { b -> if (b.kind == BKind.ANIMAL) animals++; if (b.kind == BKind.BIG) stars++; m.pop(b) }
      m.busy(0.5f)
    }
    val made = m.pops
    assertTrue("animals are not most balloons: $animals of $made", animals > 0 && animals * 8 < made)
    assertTrue("the star balloon still shows up", stars > 0)
  }

  @Test fun aRunOfSurprisesStaysUncluttered() {
    val (m, s) = model(); m.busy(1f)
    repeat(6) { m.pop(m.make(W * (0.15f + it * 0.14f), H * 0.3f, kind = BKind.ANIMAL)); m.busy(0.2f) }
    assertTrue("reveals don't pile up", m.reveals.size <= 6)
    m.busy(BalloonModel.REVEAL_SECS + 0.1f)
    assertTrue(m.reveals.isEmpty()); assertTrue("parachutes capped", m.parachutes.size <= BalloonModel.MAX_PARACHUTES)
    assertEquals(6, s.animals.size)
  }

  @Test fun aTinyOrNotYetMeasuredScreenDoesNothing() {
    val s = FakeSink(); val m = BalloonModel(s, Random(1), stream = true); m.w = 1f; m.h = 1f
    m.t += 0.5f; m.step(0.5f); assertTrue(m.balloons.isEmpty() && m.reveals.isEmpty() && s.animals.isEmpty())
  }
}
