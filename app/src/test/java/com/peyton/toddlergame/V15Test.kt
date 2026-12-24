package com.peyton.toddlergame

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.test.core.app.ApplicationProvider
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import kotlin.math.*
import kotlin.random.Random

private fun loop(secs: Float, step: () -> Unit) = repeat((secs * 60).toInt()) { step() }
private val screens = listOf(2523f to 2103f, 2103f to 2523f, 1233f to 2391f, 1179f to 2553f, 2553f to 1179f, 2523f to 1050f)
private const val DP = 3f

/** Pretend phone. */
class PhoneTest {
  private val sink = FakeSink(); private val voices = ArrayList<Int>()
  private fun game(family: Int = 2, seed: Int = 1) = PhoneModel(sink, Random(seed)) { voices += it; 2f }.apply { setup(2523f, 2103f, 76f * DP, family) }
  private fun PhoneModel.run(s: Float) = loop(s) { step(1 / 60f) }

  @Test fun sixBigFacesClearOfTheHomeButton() { for ((w, h) in screens) { val m = PhoneModel(sink, Random(2)); m.setup(w, h, 76f * DP, 3)
    assertEquals(6, m.rects.size); assertEquals(6, m.callers.size); assertEquals("each only once", 6, m.callers.distinct().size)
    for (r in m.rects) { assertTrue("$w x $h ${r.width}", r.width >= 90 * DP && r.height >= 90 * DP); assertTrue(r.left >= 0 && r.top >= 0 && r.right <= w && r.bottom <= h); assertFalse(r.overlaps(Rect(0f, 0f, 76f * DP, 76f * DP))) }
    for (r in listOf(m.red, m.green)) { assertTrue("button $w x $h $r", r.width >= 90 * DP && r.left >= 0 && r.right <= w && r.top >= 0 && r.bottom <= h) }; assertFalse(m.red.overlaps(m.green))
    assertTrue("face $w x $h ${m.face}", m.face.left >= 0 && m.face.right <= w && m.face.top >= 0 && m.face.bottom <= h) } }
  @Test fun aFamilyMemberAnswersWithTheirVoice() {
    val m = game(); val i = m.callers.indexOfFirst { it.critter == null }; val who = m.callers[i].face; m.touch(m.rects[i].center)
    assertEquals(PhoneModel.State.RINGING, m.state); assertTrue(sink.plays.any { it.data === Sfx.ring }); assertTrue(voices.isEmpty())
    m.run(PhoneModel.RING + 0.1f); assertEquals(PhoneModel.State.TALKING, m.state); assertEquals(listOf(who), voices)
    m.touch(m.face.center); assertEquals("not over their own words", 1, voices.size); m.run(2.2f); m.touch(m.face.center); assertEquals("again", 2, voices.size)
    m.touch(m.red.center); assertEquals(PhoneModel.State.HOME, m.state); assertTrue(sink.plays.any { it.data === Sfx.hangUp }); assertNull(m.with)
  }
  @Test fun anAnimalAnswersWithItsCall() { val m = game(0); val k = m.callers[0].critter!!; m.touch(m.rects[0].center); m.run(2f); assertEquals(k, sink.animals.last().first) }
  @Test fun noPhotosMeansSixAnimals() { assertTrue(game(0).callers.all { it.critter != null }); assertEquals("at most four people", 4, game(20).callers.count { it.critter == null }) }
  @Test fun forgottenCallsHangUpAndSomeoneRingsAtMostTwice() {
    val m = game(); m.touch(m.rects[0].center); m.run(20f); assertEquals(PhoneModel.State.HOME, m.state)
    var calls = 0; var was = m.state; loop(180f) { m.step(1 / 60f); if (m.state != was) { if (m.state == PhoneModel.State.CALLED) calls++; was = m.state } }
    assertEquals(PhoneModel.MAX_CALLS, calls); assertEquals(PhoneModel.State.HOME, m.state); val n = sink.plays.size; m.run(60f); assertEquals("then quiet", n, sink.plays.size)
  }
  @Test fun anywhereAnswersACallAndRedSaysNo() {
    val m = game(); m.run(PhoneModel.IDLE + 0.5f); assertEquals(PhoneModel.State.CALLED, m.state); m.touch(m.face.center); assertEquals(PhoneModel.State.TALKING, m.state)
    val n = game(); n.run(PhoneModel.IDLE + 0.5f); n.touch(n.red.center); assertEquals(PhoneModel.State.HOME, n.state)
  }
}

