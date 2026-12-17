package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test

class PlayTimeTest {
  @Test fun trainHasThreeSeparateTargetsAndCoastsAfterABoost() {
    val sink = FakeSink()
    val m = TrainModel(sink)
    m.w = 1233f; m.h = 2391f
    val before = m.riders.copyOf()
    for (i in 0..2) repeat(3) { m.tap(m.center(i)) }
    assertEquals(2, sink.animals.size)
    assertEquals(3, sink.haptics.size)
    assertTrue(m.riders.indices.all { before[it] != m.riders[it] })
    m.step(.1f)
    val fast = m.distance
    repeat(30) { m.step(.1f) }
    val d = m.distance
    m.step(.1f)
    assertTrue(m.distance > d && m.distance - d < fast)
    m.w = 2523f; m.h = 2103f
    assertTrue(m.center(0).x >= m.r && m.center(2).x + m.r <= m.w)
  }

  @Test fun reefHandlesMoveSaveRestoreAndRemoval() {
    val size = Offset(1000f,1000f)
    var saved = ""
    val reef = Reef("STAR,NaN,0.5;junk;NONE,0.4,0.6") { saved = it }
    assertTrue(reef.pieces.isEmpty())
    assertFalse(reef.down(1, size*.5f, size,0f))
    reef.down(1,reef.tool(3)*1000f,size,0f)
    reef.down(1,reef.tool(1)*1000f,size,0f)
    reef.down(1,size*.5f,size,0f)
    reef.up(1)
    reef.down(1,size*.5f,size,1f)
    reef.move(2,size*.8f,size)
    assertEquals(size*.5f,reef.pieces.single().at * 1000f)
    reef.move(1,size*.7f,size)
    reef.up(1)
    val restored = Reef(saved)
    assertEquals(Ornament.STAR,restored.pieces.single().type)
    val folded = Offset(1000f,2000f)
    restored.down(1,Offset(890f,320f),folded,0f)
    restored.down(1,folded*.7f,folded,0f)
    restored.up(1)
    assertTrue(restored.pieces.isEmpty())
  }

  @Test fun tuckIsIndependentAndNeverResetsTheWindDown() {
    val m = BedtimeModel(1,FakeSink())
    m.w = 1200f; m.h = 2000f
    repeat(20) { m.tap(m.pillow(1)); m.step(.1f) }
    assertEquals(1f,m.quilt(1),0f)
    assertEquals(0f,m.quilt(0),0f)
    assertEquals(0f,m.quilt(2),0f)
    repeat(600) { m.step(.1f) }
    assertTrue(m.asleep)
    assertTrue((0..2).all { m.quilt(it)==1f })
    m.tap(m.pillow(1))
    assertTrue(m.twinkles.isEmpty())
  }

  @Test fun idleTreatsFollowTheScreenWhileAHeldTreatStaysInHand() {
    val m = FeedModel(FakeSink())
    m.w = 1233f; m.h = 2391f
    m.step(.01f)
    val held = m.home(0)
    m.down(1,held)
    m.w = 2523f; m.h = 2103f
    m.step(.01f)
    for (f in m.foods) assertEquals(if(f.slot==0) held else m.home(f.slot),Offset(f.x,f.y))
  }
}
