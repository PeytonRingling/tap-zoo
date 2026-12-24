package com.peyton.toddlergame

import android.content.Context
import android.provider.Settings
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.*
import kotlin.random.Random

private const val W = 2208f; private const val H = 1840f; private const val FW = 1233f; private const val FH = 2391f
/** Every screen the games must fit, in dp, with a density. */
private val SCREENS = listOf(Triple(841f, 701f, 2.625f), Triple(411f, 797f, 2.625f), Triple(360f, 740f, 3f), Triple(740f, 360f, 3f), Triple(1280f, 800f, 2f), Triple(701f, 420f, 2.625f))
private fun run(secs: Float, step: (Float) -> Unit) = repeat((secs * 60).roundToInt()) { step(1 / 60f) }

/** What every v16 test starts and ends with: no choices made. */
abstract class V16Base {
  protected val c: Context = ApplicationProvider.getApplicationContext()
  @Before fun fresh() { Prefs.init(c); Prefs.base!!.edit().clear().commit(); Kids.load(); Prefs.view(); PlayOptions.load() }
  @After fun clean() { Prefs.base!!.edit().clear().commit(); Kids.load(); Prefs.view(); PlayOptions.load(); Ease.phoneStill = false; settle() }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class MemoryTest : V16Base() {
  private fun game(sink: FakeSink = FakeSink(), seed: Int = 3) = MemoryModel(sink, Random(seed)).apply { resize(W, H, 200f) }
  private fun MemoryModel.solve() { val seen = HashMap<Critter, Int>()
    for (i in boxes.indices) { if (boxes[i].openAt != null) continue; val j = seen[boxes[i].friend]; if (j != null) { tap(rects[j].center); tap(rects[i].center) } else seen[boxes[i].friend] = i } }

  @Test fun twoOfTheSameSpringOpenAndNothingClosesAgain() {
    val s = FakeSink(); val m = game(s); assertEquals(2, m.boxes.size)
    m.tap(m.rects[0].center); assertEquals("it says who is inside", m.boxes[0].friend, s.taps.last().first); assertNull(m.boxes[0].openAt)
    m.tap(m.rects[0].center); assertNull("the same box twice is no pair", m.boxes[0].openAt)
    m.tap(m.rects[1].center); assertTrue(m.boxes.all { it.openAt != null }); assertNotNull(m.doneAt)
    run(MemoryModel.PARTY + 0.2f) { m.step(it) }; assertEquals(1, m.round); assertTrue(m.boxes.none { it.openAt != null })
  }
  @Test fun aDifferentFriendIsNeverWrong() {
    val m = game(); m.solve(); run(4f) { m.step(it) }; m.solve(); run(4f) { m.step(it) }; assertEquals(3, m.boxes.size)
    val odd = m.boxes.indexOfFirst { b -> m.boxes.count { it.friend == b.friend } == 1 }; val pair = m.boxes.indices - odd
    m.tap(m.rects[pair[0]].center); m.tap(m.rects[odd].center); assertTrue(m.boxes.none { it.openAt != null }); assertEquals("the next is compared with the one before", odd, m.last)
    m.tap(m.rects[pair[0]].center); m.tap(m.rects[pair[1]].center); assertNotNull(m.boxes[pair[0]].openAt); assertNull(m.boxes[odd].openAt)
    run(4f) { m.step(it) }; assertNotNull("the one left over comes out by itself", m.boxes[odd].openAt); assertNotNull(m.doneAt)
  }
  @Test fun itGrowsWithTheRoundsAndTheAge() {
    val m = game(); val sizes = List(6) { m.boxes.size.also { m.solve(); run(8f) { d -> m.step(d) } } }; assertEquals(listOf(2, 2, 3, 3, 4, 4), sizes)
    PlayOptions.age = Ages.ONE; val one = game(); assertEquals(listOf(2, 2, 2, 2, 2, 2, 2, 2, 3), List(9) { one.boxes.size.also { one.solve(); run(8f) { d -> one.step(d) } } })
    PlayOptions.age = Ages.THREE; val three = game(); assertEquals(listOf(4, 4, 4, 6), List(4) { three.boxes.size.also { three.solve(); run(8f) { d -> three.step(d) } } })
  }
  @Test fun boxesAreBigAndClearOfTheHomeButton() { PlayOptions.age = Ages.THREE
    for ((w, h, d) in SCREENS) { val m = MemoryModel(FakeSink(), Random(1)); m.resize(w * d, h * d, 76f * d); repeat(4) { check(m, d, "$w"); m.solve(); run(8f) { m.step(it) } }; assertEquals(6, m.boxes.size) } }
  private fun check(m: MemoryModel, d: Float, name: String) { assertEquals(m.boxes.size, m.rects.size); for (r in m.rects) { assertTrue("$name ${r.width / d}", r.width >= 90 * d); assertTrue(r.left >= 0 && r.right <= m.w + 1 && r.bottom <= m.h + 1); assertFalse(r.overlaps(androidx.compose.ui.geometry.Rect(0f, 0f, 76f * d, 76f * d))) } }
  @Test fun leftAloneItRattlesThreeTimesAndStops() { val s = FakeSink(); val m = game(s); m.tap(m.rects[0].center); s.clear(); run(60f) { m.step(it) }; assertEquals(3, s.plays.size); assertEquals("the other one", 1, m.boxes.indexOfFirst { it.hintAt > 0f }) }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class FacesTest : V16Base() {
  private fun game(photos: Int = 0, s: FakeSink = FakeSink(), say: (Int) -> Float? = { null }) = FacesModel(photos, s, Random(4), say).apply { resize(W, H, 200f) }
  private fun FacesModel.tap(b: FaceBit) { down(1, place(b)); up(1); run(0.5f) { step(it) } }
  private fun FacesModel.drag(b: FaceBit, to: Offset) { down(1, Offset(b.x, b.y)); move(1, to); up(1) }
  private fun FacesModel.fill() { for (p in Feature.entries) tap(bits.first { it.bit.part == p }) }

  @Test fun sixPiecesTwoOfEach() { val m = game(); repeat(12) { assertEquals(6, m.bits.map { it.bit }.toSet().size); for (p in Feature.entries) assertEquals(2, m.bits.count { it.bit.part == p }); m.fill(); run(8f) { m.step(it) } }; assertEquals(12, m.round) }
  @Test fun aTapOrADropPutsItWhereItBelongsAndASecondOneSwaps() {
    val m = game(); val eyes = m.bits.filter { it.bit.part == Feature.EYES }; m.tap(eyes[0]); assertTrue(eyes[0].on); assertEquals(m.spot(Feature.EYES), eyes[0].at)
    m.drag(eyes[1], m.face + Offset(0f, m.r * 0.8f)); assertTrue(eyes[1].on); assertFalse(eyes[0].on); assertEquals("on a friend it snaps", m.spot(Feature.EYES), eyes[1].at)
    val nose = m.bits.first { it.bit.part == Feature.NOSE }; m.drag(nose, Offset(m.w * 0.98f, m.h * 0.98f)); assertFalse("let go elsewhere it goes home", nose.on)
    run(1f) { m.step(it) }; assertEquals(m.place(nose).x, nose.x, 2f)
  }
  @Test fun withAllThreeItWakesUpAndSpeaks() { val s = FakeSink(); val m = game(s = s); val who = m.friend; assertNull(m.aliveAt); m.fill(); assertNotNull(m.aliveAt); assertEquals(who, s.animals.last().first); run(8f) { m.step(it) }; assertEquals(1, m.round); assertNotEquals(who, m.friend); assertTrue(m.bits.none { it.on }) }
  @Test fun everyThirdFaceIsFamilyAndPiecesStayWhereTheyLand() {
    val said = ArrayList<Int>(); val m = game(2) { said += it; 3f }; assertEquals(-1, m.photo); m.fill(); run(8f) { m.step(it) }; m.fill(); run(8f) { m.step(it) }
    assertTrue(m.photo in 0..1); val nose = m.bits.first { it.bit.part == Feature.NOSE }; m.drag(nose, m.face + Offset(m.r * 0.5f, -m.r * 0.4f)); assertEquals(0.5f, nose.at.x, 0.02f); assertEquals(-0.4f, nose.at.y, 0.02f)
    run(0.5f) { m.step(it) }; m.drag(nose, m.face + Offset(-m.r * 0.5f, 0f)); assertEquals("and can be moved again", -0.5f, nose.at.x, 0.02f)
    for (p in listOf(Feature.EYES, Feature.MOUTH)) m.tap(m.bits.first { it.bit.part == p }); assertEquals(listOf(m.photo), said)
    run(3.2f) { m.step(it) }; assertEquals("the voice is never cut off", 2, m.round); run(3f) { m.step(it) }; assertEquals(3, m.round); assertEquals(-1, m.photo)
  }
  @Test fun everythingFitsEverywhere() { for ((w, h, d) in SCREENS) { val m = FacesModel(0, FakeSink(), Random(2)); m.resize(w * d, h * d, 76f * d); assertTrue("$w unit ${m.unit / d}", m.unit >= 72 * d)
    for (b in m.bits) { val p = m.place(b); assertTrue("$w $p", p.x - m.unit / 2 >= -1 && p.x + m.unit / 2 <= m.w + 1 && p.y + m.unit / 2 <= m.h + 1); assertTrue("$w apart from the face", (p - m.face).getDistance() > m.r + m.unit * 0.3f); assertFalse("home", p.x - m.unit / 2 < 76 * d && p.y - m.unit / 2 < 66 * d) } } }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class PlantsTest : V16Base() {
  private var day = 20000L; private var kept = ""
  private fun game(s: FakeSink = FakeSink(), saved: String = kept) = PlantModel(saved, s, Random(5), { day }) { kept = it }.apply { resize(W, H) }
  private fun PlantModel.water(i: Int) { val p = pot(i); down(1, Offset(p.center.x, p.top - 10f)); up(1); run(1.6f) { step(it) } }

  @Test fun aSeedSproutsAtOnceAndThenGrowsAStepADay() {
    val m = game(); m.water(0); assertNotNull(m.pots[0].plant); assertEquals(0, m.pots[0].stage); m.water(0); assertEquals("the first water", 1, m.pots[0].stage)
    repeat(5) { m.water(0) }; assertEquals("once a day", 1, m.pots[0].stage)
    for (st in 2..PlantModel.BLOOM) { day++; m.water(0); assertEquals(st, m.pots[0].stage); m.water(0); assertEquals(st, m.pots[0].stage) }
    val k = m.pots[0].plant!!; day++; m.water(0); assertNull("its pot is free", m.pots[0].plant); assertEquals(listOf(k), m.meadow)
  }
  @Test fun aLongHolidayHurtsNothing() { val m = game(); m.water(1); m.water(1); day++; m.water(1); day += 60; val back = game(); assertEquals(2, back.pots[1].stage); assertTrue(back.thirsty(back.pots[1])); back.water(1); assertEquals(3, back.pots[1].stage)
    day -= 400; back.water(1); assertEquals("a clock set back doesn't stop it either", 4, back.pots[1].stage) }
  @Test fun theGardenIsKept() { val m = game(); for (i in 0..2) { m.water(i); m.water(i) }; val was = m.pots.map { it.plant to it.stage }; assertEquals(was, game().pots.map { it.plant to it.stage }); assertEquals("four different ones", 3, was.mapNotNull { it.first }.toSet().size) }
  @Test fun aDamagedGardenIsOnlyEmptier() { for (bad in listOf("", "x", "|||", "SUNFLOWER", "SUNFLOWER,9,x;TULIP,2,3|NOPE,DAISY", "TULIP,99,5;-;;;;;;|", "a".repeat(5000))) { val m = game(saved = bad); assertTrue(m.pots.all { it.stage in 0..PlantModel.BLOOM }); m.water(3) } }
  @Test fun theMeadowNeverGrowsTooBig() { val m = game(); repeat(150) { for (i in 0..3) m.water(i); day++ }; assertEquals(PlantModel.MEADOW, m.meadow.size); assertTrue(kept.length < 1000); assertEquals(m.meadow.toList(), game().meadow.toList()) }
  @Test fun theCanFollowsTheFingerAndWatersAsItGoes() { val m = game(); for (i in 0..3) m.water(i); m.down(1, Offset(m.pot(0).center.x, m.pot(0).top)); for (i in 0..3) { m.move(1, Offset(m.pot(i).center.x, m.pot(i).top)); run(0.8f) { m.step(it) } }; assertTrue(m.pots.all { it.stage == 1 }); m.up(1); run(2f) { m.step(it) }; assertFalse(m.pouring) }
  @Test fun potsAreBigEverywhere() { for ((w, h, d) in SCREENS) { val m = PlantModel("", FakeSink(), Random(1), { 1L }); m.resize(w * d, h * d); for (i in 0..3) { val r = m.reach(i); assertTrue("$w $i ${r.width / d}x${r.height / d}", r.width >= 90 * d && r.height >= 90 * d); assertTrue("$w $i", m.pot(i).bottom <= m.h && r.top > 60 * d); for (j in 0 until i) assertFalse("$w pots $j $i", m.pot(i).overlaps(m.pot(j))) } } }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class PostTest : V16Base() {
  private fun game(s: FakeSink = FakeSink()) = PostModel(s, Random(6)).apply { resize(W, H) }
  private fun PostModel.drag(q: Parcel, to: Offset) { down(1, Offset(q.x, q.y)); move(1, to); up(1) }
  private fun PostModel.solve() { for (q in parcels.toList()) drag(q, hole(holes.indexOf(q.shape))); run(0.6f) { step(it) } }

  @Test fun aBlockGoesInItsOwnHoleOnly() {
    val m = game(); assertEquals(2, m.holes.size); assertEquals(4, m.parcels.size); val q = m.parcels[0]; val own = m.holes.indexOf(q.shape)
    m.drag(q, m.hole(1 - own)); assertNull(q.postAt); assertTrue("its own hole glows", m.glowAt[q.shape.ordinal] >= 0f); run(1f) { m.step(it) }; assertEquals("and it floats home", m.home(q.slot).x, q.x, 2f)
    m.drag(q, m.hole(own)); run(0.5f) { m.step(it) }; assertTrue(q.inside)
    val r = m.parcels[1]; m.down(2, Offset(r.x, r.y)); m.up(2); run(0.6f) { m.step(it) }; assertTrue("a tap posts it", r.inside)
  }
  @Test fun whenAllIsInAFriendComesOut() { val s = FakeSink(); val m = game(s); m.solve(); assertNotNull(m.doneAt); assertEquals(m.friend, s.animals.last().first); run(PostModel.PARTY + 0.1f) { m.step(it) }; assertEquals(1, m.round); assertTrue(m.parcels.none { it.inside }) }
  @Test fun moreHolesLater() { fun holes(n: Int) = game().let { m -> List(n) { m.holes.size.also { m.solve(); run(4f) { d -> m.step(d) } } } }
    assertEquals(listOf(2, 2, 3, 3, 4), holes(5)); PlayOptions.age = Ages.THREE; assertEquals(listOf(4, 4, 4, 5), holes(4)); PlayOptions.big = true; assertEquals(listOf(3, 3, 3, 3), holes(4)) }
  @Test fun holesAndBlocksFit() { PlayOptions.age = Ages.THREE; for ((w, h, d) in SCREENS) { val m = PostModel(FakeSink(), Random(2)); m.resize(w * d, h * d); repeat(4) { val name = "$w round $it"
    for (i in m.holes.indices) { val c = m.hole(i); assertTrue(name, c.x - m.r * 1.2f >= m.box.left - 1 && c.x + m.r * 1.2f <= m.box.right + 1 && c.y + m.r * 1.2f <= m.box.bottom + 1); for (j in 0 until i) assertTrue("$name apart", (m.hole(j) - c).getDistance() > m.r * 2.2f) }
    for (p in m.parcels) { val c = m.home(p.slot); assertFalse(name, m.box.inflate(m.r * 0.5f).contains(c)); assertTrue("$name $c", c.x - m.r >= 0 && c.x + m.r <= m.w && c.y - m.r >= 0 && c.y + m.r <= m.h) }
    assertTrue("$name: a finger may land ${m.r * 1.7f / d}", m.r * 1.7f * 2 >= 90 * d); m.solve(); run(4f) { m.step(it) } } } }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class BandTest : V16Base() {
  private fun game(voices: Int = 0, s: FakeSink = FakeSink(), sing: (Int) -> Float? = { null }) = BandModel(voices, s, sing).apply { resize(W, H, 200f) }
  @Test fun quietUntilSomeoneJoins() { val s = FakeSink(); val m = game(s = s); assertEquals(5, m.size); run(5f) { m.step(it) }; assertTrue(s.plays.isEmpty())
    m.tap(m.rects[0].center); s.clear(); run(2.4f) { m.step(it) }; assertEquals("four hits a bar", 4, s.plays.size); m.tap(m.rects[0].center); s.clear(); run(3f) { m.step(it) }; assertTrue(s.plays.isEmpty()) }
  @Test fun everyoneIsInTime() { val m = game(); m.tap(m.rects[2].center); run(1.1f) { m.step(it) }; m.tap(m.rects[3].center); val at = m.step; run(BandModel.BEAT * 8) { m.step(it) }; assertEquals("a player joins the beat that is running", at + 8, m.step) }
  @Test fun anotherPatternEachTime() {
    val all = BandModel.PATTERNS; assertEquals(4, all.size); for ((p, l) in all) for (a in l) { assertEquals("$p", BandModel.STEPS, a.size); assertTrue(a.all { it < 10 }); assertTrue(a.any { it >= 0 }) } }
  @Test fun voicesTakeTurnsAndNeverOverlap() {
    val sung = ArrayList<Pair<Int, Float>>(); lateinit var m: BandModel; m = game(2) { sung += it to m.t; 3f }; assertEquals(6, m.size); m.tap(m.rects[4].center); m.tap(m.rects[5].center); run(25f) { m.step(it) }
    assertTrue(sung.size >= 4); assertEquals(setOf(0, 1), sung.map { it.first }.toSet()); for ((a, b) in sung.zipWithNext()) assertTrue("${a.second} ${b.second}", b.second - a.second >= 3f)
  }
  @Test fun withoutVoicesTheCowSings() { val s = FakeSink(); val m = game(s = s); m.tap(m.rects[4].center); run(10f) { m.step(it) }; assertTrue(s.animals.size in 2..3); assertTrue(s.animals.all { it.first == Critter.COW }) }
  @Test fun leftAloneItNodsOff() { val m = game(); m.tap(m.rects[0].center); run(BandModel.REST - 2f) { m.step(it) }; assertTrue(m.playing); run(4f) { m.step(it) }; assertFalse(m.playing) }
  @Test fun playersAreBig() { for (v in 0..2) for ((w, h, d) in SCREENS) { val m = BandModel(v, FakeSink()); m.resize(w * d, h * d, 76f * d); for (r in m.rects) { assertTrue("$w ${r.width / d}x${r.height / d}", min(r.width, r.height) >= 90 * d); assertFalse(r.overlaps(androidx.compose.ui.geometry.Rect(0f, 0f, 76 * d, 76 * d))) } } }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class WordBookTest : V16Base() {
  private val said = ArrayList<Pair<Int, Int>>()
  private fun game(n: Int = 3, two: Boolean = false, s: FakeSink = FakeSink()) = WordBookModel(n, s) { i, l -> said += i to l; if (l == 0 || two) 1f else null }.apply { resize(W, H, 200f) }
  @Test fun itReadsItselfOnceAndRests() { val m = game(); run(40f) { m.step(it) }; assertTrue(m.end); assertFalse(m.reading); assertEquals(listOf(0, 1, 2), said.filter { it.second == 0 }.map { it.first }); m.tap(Offset(W / 2, H / 2)); run(1.5f) { m.step(it) }; assertEquals("a touch opens it again", 0, m.page) }
  @Test fun bothLanguagesOneAfterTheOther() { val m = game(two = true); run(3.2f) { m.step(it) }; assertEquals(listOf(0 to 0, 0 to 1), said); assertEquals(0, m.page) }
  @Test fun theArrowsTurnEitherWayAndTheMiddleSaysItAgain() {
    val m = game(5); run(1.2f) { m.step(it) }; m.tap(m.next.center); assertEquals(1, m.page); m.tap(m.next.center); assertEquals("one turn at a time", 1, m.page); run(1.2f) { m.step(it) }; assertEquals(1 to 0, said.last())
    said.clear(); m.tap(m.picture().center); assertEquals(1 to 0, said.last()); m.tap(m.prev.center); assertEquals(0, m.page); run(1f) { m.step(it) }; m.tap(m.prev.center); assertEquals("the first page stays", 0, m.page) }
  @Test fun aPageWithoutAVoiceStillTurns() { val m = WordBookModel(2, FakeSink()) { _, _ -> null }.apply { resize(W, H, 200f) }; run(15f) { m.step(it) }; assertTrue(m.end) }
  @Test fun arrowsAndPictureFit() { for ((w, h, d) in SCREENS) { val m = WordBookModel(3, FakeSink()) { _, _ -> null }; m.resize(w * d, h * d, 76f * d); for (a in listOf(m.prev, m.next)) { assertTrue("$w ${a.width / d}", a.width >= 90 * d - 1); assertTrue("$w $a", a.left >= -1 && a.right <= m.w + 1 && a.bottom <= m.h + 1 && a.top >= 76 * d) }
    val p = m.picture(); assertTrue("$w", m.book.contains(p.topLeft) && p.bottom <= m.book.bottom && p.right <= m.book.right); assertTrue("$w word ${m.label().height / d}", m.label().height >= 34 * d && m.label().width > 100 * d) } }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class AgesTest : V16Base() {
  @Test fun withoutAChoiceNothingIsDifferent() { assertEquals(Ages.ANY, Ages.now); assertEquals(listOf(2, 2, 3, 3, 4, 4), (0..5).map { Ages.steps(it, 2, 2, 4) }); assertEquals(0, Ages.level()); assertEquals(0, Ages.extra(99)); assertTrue(Mode.TILES.all { Ages.suits(it) }) }
  @Test fun slowerForTheLittleOnesFasterForTheBigOnes() {
    PlayOptions.age = Ages.ONE; assertEquals(2, Ages.steps(7, 2, 2, 4)); assertEquals(3, Ages.steps(8, 2, 2, 4)); assertEquals("never four", 3, Ages.steps(99, 2, 2, 4))
    PlayOptions.age = Ages.THREE; assertEquals(4, Ages.steps(0, 2, 2, 4)); assertEquals(2, Guide().level); assertEquals(6, PuzzleModel.cells(6).size)
    val m = PuzzleModel(3, FakeSink(), Random(1)); m.resize(W, H); assertEquals(4, m.pieces.size) }
  @Test fun aFewGamesAtATimeFitTheAge() {
    val all = Mode.TILES.toSet(); PlayOptions.age = Ages.ONE
    for (w in 0..20) { val s = Rotation.shown(all, listOf(Mode.PUZZLE), 20000L + 7 * w); assertEquals(8, s.size); assertEquals("only the pinned one", setOf(Mode.PUZZLE), s.filter { it in Ages.LATER }.toSet()) }
    val few = Ages.LATER + setOf(Mode.PAINT, Mode.BEDTIME); assertTrue("too few left: the others fill up", Rotation.shown(few + Mode.TRAIN, emptyList(), 20000L).size == 8)
  }
  @Test fun eachChildHasTheirOwn() {
    PlayOptions.age = Ages.THREE; PlayOptions.big = true; PlayOptions.holidays = setOf(Holiday.EASTER); PlayOptions.save(); Kids.setTwo(c, true); Kids.choose(c, 1)
    assertEquals(Ages.ANY, PlayOptions.age); assertFalse(PlayOptions.big); assertEquals("the family's", setOf(Holiday.EASTER), PlayOptions.holidays); PlayOptions.age = Ages.ONE; PlayOptions.save()
    Kids.choose(c, 0); assertEquals(Ages.THREE, PlayOptions.age); assertTrue(PlayOptions.big); Kids.choose(c, 1); assertEquals(Ages.ONE, PlayOptions.age)
  }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class HolidayTest : V16Base() {
  private fun d(s: String) = LocalDate.parse(s)
  @Test fun theDaysAreRight() {
    assertEquals(listOf("2026-04-05", "2027-03-28", "2028-04-16", "2030-04-21", "2038-04-25"), listOf(2026, 2027, 2028, 2030, 2038).map { Holiday.easter(it).toString() })
    for ((h, on) in listOf(Holiday.THANKSGIVING to "2026-11-26", Holiday.THANKSGIVING to "2028-11-23", Holiday.LUNAR to "2027-02-06", Holiday.DIWALI to "2027-10-29", Holiday.HANUKKAH to "2026-12-04", Holiday.HANUKKAH to "2027-12-31", Holiday.CHRISTMAS to "2030-12-24", Holiday.HALLOWEEN to "2029-10-31", Holiday.NEW_YEAR to "2026-12-31", Holiday.NEW_YEAR to "2027-01-03", Holiday.VALENTINE to "2027-02-14", Holiday.EID to "2027-03-10")) assertTrue("$h $on", h.on(d(on)))
    for ((h, off) in listOf(Holiday.THANKSGIVING to "2026-11-27", Holiday.VALENTINE to "2027-02-15", Holiday.HALLOWEEN to "2029-11-01", Holiday.NEW_YEAR to "2027-01-04", Holiday.CHRISTMAS to "2030-12-27", Holiday.HANUKKAH to "2026-12-12", Holiday.EASTER to "2026-05-01")) assertFalse("$h $off", h.on(d(off)))
  }
  @Test fun eachComesOnceAYearAndForNoLongerThanItShould() { for (h in Holiday.entries) for (y in 2026..2040) { val days = generateSequence(LocalDate.of(y, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == y }.count { h.on(it) }; assertTrue("$h $y $days", days in 1..26) } }
  @Test fun noYearCanCrashIt() { for (y in listOf(1970, 1999, 2025, 2041, 2100)) for (h in Holiday.entries) h.on(LocalDate.of(y, 12, 25)); assertEquals(8, Holiday.candles(LocalDate.of(2041, 12, 1))) }
  @Test fun onlyWhatAParentPicked() { val x = d("2026-12-05"); assertEquals(emptyList<Holiday>(), Holiday.today(emptySet(), x)); assertEquals(listOf(Holiday.HANUKKAH, Holiday.CHRISTMAS), Holiday.today(setOf(Holiday.CHRISTMAS, Holiday.HANUKKAH, Holiday.EASTER), x)); assertEquals(2, Holiday.candles(x)); assertEquals(emptySet<Holiday>(), PlayOptions.holidays) }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class EaseTest : V16Base() {
  @Test fun carModeIsSoftStillAndSlow() {
    val loud = Prefs.volumeGain(4); PlayOptions.car = true; assertTrue(Prefs.volumeGain(4) < loud * 0.4f); assertTrue(PlayOptions.calm); assertFalse("the parent's own switch stays as it was", PlayOptions.calmChosen)
    PlayOptions.few = false; val s = PlayOptions.shown(Mode.TILES.toSet(), 20000L); assertEquals(PlayOptions.RIDE, s); for (m in listOf(Mode.BALLPIT, Mode.PARROT, Mode.DRUMS, Mode.FIREWORKS, Mode.TOGETHER)) assertFalse(m in s)
    assertEquals("with none of them left on, what is on stays", setOf(Mode.DRUMS), PlayOptions.shown(setOf(Mode.DRUMS), 20000L)); PlayOptions.few = true; assertEquals(8, PlayOptions.shown(Mode.TILES.toSet(), 20000L).size)
    PlayOptions.save(); PlayOptions.car = false; PlayOptions.load(); assertTrue("until it is switched off", PlayOptions.car); assertFalse(Prefs.sp!!.getBoolean("calm", true))
  }
  @Test fun noVibrationInTheCar() { val v = c.getSystemService(android.os.Vibrator::class.java); Fx.vib = v; Fx.haptics = true; val sh = org.robolectric.Shadows.shadowOf(v); PlayOptions.car = true; Fx.tap(true); assertFalse(sh.isVibrating && sh.milliseconds > 0); Fx.vib = null }
  @Test fun biggerTargetsMeansFewerBiggerThings() {
    PlayOptions.big = true; assertEquals(5, Rotation.shown(Mode.TILES.toSet(), emptyList(), 20000L).size); assertTrue(MenuModel.pages(40) > 3); assertTrue(MenuModel.onPage(List(40) { it }, 0).size < MenuModel.BIG_PAGE)
    assertEquals("nothing gets lost", List(40) { it }, (0 until MenuModel.pages(40)).flatMap { MenuModel.onPage(List(40) { it }, it) }); assertEquals(3, Ages.steps(99, 2, 2, 4))
    val m = SortModel(FakeSink(), Random(1)); m.resize(W, H); val b = m.balls[0]; m.down(1, Offset(b.x, b.y - m.r * 2.1f)); assertTrue("a near miss counts", m.balls.any { it.finger == 1L })
  }
  @Test fun thePhonesOwnSwitchCounts() { assertFalse(PlayOptions.still); Settings.Global.putFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f); Ease.load(c); assertTrue(PlayOptions.still); assertEquals(0f, Ease.drift(9f), 0f)
    Settings.Global.putFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f); Ease.load(c); assertFalse(PlayOptions.still) }
  @Test fun strongerColorsKeepBlackBlackAndWhiteWhite() { val m = Ease.matrix().values
    fun out(row: Int, r: Float, g: Float, b: Float) = m[row * 5] * r + m[row * 5 + 1] * g + m[row * 5 + 2] * b + m[row * 5 + 4]
    for (row in 0..2) { assertTrue(out(row, 0f, 0f, 0f) <= 0f); assertTrue(out(row, 255f, 255f, 255f) >= 255f); assertEquals(127.5f, out(row, 127.5f, 127.5f, 127.5f), 0.5f) } }
}