/** Photo puzzle. */
class PuzzleTest {
  private val sink = FakeSink(); private var said = ArrayList<Int>()
  @Before fun plain() { PlayOptions.adaptive = false }
  private fun game(w: Float = 2523f, h: Float = 2103f, seed: Int = 1, n: Int = 6) = PuzzleModel(n, sink, Random(seed)) { said += it; 1.5f }.apply { resize(w, h) }
  private fun PuzzleModel.run(s: Float) = loop(s) { step(1 / 60f) }
  private fun PuzzleModel.drag(q: PuzzlePiece, to: Offset) { down(1, Offset(q.x, q.y)); move(1, to); up(1) }
  private fun PuzzleModel.solve() { for (q in pieces.toList()) drag(q, cell(q.cell).center + Offset(board.width * 0.1f, 0f)) }

  @Test fun twoThenThreeThenFourPieces() { val m = game(); val counts = ArrayList<Int>(); val pics = ArrayList<Int>()
    repeat(6) { counts += m.pieces.size; pics += m.picture; m.solve(); assertNotNull(m.doneAt); m.run(PuzzleModel.PARTY + 0.1f) }
    assertEquals(listOf(2, 2, 3, 3, 4, 4), counts); assertEquals("every picture before one repeats", 6, pics.distinct().size); assertEquals("each says its sound", pics, said) }
  @Test fun aPieceFarAwayFloatsBackAndItsPlaceGlows() { val m = game(); val q = m.pieces[0]; val from = m.home(q.slot)
    m.drag(q, m.cell(1 - q.cell).center); assertFalse(q.placed); assertEquals(m.t, q.glowAt, 0f); m.run(1.5f); assertEquals(from.x, q.x, 4f); assertEquals(from.y, q.y, 4f); assertTrue(sink.plays.none { it.data === Sfx.giggle }) }
  @Test fun aTapNeverPlacesButShowsWhere() { val m = game(); val q = m.pieces[0]; m.down(1, Offset(q.x, q.y)); m.up(1); assertFalse(q.placed); assertEquals(m.t, q.glowAt, 0f) }
  @Test fun aPlacedPieceStays() { val m = game(); val q = m.pieces[0]; m.drag(q, m.cell(q.cell).center); assertTrue(q.placed); m.run(1f); m.down(1, m.cell(q.cell).center); assertEquals(-1L, q.finger); assertEquals(m.cell(q.cell).center.x, q.x, 3f) }
  @Test fun everythingFitsAndPiecesAreBig() { for ((w, h) in screens) for (seed in 1..4) { val m = game(w, h, seed); repeat(5) { m.solve(); m.run(3f) }; assertEquals(4, m.pieces.size)
    assertTrue("$w x $h apart", !m.board.overlaps(m.tray)); for (q in m.pieces) { val c = m.cell(q.cell); assertTrue("$w x $h ${c.width}", c.width >= 60 * DP && c.height >= 60 * DP); val o = m.home(q.slot)
      assertTrue("$w x $h $o", o.x - c.width / 2 >= 0 && o.x + c.width / 2 <= w && o.y - c.height / 2 >= 0 && o.y + c.height / 2 <= h) } } }
  @Test fun neverHandedOutInOrder() { for (s in 0 until 60) assertTrue(game(seed = s).pieces.any { it.slot != it.cell }) }
  @Test fun thePiecesMakeTheWholePicture() { val b = Rect(0f, 0f, 400f, 400f); for (n in 2..4) { val cells = PuzzleModel.cells(n); assertEquals(1f, cells.sumOf { (it.width * it.height).toDouble() }.toFloat(), 1e-4f)
    for (x in 5 until 400 step 13) for (y in 5 until 400 step 13) assertEquals(1, cells.count { it.contains(Offset(x / b.width, y / b.height)) }) } }
  @Test fun twoFingersCanCarryTwoPieces() { val m = game(); val (a, b) = m.pieces; m.down(1, Offset(a.x, a.y)); m.down(2, Offset(b.x, b.y)); assertNotEquals(a.finger, b.finger); m.move(1, m.cell(a.cell).center); m.move(2, m.cell(b.cell).center); m.up(2); m.up(1); assertNotNull(m.doneAt) }
}

/** Daily helpers. */
class CareTest {
  private val sink = FakeSink(); private fun game() = CareModel(sink, Random(1)).apply { resize(2523f, 2103f) }
  private fun CareModel.run(s: Float) = loop(s) { step(1 / 60f) }

