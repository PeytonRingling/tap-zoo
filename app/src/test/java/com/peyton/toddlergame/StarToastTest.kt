package com.peyton.toddlergame

import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** v14.2 crash fix (first star of a session, seen while playing "Where's the ...?"): the star toast is first composed with
 *  k = 0 s since the star, and its glow was a radial gradient of radius `mm * 0.12 * pop` with `pop = 0` at k = 0. Android's
 *  RadialGradient throws IllegalArgumentException("ending radius must be > 0") for that. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class StarToastTest {
  @get:Rule val rule = createComposeRule()
  private val w = 1200; private val h = 800

  private fun frame(k: Float, stars: Int = 3): ImageBitmap {
    val img = ImageBitmap(w, h)
    CanvasDrawScope().draw(Density(2.625f), LayoutDirection.Ltr, Canvas(img), Size(w.toFloat(), h.toFloat())) { drawStarToast(k, stars) }
    return img
  }
  private fun alphaAt(img: ImageBitmap, x: Float, y: Float) = (img.asAndroidBitmap().getPixel(x.toInt(), y.toInt()) ushr 24) and 0xFF

  /** The exact crash: the first frame of a new star is k = 0, where the pop-in size is 0. It must draw nothing yet, not throw. */
  @Test fun theFirstFrameOfAStarDrawsNothingInsteadOfCrashing() {
    val img = frame(0f)
    assertEquals(0, alphaAt(img, w / 2f, h * 0.3f))   // where the star will pop up: nothing yet
  }

  @Test fun everyMomentOfTheToastDraws() {
    for (k in listOf(0f, 1e-6f, 0.01f, 0.1f, 0.25f, 0.5f, 0.69f, 0.7f, 1f, 1.59f, 1.6f, 2.4f, 2.9f, 3f)) frame(k)
    frame(0f, stars = 0); frame(0.3f, stars = 40)
  }

  /** Not changed when the radius is valid: mid pop-in the soft yellow glow is still around the star, and not beyond its reach. */
  @Test fun theGlowStillDrawsMidAnimation() {
    val img = frame(0.3f); val mm = h.toFloat()
    val cx = w / 2f; val cy = h * 0.3f
    val glow = img.asAndroidBitmap().getPixel((cx + mm * 0.085f).toInt(), cy.toInt())   // outside the star's points, inside the glow
    assertTrue("glow alpha ${glow ushr 24}", (glow ushr 24) and 0xFF > 0)
    assertTrue("yellowish", ((glow shr 16) and 0xFF) > ((glow) and 0xFF))
    assertEquals(0, alphaAt(img, cx + mm * 0.2f, cy))   // well outside everything
    assertTrue(alphaAt(img, cx, cy) > 200)   // the star itself
  }

  /** The real path: the toast is composed, a star is earned, and the very next frame draws it (k = 0 there). */
  @Test fun earningAStarOnScreenDoesNotCrash() {
    var earned by mutableIntStateOf(0)
    lateinit var view: View
    rule.mainClock.autoAdvance = false
    rule.setContent { view = LocalView.current; Box(Modifier.fillMaxSize()) { StarToast(earned, 3) } }
    repeat(4) { rule.mainClock.advanceTimeByFrame() }
    earned++
    rule.mainClock.advanceTimeByFrame()
    val bmp = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
    view.layout(0, 0, 400, 300); view.draw(android.graphics.Canvas(bmp))
    repeat(30) { rule.mainClock.advanceTimeByFrame() }
    view.draw(android.graphics.Canvas(bmp))
  }
}
