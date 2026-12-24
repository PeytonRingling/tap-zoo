package com.peyton.toddlergame

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

private const val FOLDED = "w411dp-h797dp-port-xxhdpi"
private const val PHONE_LAND = "w851dp-h393dp-land-xxhdpi"
private const val TABLE = "w701dp-h841dp-port-xxhdpi"

/** Renders of v16 (screens/v160). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class V16ShotsTest {
  @get:Rule val rule = createComposeRule()
  private val out = (System.getProperty("screens.dir") ?: "../screens") + "/v160"
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c); PlayOptions.load(); Photos.reset() }
  @After fun clean() { Tabletop.split = null; Ease.phoneStill = false; SettingsPage.now = SettingsPage.PLAY; Kids.choose(c, 0); Prefs.base!!.edit().clear().commit(); Kids.load(); Prefs.view(); PlayOptions.load(); Birthdays.load(); Photos.reset(); Paintings.reset(); c.filesDir.deleteRecursively(); settle() }

  private fun shot(name: String, ms: Long = 600, content: @Composable () -> Unit) {
    rule.mainClock.autoAdvance = false; rule.setContent { Box(Modifier.fillMaxSize()) { content() } }; rule.mainClock.advanceTimeBy(ms); save(name) }
  private fun save(name: String) { rule.onRoot().captureRoboImage("$out/$name.png") }
  private fun tap(p: Offset, ms: Long = 300) { rule.onRoot().performTouchInput { down(p); up() }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(ms) }
  private val size get() = rule.onRoot().fetchSemanticsNode().size
  /** A drawn stand-in, never a real photo. */
  private fun face(i: Int): android.graphics.Bitmap { val b = android.graphics.Bitmap.createBitmap(400, 400, android.graphics.Bitmap.Config.ARGB_8888)
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(android.graphics.Canvas(b)), Size(400f, 400f)) {
      drawRect(Pal.vivid[(i * 4 + 3) % 9].lighten(0.6f)); drawCircle(Color(0xFFF2C79E), 120f, center); drawArc(Pal.vivid[i * 2 % 9].darken(0.3f), 180f, 180f, true, center - Offset(130f, 140f), Size(260f, 190f)); for (s in listOf(-1f, 1f)) drawCircle(Pal.ink, 12f, center + Offset(s * 42f, 8f)); drawArc(Pal.ink, 20f, 140f, false, center + Offset(-45f, -10f), Size(90f, 80f), style = androidx.compose.ui.graphics.drawscope.Stroke(9f)) }
    return b }
  private fun family(n: Int) { val st = FamilyStore(c.filesDir); st.photos.mkdirs(); st.voices.mkdirs(); for (i in 0 until n) { val f = File(st.photos, "$i.jpg"); f.outputStream().use { face(i).compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }; st.voiceFor(f).writeBytes(ByteArray(4000)); Prefs.sp!!.edit().putString(nameKey(f), listOf("Oma", "Opa", "Mia")[i % 3]).commit() }; Photos.load(c) }

  private fun memory(n: String) { val m = MemoryModel(FakeSink(), Random(4)); shot("memory_$n") { MemoryScreenFor(m) }; tap(m.rects[0].center, 250); save("memory_talk_$n"); tap(m.rects[1].center, 700); save("memory_open_$n")
    repeat(4) { rule.mainClock.advanceTimeBy(4500); val by = m.boxes.indices.groupBy { m.boxes[it].friend }.values.filter { it.size == 2 }; for (q in by) for (i in q) tap(m.rects[i].center, 100) }; rule.mainClock.advanceTimeBy(4500); val q = m.boxes.indices.groupBy { m.boxes[it].friend }.values.first { it.size == 2 }; for (i in q) tap(m.rects[i].center, 300); save("memory4_$n") }
  @Test fun memoryUnfolded() = memory("unfolded")
  @Config(qualifiers = FOLDED) @Test fun memoryFolded() = memory("folded")

  private fun faces(n: String, start: Int) { val m = FacesModel(1, FakeSink(), Random(start + 2)); val f = face(1).asImageBitmap(); shot("faces_$n") { FacesScreenFor(m) { f } }
    fun fill() { for (p in Feature.entries) { val b = m.bits.first { it.bit.part == p }; tap(m.place(b), 300) } }
    tap(m.place(m.bits.first { it.bit.part == Feature.EYES }), 600); save("faces_one_$n"); fill(); rule.mainClock.advanceTimeBy(900); save("faces_done_$n"); rule.mainClock.advanceTimeBy(6000); fill(); rule.mainClock.advanceTimeBy(700); save("faces_done2_$n"); rule.mainClock.advanceTimeBy(6000); fill(); rule.mainClock.advanceTimeBy(700); save("faces_photo_$n") }
  @Test fun facesUnfolded() = faces("unfolded", 1)
  @Config(qualifiers = FOLDED) @Test fun facesFolded() = faces("folded", 5)
  @Config(qualifiers = PHONE_LAND) @Test fun facesPhoneLand() = faces("phone_land", 9)

  private fun plants(n: String) { var day = 100L; val m = PlantModel("", FakeSink(), Random(4), { day }); shot("plants_$n") { PlantsScreenFor(m) }
    fun water(i: Int) = tap(Offset(m.pot(i).center.x, m.pot(i).top - 8f), 1600)
    for (i in 0..3) water(i); for (d in 0..3) { for (i in 0..3 - d) water(i); day++ }; water(0); for (i in 0..1) water(i); tap(Offset(m.pot(3).center.x, m.pot(3).top - 8f), 500); save("plants_grown_$n") }
  @Test fun plantsUnfolded() = plants("unfolded")
  @Config(qualifiers = FOLDED) @Test fun plantsFolded() = plants("folded")

  private fun post(n: String) { val m = PostModel(FakeSink(), Random(4)); shot("post_$n") { PostScreenFor(m) }; fun solve() { for (q in m.parcels.toList()) tap(Offset(q.x, q.y), 100) }; solve(); rule.mainClock.advanceTimeBy(900); save("post_done_$n"); repeat(3) { rule.mainClock.advanceTimeBy(3600); solve() }; rule.mainClock.advanceTimeBy(4300); tap(Offset(m.parcels[0].x, m.parcels[0].y), 1000); save("post4_$n") }
  @Test fun postUnfolded() = post("unfolded")
  @Config(qualifiers = FOLDED) @Test fun postFolded() = post("folded")

  private fun band(n: String) { val m = BandModel(2, FakeSink()) { 2f }; val f = List(2) { face(it).asImageBitmap() }; shot("band_$n") { BandScreenFor(m) { f[it] } }; for (i in listOf(0, 2, 3, 4)) tap(m.rects[i].center, 400); rule.mainClock.advanceTimeBy(1500); save("band_play_$n") }
  @Test fun bandUnfolded() = band("unfolded")
  @Config(qualifiers = FOLDED) @Test fun bandFolded() = band("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun bandPhoneLand() = band("phone_land")

  private fun wordBook(n: String) { val f = face(0).asImageBitmap(); val pages = listOf(WordPage("Oma", File("a"), null), WordPage("Dog", null, Critter.DOG), WordPage("Elephant", null, Critter.ELEPHANT)); val m = WordBookModel(3, FakeSink()) { _, _ -> 1f }
    shot("words_$n", 900) { WordBookScreenFor(m, pages) { f } }; tap(m.next.center, 250); save("words_turn_$n"); rule.mainClock.advanceTimeBy(700); save("words_dog_$n") }
  @Test fun wordsUnfolded() = wordBook("unfolded")
  @Config(qualifiers = FOLDED) @Test fun wordsFolded() = wordBook("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun wordsPhoneLand() = wordBook("phone_land")

  @Test fun icons() = shot("icons", 1500) { val time = rememberTicker(); androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { drawRect(Color(0xFFFFF7E8)); V16_NEW.forEachIndexed { i, mo -> val s = size.height / 2; val x = (i % 3 + 0.1f) * s * 1.2f; drawModeIcon(mo, androidx.compose.ui.geometry.Rect(x, (i / 3) * s + s * 0.05f, x + s * 0.9f, (i / 3) * s + s * 0.95f), time.value) } } }

  private fun holiday(n: String, vararg h: Holiday) = shot("holiday_${h.joinToString("_") { it.name.lowercase() }}_$n") { val time = rememberTicker(); androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { val m = WorldModel().also { it.setup(size.width, size.height, 80.dp.toPx(), Mode.TILES.toSet(), null) }; drawWorld(m, time.value, Season.SPRING, holidays = h.toList()) } }
  @Test fun xmas() = holiday("unfolded", Holiday.CHRISTMAS, Holiday.HANUKKAH)
  @Test fun lunar() = holiday("unfolded", Holiday.LUNAR)
  @Test fun newYear() = holiday("unfolded", Holiday.NEW_YEAR)
  @Test fun valentine() = holiday("unfolded", Holiday.VALENTINE)
  @Test fun eid() = holiday("unfolded", Holiday.EID)
  @Test fun easter() = holiday("unfolded", Holiday.EASTER)
  @Test fun halloween() = holiday("unfolded", Holiday.HALLOWEEN)
  @Test fun diwali() = holiday("unfolded", Holiday.DIWALI)
  @Test fun thanks() = holiday("unfolded", Holiday.THANKSGIVING)
  @Config(qualifiers = FOLDED) @Test fun halloweenFolded() = holiday("folded", Holiday.HALLOWEEN, Holiday.DIWALI)
  @Config(qualifiers = PHONE_LAND) @Test fun easterPhoneLand() = holiday("phone_land", Holiday.EASTER)

  /** As it is today, by the clock of this computer. */
  private fun today(n: String) { PlayOptions.few = false; PlayOptions.holidays = Holiday.entries.toSet(); Prefs.sp!!.edit().putInt("stars", 60).commit(); shot("world_today_$n") { App("WORLD", onExit = {}) } }
  @Test fun todayUnfolded() = today("unfolded")
  @Config(qualifiers = FOLDED) @Test fun todayFolded() = today("folded")

  private fun strong(n: String) { PlayOptions.contrast = true; PlayOptions.big = true; PlayOptions.lessMotion = true }
  @Test fun strongWorld() { strong("w"); shot("strong_world") { App("WORLD", onExit = {}) } }
  @Test fun strongMenu() { strong("m"); shot("strong_menu") { App("MENU", onExit = {}) } }
  @Test fun strongAnimals() { strong("a"); shot("strong_animals") { App("ANIMALS", onExit = {}) } }
  @Test fun strongBalloons() { strong("b"); shot("strong_balloons", 5000) { App("BALLOONS", onExit = {}) } }
  @Test fun strongSort() { strong("s"); shot("strong_sort") { App("SORT", onExit = {}) } }

  private fun settings(n: String) { Kids.setTwo(c, true); PlayOptions.age = Ages.TWO; PlayOptions.holidays = setOf(Holiday.CHRISTMAS); shot("settings_$n", 900) { App("SETTINGS", onExit = {}) } }
  @Config(qualifiers = "w411dp-h2900dp-port-hdpi") @Test fun setPlayLong() = settings("long")
  @Test fun setPlay() = settings("unfolded")

  /** Every game opens, draws and answers with every v16 switch on. */
  @Config(qualifiers = "w411dp-h797dp-port-mdpi") @Test fun everyGameWithEverythingOn() { strong("all"); PlayOptions.car = true; PlayOptions.age = Ages.THREE; var mode by mutableStateOf(Mode.TILES[0]); rule.mainClock.autoAdvance = false
    rule.setContent { key(mode) { App(mode.name, onExit = {}) } }
    for (m in Mode.TILES) { mode = m; rule.waitForIdle(); rule.mainClock.advanceTimeBy(700); for (k in 0..3) tap(Offset(size.width * (0.2f + 0.2f * k), size.height * (0.35f + 0.15f * (k % 4))), 150)
      save("strong/${m.name.lowercase()}") } }
}
