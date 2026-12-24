package com.peyton.toddlergame

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.runtime.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

private const val FOLDED = "w411dp-h797dp-port-xxhdpi"
private const val PHONE_LAND = "w851dp-h393dp-land-xxhdpi"

/** Renders of everything new in v14.8, to look at (screens/v148). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class V148ShotsTest {
  @get:Rule val rule = createComposeRule()
  private val out = (System.getProperty("screens.dir") ?: "../screens") + "/v148"
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c); PlayOptions.load() }

  private fun shot(name: String, ms: Long = 600, content: @Composable () -> Unit) {
    rule.mainClock.autoAdvance = false; rule.setContent { Box(Modifier.fillMaxSize()) { content() } }; rule.mainClock.advanceTimeBy(ms); save(name)
  }
  private fun save(name: String) { rule.onRoot().captureRoboImage("$out/$name.png") }
  private fun tap(p: Offset, ms: Long = 300) { rule.onRoot().performTouchInput { down(p); up() }; rule.mainClock.advanceTimeBy(ms) }

  private fun count(n: String) { val m = CountModel(FakeSink()); shot("count_$n") { CountScreenFor(m) }
    tap(Offset(m.w * 0.9f, m.h * 0.9f), 1000); tap(Offset(m.w * 0.9f, m.h * 0.9f), 300); save("count_${n}_hop"); assertEquals(1, m.inWater) }
  @Test fun countUnfolded() = count("unfolded")
  @Config(qualifiers = FOLDED) @Test fun countFolded() = count("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun countPhoneLand() = count("phone_land")

  private fun barn(n: String) { val m = BarnModel(FakeSink(), Random(3)); shot("barn_$n") { BarnScreenFor(m) }
    tap(m.at(m.animals[0]), 1200); val b = m.at(m.animals[1]); rule.onRoot().performTouchInput { down(b - Offset(m.beam * 0.9f, 0f)) }; rule.mainClock.advanceTimeBy(300); save("barn_${n}_light")
    rule.onRoot().performTouchInput { moveTo(b) }; rule.mainClock.advanceTimeBy(500); rule.onRoot().performTouchInput { up() }; tap(m.at(m.animals[2]), 2200); assertNotNull(m.doneAt); save("barn_${n}_lamp") }
  @Test fun barnUnfolded() = barn("unfolded")
  @Config(qualifiers = FOLDED) @Test fun barnFolded() = barn("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun barnPhoneLand() = barn("phone_land")

  private fun dress(n: String) { val m = DressModel(FakeSink(), Random(2)); shot("dress_$n") { DressScreenFor(m) }
    for (k in listOf(Cloth.CROWN, Cloth.STARS, Cloth.SCARF)) tap(m.place(k), 900); save("dress_${n}_on"); tap(m.place(Cloth.RAIN), 1400); assertTrue(m.dancing); save("dress_${n}_dance") }
  @Test fun dressUnfolded() = dress("unfolded")
  @Config(qualifiers = FOLDED) @Test fun dressFolded() = dress("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun dressPhoneLand() = dress("phone_land")
  @Test fun dressOther() { val m = DressModel(FakeSink(), Random(5)); shot("dress_other0") { DressScreenFor(m) }; for (k in listOf(Cloth.PARTY, Cloth.ROUND, Cloth.SNEAKERS)) tap(m.place(k), 900); save("dress_other")
    tap(m.place(Cloth.SCARF), 6000); for (k in listOf(Cloth.STRAW, Cloth.ROUND)) tap(m.place(k), 900); save("dress_other2") }

  private fun together(n: String) { val m = TogetherModel(FakeSink(), Random(4)); shot("together_$n") { TogetherScreenFor(m) }
    fun half(s: Int) = m.point(if (s == 0) 0.35f else 0.65f, 0.95f)
    tap(half(0), 400); save("together_${n}_roll"); rule.mainClock.advanceTimeBy(900); while (m.turn == Turn.BALL) tap(half(m.side), 1300)
    repeat(3) { tap(half(0), 200) }; repeat(2) { tap(half(1), 200) }; rule.mainClock.advanceTimeBy(400); save("together_${n}_balloon"); repeat(3) { tap(half(0), 200); tap(half(1), 200) }; rule.mainClock.advanceTimeBy(500); save("together_${n}_pop") }
  @Test fun togetherUnfolded() = together("unfolded")
  @Config(qualifiers = FOLDED) @Test fun togetherFolded() = together("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun togetherPhoneLand() = together("phone_land")

  private fun paint(n: String) { shot("paint_$n") { PaintScreen() }; val s = rule.onRoot().fetchSemanticsNode().size; val d = 3f
    tap(Offset(s.width - 50 * d, 50 * d), 500); save("paint_${n}_mix")
    rule.onRoot().performTouchInput { down(Offset(s.width * 0.22f, s.height * 0.6f)); moveTo(Offset(s.width * 0.4f, s.height * 0.68f)); moveTo(Offset(s.width * 0.5f, s.height * 0.72f)) }; rule.mainClock.advanceTimeBy(900); save("paint_${n}_orange")
    rule.onRoot().performTouchInput { moveTo(Offset(s.width * 0.6f, s.height * 0.65f)); moveTo(Offset(s.width * 0.75f, s.height * 0.6f)) }; rule.mainClock.advanceTimeBy(900); save("paint_${n}_mud") }
  @Test fun paintUnfolded() = paint("unfolded")
  @Config(qualifiers = FOLDED) @Test fun paintFolded() = paint("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun paintPhoneLand() = paint("phone_land")

  /** Drawn stand-ins, never real photos. */
  private fun words(n: String, count: Int) {
    val files = (0 until count).map { i -> java.io.File(c.cacheDir, "thing$i.png").also { f -> val b = android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888)
      androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(android.graphics.Canvas(b)), androidx.compose.ui.geometry.Size(300f, 300f)) {
        drawRect(Pal.vivid[(i * 4 + 3) % 9].lighten(0.6f)); drawThing(i % 3, center, 270f) }
      f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } } }
    WordPhotos.reset(); WordPhotos.add(c, files.map { android.net.Uri.fromFile(it) })
    try {
      rule.waitUntil(8000) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); WordPhotos.images.size == count }
      WordPhotos.images.forEachIndexed { i, (f, _) -> Prefs.sp!!.edit().putString(nameKey(f), listOf("Cup", "Ball", "Shoes")[i % 3]).commit() }
      val m = WordsModel(FakeSink(), Random(3), { true }, { 0.6f }, { 0.7f }); shot("words_$n") { WordsScreenFor(m, WordPhotos.faces()) }
      tap(m.button.center, 9200); save("words_${n}_ask"); tap(m.board.rects[m.target].center, 300); assertNotNull(m.foundAt); save("words_${n}_found")
    } finally { WordPhotos.images.toList().forEach { it.first.delete() }; WordPhotos.reset(); files.forEach { it.delete() } }
  }
  @Test fun wordsUnfolded() = words("unfolded", 3)
  @Config(qualifiers = FOLDED) @Test fun wordsFolded() = words("folded", 5)
  @Config(qualifiers = PHONE_LAND) @Test fun wordsPhoneLand() = words("phone_land", 12)
  @Config(qualifiers = FOLDED) @Test fun wordsEmpty() { WordPhotos.reset(); shot("words_empty") { WordsScreen() }; rule.onNodeWithTag("words_empty").assertExists() }

  private fun seasons(n: String) { val s = mutableStateOf(Season.WINTER); val g = mutableIntStateOf(0)
    val pond = PondModel(FakeSink(), Random(3)); val blocks = BlocksModel(FakeSink(), Random(2)); val feed = FeedModel(FakeSink(), Random(3))
    rule.mainClock.autoAdvance = false; rule.setContent { Box(Modifier.fillMaxSize()) { androidx.compose.runtime.key(g.intValue, s.value) { when (g.intValue) { 0 -> PondScreenFor(pond, s.value); 1 -> BlocksScreenFor(blocks, s.value); else -> FeedScreenFor(feed, s.value) } } } }
    for (i in 0..2) for (x in Season.entries) { g.intValue = i; s.value = x; rule.mainClock.advanceTimeBy(1500); if (i < 2) tap(Offset(rule.onRoot().fetchSemanticsNode().size.width * 0.3f, rule.onRoot().fetchSemanticsNode().size.height * 0.5f), 700); save("season_${n}_${listOf("pond", "blocks", "feed")[i]}_$x") } }
  @Test fun seasonsUnfolded() = seasons("unfolded")
  @Config(qualifiers = FOLDED) @Test fun seasonsFolded() = seasons("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun seasonsPhoneLand() = seasons("phone_land")

  @Config(qualifiers = FOLDED) @Test fun weekFolded() {
    val today = java.time.LocalDate.now().toEpochDay(); var l = PlayLog()
    listOf(12, 0, 25, 41, 8, 65, 18).forEachIndexed { i, m -> l = l.add(today - 6 + i, Mode.TILES[i], m * 60) }; Prefs.playLog = l
    shot("week_folded") { Box(Modifier.background(androidx.compose.ui.graphics.Color.White).padding(16.dp)) { PlaySummary(TextStyle(fontSize = 18.sp)) } }
  }
  @Config(qualifiers = "w411dp-h3500dp-port-mdpi") @Test fun settingsLong() { Prefs.playLog = PlayLog().add(java.time.LocalDate.now().toEpochDay(), Mode.BARN, 600); PlayOptions.daily = true
    try { SettingsPage.now = SettingsPage.TIME; shot("settings") { App("SETTINGS", onExit = {}) } } finally { PlayOptions.daily = false } }

  private fun menu(n: String) = shot("menu_$n") { MenuScreen(Mode.TILES) {} }
  @Test fun menuUnfolded() = menu("unfolded")
  @Config(qualifiers = FOLDED) @Test fun menuFolded() = menu("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun menuPhoneLand() = menu("phone_land")
  private fun cards(n: String, a: Area) = shot("cards_${a}_$n") { val m = WorldModel(); val px = with(androidx.compose.ui.platform.LocalDensity.current) { 80.dp.toPx() }
    Canvas(Modifier.fillMaxSize()) { m.setup(size.width, size.height, px, Mode.TILES.toSet(), a); drawWorld(m, 7f, Season.WINTER) } }
  @Config(qualifiers = PHONE_LAND) @Test fun cardsFarm() = cards("phone_land", Area.FARM)
  @Test fun cardsFair() = cards("unfolded", Area.FAIR)
  @Config(qualifiers = FOLDED) @Test fun cardsHome() = cards("folded", Area.HOME)
}
