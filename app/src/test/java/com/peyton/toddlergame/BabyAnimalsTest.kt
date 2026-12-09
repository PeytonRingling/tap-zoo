package com.peyton.toddlergame

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** v14 baby animals: seven little ones beside their parents, still all 18 on one page; each has its own call; parents unchanged. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BabyAnimalsTest {
  private val screens = listOf("unfolded land" to (2208f to 1840f), "unfolded port" to (1840f to 2208f), "folded port" to (1233f to 2391f), "folded land" to (2391f to 1233f))
  private fun model(w: Float, h: Float, s: SoundSink = FakeSink()) = AnimalsModel(s).apply { this.w = w; this.h = h; t = 5f }

  @Test fun sevenBabiesNextToTheirParents() {
    assertEquals(listOf("baby_puppy", "baby_kitten", "baby_calf", "baby_piglet", "baby_foal", "baby_lamb", "baby_chick"), BABIES.map { it.clip })
    assertEquals(setOf(Critter.DOG, Critter.CAT, Critter.COW, Critter.PIG, Critter.HORSE, Critter.SHEEP, Critter.HEN), BABIES.map { it.parent }.toSet())
    assertEquals("the hen's baby is a chick", Critter.CHICK, Baby.CHICK.look)
    val m = model(2208f, 1840f)
    assertEquals("still 18 on one page", 18, m.friends.size); assertEquals(18, m.rects().size)
    assertEquals(7, m.friends.count { it.baby != null })
    for (f in m.friends) assertEquals("${f.k}", BABIES.any { it.parent == f.k }, f.baby != null)
  }

  @Test fun babiesFitInsideTheirTileAndDontCoverTheParent() {
    for ((name, wh) in screens) {
      val m = model(wh.first, wh.second); val rs = m.rects()
      for (i in m.friends.indices) {
        val (c, r) = m.babySpot(i) ?: continue; val rc = rs[i]
        assertTrue("$name ${m.friends[i].k} baby on screen", c.x + r <= m.w && c.y + r <= m.h && c.x - r >= 0 && c.y - r >= 0)
        assertTrue("$name baby centre in its parent's tile", rc.contains(c))
        val parent = Offset(rc.center.x, rc.center.y + rc.height * 0.04f); val pr = rc.width * 0.34f
        assertTrue("$name baby beside, not on, the parent", (c - parent).getDistance() >= (pr + r) * 0.95f)
        assertTrue("$name baby target big enough (${r * 3.2f} px across)", r * 3.2f >= 140f)   // hit circle is 1.6 r
        for (j in rs.indices) if (j != i) assertFalse("$name baby $i reaches into tile $j", rs[j].contains(c))
      }
    }
  }

  @Test fun tappingABabyPlaysItsOwnCallAndTheParentIsUnchanged() {
    val s = FakeSink(); s.clipsAvailable += BABIES.map { it.clip }
    val m = model(2208f, 1840f, s)
    for (i in m.friends.indices) { val (c, _) = m.babySpot(i) ?: continue; m.t += 4f; m.tap(c) }
    assertEquals(BABIES.sortedBy { b -> ANIMALS_BOARD.indexOf(b.parent) }.map { it.clip }, s.clips.map { it.first })
    assertTrue("a baby tap isn't the parent's sound", s.taps.isEmpty())
    for (i in m.friends.indices) if (m.friends[i].baby != null) assertTrue(m.friends[i].baby!!.talkUntil > 0f)
    // the parents still say exactly what they said before (dog, cat and the pig's oink untouched)
    s.clear()
    for (k in listOf(Critter.DOG, Critter.CAT, Critter.PIG)) { val i = ANIMALS_BOARD.indexOf(k); m.t += 4f; m.tap(m.rects()[i].center) }
    assertEquals(listOf(Critter.DOG to 0, Critter.CAT to 0, Critter.PIG to 0), s.taps); assertTrue(s.clips.isEmpty())
  }

  @Test fun withoutThePrivateSoundsABabySqueaksAndRapidTapsDontPileUp() {
    val s = FakeSink(); val m = model(1233f, 2391f, s)
    val (c, _) = m.babySpot(0)!!
    m.tap(c); assertEquals(1, s.plays.size); assertTrue(s.clips.isEmpty())
    m.t += 0.1f; m.tap(c); assertEquals("a second tap 0.1 s later doesn't stack", 1, s.plays.size)
    m.tap(Offset(Float.NaN, 3f)); m.tap(Offset(-100f, -100f)); assertEquals(1, s.plays.size)
    val noBaby = model(1233f, 2391f, s).apply { w = 0f; h = 0f }; assertEquals(-1, noBaby.babyAt(Offset(10f, 10f)))
  }

  @Test fun theAppLoadsEveryBabyCallTheBuildHas() {
    val c = ApplicationProvider.getApplicationContext<Context>()
    val inTree = File("../sounds/res/raw").listFiles { f -> f.name.startsWith("baby_") }?.size ?: 0
    assertEquals(if (inTree > 0) 7 else 0, AnimalSounds.babiesAvailable(c))
  }
}
