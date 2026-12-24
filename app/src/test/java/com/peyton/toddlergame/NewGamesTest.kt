package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

private const val W = 2523f; private const val H = 2103f
private val SCREENS = listOf(W to H, 1233f to 2391f, 1179f to 2553f, 2553f to 1179f)

/** Who's hiding?: find the animal by its call. */
class HideTest {
  private val s = FakeSink()
  private fun model(seed: Int = 1, w: Float = W, h: Float = H) = HideModel(s, Random(seed)).apply { resize(w, h, 228f) }
  private fun HideModel.run(secs: Float) = repeat((secs * 60).toInt()) { step(1 / 60f) }
  private fun HideModel.other() = rects.indices.first { it != where }

  @Test fun itCallsThenTheRightBushFindsIt() {
    val m = model(); m.run(0.5f); assertTrue("time to look first", s.animals.isEmpty())
    m.run(0.6f); assertEquals(listOf(m.animal to 0L), s.animals)
    m.run(3f); s.clear(); m.touch(m.rects[m.where].center)
    assertNotNull(m.foundAt); assertTrue(s.plays.any { it.data === Sfx.chime }); assertEquals("says its name as it jumps out", listOf(m.animal), s.animals.map { it.first })
    val was = m.animal; m.run(6f); assertEquals(1, m.round); assertNull(m.foundAt); assertNotEquals(was, m.animal)
  }
  @Test fun findingItMidCallDoesNotTalkOverIt() {
    val m = model(); m.run(1f); s.clear(); m.touch(m.rects[m.where].center); assertNotNull(m.foundAt); assertTrue(s.animals.isEmpty())
  }
  @Test fun anotherBushIsATreatAndTheAnimalCallsAgain() {
    val m = model(); m.run(3f); s.clear(); val i = m.other(); m.touch(m.rects[i].center)
    assertEquals(m.t, m.flutterAt[i], 0.001f); assertNull(m.foundAt); assertTrue(s.plays.any { it.data === Sfx.twinkle })
    val peek = m.peek; m.run(2.5f); assertEquals(1, s.animals.size); assertTrue("and peeks out further", m.peek > peek)
  }
  @Test fun aPhoneLeftAloneGoesQuiet() {
    val m = model(); m.run(120f); val n = s.animals.size
    assertEquals(1 + HideModel.MAX_IDLE_CALLS, n); assertEquals(1f, m.peek, 0f); m.run(120f); assertEquals(n, s.animals.size)
    m.touch(Offset(1f, 1f)); m.run(8f); assertTrue("a touch wakes it", s.animals.size > n)
  }
  @Test fun everyAnimalHidesBeforeAnyRepeats() {
    val m = model(5); val seen = ArrayList<Critter>()
    repeat(Critter.entries.size) { m.run(1f); seen += m.animal; m.touch(m.rects[m.where].center); assertNotNull(m.foundAt); while (m.foundAt != null) m.run(0.1f) }
    assertEquals(Critter.entries.toSet(), seen.toSet())
    assertEquals("a fourth bush after a few rounds", HideModel.HARD, m.rects.size)
  }
  @Test fun bushesAreBigAndClearOfTheHomeButton() {
    for ((w, h) in SCREENS) { val m = model(2, w, h); assertEquals(HideModel.EASY, m.rects.size)
      m.rects.forEach { assertTrue("$w x $h ${it.width}", it.width >= 270f && it.height >= 270f); assertTrue(it.top >= 228f && it.bottom <= h && it.left >= 0f && it.right <= w) } }
  }
  @Test fun oddInputIsIgnored() { val m = HideModel(s, Random(1)); m.touch(Offset(5f, 5f)); m.step(Float.NaN); m.resize(0f, 0f); m.step(1f); m.resize(W, H); m.touch(Offset(Float.NaN, 1f)); m.run(1f); assertTrue(m.t.isFinite()) }
}

