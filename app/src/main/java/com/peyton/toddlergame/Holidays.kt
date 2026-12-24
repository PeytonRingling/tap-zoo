package com.peyton.toddlergame

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.TemporalAdjusters
import kotlin.math.*

/** Holidays that decorate the world map (v16, HolidayTest): a garland along the top and something in the front corner. A parent picks the
 *  ones the family celebrates; none is on by itself. The days are worked out on the phone. Drawing only, never a target, like [Season]. */
internal enum class Holiday(val label: String) { NEW_YEAR("New Year"), LUNAR("Lunar New Year"), VALENTINE("Valentine's Day"), EID("Eid al-Fitr"), EASTER("Easter"), HALLOWEEN("Halloween"),
  DIWALI("Diwali"), THANKSGIVING("Thanksgiving"), HANUKKAH("Hanukkah"), CHRISTMAS("Christmas");
  /** The day it is about, near [d], and how many days around it are decorated. Null = not known for that year. */
  private fun around(d: LocalDate): Triple<LocalDate, Int, Int>? { val y = d.year
    fun table(first: Int, days: IntArray) = days.getOrNull(y - first)?.let { LocalDate.of(y, it / 100, it % 100) }
    return when (this) {
      NEW_YEAR -> Triple(LocalDate.of(if (d.monthValue > 6) y + 1 else y, 1, 1), 2, 2)
      LUNAR -> table(FIRST, LUNAR_DAYS)?.let { Triple(it, 2, 14) }
      VALENTINE -> Triple(LocalDate.of(y, 2, 14), 6, 0)
      EID -> null   // its own calendar: see on()
      EASTER -> Triple(easter(y), 7, 1)
      HALLOWEEN -> Triple(LocalDate.of(y, 10, 31), 13, 0)
      DIWALI -> table(FIRST, DIWALI_DAYS)?.let { Triple(it, 2, 2) }
      THANKSGIVING -> Triple(LocalDate.of(y, 11, 1).with(TemporalAdjusters.dayOfWeekInMonth(4, DayOfWeek.THURSDAY)), 6, 0)
      HANUKKAH -> table(FIRST, HANUKKAH_EVES)?.let { Triple(it, 0, 7) }
      CHRISTMAS -> Triple(LocalDate.of(y, 12, 25), 24, 1)
    } }
  fun on(d: LocalDate): Boolean = if (this == EID) runCatching { HijrahDate.from(d).let { it.get(ChronoField.MONTH_OF_YEAR) == 10 && it.get(ChronoField.DAY_OF_MONTH) <= 3 } }.getOrDefault(false)
    else around(d)?.let { (day, before, after) -> d in day.minusDays(before.toLong())..day.plusDays(after.toLong()) } ?: false
  companion object {
    /** Month and day, one per year from [FIRST]; after the last one the holiday simply stays away. */
    const val FIRST = 2026
    private val LUNAR_DAYS = intArrayOf(217, 206, 126, 213, 203, 123, 211, 131, 219, 208, 128, 215, 204, 124, 212)
    private val DIWALI_DAYS = intArrayOf(1108, 1029, 1017, 1105, 1026, 1114, 1102, 1022, 1110, 1030, 1117, 1106, 1027, 1115, 1104)
    /** The evening of the first candle. */
    private val HANUKKAH_EVES = intArrayOf(1204, 1224, 1212, 1201, 1220, 1209, 1127, 1216, 1206, 1225, 1213, 1202, 1221, 1211, 1129)
    /** Easter Sunday (the Gregorian rule of Meeus, Jones and Butcher). */
    fun easter(y: Int): LocalDate { val a = y % 19; val b = y / 100; val c = y % 100; val d = b / 4; val e = b % 4; val f = (b + 8) / 25; val g = (b - f + 1) / 3; val h = (19 * a + b - d - g + 15) % 30
      val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7; val m = (a + 11 * h + 22 * l) / 451; val n = h + l - 7 * m + 114; return LocalDate.of(y, n / 31, n % 31 + 1) }
    /** Today's, at most two at once (Hanukkah and Christmas often share a week). */
    fun today(chosen: Set<Holiday> = PlayOptions.holidays, d: LocalDate = LocalDate.now()): List<Holiday> = entries.filter { it in chosen && it.on(d) }.take(2)
    /** Which evening of Hanukkah [d] is, 1 to 8. */
    fun candles(d: LocalDate = LocalDate.now()): Int { val eve = HANUKKAH_EVES.getOrNull(d.year - FIRST)?.let { LocalDate.of(d.year, it / 100, it % 100) } ?: return 8; return (d.toEpochDay() - eve.toEpochDay() + 1).toInt().coerceIn(1, 8) }
  }
}