  @Test fun brushingLastsTwoMinutesWithASongAllTheWay() {
    val m = game(); m.touch(m.choice(0).center); assertEquals(CareModel.Scene.TEETH, m.scene); val zones = HashSet<Int>(); var quiet = 0f; var longest = 0f; var n = 0
    loop(CareModel.TEETH - 0.5f) { val was = sink.plays.count { it.data in Sfx.piano }; m.step(1 / 60f); if (sink.plays.count { it.data in Sfx.piano } > was) { quiet = 0f; n++ } else { quiet += 1 / 60f; longest = max(longest, quiet) }; zones += m.zone; sink.plays.retainAll { it.data in Sfx.piano }; if (sink.plays.size > 40) sink.plays.clear() }
    assertEquals("not a moment early", CareModel.Scene.TEETH, m.scene); assertEquals(setOf(0, 1, 2, 3), zones); assertTrue("$n notes", n > 150); assertTrue("never a hole: $longest s", longest < 2.2f)
    m.run(1f); assertEquals(CareModel.Scene.DONE, m.scene); m.run(CareModel.PARTY); assertEquals(CareModel.Scene.CHOOSE, m.scene)
  }
  @Test fun handsAreRubbedForTwentySeconds() { val tenths = (CareModel.HANDS * 10).toInt(); assertEquals(200, (0 until tenths).count { CareModel.step(it / 10f) == CareModel.Step.RUB })
    assertEquals(CareModel.Step.WET, CareModel.step(0f)); assertEquals(CareModel.Step.DRY, CareModel.step(CareModel.HANDS))
    val m = game(); m.touch(m.choice(1).center); assertEquals(CareModel.Scene.HANDS, m.scene); m.run(CareModel.HANDS + 0.2f); assertEquals(CareModel.Scene.DONE, m.scene); assertEquals(CareModel.Scene.HANDS, m.last) }
  @Test fun touchingNeverStopsItOrMakesItFaster() { val m = game(); m.touch(m.choice(0).center); repeat(300) { m.touch(Offset(300f + it, 900f), true); m.step(1 / 60f) }; assertEquals(5f / CareModel.TEETH, m.done, 0.002f) }
  @Test fun theChoicesAreBigAndClear() { for ((w, h) in screens) { val m = CareModel(sink, Random(1)); m.resize(w, h); val (a, b) = m.choice(0) to m.choice(1); assertFalse(a.overlaps(b)); for (r in listOf(a, b)) assertTrue("$w x $h $r", r.width >= 150 * DP / 1.4f && r.left >= 0 && r.top >= 0 && r.right <= w && r.bottom <= h) } }
}

/** Copycat parrot. */
class ParrotTest {
  private val sink = FakeSink(); private fun game() = ParrotModel(sink).apply { resize(2523f, 2103f) }
  private fun ParrotModel.run(s: Float) = loop(s) { step(1 / 60f) }
  private val r = Sfx.RATE
  private fun tone(secs: Float, loud: Float) = FloatArray((secs * r).toInt()) { loud * sin(it * 0.06f) }
  private fun hiss(secs: Float, loud: Float, rnd: Random = Random(4)) = FloatArray((secs * r).toInt()) { loud * (rnd.nextFloat() * 2 - 1) }
  private fun Echo.all(x: FloatArray): List<FloatArray> { val out = ArrayList<FloatArray>(); val n = r / 40; for (i in 0 until x.size / n) feed(x.copyOfRange(i * n, i * n + n))?.let { out += it }; return out }

