package com.peyton.toddlergame

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val FOLDED = "w411dp-h797dp-port-xxhdpi"

/** v14 review renders, folded and unfolded. REVIEW_V14=<dir> writes <dir>/<name>.png; skipped when unset. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class V14ShotsTest {
  @get:Rule val rule = createComposeRule()
  private val dir = System.getenv("REVIEW_V14")

  private fun appShot(name: String, start: String?) {
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    Prefs.init(androidx.test.core.app.ApplicationProvider.getApplicationContext()); Prefs.enabled = Mode.TILES.toSet()
    rule.setContent { Box(Modifier.fillMaxSize()) { App(start, onExit = {}) } }
    rule.mainClock.advanceTimeBy(1500)
    rule.onRoot().captureRoboImage("$dir/$name.png")
  }
  @Test fun menuUnfolded() = appShot("A0a_before_tile_menu_unfolded", "MENU")
  @Config(qualifiers = FOLDED) @Test fun menuFolded() = appShot("A0b_before_tile_menu_folded", "MENU")
  @Test fun worldUnfolded() = appShot("A1a_after_world_map_unfolded", "WORLD")
  @Config(qualifiers = FOLDED) @Test fun worldFolded() = appShot("A1b_after_world_map_folded", "WORLD")
  @Config(qualifiers = "w851dp-h393dp-land-xxhdpi") @Test fun worldPhoneLand() = appShot("A1c_after_world_map_phone_landscape", "WORLD")

  private fun areaShot(name: String, a: Area) {
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    val m = WorldModel()
    rule.setContent { var f by remember { mutableStateOf<Area?>(a) }
      Box(Modifier.fillMaxSize()) { WorldScreenFor(m, Mode.TILES.toSet(), f, onFocus = { f = it }, onPick = {}, sink = FakeSink()) } }
    rule.mainClock.advanceTimeBy(1500)
    rule.onRoot().captureRoboImage("$dir/$name.png")
  }
  @Test fun farmUnfolded() = areaShot("A2a_after_inside_farm_unfolded", Area.FARM)
  @Config(qualifiers = FOLDED) @Test fun farmFolded() = areaShot("A2b_after_inside_farm_folded", Area.FARM)
  @Test fun homeUnfolded() = areaShot("A2c_after_inside_home_unfolded", Area.HOME)
  @Config(qualifiers = FOLDED) @Test fun pondFolded() = areaShot("A2d_after_inside_pond_folded", Area.POND)

  @Test fun settingsUnfolded() {
    SettingsPage.now = SettingsPage.PLAY
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    rule.setContent { Box(Modifier.fillMaxSize()) { App("SETTINGS", onExit = {}) } }
    rule.mainClock.advanceTimeBy(1000)
    rule.onRoot().captureRoboImage("$dir/A3a_parent_settings_home_screen_choice_unfolded.png")
  }

  // ---- B: stars and sticker book
  private fun bookShot(name: String, stars: Int, seen: Int, page: Int = -1, tap: Int = -1) {
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    val m = BookModel(stars, seen)
    rule.setContent { Box(Modifier.fillMaxSize()) { BookScreenFor(m, FakeSink()) } }
    rule.mainClock.advanceTimeBy(600)
    if (page >= 0) rule.runOnIdle { while (m.page < page) m.tap(m.next.center); while (m.page > page) m.tap(m.prev.center) }
    rule.mainClock.advanceTimeBy(600)
    if (tap >= 0) { rule.runOnIdle { m.tap(m.onPage()[tap].second.center) }; rule.mainClock.advanceTimeBy(250) }
    rule.onRoot().captureRoboImage("$dir/$name.png")
  }
  @Test fun bookUnfolded() = bookShot("B1a_sticker_book_4_stars_new_ones_glow_unfolded", 4, 0, tap = 0)
  @Config(qualifiers = FOLDED) @Test fun bookFolded() = bookShot("B1b_sticker_book_4_stars_new_ones_glow_folded", 4, 0)
  @Test fun bookLaterUnfolded() = bookShot("B1c_sticker_book_page2_after_more_play_unfolded", 22, 7, page = 1, tap = 2)
  @Config(qualifiers = FOLDED) @Test fun bookFullFolded() = bookShot("B1d_sticker_book_full_last_page_folded", 200, 24, page = 3)
  @Config(qualifiers = "w851dp-h393dp-land-xxhdpi") @Test fun bookPhoneLand() = bookShot("B1e_sticker_book_phone_landscape", 9, 9)

  private fun toastShot(name: String, ms: Long) {
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    var earned by mutableStateOf(0)
    rule.setContent { Box(Modifier.fillMaxSize()) { DrumsScreen(); StarToast(earned, 6) } }
    rule.mainClock.advanceTimeBy(500)
    rule.runOnIdle { earned = 1 }
    rule.mainClock.advanceTimeBy(ms)
    rule.onRoot().captureRoboImage("$dir/$name.png")
  }
  @Test fun toastPopUnfolded() = toastShot("B2a_star_earned_pops_up_unfolded", 400)
  @Test fun toastFlyUnfolded() = toastShot("B2b_star_flies_into_jar_unfolded", 1150)
  @Config(qualifiers = FOLDED) @Test fun toastFlyFolded() = toastShot("B2c_star_flies_into_jar_folded", 1150)
  @Config(qualifiers = FOLDED) @Test fun tileMenuBookButtonFolded() = appShot("B3a_tile_menu_with_book_button_folded", "MENU")
  @Test fun tileMenuBookButtonUnfolded() = appShot("B3b_tile_menu_with_book_button_unfolded", "MENU")

  // ---- D: fresh look. REVIEW_V14_PHASE=before|after names the render, so the same scene can be compared across the change.
  private val phase = System.getenv("REVIEW_V14_PHASE") ?: "after"
  private fun modeShot(mode: Mode, screen: String) {
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    Prefs.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
    rule.setContent { Box(Modifier.fillMaxSize()) { App(mode.name, onExit = {}) } }
    rule.mainClock.advanceTimeBy(1800)
    rule.onRoot().captureRoboImage("$dir/D_${mode.name.lowercase()}_${screen}_$phase.png")
  }
  @Test fun dBalloons() = modeShot(Mode.BALLOONS, "unfolded")
  @Test fun dBubbles() = modeShot(Mode.BUBBLES, "unfolded")
  @Test fun dBallpit() = modeShot(Mode.BALLPIT, "unfolded")
  @Test fun dWash() = modeShot(Mode.WASH, "unfolded")
  @Test fun dPiano() = modeShot(Mode.PIANO, "unfolded")
  @Test fun dAnimals() = modeShot(Mode.ANIMALS, "unfolded")
  @Config(qualifiers = FOLDED) @Test fun dBlocksF() = modeShot(Mode.BLOCKS, "folded")
  @Config(qualifiers = FOLDED) @Test fun dFlapF() = modeShot(Mode.FLAP, "folded")
  @Config(qualifiers = FOLDED) @Test fun dWhereF() = modeShot(Mode.WHERE, "folded")
  @Config(qualifiers = FOLDED) @Test fun dBalloonsF() = modeShot(Mode.BALLOONS, "folded")
  @Config(qualifiers = FOLDED) @Test fun dFireworksF() = modeShot(Mode.FIREWORKS, "folded")
  @Config(qualifiers = FOLDED) @Test fun dPondF() = modeShot(Mode.POND, "folded")

  private fun irisShot(name: String, ms: Long) {
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    Prefs.init(androidx.test.core.app.ApplicationProvider.getApplicationContext()); Prefs.homeMap = false
    rule.setContent { Box(Modifier.fillMaxSize()) { App(null, onExit = {}) } }
    rule.mainClock.advanceTimeBy(800)
    rule.onNodeWithTag("book_button").performClick()
    rule.mainClock.advanceTimeBy(ms)
    rule.onRoot().captureRoboImage("$dir/$name.png")
  }
  @Test fun irisCoverUnfolded() = irisShot("D1a_iris_covering_from_tap_unfolded", 150)
  @Test fun irisOpenUnfolded() = irisShot("D1b_iris_opening_on_next_screen_unfolded", 430)
  @Config(qualifiers = FOLDED) @Test fun irisOpenFolded() = irisShot("D1c_iris_opening_on_next_screen_folded", 430)

  @Config(qualifiers = FOLDED) @Test fun dAnimalsF() = modeShot(Mode.ANIMALS, "folded")

  // ---- E: baby animals (tap a baby so it's mid-call)
  private fun babyShot(name: String, tapBabyOf: Critter?) {
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    Prefs.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
    rule.setContent { Box(Modifier.fillMaxSize()) { App("ANIMALS", onExit = {}) } }
    rule.mainClock.advanceTimeBy(1500)
    if (tapBabyOf != null) {
      rule.onRoot().performTouchInput { val m = AnimalsModel(FakeSink()).apply { w = width.toFloat(); h = height.toFloat() }
        down(m.babySpot(ANIMALS_BOARD.indexOf(tapBabyOf))!!.first); up() }
      rule.mainClock.advanceTimeBy(260)
    }
    rule.onRoot().captureRoboImage("$dir/$name.png")
  }
  @Test fun babiesUnfolded() = babyShot("E1a_after_animals_with_babies_unfolded", null)
  @Config(qualifiers = FOLDED) @Test fun babiesFolded() = babyShot("E1b_after_animals_with_babies_folded", null)
  @Test fun puppyTalksUnfolded() = babyShot("E1c_after_puppy_tapped_unfolded", Critter.DOG)
  @Config(qualifiers = FOLDED) @Test fun lambTalksFolded() = babyShot("E1d_after_lamb_tapped_folded", Critter.SHEEP)
}
