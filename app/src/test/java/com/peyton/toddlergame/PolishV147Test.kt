package com.peyton.toddlergame

import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowMediaPlayer
import java.io.File

/** The bug pass after v14.6: sideways photos, music in voice recordings, the PIN pad, the screen that never slept, the covered dog. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h797dp-port-xxhdpi")
class PolishV147Test {
  @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun reset() { Prefs.init(c); Prefs.sp!!.edit().clear().commit(); PlayOptions.load(); Photos.reset() }
  @After fun tearDown() { BgMusic.hold(false); BgMusic.resume(); BgMusic.stop(); Prefs.sp!!.edit().clear().commit(); PlayOptions.load(); Photos.reset(); File(c.filesDir, "photos").deleteRecursively() }

  // ---- photos
  /** A 3x2 picture with one marked pixel (top left), so each EXIF turn can be checked by where the mark ends up. */
  private fun mark() = Bitmap.createBitmap(3, 2, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF000000.toInt()); setPixel(0, 0, 0xFFFFFFFF.toInt()) }
  @Test fun everyCameraOrientationIsTurnedUpright() {
    val want = mapOf(1 to Triple(3, 0, 0), 2 to Triple(3, 2, 0), 3 to Triple(3, 2, 1), 4 to Triple(3, 0, 1), 5 to Triple(2, 0, 0), 6 to Triple(2, 1, 0), 7 to Triple(2, 1, 2), 8 to Triple(2, 0, 2), 0 to Triple(3, 0, 0))
    for ((o, e) in want) { val b = Photos.upright(mark(), o)
      assertEquals("width for $o", e.first, b.width); assertEquals("mark for $o", 0xFFFFFFFF.toInt(), b.getPixel(e.second, e.third)) }
  }
  @Test fun aPortraitPhonePhotoIsKeptUpright() {
    val src = File(c.cacheDir, "portrait.jpg"); src.outputStream().use { Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
    ExifInterface(src.path).apply { setAttribute(ExifInterface.TAG_ORIENTATION, "6"); saveAttributes() }
    assertEquals(6, src.inputStream().use(Photos::orientation))
    Photos.add(c, listOf(android.net.Uri.fromFile(src)))
    rule.waitUntil(5000) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Photos.images.isNotEmpty() }
    val (_, img) = Photos.images.single()
    assertEquals("upright: taller than wide", 32 to 64, img.width to img.height)
    Photos.reset(); Photos.load(c); assertEquals("and saved that way", 32 to 64, Photos.images.single().second.let { it.width to it.height })
  }
  @Test fun aFileWithoutCameraDataIsLeftAlone() { val b = mark(); assertSame(b, Photos.upright(b, Photos.orientation("nope".byteInputStream()))) }

  // ---- music while recording
  @Test fun musicStaysSilentUntilTheRecordingIsOver() {
    ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(60_000, 0) }
    BgMusic.resume(); BgMusic.play(c, MusicPick("music_menu", 0.5f, 0.8f)); assertTrue(BgMusic.isPlaying())
    BgMusic.hold(true); assertFalse(BgMusic.isPlaying())
    BgMusic.play(c, MusicPick("music_balloons", 0.5f, 0.8f)); BgMusic.pause(); BgMusic.resume()
    assertFalse("a new track or a pause and resume doesn't break the silence", BgMusic.isPlaying())
    BgMusic.hold(false); assertTrue("back on afterwards", BgMusic.isPlaying())
    BgMusic.stop(); BgMusic.hold(true); BgMusic.hold(false); assertFalse("nothing to bring back", BgMusic.isPlaying())
  }

  // ---- PIN pad
  @Test fun aMissBetweenTwoKeysDoesNotCloseThePinPad() {
    var closed = 0; rule.setContent { ParentGate({ closed++ }, {}) }
    val title = rule.onNodeWithText("Parent PIN"); title.performTouchInput { click(center) }
    val a = rule.onNodeWithText("1").fetchSemanticsNode().boundsInRoot; val b = rule.onNodeWithText("5").fetchSemanticsNode().boundsInRoot
    rule.onRoot().performTouchInput { click(Offset((a.right + b.left) / 2, (a.bottom + b.top) / 2)) }
    assertEquals(0, closed)
    rule.onRoot().performTouchInput { click(Offset(8f, 8f)) }; assertEquals("outside still closes it", 1, closed)
  }

  // ---- the screen may sleep
  private fun keptOn() = rule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
  @Test fun theScreenMaySleepWhenNobodyPlaysAndATouchKeepsItOnAgain() {
    val touched = booleanArrayOf(false); lateinit var awake: MutableState<Boolean>
    rule.mainClock.autoAdvance = false
    rule.setContent { awake = rememberAwake(touched) }
    rule.mainClock.advanceTimeBy(4 * 60_000L + 500); assertTrue(awake.value)
    touched[0] = true; rule.mainClock.advanceTimeBy(4 * 60_000L); assertTrue("a touch starts the wait over", awake.value)
    rule.mainClock.advanceTimeBy(3 * 60_000L); assertFalse("nobody there: the phone may sleep", awake.value)
    rule.runOnUiThread { awake.value = true }; rule.mainClock.advanceTimeBy(60_000L); assertTrue(awake.value)
  }
  @Test fun theAppHandsTheScreenBackAndTakesItAgain() {
    Awake.apply(rule.activity.window, true); assertTrue(keptOn()); Awake.apply(rule.activity.window, false); assertFalse(keptOn())
    rule.mainClock.autoAdvance = false   // the app never stops moving
    rule.setContent { Box(Modifier.fillMaxSize()) { App("ANIMALS", onExit = {}) } }
    rule.mainClock.advanceTimeBy(200); assertTrue("on while playing", keptOn())
  }

  // ---- nothing under the home button
  private val screens = listOf(411f to 797f, 797f to 411f, 841f to 701f, 701f to 841f, 393f to 851f, 851f to 393f)
  @Test fun noAnimalSitsUnderTheHomeButton() {
    for ((wd, hd) in screens) { val d = 3f; val m = AnimalsModel(FakeSink()); m.w = wd * d; m.h = hd * d; m.corner = Layout.HOME_DP * d
      val home = Rect(22 * d, 22 * d, Layout.HOME_DP * d, Layout.HOME_DP * d); val rs = m.rects()
      assertEquals(18, rs.size)
      rs.forEach { assertFalse("$wd x $hd $it", it.overlaps(home)); assertTrue("90 dp or more: ${it.width / d}", it.width >= 90 * d)
        assertTrue(it.left >= 0 && it.top >= 0 && it.right <= m.w + 0.5f && it.bottom <= m.h + 0.5f) } }
  }
  @Test fun familyFacesMakeRoomForTheHomeButtonOnlyWhileTheyStayBigEnough() {
    for ((wd, hd) in screens) for (n in 1..Photos.MAX) { val d = 3f
      val plain = FamilyBoard(FakeSink()) { null }.apply { setup(n, wd * d, hd * d) }
      val b = FamilyBoard(FakeSink()) { null }.apply { setup(n, wd * d, hd * d, Layout.HOME_DP * d, 90 * d) }
      assertEquals(n, b.rects.size)
      assertTrue("$wd x $hd, $n faces: ${b.rects[0].width / d}", b.rects[0].width >= min(90f * d, plain.rects[0].width) - 0.5f)
      b.rects.forEach { assertTrue(it.right <= wd * d + 0.5f && it.bottom <= hd * d + 0.5f) } }
  }
  private fun min(a: Float, b: Float) = kotlin.math.min(a, b)

  // ---- drums
  @Test fun foldedDrumsAreBigAndDoNotOverlap() {
    val d = 3f; val m = DrumModel(FakeSink()); m.w = 411 * d; m.h = 797 * d; val ds = m.drums()
    ds.forEach { (c, r) -> assertTrue("${2 * r / d} dp", 2 * r >= 120 * d); assertTrue(c.x - r >= 0 && c.x + r <= m.w && c.y + r <= m.h && c.y - r * 0.8f >= m.echoPad().bottom) }
    for (i in 0..3) for (j in i + 1..3) { val (a, r) = ds[i]; val (b, q) = ds[j]; assertTrue("$i $j", (a - b).getDistance() > (r + q) * 0.95f) }
    val before = FakeSink(); val m2 = DrumModel(before); m2.w = m.w; m2.h = m.h
    for (i in 0..3) { m2.hit(1, ds[i].first, true); m2.up(1) }; assertEquals(listOf(Sfx.tom, Sfx.kick, Sfx.snare, Sfx.cymbal), before.plays.map { it.data })
  }

  // ---- sticker scene
  @Test fun theStickerSceneComesBackAndBadDataIsSkipped() {
    val items = listOf(Placed(Sticker.DOG, 0.5f, 0.25f), Placed(Sticker.entries.last(), 0.1f, 0.8f))
    assertEquals(true to items, Scene.decode(Scene.encode(true, items))); assertEquals(false to items, Scene.decode(Scene.encode(false, items)))
    assertEquals(false to emptyList<Placed>(), Scene.decode(""))
    assertEquals(listOf(items[0]), Scene.decode("night;DOG,0.5,0.25;NOPE,0.1,0.1;CAT,NaN,0.2;CAT,3,0.2;CAT;;").second)
    assertEquals(Scene.MAX, Scene.decode("day" + ";DOG,0.5,0.5".repeat(99)).second.size)
  }
}
