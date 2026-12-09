package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** v13.9 Where's the cow?: a voice asks for one animal; right = gentle cheer + its sound, then a new round; wrong = that animal's
 *  sound + name and a soft re-ask. No score, no fail state; quiet = a few soft re-asks with a hint glow, then silence. */
class WhereTest {
  private val all = (AnimalSounds.PROMPTS.values + AnimalSounds.YAY).toSet()
  private fun model(clips: Boolean = true, seed: Int = 7, w: Float = 2208f, h: Float = 1840f): Pair<WhereModel, FakeSink> {
    val s = FakeSink(); if (clips) s.clipsAvailable += all
    return WhereModel(s, Random(seed)).apply { resize(w, h) } to s
  }
  private fun WhereModel.run(secs: Float) { var k = 0f; while (k < secs) { step(0.05f); k += 0.05f } }
  private fun WhereModel.tapOn(k: Critter) = touch(rects[choices.indexOf(k)].center)
  private fun WhereModel.wrong() = choices.first { it != target }

  @Test fun asksWithTheJessicaPromptForAnAnimalOnScreen() {
    val (m, s) = model()
    assertEquals(WhereModel.EASY, m.choices.size); assertTrue(m.target in m.choices); assertEquals(m.choices.toSet().size, m.choices.size)
    assertTrue("not before it settles", s.clips.isEmpty()); m.run(WhereModel.FIRST_ASK + 0.1f)
    assertEquals(listOf("where_${m.target.name.lowercase()}" to 1f), s.clips)
    assertTrue("prompt only, no animal yet", s.animals.isEmpty())
  }

  @Test fun rightTapCheersGentlyThenSaysTheAnimalThenANewRound() {
    val (m, s) = model(); m.run(1f); val k = m.target; s.clear()
    m.tapOn(k)
    assertEquals(listOf(AnimalSounds.YAY to 1f), s.clips)
    assertTrue("a soft chime", s.plays.single().gain <= WhereModel.CHIME_GAIN)
    assertEquals("its own sound + name after the cheer", listOf(k to (WhereModel.YAY_SECS * 1000).toLong()), s.animals)
    assertNotNull(m.foundAt)
    m.touch(m.rects[0].center); m.touch(m.rects[1].center)
    assertEquals("celebration isn't interrupted", 1, s.animals.size)
    val r0 = m.round; m.run(WhereModel.YAY_SECS + AnimalSounds.talkSecs(k) + WhereModel.NEXT_ROUND_GAP + 0.1f)
    assertEquals(r0 + 1, m.round); assertNull(m.foundAt); assertNotEquals("never the same animal twice in a row", k, m.target)
    m.run(WhereModel.NEXT_ASK + 0.1f); assertEquals("where_${m.target.name.lowercase()}", s.clips.last().first)
  }

  @Test fun wrongTapSaysThatAnimalAndReasksSoftly() {
    val (m, s) = model(); m.run(1.5f); s.clear()
    val other = m.wrong(); m.tapOn(other)
    assertEquals(listOf(other to 0L), s.animals); assertTrue("no cheer", s.clips.isEmpty())
    m.tapOn(other); assertEquals("one voice while it's talking", 1, s.animals.size)
    m.run(AnimalSounds.talkSecs(other) + WhereModel.REASK_GAP + 0.1f)
    assertEquals("asked again, softly", listOf("where_${m.target.name.lowercase()}" to WhereModel.SOFT), s.clips)
    assertNull("no fail state: still looking", m.foundAt)
    repeat(5) { m.run(3f); m.tapOn(m.wrong()) }
    assertNull(m.foundAt); m.tapOn(m.target); assertNotNull("found after many wrong tries", m.foundAt)
  }

  @Test fun quietStretchBringsAFewSoftReasksWithAHintThenSilence() {
    val (m, s) = model(); m.run(1f); s.clear()
    m.run(WhereModel.IDLE_SECS + 0.2f)
    assertEquals(1, s.clips.size); assertEquals(WhereModel.SOFT, s.clips[0].second, 0f); assertNotNull("the answer glows", m.hintAt)
    m.run(60f); assertEquals("at most ${WhereModel.MAX_IDLE_ASKS} in a row", WhereModel.MAX_IDLE_ASKS, s.clips.size)
    m.touch(m.bubble.center); assertEquals("the bubble asks again", WhereModel.MAX_IDLE_ASKS + 1, s.clips.size)
    m.touch(m.bubble.center); assertEquals("not while she is still asking", WhereModel.MAX_IDLE_ASKS + 1, s.clips.size)
  }

  @Test fun everyAnimalIsAskedForBeforeAnyRepeats() {
    val (m, _) = model(seed = 11); val seen = ArrayList<Critter>()
    repeat(Critter.entries.size * 2) { seen += m.target; m.run(1f); m.tapOn(m.target); m.run(5f) }
    assertEquals(Critter.entries.toSet(), seen.take(Critter.entries.size).toSet())
    assertEquals(Critter.entries.toSet(), seen.drop(Critter.entries.size).toSet())
    assertTrue(seen.zipWithNext().none { (a, b) -> a == b })
  }

  @Test fun threeAnimalsFirstThenFourAllBigAndOnScreen() {
    for ((w, h) in listOf(2208f to 1840f, 1080f to 2092f, 2092f to 1080f)) {
      val (m, _) = model(w = w, h = h); val dp = 2.625f
      repeat(6) { round ->
        assertEquals(if (round < WhereModel.EASY_ROUNDS) 3 else 4, m.choices.size)
        for (r in m.rects) { assertTrue("big target ${r.width / dp}dp on ${w}x$h", r.width / dp >= 150f); assertTrue(r.left >= 0 && r.right <= w && r.top >= 0 && r.bottom <= h) }
        assertTrue("cards don't overlap", m.rects.indices.all { i -> m.rects.indices.none { j -> j != i && m.rects[i].overlaps(m.rects[j]) } })
        assertFalse("bubble clear of the cards", m.rects.any { it.overlaps(m.bubble) })
        m.run(1f); m.tapOn(m.target); m.run(5f)
      }
    }
  }

  @Test fun withoutThePrivateClipsItSaysTheAnimalInstead() {
    val (m, s) = model(clips = false); m.run(1f)
    assertEquals(listOf(m.target to 0L), s.animals); assertTrue(s.clips.isEmpty())
    val k = m.target; s.clear(); m.tapOn(k)
    assertEquals("cheer missing: chime then its sound soon after", 1, s.animals.size); assertTrue(s.animals[0].second in 1L..500L)
  }

  @Test fun badInputsAreSafe() {
    val s = FakeSink(); val m = WhereModel(s, Random(1))
    m.step(1f); m.touch(Offset(5f, 5f)); assertTrue("nothing before it has a size", s.animals.isEmpty() && s.clips.isEmpty())
    m.resize(0f, 0f); m.resize(Float.NaN, 100f); assertTrue(m.choices.isEmpty())
    m.resize(1000f, 800f); m.step(Float.NaN); m.step(-3f); assertEquals("a long or bad frame counts as at most 0.1 s", 0.1f, m.t, 0.001f)
    m.touch(Offset(Float.NaN, 1f)); m.touch(Offset(-50f, -50f)); assertNull(m.foundAt)
    val before = m.choices; m.resize(800f, 1000f); assertEquals("rotating keeps the round", before, m.choices)
  }
}
