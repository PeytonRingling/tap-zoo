package com.peyton.toddlergame

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.max
import kotlin.random.Random

private fun loop(secs: Float, step: () -> Unit) = repeat((secs * 60).toInt()) { step() }

/** A few games at a time: which games are on the home screen this week. */
class RotationTest {
  private val all = Mode.TILES.toSet()
  private val monday = LocalDate.of(2026, 3, 2).toEpochDay()

  @Test fun eightGamesAWeekFromMondayToSunday() {
    val week = Rotation.shown(all, emptyList(), monday)
    assertEquals(8, week.size); assertTrue(Mode.BEDTIME in week)
    for (d in 0..6) assertEquals("day $d", week, Rotation.shown(all, emptyList(), monday + d))
    val next = Rotation.shown(all, emptyList(), monday + 7)
    assertEquals("three go, three come", 3, (next - week).size)
    assertNotEquals("Sunday belongs to the week before", Rotation.week(monday - 1), Rotation.week(monday))
  }
  @Test fun everyGameGetsATurnAndTheMapStaysVaried() {
    val seen = HashSet<Mode>(); for (w in 0..12) { val s = Rotation.shown(all, emptyList(), monday + 7 * w); seen += s
      assertTrue("week $w: ${s.map { Area.of(it) }.toSet()}", s.map { Area.of(it) }.toSet().size >= 4) }
    assertEquals(all, seen)
  }
  @Test fun pinnedGamesAndBedtimeAlwaysStay() {
    val pins = listOf(Mode.DRUMS, Mode.BARN, Mode.NOSE)
    for (w in 0..30) { val s = Rotation.shown(all, pins, monday + 7 * w); assertTrue(s.containsAll(pins + Mode.BEDTIME)); assertEquals(8, s.size) }
    val seen = HashSet<Mode>(); for (w in 0..40) seen += Rotation.shown(all, pins, monday + 7 * w); assertEquals(all, seen)
  }
  @Test fun onlyGamesAParentLeftOn() {
    val some = setOf(Mode.PAINT, Mode.POND, Mode.ZOO); assertEquals(some, Rotation.shown(some, emptyList(), monday))
    val ten = Mode.TILES.take(10).toSet(); for (w in 0..9) { val s = Rotation.shown(ten, emptyList(), monday + 7 * w); assertTrue(ten.containsAll(s)); assertEquals(8, s.size) }
    val one = ten - Mode.PAINT + Mode.BEDTIME; assertTrue(Mode.PAINT !in Rotation.shown(one, listOf(Mode.PAINT), monday))
  }
  @Test fun aParentCanSwapNow() {
    val now = Rotation.shown(all, emptyList(), monday); val swapped = Rotation.shown(all, emptyList(), monday, 1)
    assertEquals(3, (swapped - now).size); assertEquals("same as next week's", Rotation.shown(all, emptyList(), monday + 7), swapped)
    assertEquals(8, Rotation.shown(all, emptyList(), -5000L, 9999).size)
  }
}

class EveningTest {
  @Test fun fromTheChosenTimeUntilFiveInTheMorning() {
    val six = 18 * 60
    assertFalse(Evening.on(six, six - 1)); assertTrue(Evening.on(six, six)); assertTrue(Evening.on(six, 23 * 60 + 59)); assertTrue(Evening.on(six, 0)); assertTrue(Evening.on(six, 4 * 60 + 59))
    assertFalse(Evening.on(six, 5 * 60)); assertFalse(Evening.on(six, 12 * 60))
    for (m in 0 until 1440) assertFalse("off is off", Evening.on(0, m))
  }
}

/** Where's my nose? */
class NoseTest {
  private val sink = FakeSink(); private val said = ArrayList<String>()
  private fun game(seed: Int = 1, w: Float = 2523f, h: Float = 2103f) = NoseModel(sink, Random(seed)) { said += it }.apply { resize(w, h, 3f) }
  private fun NoseModel.run(secs: Float) = loop(secs) { step(1 / 60f) }
  private fun NoseModel.spot(p: Part) = at(p).last().first

