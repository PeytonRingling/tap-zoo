package com.peyton.toddlergame

/** Playtime used today, for the "each day" limit (v14.8, DayUseTest): kept as `day:secs`, so closing the app or restarting the phone
 *  doesn't start the time again, and a new day does. Any other day, or bad data, reads as nothing used. */
internal object DayUse {
  fun today(): Long = java.time.LocalDate.now().toEpochDay()
  fun parse(raw: String?, day: Long): Float {
    val p = raw.orEmpty().split(':'); if (p.size != 2 || p[0].toLongOrNull() != day) return 0f
    return (p[1].toIntOrNull() ?: 0).coerceIn(0, PlayLog.DAY_MAX).toFloat()
  }
  fun format(day: Long, secs: Float) = "$day:${(if (secs.isFinite()) secs else 0f).toInt().coerceIn(0, PlayLog.DAY_MAX)}"
  fun read(day: Long = today()) = parse(try { Prefs.sp?.getString("dayuse", null) } catch (_: Exception) { null }, day)
  fun write(secs: Float, day: Long = today()) { Prefs.sp?.edit()?.putString("dayuse", format(day, secs))?.apply() }
  /** What [elapsed] becomes when a parent leaves the settings: a finished turn starts over, and a limit just made shorter than the time
   *  already played still ends with the gentle last minute instead of at once. */
  fun afterSettings(elapsed: Float, minutes: Int, expired: Boolean) =
    if (expired) 0f else if (minutes > 0 && elapsed >= minutes * 60f) minutes * 60f - Goodbye.LAST else elapsed
}
