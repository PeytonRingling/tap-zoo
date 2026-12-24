package com.peyton.toddlergame

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas

/** Easier to see and tap (v16, EaseTest), three switches for each child:
 *  - Stronger colors: plain backgrounds, a dark outline around everything that can be touched, and more contrast over the whole picture.
 *  - Bigger targets: fewer and bigger things, and a finger that lands beside something still counts.
 *  - Less motion: nothing drifts or flutters by itself, and screens fade instead of flying open. Also on when the phone's own animations
 *    are switched off (Android: Accessibility › Color and motion › Remove animations). */
internal object Ease {
  var phoneStill by mutableStateOf(false)
  fun load(c: Context) { phoneStill = try { Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f } catch (_: Exception) { false } }
  /** How much farther a finger may land from a small thing. */
  val reach get() = if (PlayOptions.big) 1.45f else 1f
  /** How much bigger the free-floating things are. */
  val size get() = if (PlayOptions.big) 1.25f else 1f
  /** Time for things that only decorate: it stands still with Less motion. */
  fun drift(t: Float) = if (PlayOptions.still) 0f else t
  const val CONTRAST = 1.28f; const val COLOR = 1.2f
  /** Contrast around middle grey, after a little more color. */
  fun matrix(): ColorMatrix { val s = COLOR; val k = CONTRAST; val o = 127.5f * (1 - k); val r = 0.213f * (1 - s); val g = 0.715f * (1 - s); val b = 0.072f * (1 - s)
    return ColorMatrix(floatArrayOf(k * (r + s), k * g, k * b, 0f, o, k * r, k * (g + s), k * b, 0f, o, k * r, k * g, k * (b + s), 0f, o, 0f, 0f, 0f, 1f, 0f)) }
}

/** More contrast over everything inside. */
internal fun Modifier.strongColors(on: Boolean): Modifier = if (!on) this else { val paint = Paint().apply { colorFilter = ColorFilter.colorMatrix(Ease.matrix()) }
  drawWithContent { drawIntoCanvas { it.saveLayer(Rect(0f, 0f, size.width, size.height), paint) }; drawContent(); drawIntoCanvas { it.restore() } } }