  @Test fun rightPlaceGiggles() {
    val m = game(); m.run(4f); val a = m.asked!!; assertEquals(listOf(NoseModel.question(m.friend, a)), said)
    m.touch(m.spot(a)); assertNotNull(m.foundAt); assertTrue(sink.plays.any { it.data === Sfx.giggle }); assertEquals(NoseModel.answer(m.friend, a), said.last())
    m.run(NoseModel.LAUGH + 0.2f); assertNull(m.foundAt); assertNotEquals("then the next question", a, m.asked)
  }
  @Test fun anotherPlaceSaysWhatItIsAndTheQuestionComesAgain() {
    val m = game(); m.run(4f); val a = m.asked!!; val other = listOf(Part.TUMMY, Part.TOES).first { it != a }; sink.clear()
    m.touch(m.spot(other)); assertNull(m.foundAt); assertEquals(NoseModel.answer(m.friend, other), said.last()); assertTrue(sink.plays.none { it.data === Sfx.giggle })
    m.run(NoseModel.SPEAK + NoseModel.AGAIN + 0.1f); assertEquals("asked again", NoseModel.question(m.friend, a), said.last()); assertEquals(a, m.asked)
  }
  @Test fun threeQuestionsThenADanceAndANewFriend() {
    val m = game(5); val first = m.friend; val asked = HashSet<Part>()
    repeat(NoseModel.PER_FRIEND) { m.run(4f); asked += m.asked!!; m.touch(m.spot(m.asked!!)); m.run(0.1f); assertNotNull(m.foundAt); m.run(NoseModel.LAUGH - 0.2f) }
    assertEquals("three different parts", 3, asked.size); m.run(0.4f); assertNotNull(m.danceAt); m.touch(Offset(50f, 900f))
    m.run(NoseModel.DANCE + 0.1f); assertNull(m.danceAt); assertNotEquals(first, m.friend); m.run(4f); assertNotNull(m.asked)
  }
  @Test fun everyPartOfEveryFriendCanBeHitOnEveryScreen() {
    for ((w, h) in listOf(2523f to 2103f, 1233f to 2391f, 2553f to 1179f)) for (seed in 0 until 40) {
      val m = game(seed, w, h); m.run(4f); val a = m.asked!!; val name = "${m.friend} $a on $w x $h"
      for ((o, _) in m.at(a)) { assertTrue("$name on screen", o.x in 0f..w && o.y in 0f..h); for (d in listOf(Offset(0f, 0f), Offset(0f, m.reach * 0.6f), Offset(m.reach * 0.35f, 0f), Offset(-m.reach * 0.35f, 0f)))
        if (Part.entries.none { it != a && m.at(it).any { (q, s) -> (q - o - d).getDistance() < s } }) assertEquals("$name, off by $d", a, m.hit(o + d)) }
      for (p in Part.entries) if (p != a) for ((o, _) in m.at(p)) assertEquals("$name: a finger right on the $p", p, m.hit(o))
      assertTrue("$name bubble ${m.bubble}", m.bubble.left >= 0f && m.bubble.top >= 0f && m.bubble.right <= w && m.bubble.width >= 90f * 3)
      assertFalse("bubble clear of the home button", m.bubble.left < Layout.HOME_DP * 3 && m.bubble.top < Layout.HOME_DP * 3)
    }
  }
  @Test fun leftAloneItAsksThreeMoreTimesAndRests() {
    val m = game(); m.run(60f); assertEquals(1 + NoseModel.MAX_IDLE, m.asks); m.touch(m.bubble.center); assertEquals("the bubble asks again", 2 + NoseModel.MAX_IDLE, m.asks)
  }
  @Test fun oddTouchesAndSizesAreHarmless() {
    val m = NoseModel(sink, Random(1)); m.touch(Offset(5f, 5f)); m.step(1f); m.resize(0f, 0f, 3f); m.resize(1179f, 2553f, 3f); m.step(Float.NaN); m.touch(Offset(Float.NaN, 1f))
    m.run(0.2f); m.touch(m.spot(Part.TOES)); m.run(2f); assertNotNull(m.asked); m.resize(2553f, 1179f, 3f); m.touch(m.spot(m.asked!!)); assertNotNull("folded mid-question", m.foundAt)
  }
  @Test fun anElephantHasATrunk() { assertEquals("Where's my trunk?", NoseModel.question(Critter.ELEPHANT, Part.NOSE)); assertEquals("Those are my ears!", NoseModel.answer(Critter.CAT, Part.EARS)) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h797dp-port-mdpi")
class V149AppTest {
  @get:Rule val rule = createComposeRule()
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c); Shortcuts.forget(); Shortcuts.asked = null; Problems.file(c).delete() }
  @After fun off() { PlayOptions.dusk = false; PlayOptions.few = true; PlayOptions.evening = 0; PlayOptions.pins = emptyList(); Shortcuts.asked = null }
  private fun app(start: String?) { rule.mainClock.autoAdvance = false; rule.setContent { Box(Modifier.fillMaxSize()) { App(start, onExit = {}) } }; rule.mainClock.advanceTimeBy(500) }

