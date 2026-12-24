package com.peyton.toddlergame

import androidx.compose.runtime.*
import java.net.URLDecoder
import java.net.URLEncoder
import java.time.LocalDate

/** One family birthday. [candles] is what a parent picked for the cake (no year is asked or kept). */
internal data class Birthday(val name: String, val month: Int, val day: Int, val candles: Int = 3) {
  /** 29 February is kept on the 28th in other years. */
  fun on(d: LocalDate) = d.monthValue == month && (d.dayOfMonth == day || (month == 2 && day == 29 && d.dayOfMonth == 28 && !d.isLeapYear))
}

/** The family's birthdays (v15, BirthdayTest). On the day itself the map has balloons and a cake; nothing else changes and nothing is
 *  ever sent: they are kept with the settings on this phone (and in a parent's backup). */
internal object Birthdays {
  const val MAX = 12; const val NAME = 24; val CANDLES = 1..9
  var list by mutableStateOf(emptyList<Birthday>()); private set
  /** Whose birthday it is today; the home screen looks again when it is shown ([check]). */
  val today: Birthday? get() = todays.firstOrNull()
  /** Everyone whose day it is (twins): the cake is lit for one after the other. */
  var todays by mutableStateOf(emptyList<Birthday>()); private set
  fun load() { list = parse(try { Prefs.sp?.getString("birthdays", null) } catch (_: ClassCastException) { null }); check() }
  fun check(d: LocalDate = LocalDate.now()) { val b = list.filter { it.on(d) }; if (b != todays) todays = b }
  fun save(l: List<Birthday>) { list = l.take(MAX).sortedWith(compareBy({ it.month }, { it.day })); Prefs.sp?.edit()?.putString("birthdays", format(list))?.apply(); check() }

  fun days(month: Int) = when (month) { 2 -> 29; 4, 6, 9, 11 -> 30; else -> 31 }
  fun format(l: List<Birthday>) = l.joinToString(";") { "${it.month}-${it.day}-${it.candles}:${URLEncoder.encode(it.name, "UTF-8")}" }
  /** Bad entries are skipped. */
  fun parse(s: String?): List<Birthday> = s.orEmpty().split(';').mapNotNull { e ->
    val m = Regex("([0-9]{1,2})-([0-9]{1,2})-([0-9]):(.*)").matchEntire(e) ?: return@mapNotNull null
    val (mo, da, ca) = m.destructured.let { (a, b, c, _) -> Triple(a.toInt(), b.toInt(), c.toInt()) }
    if (mo !in 1..12 || da !in 1..days(mo) || ca !in CANDLES) return@mapNotNull null
    val name = try { URLDecoder.decode(m.groupValues[4], "UTF-8") } catch (_: IllegalArgumentException) { return@mapNotNull null }
    Birthday(name.take(NAME), mo, da, ca)
  }.take(MAX)

  /** The family photo with the same name, if there is one. */
  fun photo(b: Birthday) = Photos.images.firstOrNull { b.name.isNotBlank() && faceName(it.first).trim().equals(b.name.trim(), ignoreCase = true) }
}
