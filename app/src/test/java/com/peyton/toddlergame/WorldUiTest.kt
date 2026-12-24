package com.peyton.toddlergame

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** v14 play world on screen: real taps walk in and open a game with a sound; the parent switch flips home between world and tiles. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class WorldUiTest {
  @get:Rule val rule = createComposeRule()
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c) }

  private fun tapAt(p: androidx.compose.ui.geometry.Offset) { rule.onRoot().performTouchInput { down(p); up() }; rule.mainClock.advanceTimeBy(100) }

  @Test fun freshInstallHomeIsTheWorld() { assertTrue(Prefs.homeMap) }

  @Test fun tapPlaceThenCardOpensTheGame() {
    rule.mainClock.autoAdvance = false
    val m = WorldModel(); val sink = FakeSink(); var opened: Mode? = null; var focus: Area? = null
    rule.setContent { var f by remember { mutableStateOf<Area?>(null) }
      Box(Modifier.fillMaxSize()) { WorldScreenFor(m, Mode.TILES.toSet(), f, onFocus = { f = it; focus = it }, onPick = { opened = it }, sink = sink) } }
    rule.mainClock.advanceTimeBy(300)
    tapAt(m.areaRects[m.areas.indexOf(Area.FARM)].center)
    assertEquals(Area.FARM, focus); assertTrue("the farm moos", sink.animals.any { it.first == Critter.COW })
    rule.mainClock.advanceTimeBy(800)
    val (mode, r) = m.cards.first { it.first == Mode.WASH }
    tapAt(r.center); assertNull("opens after a short pop, not instantly", opened)
    rule.mainClock.advanceTimeBy(600)
    assertEquals(mode, opened)
    assertEquals(Area.FARM, focus)
  }

  @Test fun backButtonAndEmptyGroundNeverFail() {
    rule.mainClock.autoAdvance = false
    val m = WorldModel(); val sink = FakeSink(); var opened: Mode? = null
    rule.setContent { var f by remember { mutableStateOf<Area?>(null) }
      Box(Modifier.fillMaxSize()) { WorldScreenFor(m, Mode.TILES.toSet(), f, onFocus = { f = it }, onPick = { opened = it }, sink = sink) } }
    rule.mainClock.advanceTimeBy(300)
    tapAt(androidx.compose.ui.geometry.Offset(m.w * 0.5f, 4f))   // sky: a soft bell, nothing else
    assertEquals(1, sink.plays.size); assertNull(opened); assertNull(m.focus)
    tapAt(m.areaRects[m.areas.indexOf(Area.POND)].center); rule.mainClock.advanceTimeBy(600)
    tapAt(m.back.center); rule.mainClock.advanceTimeBy(600)
    assertNull(m.focus); assertNull(opened)
  }

  @Test fun parentSwitchesHomeToTilesAndBack() {
    SettingsPage.now = SettingsPage.PLAY
    rule.mainClock.autoAdvance = false
    rule.setContent { Box(Modifier.fillMaxSize()) { App("SETTINGS", onExit = {}) } }
    rule.mainClock.advanceTimeBy(1000)
    rule.onNodeWithTag("home_tiles").performSemanticsAction(SemanticsActions.OnClick); rule.mainClock.advanceTimeBy(100)
    assertFalse(Prefs.homeMap)
    rule.onNodeWithTag("home_map").performSemanticsAction(SemanticsActions.OnClick); rule.mainClock.advanceTimeBy(100)
    assertTrue(Prefs.homeMap)
  }
}