  @Test fun settingsAreKept() {
    assertTrue("on from the start", PlayOptions.few)
    PlayOptions.few = false; PlayOptions.skips = 2; PlayOptions.evening = 18 * 60; PlayOptions.save()
    PlayOptions.few = true; PlayOptions.skips = 0; PlayOptions.evening = 0; PlayOptions.load()
    assertFalse(PlayOptions.few); assertEquals(2, PlayOptions.skips); assertEquals(18 * 60, PlayOptions.evening)
    Prefs.sp!!.edit().putInt("evening", 7).putInt("fewskips", -3).commit(); PlayOptions.load(); assertEquals("a bad time is off", 0, PlayOptions.evening); assertEquals(0, PlayOptions.skips)
  }
  @Test fun eveningIsCalmAndQuietAndPutsBedtimeFirstWithoutTouchingTheParentsSwitch() {
    PlayOptions.pins = listOf(Mode.PAINT); val loud = Prefs.volumeGain(4); assertEquals(Mode.PAINT, PlayOptions.pinnedFirst(Mode.TILES)[0])
    PlayOptions.dusk = true
    assertTrue(PlayOptions.calm); assertTrue(Prefs.volumeGain(4) < loud); assertEquals(listOf(Mode.BEDTIME, Mode.PAINT), PlayOptions.pinnedFirst(Mode.TILES).take(2)); assertEquals(Mode.TILES.toSet(), PlayOptions.pinnedFirst(Mode.TILES).toSet())
    PlayOptions.save(); assertFalse("her parent never chose Calm mode", Prefs.sp!!.getBoolean("calm", true))
    PlayOptions.dusk = false; assertFalse(PlayOptions.calm)
  }
  @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE) @Test fun shortcutsAreBedtimeAndThePinnedGames() {
    val on = Mode.TILES.toSet()
    assertEquals(listOf(Mode.BEDTIME, Mode.PAINT, Mode.ZOO), Shortcuts.list(listOf(Mode.PAINT, Mode.ZOO), on)); assertEquals("a game that is off has none", listOf(Mode.BEDTIME), Shortcuts.list(listOf(Mode.PAINT), on - Mode.PAINT))
    assertEquals(listOf(Mode.BEDTIME), Shortcuts.list(listOf(Mode.BEDTIME), on))
    Shortcuts.update(c, listOf(Mode.PAINT), on)
    val made = c.getSystemService(ShortcutManager::class.java).dynamicShortcuts.sortedBy { it.rank }
    assertEquals(listOf("BEDTIME", "PAINT"), made.map { it.id }); assertEquals(Mode.PAINT, Shortcuts.game(made[1].intent))
  }
  @Test fun aShortcutOpensOnlyAGameThatIsOn() {
    fun ask(name: String?, action: String? = Shortcuts.ACTION) = Shortcuts.game(Intent(action).putExtra(Shortcuts.EXTRA, name))
    assertEquals(Mode.BEDTIME, ask("BEDTIME")); assertNull(ask("SETTINGS")); assertNull(ask("BOOK")); assertNull(ask(null)); assertNull(ask("BEDTIME", Intent.ACTION_MAIN)); assertNull(Shortcuts.game(null as Intent?))
    Prefs.enabled = setOf(Mode.PAINT); assertNull(ask("BEDTIME"))
  }
  @Test fun aShortcutUsedWhileTheAppIsOpenGoesThere() {
    app(null); Shortcuts.asked = Mode.DRUMS; rule.mainClock.advanceTimeBy(1500); assertNull(Shortcuts.asked); assertEquals(Mode.DRUMS, Problems.game)
  }
  @Test fun aShortcutWaitsBehindParentSettings() {
    app("SETTINGS"); Shortcuts.asked = Mode.DRUMS; rule.mainClock.advanceTimeBy(1500); assertEquals(Mode.DRUMS, Shortcuts.asked); assertNull(Problems.game)
  }

  @Test fun aProblemIsWrittenDownAndCanBeCleared() {
    assertNull(Problems.read(c)); Problems.game = Mode.POND
    var passed: Throwable? = null; val boom = IllegalStateException("oops")
    Problems.Handler(c) { _, e -> passed = e }.uncaughtException(Thread.currentThread(), boom)
    assertSame("Android still hears about it", boom, passed)
    val text = Problems.read(c)!!; for (s in listOf("closed because of a problem", "In: Splash pond", "Version ", "IllegalStateException: oops", "V149Test")) assertTrue("$s in $text", s in text); assertTrue(text.length <= Problems.MAX)
    rule.setContent { ProblemReport(TextStyle()) }; rule.onNodeWithTag("problem").assertExists(); rule.onNodeWithText("Copy report").performClick()
    assertEquals(text, c.getSystemService(android.content.ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString())
    rule.onNodeWithText("Clear").performClick(); rule.onNodeWithTag("problem").assertDoesNotExist(); assertNull(Problems.read(c))
  }
  @Test fun aReportStaysSmallAndNeverBreaksTheHandler() {
    assertTrue(Problems.report("closed.", null, "14.9", LocalDateTime.of(2026, 1, 2, 3, 4), "x".repeat(99_999)).length <= Problems.MAX)
    Problems.file(c).mkdirs()   // can't be written
    var passed = false; Problems.Handler(c) { _, _ -> passed = true }.uncaughtException(Thread.currentThread(), OutOfMemoryError()); assertTrue(passed); Problems.file(c).delete()
  }
  @Test fun installingTwiceKeepsOneHandler() {
    val before = Thread.getDefaultUncaughtExceptionHandler()
    try { Problems.install(c); val h = Thread.getDefaultUncaughtExceptionHandler(); Problems.install(c); assertSame(h, Thread.getDefaultUncaughtExceptionHandler()) } finally { Thread.setDefaultUncaughtExceptionHandler(before) }
  }
}
