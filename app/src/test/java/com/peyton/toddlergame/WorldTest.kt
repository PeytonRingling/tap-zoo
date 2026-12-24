package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test

/** v14 play world: every game has exactly one place, places show only games left on, targets stay big, taps never fail. */
class WorldTest {
  private val dp = 2.625f   // xxhdpi-ish density used to turn the 90 dp target rule into px
  private val screens = listOf("unfolded" to (841f to 701f), "folded" to (411f to 797f), "phone" to (360f to 740f), "phoneLand" to (740f to 360f), "tablet" to (1280f to 800f))
  private fun model(wDp: Float, hDp: Float, enabled: Set<Mode> = Mode.TILES.toSet(), focus: Area? = null) =
    WorldModel().apply { setup(wDp * dp, hDp * dp, 80f * dp, enabled, focus) }

  @Test fun everyTileLivesInExactlyOnePlace() {
    for (m in Mode.TILES) assertEquals("$m", 1, Area.entries.count { m in it.modes })
    assertEquals(Mode.TILES.toSet(), Area.entries.flatMap { it.modes }.filter { it.tile }.toSet())
    for (a in Area.entries - Area.BOOK - Area.PARTY) assertTrue("$a", a.modes.all { it.tile })
    assertEquals(listOf(Mode.BOOK), Area.BOOK.modes); assertEquals(listOf(Mode.CAKE), Area.PARTY.modes)
  }

  @Test fun placesAndCardsAreBigOnEveryScreen() {
    for ((name, wh) in screens) for (birthday in listOf(false, true)) {
      val m = WorldModel().apply { party = birthday; setup(wh.first * dp, wh.second * dp, 80f * dp, Mode.TILES.toSet(), null) }
      assertEquals(Area.entries - (if (birthday) emptyList() else listOf(Area.PARTY)), m.areas)
      for (r in m.areaRects) {
        assertTrue("$name place ${r.width / dp}x${r.height / dp}", r.width >= 90 * dp && r.height >= 90 * dp)
        assertTrue("$name inside", r.left >= 0 && r.right <= m.w + 0.5f && r.bottom <= m.h + 0.5f && r.top >= 80 * dp - 0.5f)
      }
      for (a in m.areas) if (m.shown(a).size > 1) {
        val z = model(wh.first, wh.second, focus = a)
        assertEquals(a, z.focus)
        for ((mo, r) in z.cards) {
          assertTrue("$name $a $mo ${r.width / dp}", r.width >= 90 * dp)
          assertFalse("$name $a $mo under back", r.overlaps(z.back))
          assertTrue("$name inside", r.bottom <= z.h + 0.5f && r.right <= z.w + 0.5f)
        }
      }
    }
  }

  @Test fun tapPlaceWalksInThenCardOpensGame() {
    val m = model(841f, 701f)
    val farm = m.areaRects[m.areas.indexOf(Area.FARM)]
    assertEquals(WorldTap.Enter(Area.FARM), m.tap(farm.center))
    assertEquals(Area.FARM, m.focus)
    assertEquals(Area.FARM.modes, m.cards.map { it.first })
    val (mode, r) = m.cards[1]
    val t = m.tap(r.center)
    assertTrue(t is WorldTap.Open && t.mode == mode)
    assertEquals(Area.FARM, m.focus)   // stays inside, so coming back from the game lands here
  }

  @Test fun backWalksOutAndZoomEases() {
    val m = model(411f, 797f)
    m.tap(m.areaRects[m.areas.indexOf(Area.POND)].center)
    repeat(60) { m.step(1 / 60f) }
    assertEquals(1f, m.zoom, 0.01f)
    assertEquals(WorldTap.Back, m.tap(m.back.center))
    assertNull(m.focus); assertTrue(m.cards.isEmpty()); assertEquals(Area.POND, m.lastFocus)
    repeat(60) { m.step(1 / 60f) }
    assertEquals(0f, m.zoom, 0.01f)
    // app echoes the cleared place back: no jump
    m.setup(m.w, m.h, m.corner, m.enabled, null); assertEquals(0f, m.zoom, 0.01f)
  }

