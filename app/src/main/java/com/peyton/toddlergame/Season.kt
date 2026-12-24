package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.*

/** The season on the world map and inside Splash pond, Block tower and Feed the monster, from the phone's own date and time zone (SeasonTest). Nothing is looked up or sent anywhere. */
enum class Season { SPRING, SUMMER, AUTUMN, WINTER;
  companion object {
    /** Zones south of the equator with clear seasons, where December is summer. */
    private val SOUTH = listOf("Australia/", "Antarctica/", "Pacific/Auckland", "Pacific/Chatham", "NZ", "America/Argentina/", "America/Buenos_Aires", "America/Sao_Paulo",
      "America/Santiago", "America/Punta_Arenas", "America/Montevideo", "America/Asuncion", "Africa/Johannesburg", "Africa/Maputo", "Africa/Harare", "Africa/Windhoek", "Africa/Gaborone")
    fun southern(zone: String) = SOUTH.any { zone.startsWith(it) }
    fun of(month: Int, southern: Boolean): Season {
      val north = when (month) { in 3..5 -> SPRING; in 6..8 -> SUMMER; in 9..11 -> AUTUMN; else -> WINTER }
      return if (southern) entries[(north.ordinal + 2) % 4] else north
    }
    fun now(): Season? = if (!PlayOptions.seasons) null else runCatching { of(LocalDate.now().monthValue, southern(ZoneId.systemDefault().id)) }.getOrNull()
  }
}

private val SNOW = Color(0xFFF7FBFF)
private val LEAVES = listOf(Color(0xFFE8743B), Color(0xFFD94F30), Color(0xFFF2B134), Color(0xFFB5651D))
private val BLOSSOM = listOf(Color(0xFFFFB7D0), Color(0xFFFFD6E4), Color.White)

/** The ground: over the hills, under the places. */
internal fun DrawScope.seasonGround(s: Season, t: Float) {
  val w = size.width; val h = size.height; val mm = min(w, h)
  fun spots(n: Int, draw: (Int, Offset) -> Unit) { for (i in 0 until n) draw(i, Offset(w * ((i * 0.381966f + 0.07f) % 1f), h * (0.42f + 0.55f * ((i * 0.27f + 0.13f) % 1f)))) }
  when (s) {
    Season.WINTER -> {
      hills(SNOW, h * 0.348f, h * 0.05f, 0f); hills(Color(0xFFE6F1FB), h * 0.618f, h * 0.05f, 1f); hills(SNOW, h * 0.858f, h * 0.04f, 0f)
      drawSnowman(Offset(w * 0.1f, h - mm * 0.075f), mm)   // in the front corner, clear of every place
    }
    Season.AUTUMN -> {
      hills(Color(0xFFF2D08A).copy(alpha = 0.75f), h * 0.35f, h * 0.05f, 0f); hills(Color(0xFFEDB76B).copy(alpha = 0.65f), h * 0.62f, h * 0.05f, 1f); hills(Color(0xFFE09A55).copy(alpha = 0.6f), h * 0.86f, h * 0.04f, 0f)
      spots(26) { i, p -> leaf(p, mm * 0.012f, i * 47f, LEAVES[i % LEAVES.size].copy(alpha = 0.8f)) }
    }
    Season.SPRING -> spots(30) { i, p -> flower(p, mm * 0.008f, listOf(Color.White, Pal.pink, Color(0xFFD9B8FF), Pal.sun)[i % 4], sin(t * 1.2f + i) * 8f) }
    Season.SUMMER -> {
      val c = Offset(w * 0.5f, mm * 0.02f)
      rotate(t * 6f, c) { for (i in 0 until 12) { val a = i * PI.toFloat() / 6; drawLine(Color(0x55FFD54A), c + Offset(cos(a), sin(a)) * (mm * 0.1f), c + Offset(cos(a), sin(a)) * (mm * 0.16f), mm * 0.012f, StrokeCap.Round) } }
      drawCircle(Color(0xFFFFE07A), mm * 0.075f, c)
      spots(14) { i, p -> val top = p - Offset(0f, mm * 0.035f); drawLine(Color(0xFF5FA84C), p, top, mm * 0.005f); flower(top, mm * 0.012f, Color(0xFFFFC928), sin(t + i) * 6f, Color(0xFF8A5A2B)) }
    }
  }
}

/** What falls or flutters in front of everything: light and slow, and none of it in Calm mode. */
internal fun DrawScope.seasonAir(s: Season, t: Float) {
  if (PlayOptions.calm || s == Season.SUMMER) return
  val mm = min(size.width, size.height); val n = if (s == Season.WINTER) 34 else 14
  for (i in 0 until n) {
    val fall = (t * (0.035f + 0.02f * (i % 3)) + i * 0.618f) % 1f
    val x = size.width * ((i * 0.381966f + 0.03f) % 1f) + sin(t * 0.8f + i * 1.9f) * mm * 0.03f
    val p = Offset(x, size.height * (fall * 1.1f - 0.05f))
    when (s) {
      Season.WINTER -> drawCircle(Color.White.copy(alpha = 0.9f), mm * (0.004f + 0.002f * (i % 3)), p)
      Season.AUTUMN -> leaf(p, mm * 0.014f, t * 40f + i * 60f, LEAVES[i % LEAVES.size])
      else -> rotate(t * 30f + i * 40f, p) { drawOval(BLOSSOM[i % 3], p - Offset(mm * 0.007f, mm * 0.004f), Size(mm * 0.014f, mm * 0.008f)) }
    }
  }
}

