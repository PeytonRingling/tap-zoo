package com.peyton.toddlergame

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.hypot
import kotlin.random.Random

private const val W = 2523f; private const val H = 2103f; private const val FW = 1233f; private const val FH = 2391f
private const val CORNER = 228f
private val SCREENS = listOf(W to H, FW to FH, 1179f to 2553f, 2553f to 1179f)
private val ODD = listOf(Offset(Float.NaN, 5f), Offset(5f, Float.POSITIVE_INFINITY))

/** My words: tap to hear, and the owl's question. */
class WordsTest {
  private val s = FakeSink(); private val said = ArrayList<Int>(); private var leads = 0; private var lead: Float? = 0.8f
  private fun model(n: Int = 4, voiced: (Int) -> Boolean = { true }) = WordsModel(s, Random(3), voiced, { leads++; lead }, { if (voiced(it)) { said += it; 0.7f } else null }).apply { setup(n, W, H, CORNER, 270f, 309f) }
  private fun WordsModel.run(secs: Float) = repeat((secs * 60).toInt()) { step(1 / 60f) }
  private fun WordsModel.tap(i: Int) = touch(board.rects[i].center)

  @Test fun aTapSaysTheWord() { val m = model(); m.tap(2); assertEquals(listOf(2), said); assertFalse(m.asking) }
  @Test fun withoutARecordingItStillAnswers() { val m = model(voiced = { it != 1 }); m.tap(1); assertTrue(s.plays.any { it.data === Sfx.chime }) }
  @Test fun theOwlAsksAndTheRightOneGetsACheerThenAnotherQuestion() {
    val m = model(); m.touch(m.button.center); assertTrue(m.asking); assertEquals(1, leads); assertTrue("first the question", said.isEmpty())
    m.run(1.2f); assertEquals("then the word", listOf(m.target), said)
    val was = m.target; m.tap(was); assertNotNull(m.foundAt); assertTrue(s.plays.any { it.data === Sfx.chime })
    m.run(4f); assertNull(m.foundAt); assertTrue(m.asking); assertNotEquals("never the same thing twice in a row", was, m.target)
  }
  @Test fun anotherThingJustSaysItsWordAndTheQuestionComesAgain() {
    val m = model(); m.touch(m.button.center); m.run(1.2f); said.clear(); val other = (0..3).first { it != m.target }
    m.tap(other); assertEquals(listOf(other), said); assertNull(m.foundAt); m.run(3f); assertEquals(2, leads); assertEquals(m.target, said.last())
  }
  @Test fun leftAloneItStopsAsking() { val m = model(); m.touch(m.button.center); m.run(90f); assertFalse(m.asking); assertEquals(1 + WordsModel.MAX_IDLE, leads); val n = leads; m.run(60f); assertEquals(n, leads) }
  @Test fun withoutAParentsQuestionTheWordAloneAsks() { lead = null; val m = model(); m.touch(m.button.center); assertEquals(listOf(m.target), said) }
  @Test fun onlyThingsWithAWordAreAskedFor() {
    val m = model(voiced = { it == 0 || it == 3 }); repeat(6) { m.ask(); assertTrue(m.target in listOf(0, 3)) }
    assertEquals("one word is nothing to choose from", 0f, model(voiced = { it == 0 }).button.width, 0f)
  }
  @Test fun aThingRemovedMidQuestionEndsIt() { val m = model(); m.ask(); m.setup(1, W, H, CORNER, 270f, 309f); assertFalse(m.asking); m.run(10f) }
  @Test fun everyThingIsBigAndClearOfTheOwl() {
    for ((w, h) in SCREENS) for (n in 1..WordPhotos.LIMIT) { val m = model(n); m.setup(n, w, h, CORNER, 270f, 309f)
      m.board.rects.forEachIndexed { i, r -> assertTrue("$w x $h, $n: ${r.width}", r.width >= 270f); assertTrue(r.left >= 0f && r.right <= w && r.bottom <= h)
        if (n >= 2) { assertFalse("$w x $h $n/$i under the owl", r.overlaps(m.button)); assertTrue(m.button.bottom <= h) } } }
  }
  @Test fun oddInput() { val m = model(); ODD.forEach(m::touch); m.step(Float.NaN); m.setup(0, W, H, CORNER, 270f, 309f); m.touch(Offset(5f, 5f)); m.ask(); m.run(1f) }
}