  @Test fun itHearsAWordOnceWhenItIsOver() { val got = Echo().all(hiss(1f, 0.004f) + tone(0.8f, 0.3f) + hiss(1.5f, 0.004f)); assertEquals(1, got.size); val secs = got[0].size / r.toFloat(); assertTrue("$secs s", secs in 0.8f..1.15f) }
  @Test fun aShortPauseIsStillOneWord() { assertEquals(1, Echo().all(hiss(0.5f, 0.004f) + tone(0.4f, 0.3f) + hiss(0.3f, 0.004f) + tone(0.4f, 0.3f) + hiss(1f, 0.004f)).size) }
  @Test fun quietClicksAndSteadyNoiseAreNothing() { assertTrue(Echo().all(hiss(5f, 0.004f)).isEmpty()); assertTrue("a click", Echo().all(hiss(1f, 0.004f) + tone(0.05f, 0.5f) + hiss(1f, 0.004f)).isEmpty())
    val fan = Echo().all(hiss(40f, 0.08f)); assertTrue("a fan is copied ${fan.size} times", fan.size <= 2) }
  @Test fun longTalkIsCutAtFourSeconds() { val got = Echo().all(tone(9f, 0.3f) + hiss(1f, 0.002f)); assertTrue(got.isNotEmpty()); assertTrue(got.all { it.size <= r * Echo.MAX }) }
  @Test fun theFunnyVoiceIsHigherShorterAndNeverTooLoud() { val x = tone(1f, 0.05f); val y = funny(x); assertTrue(y.size < x.size); val p = y.maxOf { abs(it) }; assertTrue("$p", p in 0.4f..0.76f); assertTrue(y.all { it.isFinite() }); assertEquals(0f, y.first(), 0.02f)
    fun cross(a: FloatArray): Float { var n = 0; for (i in 1 until a.size) if (a[i - 1] < 0f && a[i] >= 0f) n++; return n.toFloat() / a.size }
    val low = cross(x); val high = cross(y); assertTrue("$low $high", high > low * 1.25f); assertEquals(0, funny(FloatArray(0)).size); assertEquals("silence stays silent", 0f, funny(FloatArray(4000)).maxOf { abs(it) }, 0f) }
  @Test fun whatSheSaysComesBackOnceAndItNeverHearsItself() {
    val m = game(); assertFalse(m.deaf); m.heard(tone(0.8f, 0.2f)); assertTrue(m.deaf); m.run(0.3f); assertEquals(1, sink.plays.size); assertTrue(m.talking); m.heard(tone(0.5f, 0.2f)); m.run(0.4f); assertEquals("not while it talks", 1, sink.plays.size)
    m.run(1.5f); assertFalse(m.talking); assertFalse(m.deaf)
  }
  @Test fun itCopiesItsToysInOrder() { val m = game(); m.touch(m.toys[0].center); m.run(0.2f); m.touch(m.toys[1].center); assertTrue("ears shut", m.deaf); val n = sink.plays.size; m.run(ParrotModel.WAIT + 4f); val back = sink.plays.drop(n).map { it.data.size }; assertEquals(listOf(funny(ParrotToy.BELL.sound, 1.3f).size, funny(ParrotToy.DRUM.sound, 1.3f).size), back); assertFalse(m.deaf) }
  @Test fun atMostFiveAtATime() { val m = game(); repeat(20) { m.touch(m.toys[1].center); m.run(0.1f) }; val n = sink.plays.size; m.run(6f); assertEquals(ParrotModel.MOST, sink.plays.size - n) }
  @Test fun theToysAreBigAndTheBirdIsClear() { for ((w, h) in screens) { val m = ParrotModel(sink); m.resize(w, h); for (q in m.toys) { assertTrue("$w x $h ${q.width}", q.width >= 90 * DP && q.left >= 0 && q.right <= w && q.top >= 0 && q.bottom <= h); assertTrue("$w x $h", abs(q.center.x - m.bird.x) > q.width / 2 + m.r * 0.8f || q.top > m.bird.y + m.r) } } }
  /** The promise to parents: what the microphone hears is never written down or sent. */
  @Test fun nothingInTheParrotTouchesFilesOrTheNetwork() { val src = File("src/main/java/com/peyton/toddlergame/Parrot.kt").readText(); for (no in listOf("java.io", "File(", "OutputStream", "MediaRecorder(", "setOutputFile", "http", "Prefs.", "Log.")) assertFalse(no, no in src) }
}

/** Tea party. */
class TeaTest {
  private val sink = FakeSink(); private fun game(seed: Int = 1, w: Float = 2523f, h: Float = 2103f) = TeaModel(sink, Random(seed)).apply { resize(w, h) }
  private fun TeaModel.run(s: Float) = loop(s) { step(1 / 60f) }
  private fun TeaModel.tap(p: Offset) { down(1, p); up(1) }