/** The garland between the two corners, and what stands in front, beside the newest sticker. [t] stands still with Less motion. */
internal fun DrawScope.drawHolidays(list: List<Holiday>, corner: Float, t: Float, candles: Int = Holiday.candles()) {
  if (list.isEmpty()) return
  val mm = min(size.width, size.height); val x0 = corner * 1.05f; val x1 = size.width - corner * 1.05f; val swags = max(2, (x1 - x0).div(mm * 0.42f).roundToInt()); val sw = (x1 - x0) / swags; val sag = mm * 0.05f; val y0 = mm * 0.02f
  val cord = if (list[0] == Holiday.CHRISTMAS) Color(0xFF3E8E5A) else Color(0xFFB98A5A)
  for (i in 0 until swags) drawPath(tmpPath().apply { moveTo(x0 + i * sw, y0); quadraticTo(x0 + (i + 0.5f) * sw, y0 + sag * 2f, x0 + (i + 1) * sw, y0) }, cord, style = Stroke(mm * 0.007f, cap = StrokeCap.Round))
  var n = 0
  for (i in 0 until swags) for (k in 1..4) { val f = (k - 0.5f) / 4f; val p = Offset(x0 + (i + f) * sw, y0 + 4f * f * (1 - f) * sag); hang(list[n % list.size], n / list.size, p, mm * 0.02f, sin(t * 1.3f + n) * 6f, t); n++ }
  list.forEachIndexed { i, h -> stand(h, Offset(size.width * 0.9f - mm * (0.14f + 0.17f * i), size.height - mm * 0.02f), mm * 0.13f, t, candles) }
}