/** Counting ducks. */
class CountTest {
  private val s = FakeSink(); private val said = ArrayList<Int>()
  private fun model(w: Float = W, h: Float = H) = CountModel(s) { said += it }.apply { resize(w, h) }
  private fun CountModel.run(secs: Float) = repeat((secs * 60).toInt()) { step(1 / 60f) }
  private val anywhere = Offset(W * 0.9f, H * 0.95f)

  @Test fun everyTapSendsOneDuckAndCountsUp() {
    val m = model(); assertEquals(3, m.ducks.size)
    m.touch(anywhere); m.run(1f); assertEquals(listOf(1), said); assertEquals(1, m.inWater)
    m.touch(anywhere); m.run(1f); m.touch(anywhere); m.run(1f); assertEquals(listOf(1, 2, 3), said); assertNotNull(m.fullAt)
    m.run(3f); assertEquals("counted together once more", listOf(1, 2, 3, 1, 2, 3), said)
    m.run(5f); assertEquals(1, m.round); assertEquals(0, m.inWater)
  }
  @Test fun theNotesClimb() { val m = model(); repeat(3) { m.touch(anywhere); m.run(1f) }; val xs = s.plays.mapNotNull { p -> Sfx.xylo.indexOfFirst { it === p.data }.takeIf { it >= 0 } }; assertEquals(listOf(0, 1, 2), xs.take(3)) }
  @Test fun quickTapsWaitTheirTurnSoEveryNumberIsHeard() {
    val m = model(); repeat(10) { m.touch(anywhere) }; val at = ArrayList<Float>()
    repeat(300) { val n = said.size; m.step(1 / 60f); if (said.size > n && at.size < 3) at += m.t }
    assertEquals(listOf(1, 2, 3), said.take(3)); at.zipWithNext { a, b -> assertTrue("${b - a}", b - a >= CountModel.GAP - 0.05f) }
  }
  @Test fun aDuckOnTheWaterSaysItsNumberAgain() { val m = model(); m.touch(anywhere); m.run(1f); m.touch(anywhere); m.run(1f); said.clear(); m.touch(m.at(m.ducks[0])); assertEquals(listOf(1), said); assertEquals(2, m.inWater) }
  @Test fun threeThenFourThenFive() {
    val m = model(); val goals = ArrayList<Int>(); repeat(8) { goals += m.ducks.size; repeat(m.ducks.size) { m.touch(anywhere); m.run(0.9f) }; val r = m.round; while (m.round == r) m.run(0.5f) }
    assertEquals(listOf(3, 3, 3, 4, 4, 4, 5, 5), goals)
  }
  @Test fun ducksAreApartAndOnScreen() { for ((w, h) in SCREENS) { val m = model(w, h); for (n in listOf(m.ducks)) { val at = n.map { m.bank(it.slot) } + n.map { m.water(it.slot) }
    at.forEach { assertTrue(it.x - m.r > 0 && it.x + m.r < w && it.y + m.r < h && it.y - m.r > 0) } ; n.zipWithNext { a, b -> assertTrue((m.bank(a.slot) - m.bank(b.slot)).getDistance() > m.r * 1.6f) } } } }
  @Test fun foldingMidHopCarriesOn() { val m = model(); m.touch(anywhere); m.run(0.2f); m.resize(FW, FH); m.run(1f); assertEquals(1, m.inWater); m.at(m.ducks[0]).let { assertTrue(it.x in 0f..FW && it.y in 0f..FH) } }
  @Test fun oddInput() { val m = CountModel(s); m.touch(Offset(1f, 1f)); m.step(1f); m.resize(0f, 0f); m.resize(W, H); ODD.forEach(m::touch); m.step(Float.NaN); assertEquals(0, m.inWater) }
}

/** Flashlight in the barn. */
class BarnTest {
  private val s = FakeSink()
  private fun model(seed: Int = 1, w: Float = W, h: Float = H) = BarnModel(s, Random(seed)).apply { resize(w, h, CORNER) }
  private fun BarnModel.run(secs: Float) = repeat((secs * 60).toInt()) { step(1 / 60f) }