  @Test fun pourShareSipBiteThenNewFriends() {
    val m = game(); val first = m.seats.map { it.k }
    for (i in 0 until TeaModel.SEATS) { m.tap(m.cup(i)); m.run(TeaModel.POUR + 0.3f); assertEquals("cup $i", 1f, m.seats[i].cup, 0f) }
    repeat(TeaModel.SEATS) { m.tap(m.cake); m.run(0.2f) }; assertTrue("one each", m.seats.all { it.cake }); m.run(TeaModel.FLY)
    for (i in 0 until TeaModel.SEATS) { m.tap(m.cup(i)); m.tap(m.plate(i)) }; assertTrue(m.seats.all { it.drinks == 1 && it.bites == 1 }); assertNull(m.cheerAt)
    m.run(TeaModel.SIP + 0.2f); assertNotNull(m.cheerAt); assertTrue(m.seats.all { it.cup < 0.1f }); m.run(TeaModel.CHEER); assertNull(m.cheerAt); assertNotEquals(first, m.seats.map { it.k })
  }
  @Test fun theThePotIsCarriedFromCupToCup() { val m = game(); m.down(1, m.pot); val s = m.s
    for (i in 1..3) { val p = m.cup(i) + Offset(s * 1.1f, -s * 0.7f); m.move(1, p); m.run(TeaModel.POUR + 0.1f); assertEquals("cup $i", 1f, m.seats[i].cup, 0f) }; m.up(1); m.run(1f); assertTrue((m.pot - m.potHome).getDistance() < s * 0.1f) }
  @Test fun aTapOnThePotFillsTheNextCup() { val m = game(); m.tap(m.pot); m.run(2f); assertEquals(1, m.seats.count { it.cup == 1f }); m.tap(m.pot); m.run(2f); assertEquals(2, m.seats.count { it.cup == 1f }) }
  @Test fun oneForYouOneForMe() { val m = game(); m.tap(m.cake); m.run(0.1f); m.tap(m.cake); assertTrue("a friend, then hers", m.seats[1].cake && m.seats[0].cake && !m.seats[2].cake) }
  @Test fun everythingIsOnTheTableAndBigEnough() { for ((w, h) in screens) { val m = game(1, w, h); assertTrue("$w x $h ${m.s}", m.s * 1.6f >= 80 * DP)
    val spots = (0 until 4).flatMap { listOf(m.cup(it), m.plate(it)) } + m.cake + m.potHome + (1..3).map { m.face(it) }
    for (p in spots) assertTrue("$w x $h $p", p.x - m.s * 0.5f >= 0 && p.x + m.s * 0.5f <= w && p.y - m.s * 0.4f >= 0 && p.y + m.s * 0.4f <= h)
    for (i in spots.indices) for (j in 0 until i) assertTrue("$w x $h $i $j", (spots[i] - spots[j]).getDistance() >= m.s * 1.05f)
    for (i in 0 until 4) { val n = TeaModel(sink, Random(1)).apply { resize(w, h) }; n.tap(n.cup(i)); assertTrue("$w x $h cup $i", n.seats[i].filling) } } }
}

