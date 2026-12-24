package com.peyton.toddlergame

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.*

/** The end of playtime, without a jolt (GoodbyeTest): over the last minute the picture and the music sink slowly, and for the last
 *  seconds an owl waves goodbye under the moon. Games keep working underneath; it takes no touches. */
internal object Goodbye {
  const val LAST = 60f; const val WAVE = 12f; const val DARK = 0.42f; const val QUIET = 0.25f
  private fun k(left: Float) = if (!left.isFinite() || left >= LAST) 0f else (1f - left.coerceAtLeast(0f) / LAST)
  /** How dark the veil is with [left] seconds to go. */
  fun dim(left: Float) = DARK * k(left)
  /** Music volume factor: 1 before the last minute, [QUIET] at the end. */
  fun music(left: Float) = 1f - (1f - QUIET) * k(left)
  fun waving(left: Float) = left <= WAVE
  /** Seconds left of [minutes] of playtime; no limit = plenty. Anything over [LAST] reads the same, so nothing recomposes for it. */
  fun left(minutes: Int, elapsed: Float) = if (minutes <= 0) LAST + 1f else (minutes * 60f - elapsed).coerceIn(0f, LAST + 1f)
}

@Composable
internal fun GoodbyeOverlay(left: Float) {
  val dim by animateFloatAsState(Goodbye.dim(left), tween(1000, easing = LinearEasing), label = "goodbye")
  Canvas(Modifier.fillMaxSize()) { drawRect(Color(0xFF16204A).copy(alpha = dim)) }
  if (Goodbye.waving(left)) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // the twinkle first, then the parent's own goodbye if there is one
    LaunchedEffect(Unit) { GameSound.play(Sfx.twinkle, 0.25f); kotlinx.coroutines.delay(1200); Message.GOODBYE.play(ctx, 0.9f) }
    val time = rememberTicker()
    Canvas(Modifier.fillMaxSize()) { val t = time.value; drawGoodbye(min(1f, t / 1.2f), t) }
  }
}

/** The waving owl, [rise] 0..1 up from the bottom edge. */
internal fun DrawScope.drawGoodbye(rise: Float, t: Float) {
  val mm = min(size.width, size.height); val r = mm * 0.13f; val e = 1f - (1f - rise) * (1f - rise)
  val moon = Offset(size.width * 0.82f, mm * 0.17f)
  drawCircle(Color(0xFFFFF1B8).copy(alpha = 0.95f * e), mm * 0.07f, moon)
  val c = Offset(size.width - mm * 0.34f, size.height + r * 1.5f - e * r * 2.75f)
  // the wing goes behind the body and waves
  val a = -0.75f + 0.45f * sin(t * 6f); val sh = c + Offset(r * 0.8f, r * 0.15f)
  val tip = sh + Offset(cos(a), sin(a)) * (r * 1.15f)
  drawLine(Critter.OWL.body.darken(0.2f), sh, tip, r * 0.5f, StrokeCap.Round); drawLine(Critter.OWL.body.lighten(0.25f), sh, tip, r * 0.3f, StrokeCap.Round)
  drawCritter(Critter.OWL, c, r, Offset(0f, -0.2f), if ((t % 2.6f) < 0.3f) 1f else 0f, 0.25f)
}