  @Test fun lightWakesWhoeverItFinds() {
    val m = model(); val a = m.animals[0]; m.down(1, Offset(W * 0.02f, H * 0.98f)); m.run(0.5f); assertTrue(m.animals.all { it.awakeAt == null })
    m.move(1, m.at(a)); m.run(0.1f); assertNull("not from a flick past", a.awakeAt); m.run(0.4f); assertNotNull(a.awakeAt); assertEquals(listOf(a.k), s.animals.map { it.first })
  }
  @Test fun aTapIsEnoughToo() { val m = model(); m.down(1, m.at(m.animals[1])); m.up(1); m.run(0.6f); assertNotNull(m.animals[1].awakeAt) }
  @Test fun everyoneAwakeTurnsTheLampOnThenANewBarn() {
    val m = model(); val kinds = m.animals.map { it.k }; assertEquals(1f, m.dark(), 0f)
    m.animals.forEach { m.down(1, m.at(it)); m.run(0.5f); m.up(1) }; assertNotNull(m.doneAt); m.run(1.6f); assertEquals("the lamp is on", 0f, m.dark(), 0f)
    m.run(5f); assertEquals(1, m.round); assertEquals("and dusk is back", 1f, m.dark(), 0f); assertTrue(m.animals.none { it.k in kinds })
  }
  @Test fun theLightFadesAfterTheFingerAndNothingStaysOn() { val m = model(); m.down(1, Offset(5f, 5f)); m.up(1); m.run(BarnModel.LINGER + 0.1f); assertTrue(m.lights.isEmpty()) }
  @Test fun leftAloneASleeperStirs() { val m = model(); m.run(BarnModel.IDLE + 0.3f); assertTrue(m.stirring >= 0); assertTrue("without a sound", s.animals.isEmpty() && s.plays.isEmpty()) }
  @Test fun sleepersAreApartOnScreenAndClearOfTheHomeButton() {
    for ((w, h) in SCREENS) for (seed in 1..20) { val m = model(seed, w, h)
      repeat(6) { val at = m.animals.map { m.at(it) }
        at.forEach { assertTrue("$w x $h $it r ${m.r}", it.x - m.r > 0 && it.x + m.r < w && it.y + m.r < h && it.y - m.r > 0); assertFalse(it.x - m.r < CORNER && it.y - m.r < CORNER) }
        for (i in at.indices) for (j in i + 1 until at.size) assertTrue("$w x $h apart", (at[i] - at[j]).getDistance() > m.r * 1.9f)
        m.animals.forEach { m.down(1, m.at(it)); m.run(0.5f); m.up(1) }; val r = m.round; while (m.round == r) m.run(0.5f) } }
  }
  @Test fun theLightFollowsTheFold() { val m = model(); m.down(1, m.at(m.animals[0])); m.resize(FW, FH, CORNER); assertEquals(0f, (m.lights.getValue(1).p - m.at(m.animals[0])).getDistance(), 1f) }
  @Test fun oddInput() { val m = BarnModel(s, Random(1)); m.down(1, Offset(1f, 1f)); m.step(1f); m.resize(W, H); ODD.forEach { m.down(2, it); m.move(3, it) }; m.step(Float.NaN); m.up(9); assertFalse(2L in m.lights) }
}

/** Dress-up. */
class DressTest {
  private val s = FakeSink()
  private fun model(w: Float = W, h: Float = H) = DressModel(s, Random(2)).apply { resize(w, h, CORNER) }
  private fun DressModel.run(secs: Float) = repeat((secs * 60).toInt()) { step(1 / 60f) }
  private fun DressModel.p(c: Cloth) = pieces[c.ordinal]
  private fun DressModel.tap(c: Cloth) { val q = p(c); down(1, Offset(q.x, q.y)); up(1); run(0.8f) }
  private fun DressModel.drag(c: Cloth, to: Offset) { val q = p(c); down(1, Offset(q.x, q.y)); move(1, to); up(1); run(0.8f) }

