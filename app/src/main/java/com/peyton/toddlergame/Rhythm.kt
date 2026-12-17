package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.min

/** A short, in-memory phrase. A new live note always takes priority over playback. */
internal class Rhythm {
  private val notes = IntArray(6)
  private val gaps = FloatArray(notes.size)
  var size = 0; private set
  var playing = -1; private set
  private var last = -10f
  private var due = 0f
  operator fun get(i: Int) = notes[i]

  fun add(note: Int, now: Float) {
    if (playing >= 0 || now - last > 2f) size = 0
    playing = -1
    if (size == notes.size) {
      notes.copyInto(notes, 0, 1)
      gaps.copyInto(gaps, 0, 1)
      size--
    }
    gaps[size] = (now - last).coerceIn(0.16f, 0.75f)
    notes[size++] = note
    last = now
  }

  fun start(now: Float) {
    if (playing >= 0 || size < 2) return
    playing = 0
    due = now
  }

  fun next(now: Float): Int? {
    if (playing < 0 || now < due) return null
    if (playing == size) { playing = -1; return null }
    val note = notes[playing++]
    due = now + if (playing < size) gaps[playing] else 0.35f
    return note
  }
}

internal fun DrumModel.echoPad(): Rect {
  val unit = min(w, h)
  val center = Offset(w * 0.5f, h * 0.553f)
  val dx = unit * 0.205f
  val dy = unit * 0.051f
  return Rect(center.x - dx, center.y - dy, center.x + dx, center.y + dy)
}

internal fun DrawScope.drawRhythm(m: DrumModel) {
  val song = m.rhythm
  if (song.size < 2) return
  val pad = m.echoPad()
  val r = pad.height / 2
  clayRect(pad, r, Color(0xFF59458B), 0.65f)
  val c = Offset(pad.left + r, pad.center.y)
  drawCircle(Color.White, r * 0.72f, c)
  val ink = Color(0xFF58429C)
  if (song.playing < 0) drawPath(Path().apply {
    moveTo(c.x - r * 0.24f, c.y - r * 0.4f)
    lineTo(c.x + r * 0.43f, c.y)
    lineTo(c.x - r * 0.24f, c.y + r * 0.4f)
    close()
  }, ink) else drawStar(c, r * 0.56f, ink, m.t * 80f)
  for (i in 0 until 6) {
    val point = Offset(c.x + (i + 1.2f) * r, c.y)
    val active = i == song.playing - 1
    if (active) drawCircle(Color.White, r * 0.48f, point)
    val color = when {
      i >= song.size -> Color.White.copy(alpha = 0.23f)
      song[i] >= 0 -> RAINBOW[song[i]]
      else -> Pal.vivid[(-song[i] - 1) * 2]
    }
    drawCircle(color, r * (if (active) 0.37f else 0.29f), point)
  }
}
