package com.peyton.toddlergame

import android.content.Context
import android.os.Looper
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.sin
import kotlin.random.Random

/** The parrot's microphone, with a made-up one. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class EarTest {
  /** Says one word, then quiet. [slow] = its first answer (or its closing) waits for the latch. */
  private class Fake(val slowRead: CountDownLatch? = null, val slowClose: CountDownLatch? = null) : Ear.Mic {
    val reads = AtomicInteger(); val closed = CountDownLatch(1); private var at = 0
    override fun read(into: ShortArray): Int { reads.incrementAndGet(); slowRead?.await(5, TimeUnit.SECONDS); Thread.sleep(1)
      for (i in into.indices) { into[i] = if (at in Sfx.RATE / 2 until Sfx.RATE) (9000 * sin(at * 0.06f)).toInt().toShort() else 0; at++ }; return into.size }
    override fun close() { slowClose?.await(5, TimeUnit.SECONDS); closed.countDown() }
  }
  private fun until(what: String, ok: () -> Boolean) { val end = System.nanoTime() + 5_000_000_000L; while (!ok()) { assertTrue(what, System.nanoTime() < end); Shadows.shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(2) } }

  @Test fun hearsAWordAndClosesTheMicrophone() { val mic = Fake(); val got = ArrayList<FloatArray>(); val ear = Ear({ false }, { mic }) { got += it }
    ear.start(); ear.start(); until("heard") { got.isNotEmpty() }; ear.stop(); assertTrue(mic.closed.await(5, TimeUnit.SECONDS)); assertEquals(1, got.size) }
  /** Left and opened again within a moment: the old microphone is still closing when the new one opens. */
  @Test fun anOldOneStillClosingNeverStopsTheNew() {
    val hold = CountDownLatch(1); val old = Fake(slowClose = hold); val new = Fake(); val mics = ArrayDeque(listOf(old, new)); val got = ArrayList<FloatArray>()
    val ear = Ear({ false }, { mics.removeAt(0) }) { got += it }
    ear.start(); until("old runs") { old.reads.get() > 0 }; ear.stop(); ear.start(); until("new runs") { new.reads.get() > 0 }
    hold.countDown(); assertTrue(old.closed.await(5, TimeUnit.SECONDS)); val n = new.reads.get(); until("the new one goes on") { new.reads.get() > n + 20 }
    until("and hears") { got.isNotEmpty() }; ear.stop(); assertTrue(new.closed.await(5, TimeUnit.SECONDS)) }
  @Test fun anOldOneStillReadingEndsAndSaysNothing() {
    val hold = CountDownLatch(1); val old = Fake(slowRead = hold); val new = Fake(); val mics = ArrayDeque(listOf(old, new))
    val ear = Ear({ false }, { mics.removeAt(0) }) { }
    ear.start(); until("old waits") { old.reads.get() == 1 }; ear.stop(); ear.start(); until("new runs") { new.reads.get() > 0 }; hold.countDown()
    assertTrue("only one microphone stays open", old.closed.await(5, TimeUnit.SECONDS)); assertEquals(1, old.reads.get()); ear.stop() }
  @Test fun aMicrophoneThatWontOpenIsJustSilent() { val ear = Ear({ false }, { null }) { fail() }; ear.start(); ear.stop(); val bad = Ear({ false }, { throw IllegalStateException() }) { fail() }; bad.start(); assertEquals(0f, bad.level, 0f); bad.stop() }
}

/** Two birthdays on one day, whose playtime it is, and quiet friends. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "w411dp-h797dp-port-xxhdpi")
class V151Test {
  @get:Rule val rule = createComposeRule()
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c); PlayOptions.load() }
  @After fun clean() { SettingsPage.now = SettingsPage.PLAY; Kids.choose(c, 0); Prefs.base!!.edit().clear().commit(); Kids.load(); Prefs.view(); PlayOptions.load(); Birthdays.load(); settle() }

  @Test fun twinsBothGetTheirCake() {
    Birthdays.save(listOf(Birthday("A", 5, 9, 2), Birthday("X", 5, 10), Birthday("B", 5, 9, 4))); Birthdays.check(LocalDate.of(2027, 5, 9)); assertEquals(listOf("A", "B"), Birthdays.todays.map { it.name })
    val said = ArrayList<Int>(); val m = CakeModel(Birthdays.todays.map { it.candles }, FakeSink()) { said += it; 1f }; m.resize(1233f, 2391f)
    for (round in 0..2) { assertEquals(round % 2, m.who); assertEquals(if (round % 2 == 0) 2 else 4, m.candles); for (i in 0 until m.candles) m.touch(m.flame(i)); assertNotNull("all out in round $round", m.doneAt)
      var n = 0; while (m.doneAt != null && n++ < 3600) m.step(1 / 60f); assertNull(m.doneAt); assertTrue(m.outAt.all { it < 0f }); assertEquals(m.candles, m.outAt.size) }
    assertEquals(listOf(0, 1, 0), said)
  }
  @Test fun playtimeIsShownForEachChild() {
    val d = LocalDate.now().toEpochDay(); Kids.setTwo(c, true); Prefs.savePlayLog(0, PlayLog().add(d, Mode.WASH, 600)); Prefs.savePlayLog(1, PlayLog().add(d, Mode.TEA, 300))
    SettingsPage.now = SettingsPage.TIME; rule.mainClock.autoAdvance = false; rule.setContent { Box(Modifier.fillMaxSize()) { App("SETTINGS", onExit = {}) } }; rule.mainClock.advanceTimeBy(800)
    rule.onNodeWithText(Mode.WASH.label).assertExists(); rule.onNodeWithText(Mode.TEA.label).assertDoesNotExist()
    rule.onNodeWithTag("play_kid_1").performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle(); rule.mainClock.advanceTimeBy(300)
    rule.onNodeWithText(Mode.TEA.label).assertExists(); rule.onNodeWithText(Mode.WASH.label).assertDoesNotExist()
    rule.onNodeWithText("Clear playtimes").performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle(); rule.mainClock.advanceTimeBy(300)
    assertEquals(0, Prefs.playLogOf(1).day(d)); assertEquals("the other child's stay", 600, Prefs.playLogOf(0).day(d))
  }
  @Test fun friendsDontTalkOverAVoice() { val sink = FakeSink(); val m = TableFriends(sink, Random(1)); m.touch(Offset(100f, 100f), 900f, 600f, hush = true); assertTrue(sink.animals.isEmpty()); assertTrue(m.hopAt[0] >= 0f); m.touch(Offset(100f, 100f), 900f, 600f); assertEquals(1, sink.animals.size)
    for (k in listOf(Mode.PHONE, Mode.WORDS, Mode.FAMILY, Mode.CAKE, Mode.WHERE)) assertTrue(Tabletop.hush(k)); assertFalse(Tabletop.hush(Mode.BUBBLES)); assertFalse(Tabletop.hush(null)) }
}