  @Test fun placeWithOneGameOpensItStraightAway() {
    val on = Mode.TILES.toSet() - Mode.PIANO - Mode.TRAIN - Mode.BAND
    val m = model(841f, 701f, on)
    val t = m.tap(m.areaRects[m.areas.indexOf(Area.STAGE)].center)
    assertTrue(t is WorldTap.Open && t.mode == Mode.DRUMS)
    assertNull(m.focus)
  }

  @Test fun hiddenGamesAndEmptyPlacesDisappear() {
    val m = model(841f, 701f, setOf(Mode.BALLOONS, Mode.PAINT, Mode.FIREWORKS))
    assertEquals("the sticker book is always there", listOf(Area.FAIR, Area.ART, Area.BOOK), m.areas)
    assertEquals(listOf(Mode.BALLOONS), m.shown(Area.FAIR))
    assertEquals(3, m.areaRects.size)
    // a remembered place that lost its games is just the whole world
    val n = model(841f, 701f, setOf(Mode.BALLOONS, Mode.PAINT), focus = Area.FARM)
    assertNull(n.focus); assertEquals(0f, n.zoom)
    val k = model(841f, 701f, setOf(Mode.BALLOONS, Mode.PAINT), focus = Area.ART)
    assertNull(k.focus)   // only one game left there
  }

  @Test fun bookPlaceOpensTheStickerBookStraightAway() {
    val m = model(411f, 797f)
    val t = m.tap(m.areaRects[m.areas.indexOf(Area.BOOK)].center)
    assertTrue(t is WorldTap.Open && t.mode == Mode.BOOK); assertNull(m.focus)
  }

  @Test fun theCakeComesOnABirthdayAndGoesAgain() {
    val m = model(841f, 701f); assertFalse(Area.PARTY in m.areas)
    m.party = true; m.setup(m.w, m.h, m.corner, m.enabled, null); assertTrue(Area.PARTY in m.areas); assertEquals(m.areas.size, m.areaRects.size)
    val t = m.tap(m.areaRects[m.areas.indexOf(Area.PARTY)].center); assertTrue(t is WorldTap.Open && t.mode == Mode.CAKE)
    m.party = false; m.setup(m.w, m.h, m.corner, m.enabled, null); assertFalse(Area.PARTY in m.areas); assertEquals(m.areas.size, m.areaRects.size)
  }

  @Test fun comingBackFromAGameLandsInsideItsPlace() {
    val m = model(841f, 701f, focus = Area.HOME)
    assertEquals(Area.HOME, m.focus); assertEquals(1f, m.zoom)
    assertEquals(listOf(Mode.FAMILY, Mode.WORDS, Mode.WORDBOOK, Mode.PHONE, Mode.TEA, Mode.CARE, Mode.BEDTIME), m.cards.map { it.first })
  }

  @Test fun badInputNeverCrashesOrFails() {
    val z = WorldModel()
    assertEquals(WorldTap.Nothing, z.tap(Offset(10f, 10f)))   // before layout
    z.setup(0f, 0f, 0f, Mode.TILES.toSet(), null); assertTrue(z.areaRects.isEmpty())
    z.setup(Float.NaN, 100f, 0f, Mode.TILES.toSet(), null); assertTrue(z.areaRects.isEmpty())
    val m = model(841f, 701f)
    assertEquals(WorldTap.Nothing, m.tap(Offset(Float.NaN, 5f)))
    assertEquals(WorldTap.Nothing, m.tap(Offset(-50f, -50f)))
    assertEquals(WorldTap.Nothing, m.tap(Offset(m.w * 9, m.h * 9)))
    assertEquals(WorldTap.Nothing, m.tap(Offset(5f, 5f)))   // top strip is for the parent controls
    m.step(Float.NaN); m.step(-1f); m.step(99f); assertTrue(m.t.isFinite())
    val e = model(841f, 701f, emptySet()); assertEquals(listOf(Area.BOOK), e.areas)
  }
}