  @Test fun droppedAnywhereOnTheFriendItGoesWhereItBelongs() { val m = model(); m.drag(Cloth.RAIN, m.head); val q = m.p(Cloth.RAIN); assertTrue(q.worn); assertEquals(0f, (Offset(q.x, q.y) - m.spot(Wear.FEET)).getDistance(), 5f) }
  @Test fun aTapSendsItByItself() { val m = model(); m.tap(Cloth.CROWN); assertTrue(m.p(Cloth.CROWN).worn) }
  @Test fun droppedElsewhereItFloatsHome() { val m = model(); m.drag(Cloth.SCARF, Offset(m.head.x - m.r * 2f, H * 0.98f)); val q = m.p(Cloth.SCARF); assertFalse(q.worn); assertEquals(0f, (Offset(q.x, q.y) - m.place(Cloth.SCARF)).getDistance(), 5f) }
  @Test fun aNewHatSwapsWithTheOld() { val m = model(); m.tap(Cloth.CROWN); m.tap(Cloth.PARTY); assertEquals(listOf(Cloth.PARTY), m.worn.map { it.cloth }); val q = m.p(Cloth.CROWN); assertEquals(0f, (Offset(q.x, q.y) - m.place(Cloth.CROWN)).getDistance(), 5f) }
  @Test fun anyMixDancesOnATap() { val m = model(); m.tap(Cloth.STARS); s.clear(); m.down(1, m.head); assertTrue(m.dancing); assertTrue(s.plays.any { it.data === Sfx.march }); m.run(3f); assertFalse(m.dancing); assertTrue("and keeps its clothes", m.p(Cloth.STARS).worn) }
  @Test fun everyPlaceFilledIsTheBigDanceThenANewFriend() {
    val m = model(); val was = m.friend; listOf(Cloth.STRAW, Cloth.ROUND, Cloth.SCARF).forEach { m.tap(it) }; assertFalse(m.finale); m.tap(Cloth.SNEAKERS); assertTrue(m.finale && m.dancing)
    m.run(DressModel.DANCE + 1f); assertNotEquals(was, m.friend); assertTrue(m.worn.isEmpty())
  }
  @Test fun theWardrobeIsBigClearOfTheFriendAndTheHomeButton() {
    for ((w, h) in SCREENS) { val m = model(w, h); assertTrue("$w x $h: ${m.unit}", m.unit >= 270f)
      for (c in Cloth.entries) { val p = m.place(c); val u = m.unit * 0.46f
        assertTrue("$w x $h $c on screen", p.x - u >= 0 && p.x + u <= w && p.y - u >= 0 && p.y + u <= h); assertFalse("$w x $h $c under home", p.x - u < CORNER * 0.95f && p.y - u < CORNER * 0.9f)
        assertFalse("$w x $h $c on the friend", m.touchesFriend(p)); for (d in Cloth.entries) if (d != c) assertTrue((m.place(d) - p).getDistance() > u * 1.9f) }
      assertTrue("feet on screen", m.spot(Wear.FEET).y + m.r * 0.4f <= h); assertTrue("hat on screen", m.head.y - m.r * 2.3f >= 0f) }
  }
  @Test fun foldingKeepsClothesOnAndTheRestInPlace() { val m = model(); m.tap(Cloth.CROWN); m.resize(FW, FH, CORNER); val a = m.p(Cloth.CROWN); assertEquals(m.spot(Wear.HEAD).x, a.x, 1f); m.pieces.filter { !it.worn }.forEach { assertEquals(m.place(it.cloth).x, it.x, 1f) }; m.tap(Cloth.RAIN); assertTrue(m.p(Cloth.RAIN).worn) }
  @Test fun aPieceHeldDuringTheBigDanceComesHome() {
    val m = model(); listOf(Cloth.STRAW, Cloth.ROUND, Cloth.SCARF).forEach { m.tap(it) }; val q = m.p(Cloth.PARTY); m.down(5, Offset(q.x, q.y)); m.tap(Cloth.RAIN); assertTrue(m.finale); m.up(5); m.run(1f)
    assertFalse(q.worn); assertEquals(m.place(Cloth.PARTY).x, q.x, 5f)
  }
  @Test fun oddInput() { val m = DressModel(s, Random(1)); m.down(1, Offset(1f, 1f)); m.step(1f); m.resize(W, H); ODD.forEach { m.down(2, it); m.move(2, it) }; m.step(Float.NaN); m.up(9) }
}

