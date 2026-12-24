package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

/** Folding or unfolding keeps the game running (no restart), so everything on screen must move to the new screen and stay playable. */
class FoldResizeTest {
  private val W = 2208f; private val H = 1840f; private val FW = 1233f; private val FH = 2391f
  private fun loop(secs: Float, step: () -> Unit) = repeat((secs * 60).toInt()) { step() }

  private fun blocks(w: Float, h: Float, n: Int): BlocksModel {
    val m = BlocksModel(FakeSink(), Random(2)); m.w = w; m.h = h
    repeat(n) { m.tap(Offset(m.w * 0.15f, m.h * 0.3f)); m.run(0.6f) }
    return m
  }
  private fun BlocksModel.run(secs: Float) = loop(secs) { t += 1 / 60f; step(1 / 60f) }

  @Test fun aTowerStandsOnTheFloorAgainAfterUnfolding() {
    val m = blocks(FW, FH, 3); m.w = W; m.h = H; m.run(0.1f)
    assertEquals(3, m.tower.size)
    m.tower.forEach { assertEquals("slot ${it.slot} height", m.slotY(it.slot), it.y, 0.5f); assertEquals(m.towerX(), it.x, 0.5f) }
    m.tap(Offset(m.w * 0.15f, m.h * 0.3f)); m.run(0.6f)
    assertEquals("and it keeps growing", 4, m.tower.size); assertEquals(m.slotY(3), m.tower.last().y, 0.5f)
  }

  @Test fun aTowerTooTallForTheNewScreenTumblesInsteadOfBlockingEveryTap() {
    val m = blocks(FW, FH, 7); assertEquals(7, m.tower.size)
    m.w = W; m.h = H; assertTrue("the open screen is shorter", m.height() < 7); m.run(0.2f)
    assertTrue("it tumbled", m.tower.isEmpty()); assertEquals(7, m.loose.size)
    m.run(2f); m.tap(Offset(m.w * 0.15f, m.h * 0.3f)); m.run(0.6f)
    assertEquals("a tap still drops a block", 1, m.tower.size)
  }

  @Test fun aBlockFallingDuringTheFoldStillLands() {
    val m = blocks(W, H, 1); m.tap(Offset(m.w * 0.15f, m.h * 0.3f)); m.run(0.2f); assertTrue(m.falling())
    m.w = FW; m.h = FH; m.run(0.7f)
    assertFalse(m.falling()); assertEquals(2, m.tower.size); assertEquals(m.slotY(1), m.tower[1].y, 0.5f)
  }

  @Test fun looseBlocksStayOnTheFloor() {
    val m = blocks(FW, FH, 2); m.tap(Offset(m.towerX(), m.slotY(1))); m.run(3f); assertEquals(2, m.loose.size)
    m.w = W; m.h = H; m.run(0.05f)
    m.loose.forEach { assertEquals("on the new floor", m.floor() - m.size() / 2, it.y, m.size() * 0.1f); assertTrue(it.x in 0f..W) }
  }

  @Test fun shadowMatchPiecesStayOnScreenAndPlayable() {
    val m = ShadowModel(FakeSink(), Random(4)); m.resize(W, H); loop(0.2f) { m.step(1 / 60f) }
    val q = m.pieces[0]; m.down(1, Offset(q.x, q.y)); m.move(1, Offset(W * 0.9f, H * 0.6f))
    m.resize(FW, FH); assertTrue(q.x in 0f..FW && q.y in 0f..FH)
    val c = m.shadow(q.spot); m.move(1, c); m.up(1); assertTrue("still drops home after the fold", q.placed)
    loop(1f) { m.step(1 / 60f) }; m.pieces.forEach { val to = if (it.placed) m.shadow(it.spot) else m.home(it.slot); assertEquals(to.x, it.x, 2f); assertEquals(to.y, it.y, 2f) }
  }

  @Test fun sortBallsLandInTheMovedBuckets() {
    val m = SortModel(FakeSink(), Random(4)); m.resize(FW, FH); loop(0.2f) { m.step(1 / 60f) }
    val b = m.balls[0]; m.down(1, Offset(b.x, b.y)); m.up(1); loop(0.2f) { m.step(1 / 60f) }   // mid-hop
    m.resize(W, H); loop(0.6f) { m.step(1 / 60f) }; assertTrue(b.inside)
    m.balls.filter { !it.inside }.forEach { assertTrue(it.x in 0f..W && it.y in 0f..H); m.down(2, m.home(it.slot)); m.up(2); loop(0.6f) { m.step(1 / 60f) } }
    assertNotNull(m.doneAt)
  }

  @Test fun bushesFollowTheScreenMidRound() {
    val m = HideModel(FakeSink(), Random(4)); m.resize(W, H); loop(1f) { m.step(1 / 60f) }; val n = m.rects.size; val at = m.where
    m.resize(FW, FH); assertEquals(n, m.rects.size); assertEquals(at, m.where)
    m.touch(m.rects[at].center); assertNotNull(m.foundAt)
  }