/** One thing on the garland, hanging from [p]. */
private fun DrawScope.hang(h: Holiday, i: Int, p: Offset, r: Float, turn: Float, t: Float) = rotate(turn, p) {
  val c = p + Offset(0f, r * 1.3f); val glow = 0.75f + 0.25f * sin(t * 1.6f + i * 1.9f)
  when (h) {
    Holiday.CHRISTMAS -> { val col = listOf(Pal.coral, Pal.sun, Color(0xFF45C46B), Pal.sky)[i % 4]; drawCircle(softRadial(listOf(col.copy(alpha = 0.55f * glow), Color.Transparent), c, r * 2.2f), r * 2.2f, c); drawRoundRect(Color(0xFF3E8E5A), Offset(c.x - r * 0.35f, c.y - r * 1.15f), Size(r * 0.7f, r * 0.6f), CornerRadius(r * 0.15f)); drawOval(col, Offset(c.x - r * 0.65f, c.y - r * 0.75f), Size(r * 1.3f, r * 1.9f)) }
    Holiday.HANUKKAH -> if (i % 2 == 0) { val col = Color(0xFF3E7BE0); for (d in 0..1) drawPath(tmpPath().apply { for (k in 0..2) { val a = -PI.toFloat() / 2 + d * PI.toFloat() + k * 2.0944f; val q = c + Offset(cos(a), sin(a)) * (r * 1.15f); if (k == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }, col, style = Stroke(r * 0.24f)) }
      else { drawLine(Color(0xFFB98A5A), c - Offset(0f, r * 1.2f), c - Offset(0f, r * 0.5f), r * 0.28f, StrokeCap.Round); drawPath(tmpPath().apply { moveTo(c.x - r * 0.75f, c.y - r * 0.65f); lineTo(c.x + r * 0.75f, c.y - r * 0.65f); lineTo(c.x + r * 0.75f, c.y + r * 0.45f); lineTo(c.x, c.y + r * 1.25f); lineTo(c.x - r * 0.75f, c.y + r * 0.45f); close() }, Color(0xFF6FA8F5)); drawStar(c, r * 0.4f, Color.White) }
    Holiday.NEW_YEAR -> drawStar(c, r * (1.15f + 0.1f * glow), if (i % 2 == 0) Color(0xFFFFC928) else Color(0xFFB7C3DA), i * 20f)
    Holiday.LUNAR -> { drawLine(Color(0xFFE0A020), c + Offset(0f, r), c + Offset(0f, r * 1.9f), r * 0.16f, StrokeCap.Round); drawOval(Color(0xFFE23B34), Offset(c.x - r * 1.15f, c.y - r * 0.85f), Size(r * 2.3f, r * 1.8f)); drawOval(Color(0x66FFD27A), Offset(c.x - r * 0.45f, c.y - r * 0.85f), Size(r * 0.9f, r * 1.8f)); for (d in listOf(-0.95f, 0.8f)) drawRoundRect(Color(0xFFF2B830), Offset(c.x - r * 0.5f, c.y + d * r), Size(r, r * 0.26f), CornerRadius(r * 0.1f)) }
    Holiday.VALENTINE -> drawHeart(c, r * 1.05f, listOf(Pal.coral, Pal.pink, Color(0xFFFF9DB5))[i % 3])
    Holiday.EID -> if (i % 2 == 0) { drawPath(moon(c, r * 1.25f), Color(0xFFF2B830)) } else { drawRoundRect(Color(0xFF2F9E8F), Offset(c.x - r * 0.7f, c.y - r * 0.7f), Size(r * 1.4f, r * 1.7f), CornerRadius(r * 0.5f)); drawCircle(Color(0xFFFFE08A).copy(alpha = glow), r * 0.45f, c + Offset(0f, r * 0.15f)) }
    Holiday.EASTER -> egg(c, r * 1.1f, i)
    Holiday.HALLOWEEN -> if (i % 2 == 0) pumpkin(c, r * 1.1f) else { drawPath(tmpPath().apply { moveTo(c.x - r * 0.85f, c.y + r * 1.1f); lineTo(c.x - r * 0.85f, c.y - r * 0.1f); cubicTo(c.x - r * 0.85f, c.y - r * 1.4f, c.x + r * 0.85f, c.y - r * 1.4f, c.x + r * 0.85f, c.y - r * 0.1f); lineTo(c.x + r * 0.85f, c.y + r * 1.1f); lineTo(c.x + r * 0.3f, c.y + r * 0.75f); lineTo(c.x - r * 0.25f, c.y + r * 1.1f); close() }, Color.White); face(c - Offset(0f, r * 0.15f), r * 0.75f, Pal.ink) }
    Holiday.DIWALI -> { for (k in 0 until 8) { val a = k * PI.toFloat() / 4; drawCircle(if (i % 2 == 0) Color(0xFFFF9A1F) else Color(0xFFFFC928), r * 0.42f, c + Offset(cos(a), sin(a)) * (r * 0.65f)) }; drawCircle(if (i % 2 == 0) Color(0xFFE67700) else Color(0xFFF2A516), r * 0.45f, c) }
    Holiday.THANKSGIVING -> if (i % 3 == 1) pumpkin(c, r, false) else rotate(60f + i * 35f, c) { leaf(c, r * 1.5f, 0f, listOf(Color(0xFFE8743B), Color(0xFFD94F30), Color(0xFFF2B134), Color(0xFFB5651D))[i % 4]) }
  }
}
private fun moon(c: Offset, r: Float) = androidx.compose.ui.graphics.Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, androidx.compose.ui.graphics.Path().apply { addOval(Rect(c, r)) }, androidx.compose.ui.graphics.Path().apply { addOval(Rect(c + Offset(r * 0.5f, -r * 0.15f), r * 0.85f)) })
private fun DrawScope.face(c: Offset, r: Float, ink: Color) { for (s in listOf(-1f, 1f)) drawCircle(ink, r * 0.14f, c + Offset(s * r * 0.38f, -r * 0.1f)); drawArc(ink, 15f, 150f, false, c - Offset(r * 0.4f, r * 0.25f), Size(r * 0.8f, r * 0.75f), style = Stroke(r * 0.13f, cap = StrokeCap.Round)) }
private fun DrawScope.egg(c: Offset, r: Float, i: Int) { val col = listOf(Color(0xFFFF9DB5), Color(0xFF8FD3F5), Color(0xFFFFD65C), Color(0xFFB9A2F2), Color(0xFF9EDB8F))[i % 5]
  drawOval(col, Offset(c.x - r * 0.8f, c.y - r), Size(r * 1.6f, r * 2f)); if (i % 2 == 0) for (d in -1..1) drawCircle(Color.White.copy(alpha = 0.85f), r * 0.16f, c + Offset(d * r * 0.42f, r * 0.1f * (1 - abs(d)))) else drawLine(Color.White.copy(alpha = 0.85f), c - Offset(r * 0.68f, 0f), c + Offset(r * 0.68f, 0f), r * 0.24f, StrokeCap.Round) }
private fun DrawScope.pumpkin(c: Offset, r: Float, smile: Boolean = true) { drawLine(Color(0xFF5E8F3A), c - Offset(0f, r * 0.7f), c - Offset(-r * 0.12f, r * 1.15f), r * 0.24f, StrokeCap.Round); for (d in listOf(-1f, 1f)) drawOval(Color(0xFFE87722), Offset(c.x - r * 0.55f + d * r * 0.5f, c.y - r * 0.8f), Size(r * 1.1f, r * 1.6f)); drawOval(Color(0xFFFF8F33), Offset(c.x - r * 0.6f, c.y - r * 0.85f), Size(r * 1.2f, r * 1.7f)); if (smile) face(c, r, Color(0xFF5A2E10)) }

/** The bigger thing on the grass; [foot] is where it stands, [s] its height or so. */
private fun DrawScope.stand(h: Holiday, foot: Offset, s: Float, t: Float, candles: Int) {
  fun o(x: Float, y: Float) = foot + Offset(x * s, -y * s)
  val flick = 1f + 0.1f * sin(t * 7f)
  fun flame(c: Offset, r: Float) { drawCircle(softRadial(listOf(Color(0x99FFE08A), Color.Transparent), c, r * 3f), r * 3f, c); drawOval(Color(0xFFFFA62B), Offset(c.x - r * 0.55f, c.y - r * flick), Size(r * 1.1f, r * 2f * flick)); drawOval(Color(0xFFFFF0A8), Offset(c.x - r * 0.28f, c.y - r * 0.2f), Size(r * 0.56f, r)) }
  drawOval(Pal.shadow.copy(alpha = 0.14f), o(-0.5f, 0.05f), Size(s, s * 0.12f))
  when (h) {
    Holiday.CHRISTMAS -> { drawRect(Color(0xFF8A5A3A), o(-0.07f, 0.2f), Size(s * 0.14f, s * 0.2f)); for (i in 0..2) { val y = 0.16f + 0.3f * i; val hw = 0.5f - 0.12f * i; drawPath(tmpPath().apply { moveTo(o(-hw, y).x, o(-hw, y).y); lineTo(o(hw, y).x, o(hw, y).y); lineTo(o(0f, y + 0.5f).x, o(0f, y + 0.5f).y); close() }, Color(0xFF3F9A5F).lighten(0.07f * i)) }
      for ((i, q) in listOf(-0.25f to 0.26f, 0.05f to 0.3f, 0.3f to 0.24f, -0.14f to 0.56f, 0.16f to 0.58f, 0.01f to 0.84f).withIndex()) drawCircle(listOf(Pal.coral, Pal.sun, Pal.sky)[i % 3], s * 0.048f, o(q.first, q.second)); drawStar(o(0f, 1.27f), s * 0.13f, Color(0xFFFFC928)) }
    Holiday.HANUKKAH -> { val gold = Color(0xFFE0A62C); drawRoundRect(gold, o(-0.24f, 0.1f), Size(s * 0.48f, s * 0.1f), CornerRadius(s * 0.04f)); drawLine(gold, o(0f, 0.05f), o(0f, 0.86f), s * 0.05f); for (k in 1..4) { val q = 0.135f * k; drawArc(gold, 0f, 180f, false, o(-q, 0.66f + q * 0.62f), Size(s * q * 2, s * q * 1.24f), style = Stroke(s * 0.04f)) }
      for (k in -4..4) { val x = 0.135f * k; val top = if (k == 0) 0.94f else 0.84f; drawLine(if (k == 0) Color(0xFF3E7BE0) else Color(0xFFF7FBFF), o(x, 0.68f), o(x, top), s * 0.055f, StrokeCap.Round); val lit = k == 0 || (if (k > 0) 4 - k else 3 - k) < candles; if (lit) flame(o(x, top + 0.08f), s * 0.04f) } }   // lit from the right
    Holiday.NEW_YEAR -> { drawCritter(Critter.CAT, o(0f, 0.4f), s * 0.3f, Offset(0f, -0.4f), 0f, 0.6f); drawPath(tmpPath().apply { moveTo(o(-0.17f, 0.66f).x, o(-0.17f, 0.66f).y); lineTo(o(0.17f, 0.66f).x, o(0.17f, 0.66f).y); lineTo(o(0f, 1.1f).x, o(0f, 1.1f).y); close() }, Pal.grape); drawStar(o(0f, 1.13f), s * 0.08f, Pal.sun); for (i in 0 until 9) drawRect(Pal.vivid[i], o(-0.6f + i * 0.15f, 0.95f + 0.22f * sin(i * 2.3f)), Size(s * 0.045f, s * 0.045f)) }
    Holiday.LUNAR -> { drawLine(Color(0xFF9A6A3A), o(0f, 0f), o(0f, 1.15f), s * 0.05f, StrokeCap.Round); drawLine(Color(0xFF9A6A3A), o(0f, 1.15f), o(-0.3f, 1.15f), s * 0.05f, StrokeCap.Round); hang(h, 0, o(-0.3f, 1.13f), s * 0.24f, sin(t * 1.4f) * 4f, t); drawRoundRect(Color(0xFFE23B34), o(0.14f, 0.36f), Size(s * 0.26f, s * 0.36f), CornerRadius(s * 0.03f)); drawCircle(Color(0xFFF2B830), s * 0.075f, o(0.27f, 0.19f)) }
    Holiday.VALENTINE -> for ((i, q) in listOf(-0.27f to 0.75f, 0.27f to 0.82f, 0f to 1.05f).withIndex()) { drawLine(Color(0x99888899), o(0f, 0.05f), o(q.first, q.second - 0.12f), s * 0.018f); drawHeart(o(q.first, q.second) + Offset(sin(t * 1.4f + i) * s * 0.02f, 0f), s * 0.2f, listOf(Pal.coral, Pal.pink, Color(0xFFFF9DB5))[i]) }
    Holiday.EID -> { drawPath(moon(o(0f, 0.62f), s * 0.42f), Color(0xFFF2B830)); drawStar(o(0.26f, 0.68f), s * 0.14f, Color(0xFFF2B830), sin(t) * 8f); drawLine(Color(0xFFB98A5A), o(0f, 0f), o(0f, 0.2f), s * 0.06f, StrokeCap.Round) }
    Holiday.EASTER -> { for ((i, q) in listOf(-0.26f to 0.42f, 0f to 0.5f, 0.26f to 0.42f).withIndex()) egg(o(q.first, q.second), s * 0.17f, i); drawArc(Color(0xFFB07A4A), 180f, 180f, false, o(-0.38f, 0.98f), Size(s * 0.76f, s * 1.3f), style = Stroke(s * 0.05f)); drawPath(tmpPath().apply { moveTo(o(-0.46f, 0.38f).x, o(-0.46f, 0.38f).y); lineTo(o(0.46f, 0.38f).x, o(0.46f, 0.38f).y); lineTo(o(0.34f, 0f).x, o(0.34f, 0f).y); lineTo(o(-0.34f, 0f).x, o(-0.34f, 0f).y); close() }, Color(0xFFCB935B)); for (i in 0..2) drawLine(Color(0xFFB07A4A), o(-0.42f + 0.02f * i, 0.29f - 0.1f * i), o(0.42f - 0.02f * i, 0.29f - 0.1f * i), s * 0.025f) }
    Holiday.HALLOWEEN -> pumpkin(o(0f, 0.36f), s * 0.42f)
    Holiday.DIWALI -> { for (k in 0 until 10) { val a = k * PI.toFloat() / 5; drawOval(Pal.vivid[k % 9].copy(alpha = 0.9f), foot + Offset(cos(a) * s * 0.52f - s * 0.07f, -s * 0.1f + sin(a) * s * 0.13f - s * 0.04f), Size(s * 0.14f, s * 0.08f)) }; drawArc(Color(0xFFB8562E), 0f, 180f, true, o(-0.34f, 0.5f), Size(s * 0.68f, s * 0.62f)); drawOval(Color(0xFFD9793F), o(-0.34f, 0.25f), Size(s * 0.68f, s * 0.13f)); flame(o(0f, 0.36f), s * 0.11f) }
    Holiday.THANKSGIVING -> { drawCritter(Critter.TURKEY, o(-0.08f, 0.38f), s * 0.28f, Offset(0f, 0.2f), if (t % 3.4f < 0.14f) 1f else 0f, 0f); pumpkin(o(0.38f, 0.17f), s * 0.18f, false) }
  }
}
