package com.peyton.toddlergame

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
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

/** Favorites-first menu: most played first, stable tie-break on the default order, kept on the device, never reshuffling under a finger,
 *  switchable and resettable by a parent, and bad data can only mean "default order". */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class FavoritesTest {
  @get:Rule val rule = createComposeRule()
  private val c = ApplicationProvider.getApplicationContext<Context>()
  private val default = listOf(Mode.BALLOONS, Mode.ANIMALS, Mode.BUBBLES, Mode.PAINT, Mode.AQUARIUM, Mode.DRUMS, Mode.PEEKABOO, Mode.FIREWORKS, Mode.FEED, Mode.WASH, Mode.POND) + V13_5_NEW + V13_9_NEW + Mode.TRAIN + Mode.ZOO + V14_7_NEW + V14_8_NEW + V14_9_NEW + V15_NEW + V16_NEW
  private fun rawPrefs() = c.getSharedPreferences("toddler", Context.MODE_PRIVATE)

  @Before fun fresh() { rawPrefs().edit().clear().commit(); Prefs.init(c) }

  @Test fun freshInstallShowsBalloonsAnimalsBubblesPaintFirst() {
    assertEquals(default, Mode.TILES)
    assertEquals(default, Favorites.order(Mode.TILES, Prefs.playCounts, Prefs.favoritesFirst))
    assertEquals(listOf(Mode.BALLOONS, Mode.ANIMALS, Mode.BUBBLES, Mode.PAINT), MenuOrder().order.take(4))
  }

  @Test fun mostPlayedFirst() {
    val counts = mapOf(Mode.WASH to 9, Mode.POND to 4, Mode.BALLOONS to 2)
    assertEquals(listOf(Mode.WASH, Mode.POND, Mode.BALLOONS), Favorites.order(Mode.TILES, counts).take(3))
    assertEquals("the rest stay in default order", default.filter { it !in setOf(Mode.WASH, Mode.POND, Mode.BALLOONS) }, Favorites.order(Mode.TILES, counts).drop(3))
    assertEquals(Mode.TILES.toSet(), Favorites.order(Mode.TILES, counts).toSet())
  }

  @Test fun tiesKeepTheDefaultOrder() {
    val counts = mapOf(Mode.PEEKABOO to 3, Mode.DRUMS to 3, Mode.POND to 3, Mode.PAINT to 1, Mode.BUBBLES to 1)
    assertEquals(listOf(Mode.DRUMS, Mode.PEEKABOO, Mode.POND, Mode.BUBBLES, Mode.PAINT), Favorites.order(Mode.TILES, counts).take(5))
    assertEquals("same input, same output", Favorites.order(Mode.TILES, counts), Favorites.order(Mode.TILES, counts))
    // a never-played mode never jumps ahead of a played one, and a played one never falls behind an unplayed one
    val one = Favorites.order(Mode.TILES, mapOf(Mode.POND to 1)); assertEquals(Mode.POND, one.first()); assertEquals(default.filter { it != Mode.POND }, one.drop(1))
  }

  @Test fun countsPersistAcrossRestarts() {
    repeat(3) { Prefs.recordPlay(Mode.ANIMALS) }; Prefs.recordPlay(Mode.WASH)
    assertEquals(mapOf(Mode.ANIMALS to 3, Mode.WASH to 1), Prefs.playCounts)
    Prefs.init(c)   // what a restart does: read the same stored file again
    assertEquals(mapOf(Mode.ANIMALS to 3, Mode.WASH to 1), Prefs.playCounts)
    assertEquals("ANIMALS=3,WASH=1".split(',').toSet(), rawPrefs().getString("plays", "")!!.split(',').toSet())
    assertEquals(listOf(Mode.ANIMALS, Mode.WASH, Mode.BALLOONS), MenuOrder().order.take(3))
  }

  @Test fun toggleOffKeepsTheDefaultOrderEvenWithCounts() {
    repeat(5) { Prefs.recordPlay(Mode.POND) }
    assertTrue("on by default", Prefs.favoritesFirst); assertEquals(Mode.POND, MenuOrder().order.first())
    Prefs.favoritesFirst = false; Prefs.init(c)
    assertFalse(Prefs.favoritesFirst); assertEquals(default, MenuOrder().order)
    assertEquals("counts are still counted while it's off", 5, Prefs.playCounts[Mode.POND])
    Prefs.favoritesFirst = true; assertEquals(Mode.POND, MenuOrder().order.first())
  }

  @Test fun resetClearsTheCounts() {
    repeat(4) { Prefs.recordPlay(Mode.FEED) }; Prefs.resetFavorites()
    assertTrue(Prefs.playCounts.isEmpty()); assertEquals(default, MenuOrder().order); assertFalse(rawPrefs().contains("plays"))
  }

  @Test fun missingOrCorruptDataFallsBackToTheDefaultOrder() {
    assertEquals(default, MenuOrder().order)   // missing
    for (junk in listOf("", "   ", "garbage", "=", ",,,", "BALLOONS", "BALLOONS=", "BALLOONS=abc", "BALLOONS=-4", "BALLOONS=0", "NOPE=9", "VEHICLES=50", 
      "\u0000\u0001", "BALLOONS=1=2=3", "9=BALLOONS", "BALLOONS=99999999999999999999")) {
      rawPrefs().edit().putString("plays", junk).commit()
      assertEquals("junk <$junk> reads as no favorites", default, MenuOrder().order)
    }
    rawPrefs().edit().putInt("plays", 5).commit()   // the wrong type under the key
    assertTrue(Prefs.playCounts.isEmpty()); assertEquals(default, MenuOrder().order)
    rawPrefs().edit().remove("plays").putString("favfirst", "yes").commit()   // wrong type for the switch: default on
    assertTrue(Prefs.favoritesFirst)
    // good entries survive next to bad ones
    rawPrefs().edit().remove("favfirst").putString("plays", "junk,WASH=3,NOPE=2,VEHICLES=4,POND=x,PAINT=2").commit()
    assertEquals(mapOf(Mode.WASH to 3, Mode.PAINT to 2), Prefs.playCounts)
    assertEquals(listOf(Mode.WASH, Mode.PAINT), MenuOrder().order.take(2))
  }

  @Test fun formatParseRoundTripAndClamp() {
    val m = mapOf(Mode.BALLOONS to 12, Mode.POND to 1)
    assertEquals(m, Favorites.parse(Favorites.format(m)))
    assertEquals("an absurd count is clamped, not overflowed", Favorites.MAX_COUNT, Favorites.bump(mapOf(Mode.WASH to Favorites.MAX_COUNT), Mode.WASH)[Mode.WASH])
    assertEquals("v13.9: Bedtime is a tile, so it's counted", mapOf(Mode.BEDTIME to 1), Favorites.bump(emptyMap(), Mode.BEDTIME))
    assertEquals("zero counts aren't saved", "POND=1", Favorites.format(mapOf(Mode.BALLOONS to 0, Mode.POND to 1)))
  }

  @Test fun tilesNeverReshuffleWhileTheMenuIsOnScreen() {
    val menu = MenuOrder(); val shown = menu.order
    repeat(7) { Prefs.recordPlay(Mode.POND) }   // playing doesn't reorder the menu that's up...
    assertEquals(shown, menu.order)
    Prefs.favoritesFirst = false; assertEquals("...nor does flipping the switch", shown, menu.order)
    Prefs.favoritesFirst = true; menu.refresh()  // ...only coming back to the menu does
    assertEquals(Mode.POND, menu.order.first())
    Prefs.resetFavorites(); assertEquals("still the same until the next entry", Mode.POND, menu.order.first()); menu.refresh(); assertEquals(default, menu.order)
  }

  @Test fun parentSettingsHasTheSwitchAndTheResetButton() {
    repeat(3) { Prefs.recordPlay(Mode.WASH) }; Prefs.homeMap = false; SettingsPage.now = SettingsPage.PLAY
    rule.mainClock.autoAdvance = false
    rule.setContent { Box(Modifier.fillMaxSize()) { App("SETTINGS", onExit = {}) } }
    rule.mainClock.advanceTimeBy(1500)
    rule.onNodeWithTag("favorites_toggle").scrollIntoView(rule); rule.mainClock.advanceTimeBy(300)
    assertTrue(Prefs.favoritesFirst)
    rule.onNodeWithTag("favorites_toggle").performClick(); rule.mainClock.advanceTimeBy(100)
    assertFalse("switch turns it off", Prefs.favoritesFirst)
    rule.onNodeWithTag("favorites_toggle").performClick(); rule.mainClock.advanceTimeBy(100)
    assertTrue(Prefs.favoritesFirst)
    rule.onNodeWithTag("favorites_reset").scrollIntoView(rule); rule.mainClock.advanceTimeBy(300)
    assertEquals(3, Prefs.playCounts[Mode.WASH])
    rule.onNodeWithTag("favorites_reset").performClick(); rule.mainClock.advanceTimeBy(100)
    assertTrue("reset clears the counts", Prefs.playCounts.isEmpty())
  }
}
