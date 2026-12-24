package com.peyton.toddlergame

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.sin
import kotlin.random.Random

private const val FOLDED = "w411dp-h797dp-port-xxhdpi"
private const val PHONE_LAND = "w851dp-h393dp-land-xxhdpi"

/** Renders of v14.9's evening, storybook, paintings, snow globe and settings (screens/v149). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class V149MediaShotsTest {
  @get:Rule val rule = createComposeRule()
  private val out = (System.getProperty("screens.dir") ?: "../screens") + "/v149"
  private val c = ApplicationProvider.getApplicationContext<Context>()
  private val shelves = listOf(Photos, WordPhotos, StoryPhotos, Paintings)
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c); PlayOptions.load(); shelves.forEach { it.reset() } }
  @After fun clean() { PlayOptions.dusk = false; PlayOptions.few = true; PlayOptions.evening = 0; PlayOptions.twoWords = false; shelves.forEach { it.reset() }; c.filesDir.deleteRecursively() }

  private fun shot(name: String, ms: Long = 600, content: @Composable () -> Unit) {
    rule.mainClock.autoAdvance = false; rule.setContent { Box(Modifier.fillMaxSize()) { content() } }; rule.mainClock.advanceTimeBy(ms); save(name)
  }
  private fun save(name: String) { rule.onRoot().captureRoboImage("$out/$name.png") }
  private fun tap(p: Offset, ms: Long = 300) { rule.onRoot().performTouchInput { down(p); up() }; rule.mainClock.advanceTimeBy(ms) }
  private val size get() = rule.onRoot().fetchSemanticsNode().size
  /** Drawn stand-ins, never real photos. */
  private fun photos(shelf: PhotoShelf, n: Int, captions: List<String>) {
    for (i in 0 until n) { val f = File(shelf.root(c), "photos/$i.jpg"); f.parentFile!!.mkdirs(); val b = android.graphics.Bitmap.createBitmap(360, 300, android.graphics.Bitmap.Config.ARGB_8888)
      androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(android.graphics.Canvas(b)), Size(360f, 300f)) {
        drawRect(Pal.vivid[(i * 4 + 3) % 9].lighten(0.6f)); drawThing(i % 3, center, 250f) }
      f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }; f.setLastModified(1_000_000L + i * 5000L); Prefs.sp!!.edit().putString(nameKey(f), captions[i % captions.size]).commit() }
    shelf.load(c)
  }
  private fun paintings(n: Int) = repeat(n) { k -> val w = if (k % 2 == 0) 2523f else 1233f; val h = if (k % 2 == 0) 2103f else 2391f
    val ink = List(3) { s -> Trail(0f, listOf(0, 1, 2)[(s + k) % 3]).apply { for (i in 0..40) pts += Pt(w * (0.12f + 0.019f * i), h * (0.3f + 0.2f * s + 0.1f * sin(i * 0.3f + s + k)), 0f, (i * 7f + s * 90f + k * 50f) % 360f) } }
    Paintings.images += File("$k.jpg") to Paintings.picture(ink, w, h) }

  private fun home(n: String) { val dusk = mutableStateOf(false)
    rule.mainClock.autoAdvance = false; rule.setContent { Box(Modifier.fillMaxSize()) { App("WORLD", onExit = {}) } }; rule.mainClock.advanceTimeBy(700); save("home_few_$n")
    PlayOptions.dusk = !dusk.value; rule.mainClock.advanceTimeBy(700); save("home_dusk_$n") }
  @Test fun homeUnfolded() = home("unfolded")
  @Config(qualifiers = FOLDED) @Test fun homeFolded() = home("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun homePhoneLand() = home("phone_land")
  @Config(qualifiers = FOLDED) @Test fun menuFew() { PlayOptions.pins = listOf(Mode.PAINT); PlayOptions.dusk = true; shot("menu_few_dusk_folded") { MenuScreen(PlayOptions.pinnedFirst(PlayOptions.shown(Mode.TILES.toSet(), 20000).toList())) {} }; PlayOptions.pins = emptyList() }

  private fun story(n: String) { photos(StoryPhotos, 4, listOf("We put on our red boots and went out to find the biggest puddle", "Splash!", "Look, a snail", "Home again")); shot("story_$n") { ZooScreen(9) }
    val m = ZooModel(FakeSink(), Random(1)).apply { w = size.width.toFloat(); h = size.height.toFloat(); own = 4 }; tap(m.tab(3), 900); save("story_${n}_page"); tap(m.nextSpot, 500); save("story_${n}_turn"); rule.mainClock.advanceTimeBy(2500); save("story_${n}_page2") }
  @Test fun storyUnfolded() = story("unfolded")
  @Config(qualifiers = FOLDED) @Test fun storyFolded() = story("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun storyPhoneLand() = story("phone_land")

  private fun keep(n: String) { val m = PaintModel(FakeSink(), Random(1)); var kept = 0; shot("keep_${n}_empty") { PaintScreenFor(m) { kept++ } }; val d = 3f
    for (k in 0..3) { rule.onRoot().performTouchInput { down(Offset(width * 0.15f, height * (0.35f + 0.13f * k))); for (i in 1..24) moveTo(Offset(width * (0.15f + 0.029f * i), height * (0.35f + 0.13f * k + 0.05f * sin(i * 0.5f + k)))); up() }; rule.mainClock.advanceTimeBy(700) }
    save("keep_${n}_ready"); tap(Offset(size.width - (92f * 1.12f + 58f) * d, 58f * d), 900); assertEquals(1, kept); save("keep_${n}_kept"); rule.mainClock.advanceTimeBy(1400); save("keep_${n}_fly") }
  @Test fun keepUnfolded() = keep("unfolded")
  @Config(qualifiers = FOLDED) @Test fun keepFolded() = keep("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun keepPhoneLand() = keep("phone_land")

  private fun wall(n: String) { paintings(7); shot("wall_${n}_map") { WorldScreen(Mode.TILES.toSet(), null, onFocus = {}) {} }; }
  private fun corner(n: String) { paintings(7); shot("wall_$n", 1500) { WorldScreen(Mode.TILES.toSet(), Area.ART, onFocus = {}) {} }
    val m = WorldModel(); m.paintings = 7; m.setup(size.width.toFloat(), size.height.toFloat(), 240f, Mode.TILES.toSet(), Area.ART); tap(m.wall()[0].center, 800); save("wall_${n}_look") }
  @Test fun wallMapUnfolded() = wall("unfolded")
  @Config(qualifiers = FOLDED) @Test fun wallMapFolded() = wall("folded")
  @Test fun wallUnfolded() = corner("unfolded")
  @Config(qualifiers = FOLDED) @Test fun wallFolded() = corner("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun wallPhoneLand() = corner("phone_land")

  private fun globe(n: String) { val s = mutableStateOf<Season?>(Season.WINTER); val m = GlobeModel(listOf(Critter.CAT, Critter.COW, Critter.OWL, Critter.ELEPHANT), Critter.CAT, FakeSink(), Random(2))
    rule.mainClock.autoAdvance = false; rule.setContent { Box(Modifier.fillMaxSize()) { key(s.value) { GlobeScreenFor(m, s.value) } } }; rule.mainClock.advanceTimeBy(9000); save("globe_${n}_rest")
    m.swirl(0.3f, -1f, 1f); rule.mainClock.advanceTimeBy(700); save("globe_${n}_WINTER")
    for (x in Season.entries.filter { it != Season.WINTER }) { s.value = x; m.down(1, m.foot.center); rule.mainClock.advanceTimeBy(800); save("globe_${n}_$x") } }
  @Test fun globeUnfolded() = globe("unfolded")
  @Config(qualifiers = FOLDED) @Test fun globeFolded() = globe("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun globePhoneLand() = globe("phone_land")
  private fun book(n: String) { Prefs.sp!!.edit().putInt("stars", 40).commit(); shot("book_$n") { BookScreen() }; rule.onNodeWithTag("globe").performClick(); rule.mainClock.advanceTimeBy(900); save("book_${n}_globe"); rule.onNodeWithText("Book").performClick(); rule.mainClock.advanceTimeBy(300); rule.onNodeWithTag("globe").assertExists() }
  @Test fun bookUnfolded() = book("unfolded")
  @Config(qualifiers = FOLDED) @Test fun bookFolded() = book("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun bookPhoneLand() = book("phone_land")

  @Config(qualifiers = "w411dp-h4400dp-port-mdpi") @Test fun settingsLong() {
    photos(StoryPhotos, 3, listOf("We went out", "Splash!", "Home")); photos(WordPhotos, 2, listOf("Cup", "Ball")); paintings(5); PlayOptions.twoWords = true; PlayOptions.evening = 18 * 60; PlayOptions.pins = listOf(Mode.PAINT)
    Problems.file(c).writeText("Tap Zoo closed because of a problem.\nIn: Splash pond\nVersion 14.9")
    SettingsPage.now = SettingsPage.FAMILY; shot("settings") { App("SETTINGS", onExit = {}) }; PlayOptions.pins = emptyList()
  }
}