  @Test fun ballsKeepTheirSizeRelativeToTheScreen() {
    for ((a, b) in listOf((W to H) to (FW to FH), (FW to FH) to (W to H))) {
      val m = BallPitModel(FakeSink(), Random(3)); m.w = a.first; m.h = a.second
      loop(1f) { m.t += 1 / 60f; m.step(1 / 60f) }
      m.w = b.first; m.h = b.second; m.t += 1 / 60f; m.step(1 / 60f)
      m.balls.forEach { assertEquals(BallPitModel.SIZES[it.size] * min(m.w, m.h), it.r, 0.5f)
        assertTrue(it.x in it.r..m.w - it.r + 0.5f && it.y in it.r..m.h - it.r + 0.5f) }
    }
  }

  @Test fun fishKeepTheirSizeAndSpreadOut() {
    val m = AquaModel(FakeSink(), Random(3)); m.w = W; m.h = H; m.step(1 / 60f)
    val before = m.fish.map { Triple(it.x / W, it.y / H, it.s / H) }
    m.w = FW; m.h = FH; m.t += 1 / 60f; m.step(1 / 60f)
    m.fish.forEachIndexed { i, f -> val (x, y, s) = before[i]
      assertEquals("x $i", x, f.x / FW, 0.02f); assertEquals("y $i", y, f.y / FH, 0.02f); assertEquals("size $i", s, f.s / FW, 0.001f) }
  }

  @Test fun balloonsStayOnTheScreen() {
    val m = BalloonModel(FakeSink(), Random(4), stream = true); m.w = FW; m.h = FH
    loop(1f) { m.t += 1 / 60f; m.step(1 / 60f) }
    val low = m.balloons.maxBy { it.y }; low.y = FH - low.r * 1.3f; low.vy = 0f; val rel = low.r / FW
    m.w = W; m.h = H; m.t += 1 / 60f; m.step(1 / 60f)
    assertTrue("the lowest balloon (${low.y}) is still on a ${H} screen", low.y < H)
    assertEquals("and as big, for the screen, as before", rel, low.r / H, 0.001f)
  }

  @Test fun pondDucksStayOnTheWater() {
    val m = PondModel(FakeSink(), Random(5)); m.w = FW; m.h = FH
    repeat(2) { m.t += 0.2f; m.down(it.toLong(), Offset(FW * 0.5f, FH * 0.95f)); m.up(it.toLong()) }
    m.step(1 / 60f)
    val duck = m.friends.first { it.kind == PondKind.DUCK }; assertTrue(duck.y > H)
    m.w = W; m.h = H; m.step(1 / 60f)
    assertTrue("duck at ${duck.y}", duck.y <= H - m.friendR && abs(duck.x) <= W)
  }

  /** v14.8's games: the fold tests with their own rules live in V148Test; here each one is folded mid-play and still answers a tap. */
  @Test fun theV148GamesCarryOnOverAFold() {
    val ducks = CountModel(FakeSink()); ducks.resize(W, H); ducks.touch(Offset(9f, 9f)); loop(0.2f) { ducks.step(1 / 60f) }; ducks.resize(FW, FH); loop(1f) { ducks.step(1 / 60f) }; ducks.touch(Offset(9f, 9f)); loop(1f) { ducks.step(1 / 60f) }; assertEquals(2, ducks.inWater)
    val barn = BarnModel(FakeSink(), Random(1)); barn.resize(W, H, 200f); barn.down(1, barn.at(barn.animals[0])); loop(0.1f) { barn.step(1 / 60f) }; barn.resize(FW, FH, 200f); loop(0.5f) { barn.step(1 / 60f) }; assertNotNull(barn.animals[0].awakeAt)
    val dress = DressModel(FakeSink(), Random(1)); dress.resize(W, H, 200f); val q = dress.pieces[0]; dress.down(1, Offset(q.x, q.y)); dress.resize(FW, FH, 200f); assertTrue(q.x in 0f..FW && q.y in 0f..FH); dress.move(1, dress.head); dress.up(1); loop(0.8f) { dress.step(1 / 60f) }; assertTrue(q.worn)
    val ball = TogetherModel(FakeSink(), Random(1)); ball.resize(W, H, 200f); ball.touch(ball.ball()); loop(0.2f) { ball.step(1 / 60f) }; ball.resize(FW, FH, 200f); loop(1.2f) { ball.step(1 / 60f) }; assertEquals(1, ball.side); assertTrue(ball.ball().x in 0f..FW && ball.ball().y in 0f..FH)
  }

  /** v14.9: the nose game, the snow globe, the family story and a painting being made. */
  @Test fun theNewestScreensCarryOnAfterAFold() {
    val n = NoseModel(FakeSink(), Random(3)); n.resize(W, H, 3f); loop(4f) { n.step(1 / 60f) }; val asked = n.asked!!; n.resize(FW, FH, 3f); assertEquals("the same question", asked, n.asked)
    n.at(asked).forEach { (o, _) -> assertTrue(o.x in 0f..FW && o.y in 0f..FH) }; n.touch(n.at(asked)[0].first); assertNotNull(n.foundAt)
    val g = GlobeModel(listOf(Critter.CAT), null, FakeSink(), Random(3)); g.resize(W, H); loop(2f) { g.step(1 / 60f) }; val f = g.flakes[0].x to g.flakes[0].y; g.resize(FW, FH); assertEquals("nothing jumps inside the glass", f, g.flakes[0].x to g.flakes[0].y); assertTrue(g.c.x - g.r >= 0f && g.foot.bottom <= FH)
    val z = ZooModel(FakeSink(), Random(3)).apply { w = W; h = H; own = 3 }; z.tap(z.tab(3)); z.tick(0.3f); z.w = FW; z.h = FH; assertEquals(0, z.leaf); z.tap(z.nextSpot); assertTrue(z.finished)
  }

