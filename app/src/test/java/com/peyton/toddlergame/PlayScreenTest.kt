package com.peyton.toddlergame

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-port-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayScreenTest {
  @get:Rule val rule = createComposeRule()
  @Before fun reset() {
    Prefs.init(ApplicationProvider.getApplicationContext<Context>())
    Prefs.sp!!.edit().clear().commit()
    PlayOptions.load()
    rule.mainClock.autoAdvance = false
  }
  @After fun clear() {
    Prefs.sp!!.edit().clear().commit()
    PlayOptions.load()
    Finds.award = null
  }

  @Test fun pinDoesNotStoreDigitsAndCanBeRemoved() {
    kotlinx.coroutines.runBlocking {
      PlayOptions.setCode("0426")
      assertTrue(PlayOptions.hasPin)
      assertNotEquals("0426", Prefs.sp!!.getString("parentCode", null))
      assertTrue(PlayOptions.matches("0426"))
      assertFalse(PlayOptions.matches("0427"))
      PlayOptions.setCode(null)
      assertFalse(PlayOptions.hasPin)
    }
  }

  @Test fun challengesAreOptInAndReversible() {
    assertFalse(PlayOptions.adaptive)
    rule.setContent { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) { ParentOptions(Mode.TILES.toSet()) } }
    rule.mainClock.advanceTimeBy(400)
    rule.onNodeWithText("Adaptive play off").performClick(); rule.waitForIdle()
    rule.mainClock.advanceTimeBy(200)
    assertTrue(Prefs.sp!!.getBoolean("adaptive", false))
    assertEquals(2, WhereModel(FakeSink()).count())
    rule.onNodeWithText("Adaptive play on").performClick(); rule.waitForIdle()
    rule.mainClock.advanceTimeBy(200)
    assertEquals(WhereModel.EASY, WhereModel(FakeSink()).count())
    assertFalse(PlayOptions.adaptive)
  }

  @Test fun guidedScreensRenderAndAcceptTouches() {
    PlayOptions.adaptive = true
    PlayOptions.calm = true
    val book = BookModel(5, 0)
    var index by mutableIntStateOf(0)
    rule.setContent {
      Box(Modifier.fillMaxSize()) {
        when (index) {
          0 -> WhereScreen()
          1 -> PianoScreen()
          2 -> BlocksScreen()
          3 -> FeedScreen()
          4 -> BalloonsScreen()
          5 -> FamilyScreen()
          6 -> SceneOrBook(book)
        }
      }
    }
    for (i in 0..6) {
      rule.runOnIdle { index = i }
      rule.mainClock.advanceTimeBy(500)
      if (i == 6) { rule.onNodeWithText("Play scene").performClick(); rule.mainClock.advanceTimeBy(200) }
      rule.onRoot().performTouchInput { click(center) }
      rule.mainClock.advanceTimeBy(500)
    }
    rule.onNodeWithText("Undo").assertExists()
  }
}