/** Shadow match: animals onto their shadows. */
class ShadowTest {
  private val s = FakeSink()
  private fun model(seed: Int = 1, w: Float = W, h: Float = H) = ShadowModel(s, Random(seed)).apply { resize(w, h) }
  private fun ShadowModel.run(secs: Float) = repeat((secs * 60).toInt()) { step(1 / 60f) }
  private fun ShadowModel.drag(q: ShadowPiece, to: Offset) { down(1, Offset(q.x, q.y)); move(1, to); up(1) }
  @After fun reset() { PlayOptions.adaptive = false }

  @Test fun droppedNearItsShadowItSnapsIn() {
    val m = model(); assertEquals(2, m.pieces.size); val q = m.pieces[0]
    m.drag(q, m.shadow(q.spot) + Offset(m.r, m.r)); assertTrue(q.placed); assertTrue(s.haptics.contains(true))
    m.run(1f); assertEquals(m.shadow(q.spot).x, q.x, 1f); assertNull(m.doneAt)
  }
  @Test fun onAnotherShadowItFloatsBackAndItsOwnGlows() {
    val m = model(); val q = m.pieces[0]; m.drag(q, m.shadow(1)); assertFalse(q.placed); assertEquals(m.t, q.glowAt, 0.001f)
    m.run(1.5f); assertEquals(m.home(q.slot).x, q.x, 1f); assertEquals(m.home(q.slot).y, q.y, 1f)
  }
  @Test fun aTapSaysItsNameAndShowsWhereItGoes() {
    val m = model(); val q = m.pieces[1]; m.run(1f); m.down(1, Offset(q.x, q.y)); m.up(1); assertEquals(listOf(q.k), s.animals.map { it.first }); assertEquals(m.t, q.glowAt, 0.001f); assertFalse(q.placed)
  }
  @Test fun roundsGrowAndNeverMixUpLookalikes() {
    val m = model(3); val sizes = ArrayList<Int>()
    repeat(20) { sizes += m.pieces.size
      assertEquals("one from each group", m.pieces.size, m.pieces.map { p -> ShadowModel.GROUPS.indexOfFirst { p.k in it } }.toSet().size)
      m.pieces.forEach { m.drag(it, m.shadow(it.spot)) }; assertNotNull(m.doneAt); m.run(ShadowModel.DANCE + 0.1f); assertNull(m.doneAt) }
    assertEquals(listOf(2, 2, 3, 3, 3, 4, 4), sizes.take(7))
    assertEquals("every animal has a group", Critter.entries.toSet(), ShadowModel.GROUPS.flatten().toSet())
  }
  @Test fun twoFingersTwoAnimals() {
    val m = model(); val (a, b) = m.pieces; m.down(1, Offset(a.x, a.y)); m.down(2, Offset(b.x, b.y)); m.move(1, m.shadow(a.spot)); m.move(2, m.shadow(b.spot)); m.up(2); m.up(1)
    assertNotNull(m.doneAt)
  }
  @Test fun animalsAreBigEnoughEverywhere() {
    for ((w, h) in SCREENS) { val m = model(2, w, h)
      repeat(8) { assertTrue("$w x $h with ${m.pieces.size}: ${m.r}", m.r * 2 * ShadowModel.REACH >= 270f)
        for (p in m.pieces) for (c in listOf(m.shadow(p.spot), m.home(p.slot))) assertTrue(c.x - m.r >= 0 && c.x + m.r <= w && c.y - m.r >= 0 && c.y + m.r <= h)
        m.pieces.forEach { m.drag(it, m.shadow(it.spot)) }; m.run(ShadowModel.DANCE + 0.1f) } }
  }
  @Test fun idleHintIsSilent() { val m = model(); m.run(30f); assertTrue(m.pieces.any { it.glowAt > 0f }); assertTrue(s.plays.isEmpty() && s.animals.isEmpty()) }
  @Test fun oddInputIsIgnored() { val m = ShadowModel(s, Random(1)); m.down(1, Offset(1f, 1f)); m.step(1f); m.resize(0f, 5f); m.up(3); m.resize(W, H); m.down(1, Offset(Float.NaN, 0f)); m.move(9, Offset.Zero); m.step(Float.NaN); assertTrue(m.t.isFinite()) }
}