/** Play together: two sides, a ball and a balloon. */
class TogetherTest {
  private val s = FakeSink()
  private fun model(w: Float = W, h: Float = H) = TogetherModel(s, Random(4)).apply { resize(w, h, CORNER) }
  private fun TogetherModel.run(secs: Float) = repeat((secs * 60).toInt()) { step(1 / 60f) }
  private fun TogetherModel.half(side: Int) = point(if (side == 0) 0.35f else 0.65f, 0.95f)

  @Test fun aTouchOnTheBallsSideSendsItAcross() {
    for ((w, h) in SCREENS) { val m = model(w, h); assertEquals(0, m.side); assertEquals(0, m.sideOf(m.ball())); assertTrue((m.ball() - m.friend(0)).getDistance() > m.friendR + m.ballR); m.touch(m.half(0)); assertTrue(m.rolling); m.run(1.2f); assertEquals(1, m.side); assertEquals(1, m.sideOf(m.ball())); assertEquals(1, m.rolls) }
  }
  @Test fun aTouchOnTheOtherSideDoesNothingToIt() { val m = model(); m.touch(m.half(1)); assertFalse(m.rolling); assertEquals(0, m.side); assertTrue("but it answers", s.plays.isNotEmpty()) }
  @Test fun theBalloonNeedsBothSides() {
    val m = model(); repeat(TogetherModel.ROLLS) { m.touch(m.half(m.side)); m.run(1.3f) }; assertEquals(Turn.BALLOON, m.turn)
    repeat(20) { m.touch(m.half(0)); m.run(0.2f) }; assertEquals(TogetherModel.PUMPS, m.pumps[0]); assertNull("one side alone fills only its half", m.popAt)
    repeat(TogetherModel.PUMPS) { m.touch(m.half(1)); m.run(0.2f) }; assertNotNull(m.popAt); m.run(1f); assertTrue(s.plays.any { it.data === Sfx.balloonPop })
    m.run(4f); assertEquals(Turn.BALL, m.turn); assertEquals(1, m.games); assertEquals("the other side starts", 1, m.side); assertEquals(1, m.sideOf(m.ball()))
  }
  @Test fun bothSidesAtOnceBothCount() { val m = model(); repeat(TogetherModel.ROLLS) { m.touch(m.half(m.side)); m.run(1.3f) }; m.touch(m.half(0)); m.touch(m.half(1)); assertArrayEquals(intArrayOf(1, 1), m.pumps) }
  @Test fun friendsLaughWhenTouched() { val m = model(); m.touch(m.friend(1)); assertEquals(listOf(m.friends[1]), s.animals.map { it.first }) }
  @Test fun aStormOfTapsNeverLosesTheBall() { val m = model(); val r = Random(9); repeat(4000) { if (it % 3 == 0) m.touch(Offset(r.nextFloat() * W, r.nextFloat() * H)); m.step(1 / 60f); val b = m.ball(); assertTrue(b.x in m.ballR..W - m.ballR && b.y in m.ballR..H - m.ballR) }; assertTrue(m.games > 0) }
  @Test fun foldingTurnsTheSidesAndKeepsTheBall() { val m = model(); m.touch(m.half(0)); m.run(0.3f); m.resize(FW, FH, CORNER); m.run(1.2f); assertTrue(m.tall); assertEquals(1, m.sideOf(m.ball())); m.touch(m.half(1)); m.run(1.2f); assertEquals(0, m.side) }
  @Test fun friendsAreOnScreen() { for ((w, h) in SCREENS) { val m = model(w, h); for (i in 0..1) { val c = m.friend(i); assertTrue("$w x $h", c.x - m.friendR >= 0 && c.x + m.friendR <= w && c.y - m.friendR >= 0 && c.y + m.friendR <= h); assertTrue(m.dot(i, 2).let { (it - c).getDistance() > m.friendR && (it - Offset(w / 2, h / 2)).getDistance() > m.m * 0.24f }) } } }
  @Test fun oddInput() { val m = TogetherModel(s, Random(1)); m.touch(Offset(1f, 1f)); m.step(1f); m.resize(W, H); ODD.forEach(m::touch); m.step(Float.NaN); assertFalse(m.rolling) }
}

