package com.peyton.toddlergame

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val FOLDED = "w411dp-h797dp-port-xxhdpi"

/** v13.9 review renders for Peyton, folded (outer screen) and unfolded (inner screen). REVIEW_V139=<dir> writes <dir>/<name>.png;
 *  skipped when unset, so the normal test run never writes outside the build. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class V139ShotsTest {
  @get:Rule val rule = createComposeRule()
  private val dir = System.getenv("REVIEW_V139")

  /** Balloons with a scripted model: each step runs [setup] then lets [ms] pass. */
  private fun balloonShot(name: String, vararg steps: Pair<(BalloonModel) -> Unit, Long>) {
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    val m = BalloonModel(FakeSink(), kotlin.random.Random(4), { Sfx.balloonPop }, stream = true, surpriseRnd = kotlin.random.Random(2))
    rule.setContent { Box(Modifier.fillMaxSize()) { BalloonsScreenFor(m) } }
    rule.mainClock.advanceTimeBy(2500)
    for ((setup, ms) in steps) { rule.runOnIdle { m.touched(); setup(m) }; rule.mainClock.advanceTimeBy(ms) }
    rule.onRoot().captureRoboImage("$dir/$name.png")
  }
  private val surprise: (BalloonModel) -> Unit = { m -> m.make(m.w * 0.55f, m.h * 0.45f, kind = BKind.ANIMAL) }
  private val popSurprise: (BalloonModel) -> Unit = { m -> m.balloons.first { it.kind == BKind.ANIMAL }.let { m.pop(it) } }

  @Test fun balloonSurpriseBeforeUnfolded() = balloonShot("1a_balloons_surprise_balloon_unfolded", surprise to 600L)
  @Test fun balloonRevealUnfolded() = balloonShot("1b_balloons_reveal_unfolded", surprise to 600L, popSurprise to 420L)
  @Test fun balloonParachuteUnfolded() = balloonShot("1c_balloons_reveal_then_parachute_unfolded", surprise to 600L, popSurprise to 2600L)
  @Config(qualifiers = FOLDED) @Test fun balloonRevealFolded() = balloonShot("1d_balloons_reveal_folded", surprise to 600L, popSurprise to 420L)

  /** Bedtime: [late] = fraction of the night already gone; [taps] = soft twinkles just made. */
  private fun bedtimeShot(name: String, late: Float, taps: List<Pair<Float, Float>>) {
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    val m = BedtimeModel(10, FakeSink(), kotlin.random.Random(5))
    var k = 0f; while (k < late * m.total) { m.step(0.1f); k += 0.1f }
    rule.setContent { Box(Modifier.fillMaxSize()) { BedtimeScreenFor(m) } }
    rule.mainClock.advanceTimeBy(800)
    rule.runOnIdle { for ((x, y) in taps) m.tap(androidx.compose.ui.geometry.Offset(x * m.w, y * m.h)) }
    rule.mainClock.advanceTimeBy(400)
    rule.onRoot().captureRoboImage("$dir/$name.png")
  }
  private val twinkleTaps = listOf(0.2f to 0.3f, 0.45f to 0.45f, 0.62f to 0.25f)
  @Test fun bedtimeStartUnfolded() = bedtimeShot("4a_bedtime_start_with_twinkles_unfolded", 0f, twinkleTaps)
  @Test fun bedtimeLateUnfolded() = bedtimeShot("4b_bedtime_winding_down_90pct_unfolded", 0.9f, listOf(0.4f to 0.35f))
  @Config(qualifiers = FOLDED) @Test fun bedtimeStartFolded() = bedtimeShot("4c_bedtime_start_with_twinkles_folded", 0f, twinkleTaps)
  @Config(qualifiers = FOLDED) @Test fun bedtimeLateFolded() = bedtimeShot("4d_bedtime_winding_down_90pct_folded", 0.9f, emptyList())

  /** The menu with every tile, so the new tiles can be checked for size and fit. */
  private fun menuShot(name: String) {
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    Prefs.init(androidx.test.core.app.ApplicationProvider.getApplicationContext()); Prefs.enabled = Mode.TILES.toSet()
    rule.setContent { Box(Modifier.fillMaxSize()) { App("MENU", onExit = {}) } }
    rule.mainClock.advanceTimeBy(1500)
    rule.onRoot().captureRoboImage("$dir/$name.png")
  }
  @Test fun menuUnfolded() = menuShot("0a_menu_all_tiles_unfolded")
  @Config(qualifiers = FOLDED) @Test fun menuFolded() = menuShot("0b_menu_all_tiles_folded")

  /** Where's the cow?: [setup] runs on the model once it has a size, then [ms] pass. */
  private fun whereShot(name: String, rounds: Int = 0, ms: Long = 300, setup: (WhereModel) -> Unit = {}) {
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    val sink = FakeSink().apply { clipsAvailable += AnimalSounds.PROMPTS.values + AnimalSounds.YAY }
    val m = WhereModel(sink, kotlin.random.Random(9))
    rule.setContent { Box(Modifier.fillMaxSize()) { WhereScreenFor(m) } }
    rule.mainClock.advanceTimeBy(1500)
    repeat(rounds) { rule.runOnIdle { m.touch(m.rects[m.choices.indexOf(m.target)].center) }; rule.mainClock.advanceTimeBy(5000) }
    rule.runOnIdle { setup(m) }
    rule.mainClock.advanceTimeBy(ms)
    rule.onRoot().captureRoboImage("$dir/$name.png")
  }
  private val tapWrong: (WhereModel) -> Unit = { m -> m.touch(m.rects[m.choices.indexOfFirst { it != m.target }].center) }
  private val tapRight: (WhereModel) -> Unit = { m -> m.touch(m.rects[m.choices.indexOf(m.target)].center) }
  @Test fun whereAskingUnfolded() = whereShot("5a_where_asking_3_animals_unfolded", ms = 100)
  @Test fun whereWrongUnfolded() = whereShot("5b_where_wrong_tap_wiggles_and_talks_unfolded", ms = 150, setup = tapWrong)
  @Test fun whereFoundUnfolded() = whereShot("5c_where_found_celebrates_unfolded", ms = 450, setup = tapRight)
  @Test fun whereHintUnfolded() = whereShot("5d_where_quiet_hint_glow_unfolded", ms = 8000)
  @Test fun whereFourUnfolded() = whereShot("5e_where_4_animals_later_unfolded", rounds = 3, ms = 100)
  @Config(qualifiers = FOLDED) @Test fun whereAskingFolded() = whereShot("5f_where_asking_3_animals_folded", ms = 100)
  @Config(qualifiers = FOLDED) @Test fun whereFoundFolded() = whereShot("5g_where_found_celebrates_folded", ms = 450, setup = tapRight)
  @Config(qualifiers = FOLDED) @Test fun whereFourFolded() = whereShot("5h_where_4_animals_later_folded", rounds = 3, ms = 100)

  /** Test-only stand-in "photos": drawn cartoon faces in flat colours (no real people in the public repo or the release). */
  private fun fakeFaces(n: Int): List<Pair<java.io.File, androidx.compose.ui.graphics.ImageBitmap?>> = List(n) { i ->
    val b = android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888); val cv = android.graphics.Canvas(b); val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    b.eraseColor(listOf(0xFFBFE3FF, 0xFFFFE0B5, 0xFFD6F5C9, 0xFFF3D1FF, 0xFFFFD1D1, 0xFFE0E0FF)[i % 6].toInt())
    pt.color = listOf(0xFFFFD9B8, 0xFFE8B48A, 0xFFC68B5E, 0xFF8D5A3B)[i % 4].toInt(); cv.drawCircle(150f, 170f, 95f, pt)
    pt.color = listOf(0xFF4A3020, 0xFFE0B040, 0xFF202020, 0xFF9A4A20)[(i + 1) % 4].toInt(); cv.drawArc(55f, 60f, 245f, 200f, 180f, 180f, true, pt)
    pt.color = 0xFF2D2A4A.toInt(); cv.drawCircle(118f, 170f, 10f, pt); cv.drawCircle(182f, 170f, 10f, pt)
    pt.style = android.graphics.Paint.Style.STROKE; pt.strokeWidth = 8f; cv.drawArc(115f, 185f, 185f, 235f, 20f, 140f, false, pt)
    java.io.File("face$i.jpg") to b.asImageBitmap()
  } + (if (n >= 5) listOf<Pair<java.io.File, androidx.compose.ui.graphics.ImageBitmap?>>(java.io.File("broken.jpg") to null) else emptyList())

  private fun familyShot(name: String, n: Int, tapIndex: Int? = null, voiced: Boolean = true) {
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    val faces = fakeFaces(n)
    val b = FamilyBoard(FakeSink()) { if (voiced) 2f else null }
    rule.setContent { Box(Modifier.fillMaxSize()) { FamilyScreenFor(b, faces) } }
    rule.mainClock.advanceTimeBy(800)
    tapIndex?.let { i -> rule.runOnIdle { b.tap(b.rects[i].center) }; rule.mainClock.advanceTimeBy(250) }
    rule.onRoot().captureRoboImage("$dir/$name.png")
  }
  @Test fun familyEmptyUnfolded() = familyShot("6a_family_empty_state_unfolded", 0)
  @Test fun familyBoardUnfolded() = familyShot("6b_family_board_6_faces_one_talking_unfolded", 5, tapIndex = 1)
  @Test fun familyBoardNoVoiceUnfolded() = familyShot("6c_family_face_without_voice_bounces_unfolded", 3, tapIndex = 0, voiced = false)
  @Config(qualifiers = FOLDED) @Test fun familyEmptyFolded() = familyShot("6d_family_empty_state_folded", 0)
  @Config(qualifiers = FOLDED) @Test fun familyBoardFolded() = familyShot("6e_family_board_6_faces_one_talking_folded", 5, tapIndex = 2)

  /** Parent settings with drawn stand-in photos saved to app storage, one with a voice. */
  private fun familySettingsShot(name: String) {
    Assume.assumeTrue(dir != null)
    val c = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    Prefs.init(c); Photos.reset(); val st = FamilyStore(c.filesDir); st.photos.deleteRecursively(); st.voices.deleteRecursively(); st.photos.mkdirs()
    fakeFaces(3).forEachIndexed { i, (_, img) -> val f = java.io.File(st.photos, "p$i.jpg"); f.outputStream().use { img!!.asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }; f.setLastModified(1_000_000L + i * 1000) }
    st.voices.mkdirs(); java.io.File(st.voices, "p0.m4a").writeBytes(ByteArray(4000))
    Photos.load(c)
    rule.mainClock.autoAdvance = false
    rule.setContent { Box(Modifier.fillMaxSize()) { App("SETTINGS", onExit = {}) } }
    rule.mainClock.advanceTimeBy(1000)
    rule.onNodeWithText("Kid lock (pin app to screen)").performScrollTo(); rule.mainClock.advanceTimeBy(600)   // just below the family row
    rule.onRoot().captureRoboImage("$dir/$name.png")
    Photos.reset(); st.photos.deleteRecursively(); st.voices.deleteRecursively()
  }
  @Test fun familySettingsUnfolded() = familySettingsShot("6f_family_parent_settings_photos_and_voices_unfolded")
  @Config(qualifiers = FOLDED) @Test fun familySettingsFolded() = familySettingsShot("6g_family_parent_settings_photos_and_voices_folded")
}
