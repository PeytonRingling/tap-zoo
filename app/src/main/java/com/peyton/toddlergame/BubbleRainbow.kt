package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.*

/** One transient rainbow per board. Popping another giant bubble replaces it. */
internal class BubbleRainbow {
  var center = Offset.Zero; private set
  var radius = 0f; private set
  var born = -20f; private set
  private var played = 0
  val complete get() = played == 7
  fun lit(i: Int) = played and (1 shl i) != 0
  fun reveal(p: Offset, w: Float, h: Float, now: Float) {
    radius = min(w, h) * 0.29f
    center = Offset(p.x.coerceIn(radius * 1.4f, w - radius * 1.4f),
      (p.y + radius * 0.5f).coerceIn(radius * 1.5f, h - radius * 0.45f))
    born = now
    played = 0
  }
  fun point(i: Int) = center + when (i) {
    0 -> Offset(-0.91f, -0.41f)
    1 -> Offset(0f, -1f)
    else -> Offset(0.91f, -0.41f)
  } * radius
  fun touch(p: Offset, now: Float): Int {
    if (now - born !in 0f..7f) return -1
    for (i in 0..2) if (!lit(i) && (p - point(i)).getDistance() <= radius * 0.36f) {
      played = played or (1 shl i)
      return i * 2
    }
    return -1
  }
}

internal fun DrawScope.drawRainbow(rainbow: BubbleRainbow, t: Float) {
  val age = t - rainbow.born
  if (age !in 0f..7f || rainbow.radius <= 0f) return
  val fade = (7f - age).coerceIn(0f, 1f)
  val r = rainbow.radius
  for (i in 0..6) {
    val band = r * (1.15f - i * 0.05f)
    drawArc(RAINBOW[i].copy(alpha = fade * 0.8f), 180f, 180f * min(1f, age * 2.5f), false,
      rainbow.center - Offset(band, band), Size(band * 2, band * 2), style = Stroke(r * 0.055f, cap = StrokeCap.Round))
  }
  for (side in listOf(-1, 1)) {
    val c = rainbow.center + Offset(r * side, 0f)
    for (i in -1..1) drawCircle(Color.White.copy(alpha = 0.9f * fade), r * (if (i == 0) 0.18f else 0.12f),
      c + Offset(i * r * 0.16f, abs(i) * r * 0.06f))
  }
  for (i in 0..2) {
    val p = rainbow.point(i)
    val lit = rainbow.lit(i)
    val size = r * (if (lit) 0.12f else 0.25f + 0.02f * sin(t * 4f + i))
    drawStar(p, size * 1.22f, Color.White.copy(alpha = fade))
    drawStar(p, size, (if (lit) Pal.mint else Pal.sun).copy(alpha = fade))
  }
}
