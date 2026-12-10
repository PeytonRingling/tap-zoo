package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** v14.2: Android's RadialGradient throws for a radius <= 0, so every radial gradient goes through [softRadial]. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class GradientGuardTest {
  private val cols = listOf(Color.Red, Color.Transparent)
  private val c = Offset(100f, 100f)

  private fun draw(w: Int = 200, h: Int = 200, block: DrawScope.() -> Unit): ImageBitmap {
    val img = ImageBitmap(maxOf(1, w), maxOf(1, h))
    CanvasDrawScope().draw(Density(2.625f), LayoutDirection.Ltr, Canvas(img), Size(w.toFloat(), h.toFloat()), block)
    return img
  }
  private fun alpha(img: ImageBitmap, x: Int, y: Int) = (img.asAndroidBitmap().getPixel(x, y) ushr 24) and 0xFF

  /** Documents the platform behaviour the guard exists for (and proves this test setup runs the real Android check). */
  @Test fun rawGradientThrowsForAZeroRadius() {
    for (r in listOf(0f, -5f)) assertThrows(IllegalArgumentException::class.java) { draw { drawCircle(Brush.radialGradient(cols, c, r), r, c) } }
  }

  @Test fun aZeroOrNegativeRadiusDrawsNothingInsteadOfThrowing() {
    for (r in listOf(0f, -5f, 1e-9f)) {
      val img = draw { drawCircle(softRadial(cols, c, r), r, c); drawRect(softRadial(cols, c, r)) }
      assertEquals(0, alpha(img, 100, 100))
    }
  }

  /** Not changed when the radius is valid: the very same brush as before, and it paints the same glow. */
  @Test fun aValidRadiusIsExactlyTheOriginalBrush() {
    for (r in listOf(0.01f, 1f, 50f, 1234.5f)) assertEquals(Brush.radialGradient(cols, c, r), softRadial(cols, c, r))
    val a = draw { drawCircle(Brush.radialGradient(cols, c, 60f), 60f, c) }; val b = draw { drawCircle(softRadial(cols, c, 60f), 60f, c) }
    for (x in 40..160 step 7) assertEquals(a.asAndroidBitmap().getPixel(x, 100), b.asAndroidBitmap().getPixel(x, 100))
    assertTrue(alpha(b, 100, 100) > 200)
  }

  /** The hazards found in the audit, drawn at size 0 (a soap bubble on its birth frame, a balloon or friend scaled to 0, an unmeasured screen). */
  @Test fun sharedDrawersSurviveSizeZero() {
    draw { clayCircle(c, 0f, Color.Red); drawBalloon(c, 0f, Color.Red, 0f, 0f); drawBalloon(c, 0f, Color.Red, 0f, 0f, symbol = 1) }
    draw { for (k in Critter.entries) drawCritter(k, c, 0f, Offset.Zero, 0f, 0f) }
    draw(0, 0) { edgeGlow(Color.Blue); modeBackdrop(Color.Blue, Color.Cyan, 0f); meshBg(Color.Blue, Color.Cyan, listOf(Color.Red to Offset(0.5f, 0.5f))) }
  }

  /** The guard only works if nothing bypasses it. */
  @Test fun noRawRadialGradientRemains() {
    val src = listOf("src/main/java", "app/src/main/java").map(::File).first { it.isDirectory }
    val raw = src.walkTopDown().filter { it.extension == "kt" && it.name != "Theme.kt" }
      .flatMap { f -> f.readLines().withIndex().filter { "Brush.radialGradient(" in it.value }.map { "${f.name}:${it.index + 1}" } }.toList()
    assertEquals("use softRadial: $raw", emptyList<String>(), raw)
    val theme = File(src, "com/peyton/toddlergame/Theme.kt").readText()
    assertEquals(1, Regex("Brush\\.radialGradient\\(").findAll(theme.substringBefore("private val blurPaint")).count())
    assertFalse("Brush.radialGradient( after the helper", "Brush.radialGradient(" in theme.substringAfter("private val blurPaint"))
  }
}
