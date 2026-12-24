package com.peyton.toddlergame

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** v14.1 crash fix (fresh install, crash on opening): the very first frame on a phone draws before the screen has been
 *  recomposed with its measured size. The world map was laid out from a size kept in composition state, so that first draw
 *  saw 7 places but 0 place rects and crashed (IndexOutOfBoundsException at World.kt:159). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class WorldFirstFrameTest {
  @get:Rule val rule = createComposeRule()
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c) }

  /** Draws [m] the way the screen's Canvas does, into a real canvas of [w] x [h] px. */
  private fun drawInto(m: WorldModel, w: Int, h: Int) {
    val img = ImageBitmap(maxOf(1, w), maxOf(1, h))
    CanvasDrawScope().draw(Density(2.625f), LayoutDirection.Ltr, Canvas(img), Size(w.toFloat(), h.toFloat())) { drawWorld(m, 1f) }
  }

  @Test fun placesAndTheirRectsAlwaysAgree() {
    val m = WorldModel()
    m.setup(0f, 0f, 210f, Mode.TILES.toSet(), null)   // first composition: nothing measured yet
    assertEquals(m.areas.size, m.areaRects.size)
    m.setup(2208f, 1840f, 210f, Mode.TILES.toSet(), null)
    assertEquals(Area.entries - Area.PARTY, m.areas); assertEquals(m.areas.size, m.areaRects.size)
    m.setup(Float.NaN, 1840f, 210f, Mode.TILES.toSet(), Area.FARM)
    assertEquals(m.areas.size, m.areaRects.size)
  }

  /** The exact crash: model set up before measuring (0 x 0), then drawn on a real-size screen. It must lay itself out to the size
   *  it is drawn at instead of crashing. */
  @Test fun firstFrameDrawsAtItsOwnSize() {
    val m = WorldModel(); m.setup(0f, 0f, 210f, Mode.TILES.toSet(), null)
    drawInto(m, 2208, 1840)
    assertEquals(2208f, m.w); assertEquals(Area.entries.size - 1, m.areaRects.size)
    // inside a place too (coming back from a game lands zoomed in)
    val f = WorldModel(); f.setup(0f, 0f, 210f, Mode.TILES.toSet(), Area.FARM)
    drawInto(f, 1080, 2400)
    assertEquals(Area.FARM.modes.size, f.cards.size)
  }

  @Test fun zeroOrOddSizesDrawNothingAndNeverCrash() {
    for ((w, h) in listOf(0 to 0, 0 to 900, 900 to 0, 1 to 1)) {
      val m = WorldModel(); m.setup(0f, 0f, 210f, Mode.TILES.toSet(), Area.FAIR); drawInto(m, w, h)
      assertEquals(m.areas.size, m.areaRects.size)
    }
    val e = WorldModel(); e.setup(0f, 0f, 210f, emptySet(), null); drawInto(e, 1080, 2400)
    assertEquals(listOf(Area.BOOK), e.areas)
  }

  /** A fresh-install open on screen: fresh prefs, the world as home, one frame, every place laid out at the screen's size. */
  @Test fun freshInstallOpenDrawsTheWorld() {
    rule.mainClock.autoAdvance = false
    val m = WorldModel()
    rule.setContent { Box(Modifier.fillMaxSize()) { WorldScreenFor(m, Prefs.enabled, null, onFocus = {}, onPick = {}, sink = FakeSink()) } }
    rule.mainClock.advanceTimeByFrame()
    assertTrue(Prefs.homeMap); assertTrue(m.w > 0f)
    assertEquals(Area.entries - Area.PARTY, m.areas); assertEquals(Area.entries.size - 1, m.areaRects.size)
  }
}