/** Birthdays and the cake. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class BirthdayTest {
  private val sink = FakeSink(); private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c) }
  @After fun clean() { Prefs.sp!!.edit().clear().commit(); Birthdays.load(); settle() }

  @Test fun theDayIsTheDay() { val b = Birthday("A", 5, 9); assertTrue(b.on(LocalDate.of(2027, 5, 9))); assertFalse(b.on(LocalDate.of(2027, 5, 10))); assertFalse(b.on(LocalDate.of(2027, 9, 5)))
    val leap = Birthday("B", 2, 29); assertTrue(leap.on(LocalDate.of(2028, 2, 29))); assertFalse(leap.on(LocalDate.of(2028, 2, 28))); assertTrue(leap.on(LocalDate.of(2027, 2, 28))) }
  @Test fun savedAndReadBackAndBadOnesSkipped() { val l = listOf(Birthday("Oma: a;b", 12, 31, 9), Birthday("", 1, 1, 1)); Birthdays.save(l); assertEquals(l.sortedBy { it.month }, Birthdays.list); Birthdays.load(); assertEquals(l.sortedBy { it.month }, Birthdays.list)
    assertEquals(1, Birthdays.parse("13-1-3:x;1-32-3:x;2-30-3:x;1-1-0:x;junk;;1-1-3:%ZZ;4-30-2:ok").size) }
  @Test fun todayFollowsTheDate() { Birthdays.save(listOf(Birthday("A", 5, 9))); Birthdays.check(LocalDate.of(2027, 5, 9)); assertEquals("A", Birthdays.today?.name); Birthdays.check(LocalDate.of(2027, 5, 10)); assertNull(Birthdays.today) }

  private fun cake(n: Int, w: Float = 2523f, h: Float = 2103f, voice: () -> Float? = { null }) = CakeModel(n, sink, voice).apply { resize(w, h) }
  @Test fun everyCandleGoesOutThenTheSongThenTheVoiceThenAgain() {
    var spoke = 0; val m = cake(3) { spoke++; 1f }; for (i in 0..2) { assertNull(m.doneAt); m.touch(m.flame(i)); assertEquals(i + 1, m.outAt.count { it >= 0f }) }
    assertNotNull(m.doneAt); val beats = CakeModel.SONG.sumOf { it.second } * CakeModel.BEAT; loop(beats + 0.4f) { m.step(1 / 60f) }; assertEquals(0, spoke); loop(1.2f) { m.step(1 / 60f) }; assertEquals(1, spoke)
    assertEquals("the whole song", CakeModel.SONG.size, sink.plays.count { p -> Sfx.birthday.values.any { it === p.data } }); loop(3f) { m.step(1 / 60f) }; assertNull(m.doneAt); assertTrue("lit again", m.outAt.all { it < 0f })
  }
  @Test fun aFingerBrushingPastBlowsThemOut() { val m = cake(5); val y = m.flame(2).y; for (i in 0..100) m.touch(Offset(2523f * i / 100, y), true); assertNotNull(m.doneAt) }
  @Test fun everyCandleIsEasyToHitOnEveryScreen() { for ((w, h) in screens) for (n in Birthdays.CANDLES) { val m = cake(n, w, h); for (i in 0 until n) { val f = m.flame(i); assertTrue("$w x $h", f.x in 0f..w && f.y in 60f..h); assertTrue(m.reach >= 28 * DP); m.touch(f + Offset(0f, m.cake.height * 0.2f)); assertTrue("$n: $i on $w x $h", m.outAt[i] >= 0f) }; assertNotNull(m.doneAt) } }
}

/** Two children. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class KidsTest {
  @get:Rule val rule = createComposeRule()
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c); PlayOptions.load() }
  @After fun clean() { Kids.choose(c, 0); Prefs.base!!.edit().clear().commit(); Kids.load(); Prefs.view(); PlayOptions.load(); Birthdays.load(); c.filesDir.deleteRecursively(); Paintings.reset(); settle() }

  @Test fun eachHasTheirOwnThingsAndTheSettingsAreShared() {
    Kids.setTwo(c, true); Prefs.sp!!.edit().putInt("stars", 40).putBoolean("found.cloud", true).putString("scene", "one").commit(); Prefs.volume = 2; repeat(3) { Prefs.recordPlay(Mode.WASH) }
    Kids.choose(c, 1); assertEquals(1, Kids.now); assertEquals(0, Prefs.starBank().stars); assertFalse(Prefs.sp!!.getBoolean("found.cloud", false)); assertTrue(Prefs.playCounts.isEmpty()); assertEquals("shared", 2, Prefs.volume)
    Prefs.sp!!.edit().putInt("stars", 7).commit(); PlayOptions.pins = listOf(Mode.TEA); PlayOptions.save(); Prefs.volume = 4
    Kids.choose(c, 0); assertEquals(40, Prefs.starBank().stars); assertEquals("one", Prefs.sp!!.getString("scene", null)); assertEquals(3, Prefs.playCounts[Mode.WASH]); assertTrue(PlayOptions.pins.isEmpty()); assertEquals(4, Prefs.volume)
    Kids.choose(c, 1); assertEquals(7, Prefs.starBank().stars); assertEquals(listOf(Mode.TEA), PlayOptions.pins)
    Kids.setTwo(c, false); assertEquals("back to the first", 0, Kids.now); assertEquals(40, Prefs.starBank().stars); Kids.setTwo(c, true); Kids.choose(c, 1); assertEquals("nothing was lost", 7, Prefs.starBank().stars)
  }
  @Test fun clearingOneChildLeavesTheOther() { Prefs.sp!!.edit().putInt("stars", 40).commit(); Kids.setTwo(c, true); Kids.choose(c, 1); Prefs.sp!!.edit().putInt("stars", 5).commit(); Prefs.sp!!.edit().clear().commit(); assertEquals(0, Prefs.starBank().stars); Kids.choose(c, 0); assertEquals(40, Prefs.starBank().stars) }
  @Test fun paintingsStayApart() { assertNotEquals(Paintings.folder(0), Paintings.folder(1)) }
  @Test fun bothHalvesPickSomeone() { for (s in screens.map { Size(it.first, it.second) }) for (i in 0..1) { val (o, r) = kidSpot(i, s); assertEquals(i, kidAt(o, s)); assertTrue(o.x - r >= 0 && o.x + r <= s.width && o.y - r >= 0 && o.y + r <= s.height && r * 2 >= 150 * DP) } }

  @Test fun theAppAsksWhoIsPlayingAndTheirStarsAreThere() {
    Kids.setTwo(c, true); Prefs.sp!!.edit().putInt("stars", 40).commit()
    rule.mainClock.autoAdvance = false; rule.setContent { Box(Modifier.fillMaxSize()) { App(null, onExit = {}) } }; rule.mainClock.advanceTimeBy(600)
    rule.onNodeWithTag("kid_picker").assertExists().performTouchInput { down(Offset(width * 0.75f, height / 2f)); up() }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(900)
    rule.onNodeWithTag("kid_picker").assertDoesNotExist(); assertEquals(1, Kids.now); assertEquals(0, Prefs.starBank().stars)
    rule.onNodeWithTag("kid_button").performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(300); rule.onNodeWithTag("kid_picker").performTouchInput { down(Offset(width * 0.25f, height / 2f)); up() }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(900)
    assertEquals(0, Kids.now); assertEquals(40, Prefs.starBank().stars)
  }
  @Test fun switchingTheSecondChildOffNeverMixesTheStars() {
    Prefs.sp!!.edit().putInt("stars", 40).commit(); Kids.setTwo(c, true); Kids.choose(c, 1); Prefs.sp!!.edit().putInt("stars", 7).commit()
    rule.mainClock.autoAdvance = false; rule.setContent { Box(Modifier.fillMaxSize()) { App("WORLD", onExit = {}) } }; rule.mainClock.advanceTimeBy(600)
    rule.runOnIdle { Finds.award!!("cloud") }; assertEquals("the app counts for the second child", 8, Prefs.starBank().stars)
    rule.runOnIdle { Kids.setTwo(c, false) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
    rule.runOnIdle { Finds.award!!("tree") }; assertEquals("one more for the first child", 41, Prefs.starBank().stars)
    Kids.setTwo(c, true); Kids.choose(c, 1); assertEquals("the second child's stay", 8, Prefs.starBank().stars)
  }
  @Test fun oneChildNeverSeesThePicker() { rule.mainClock.autoAdvance = false; rule.setContent { Box(Modifier.fillMaxSize()) { App(null, onExit = {}) } }; rule.mainClock.advanceTimeBy(600); rule.onNodeWithTag("kid_picker").assertDoesNotExist(); rule.onNodeWithTag("kid_button").assertDoesNotExist() }
}

/** Half-folded play. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w701dp-h841dp-port-xxhdpi")
class TabletopTest {
  @get:Rule val rule = createComposeRule()
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c); PlayOptions.load() }
  @After fun clean() { Tabletop.split = null; settle() }

  @Test fun onlyAHalfOpenFoldAcrossTheMiddleCounts() {
    assertEquals(1262f, Tabletop.split(true, true, 1260, 1262, 2523)!!, 0f); assertNull("flat", Tabletop.split(false, true, 1260, 1262, 2523)); assertNull("like a book", Tabletop.split(true, false, 0, 2103, 2103))
    assertNull("near the top", Tabletop.split(true, true, 300, 300, 2523)); assertNull(Tabletop.split(true, true, 0, 0, 0))
  }
  @Test fun theFriendsHopWithHerFingerSilently() { val sink = FakeSink(); val m = TableFriends(sink, Random(1)); m.follow(0.9f); assertEquals(0.9f, m.eye, 0f); assertEquals(1, m.hopAt.count { it >= 0f }); m.follow(7f); assertEquals(1f, m.eye, 0f); m.follow(Float.NaN); assertTrue(sink.animals.isEmpty() && sink.plays.isEmpty())
    m.touch(m.face(2, 900f, 400f), 900f, 400f); assertEquals(listOf(m.who[2]), sink.animals.map { it.first }) }
  /** Folding mid-game keeps the game: the same one goes on, in the lower half. */
  @Test fun aGameMovesDownAndBackUp() {
    rule.mainClock.autoAdvance = false; rule.setContent { Box(Modifier.fillMaxSize()) { App("PHONE", onExit = {}) } }; rule.mainClock.advanceTimeBy(500)
    Tabletop.split = 1262f; rule.waitForIdle(); rule.mainClock.advanceTimeBy(500)
    rule.onNodeWithTag("top_show").assertExists()
    rule.onRoot().performTouchInput { down(Offset(width / 2f, height * 0.3f)); up() }; rule.mainClock.advanceTimeBy(300)
    Tabletop.split = null; rule.waitForIdle(); rule.mainClock.advanceTimeBy(500); rule.onNodeWithTag("top_show").assertDoesNotExist(); assertEquals(Mode.PHONE, Problems.game)
  }
}

