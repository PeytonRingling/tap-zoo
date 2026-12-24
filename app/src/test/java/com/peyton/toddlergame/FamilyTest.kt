package com.peyton.toddlergame

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** v13.9 Family voices: app-private photos + one voice each, a mic flow with a graceful denial path, a board where a tap always
 *  answers (voice, or chime when there's none or it can't play), deletion that takes the voice with it, and an empty state. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class FamilyTest {
  @get:Rule val rule = createComposeRule()
  private val c = ApplicationProvider.getApplicationContext<Context>()
  private lateinit var store: FamilyStore

  @Before fun setUp() { Prefs.init(c); Photos.reset(); store = FamilyStore(c.filesDir); store.photos.deleteRecursively(); store.voices.deleteRecursively() }
  @After fun tearDown() { Photos.reset(); store.photos.deleteRecursively(); store.voices.deleteRecursively() }

  private fun photo(name: String, ok: Boolean = true): File {
    store.photos.mkdirs(); val f = File(store.photos, "$name.jpg")
    if (ok) f.outputStream().use { Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF88AAFF.toInt()) }.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    else f.writeText("not a picture")
    return f
  }
  private fun voice(p: File, bytes: Int = 4000) = store.voiceFor(p).apply { parentFile!!.mkdirs(); writeBytes(ByteArray(bytes)) }
  private fun tmp(p: File, bytes: Int) = store.tmpFor(p).apply { parentFile!!.mkdirs(); writeBytes(ByteArray(bytes)) }

  @Test fun voicesAreNamedAfterTheirPhotoAndStayPrivate() {
    val p = photo("a"); assertFalse(store.hasVoice(p))
    voice(p); assertTrue(store.hasVoice(p))
    assertTrue("app-private storage", store.voiceFor(p).canonicalPath.startsWith(c.filesDir.canonicalPath))
    assertEquals("a.m4a", store.voiceFor(p).name)
  }

  @Test fun aRealTakeReplacesTheVoiceAndAFailedOneKeepsTheOld() {
    val p = photo("a"); voice(p, 5000)
    tmp(p, 200); assertEquals(TakeResult.SHORT, store.commit(p)); assertEquals("old voice kept", 5000L, store.voiceFor(p).length()); assertFalse(store.tmpFor(p).exists())
    assertEquals(TakeResult.STORAGE, store.commit(p))
    tmp(p, 9000); assertEquals(TakeResult.SAVED, store.commit(p)); assertEquals(9000L, store.voiceFor(p).length()); assertFalse(store.tmpFor(p).exists())
    assertFalse("an empty voice file doesn't count", store.hasVoice(photo("b").also { voice(it, 10) }))
  }

  @Test fun backgroundPhotoLoadKeepsVoicesAndDoesNotDuplicateFaces() {
    val good = photo("ok")
    val broken = photo("broken", false)
    voice(broken)
    kotlinx.coroutines.runBlocking { Photos.loadAsync(c); Photos.loadAsync(c) }
    assertEquals(good, Photos.images.single().first)
    assertEquals(broken, Photos.broken.single())
    assertTrue(store.hasVoice(broken))
  }

  @Test fun archiveAddsNamedCopiesWithoutReplacingTheOriginal() {
    val original = photo("saved")
    voice(original)
    Prefs.sp!!.edit().putString(nameKey(original), "Friend").apply()
    val bytes = java.io.ByteArrayOutputStream()
    Memories.export(Memories.Places(store), mapOf("" to listOf(original)), bytes)
    assertEquals(Memories.Restored(1, 0), Memories.restore(Memories.Places(store), bytes.toByteArray().inputStream()))
    val copy = store.photos.listFiles()!!.single { it != original }
    assertEquals("Friend", faceName(copy))
    assertTrue(store.hasVoice(original) && store.hasVoice(copy))
  }

  @Test fun damagedPhotoRestoresAsPlaceholderWithVoiceAlongsideGoodPhoto() {
    val good = photo("good")
    val broken = photo("broken", false)
    voice(broken).writeBytes(ByteArray(4000) { 42 })
    Prefs.sp!!.edit().putString(nameKey(broken), "Friend").apply()
    val bytes = java.io.ByteArrayOutputStream()
    Memories.export(Memories.Places(store), mapOf("" to listOf(good, broken)), bytes)
    store.removePhoto(good); store.removePhoto(broken)
    val result = Memories.restore(Memories.Places(store), bytes.toByteArray().inputStream())
    assertEquals(Memories.Restored(2, 1), result)
    assertTrue(result.summary().contains("placeholder"))
    Photos.load(c)
    assertEquals(1, Photos.images.size)
    val placeholder = Photos.broken.single()
    assertEquals("Friend", faceName(placeholder))
    assertArrayEquals(ByteArray(4000) { 42 }, store.voiceFor(placeholder).readBytes())
  }

  @Test fun rejectsUnexpectedArchivePaths() {
    val bytes = java.io.ByteArrayOutputStream()
    java.util.zip.ZipOutputStream(bytes).use { zip ->
      zip.putNextEntry(java.util.zip.ZipEntry("../not-a-face.jpg")); zip.write(1); zip.closeEntry()
    }
    assertThrows(IllegalArgumentException::class.java) { Memories.restore(Memories.Places(store), bytes.toByteArray().inputStream()) }
    assertTrue(store.photos.listFiles()!!.isEmpty())
  }

  @Test fun failedAtomicReplacementKeepsTheOriginal() {
    val p = photo("a")
    val original = voice(p, 5000)
    tmp(p, 9000)
    val failing = FamilyStore(c.filesDir) { _, _ -> throw java.io.IOException("move failed") }
    assertEquals(TakeResult.STORAGE, failing.commit(p))
    assertEquals(5000L, original.length())
    assertFalse(store.tmpFor(p).exists())
  }

  @Test fun failedPhotoListingDoesNotDeleteVoices() {
    val saved = voice(File(store.photos, "a.jpg"))
    store.photos.writeText("not a directory")
    assertEquals(0, store.cleanOrphans())
    assertTrue(saved.isFile)
  }

  @Test fun unavailableStorageIsReportedBeforeOpeningMic() {
    store.voices.writeText("not a directory")
    val recorder = VoiceRecorder(c, store)
    assertFalse(recorder.start(photo("a")) { fail("unexpected callback") })
    assertTrue(recorder.storageError)
    assertFalse(recorder.recording)
  }

  @Test fun lateTimeoutCannotFinishAnotherRecording() {
    class FakeRecorder { var stops = 0 }
    val old = FakeRecorder()
    val current = FakeRecorder()
    finishIfCurrent(old, current) { current.stops++ }
    assertEquals(0, current.stops)
    finishIfCurrent(current, current) { current.stops++ }
    assertEquals(1, current.stops)
  }

  @Test fun failedDeleteKeepsVoiceAndVisiblePhoto() {
    val p = photo("keep")
    val saved = voice(p)
    Photos.load(c)
    val undeletable = object : File(p.path) { override fun delete() = false }
    assertFalse(Photos.remove(undeletable))
    assertTrue(saved.exists())
    assertEquals(listOf(p), Photos.images.map { it.first })
  }

  @Test fun deletingAPhotoDeletesItsVoiceAndOrphansAreCleanedUp() {
    val a = photo("a"); val b = photo("b"); voice(a); voice(b); tmp(b, 3000)
    File(store.voices, "gone.m4a").writeBytes(ByteArray(3000))
    Photos.load(c)
    assertFalse("orphan voice removed on load", File(store.voices, "gone.m4a").exists()); assertFalse("crash leftover removed", store.tmpFor(b).exists())
    assertTrue(store.hasVoice(a) && store.hasVoice(b))
    Photos.remove(a)
    assertFalse(a.exists()); assertFalse(store.voiceFor(a).exists()); assertTrue(store.hasVoice(b))
    assertEquals(listOf(b), Photos.images.map { it.first })
    assertEquals(0, FamilyStore(File(c.cacheDir, "nothing-here")).cleanOrphans())
  }

  @Test fun aCorruptPhotoIsAPlaceholderFaceNotACrash() {
    val good = photo("a"); val bad = photo("b", ok = false); voice(bad)
    Photos.load(c)
    assertEquals(listOf(good), Photos.images.map { it.first }); assertEquals(listOf(bad), Photos.broken.toList())
    assertEquals(listOf(good to true, bad to false), familyFaces().map { it.first to (it.second != null) })
    Photos.remove(bad); assertTrue(Photos.broken.isEmpty()); assertFalse(store.voiceFor(bad).exists())
  }

  @Test fun micPermissionStates() {
    assertEquals(Mic.GRANTED, Mic.state(granted = true, askedBefore = true, showRationale = false))
    assertEquals(Mic.ASK, Mic.state(false, askedBefore = false, showRationale = false))
    assertEquals(Mic.ASK_AGAIN, Mic.state(false, askedBefore = true, showRationale = true))
    assertEquals("denied for good", Mic.BLOCKED, Mic.state(false, askedBefore = true, showRationale = false))
    assertNull(Mic.GRANTED.hint); assertNull(Mic.ASK.hint)
    assertTrue(Mic.ASK_AGAIN.hint!!.contains("allow")); assertTrue(Mic.BLOCKED.hint!!.contains("Settings")); assertTrue("photos still work", Mic.BLOCKED.hint!!.contains("Photos"))
  }

  @Test fun aTapPlaysThatFacesVoiceOneAtATime() {
    val sink = FakeSink(); val played = ArrayList<Int>()
    val b = FamilyBoard(sink) { i -> played += i; 1.5f }.apply { setup(3, 2208f, 1840f) }
    b.tap(b.rects[1].center); assertEquals(listOf(1), played); assertEquals(1, b.speaking); assertTrue(sink.plays.isEmpty())
    b.tap(b.rects[2].center); assertEquals("the next face cuts in", 2, b.speaking)
    repeat(40) { b.step(0.05f) }; assertEquals("done talking", -1, b.speaking)
    b.tap(Offset(1f, 1f)); b.tap(Offset(Float.NaN, 3f)); assertEquals("gaps and bad points do nothing", listOf(1, 2), played)
  }

  @Test fun noVoiceOrABrokenOneStillAnswersWithAChime() {
    val sink = FakeSink()
    val b = FamilyBoard(sink) { i -> if (i == 0) null else throw IllegalStateException("bad file") }.apply { setup(2, 1080f, 2092f) }
    b.tap(b.rects[0].center); b.tap(b.rects[1].center)
    assertEquals(2, sink.plays.size); assertTrue(sink.plays.all { it.gain <= FamilyBoard.CHIME_GAIN }); assertEquals(-1, b.speaking)
    assertEquals("and a bounce", setOf(0, 1), b.bounceAt.keys)
  }

  @Test fun facesAreBigOnEveryScreenEvenWithTwenty() {
    for ((w, h) in listOf(2208f to 1840f, 1080f to 2092f)) for (n in listOf(1, 4, 7, 12, 20)) {
      val b = FamilyBoard(FakeSink()) { null }.apply { setup(n, w, h) }
      assertEquals(n, b.rects.size)
      assertTrue("$n faces on ${w}x$h: ${b.rects[0].width / 2.625f} dp", b.rects.all { it.width / 2.625f >= 90f && it.left >= 0 && it.right <= w && it.bottom <= h })
    }
    assertEquals("never more than the photo limit", Photos.MAX, FamilyBoard(FakeSink()) { null }.apply { setup(35, 2208f, 1840f) }.rects.size)
    val b = FamilyBoard(FakeSink()) { 1f }.apply { setup(0, 100f, 100f) }; assertTrue(b.rects.isEmpty()); b.tap(Offset(50f, 50f))
    b.setup(2, 0f, 0f); assertTrue("no size yet", b.rects.isEmpty())
  }

  @Test fun emptyFamilyTellsTheParentWhereToAddThem() {
    rule.mainClock.autoAdvance = false
    rule.setContent { Box(Modifier.fillMaxSize()) { App("FAMILY", onExit = {}) } }
    rule.mainClock.advanceTimeBy(1000)
    rule.onNodeWithTag("family_empty").assertIsDisplayed()
    rule.onNodeWithText("Add family photos and record their voices in Parent settings (the gear on the menu).").assertExists()
  }

  /** The settings panel scrolls inside a scrolling row, so taps go through the click action (what TalkBack does too). */
  private fun openSettingsWithAPhoto() {
    photo("a"); Photos.load(c); SettingsPage.now = SettingsPage.FAMILY
    rule.mainClock.autoAdvance = false
    rule.setContent { Box(Modifier.fillMaxSize()) { App("SETTINGS", onExit = {}) } }
    rule.mainClock.advanceTimeBy(1000)
    rule.onNodeWithTag("family_record").scrollIntoView(rule); rule.mainClock.advanceTimeBy(500)
    rule.onNodeWithTag("family_record").assert(hasText("● Record"))
  }

  /** Mic denied for good (asked before, and the system won't show the dialog again): explain, offer the app's settings, photos stay. */
  @Test fun settingsMicDeniedForGoodExplainsAndOffersAppSettings() {
    shadowOf(c as android.app.Application).denyPermissions(android.Manifest.permission.RECORD_AUDIO)
    Prefs.micAsked = true
    openSettingsWithAPhoto()
    rule.onNodeWithTag("family_record").performSemanticsAction(SemanticsActions.OnClick); rule.mainClock.advanceTimeBy(500)
    rule.onNodeWithText(Mic.BLOCKED.hint!!).assertExists()
    rule.onNodeWithText("Open app settings").assertExists()
    rule.onNodeWithTag("family_record").assert(hasText("● Record")); assertEquals("photos keep working", 1, Photos.images.size)
    assertFalse("nothing recorded", store.voices.listFiles()?.isNotEmpty() == true)
  }

  /** Mic allowed: Record turns into Stop; stopping straight away is "too short", nothing is kept and the parent is told. */
  @Test fun settingsRecordThenStopTooSoonKeepsNothing() {
    shadowOf(c as android.app.Application).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
    openSettingsWithAPhoto()
    rule.onNodeWithTag("family_record").performSemanticsAction(SemanticsActions.OnClick); rule.mainClock.advanceTimeBy(300)
    val started = rule.onAllNodesWithTag("family_note").fetchSemanticsNodes().isEmpty()
    if (started) {
      rule.onNodeWithTag("family_record").assert(hasText("■ Stop"))
      rule.onNodeWithTag("family_record").performSemanticsAction(SemanticsActions.OnClick); rule.mainClock.advanceTimeBy(300)
    }
    // either the take was too short, or (no mic in the test JVM) the mic couldn't start: both say so and keep nothing
    assertTrue(rule.onAllNodesWithTag("family_note").fetchSemanticsNodes().isNotEmpty())
    rule.onNodeWithTag("family_record").assert(hasText("● Record"))
    assertFalse(store.hasVoice(File(store.photos, "a.jpg"))); assertFalse(store.tmpFor(File(store.photos, "a.jpg")).exists())
  }
}