/** Color mixing in Paint. */
class MixTest {
  private val s = FakeSink()
  private fun model(w: Float = W, h: Float = H) = MixModel(s, Random(4)).apply { resize(w, h, 300f) }
  private fun MixModel.run(secs: Float) = repeat((secs * 60).toInt()) { step(1 / 60f) }
  private fun MixModel.blob(mix: Int) = blobs.first { it.mix == mix }
  private fun MixModel.push(a: Int, b: Int) { val x = blob(a); val y = blob(b); down(1, Offset(x.x, x.y)); move(1, Offset(y.x, y.y)); step(1 / 60f) }

  @Test fun twoBlobsMakeTheirColor() { for ((a, b) in listOf(1 to 2, 1 to 4, 2 to 4)) { val m = model(); m.push(a, b); assertEquals(a or b, m.made); assertEquals(2, m.blobs.size) } }
  @Test fun allThreeMakeMudAndAMonkeyComes() { val m = model(); m.push(1, 2); m.up(1); m.run(0.6f); m.push(4, 3); assertEquals(7, m.made); assertEquals(1, m.blobs.size); assertEquals(Critter.MONKEY, s.animals.last().first) }
  @Test fun aTapLetsItComeApartAgain() { val m = model(); m.push(1, 2); m.up(1); m.run(0.6f); val b = m.blob(3); m.down(2, Offset(b.x, b.y)); m.up(2); assertEquals(setOf(1, 2, 4), m.blobs.map { it.mix }.toSet()); m.run(2f)
    for (i in m.blobs.indices) for (j in i + 1 until m.blobs.size) assertTrue("they rest apart", hypot(m.blobs[i].x - m.blobs[j].x, m.blobs[i].y - m.blobs[j].y) > (m.r(m.blobs[i]) + m.r(m.blobs[j])) * 0.95f) }
  @Test fun leftAloneItComesApartToo() { val m = model(); m.push(1, 4); m.up(1); m.run(MixModel.APART + 0.5f); assertEquals(3, m.blobs.size) }
  @Test fun restingBlobsNeverMixByThemselves() { for ((w, h) in SCREENS) { val m = model(w, h); m.run(20f); assertEquals("$w x $h", 3, m.blobs.size) } }
  @Test fun blobsStayOnScreenOverAFold() { val m = model(); val b = m.blob(4); m.down(1, Offset(b.x, b.y)); m.move(1, Offset(W * 2, H * 2)); m.resize(FW, FH, 300f); m.blobs.forEach { assertTrue(it.x + m.r(it) <= FW + 1f && it.y + m.r(it) <= FH + 1f && it.x >= 0 && it.y >= 0) } }
  @Test fun oddInput() { val m = MixModel(s); m.down(1, Offset(1f, 1f)); m.step(1f); m.resize(W, H); ODD.forEach { m.down(2, it); m.move(2, it) }; m.step(Float.NaN); m.up(9); m.drop() }
}

