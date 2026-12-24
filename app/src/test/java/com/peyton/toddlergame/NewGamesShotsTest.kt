package com.peyton.toddlergame

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/** Renders of the games and touches added after v14.6, to look at (screens/new). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class NewGamesShotsTest {
  @get:Rule val rule = createComposeRule()
  private val out = (System.getProperty("screens.dir") ?: "../screens") + "/new"
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c) }

  private fun shot(name: String, ms: Long = 600, content: @Composable () -> Unit) {
    rule.mainClock.autoAdvance = false; rule.setContent { Box(Modifier.fillMaxSize()) { content() } }; rule.mainClock.advanceTimeBy(ms); save(name)
  }
  private fun save(name: String) { rule.onRoot().captureRoboImage("$out/$name.png") }
  private fun drag(a: Offset, b: Offset, let: Boolean = true) { rule.onRoot().performTouchInput { down(a); moveTo((a + b) / 2f); moveTo(b); if (let) up() } }

  private fun hide(n: String) { val m = HideModel(FakeSink(), Random(3)); shot("hide_$n", 9000) { HideScreenFor(m) }
    rule.onRoot().performTouchInput { down(m.rects[m.rects.indices.first { it != m.where }].center); up() }; rule.mainClock.advanceTimeBy(700); save("hide_${n}_butterfly")
    rule.onRoot().performTouchInput { down(m.rects[m.where].center); up() }; rule.mainClock.advanceTimeBy(500); assertNotNull(m.foundAt); save("hide_${n}_found") }
  @Test fun hideUnfolded() = hide("unfolded")
  @Config(qualifiers = FOLDED) @Test fun hideFolded() = hide("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun hidePhoneLand() = hide("phone_land")

  private fun shadow(n: String, rounds: Int) { val m = ShadowModel(FakeSink(), Random(3))
    shot("shadow_$n", 600) { ShadowScreenFor(m) }
    repeat(rounds) { m.pieces.forEach { drag(Offset(it.x, it.y), m.shadow(it.spot)); rule.mainClock.advanceTimeBy(200) }; rule.mainClock.advanceTimeBy(3000) }
    val q = m.pieces[0]; drag(Offset(q.x, q.y), m.shadow(0)); rule.mainClock.advanceTimeBy(700); assertTrue(q.placed)
    val b = m.pieces[1]; rule.onRoot().performTouchInput { down(Offset(b.x, b.y)); up() }; rule.mainClock.advanceTimeBy(600); save("shadow_${n}_later") }
  @Test fun shadowUnfolded() = shadow("unfolded", 5)
  @Config(qualifiers = FOLDED) @Test fun shadowFolded() = shadow("folded", 2)
  @Config(qualifiers = PHONE_LAND) @Test fun shadowPhoneLand() = shadow("phone_land", 5)

  private fun sort(n: String) { val m = SortModel(FakeSink(), Random(3))
    shot("sort_$n", 600) { SortScreenFor(m) }
    repeat(2) { m.balls.forEach { rule.onRoot().performTouchInput { down(Offset(it.x, it.y)); up() }; rule.mainClock.advanceTimeBy(100) }; rule.mainClock.advanceTimeBy(3500) }
    assertEquals(3, m.buckets.size)
    val b = m.balls[0]; rule.onRoot().performTouchInput { down(Offset(b.x, b.y)); up() }; rule.mainClock.advanceTimeBy(900); assertTrue(b.inside)
    val x = m.balls[1]; drag(Offset(x.x, x.y), m.bucket(m.buckets.indices.first { m.buckets[it] != x.color }).center); rule.mainClock.advanceTimeBy(300); save("sort_${n}_later") }
  @Test fun sortUnfolded() = sort("unfolded")
  @Config(qualifiers = FOLDED) @Test fun sortFolded() = sort("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun sortPhoneLand() = sort("phone_land")

  @Composable private fun World(s: Season) { val m = WorldModel(); val px = with(androidx.compose.ui.platform.LocalDensity.current) { 80.dp.toPx() }
    Canvas(Modifier.fillMaxSize()) { m.setup(size.width, size.height, px, Mode.TILES.toSet(), null); drawWorld(m, 7f, s) } }
  @Test fun winter() = shot("world_winter") { World(Season.WINTER) }
  @Test fun autumn() = shot("world_autumn") { World(Season.AUTUMN) }
  @Test fun spring() = shot("world_spring") { World(Season.SPRING) }
  @Test fun summer() = shot("world_summer") { World(Season.SUMMER) }
  @Config(qualifiers = FOLDED) @Test fun winterFolded() = shot("world_winter_folded") { World(Season.WINTER) }

  private fun cards(n: String, a: Area) = shot("cards_${a}_$n") { val m = WorldModel(); val px = with(androidx.compose.ui.platform.LocalDensity.current) { 80.dp.toPx() }
    Canvas(Modifier.fillMaxSize()) { m.setup(size.width, size.height, px, Mode.TILES.toSet(), a); drawWorld(m, 7f, Season.WINTER) } }
  @Test fun cardsFair() = cards("unfolded", Area.FAIR)
  @Test fun cardsArt() = cards("unfolded", Area.ART)
  @Config(qualifiers = FOLDED) @Test fun cardsHome() = cards("folded", Area.HOME)
  private fun menu(n: String) = shot("menu_$n") { MenuScreen(Mode.TILES) {} }
  @Test fun menuUnfolded() = menu("unfolded")
  @Config(qualifiers = FOLDED) @Test fun menuFolded() = menu("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun menuPhoneLand() = menu("phone_land")

  /** A drawn stand-in, never a real photo. */
  @Test fun peekabooWithAFace() {
    val f = java.io.File(c.cacheDir, "face.png"); val b = android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(b).apply { drawColor(0xFFB9E2FF.toInt()); val p = android.graphics.Paint(1); p.color = 0xFFE8B48A.toInt(); drawCircle(150f, 160f, 100f, p); p.color = 0xFF222233.toInt(); drawCircle(115f, 140f, 11f, p); drawCircle(185f, 140f, 11f, p); drawArc(110f, 150f, 190f, 220f, 10f, 160f, false, p) }
    f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    Photos.reset(); Photos.add(c, listOf(android.net.Uri.fromFile(f)))
    try {
      rule.waitUntil(5000) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Photos.images.isNotEmpty() }
      val m = PeekModel(FakeSink(), Random(3), { Photos.images.size })
      shot("peek_closed", 2500) { PeekabooScreenFor(m) }
      val i = m.spots.indexOfFirst { it.face >= 0 }; assertTrue(i >= 0)
      rule.onRoot().performTouchInput { down(m.rects()[i].center); up(); down(m.rects()[(i + 1) % 4].center); up() }; rule.mainClock.advanceTimeBy(1500); save("peek_face")
    } finally { Photos.images.toList().forEach { it.first.delete() }; Photos.reset(); f.delete() }
  }

  @Test fun goodbyeOverAGame() = shot("goodbye", 5000) { FeedScreen(); GoodbyeOverlay(4f) }
  @Config(qualifiers = PHONE_LAND) @Test fun rest() = shot("rest_phone_land") { RestScreen() }
  @Config(qualifiers = FOLDED) @Test fun restFolded() = shot("rest_folded") { RestScreen() }

  @Config(qualifiers = FOLDED) @Test fun summary() {
    val d = java.time.LocalDate.now().toEpochDay()
    Prefs.playLog = PlayLog().add(d - 2, Mode.PAINT, 1500).add(d - 1, Mode.HIDE, 700).add(d, Mode.ANIMALS, 2400).add(d, Mode.WASH, 45).add(d, Mode.BALLPIT, 300).add(d, Mode.SORT, 120)
    shot("summary_folded") { PlaySummary(TextStyle(fontSize = 18.sp)) }
    rule.onNodeWithText("Animals").assertExists(); rule.onNodeWithText("Clear playtimes").performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(100)
    assertEquals(PlayLog(), Prefs.playLog); rule.onNodeWithText("Clear playtimes").assertDoesNotExist()
  }

  /** The whole way through: a one-minute session dims, then rests, and a parent's restart brings the picture back. */
  @Test fun theLastMinuteThroughTheApp() {
    PlayOptions.load(); PlayOptions.minutes = 1
    try {
      rule.mainClock.autoAdvance = false
      rule.setContent { Box(Modifier.fillMaxSize()) { App("SORT", onExit = {}) } }
      fun pass(s: Int) = repeat(s) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(1)); rule.mainClock.advanceTimeBy(1000) }
      pass(30); save("app_goodbye_30s"); assertTrue("music sinks: ${BgMusic.fade()}", BgMusic.fade() < 0.8f)
      pass(40); rule.onNodeWithText("Time for a little rest", substring = true).assertExists()
      assertTrue("minutes were counted", Prefs.playLog.days.values.sumOf { it[Mode.SORT] ?: 0 } > 20)
    } finally { PlayOptions.minutes = 0; BgMusic.setFade(1f) }
  }
}
