package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The soundboard: every animal once, and a tap makes it hop, glow and "talk" for as long as its clip plays. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnimalsModelTest {
  private val W = 2208f; private val H = 1840f

  @Test fun theAnimalsScreenHasEveryAnimalOnce() {
    val m = AnimalsModel(); m.w = W; m.h = H
    assertEquals(Critter.entries.toSet(), m.friends.map { it.k }.toSet()); assertEquals(18, m.friends.size); assertEquals(18, m.rects().size)
  }

  @Test fun tappingATileMakesItHopGlowAndTalkForTheLengthOfItsClip() {
    val m = AnimalsModel(); m.w = W; m.h = H; m.t = 5f
    for ((i, r) in m.rects().withIndex()) { m.t += 1f; m.tap(r.center); val f = m.friends[i]
      assertEquals("$i talks for its clip", m.t + AnimalSounds.talkSecs(f.k), f.talkUntil, 0.001f); assertEquals(m.t, f.hit, 0.001f) }
    val f0 = m.friends.last(); val until = f0.talkUntil; m.t += 0.1f; m.tap(m.rects().last().center); assertEquals("a repeat tap inside 0.25 s doesn't restart the talk", until, f0.talkUntil, 0.001f)
    m.tap(Offset(-5f, -5f)); m.tap(Offset(W + 5, H + 5))   // misses are harmless
  }
}
