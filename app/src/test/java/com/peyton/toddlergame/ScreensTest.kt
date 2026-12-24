package com.peyton.toddlergame

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val FOLDED = "w411dp-h797dp-port-xxhdpi"

/** Renders screens at Pixel Fold inner (841x701dp) and outer (411x797dp) sizes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class ScreensTest {
  @get:Rule val rule = createComposeRule()
  private val out = System.getProperty("screens.dir") ?: "../screens"

  private fun shot(name: String, start: String?, taps: List<Pair<Float, Float>> = emptyList(), drag: Boolean = false, after: Long = 250, settle: Long = 2500) {
    rule.mainClock.autoAdvance = false
    rule.setContent { Box(Modifier.fillMaxSize()) { App(start, onExit = {}) } }
    rule.mainClock.advanceTimeBy(settle)
    if (drag) rule.onRoot().performTouchInput {
      down(Offset(width * 0.15f, height * 0.5f))
      for (i in 1..40) { moveTo(Offset(width * (0.15f + i * 0.018f), height * (0.5f + 0.25f * kotlin.math.sin(i * 0.3f)))); rule.mainClock.advanceTimeBy(16) }
      up()
    }
    taps.forEach { (x, y) -> rule.onRoot().performTouchInput { down(Offset(width * x, height * y)); up() }; rule.mainClock.advanceTimeBy(40) }
    rule.mainClock.advanceTimeBy(after)
    rule.onRoot().captureRoboImage("$out/$name.png")
  }
  /** Balloons with a scripted model: each step runs [setup] then lets [ms] pass. */
  private fun balloonShot(name: String, vararg steps: Pair<(BalloonModel) -> Unit, Long>) {
    rule.mainClock.autoAdvance = false
    val m = BalloonModel(FakeSink(), kotlin.random.Random(4), { Sfx.balloonPop }, stream = true)
    rule.setContent { Box(Modifier.fillMaxSize()) { BalloonsScreenFor(m) } }
    rule.mainClock.advanceTimeBy(2500)
    for ((setup, ms) in steps) { rule.runOnIdle { m.touched(); setup(m) }; rule.mainClock.advanceTimeBy(ms) }
    rule.onRoot().captureRoboImage("$out/$name.png")
  }
  /** Feed with a scripted model: each step runs [setup] then lets [ms] pass. */
  private fun feedShot(name: String, vararg steps: Pair<(FeedModel) -> Unit, Long>) {
    rule.mainClock.autoAdvance = false
    val m = FeedModel(FakeSink(), kotlin.random.Random(2))
    rule.setContent { Box(Modifier.fillMaxSize()) { FeedScreenFor(m) } }
    rule.mainClock.advanceTimeBy(1000)
    for ((setup, ms) in steps) { rule.runOnIdle { setup(m) }; rule.mainClock.advanceTimeBy(ms) }
    rule.onRoot().captureRoboImage("$out/$name.png")
  }
  /** Aquarium with a scripted model: each step runs [setup] then lets [ms] pass. */
  private fun aquaShot(name: String, vararg steps: Pair<(AquaModel) -> Unit, Long>) {
    rule.mainClock.autoAdvance = false
    val m = AquaModel(FakeSink(), kotlin.random.Random(2))
    rule.setContent { Box(Modifier.fillMaxSize()) { AquariumScreenFor(m) } }
    rule.mainClock.advanceTimeBy(2000)
    for ((setup, ms) in steps) { rule.runOnIdle { setup(m) }; rule.mainClock.advanceTimeBy(ms) }
    rule.onRoot().captureRoboImage("$out/$name.png")
  }
  private val feedFive: (AquaModel) -> Unit = { m -> for (i in 0 until 5) m.tap(Offset(m.w * (0.15f + i * 0.17f), m.h * 0.12f)) }
  private val scareOne: (AquaModel) -> Unit = { m -> m.fish[0].let { m.tap(Offset(it.x, it.y)) } }
  @Test fun aquariumFeedAndTreat() = aquaShot("70_aquarium_feed_treat", feedFive to 1800L)
  @Test fun aquariumScared() = aquaShot("71_aquarium_scared_turning", scareOne to 450L)
  @Config(qualifiers = FOLDED) @Test fun aquariumFeedFolded() = aquaShot("72_aquarium_feed_folded", feedFive to 1800L)
  @Config(qualifiers = FOLDED) @Test fun animalsFolded() = shot("73_animals_folded", "ANIMALS", listOf(0.5f to 0.5f))

  private fun FeedModel.food(k: FoodKind) = foods.first { it.kind == k }.let { Offset(it.x, it.y) }
  private val holdNear: (FeedModel) -> Unit = { m -> m.down(1, m.food(FoodKind.BANANA)); m.move(1, m.mouth + Offset(m.monsterR * 1.1f, -m.monsterR * 0.9f)) }
  private val lemon: (FeedModel) -> Unit = { m -> m.down(2, m.food(FoodKind.LEMON)); m.up(2) }
  private val tenBites = (0 until 10).map { i -> { m: FeedModel -> m.down(10L + i, m.food(FoodKind.entries[i % 5])); m.up(10L + i) } to 1600L }.toTypedArray()
  @Test fun feedLeanWide() = feedShot("44_feed_lean_wide", holdNear to 500L)
  @Test fun feedPucker() = feedShot("45_feed_lemon_pucker", lemon to 650L)
  @Test fun feedDance() = feedShot("46_feed_full_dance", *tenBites.dropLast(1).toTypedArray(), tenBites.last().first to 900L)
  @Config(qualifiers = FOLDED) @Test fun feedLeanWideFolded() = feedShot("47_feed_lean_wide_folded", holdNear to 500L)
  /** Wash with a scripted model starting on [who]: each step runs [setup] then lets [ms] pass. */
  private fun washShot(name: String, who: WashAnimal, vararg steps: Pair<(WashModel) -> Unit, Long>) {
    rule.mainClock.autoAdvance = false
    val m = WashModel(FakeSink(), kotlin.random.Random(3), who)
    rule.setContent { Box(Modifier.fillMaxSize()) { WashScreenFor(m) } }
    rule.mainClock.advanceTimeBy(1000)
    for ((setup, ms) in steps) { rule.runOnIdle { setup(m) }; rule.mainClock.advanceTimeBy(ms) }
    rule.onRoot().captureRoboImage("$out/$name.png")
  }
  private val scrubSome: (WashModel) -> Unit = { m -> m.splats.take(4).forEachIndexed { i, s -> m.down(100L + i, m.splatAt(s)); m.up(100L + i) } }
  private val scrubAll: (WashModel) -> Unit = { m -> repeat(WashModel.RUBS) { m.splats.forEachIndexed { i, s -> if (m.phase == WashPhase.DIRTY) { m.down(200L + i, m.splatAt(s)); m.up(200L + i) } } } }
  private val noop: (WashModel) -> Unit = {}
  @Test fun washSheepBubbles() = washShot("48_wash_sheep_bubbles", WashAnimal.SHEEP, noop to 4000L, scrubSome to 250L)
  @Test fun washElephantShake() = washShot("49_wash_elephant_shake", WashAnimal.ELEPHANT, scrubAll to 1450L)
  @Test fun washDogDry() = washShot("50_wash_dog_blowdry", WashAnimal.DOG, scrubAll to 2700L)
  @Test fun washSheepFluffy() = washShot("51_wash_sheep_fluffy", WashAnimal.SHEEP, scrubAll to 3900L)
  @Config(qualifiers = FOLDED) @Test fun washSheepFluffyFolded() = washShot("52_wash_sheep_fluffy_folded", WashAnimal.SHEEP, scrubAll to 3900L)
  private fun pondShot(name: String, vararg steps: Pair<(PondModel) -> Unit, Long>) {
    rule.mainClock.autoAdvance = false
    val m = PondModel(FakeSink(), kotlin.random.Random(5))
    rule.setContent { Box(Modifier.fillMaxSize()) { PondScreenFor(m) } }
    rule.mainClock.advanceTimeBy(1000)
    for ((setup, ms) in steps) { rule.runOnIdle { setup(m) }; rule.mainClock.advanceTimeBy(ms) }
    rule.onRoot().captureRoboImage("$out/$name.png")
  }
  /** Four splashes (a duck and a frog pop up), a lily pad tap, and a finger dragged across leaving a wake. */
  private val pondPlay: (PondModel) -> Unit = { m ->
    listOf(0.4f to 0.45f, 0.6f to 0.55f, 0.5f to 0.35f, 0.45f to 0.62f).forEachIndexed { i, (x, y) -> m.down(300L + i, Offset(m.w * x, m.h * y)); m.up(300L + i) }
    m.down(310, m.padAt(1)); m.up(310)
    m.down(320, Offset(m.w * 0.12f, m.h * 0.5f)); for (i in 1..14) m.move(320, Offset(m.w * (0.12f + i * 0.045f), m.h * (0.5f + 0.12f * kotlin.math.sin(i * 0.5f)))); m.up(320) }
  private val pondFrogLeap: (PondModel) -> Unit = { m -> m.startSurprise(Surprise.FROG_JUMP) }
  private val pondDucks: (PondModel) -> Unit = { m -> m.startSurprise(Surprise.DUCK_FAMILY) }
  private val pondFish: (PondModel) -> Unit = { m -> var i = 0; while (m.fish.isEmpty() && i < 12) { m.down(400L + i, Offset(m.w * (0.3f + (i % 4) * 0.12f), m.h * (0.4f + (i % 3) * 0.12f))); m.up(400L + i); i++ } }
  @Test fun pondPlayShot() = pondShot("53_pond_splash_friends_wake", pondPlay to 350L)
  @Test fun pondFrogLeapShot() = pondShot("54_pond_frog_leap", pondFrogLeap to 800L)
  @Test fun pondDuckFamilyShot() = pondShot("55_pond_duck_family", pondDucks to 3500L)
  @Test fun pondFishShot() = pondShot("56_pond_fish_jump", pondFish to 420L)
  @Config(qualifiers = FOLDED) @Test fun pondPlayFolded() = pondShot("57_pond_splash_friends_folded", pondPlay to 350L)
  private val popSome: (BalloonModel) -> Unit = { m -> m.balloons.filter { it.live && it.y < m.h }.take(3).forEach { m.pop(it) } }
  private val animal: (BalloonModel) -> Unit = { m -> m.make(m.w * 0.7f, m.h * 0.5f, kind = BKind.ANIMAL) }
  private val parachute: (BalloonModel) -> Unit = { m -> m.pop(m.make(m.w * 0.3f, m.h * 0.25f, kind = BKind.ANIMAL)) }
  @Test fun balloonsStart() = balloonShot("22_balloons_start_unfolded", {_: BalloonModel -> } to 10L)
  @Test fun balloonsMidPop() = balloonShot("23_balloons_midpop_unfolded", popSome to 110L)
  @Test fun balloonsAnimal() = balloonShot("24_balloons_animal_unfolded", parachute to 1200L, animal to 600L)
  @Config(qualifiers = FOLDED) @Test fun balloonsStartFolded() = balloonShot("26_balloons_start_folded", {_: BalloonModel -> } to 10L)
  @Config(qualifiers = FOLDED) @Test fun balloonsMidPopFolded() = balloonShot("27_balloons_midpop_folded", popSome to 110L)
  @Config(qualifiers = FOLDED) @Test fun balloonsAnimalFolded() = balloonShot("28_balloons_animal_folded", parachute to 1200L, animal to 600L)

  private val grid = listOf(0.2f to 0.3f, 0.5f to 0.45f, 0.8f to 0.35f, 0.35f to 0.65f, 0.65f to 0.6f)

  @Test fun menu() = shot("01_menu_unfolded", null)
  @Test fun settings() { SettingsPage.now = SettingsPage.PLAY; shot("02_parent_settings_unfolded", "SETTINGS") }
  @Test fun balloons() = shot("03_balloons_unfolded", "BALLOONS", settle = 4000)
  @Test fun balloonsPop() = shot("04_balloons_pop_unfolded", "BALLOONS", grid, after = 140, settle = 4000)
  @Test fun aquarium() = shot("05_aquarium_unfolded", "AQUARIUM", listOf(0.5f to 0.4f))
  @Test fun rhythmReplay() = shot("rhythm", "DRUMS",
    listOf(0.3f to 0.3f, 0.63f to 0.8f, 0.52f to 0.32f, 0.5f to 0.553f))
  @Config(qualifiers = FOLDED) @Test fun rhythmFolded() = shot("rhythm_folded", "DRUMS",
    listOf(0.3f to 0.3f, 0.63f to 0.8f))
  @Test fun rainbow() {
    val rainbow = BubbleRainbow()
    rule.setContent {
      androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        drawRect(androidx.compose.ui.graphics.Color(0xFF539ADA))
        rainbow.reveal(center, size.width, size.height, 0f)
        drawRainbow(rainbow, 1f)
      }
    }
    rule.onRoot().captureRoboImage("$out/rainbow.png")
  }
  @Test fun drums() = shot("08_drums_unfolded", "DRUMS", listOf(0.3f to 0.3f, 0.6f to 0.8f))
  @Test fun animals() = shot("09_animals_unfolded", "ANIMALS", listOf(0.5f to 0.3f))
  @Test fun bubbles() {
    shot("10_bubbles_unfolded", "BUBBLES", listOf(0.3f to 0.5f, 0.7f to 0.4f))
    // Bubbles now has music: its own track when packaged, else the Balloons one.
    org.junit.Assert.assertTrue(BgMusic.currentName in setOf("music_bubbles", "music_balloons"))
  }
  @Test fun peekaboo() = shot("11_peekaboo_unfolded", "PEEKABOO", listOf(0.25f to 0.7f))
  @Test fun paint() = shot("12_paint_unfolded", "PAINT", drag = true)
  @Test fun zooHome() = shot("52_zoo", "ZOO")
  @Config(qualifiers = FOLDED) @Test fun zooDig() = shot("53_dig", "ZOO", listOf(.38f to .88f, .2f to .62f, .21f to .62f, .2f to .62f))
  @Test fun zooCare() = shot("54_care", "ZOO", listOf(.62f to .88f))
  @Config(qualifiers = FOLDED) @Test fun zooBook() = shot("55_story", "ZOO", listOf(.86f to .88f))
  @Test fun train() = shot("50_train", "TRAIN", listOf(0.82f to 0.55f))
  @Config(qualifiers = FOLDED) @Test fun trainFolded() = shot("51_train_folded", "TRAIN")
  @Test fun tuck() = shot("52_tuck", "BEDTIME", listOf(0.28f to 0.7f, 0.5f to 0.7f), after = 1800)
  @Test fun reef() = shot("53_reef", "AQUARIUM", listOf(0.89f to 0.16f, 0.4f to 0.68f), after = 700)
  @Config(qualifiers = FOLDED) @Test fun reefFolded() = shot("54_reef_folded", "AQUARIUM", listOf(0.89f to 0.16f, 0.45f to 0.16f, 0.6f to 0.75f), after = 700)
  @Config(qualifiers = FOLDED) @Test fun tuckFolded() = shot("55_tuck_folded", "BEDTIME", listOf(0.72f to 0.7f), after = 1800)
  @Test fun treatTray() = shot("56_treats", "FEED")
  @Test fun bedtime() = shot("21_bedtime_unfolded", "BEDTIME", listOf(0.3f to 0.3f))
  private val fireTaps = listOf(0.25f to 0.3f, 0.7f to 0.25f, 0.5f to 0.45f, 0.2f to 0.55f, 0.8f to 0.5f)
  @Test fun fireworks() {
    shot("31_fireworks_unfolded", "FIREWORKS", fireTaps, after = 520)
    org.junit.Assert.assertEquals("no music in Fireworks", "", BgMusic.currentName)
  }
  /** Feed: a food mid-flight toward the open mouth. */
  @Test fun feed() = shot("33_feed_unfolded", "FEED", listOf(0.5f to 0.3f), after = 220)
  @Config(qualifiers = FOLDED) @Test fun feedFolded() = shot("34_feed_folded", "FEED", listOf(0.5f to 0.18f), after = 220)
  /** Wash: a few rubs in, foam on the fur and mud coming off. */
  @Test fun wash() { shot("35_wash_unfolded", "WASH", drag = true, after = 300)
    org.junit.Assert.assertTrue("Wash has music, not silent", BgMusic.currentName in setOf("music_bubbles", "music_balloons")) }
  @Config(qualifiers = FOLDED) @Test fun washFolded() = shot("36_wash_folded", "WASH", drag = true, after = 300)
  /** Fireworks v13: four quick taps on one spot build a big burst, and the 6th rocket is a smiley face. Fireflies drift. */
  private val buildTaps = listOf(0.2f to 0.3f, 0.8f to 0.25f, 0.5f to 0.4f, 0.5f to 0.4f, 0.5f to 0.4f, 0.78f to 0.62f)
  @Test fun fireworksBuild() = shot("41_fireworks_build_face", "FIREWORKS", buildTaps, after = 560, settle = 4000)
  @Test fun fireworksFireflies() = shot("43_fireworks_fireflies", "FIREWORKS", settle = 5000)
  @Config(qualifiers = FOLDED) @Test fun fireworksBuildFolded() = shot("42_fireworks_build_face_folded", "FIREWORKS", buildTaps.map { (x, y) -> x to y * 0.9f }, after = 560, settle = 4000)
  @Config(qualifiers = FOLDED) @Test fun fireworksFolded() = shot("32_fireworks_folded", "FIREWORKS", fireTaps, after = 520)
  /** A start name from an older version (a removed mode) opens the menu instead of crashing. */
  @Test fun removedModeNameOpensTheMenu() {
    shot("29_old_start_sky_menu", "SKY")
    org.junit.Assert.assertEquals("music_menu", BgMusic.currentName)
  }
  /** A parent can still start Bedtime from Parent settings (it is also a menu tile again since v13.9). */
  @Test fun startBedtimeFromParentSettings() {
    SettingsPage.now = SettingsPage.TIME
    rule.mainClock.autoAdvance = false
    rule.setContent { Box(Modifier.fillMaxSize()) { App("SETTINGS", onExit = {}) } }
    rule.mainClock.advanceTimeBy(1000)
    rule.onNodeWithText("Start bedtime").scrollIntoView(rule)
    rule.mainClock.advanceTimeBy(500)
    rule.onNodeWithText("Start bedtime").performClick()
    rule.mainClock.advanceTimeBy(1500)
    rule.onNodeWithText("Start bedtime").assertDoesNotExist()
    org.junit.Assert.assertEquals("music_lullaby", BgMusic.currentName)
    rule.onRoot().captureRoboImage("$out/30_bedtime_from_settings.png")
  }
  @Config(qualifiers = FOLDED) @Test fun menuFolded() = shot("15_menu_folded", null)
  @Config(qualifiers = "w393dp-h851dp-port-xxhdpi") @Test fun menuPhone() = shot("39_menu_phone", null)
  @Config(qualifiers = "w851dp-h393dp-land-xxhdpi") @Test fun menuPhoneLand() = shot("40_menu_phone_land", null)
  @Config(qualifiers = FOLDED) @Test fun balloonsFolded() = shot("16_balloons_pop_folded", "BALLOONS", grid, after = 140, settle = 4000)
  @Config(qualifiers = FOLDED) @Test fun aquariumFolded() = shot("18_aquarium_folded", "AQUARIUM")
  @Config(qualifiers = FOLDED) @Test fun drumsFolded() = shot("20_drums_folded", "DRUMS")

  // ---- App updates row in Parent settings (behind the 3 s gear hold); one render per state
  private val rel9 = GhRelease("v9", "9", 2, "tap-zoo-v9-vc2.apk", "https://example.invalid/x.apk", 1)
  private fun upd(name: String, ui: UpdUi) { Updater.ui = ui; SettingsPage.now = SettingsPage.PHONE; try { shot("updates/$name", "SETTINGS") } finally { Updater.ui = UpdUi() } }
  @Test fun updChecking() = upd("U1_checking", UpdUi(UpdPhase.CHECKING, "Checking for updates…"))
  @Test fun updUpToDate() = upd("U2_up_to_date", UpdUi(UpdPhase.UP_TO_DATE, "Tap Zoo is up to date (version 9).", rel9))
  @Test fun updAvailable() = upd("U3_update_available", UpdUi(UpdPhase.AVAILABLE, "Version 9 is available.", rel9))
  @Test fun updError() = upd("U4_error_no_internet", UpdUi(UpdPhase.ERROR, "No internet connection. Check the network and try again."))
  @Test fun updNeedsPermission() = upd("U5_needs_permission", UpdUi(UpdPhase.NEEDS_PERMISSION, "Version 9 is ready. Allow Tap Zoo to install updates, then come back.", rel9))
  @Config(qualifiers = FOLDED) @Test fun updAvailableFolded() = upd("U6_update_available_folded", UpdUi(UpdPhase.AVAILABLE, "Version 9 is available.", rel9))
}
