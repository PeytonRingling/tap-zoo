package com.peyton.toddlergame

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** v14 sticker book: big stickers on every screen, unlocked ones sing, locked ones only wiggle, pages turn with big arrows. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class BookTest {
  @get:Rule val rule = createComposeRule()
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c) }
  private val dp = 3f
  private val screens = listOf(841f to 701f, 411f to 797f, 360f to 740f, 851f to 393f, 701f to 841f)

  @Test fun stickersAndArrowsAreBigOnEveryScreen() {
    for ((w, h) in screens) {
      val m = BookModel(0, 0).apply { setup(w * dp, h * dp, 80f * dp) }
      assertEquals(4, m.pages); assertEquals(6, m.slots.size)
      for (r in m.slots) {
        assertTrue("${w}x$h sticker ${r.width / dp}", r.width >= 90 * dp)
        assertTrue("${w}x$h inside", r.left >= 0 && r.right <= m.w + 0.5f && r.bottom <= m.h + 0.5f && r.top >= 80 * dp - 0.5f)
        assertFalse(r.overlaps(m.prev)); assertFalse(r.overlaps(m.next))
      }
      for (a in listOf(m.prev, m.next)) { assertTrue("${w}x$h arrow ${a.width / dp}", a.width >= 90 * dp); assertTrue(a.left >= 0 && a.right <= m.w + 0.5f && a.bottom <= m.h + 0.5f) }
    }
  }

  @Test fun unlockedPlaysLockedWigglesArrowsTurnWithinTheBook() {
    val m = BookModel(stars = 4, seen = 0).apply { setup(841 * dp, 701 * dp, 80 * dp) }
    assertEquals(3, m.unlocked); assertEquals(0 until 3, m.fresh); assertEquals(0, m.page)
    val pg = m.onPage()
    assertEquals(BookTap.Play(Sticker.DOG), m.tap(pg[0].second.center))
    assertEquals(BookTap.Locked(Sticker.STAR), m.tap(pg[3].second.center))
    assertEquals("no page before the first", BookTap.Nothing, m.tap(m.prev.center))
    repeat(3) { assertEquals(BookTap.Page(it + 1), m.tap(m.next.center)) }
    assertEquals("no page after the last", BookTap.Nothing, m.tap(m.next.center))
    assertEquals(Sticker.entries.takeLast(6), m.onPage().map { it.first })
    assertEquals(BookTap.Page(2), m.tap(m.prev.center))
  }

  @Test fun badInputIsNothing() {
    val m = BookModel(-3, 99)
    assertEquals(BookTap.Nothing, m.tap(Offset(5f, 5f)))
    m.setup(0f, 0f, 0f); assertTrue(m.slots.isEmpty())
    m.setup(841 * dp, 701 * dp, 80 * dp)
    assertEquals(0, m.unlocked); assertTrue(m.fresh.isEmpty())
    assertEquals(BookTap.Nothing, m.tap(Offset(Float.NaN, 1f))); assertEquals(BookTap.Nothing, m.tap(Offset(-9f, -9f)))
    m.step(Float.NaN); m.step(-1f); assertTrue(m.t.isFinite())
  }

  @Test fun everyStickerHasASound() {
    for (s in Sticker.entries) { val f = FakeSink(); stickerSound(s, f); assertTrue("$s", f.plays.size + f.taps.size == 1) }
    val f = FakeSink(); stickerSound(Sticker.COW, f); assertEquals(listOf(Critter.COW to 0), f.taps)
  }

  @Test fun tappingOnScreenPlaysTheSticker() {
    rule.mainClock.autoAdvance = false
    val m = BookModel(30, 30); val sink = FakeSink()
    rule.setContent { Box(Modifier.fillMaxSize()) { BookScreenFor(m, sink) } }
    rule.mainClock.advanceTimeBy(300)
    val p = m.onPage()[2].second.center
    rule.onRoot().performTouchInput { down(p); up() }; rule.mainClock.advanceTimeBy(100)
    assertEquals(listOf(Critter.CAT to 0), sink.taps)
  }

  @Test fun openingTheBookMarksStickersSeen() {
    Prefs.saveStars(StarBank(stars = 5)); Prefs.stickersSeen = 1
    rule.mainClock.autoAdvance = false
    rule.setContent { Box(Modifier.fillMaxSize()) { App("BOOK", onExit = {}) } }
    rule.mainClock.advanceTimeBy(500)
    assertEquals(4, Prefs.stickersSeen)
  }

  @Test fun tileMenuHasABookButton() {
    Prefs.homeMap = false
    rule.mainClock.autoAdvance = false
    rule.setContent { Box(Modifier.fillMaxSize()) { App(null, onExit = {}) } }
    rule.mainClock.advanceTimeBy(500)
    rule.onNodeWithTag("book_button").performClick(); rule.mainClock.advanceTimeBy(800)
    rule.onNodeWithTag("book_button").assertDoesNotExist()
  }

  @Test fun activePlayInAGameEarnsAStarAndItIsSaved() {
    rule.mainClock.autoAdvance = false
    rule.setContent { Box(Modifier.fillMaxSize()) { App("DRUMS", onExit = {}) } }
    rule.mainClock.advanceTimeBy(500)
    repeat(9) { rule.onRoot().performTouchInput { down(Offset(width * 0.5f, height * 0.6f)); up() }; rule.mainClock.advanceTimeBy(5000) }
    assertEquals(1, Prefs.starBank().stars)
  }
}
