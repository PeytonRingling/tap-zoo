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

/** Renders of v15 (screens/v150). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class V15ShotsTest {
  @get:Rule val rule = createComposeRule()
  private val out = (System.getProperty("screens.dir") ?: "../screens") + "/v150"
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c); PlayOptions.load(); Photos.reset() }
  @After fun clean() { Tabletop.split = null; SettingsPage.now = SettingsPage.PLAY; Kids.choose(c, 0); Prefs.base!!.edit().clear().commit(); Kids.load(); Prefs.view(); PlayOptions.load(); Birthdays.load(); Photos.reset(); Paintings.reset(); c.filesDir.deleteRecursively(); settle() }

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

  private fun phone(n: String) { family(2); val m = PhoneModel(FakeSink(), Random(4)) { 3f }; shot("phone_$n") { PhoneScreenFor(m, Photos.images.map { it.second }) }
    tap(m.rects[m.callers.indexOfFirst { it.critter == null }].center, 700); save("phone_ring_$n"); rule.mainClock.advanceTimeBy(1600); save("phone_talk_$n"); tap(m.red.center); rule.mainClock.advanceTimeBy(13000); save("phone_called_$n") }
  @Test fun phoneUnfolded() = phone("unfolded")
  @Config(qualifiers = FOLDED) @Test fun phoneFolded() = phone("folded")

  private fun puzzle(n: String) { val m = PuzzleModel(6, FakeSink(), Random(4)); val art = List(6) { puzzleFriend(Critter.entries[it * 2]) }; shot("puzzle_$n") { PuzzleScreenFor(m) { art[it] } }
    fun solve(k: Int) { for (q in m.pieces.take(k)) rule.onRoot().performTouchInput { down(Offset(q.x, q.y)); moveTo(m.cell(q.cell).center); up() } }
    repeat(4) { solve(9); rule.mainClock.advanceTimeBy(3000) }; solve(1); rule.mainClock.advanceTimeBy(600); save("puzzle4_$n"); solve(9); rule.mainClock.advanceTimeBy(700); save("puzzle_done_$n") }
  @Test fun puzzleUnfolded() = puzzle("unfolded")
  @Config(qualifiers = FOLDED) @Test fun puzzleFolded() = puzzle("folded")

  private fun care(n: String) { val m = CareModel(FakeSink(), Random(4)); shot("care_$n") { CareScreenFor(m) }; tap(m.choice(0).center, 100); repeat(400) { m.step(0.1f) }; rule.mainClock.advanceTimeBy(200); save("care_teeth_$n"); repeat(810) { m.step(0.1f) }; rule.mainClock.advanceTimeBy(500); save("care_done_$n")
    repeat(60) { m.step(0.1f) }; tap(m.choice(1).center, 1000); save("care_wet_$n"); repeat(80) { m.step(0.1f) }; rule.mainClock.advanceTimeBy(200); save("care_soap_$n"); repeat(210) { m.step(0.1f) }; rule.mainClock.advanceTimeBy(100); save("care_dry_$n") }
  @Test fun careUnfolded() = care("unfolded")
  @Config(qualifiers = FOLDED) @Test fun careFolded() = care("folded")

  private fun parrot(n: String) { val m = ParrotModel(FakeSink()); shot("parrot_$n") { ParrotScreenFor(m, true) { 0.6f } }; tap(m.toys[1].center, 200); tap(m.toys[2].center, 2600); save("parrot_talk_$n") }
  @Test fun parrotUnfolded() = parrot("unfolded")
  @Config(qualifiers = FOLDED) @Test fun parrotFolded() = parrot("folded")

  private fun tea(n: String) { val m = TeaModel(FakeSink(), Random(4)); shot("tea_$n") { TeaScreenFor(m) }; tap(m.cup(1), 1500); tap(m.cup(2), 1500); tap(m.cup(0), 700); save("tea_pour_$n"); rule.mainClock.advanceTimeBy(700); repeat(3) { tap(m.cake, 250) }; rule.mainClock.advanceTimeBy(400); tap(m.cup(2), 450); save("tea_sip_$n") }
  @Test fun teaUnfolded() = tea("unfolded")
  @Config(qualifiers = FOLDED) @Test fun teaFolded() = tea("folded")

  private fun cake(n: String, k: Int) { val m = CakeModel(k, FakeSink()); val f = face(1).asImageBitmap(); shot("cake_$n") { CakeScreenFor(m) { f } }; tap(m.flame(0), 200); save("cake_one_$n"); for (i in 1 until k) tap(m.flame(i), 60); rule.mainClock.advanceTimeBy(900); save("cake_party_$n") }
  @Test fun cakeUnfolded() = cake("unfolded", 3)
  @Config(qualifiers = FOLDED) @Test fun cakeFolded() = cake("folded", 5)
  @Config(qualifiers = PHONE_LAND) @Test fun cakePhoneLand() = cake("phone_land", 2)

  private fun world(n: String, birthday: Boolean) { if (birthday) { val d = LocalDate.now(); Birthdays.save(listOf(Birthday("Oma", d.monthValue, d.dayOfMonth))) }; val m = WorldModel()
    shot("world_$n") { WorldScreenFor(m, Mode.TILES.toSet(), null, onFocus = {}, onPick = {}, sink = FakeSink()) } }
  @Test fun worldUnfolded() = world("unfolded", false)
  @Config(qualifiers = FOLDED) @Test fun worldFolded() = world("folded", false)
  @Test fun worldBirthday() = world("birthday_unfolded", true)
  @Config(qualifiers = FOLDED) @Test fun worldBirthdayFolded() = world("birthday_folded", true)
  @Config(qualifiers = PHONE_LAND) @Test fun worldPhoneLand() = world("birthday_phone_land", true)
  private fun menu(n: String) { shot("menu_$n") { MenuScreen(Mode.TILES) {} }; val s = size; val m = MenuModel().apply { w = s.width.toFloat(); h = s.height.toFloat(); gear = 240f }; val k = MenuModel.onPage(Mode.TILES, 0).size; tap(m.rects(k + 1)[k].center, 900); save("menu2_$n") }
  @Test fun menuUnfolded() = menu("unfolded")
  @Config(qualifiers = FOLDED) @Test fun menuFolded() = menu("folded")
  @Config(qualifiers = PHONE_LAND) @Test fun menuPhoneLand() = menu("phone_land")

  private fun kids(n: String) { family(2); Kids.setTwo(c, true); Kids.setFace(0, "0.jpg"); shot("kids_$n") { App(null, onExit = {}) }; tap(Offset(size.width * 0.1f, size.height * 0.1f), 900); save("kids_home_$n") }
  @Test fun kidsUnfolded() = kids("unfolded")
  @Config(qualifiers = FOLDED) @Test fun kidsFolded() = kids("folded")

  private fun table(n: String, mode: String) { shot("table_$n", 200) { App(mode, onExit = {}) }; Tabletop.split = 1262f; rule.waitForIdle(); rule.mainClock.advanceTimeBy(900); tap(Offset(size.width * 0.75f, size.height * 0.75f), 200); save("table_$n") }
  @Config(qualifiers = TABLE) @Test fun tableFireworks() = table("bubbles", "BUBBLES")
  @Config(qualifiers = TABLE) @Test fun tableTea() = table("tea", "TEA")
  @Config(qualifiers = TABLE) @Test fun tableWorld() = table("world", "WORLD")
  @Config(qualifiers = TABLE) @Test fun tableBed() = table("bed", "BEDTIME")
  @Config(qualifiers = TABLE) @Test fun tablePaint() { shot("table_paint", 200) { App("PAINT", onExit = {}) }; Tabletop.split = 1262f; rule.waitForIdle(); rule.mainClock.advanceTimeBy(900)
    for (k in 0..2) { rule.onRoot().performTouchInput { down(Offset(500f, 1500f + k * 260f)); for (i in 1..20) moveTo(Offset(500f + i * 55f, 1500f + k * 260f + 90f * kotlin.math.sin(i * 0.6f))); up() }; rule.mainClock.advanceTimeBy(60) }; save("table_paint") }

  private fun settings(n: String, p: SettingsPage) { family(2); if (p == SettingsPage.FAMILY) { Kids.setTwo(c, true); Birthdays.save(listOf(Birthday("Oma", 5, 9), Birthday("Mia", 9, 30, 2))) }; SettingsPage.now = p; shot("settings_${p.name.lowercase()}_$n", 900) { App("SETTINGS", onExit = {}) } }
  @Test fun setPlay() = settings("unfolded", SettingsPage.PLAY)
  @Test fun setSound() = settings("unfolded", SettingsPage.SOUND)
  @Test fun setTime() = settings("unfolded", SettingsPage.TIME)
  @Config(qualifiers = FOLDED) @Test fun setPlayFolded() = settings("folded", SettingsPage.PLAY)
  @Config(qualifiers = FOLDED) @Test fun setSoundFolded() = settings("folded", SettingsPage.SOUND)
  @Config(qualifiers = FOLDED) @Test fun setTimeFolded() = settings("folded", SettingsPage.TIME)
  @Config(qualifiers = FOLDED) @Test fun setPhoneFolded() = settings("folded", SettingsPage.PHONE)
  @Config(qualifiers = PHONE_LAND) @Test fun setFamilyPhoneLand() = settings("phone_land", SettingsPage.FAMILY)
  @Config(qualifiers = "w411dp-h3600dp-port-hdpi") @Test fun setFamilyLong() = settings("long", SettingsPage.FAMILY)
  @Config(qualifiers = "w411dp-h2600dp-port-hdpi") @Test fun setPlayLong() = settings("long", SettingsPage.PLAY)
}
