package com.peyton.toddlergame

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** v14 stars: earned by active play only, gently, never lost; stickers unlock from the total; saved data can't break anything. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StarsTest {
  private val c = ApplicationProvider.getApplicationContext<Context>()
  private fun raw() = c.getSharedPreferences("toddler", Context.MODE_PRIVATE)
  @Before fun fresh() { raw().edit().clear().commit(); Prefs.init(c) }

  /** Plays [secs] seconds in [mode], touching every [touchEvery] s (null = never); returns stars earned. */
  private fun StarBank.play(secs: Int, mode: Mode? = Mode.DRUMS, touchEvery: Int? = 3, day: Long = 1L): Int {
    var n = 0
    for (i in 0 until secs * 10) { if (touchEvery != null && i % (touchEvery * 10) == 0) touch(); if (tick(0.1f, mode, day)) n++ }
    return n
  }

  @Test fun pausePreservesPartialPlayAndStopsIdleCredit() {
    val b = StarBank()
    b.play(17)
    b.pause()
    val seconds = b.secs
    b.tick(1f, Mode.DRUMS, 1L)
    assertEquals(seconds, b.secs, 0.001f)
    assertTrue(b.discovery(1L))
    Prefs.saveStars(b, "rhythm")
    assertTrue(raw().getBoolean("found.rhythm", false))
    assertEquals(1, Prefs.starBank().stars)
    assertEquals(seconds, Prefs.starBank().secs, 0.001f)
  }

  @Test fun activePlayEarnsAStarAbout40Seconds() {
    val b = StarBank()
    assertEquals(0, b.play(39)); assertEquals(1, b.play(2)); assertEquals(1, b.stars)
    assertEquals(2, b.play(80)); assertEquals(3, b.stars)
  }

  @Test fun aGameLeftRunningAloneEarnsNothing() {
    val b = StarBank()
    assertEquals(0, b.play(600, touchEvery = null))
    b.touch(); assertEquals("only the 10 s after a touch count", 0, b.play(60, touchEvery = null)); assertEquals(10f, b.secs, 0.2f)
  }

  @Test fun bedtimeTheBookAndTheHomeScreenNeverEarn() {
    val b = StarBank()
    for (m in listOf(Mode.BEDTIME, Mode.BOOK, null)) assertEquals("$m", 0, b.play(300, m))
    assertTrue(StarBank.earns(Mode.BALLOONS)); assertFalse(StarBank.earns(null))
  }

  @Test fun dailyCapThenANewDayStartsFresh() {
    val b = StarBank()
    assertEquals(StarBank.DAILY_CAP, b.play(3600, day = 5))
    assertEquals("capped, but nothing is taken away", StarBank.DAILY_CAP, b.stars)
    assertEquals(3, b.play(121, day = 6)); assertEquals(StarBank.DAILY_CAP + 3, b.stars)
  }

  @Test fun savedAndLoadedAndBadValuesMeanLessNotACrash() {
    val b = StarBank(); b.play(100, day = 9); Prefs.saveStars(b)
    val l = Prefs.starBank(); assertEquals(b.stars, l.stars); assertEquals(b.secs, l.secs, 0.01f); assertEquals(9L, l.day); assertEquals(b.today, l.today)
    raw().edit().putInt("stars", -5).putFloat("starsecs", Float.NaN).putInt("startoday", 999).commit()
    val bad = Prefs.starBank(); assertEquals(0, bad.stars); assertEquals(0f, bad.secs); assertEquals(StarBank.DAILY_CAP, bad.today)
    raw().edit().putString("stars", "lots").commit()
    assertEquals("a wrong type is a fresh start", 0, runCatching { Prefs.starBank().stars }.getOrDefault(0))
    val n = StarBank(stars = Int.MAX_VALUE); assertEquals(0, n.play(100)); assertEquals(Int.MAX_VALUE, n.stars)
    val z = StarBank(); assertFalse(z.tick(Float.NaN, Mode.DRUMS, 1)); assertFalse(z.tick(-3f, Mode.DRUMS, 1)); z.touch(); z.tick(1e9f, Mode.DRUMS, 1); assertTrue(z.secs <= 1f)
  }

  @Test fun stickersUnlockGentlyFromTheTotal() {
    assertEquals(24, Sticker.entries.size)
    assertEquals(112, Sticker.entries.last().need)
    assertEquals(Critter.entries.toSet(), Sticker.entries.mapNotNull { it.critter }.toSet())
    assertEquals(listOf(1, 2, 3, 5, 7, 10, 13), Sticker.entries.take(7).map { it.need })
    assertTrue(Sticker.entries.zipWithNext().all { (a, b) -> b.need > a.need })
    assertEquals(0, Sticker.unlocked(0)); assertEquals(1, Sticker.unlocked(1)); assertEquals(3, Sticker.unlocked(4)); assertEquals(24, Sticker.unlocked(1000))
    assertEquals(0, Sticker.unlocked(-7))
    assertEquals(1, Sticker.toNext(0)); assertEquals(1, Sticker.toNext(4)); assertNull(Sticker.toNext(1000))
    assertEquals(Sticker.DOG, Sticker.entries.first())
  }

  @Test fun bookOpensOnTheFirstNewSticker() {
    assertEquals(IntRange.EMPTY to 0, bookStart(0, 0, 6))
    assertEquals((0 until 1) to 0, bookStart(1, 0, 6))
    assertEquals((6 until 8) to 1, bookStart(Sticker.entries[7].need, 6, 6))
    assertEquals("seen beyond what's unlocked (bad data) shows nothing new", IntRange.EMPTY to 0, bookStart(3, 50, 6))
    assertEquals((0 until 3) to 0, bookStart(4, -2, 6))
    assertEquals(0, bookStart(5, 0, 0).second)
  }
}
