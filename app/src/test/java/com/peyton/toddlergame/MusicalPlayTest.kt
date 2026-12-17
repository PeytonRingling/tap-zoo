package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class MusicalPlayTest {
  @Test fun echoKeepsOnlySixNotesAndNeverLoops() {
    val phrase = Rhythm()
    repeat(8) { phrase.add(it, it * 0.2f) }
    phrase.start(2f)
    assertEquals(6, phrase.size)
    assertEquals((2..7).toList(), (0..5).map { phrase.next(2f + it * 0.25f) })
    assertNull(phrase.next(4f))
    assertEquals(-1, phrase.playing)
    phrase.add(0, 5f)
    assertEquals(1, phrase.size)
  }

  @Test fun replayUsesTheOriginalSoundsWithoutExtraHaptics() {
    val sink = FakeSink()
    val m = DrumModel(sink).apply { w = 1000f; h = 800f }
    assertSame(m.bars(), m.bars())
    m.hit(1, m.bars()[0].center, true)
    m.t = 0.45f
    m.hit(1, m.drums()[0].first, true)
    val live = sink.plays.map { it.data }
    sink.clear()
    m.hit(2, m.echoPad().center, true)
    m.step(0f)
    m.t = 0.65f; m.step(0f)
    assertEquals(1, sink.plays.size)
    m.t = 0.95f; m.step(0f)
    assertEquals(live, sink.plays.map { it.data })
    assertTrue(sink.haptics.isEmpty())
    val before = m.drums()
    m.h = 1600f
    assertNotSame(before, m.drums())
    assertTrue(m.bars().none { it.overlaps(m.echoPad()) })
  }

  @Test fun liveNotesCancelAnEchoImmediately() {
    val rhythm = Rhythm()
    rhythm.add(0, 0f); rhythm.add(1, 0.4f)
    rhythm.start(1f)
    assertEquals(0, rhythm.next(1f))
    rhythm.add(4, 1.1f)
    assertNull(rhythm.next(2f))
    assertEquals(1, rhythm.size)
  }

  @Test fun rainbowIsReachableEvenWhenTheBubbleIsAtAnEdge() {
    for ((w, h) in listOf(411f to 797f, 841f to 701f, 797f to 411f)) {
      val r = BubbleRainbow()
      for (p in listOf(Offset.Zero, Offset(w, h))) {
        r.reveal(p, w, h, 0f)
        for (i in 0..2) {
          val c = r.point(i)
          assertTrue(c.x in 0f..w && c.y in 0f..h)
          assertEquals(i * 2, r.touch(c, 1f))
          assertEquals(-1, r.touch(c, 1f))
        }
        assertTrue(r.complete)
        r.reveal(p, w, h, 3f)
        assertFalse(r.complete)
        assertEquals(-1, r.touch(r.point(0), 11f))
      }
    }
  }

  @Test fun giantBubbleGivesThreeDifferentMusicalStars() {
    val s = FakeSink()
    val m = BubbleModel(s, Random(2)).apply { w = 1000f; h = 800f }
    m.bubs += Bub(500f, 400f, 150f, RAINBOW[0], 0f, false, 0f, big = true)
    m.tap(Offset(500f, 400f))
    s.clear()
    for (i in 0..2) m.tap(m.rainbow.point(i))
    assertEquals(listOf(1, 3, 5).map { Sfx.xylo[it] }, s.plays.map { it.data })
    assertTrue(m.rainbow.complete)
  }
}