/** Color sorting: balls into buckets. */
class SortTest {
  private val s = FakeSink()
  private fun model(seed: Int = 1, w: Float = W, h: Float = H) = SortModel(s, Random(seed)).apply { resize(w, h) }
  private fun SortModel.run(secs: Float) = repeat((secs * 60).toInt()) { step(1 / 60f) }
  private fun SortModel.drag(b: SortBall, to: Offset) { down(1, Offset(b.x, b.y)); move(1, to); up(1) }
  private fun SortModel.own(b: SortBall) = bucket(buckets.indexOf(b.color)).center
  private fun SortModel.wrong(b: SortBall) = bucket(buckets.indices.first { buckets[it] != b.color }).center

  @Test fun theRightBucketKeepsIt() {
    val m = model(); assertEquals(2, m.buckets.size); assertEquals(4, m.balls.size); val b = m.balls[0]
    m.drag(b, m.own(b)); s.clear(); m.run(0.6f); assertTrue(b.inside); assertEquals(1, m.inBucket(m.buckets.indexOf(b.color))); assertTrue(s.plays.any { it.data === Sfx.comboNotes[0] })
  }
  @Test fun anotherBucketLaughsAndHandsItBack() {
    val m = model(); val b = m.balls[0]; s.clear(); m.drag(b, m.wrong(b)); assertTrue("a happy sound too", s.plays.any { it.data === Sfx.giggle })
    m.run(0.6f); assertFalse(b.inside); assertEquals(m.home(b.slot).x, b.x, 1f); assertEquals(m.home(b.slot).y, b.y, 1f)
  }
  @Test fun aTapHopsItHome() { val m = model(); val b = m.balls[2]; m.down(1, Offset(b.x, b.y)); m.up(1); m.run(0.6f); assertTrue(b.inside) }
  @Test fun letGoInTheAirItGoesBack() { val m = model(); val b = m.balls[0]; m.drag(b, Offset(W / 2, 10f)); m.run(0.6f); assertFalse(b.inside); assertEquals(m.home(b.slot).x, b.x, 1f) }
  @Test fun allSortedPartyThenNewBalls() {
    val m = model(2); val sizes = ArrayList<Int>()
    repeat(4) { sizes += m.buckets.size; m.balls.forEach { m.drag(it, m.own(it)); m.run(0.6f) }; assertNotNull(m.doneAt); m.run(SortModel.DANCE + 0.1f); assertNull(m.doneAt); assertTrue(m.balls.none { it.inside }) }
    assertEquals(listOf(2, 2, 3, 3), sizes)
  }
  @Test fun everythingFitsAndIsBig() {
    for ((w, h) in SCREENS) { val m = model(3, w, h)
      repeat(4) { assertTrue(m.r * 2 * SortModel.REACH >= 270f)
        m.buckets.indices.forEach { val r = m.bucket(it); assertTrue("$w x $h bucket ${r.width}", r.width >= 270f); assertTrue(r.left >= 0 && r.right <= w && r.bottom <= h) }
        val top = m.bucket(0).top
        m.balls.forEach { a -> val c = m.home(a.slot); assertTrue("$w x $h ball over a bucket", c.y + m.r < top); assertTrue(c.x - m.r >= 0 && c.x + m.r <= w)
          m.balls.filter { it.slot > a.slot }.forEach { assertTrue("$w x $h balls apart", (m.home(it.slot) - c).getDistance() > m.r * 2) } }
        m.balls.forEach { m.drag(it, m.own(it)); m.run(0.6f) }; m.run(SortModel.DANCE + 0.1f) } }
  }
  @Test fun aBucketAnswersATap() { val m = model(); s.clear(); m.down(1, m.bucket(0).center); assertEquals(1, s.plays.size); m.up(1) }
  @Test fun oddInputIsIgnored() { val m = SortModel(s, Random(1)); m.down(1, Offset(1f, 1f)); m.step(1f); m.resize(0f, 5f); m.up(3); m.resize(W, H); m.down(1, Offset(Float.NaN, 0f)); m.move(9, Offset.Zero); m.step(Float.NaN); assertTrue(m.t.isFinite()) }
}

