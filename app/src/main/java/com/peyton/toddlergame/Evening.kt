package com.peyton.toddlergame

import android.content.Context
import java.time.LocalTime

/** Evening mode (v14.9, EveningTest): from a time a parent picks until [MORNING], the map turns to dusk, everything is quieter, Calm mode
 *  is on and Bedtime comes first. It only follows the phone's clock; nothing is stored, and the parent's own Calm mode switch stays as it is. */
internal object Evening {
  /** Minutes after midnight a parent can pick from; 0 = off. */
  val TIMES = listOf(0, 17 * 60, 17 * 60 + 30, 18 * 60, 18 * 60 + 30, 19 * 60, 19 * 60 + 30)
  const val MORNING = 5 * 60
  fun on(from: Int, minute: Int) = from > 0 && (minute >= from || minute < MORNING)
  fun now() = on(PlayOptions.evening, LocalTime.now().let { it.hour * 60 + it.minute })
  fun label(c: Context, minutes: Int): String = if (minutes == 0) "Off" else
    LocalTime.of(minutes / 60, minutes % 60).format(java.time.format.DateTimeFormatter.ofPattern(if (android.text.format.DateFormat.is24HourFormat(c)) "HH:mm" else "h:mm a", java.util.Locale.ENGLISH))
  /** Checked between games, never in the middle of one, so nothing changes under her fingers. */
  fun check() { val e = now(); if (e != PlayOptions.dusk) { PlayOptions.dusk = e; PlayOptions.applyVolume() } }
}