internal fun DrawScope.leaf(p: Offset, r: Float, turn: Float, color: Color) = rotate(turn, p) {
  drawPath(tmpPath().apply { moveTo(p.x - r, p.y); quadraticBezierTo(p.x, p.y - r * 1.1f, p.x + r, p.y); quadraticBezierTo(p.x, p.y + r * 1.1f, p.x - r, p.y); close() }, color)
  drawLine(color.darken(0.25f), p - Offset(r * 1.3f, 0f), p + Offset(r * 0.7f, 0f), r * 0.12f)
}
internal fun DrawScope.flower(p: Offset, r: Float, color: Color, turn: Float, middle: Color = Pal.sun) {
  for (k in 0 until 6) { val a = k * PI.toFloat() / 3 + turn * 0.02f; drawCircle(color, r * 0.62f, p + Offset(cos(a), sin(a)) * r) }
  drawCircle(middle, r * 0.65f, p)
}

/** A little snowman standing at [c], sized for a screen whose short side is [mm]. */
internal fun DrawScope.drawSnowman(c: Offset, mm: Float) {
  drawOval(Pal.shadow.copy(alpha = 0.14f), c + Offset(-mm * 0.055f, mm * 0.03f), Size(mm * 0.11f, mm * 0.025f))
  for ((y, r) in listOf(0f to 0.045f, -0.06f to 0.031f)) { val o = c + Offset(0f, mm * y); drawCircle(Color(0xFFC9D9EC), mm * (r + 0.003f), o); drawCircle(Color.White, mm * r, o) }
  for (e in listOf(-1f, 1f)) drawCircle(Pal.ink, mm * 0.004f, c + Offset(e * mm * 0.011f, -mm * 0.066f))
  drawLine(Color(0xFFFF8A3D), c - Offset(0f, mm * 0.058f), c + Offset(mm * 0.017f, -mm * 0.054f), mm * 0.007f, StrokeCap.Round)
  drawLine(Pal.coral, c + Offset(-mm * 0.024f, -mm * 0.036f), c + Offset(mm * 0.024f, -mm * 0.036f), mm * 0.011f, StrokeCap.Round)
}
internal fun DrawScope.drawPumpkin(c: Offset, r: Float) {
  drawOval(Pal.shadow.copy(alpha = 0.14f), Offset(c.x - r * 1.1f, c.y + r * 0.6f), Size(r * 2.2f, r * 0.4f))
  for (x in listOf(-0.62f, 0.62f, -0.32f, 0.32f, 0f)) { val rx = r * (0.52f - 0.12f * abs(x)); drawOval(if (x == 0f) Color(0xFFFF9A3D) else if (abs(x) < 0.5f) Color(0xFFF7892B) else Color(0xFFE87722), Offset(c.x + x * r - rx, c.y - r * 0.72f), Size(rx * 2, r * 1.5f)) }
  drawLine(Color(0xFF6B8E3A), c - Offset(0f, r * 0.65f), c - Offset(-r * 0.12f, r * 1.05f), r * 0.2f, StrokeCap.Round)
  leaf(c + Offset(r * 0.38f, -r * 0.82f), r * 0.26f, -20f, Color(0xFF7DB04A))
}

