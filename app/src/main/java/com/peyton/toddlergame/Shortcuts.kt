package com.peyton.toddlergame

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** Hold the app icon to start in one game (v14.9, ShortcutsTest): Bedtime and the pinned games. A shortcut is only a way in: the parent
 *  gate, the playtime limit and the kid lock work as always, and it can open nothing but a game that is switched on. */
internal object Shortcuts {
  const val EXTRA = "game"
  const val ACTION = "com.peyton.toddlergame.PLAY"
  /** A game asked for while the app is already open. */
  var asked by mutableStateOf<Mode?>(null)

  fun list(pins: List<Mode>, enabled: Set<Mode>): List<Mode> = (listOf(Mode.BEDTIME) + pins).filter { it in enabled }.distinct().take(4)
  fun game(name: String?, enabled: Set<Mode>): Mode? = Mode.TILES.firstOrNull { it.name == name && it in enabled }
  fun game(i: Intent?): Mode? = if (i?.action == ACTION) game(i.getStringExtra(EXTRA), Prefs.enabled) else null

  /** The game's own picture on its own colors. The launcher cuts the outer third into its shape. */
  internal fun icon(m: Mode, side: Int = 324): Bitmap {
    val img = ImageBitmap(side, side)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(side.toFloat(), side.toFloat())) {
      val (a, b) = MODE_BG.getValue(m); drawRect(Brush.verticalGradient(listOf(a, b)))
      val s = size.width * 0.62f; drawModeIcon(m, Rect(Offset((size.width - s) / 2, (size.height - s) / 2), Size(s, s)), 0.6f, 0f)
    }
    return img.asAndroidBitmap()
  }
  private var last: List<Mode>? = null
  /** Call from the main thread: the drawing helpers share scratch paths. */
  fun update(c: Context, pins: List<Mode> = PlayOptions.pins, enabled: Set<Mode> = Prefs.enabled) {
    val games = list(pins, enabled); if (games == last) return
    try {
      val sm = c.getSystemService(ShortcutManager::class.java) ?: return
      sm.dynamicShortcuts = games.mapIndexed { i, m ->
        ShortcutInfo.Builder(c, m.name).setShortLabel(m.label).setRank(i).setIcon(Icon.createWithAdaptiveBitmap(icon(m)))
          .setIntent(Intent(ACTION).setClass(c, MainActivity::class.java).putExtra(EXTRA, m.name)).build()
      }
      last = games
    } catch (_: Exception) {}   // a launcher without shortcuts, or too many updates in a row: the next start tries again
  }
  internal fun forget() { last = null }
}
