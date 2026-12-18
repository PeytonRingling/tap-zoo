package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class ZooTest {
  private val sink = FakeSink()
  private val finds = mutableListOf<String>()
  private var saved = emptyList<Int>()
  private fun game() = ZooModel(sink, Random(17), saved, { saved = it }, { finds += it }).apply {
    w = 411f; h = 797f
  }
  private fun ZooModel.touch(p: Offset) { tick(.21f); tap(p) }

  @Test fun starsUnlockWithoutSpendingAndTheGardenPersists() {
    val m = game()
    assertEquals(2, m.unlocked)
    m.stars = 8
    assertEquals(6, m.unlocked)
    for (i in 0..2) repeat(3) { m.touch(m.slot(i)) }
    val again = game().apply { stars = 8 }
    assertEquals(m.friend, again.friend)
    assertEquals(m.decoration(0), again.decoration(0))
    assertEquals(m.decoration(2), again.decoration(2))
    assertEquals(8, m.stars)
    assertEquals(3, sink.taps.size)
  }

  @Test fun brushThenBuildAndReplay() {
    val m = game()
    m.touch(m.tab(1))
    repeat(6) { m.tick(.18f); m.tap(m.slot(0), true) }
    assertTrue(m.assembly)
    m.tap(m.slot(1), true)
    assertEquals(0, m.built)
    for (i in 0..2) m.touch(m.slot(i))
    assertTrue(m.finished)
    assertEquals(listOf("zoo.DIG"), finds)
    m.tick(2.2f)
    assertFalse(m.assembly)
    assertEquals(0, m.built)
  }

  @Test fun careIsAlwaysSolvableAndASecondTryHelps() {
    val original = PlayOptions.adaptive
    try {
      PlayOptions.adaptive = true
      val m = game()
      m.touch(m.tab(2))
      assertEquals(2, m.count)
      repeat(4) {
        assertTrue(m.target in 0 until m.count)
        m.touch(m.slot(m.target))
        assertTrue(m.finished)
        m.tick(2.3f)
      }
      assertEquals(3, m.count)
      repeat(2) { m.touch(m.slot((m.target+1)%m.count)) }
      assertTrue(m.finished)
    } finally { PlayOptions.adaptive = original }
  }

  @Test fun storiesAnswerAndAdvanceOnlyOnObjectTaps() {
    val m = game()
    m.touch(m.tab(3))
    m.touch(Offset(90f,300f))
    assertEquals(1,sink.animals.size)
    repeat(6) {
      assertEquals(it,m.page)
      m.touch(Offset(300f,300f))
      m.tick(2.3f)
    }
    assertEquals(0,m.page)
    assertEquals(listOf("zoo.TALE0","zoo.TALE1"),finds)
  }
}