/** Family faces behind the Peekaboo covers. */
class PeekFamilyTest {
  private val s = FakeSink(); private var photos = 3; private val voiced = ArrayList<Int>(); private var secs: Float? = 2f; private var hushed = 0
  private fun model() = PeekModel(s, Random(3), { photos }, { voiced += it; secs }, { hushed++ }).apply { w = W; h = H }
  private fun PeekModel.run(x: Float) = repeat((x * 60).toInt()) { t += 1 / 60f; step(1 / 60f) }
  private fun PeekModel.tapSpot(i: Int) = tap(rects()[i].center)

  @Test fun aFaceHidesAndSaysItsRecording() {
    val m = model(); m.run(2f); val i = m.spots.indexOfFirst { it.face >= 0 }; assertTrue("one face, not more", i >= 0 && m.spots.count { it.face >= 0 } == 1)
    val f = m.spots[i].face; m.tapSpot(i); assertTrue(s.plays.any { it.data === Sfx.peekaboo }); m.run(0.4f); assertTrue(voiced.isEmpty())
    m.run(0.4f); assertEquals(listOf(f), voiced); assertTrue("the animal behind it stays quiet", s.animals.isEmpty()); assertEquals(1, hushed)
    m.run(4f); assertEquals("back to an animal", -1, m.spots[i].face)
  }
  @Test fun noRecordingChimes() { secs = null; val m = model(); m.run(2f); m.tapSpot(m.spots.indexOfFirst { it.face >= 0 }); s.clear(); m.run(1f); assertTrue(s.plays.any { it.data === Sfx.chime }) }
  @Test fun everyFaceTakesATurnAndAnimalsStayTheMainThing() {
    val m = model(); var faces = 0; var animals = 0
    repeat(40) { m.run(2f); val i = m.spots.indexOfFirst { it.face >= 0 }.takeIf { f -> f >= 0 && it % 2 == 0 } ?: (it % 4); if (m.spots[i].face >= 0) faces++ else animals++; m.tapSpot(i); m.run(6f) }
    assertEquals(setOf(0, 1, 2), voiced.toSet()); assertTrue("$faces faces, $animals animals", animals > faces)
  }
  @Test fun aDeletedPhotoIsGoneAtOnce() { val m = model(); m.run(2f); photos = 0; m.run(0.1f); assertTrue(m.spots.none { it.face >= 0 }); m.tapSpot(0); m.run(1f); assertEquals(1, s.animals.size); assertTrue(voiced.isEmpty()) }
  @Test fun withoutPhotosNothingChanges() {
    val a = FakeSink(); val b = FakeSink(); val plain = PeekModel(a, Random(9)).apply { w = W; h = H }; photos = 0
    val fam = PeekModel(b, Random(9), { photos }, { null }).apply { w = W; h = H }
    repeat(12) { for (m in listOf(plain, fam)) { m.tapSpot(it % 4); m.run(5f) } }
    assertEquals(a.animals, b.animals); assertEquals(plain.shown, fam.shown)
  }
}

class SeasonTest {
  @Test fun byMonthAndHemisphere() {
    assertEquals(listOf(Season.WINTER, Season.SPRING, Season.SUMMER, Season.AUTUMN), listOf(1, 4, 7, 10).map { Season.of(it, false) })
    assertEquals(listOf(Season.SUMMER, Season.AUTUMN, Season.WINTER, Season.SPRING), listOf(1, 4, 7, 10).map { Season.of(it, true) })
    assertEquals(Season.WINTER, Season.of(12, false)); assertEquals(Season.SUMMER, Season.of(12, true))
  }
  @Test fun hemisphereFromTheTimeZone() {
    for (z in listOf("Australia/Sydney", "Pacific/Auckland", "America/Sao_Paulo", "Africa/Johannesburg", "America/Argentina/Cordoba")) assertTrue(z, Season.southern(z))
    for (z in listOf("America/Denver", "Europe/London", "Asia/Tokyo", "UTC", "", "GMT-07:00")) assertFalse(z, Season.southern(z))
  }
  @Test fun aParentCanTurnItOff() { PlayOptions.seasons = false; try { assertNull(Season.now()) } finally { PlayOptions.seasons = true }; assertNotNull(Season.now()) }
}

