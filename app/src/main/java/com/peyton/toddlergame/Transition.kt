package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.hypot
import kotlin.math.max

/** One trip between screens (v14): a soft circle grows from where she tapped and fills the screen in the next screen's colour,
 *  the screen swaps underneath, then the circle opens again from the same spot. [at] = Offset.Unspecified means the middle. */
data class Iris(val to: Mode?, val at: Offset, val id: Long = System.nanoTime())

/** Pure timing (TransitionTest): [p] seconds in → (covering?, radius 0..1 of the full circle). Swap at [COVER]; done at [TOTAL]. */
object IrisTiming {
  const val COVER = 0.26f
  const val TOTAL = 0.62f
  fun frame(p: Float): Pair<Boolean, Float> {
    val q = if (p.isFinite()) p else TOTAL
    return if (q < COVER) { val k = (q / COVER).coerceIn(0f, 1f); true to k * k * (3 - 2 * k) }
    else { val k = ((q - COVER) / (TOTAL - COVER)).coerceIn(0f, 1f); false to k * k * (3 - 2 * k) }
  }
  fun coverColor(to: Mode?): Color = if (to == null) Color(0xFFB9E2FF) else MODE_BG[to]?.first ?: Color(0xFFFFF4E0)
}

/** Draws the iris over everything and swallows taps while it runs, so a second tap can't start a second trip mid-way. */
@Composable
fun IrisOverlay(iris: Iris, onSwap: (Mode?) -> Unit, onDone: () -> Unit) {
  var p by remember(iris.id) { mutableFloatStateOf(0f) }
  val swap by rememberUpdatedState(onSwap); val done by rememberUpdatedState(onDone)
  LaunchedEffect(iris.id) {
    val start = withFrameNanos { it }; var swapped = false
    while (true) {
      val n = withFrameNanos { it }; p = (n - start) / 1e9f * if (PlayOptions.calm) 0.7f else 1f
      if (!swapped && p >= IrisTiming.COVER) { swapped = true; swap(iris.to) }
      if (p >= IrisTiming.TOTAL) { done(); break }
    }
  }
  val col = IrisTiming.coverColor(iris.to)
  Canvas(Modifier.fillMaxSize().pointerInput(iris.id) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }) {
    val o = if (iris.at.isSpecified && iris.at.x.isFinite() && iris.at.y.isFinite()) iris.at else center
    val full = max(max(hypot(o.x, o.y), hypot(size.width - o.x, o.y)), max(hypot(o.x, size.height - o.y), hypot(size.width - o.x, size.height - o.y))) * 1.02f
    val (covering, k) = IrisTiming.frame(p)
    if (PlayOptions.still) drawRect(col, alpha = if (covering) k else 1f - k)   // Less motion: a plain fade
    else if (covering) {
      drawCircle(col, full * k, o)
      drawCircle(Color.White.copy(alpha = 0.6f * (1 - k)), full * k, o, style = Stroke(size.minDimension * 0.02f))
    } else if (k < 1f) {
      val hole = tmpPath().apply { addOval(androidx.compose.ui.geometry.Rect(o, full * k)) }
      clipPath(hole, ClipOp.Difference) { drawRect(col) }
      drawCircle(Color.White.copy(alpha = 0.5f * (1 - k)), full * k, o, style = Stroke(size.minDimension * 0.02f))
    }
  }
}