  /** v15's games. */
  @Test fun theV15GamesCarryOnAfterAFold() {
    val p = PhoneModel(FakeSink(), Random(3)); p.setup(W, H, 200f, 0); val who = p.callers; p.setup(FW, FH, 200f, 0); assertEquals("the same faces", who, p.callers); p.touch(p.rects[0].center); p.setup(W, H, 200f, 0); assertEquals(who[0], p.with); assertTrue(p.red.right <= W)
    val z = PuzzleModel(4, FakeSink(), Random(3)); z.resize(W, H); val q = z.pieces[0]; z.down(1, Offset(q.x, q.y)); z.resize(FW, FH); assertTrue(q.x in 0f..FW && q.y in 0f..FH); z.move(1, z.cell(q.cell).center); z.up(1); assertTrue(q.placed)
    val c = CareModel(FakeSink(), Random(3)); c.resize(W, H); c.touch(c.choice(0).center); loop(5f) { c.step(1 / 60f) }; val d = c.done; c.resize(FW, FH); assertEquals("the song goes on", d, c.done, 0f)
    val b = ParrotModel(FakeSink()); b.resize(W, H); b.touch(b.toys[0].center); b.resize(FW, FH); assertTrue(b.toys.all { it.right <= FW && it.bottom <= FH }); loop(2f) { b.step(1 / 60f) }; assertTrue(b.talkFrom > 0f)
    val t = TeaModel(FakeSink(), Random(3)); t.resize(W, H); t.down(1, t.pot); t.move(1, Offset(W * 0.9f, H * 0.9f)); t.resize(FW, FH); assertTrue(t.pot.x in 0f..FW && t.pot.y in 0f..FH); t.up(1); t.down(2, t.cup(2)); t.up(2); loop(2f) { t.step(1 / 60f) }; assertEquals(1f, t.seats[2].cup, 0f)
    val k = CakeModel(3, FakeSink()); k.resize(W, H); k.touch(k.flame(0)); k.resize(FW, FH); k.touch(k.flame(1)); k.touch(k.flame(2)); assertNotNull(k.doneAt)
  }

  /** v16's games. */
  @Test fun theV16GamesCarryOnAfterAFold() {
    val b = MemoryModel(FakeSink(), Random(3)); b.resize(W, H, 200f); b.tap(b.rects[0].center); val inside = b.boxes; b.resize(FW, FH, 200f); assertEquals("the same boxes", inside, b.boxes); b.tap(b.rects[1].center); assertNotNull(b.doneAt)
    val f = FacesModel(0, FakeSink(), Random(3)); f.resize(W, H, 200f); val e = f.bits[0]; f.down(1, Offset(e.x, e.y)); f.move(1, Offset(W * 0.95f, H * 0.9f)); f.resize(FW, FH, 200f); assertTrue(e.x in 0f..FW && e.y in 0f..FH); f.move(1, f.face); f.up(1); assertTrue(e.on); f.resize(W, H, 200f); assertEquals("worn things stay on the face", f.home(e), Offset(e.x, e.y))
    val g = PlantModel("", FakeSink(), Random(3), { 5L }); g.resize(W, H); g.down(1, g.pot(3).center); g.up(1); g.down(1, g.pot(3).center); g.resize(FW, FH); assertTrue(g.can.x in 0f..FW && g.can.y in 0f..FH); loop(2f) { g.step(1 / 60f) }; assertFalse("the finger was let go", g.pouring); assertNotNull(g.pots[3].plant)
    val p = PostModel(FakeSink(), Random(3)); p.resize(W, H); val q = p.parcels[0]; p.down(1, Offset(q.x, q.y)); p.resize(FW, FH); p.move(1, p.hole(p.holes.indexOf(q.shape))); p.up(1); loop(0.5f) { p.step(1 / 60f) }; assertTrue(q.inside); val r = p.parcels[1]; assertEquals(p.home(r.slot), Offset(r.x, r.y))
    val m = BandModel(0, FakeSink()); m.resize(W, H, 200f); m.tap(m.rects[1].center); m.resize(FW, FH, 200f); assertTrue("still playing", m.on[1]); m.tap(m.rects[1].center); assertFalse(m.playing)
    val w = WordBookModel(4, FakeSink()) { _, _ -> 1f }; w.resize(W, H, 200f); w.tap(w.next.center); w.resize(FW, FH, 200f); assertEquals(1, w.page); loop(0.7f) { w.step(1 / 60f) }; w.tap(w.next.center); assertEquals(2, w.page)
  }
}