/** The parent's own goodnight and goodbye, and what a backup holds. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class MessagesTest {
  private val c = ApplicationProvider.getApplicationContext<Context>()
  private val family = FamilyStore(c.filesDir); private val words = FamilyStore(WordPhotos.root(c)); private val messages = Message.store(c)
  @After fun clean() { c.filesDir.deleteRecursively(); Photos.reset(); WordPhotos.reset(); settle() }
  private fun put(f: File, n: Int, b: Byte = 7) { f.parentFile!!.mkdirs(); f.writeBytes(ByteArray(n) { b }) }

  @Test fun theFamilysCleanUpLeavesThemAlone() {
    put(File(family.photos, "a.jpg"), 10); Message.entries.forEach { put(messages.voiceFor(it.file), 4000) }; put(family.voiceFor(File("gone.jpg")), 4000)
    Photos.load(c); WordPhotos.load(c); assertFalse(family.voiceFor(File("gone.jpg")).exists()); Message.entries.forEach { assertTrue(messages.hasVoice(it.file)) }
  }
  @Test fun nothingRecordedIsSilence() { Message.entries.forEach { assertNull(it.play(c)) } }
  @Test fun goodnightIsDueOnceNearTheEnd() {
    val m = BedtimeModel(10, FakeSink(), Random(1)); var due = 0; var at = 0f
    repeat(((m.total + 30) * 10).toInt()) { m.step(0.1f); if (m.goodnightDue()) { due++; at = m.t } }
    assertEquals(1, due); assertEquals(m.total - BedtimeModel.GOODNIGHT, at, 0.2f); assertTrue("the lullaby is almost gone by then", BedtimeModel(10, FakeSink(), Random(1)).apply { while (t < at) step(0.1f) }.musicFade() < 0.15f)
  }
  @Test fun aBackupHoldsWordsAndMessagesToo() {
    val a = File(family.photos, "a.jpg"); val w = File(words.photos, "w.jpg"); put(a, 10); put(w, 10); put(words.voiceFor(w), 4000, 9); put(messages.voiceFor(Message.GOODNIGHT.file), 5000, 3)
    Prefs.init(c); Prefs.sp!!.edit().putString(nameKey(w), "Cup").commit()
    val out = java.io.ByteArrayOutputStream(); Memories.export(Memories.Places(family, words, messages), mapOf("" to listOf(a), "w" to listOf(w)), out)
    c.filesDir.deleteRecursively()
    assertEquals(2, Memories.restore(Memories.Places(family, words, messages), out.toByteArray().inputStream()).count)
    val back = words.photos.listFiles()!!.single(); assertEquals("Cup", faceName(back)); assertArrayEquals(ByteArray(4000) { 9 }, words.voiceFor(back).readBytes())
    assertEquals(1, family.photos.listFiles()!!.size); assertEquals(5000L, messages.voiceFor(Message.GOODNIGHT.file).length()); assertTrue(c.filesDir.listFiles()!!.none { it.extension == "part" })
  }
  @Test fun aRestoreNeverReplacesAMessageOnThisPhone() {
    put(messages.voiceFor(Message.GOODBYE.file), 5000, 3); val out = java.io.ByteArrayOutputStream(); Memories.export(Memories.Places(family, words, messages), emptyMap(), out)
    put(messages.voiceFor(Message.GOODBYE.file), 6000, 4); Memories.restore(Memories.Places(family, words, messages), out.toByteArray().inputStream()); assertEquals(6000L, messages.voiceFor(Message.GOODBYE.file).length())
  }
  @Test fun tooManyWordsRestoreNothing() {
    val ps = (0..12).map { File(words.photos, "p$it.jpg").also { f -> put(f, 10) } }; val out = java.io.ByteArrayOutputStream(); Memories.export(Memories.Places(family, words, messages), mapOf("w" to ps), out); words.photos.deleteRecursively()
    assertThrows(IllegalArgumentException::class.java) { Memories.restore(Memories.Places(family, words, messages), out.toByteArray().inputStream()) }; assertTrue(words.photos.listFiles()!!.isEmpty()); assertTrue(c.filesDir.listFiles()!!.none { it.extension == "part" })
  }
}

/** A line of a song after each finished round of Sort and Shadow match. */
class TunesTest {
  private val s = FakeSink()
  private fun notes() = s.plays.map { p -> Sfx.piano.indexOfFirst { it === p.data } }.filter { it >= 0 }
  @Test fun everyLineFitsBeforeTheNextRound() { Tunes.SONGS.forEach { song -> assertTrue(song.size >= 4); song.forEach { line -> line.forEach { (k, b) -> assertTrue(k in Sfx.piano.indices && b in 1..2) } } }
    val b = TuneBits(s); repeat(Tunes.SONGS.sumOf { it.size }) { s.clear(); val want = Tunes.SONGS[b.song][b.line]; b.next(); repeat((1.9f * 60).toInt()) { b.step(1 / 60f) }; assertEquals(want.map { it.first }, notes()) }
    assertEquals("round again", 0 to 0, b.song to b.line) }
  @Test fun silentUntilARoundIsDone() { val b = TuneBits(s); repeat(600) { assertFalse(b.step(1 / 60f)) }; assertTrue(s.plays.isEmpty()) }
  @Test fun shadowMatchPlaysTwinkleLineByLine() {
    val m = ShadowModel(s, Random(1)); m.resize(W, H); val heard = ArrayList<List<Int>>()
    repeat(2) { s.clear(); val r = m.round; m.pieces.toList().forEach { q -> m.down(1, Offset(q.x, q.y)); m.move(1, m.shadow(q.spot)); m.up(1); repeat(10) { m.step(1 / 60f) } }; while (m.round == r) m.step(1 / 60f); heard += notes() }
    assertEquals(listOf(listOf(0, 0, 4, 4, 5, 5, 4), listOf(3, 3, 2, 2, 1, 1, 0)), heard)
  }
  @Test fun colorSortingPlaysItToo() {
    val m = SortModel(s, Random(1)); m.resize(W, H); m.balls.toList().forEach { b -> m.down(1, Offset(b.x, b.y)); m.up(1); repeat(60) { m.step(1 / 60f) } }; repeat(150) { m.step(1 / 60f) }
    assertEquals(listOf(0, 0, 4, 4, 5, 5, 4), notes())
  }
}

