package com.peyton.toddlergame

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** v14 iris between screens: covers, swaps once, opens, then gets out of the way; odd time values can only mean "done". */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class TransitionTest {
  @get:Rule val rule = createComposeRule()
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c) }

  @Test fun timingCoversThenOpens() {
    assertEquals(true to 0f, IrisTiming.frame(0f))
    val (cov, k) = IrisTiming.frame(IrisTiming.COVER * 0.5f); assertTrue(cov); assertEquals(0.5f, k, 0.01f)
    assertEquals(false to 0f, IrisTiming.frame(IrisTiming.COVER))
    assertEquals(false to 1f, IrisTiming.frame(IrisTiming.TOTAL))
    assertEquals(false to 1f, IrisTiming.frame(99f))
    assertEquals("bad time = finished, never stuck covering", false to 1f, IrisTiming.frame(Float.NaN))
    assertEquals(true to 0f, IrisTiming.frame(-1f))
    var last = -1f; var t = 0f; while (t < IrisTiming.COVER) { val k2 = IrisTiming.frame(t).second; assertTrue(k2 >= last); last = k2; t += 0.01f }
  }

  @Test fun coverColourIsTheNextScreens() {
    assertEquals(MODE_BG.getValue(Mode.PIANO).first, IrisTiming.coverColor(Mode.PIANO))
    assertEquals(Color(0xFFB9E2FF), IrisTiming.coverColor(null))
    for (m in Mode.entries) assertNotNull("$m has house colours", MODE_BG[m])
  }

  @Test fun appSwapsUnderTheIris() {
    Prefs.homeMap = false
    rule.mainClock.autoAdvance = false
    rule.setContent { Box(Modifier.fillMaxSize()) { App(null, onExit = {}) } }
    rule.mainClock.advanceTimeBy(500)
    rule.onNodeWithTag("book_button").performClick(); rule.mainClock.advanceTimeBy(100)
    rule.onNodeWithTag("book_button").assertExists()   // still covering: the menu is underneath
    rule.mainClock.advanceTimeBy(400)
    rule.onNodeWithTag("book_button").assertDoesNotExist()
    rule.mainClock.advanceTimeBy(600)
    rule.onNodeWithTag("book_button").assertDoesNotExist()
  }
}
