package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test

class PlayOptionsTest {
  @Test fun adaptiveGuideAdjustsBothWaysAndStaysBounded() {
    val g = Guide()
    assertEquals(0, g.level)
    repeat(10) { g.hit(true) }
    assertEquals(4, g.level)
    g.hit(false); g.hit(true)
    assertEquals(4, g.level)
    repeat(10) { g.hit(false) }
    assertEquals(0, g.level)
  }
  @Test fun discoveriesCannotBypassDailyCapOrDiscardProgress() {
    val b = StarBank(0, 30f, 11L, 0)
    repeat(StarBank.DAILY_CAP) { assertTrue(b.discovery(11)) }
    assertFalse(b.discovery(11))
    assertEquals(30f, b.secs, 0.001f)
    assertTrue(b.discovery(12))
    assertEquals(1, b.today)
  }
  @Test fun holdRequiresFingerInside() {
    assertTrue(insideHold(Offset(23f, 19f), 54, 54))
    assertFalse(insideHold(Offset(-1f, 19f), 54, 54))
    assertFalse(insideHold(Offset(54f, 19f), 54, 54))
  }
}