class GoodbyeTest {
  @Test fun theLastMinuteSinksSteadily() {
    assertEquals(0f, Goodbye.dim(61f), 0f); assertEquals(1f, Goodbye.music(61f), 0f); assertEquals(Goodbye.DARK, Goodbye.dim(0f), 0.001f); assertEquals(Goodbye.QUIET, Goodbye.music(0f), 0.001f)
    var d = -1f; var v = 2f; for (l in 60 downTo 0) { assertTrue(Goodbye.dim(l.toFloat()) >= d && Goodbye.music(l.toFloat()) <= v); d = Goodbye.dim(l.toFloat()); v = Goodbye.music(l.toFloat()) }
    assertFalse(Goodbye.waving(13f)); assertTrue(Goodbye.waving(5f)); assertEquals(0f, Goodbye.dim(Float.NaN), 0f)
  }
  @Test fun timeLeft() {
    assertEquals("no limit, no goodbye", 0f, Goodbye.dim(Goodbye.left(0, 9999f)), 0f)
    assertEquals(Goodbye.left(10, 0f), Goodbye.left(10, 300f), 0f); assertEquals(30f, Goodbye.left(10, 570f), 0.01f); assertEquals(0f, Goodbye.left(10, 700f), 0f)
  }
}

class PlayLogTest {
  @Test fun roundTripAndBadData() {
    val l = PlayLog().add(100, Mode.PAINT, 30).add(100, Mode.PAINT, 30).add(101, Mode.HIDE, 90)
    assertEquals(l, PlayLog.parse(l.format())); assertEquals(60, l.day(100))
    assertEquals(PlayLog(), PlayLog.parse(null)); assertEquals(PlayLog(), PlayLog.parse("x;;:=,3:GARDEN=5;4:PAINT=-2;5:PAINT=9999999999"))
    assertEquals("the good piece survives", mapOf(7L to mapOf(Mode.PAINT to 5)), PlayLog.parse("junk;7:PAINT=5,NOPE=3").days)
  }
  @Test fun onlyTheLastWeekIsKept() {
    var l = PlayLog(); for (d in 1L..20L) l = l.add(d, Mode.PIANO, 60)
    assertEquals((14L..20L).toSet(), l.days.keys); assertEquals(listOf(Mode.PIANO to 420), l.week(20)); assertEquals(listOf(Mode.PIANO to 60), l.week(26)); assertTrue(l.week(30).isEmpty())
  }
  @Test fun mostPlayedFirst() { assertEquals(listOf(Mode.WASH, Mode.PAINT), PlayLog().add(5, Mode.PAINT, 60).add(6, Mode.WASH, 40).add(5, Mode.WASH, 40).week(6).map { it.first }) }
  @Test fun words() { assertEquals(listOf("0 min", "under a minute", "2 min", "1 h", "1 h 5 min"), listOf(0, 20, 110, 3600, 3900).map { PlayLog.text(it) }); assertEquals(Mode.entries.size, Mode.entries.map { it.label }.toSet().size) }
  @Test fun countsRealPlayOnly() {
    var saved = PlayLog(); var writes = 0; val c = PlayCounter({ 9 }, { saved }, { saved = it; writes++ })
    repeat(25) { c.tick(Mode.PAINT, 1f, 0f) }; assertEquals(20, saved.day(9)); assertEquals("saved now and then, not every second", 2, writes)
    c.tick(Mode.FEED, 1f, 0f); assertEquals("the rest is kept when the game changes", 25, saved.day(9))
    c.flush(); val n = saved.day(9)
    repeat(60) { c.tick(Mode.FEED, 1f, 120f) }; repeat(60) { c.tick(null, 1f, 0f) }; repeat(60) { c.tick(Mode.BEDTIME, 1f, 0f) }; c.flush()
    assertEquals("nobody touching, the menu and bedtime don't count", n, saved.day(9))
    c.tick(Mode.PAINT, 900f, 0f); c.flush(); assertEquals("a clock jump is not a long game", n + 5, saved.day(9))
  }
}