/** Parent settings, in pages. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w411dp-h797dp-port-xxhdpi")
class SettingsPagesTest {
  @get:Rule val rule = createComposeRule()
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c); PlayOptions.load(); SettingsPage.now = SettingsPage.PLAY }
  @After fun clean() { SettingsPage.now = SettingsPage.PLAY; Prefs.base!!.edit().clear().commit(); Kids.load(); Prefs.view(); PlayOptions.load(); Birthdays.load(); settle() }
  private fun open() { rule.mainClock.autoAdvance = false; rule.setContent { Box(Modifier.fillMaxSize()) { App("SETTINGS", onExit = {}) } }; rule.mainClock.advanceTimeBy(800) }
  private fun click(tag: String) { rule.onNodeWithTag(tag).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); rule.waitForIdle(); rule.mainClock.advanceTimeBy(300) }

  private fun everyPage() { open(); for ((p, text) in listOf("play" to "How it plays", "sound" to "Music volume", "family" to "Family photos", "time" to "Playtime", "phone" to "Backup")) { click("page_$p"); rule.onNodeWithText(text).assertExists(); rule.onNodeWithText("Back to play").assertIsDisplayed()
    for (q in SettingsPage.entries) rule.onNodeWithTag("page_${q.name.lowercase()}").assertIsDisplayed() } }
  @Test fun everyPageOpensFolded() = everyPage()
  @Config(qualifiers = "w841dp-h701dp-land-xxhdpi") @Test fun everyPageOpensUnfolded() = everyPage()
  @Config(qualifiers = "w851dp-h393dp-land-xxhdpi") @Test fun everyPageOpensOnAPhoneOnItsSide() = everyPage()

  @Test fun aGameIsLeftOutAndPutBack() { open(); click("game_TEA"); assertFalse(Mode.TEA in Prefs.enabled); click("game_TEA"); assertTrue(Mode.TEA in Prefs.enabled) }
  @Test fun theParrotListensOnlyWithTheMicrophoneAllowed() {
    org.robolectric.Shadows.shadowOf(c as android.app.Application).denyPermissions(android.Manifest.permission.RECORD_AUDIO); open(); assertFalse("off at first", PlayOptions.parrot); click("parrot"); assertFalse(PlayOptions.parrot)
    org.robolectric.Shadows.shadowOf(c as android.app.Application).grantPermissions(android.Manifest.permission.RECORD_AUDIO); click("parrot"); assertTrue(PlayOptions.parrot); PlayOptions.parrot = false; PlayOptions.load(); assertTrue("remembered", PlayOptions.parrot); click("parrot"); assertFalse(PlayOptions.parrot)
  }
  @Test fun aBirthdayIsAddedChangedAndRemoved() {
    SettingsPage.now = SettingsPage.FAMILY; open(); click("birthday_add"); assertEquals(1, Birthdays.list.size); assertNotNull("today's date first", Birthdays.today)
    rule.onNodeWithTag("birthday_name").performTextInput("Oma"); rule.waitForIdle(); rule.mainClock.advanceTimeBy(200); assertEquals("Oma", Birthdays.list[0].name)
    val was = Birthdays.list[0]; click("month_more"); assertEquals(was.month % 12 + 1, Birthdays.list[0].month); assertNull(Birthdays.today); click("candles_more"); assertEquals(4, Birthdays.list[0].candles); assertEquals("Oma", Birthdays.list[0].name)
    rule.onNodeWithText("Remove").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); rule.waitForIdle(); assertTrue(Birthdays.list.isEmpty())
  }
  @Test fun twoChildrenIsASwitch() { SettingsPage.now = SettingsPage.FAMILY; open(); click("two_kids"); assertTrue(Kids.two); rule.onNodeWithTag("kid_1").assertExists(); click("two_kids"); assertFalse(Kids.two) }
}