/** The season inside a game (v14.8): behind the play, soft, and nothing in it is a target. Nothing falls in Calm mode ([seasonAir]). */
internal fun DrawScope.pondSeason(s: Season, t: Float) {
  val w = size.width; val h = size.height; val mm = min(w, h)
  // things that float: a slow drift with the water, each on its own path near the edges
  fun drift(n: Int, draw: (Int, Offset) -> Unit) { for (i in 0 until n) draw(i, Offset(((i * 0.381966f + 0.06f + t * 0.004f) % 1.1f - 0.05f) * w, h * ((i * 0.27f + 0.1f) % 1f) + sin(t * 0.7f + i * 2f) * mm * 0.01f)) }
  when (s) {
    Season.WINTER -> {   // ice and snow around the edge
      val around = 2 * (w + h); val n = (around / (mm * 0.15f)).toInt()
      fun edge(i: Int): Offset { val d = i * around / n; return when { d < w -> Offset(d, 0f); d < w + h -> Offset(w, d - w); d < 2 * w + h -> Offset(2 * w + h - d, h); else -> Offset(0f, around - d) } }
      for (pass in 0..1) for (i in 0 until n) { val r = mm * (0.085f + 0.022f * (i % 3)); drawCircle(if (pass == 0) Color(0xFFD5ECF9) else SNOW, if (pass == 0) r + mm * 0.018f else r, edge(i)) }
      drift(5) { i, p -> val r = mm * (0.035f + 0.01f * (i % 3)); drawOval(Color(0xCCEAF7FF), p - Offset(r * 1.4f, r * 0.7f), Size(r * 2.8f, r * 1.4f)) }
    }
    Season.AUTUMN -> drift(14) { i, p -> leaf(p, mm * 0.022f, t * 6f + i * 47f, LEAVES[i % LEAVES.size]) }
    Season.SPRING -> drift(18) { i, p -> if (i % 3 == 0) flower(p, mm * 0.014f, BLOSSOM[i % 3], t * 5f + i * 9f) else rotate(i * 40f + t * 5f, p) { drawOval(BLOSSOM[i % 3], p - Offset(mm * 0.011f, mm * 0.006f), Size(mm * 0.022f, mm * 0.012f)) } }
    Season.SUMMER -> {   // the sun on the water
      val c = Offset(w * 0.5f, h * 0.1f); drawCircle(softRadial(listOf(Color(0x66FFF3B0), Color.Transparent), c, mm * 0.6f), mm * 0.6f, c)
      drift(10) { i, p -> drawStar(p, mm * 0.012f * (0.6f + 0.4f * abs(sin(t * 1.5f + i))), Color.White.copy(alpha = 0.7f), 0f, 4) }
    }
  }
}
/** Block tower: [floor] is the wooden floor's top edge. */
internal fun DrawScope.blocksSeason(s: Season, t: Float, floor: Float) {
  val w = size.width; val mm = min(w, size.height)
  seasonAir(s, t)
  when (s) {
    Season.WINTER -> { val n = (w / (mm * 0.075f)).toInt(); for (i in 0..n) drawCircle(SNOW, mm * (0.045f + 0.014f * (i % 3)), Offset(w * i / n, floor + mm * 0.012f)) }
    Season.AUTUMN -> for (i in 0 until 22) leaf(Offset(w * ((i * 0.381966f + 0.03f) % 1f), floor + mm * (0.012f + 0.05f * ((i * 0.27f) % 1f))), mm * 0.02f, i * 53f, LEAVES[i % LEAVES.size])
    Season.SPRING -> for (i in 0 until 14) { val x = w * ((i + 0.5f) / 14); val top = floor - mm * (0.035f + 0.015f * (i % 3)); drawLine(Color(0xFF5FA84C), Offset(x, floor), Offset(x, top), mm * 0.005f); flower(Offset(x, top), mm * 0.011f, listOf(Pal.pink, Color.White, Color(0xFFD9B8FF))[i % 3], sin(t * 1.2f + i) * 6f) }
    Season.SUMMER -> { val c = Offset(w * 0.88f, mm * 0.14f); drawCircle(softRadial(listOf(Color(0x88FFE07A), Color.Transparent), c, mm * 0.2f), mm * 0.2f, c); drawCircle(Color(0xFFFFE07A), mm * 0.07f, c) }
  }
}
/** Feed the monster: the season sits on the hills in the two front corners. */
internal fun DrawScope.feedSeason(s: Season, t: Float) {
  val w = size.width; val h = size.height; val mm = min(w, h)
  seasonAir(s, t)
  when (s) {
    Season.WINTER -> { for (side in 0..1) drawOval(SNOW, Offset(side * w - w * 0.42f, h - mm * 0.13f), Size(w * 0.84f, mm * 0.4f)); drawSnowman(Offset(w * 0.1f, h - mm * 0.1f), mm * 1.25f) }
    Season.AUTUMN -> for ((x, r) in listOf(0.07f to 0.055f, 0.17f to 0.038f, 0.9f to 0.05f)) drawPumpkin(Offset(w * x, h - mm * 0.075f), mm * r)
    Season.SPRING -> for (i in 0 until 8) { val x = w * (if (i < 4) 0.03f + 0.04f * i else 0.82f + 0.045f * (i - 4)); val p = Offset(x, h - mm * (0.09f + 0.02f * (i % 2))); drawLine(Color(0xFF55AE77), Offset(x, h - mm * 0.03f), p, mm * 0.006f); flower(p, mm * 0.014f, listOf(Pal.pink, Color.White, Color(0xFFD9B8FF))[i % 3], sin(t + i) * 6f) }
    Season.SUMMER -> for (i in 0 until 5) { val x = w * (if (i < 3) 0.04f + 0.05f * i else 0.88f + 0.06f * (i - 3)); val p = Offset(x, h - mm * (0.15f + 0.03f * (i % 2))); drawLine(Color(0xFF5FA84C), Offset(x, h - mm * 0.02f), p, mm * 0.009f); flower(p, mm * 0.022f, Color(0xFFFFC928), sin(t + i) * 6f, Color(0xFF8A5A2B)) }
  }
}