/** The "each day" playtime limit. */
class DayUseTest {
  @Test fun onlyTodayCounts() { val r = DayUse.format(100, 754.9f); assertEquals(754f, DayUse.parse(r, 100), 0f); assertEquals("a new day", 0f, DayUse.parse(r, 101), 0f); assertEquals("the clock went back", 0f, DayUse.parse(r, 99), 0f) }
  @Test fun badDataIsNothingUsed() { for (x in listOf(null, "", ":", "100", "100:", "100:x", "x:5", "100:5:6", "100:-9")) assertEquals("$x", 0f, DayUse.parse(x, 100), 0f); assertEquals("100:0", DayUse.format(100, Float.NaN)) }
  @Test fun leavingTheSettings() {
    assertEquals("nothing changed", 300f, DayUse.afterSettings(300f, 30, false), 0f); assertEquals("another full turn", 0f, DayUse.afterSettings(1800f, 30, true), 0f)
    assertEquals("shortened below what was played: one gentle last minute", 14 * 60f, DayUse.afterSettings(1200f, 15, false), 0f); assertEquals("no limit", 1200f, DayUse.afterSettings(1200f, 0, false), 0f)
  }
}

/** The limit in the running app: carried over a restart, gone on a new day. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "w411dp-h797dp-port-xxhdpi")
class DailyLimitTest {
  @get:org.junit.Rule val rule = androidx.compose.ui.test.junit4.createComposeRule()
  private val c = ApplicationProvider.getApplicationContext<Context>()
  private val rest = "All done for today\n\nHold the gear for another turn"
  private fun open(used: String) {
    Prefs.init(c); Prefs.sp!!.edit().clear().putInt("limit", 15).putBoolean("limitdaily", true).putString("dayuse", used).commit(); PlayOptions.load()
    rule.mainClock.autoAdvance = false; rule.setContent { App("MENU", onExit = {}) }; rule.mainClock.advanceTimeBy(500)
  }
  private fun resting() = rule.onAllNodes(androidx.compose.ui.test.hasText(rest)).fetchSemanticsNodes().isNotEmpty()
  private fun pass(s: Int) = repeat(s) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(1)); rule.mainClock.advanceTimeBy(1000) }
  @After fun off() { Prefs.sp!!.edit().clear().commit(); PlayOptions.load() }

  @Test fun usedUpTodayStaysUsedUpAfterARestart() { open("${DayUse.today()}:900"); assertTrue(resting()) }
  @Test fun yesterdayDoesNotCount() { open("${DayUse.today() - 1}:900"); assertFalse(resting()); pass(5); assertEquals("and today is being counted", 5f, DayUse.read(), 1.5f) }
  @Test fun itCarriesOnFromWhatWasUsed() { open("${DayUse.today()}:895"); assertFalse(resting()); pass(8); assertTrue(resting()) }
}

/** Playtime this week: the bar labels. */
class WeekChartTest { @Test fun shortTimes() { assertEquals(listOf("<1m", "1m", "59m", "1h", "1h 5m"), listOf(10, 60, 59 * 60, 3600, 3900).map(PlayLog::short)) } }
