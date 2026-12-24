package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*
import kotlin.random.Random

val MODE_BG = mapOf(Mode.BALLOONS to (Color(0xFFBDE3FF) to Color(0xFFFFE3EF)), Mode.WHERE to (Color(0xFFFFF6D8) to Color(0xFFCDEFB8)), Mode.FAMILY to (Color(0xFFFFE6EE) to Color(0xFFFFC9D9)), Mode.ANIMALS to (Color(0xFFD7F5C8) to Color(0xFFA8E39A)),
  Mode.AQUARIUM to (Color(0xFF8FE3FF) to Color(0xFF4E8DF0)), Mode.BUBBLES to (Color(0xFFC8F3FF) to Color(0xFF7FD3F5)),
  Mode.DRUMS to (Color(0xFFFFE1D2) to Color(0xFFFFB9A0)), Mode.PEEKABOO to (Color(0xFFFFF3CF) to Color(0xFFFFD9A8)),
  Mode.ZOO to (Color(0xFFFFF1BB) to Color(0xFF83DEAC)),
  Mode.HIDE to (Color(0xFFCDEEFF) to Color(0xFFA8DB8C)), Mode.SHADOW to (Color(0xFFFFF4DC) to Color(0xFFC9BCF7)), Mode.SORT to (Color(0xFFEAF6FF) to Color(0xFFFFD2A8)),
  Mode.WORDS to (Color(0xFFFFF6DF) to Color(0xFFA9DDF5)), Mode.TOGETHER to (Color(0xFFFFD2C8) to Color(0xFFBFE0FA)), Mode.COUNT to (Color(0xFFD5F1FF) to Color(0xFF4FB3DB)),
  Mode.DRESS to (Color(0xFFFFDCEB) to Color(0xFFD3C6FA)), Mode.BARN to (Color(0xFF2B3470) to Color(0xFF5A3A33)), Mode.NOSE to (Color(0xFFFFE9C9) to Color(0xFFFFAE9C)),
  Mode.TRAIN to (Color(0xFFA0E4FF) to Color(0xFFFFEAB3)),
  Mode.PAINT to (Color(0xFF3B2A7A) to Color(0xFF1A1345)), Mode.FIREWORKS to (Color(0xFF1B2470) to Color(0xFF0A0E33)), Mode.FEED to (Color(0xFFFFF1C9) to Color(0xFFFFC2DA)), Mode.WASH to (Color(0xFFC8EEFF) to Color(0xFF7CCBF5)), Mode.POND to (Color(0xFF7FD8F0) to Color(0xFF2F8FC4)), Mode.BALLPIT to (Color(0xFFFFF1DC) to Color(0xFFFFC9DC)), Mode.FLAP to (Color(0xFFA8DBFF) to Color(0xFFD8F2C4)), Mode.PIANO to (Color(0xFF3A2D7A) to Color(0xFF1B1546)), Mode.BLOCKS to (Color(0xFFFFF0D4) to Color(0xFFFFCFA8)), Mode.BEDTIME to (Color(0xFF2B2E6E) to Color(0xFF12143A)),
  Mode.PHONE to (Color(0xFFD9F7EA) to Color(0xFF9FE0C4)), Mode.PUZZLE to (Color(0xFFFFEFD6) to Color(0xFFB9D2FF)), Mode.CARE to (Color(0xFFD8F4F8) to Color(0xFF9CC9FF)),
  Mode.PARROT to (Color(0xFFCFF3E0) to Color(0xFFFFE08A)), Mode.TEA to (Color(0xFFDDF6E3) to Color(0xFFFFC9DC)), Mode.CAKE to (Color(0xFFFFE3EF) to Color(0xFFFFE08A)),
  Mode.MEMORY to (Color(0xFFE9DFFF) to Color(0xFFFFD3C4)), Mode.FACES to (Color(0xFFFFF2CC) to Color(0xFFBFE3FF)), Mode.PLANTS to (Color(0xFFBDE7FF) to Color(0xFFDDF5BE)),
  Mode.POST to (Color(0xFFDDF0FF) to Color(0xFFFFE2AE)), Mode.BAND to (Color(0xFF4B4090) to Color(0xFF8A5AA8)), Mode.WORDBOOK to (Color(0xFFFFF3DD) to Color(0xFFBFE5D2)),
  Mode.BOOK to (Color(0xFFFFF4E0) to Color(0xFFFFD9C7)))

/** Animated picture icon for each mode (no text). */
fun DrawScope.drawModeIcon(mode: Mode, rc: Rect, now: Float, elevation: Float = 1f) {
  val t = if (PlayOptions.still) 1.6f else now
  val rad = rc.minDimension * 0.24f; val (c1, c2) = MODE_BG.getValue(mode)
  if (elevation > 0f) softShadow(Rect(rc.left + rad * 0.2f, rc.top + rad * 0.4f, rc.right - rad * 0.2f, rc.bottom + rad * 0.25f), rad, rad * 0.45f * elevation, Pal.shadow.copy(alpha = 0.25f))
  clipPath(tmpPath().apply { addRoundRect(RoundRect(rc, CornerRadius(rad))) }) {
    drawRect(Brush.verticalGradient(listOf(c1, c2), rc.top, rc.bottom), rc.topLeft, rc.size)
    drawCircle(softRadial(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent), rc.topLeft + Offset(rc.width * 0.2f, rc.height * 0.1f), rc.minDimension * 0.7f), rc.minDimension * 0.7f, rc.topLeft + Offset(rc.width * 0.2f, rc.height * 0.1f))
    val c = rc.center; val s = rc.minDimension
    when (mode) {
      Mode.BALLOONS -> { listOf(Triple(-0.22f, 0.05f, Pal.coral), Triple(0.22f, 0f, Pal.sky), Triple(0f, -0.12f, Pal.sun)).forEachIndexed { i, (dx, dy, col) ->
          drawBalloon(c + Offset(dx * s, dy * s + sin(t * 1.8f + i * 2) * s * 0.03f - s * 0.05f), s * 0.15f, col, t, i.toFloat(), if (i == 2) 3 else 0) } }
      Mode.ANIMALS -> { val bl = if ((t % 3.2f) < 0.16f) 1f else 0f; softShadow(Rect(c.x - s * 0.25f, c.y + s * 0.28f, c.x + s * 0.25f, c.y + s * 0.36f), s * 0.05f, s * 0.04f)
        drawCritter(Critter.DOG, c + Offset(0f, s * 0.02f + sin(t * 2f) * s * 0.01f), s * 0.27f, Offset(cos(t), sin(t * 0.7f) * 0.5f), bl, if ((t % 4f) > 3.4f) 0.8f else 0f) }
      Mode.AQUARIUM -> { for (i in 0..3) drawCircle(Color.White.copy(alpha = 0.4f), s * 0.02f, Offset(rc.left + s * (0.2f + i * 0.2f), rc.bottom - ((t * 0.2f * s + i * s * 0.27f) % s)))
        val fx = sin(t * 0.8f) * s * 0.18f; val dir = if (cos(t * 0.8f) >= 0) 1f else -1f
        scale(dir, 1f, c + Offset(fx, 0f)) { drawFish(c + Offset(fx, sin(t * 2f) * s * 0.03f), s * 0.2f, Pal.tangerine, Color.White, sin(t * 8f) * 18f) } }
      Mode.BUBBLES -> for (i in 0 until 4) { val k = ((t * 0.25f + i * 0.25f) % 1f); val bc = Offset(rc.left + s * (0.25f + 0.17f * i) + sin(t * 2 + i) * s * 0.04f, rc.bottom + s * 0.15f - k * s * 1.3f); val br = s * (0.1f + 0.04f * (i % 2))
        drawCircle(softRadial(listOf(Color.White.copy(alpha = 0.1f), Pal.vivid[i * 2].copy(alpha = 0.5f)), bc, br), br, bc); drawCircle(Color.White.copy(alpha = 0.8f), br, bc, style = Stroke(s * 0.012f)); drawCircle(Color.White, br * 0.2f, bc + Offset(br * 0.35f, -br * 0.4f)) }
      Mode.DRUMS -> { for (i in 0 until 4) { val bh = s * (0.4f - i * 0.05f); val bx = rc.left + s * (0.16f + i * 0.18f); val hit = ((t * 3f).toInt() % 4 == i)
          clayRect(Rect(bx, c.y - s * 0.12f - bh / 2, bx + s * 0.13f, c.y - s * 0.12f + bh / 2), s * 0.05f, RAINBOW[i * 2].lighten(if (hit) 0.25f else 0f), 0.6f) }
        val dc = Offset(c.x, c.y + s * 0.3f); drawRoundRect(Brush.horizontalGradient(listOf(Pal.coral.darken(0.1f), Pal.coral.lighten(0.25f), Pal.coral.darken(0.15f)), dc.x - s * 0.25f, dc.x + s * 0.25f), Offset(dc.x - s * 0.25f, dc.y - s * 0.05f), Size(s * 0.5f, s * 0.2f), CornerRadius(s * 0.05f))
        drawOval(Color(0xFFFFFBF2), Offset(dc.x - s * 0.25f, dc.y - s * 0.12f), Size(s * 0.5f, s * 0.14f)) }
      Mode.PAINT -> { var prev: Offset? = null; for (j in 0..40) { val x = rc.left + s * (0.12f + 0.76f * j / 40f); val p = Offset(x, c.y + sin(j * 0.35f + t * 3f) * s * 0.18f)
          prev?.let { drawLine(Color.hsv((j * 9f + t * 80f) % 360f, 0.8f, 1f).copy(alpha = 0.35f), it, p, s * 0.09f, StrokeCap.Round); drawLine(Color.hsv((j * 9f + t * 80f) % 360f, 0.5f, 1f), it, p, s * 0.035f, StrokeCap.Round) }; prev = p }
        drawStar(Offset(rc.left + s * 0.88f, c.y + sin(40 * 0.35f + t * 3f) * s * 0.18f), s * 0.06f * (1 + 0.3f * sin(t * 8f)), Color.White) }
      Mode.PEEKABOO -> { val y = (sin(t * 2f) * 0.5f + 0.5f).let { if (it > 0.5f) 1f else it * 2 }; val cover = Rect(rc.left + s * 0.1f, rc.top + s * 0.55f, rc.right - s * 0.1f, rc.bottom)
        clipRect(rc.left, rc.top, rc.right, cover.bottom - s * 0.05f) { drawCritter(Critter.CHICK, Offset(c.x, cover.top + s * 0.25f - y * s * 0.32f), s * 0.2f, Offset(0f, 0.3f), 0f, y) }
        drawCover(0, cover, 0f, t) }
      Mode.FIREWORKS -> { for (i in 0 until 6) drawStar(Offset(rc.left + s * ((i * 37 % 100) / 100f), rc.top + s * ((i * 61 % 100) / 100f)), s * 0.016f, Color.White.copy(alpha = 0.4f + 0.3f * sin(t * 2 + i)))
        val k = (t * 0.7f) % 1f; val bc = Offset(c.x, c.y - s * 0.08f)
        if (k < 0.3f) { val y = rc.bottom - (rc.bottom - bc.y) * (k / 0.3f); drawCircle(Color.White, s * 0.025f, Offset(bc.x, y)) }
        else { val e = (k - 0.3f) / 0.7f; val col = RAINBOW[((t * 0.7f).toInt()) % RAINBOW.size]
          for (j in 0 until 12) { val a = j * PI.toFloat() / 6; val rr = s * 0.32f * (1 - (1 - e) * (1 - e))
            drawCircle((if (j % 3 == 0) Color.White else col).copy(alpha = 1 - e * 0.45f), s * 0.038f, bc + Offset(cos(a) * rr, sin(a) * rr)) } } }
      Mode.FEED -> { val k = (t * 0.8f) % 1f; val mc = Offset(c.x, c.y + s * 0.17f)
        drawMonster(mc, s * 0.27f, if (k < 0.6f) k / 0.6f else 1f - (k - 0.6f) / 0.4f, Offset(0f, -0.6f), 0.2f * sin(t * 6f), 1f, t)
        if (k < 0.6f) drawFood(FoodKind.APPLE, Offset(c.x + s * 0.25f * (1 - k / 0.6f), rc.top + s * 0.2f + (mc.y - rc.top - s * 0.2f) * (k / 0.6f) * 0.75f), s * 0.1f, k * 300f) }
      Mode.WASH -> { val k = (t * 0.5f) % 1f
        drawCritter(Critter.PIG, Offset(c.x, c.y - s * 0.02f), s * 0.24f, Offset(sin(t) * 0.4f, 0.2f), 0f, 0.7f)
        drawMud(Offset(c.x + s * 0.12f, c.y - s * 0.1f), s * 0.07f * (1 - k), 3, 1f - k)
        drawRoundRect(Color.White, Offset(rc.left + s * 0.1f, c.y + s * 0.16f), Size(s * 0.8f, s * 0.3f), CornerRadius(s * 0.08f))
        for (i in 0 until 5) drawFoam(Offset(rc.left + s * (0.16f + i * 0.17f), c.y + s * 0.17f + sin(t * 3f + i) * s * 0.01f), s * 0.06f, 1f)
        for (i in 0 until 3) { val b = ((t * 0.4f + i * 0.33f) % 1f); drawFoam(Offset(c.x - s * 0.2f + i * s * 0.2f, c.y + s * 0.1f - b * s * 0.45f), s * 0.035f, 1f - b) } }
      Mode.POND -> { for (i in 0 until 3) { val k = ((t * 0.5f + i / 3f) % 1f); val rr = s * (0.08f + 0.3f * k)
          drawOval(Color.White.copy(alpha = 0.8f * (1 - k)), Offset(c.x - rr, c.y + s * 0.12f - rr * 0.6f), Size(rr * 2, rr * 1.2f), style = Stroke(s * 0.015f)) }
        drawArc(Color(0xFF5DBB63), 20f, 320f, true, Offset(rc.left + s * 0.08f, rc.top + s * 0.62f), Size(s * 0.26f, s * 0.26f))
        val hop = abs(sin(t * 1.6f)) * s * 0.04f
        drawCritter(Critter.FROG, Offset(c.x, c.y - s * 0.02f - hop), s * 0.2f, Offset(sin(t) * 0.4f, 0.2f), 0f, 0.6f) }
      Mode.BALLPIT -> { val cols = listOf(Pal.coral, Pal.sky, Pal.sun, Pal.mint, Pal.pink)
        for (i in 0 until 5) { val bx = rc.left + s * (0.2f + 0.15f * i); val hop = if (i == 2) abs(sin(t * 3f)) * s * 0.28f else 0f; val br = s * (if (i == 2) 0.12f else 0.1f)
          val bc = Offset(bx, rc.bottom - s * 0.16f - hop - (i % 2) * s * 0.1f)
          drawCircle(softRadial(listOf(cols[i].lighten(0.45f), cols[i], cols[i].darken(0.2f)), bc - Offset(br * 0.35f, br * 0.4f), br * 1.5f), br, bc)
          drawOval(Color.White.copy(alpha = 0.55f), bc + Offset(-br * 0.6f, -br * 0.7f), Size(br * 0.5f, br * 0.32f)) } }
      Mode.FLAP -> { val b = Rect(rc.left + s * 0.18f, rc.top + s * 0.36f, rc.right - s * 0.18f, rc.bottom - s * 0.08f)
        drawPath(tmpPath().apply { moveTo(b.left - s * 0.05f, b.top + s * 0.02f); lineTo(c.x, rc.top + s * 0.12f); lineTo(b.right + s * 0.05f, b.top + s * 0.02f); close() }, Color(0xFF8A3B32))
        drawRect(Color(0xFFD9483B), b.topLeft, b.size)
        val d = Rect(c.x - s * 0.16f, b.top + s * 0.1f, c.x + s * 0.16f, b.bottom); drawRect(Color(0xFF4A2A22), d.topLeft, d.size)
        val o = (sin(t * 1.5f) * 0.5f + 0.5f).let { if (it > 0.4f) 1f else it / 0.4f }
        scale(o, o, d.center) { drawCritter(Critter.COW, d.center + Offset(0f, s * 0.03f), s * 0.12f, Offset(0f, 0.3f), 0f, 0.4f) }
        val pw = d.width * (1 - o * 0.88f); drawRect(Color(0xFFE25A4C), d.topLeft, Size(pw, d.height)); drawRect(Color(0xFFFFF7EC), d.topLeft, Size(pw, d.height), style = Stroke(s * 0.015f))
        drawLine(Color(0xFFFFF7EC), d.topLeft, Offset(d.left + pw, d.bottom), s * 0.012f); drawLine(Color(0xFFFFF7EC), Offset(d.left, d.bottom), Offset(d.left + pw, d.top), s * 0.012f) }
      Mode.ZOO -> zooBadge(c, s * .34f, t)
      Mode.HIDE -> { val y = (sin(t * 1.8f) * 0.5f + 0.5f); val b = Rect(rc.left + s * 0.12f, rc.top + s * 0.34f, rc.right - s * 0.12f, rc.bottom - s * 0.06f)
        drawCritter(Critter.MONKEY, Offset(c.x, b.top + s * 0.2f - y * s * 0.16f), s * 0.17f, Offset(0f, 0.3f), 0f, y * 0.5f)
        drawBush(b, Color(0xFF4DB35A), if (y < 0.3f) sin(t * 30f) * 3f else 0f) }
      Mode.SHADOW -> { val k = (t * 0.45f) % 1f; val e = ((k - 0.15f) / 0.4f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        val to = c + Offset(s * 0.17f, -s * 0.1f); val from = c + Offset(-s * 0.2f, s * 0.2f)
        drawShadowOf(Critter.ELEPHANT, to, s * 0.17f, Color(0xFF6A5F9C))
        drawCritter(Critter.ELEPHANT, from + (to - from) * e, s * 0.17f, Offset.Zero, 0f, if (e >= 1f) 0.7f else 0f) }
      Mode.SORT -> { val k = (t * 0.6f) % 1f; val bw = s * 0.36f
        for (i in 0 until 2) { val bx = rc.left + s * (0.28f + i * 0.44f); val b = Rect(bx - bw / 2, rc.bottom - s * 0.42f, bx + bw / 2, rc.bottom - s * 0.1f)
          val mine = (t * 0.6f).toInt() % 2 == i
          if (mine) drawSortBall(i, Offset(bx, rc.top + s * 0.16f + (b.top - rc.top - s * 0.12f) * k * k), s * 0.09f)
          drawSortBucket(b, i, if (mine && k > 0.8f) 1f else 0f) } }
      Mode.WORDS -> { val who = (t / 1.6f).toInt() % 3
        listOf(Triple(-0.23f, 0.12f, -7f), Triple(0.23f, 0.12f, 7f), Triple(0f, -0.14f, 0f)).forEachIndexed { i, (dx, dy, tilt) ->
          val fc = c + Offset(dx * s, dy * s - (if (i == who) abs(sin(t * 5f)) * s * 0.03f else 0f)); val fs = s * 0.38f
          rotate(tilt, fc) { clayRect(Rect(fc.x - fs / 2, fc.y - fs / 2, fc.x + fs / 2, fc.y + fs / 2), fs * 0.12f, Color.White, 0.5f); drawThing(i, fc, fs * 0.95f) } } }
      Mode.TOGETHER -> { val k = sin(t * 1.6f) * 0.5f + 0.5f; val y = c.y + s * 0.14f
        drawCritter(Critter.DOG, Offset(rc.left + s * 0.2f, y), s * 0.15f, Offset(0.8f, 0f), 0f, if (k < 0.2f) 0.7f else 0f); drawCritter(Critter.CAT, Offset(rc.right - s * 0.2f, y), s * 0.15f, Offset(-0.8f, 0f), 0f, if (k > 0.8f) 0.7f else 0f)
        drawPlayBall(Offset(rc.left + s * (0.36f + 0.28f * k), y - s * 0.02f - sin(k * PI.toFloat()) * s * 0.3f), s * 0.095f, k * 400f) }
      Mode.COUNT -> { val n = 1 + ((t * 0.9f).toInt() % 3); drawOval(Color.White.copy(alpha = 0.5f), Offset(c.x - s * 0.4f, c.y + s * 0.14f), Size(s * 0.8f, s * 0.22f), style = Stroke(s * 0.014f))
        for (i in 0 until 3) { val on = i < n; val x = rc.left + s * (0.22f + 0.28f * i); drawDuck(Offset(x, c.y + s * (if (on) 0.16f else 0.1f) + sin(t * 2f + i) * s * 0.01f), s * 0.11f, 1f, 0.3f, if (on) Critter.CHICK.body else Color(0x66FFFFFF))
          val d = Offset(x, rc.top + s * 0.22f); if (on) clayCircle(d, s * 0.055f, RAINBOW[i], false) else drawCircle(Color.White, s * 0.05f, d, style = Stroke(s * 0.014f)) } }
      Mode.DRESS -> { val k = (t / 2f).toInt() % 3; val r = s * 0.24f; val hc = c + Offset(0f, s * 0.12f + sin(t * 2f) * s * 0.01f)
        drawCritter(Critter.PIG, hc, r, Offset.Zero, 0f, 0.4f); drawCloth(listOf(Cloth.ROUND, Cloth.STARS, Cloth.ROUND)[k], hc - Offset(0f, r * 0.12f), r); drawCloth(listOf(Cloth.CROWN, Cloth.PARTY, Cloth.STRAW)[k], hc - Offset(0f, r * 0.95f), r) }
      Mode.BARN -> { val x = c.x + sin(t * 1.3f) * s * 0.24f; val lit = abs(x - c.x) < s * 0.13f; val p = Offset(x, c.y + s * 0.04f)
        drawCircle(softRadial(listOf(Color(0xFFFFF3B0), Color(0x88FFE680), Color.Transparent), p, s * 0.36f), s * 0.36f, p)
        drawCritter(Critter.OWL, c + Offset(0f, s * 0.06f), s * 0.2f, Offset(sin(t * 1.3f), 0f), if (lit) 0f else 1f, if (lit) 0.6f else 0f) }
      Mode.NOSE -> { val k = (t * 0.55f) % 1f; val on = k > 0.45f && k < 0.9f; val r = s * 0.3f; val hc = c + Offset(-s * 0.03f, s * 0.03f)
        drawCritter(Critter.DOG, hc, r, Offset(0f, 0.7f), if (on) 1f else 0f, if (on) 0.8f else 0f)
        if (on) for (i in 0..2) drawHeart(hc + Offset((i - 1) * s * 0.17f, -s * (0.12f + 0.3f * (k - 0.45f)) - (1 - abs(i - 1)) * s * 0.06f), s * 0.035f, Pal.pink)
        drawHand(hc + Offset(r * 0.05f + (if (on) 0f else s * 0.08f * (1 - k / 0.45f)), r * 0.24f + (if (on) 0f else s * 0.08f * (1 - k / 0.45f))), s * 0.13f, if (on) 1f else 0f) }
      Mode.PHONE -> { val ring = t % 2.4f < 1.1f; val sh = if (ring) sin(t * 34f) * s * 0.012f else 0f; val b = Rect(c.x - s * 0.21f + sh, c.y - s * 0.34f, c.x + s * 0.21f + sh, c.y + s * 0.34f)
        if (ring) for (i in 0..1) { val k = (t * 1.6f + i * 0.5f) % 1f; drawCircle(Color.White.copy(alpha = 0.7f * (1 - k)), s * (0.3f + 0.17f * k), c, style = Stroke(s * 0.02f)) }
        clayRect(b, s * 0.08f, Color(0xFF3D4668)); drawRoundRect(Color(0xFFFFF7DF), Offset(b.left + s * 0.03f, b.top + s * 0.04f), Size(b.width - s * 0.06f, s * 0.44f), CornerRadius(s * 0.05f))
        drawCritter(Critter.DOG, Offset(b.center.x, b.top + s * 0.26f), s * 0.125f, Offset.Zero, 0f, if (ring) 0f else abs(sin(t * 9f)))
        drawCallButton(Rect(Offset(b.center.x, b.bottom - s * 0.1f), s * 0.07f), true, t) }
      Mode.PUZZLE -> { val b = Rect(c, s * 0.29f); val k = (t * 0.5f) % 1f; val e = (k / 0.5f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        clayRect(b.inflate(s * 0.03f), s * 0.05f, Color(0xFFE2B27A), 0.5f)
        for (i in 0..3) translate(if (i == 3) s * 0.2f * (1 - e) else 0f, if (i == 3) s * 0.16f * (1 - e) else 0f) { clipPath(puzzlePath(i, 4, b)) { drawRect(listOf(Color(0xFFBFE8FF), Color(0xFFCDEEFF), Color(0xFFB7E3A5), Color(0xFFC7EBB4))[i], b.topLeft - Offset(b.width, b.width), Size(b.width * 3, b.width * 3)); drawCritter(Critter.CAT, b.center + Offset(0f, s * 0.03f), s * 0.17f, Offset.Zero, 0f, if (k > 0.55f) 0.7f else 0f) }; drawPath(puzzlePath(i, 4, b), Color.White.copy(alpha = 0.8f), style = Stroke(s * 0.01f)) } }
      Mode.CARE -> drawCareChoice(true, Critter.MONKEY, c, s * 1.02f, t)
      Mode.PARROT -> drawParrot(c + Offset(0f, s * 0.07f), s * 0.24f, t, if (t % 3f < 0.6f) 1f else 0f, 0.4f, if (t % 3f < 1.2f) abs(sin(t * 12f)) else 0f, sin(t * 1.4f) * 8f, if (t % 3.3f < 0.14f) 1f else 0f)
      Mode.TEA -> { val k = (t * 0.45f) % 1f; val pour = k in 0.25f..0.7f; drawOval(Color.White.copy(alpha = 0.6f), Offset(c.x - s * 0.42f, c.y + s * 0.16f), Size(s * 0.84f, s * 0.24f)); val cu = c + Offset(-s * 0.15f, s * 0.18f)
        if (pour) drawLine(Color(0xFFC9813F), c + Offset(-s * 0.12f, -s * 0.12f), cu, s * 0.022f, StrokeCap.Round); drawCup(cu, s * 0.3f, ((k - 0.25f) / 0.45f).coerceIn(0f, 1f), Pal.coral, t); drawTeapot(c + Offset(s * 0.13f, -s * 0.12f), s * 0.24f, if (pour) -20f else 0f) }
      Mode.MEMORY -> { val k = (t * 0.4f) % 1f; for (i in 0..1) { val talk = if ((k * 3f).toInt() == i) 0.7f else 0f; val open = if (k > 0.67f) min(1f, (k - 0.67f) * 8f) else 0f
          drawSoundBox(Rect(Offset(c.x + (i - 0.5f) * s * 0.42f, c.y + s * 0.09f), s * 0.2f), if (i == 0) Pal.sky else Pal.coral, Critter.CAT.takeIf { open > 0f }, open, talk, t) } }
      Mode.FACES -> { drawCritter(Critter.PIG, c, s * 0.29f, Offset.Zero, 0f, 0f, bare = true); val k = (t * 0.35f) % 1f; val e = (k / 0.35f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
          drawFaceBit(Bit.GOGGLE, c + Offset(0f, -s * 0.05f), s * 0.29f, if (t % 3f < 0.14f) 1f else 0f, look = Offset(0.4f, 0.5f)); drawFaceBit(Bit.TONGUE, c + Offset(0f, s * 0.17f), s * 0.29f); drawFaceBit(Bit.CLOWN, c + Offset(s * 0.34f * (1 - e), s * (0.06f - 0.4f * (1 - e))), s * 0.29f) }
      Mode.PLANTS -> { val b = Rect(c.x - s * 0.2f, c.y + s * 0.14f, c.x + s * 0.2f, c.y + s * 0.4f); val k = ((t * 0.3f) % 1.4f / 0.8f).coerceAtMost(1f); drawPot(b, Color(0xFFE58A5B), 0.5f); drawPlant(Plant.SUNFLOWER, 1f + 3f * k, Offset(b.center.x, b.top + s * 0.01f), s * 0.62f, sin(t * 2f) * 0.6f)
          drawCan(Offset(c.x + s * 0.17f, c.y - s * 0.08f), s * 0.22f, -20f + sin(t * 3f) * 5f) }
      Mode.POST -> { val b = Rect(c.x - s * 0.32f, c.y - s * 0.02f, c.x + s * 0.32f, c.y + s * 0.38f); clayRect(b, s * 0.05f, Color(0xFFE5484D)); for ((i, sh) in listOf(Shape.STAR, Shape.CIRCLE).withIndex()) drawPath(shapePath(tmpPath(), sh, Offset(c.x + (i - 0.5f) * s * 0.32f, c.y + s * 0.19f), s * 0.115f), Color(0xFF6A1F2B))
          val k = ((t * 0.5f) % 1.3f).coerceAtMost(1f); val e = k * k * (3 - 2 * k); drawParcel(Shape.STAR, Offset(c.x - s * 0.16f + s * 0.12f * (1 - e), c.y - s * 0.24f + s * 0.43f * e), s * 0.12f * (1f - 0.15f * e)) }
      Mode.BAND -> { val beat = abs(sin(t * 5f)); listOf(Critter.DOG to -0.24f, Critter.FROG to 0.24f).forEachIndexed { i, (k, dx) -> drawCritter(k, c + Offset(s * dx, -s * 0.02f - s * 0.03f * (if (i == 0) beat else 1f - beat)), s * 0.155f, Offset(0f, 0.3f), 0f, 0.4f) }
          clayRect(Rect(c.x - s * 0.17f, c.y + s * 0.13f, c.x + s * 0.17f, c.y + s * 0.33f), s * 0.05f, Pal.coral, 0.4f); drawOval(Color(0xFFFFF1D6), Offset(c.x - s * 0.17f, c.y + s * 0.09f), Size(s * 0.34f, s * 0.1f)); for (i in 0..1) { val q = (t * 0.6f + i * 0.5f) % 1f; drawNote(c + Offset((i - 0.5f) * s * 0.3f, -s * (0.2f + 0.2f * q)), s * 0.07f, Pal.sun.copy(alpha = 1f - q)) } }
      Mode.WORDBOOK -> { val b = Rect(c.x - s * 0.34f, c.y - s * 0.25f, c.x + s * 0.34f, c.y + s * 0.27f); clayRect(b.inflate(s * 0.02f), s * 0.05f, Color(0xFFE8826B)); drawRoundRect(Color(0xFFFFFBF1), b.topLeft, b.size, CornerRadius(s * 0.03f)); drawLine(Color(0x33000000), Offset(c.x, b.top), Offset(c.x, b.bottom), s * 0.012f)
          drawThing(1, Offset(b.left + b.width * 0.25f, c.y), s * 0.4f); for (i in 0..1) drawRoundRect(Color(0xFFCFC6E6), Offset(c.x + s * 0.06f, c.y - s * 0.07f + i * s * 0.1f), Size(s * (0.22f - 0.07f * i), s * 0.045f), CornerRadius(s * 0.02f))
          val k = (t * 0.45f) % 1.5f; if (k < 1f) { val x = cos(k * PI.toFloat()); scale(abs(x).coerceAtLeast(0.02f), 1f, Offset(c.x, c.y)) { val l = if (x > 0) c.x else b.left; drawRoundRect(Color(0xFFFFF3DA), Offset(l, b.top), Size(b.width / 2, b.height), CornerRadius(s * 0.03f)) } } }
      Mode.CAKE -> { val b = Rect(c.x - s * 0.3f, c.y + s * 0.06f, c.x + s * 0.3f, c.y + s * 0.34f); drawBirthdayCake(b, 3, t, { i -> Offset(c.x + (i - 1) * s * 0.16f, b.top - s * 0.17f) }) { true } }
      Mode.TRAIN -> locomotive(c, s * 0.39f, t * 2f)
      Mode.BLOCKS -> { val bs = s * 0.22f; val n = 3 + ((t * 1.2f).toInt() % 2)   // a little tower that gains a block, then loses it
        for (i in 0 until n) { val bc = Offset(c.x + (if (i % 2 == 0) -1f else 1f) * s * 0.015f, rc.top + s * 0.93f - bs * (i + 0.5f))
          drawRoundRect(Pal.vivid[(i * 2 + 1) % Pal.vivid.size], bc - Offset(bs / 2, bs / 2), Size(bs, bs), CornerRadius(bs * 0.18f))
          drawStar(bc, bs * 0.26f, Color.White.copy(alpha = 0.9f)) } }
      Mode.PIANO -> { val kw = s * 0.09f; val hit = ((t * 4f).toInt()) % 8
        for (i in 0 until 8) { val x = rc.left + s * 0.1f + i * (kw + s * 0.012f); val lit = i == hit
          drawRoundRect(RAINBOW[i].lighten(if (lit) 0.35f else 0f), Offset(x, rc.top + s * (if (lit) 0.36f else 0.34f)), Size(kw, s * 0.5f), CornerRadius(kw * 0.3f)) }
        drawNote(Offset(rc.left + s * 0.1f + hit * (kw + s * 0.012f) + kw / 2, rc.top + s * 0.2f - ((t * 4f) % 1f) * s * 0.06f), s * 0.07f, Color.White) }
      Mode.WHERE -> { // three friends; one gets found and bounces, with a little speech bubble
        val pick = ((t / 2.2f).toInt()) % 3; val ph = (t / 2.2f) % 1f
        clayRect(Rect(c.x - s * 0.12f, rc.top + s * 0.08f, c.x + s * 0.12f, rc.top + s * 0.24f), s * 0.07f, Color.White, 0.4f)
        for (i in 0 until 3) drawCircle(Pal.grape.copy(alpha = 0.7f), s * 0.016f, Offset(c.x + (i - 1) * s * 0.055f, rc.top + s * 0.16f - abs(sin(t * 6f + i)) * s * 0.02f))
        listOf(Critter.COW, Critter.DUCK, Critter.LION).forEachIndexed { i, k -> val found = i == pick && ph > 0.45f
          val cc = Offset(rc.left + s * (0.2f + i * 0.3f), rc.top + s * 0.62f - (if (found) abs(sin((ph - 0.45f) * 12f)) * s * 0.06f else 0f))
          if (found) drawStar(cc + Offset(s * 0.1f, -s * 0.14f), s * 0.04f, Pal.sun, t * 90f)
          drawCritter(k, cc, s * 0.13f, Offset.Zero, 0f, if (found) 0.6f else 0f) } }
      Mode.FAMILY -> { // three photo frames with drawn faces (no real photos) and a heart; one "talks"
        val who = ((t / 1.8f).toInt()) % 3
        listOf(Triple(-0.22f, 0.08f, -6f), Triple(0.22f, 0.08f, 6f), Triple(0f, -0.12f, 0f)).forEachIndexed { i, (dx, dy, tilt) ->
          val fc = c + Offset(dx * s, dy * s - (if (i == who) abs(sin(t * 5f)) * s * 0.025f else 0f)); val fs = s * 0.34f
          rotate(tilt, fc) { clayRect(Rect(fc.x - fs / 2, fc.y - fs / 2, fc.x + fs / 2, fc.y + fs / 2), fs * 0.12f, Color.White, 0.5f)
            drawCircle(listOf(Color(0xFFFFD9B8), Color(0xFFE8B48A), Color(0xFFC68B5E))[i], fs * 0.3f, fc)
            for (ex in listOf(-0.1f, 0.1f)) drawCircle(Pal.ink, fs * 0.035f, fc + Offset(ex * fs, -fs * 0.05f))
            drawArc(Pal.ink, 20f, 140f, false, fc + Offset(-fs * 0.1f, -fs * 0.0f), Size(fs * 0.2f, if (i == who) fs * 0.16f else fs * 0.1f), style = Stroke(fs * 0.03f)) } }
        drawHeart(c + Offset(s * 0.3f, -s * 0.28f), s * 0.06f * (1 + 0.1f * sin(t * 3f)), Pal.pink) }
      Mode.BOOK -> { drawSticker(Sticker.DOG, c + Offset(-s * 0.14f, -s * 0.08f), s * 0.2f, t, true); drawSticker(Sticker.STAR, c + Offset(s * 0.16f, s * 0.12f), s * 0.17f, t, true) }
      Mode.BEDTIME -> { for (i in 0 until 6) drawStar(Offset(rc.left + s * ((i * 41 % 100) / 100f), rc.top + s * ((i * 23 % 60) / 100f)), s * 0.018f, Color.White.copy(alpha = 0.4f + 0.3f * sin(t + i)))
        val mc = Offset(rc.left + s * 0.72f, rc.top + s * 0.27f); drawCircle(Color(0xFFFFF1B8), s * 0.13f, mc); drawCircle(MODE_BG.getValue(Mode.BEDTIME).first, s * 0.11f, mc + Offset(s * 0.06f, -s * 0.03f))
        drawCritter(Critter.CAT, Offset(c.x - s * 0.05f, c.y + s * 0.17f), s * 0.2f * (1 + 0.03f * sin(t * 1.5f)), Offset.Zero, 1f, 0f)
        val zt = (t * 0.4f) % 1f; drawStar(Offset(c.x + s * 0.15f + zt * s * 0.05f, c.y - zt * s * 0.15f), s * 0.035f, Color.White.copy(alpha = 1 - zt)) }
    }
  }
  drawRoundRect(Color.White.copy(alpha = 0.7f), rc.topLeft, rc.size, CornerRadius(rad), style = Stroke(rc.minDimension * 0.02f))
}

internal class MenuModel {
  companion object {
    /** More tiles than this are dealt out over pages (v15), so they stay big; the last tile of each page turns it. */
    const val ONE_PAGE = 18
    const val BIG_PAGE = 9
    private val most get() = if (PlayOptions.big) BIG_PAGE else ONE_PAGE
    fun pages(n: Int) = if (n <= most) 1 else (n + most - 2) / (most - 1)
    /** The tiles of page [p]: as even as they go. */
    fun <T> onPage(all: List<T>, p: Int): List<T> { val k = pages(all.size); if (k == 1) return all; val per = (all.size + k - 1) / k; return all.drop(p.coerceIn(0, k - 1) * per).take(per) }
  }
  var page = 0; var turnedAt = -10f
  /** Size of the parent gear's top-right corner, in px; tiles stay out of it. */
  var gear = 0f
  var w = 1f; var h = 1f; var t = 0f; var lastTouch = 0f; var px = 0f; var py = 0f; var tx = 0f; var ty = 0f
  val hit = HashMap<Int, Float>(); val parts = Particles()
  var picking: Mode? = null; var pickAt = 0f
  private var cn = -1; private var cw = -1f; private var ch = -1f; private var cg = -1f; private var cache: List<Rect> = emptyList()
  /** Featured (first) mode gets a big hero card; the rest flow into a grid. Computed once per size (it tries 15 layouts) and cached:
   *  it's asked for every frame by the drawing and on every tap (plain number compare, no key string per frame). */
  fun rects(n: Int): List<Rect> {
    if (n != cn || w != cw || h != ch || gear != cg) { cache = layoutRects(n); cn = n; cw = w; ch = h; cg = gear }
    return cache
  }
  private fun layoutRects(n: Int): List<Rect> {
    val pad = min(w, h) * (if (n >= 19) 0.028f else 0.06f); val top = pad * 1.4f
    if (n <= 1) return listOf(Rect(w * 0.2f, h * 0.15f, w * 0.8f, h * 0.85f))
    return if (w > h) {
      // Candidates: hero at 36/32/28/24/20/16% of the width (the small heroes only win on short phones with 14+ tiles; 16% since v13.9), grid full / clear of the gear's column / below the gear's row. Take the first
      // that misses the gear; if its tiles are under 30% of the hero (short phones), take the one with the biggest tiles.
      // skipGear (v13.9, 17+ tiles): lay out one extra cell and leave empty the one under the gear.
      fun layout(frac: Float, cutW: Float, cutTop: Float, skipGear: Boolean = false): List<Rect> {
        val hw = min(w * frac, h - top - pad); val hero = Rect(pad * 1.2f, (h - hw) / 2 + top * 0.3f, pad * 1.2f + hw, (h + hw) / 2 + top * 0.3f)
        val y0 = max(top - pad * 0.25f, cutTop)
        val cells = Layout.grid(n - 1 + (if (skipGear) 1 else 0), w - hero.right - pad - cutW, h - y0 - pad * 0.75f, pad * 0.55f, square = true).map { it.translate(Offset(hero.right + pad * 0.3f, y0)) }
        val grid = if (!skipGear) cells else { val g = cells.indexOfFirst { it.overlaps(gearRect) }; cells.filterIndexed { i, _ -> i != (if (g >= 0) g else cells.lastIndex) } }
        return listOf(hero) + grid
      }
      val options = listOf(0.36f, 0.32f, 0.28f, 0.24f, 0.2f, 0.16f).flatMap { f -> listOf(layout(f, 0f, 0f), layout(f, gear, 0f), layout(f, 0f, gear), layout(f, 0f, 0f, skipGear = true)) }
      // 23 tiles (v14.7) on a phone held sideways: no big hero, all tiles alike in even rows, the cell under the gear left empty
      fun even(): List<Rect> { val y0 = pad * 0.5f
        val cells = Layout.grid(n + 1, w, h - y0, pad * 0.4f, square = true).map { it.translate(Offset(0f, y0)) }
        val g = cells.indexOfFirst { it.overlaps(gearRect) }; return cells.filterIndexed { i, _ -> i != (if (g >= 0) g else cells.lastIndex) } }
      val clear = options.filter { o -> o.none { it.overlaps(gearRect) } }.ifEmpty { options }
      val best = if (clear[0].drop(1).all { it.width >= clear[0][0].width * 0.3f }) clear[0] else clear.maxBy { it[1].width }
      if (gear > 0f && best[1].width < gear * 91f / 80f) listOf(best, even()).filter { o -> o.none { it.overlaps(gearRect) } }.maxByOrNull { o -> o.minOf { it.width } } ?: best else best
    } else {
      // 13+ tiles (v13.5 has 14): a smaller hero leaves the grid room for 90 dp tiles on the folded Fold. v13.9 (17+ tiles): the
      // hero shrinks step by step until the grid tiles are at least 91 dp (the gear is 80 dp, so it gives the density; without a
      // gear, 22% of the width); if none gets there, the biggest tiles win.
      fun layout(frac: Float): List<Rect> {
        val hs = min(min(w - pad * 2, h * frac), if (gear > 0f) w - gear * 2.2f else w); val hero = Rect((w - hs) / 2, top, (w + hs) / 2, top + hs)
        return listOf(hero) + Layout.grid(n - 1, w - pad * 0.6f, h - hero.bottom - pad * 0.5f, pad * 0.45f, square = true).map { it.translate(Offset(pad * 0.3f, hero.bottom + pad * 0.1f)) }
      }
      val options = (if (n > 12) listOf(0.25f, 0.2f, 0.15f, 0.12f) else listOf(0.3f)).map { layout(it) }
      val minTile = if (gear > 0f) gear * 91f / 80f else w * 0.22f
      options.firstOrNull { o -> o.drop(1).all { it.width >= minTile } } ?: options.maxBy { it[1].width }
    }
  }
  private val gearRect get() = Rect(w - gear, 0f, w, gear)
  fun step(dt: Float) { px += (tx - px) * min(1f, dt * 3f); py += (ty - py) * min(1f, dt * 3f); parts.step(dt) }
}

/** Turns the page: a round arrow and a dot per page, no words. */
private fun DrawScope.drawPageTile(rc: Rect, page: Int, pages: Int, t: Float) {
  val s = rc.minDimension; val c = rc.center - Offset(0f, s * 0.05f); val r = s * 0.33f; val d = if (page == pages - 1) -1f else 1f; val x = d * sin(t * 2.5f) * s * 0.02f
  drawRoundRect(Color.White.copy(alpha = 0.35f), rc.topLeft, rc.size, CornerRadius(s * 0.24f)); clayCircle(c, r, Color.White)
  for (k in listOf(-1f, 1f)) drawLine(Pal.coral, c + Offset(x - d * r * 0.2f, k * r * 0.45f), c + Offset(x + d * r * 0.28f, 0f), r * 0.2f, StrokeCap.Round)
  for (i in 0 until pages) drawCircle(if (i == page) Pal.coral else Color.White, s * 0.045f, Offset(rc.center.x + (i - (pages - 1) / 2f) * s * 0.14f, rc.bottom - s * 0.09f))
}

@Composable
fun MenuScreen(all: List<Mode>, onPick: (Mode) -> Unit) = MenuScreenFor(remember { MenuModel() }, all, onPick)

@Composable
internal fun MenuScreenFor(m: MenuModel, all: List<Mode>, onPick: (Mode) -> Unit) {
  val pages = MenuModel.pages(all.size); if (m.page >= pages) m.page = 0
  var page by remember { mutableIntStateOf(m.page) }; if (page != m.page) page = m.page
  val modes = MenuModel.onPage(all, page); val cells = modes.size + (if (pages > 1) 1 else 0)
  val pick by rememberUpdatedState(onPick)
  val time = rememberTicker { dt, t -> m.t = t; m.step(dt); val p = m.picking; if (p != null && t - m.pickAt > 0.35f) { m.picking = null; pick(p) } }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.w = it.width.toFloat(); m.h = it.height.toFloat() }.multiTouch(all to page, onDown = { _, p ->
    m.lastTouch = m.t; m.tx = p.x / m.w - 0.5f; m.ty = p.y / m.h - 0.5f
    val rects = m.rects(cells); val i = rects.indexOfFirst { it.contains(p) }
    if (i == modes.size) { if (m.picking == null) { m.page = (m.page + 1) % pages; page = m.page; m.hit.clear(); m.turnedAt = m.t; Audio.play(Sfx.swish, 0.6f); Audio.play(Sfx.xylo[if (page == 0) 2 else 5], 0.4f); Fx.tap() } }
    else if (i >= 0) { if (m.picking == null) { m.hit[i] = m.t; m.picking = modes[i]; m.pickAt = m.t; Audio.play(Sfx.chime); Fx.tap(); m.parts.burst(p.x, p.y, 24, Pal.vivid, kind = 4, speed = 1000f, size = rects[i].width * 0.035f) } }
    else { Audio.play(Sfx.bells[(p.x / m.w * 9).toInt().coerceIn(0, 9)], 0.35f); m.parts.burst(p.x, p.y, 8, listOf(Color.White, Pal.sun), kind = 1, speed = 400f, size = 14f) }
  })) {
    val t = time.value; val mm = min(size.width, size.height); m.gear = 80.dp.toPx()
    val px = m.px * mm + sin(t * 0.15f) * mm * 0.02f; val py = m.py * mm * 0.5f
    if (PlayOptions.dusk) duskBackdrop(t) else {
      meshBg(Color(0xFFB9E2FF), Color(0xFFFFEEF5), listOf(Pal.lilac to Offset(0.9f, 0.3f), Color(0xFFFFF0C2) to Offset(0.08f, 0.05f), Pal.blush to Offset(0.2f, 0.9f)), t)
      edgeGlow(Color(0xFFFFEEF5))   // v14 shared soft edge
      val sunC = Offset(size.width * 0.1f - px * 0.02f, size.height * 0.1f - py * 0.02f)
      drawCircle(softRadial(listOf(Color(0xFFFFF1B0), Color(0x00FFF1B0)), sunC, mm * 0.32f), mm * 0.32f, sunC)
      drawCircle(softRadial(listOf(Color(0xFFFFF6C9), Color(0xFFFFCF5A)), sunC - Offset(mm * 0.03f, mm * 0.03f), mm * 0.13f), mm * 0.1f, sunC)
      for (i in 0 until 3) softCloud(Offset(((t * 8f + i * size.width / 2.3f) % (size.width * 1.5f)) - size.width * 0.25f - px * 0.05f, size.height * (0.08f + 0.06f * i) - py * 0.05f), mm * 0.055f, 0.55f)
      for (i in 0 until 2) softCloud(Offset(((t * 16f + i * size.width / 1.6f + 200f) % (size.width * 1.5f)) - size.width * 0.25f - px * 0.12f, size.height * (0.2f + 0.3f * i) - py * 0.1f), mm * 0.09f, 0.8f)
      translate(-px * 0.08f, -py * 0.05f) { scale(1.12f, 1.12f, Offset(size.width / 2, size.height * 0.84f)) { hills(Color(0xFFD5EDCC), size.height * 0.84f, size.height * 0.08f, 0f) } }
      translate(-px * 0.16f, -py * 0.08f) { scale(1.12f, 1.12f, Offset(size.width / 2, size.height * 0.92f)) { hills(Color(0xFFB2E0A6), size.height * 0.92f, size.height * 0.06f, 1f) } }
    }
    val rects = m.rects(cells); val idle = t - m.lastTouch > 5f; val attract = ((t / 2.5f).toInt()) % modes.size
    val deal = ((t - m.turnedAt) * 3.2f).coerceIn(0f, 1f)   // a new page springs in
    if (pages > 1) rects.getOrNull(modes.size)?.let { drawPageTile(it, page, pages, t) }
    modes.forEachIndexed { i, mode ->
      val rc0 = rects[i]; val since = t - (m.hit[i] ?: -10f)
      val bob = sin(t * 1.6f + i * 1.1f) * rc0.height * (if (i == 0) 0.012f else 0.01f)
      // spring press: quick squash then overshoot
      var s = 1f + (if (since < 0.6f) 0.12f * exp(-since * 7f) * sin(since * 24f) else 0f)
      if (i == 0) s += 0.015f * sin(t * 2.2f)
      if (idle && i == attract) s += 0.05f * abs(sin(t * 5f))
      s *= 0.75f + 0.25f * deal * (2f - deal)
      val rc = rc0.translate(Offset(0f, bob))
      scale(s, s, rc.center) {
        if (i == 0) { drawRoundRect(softRadial(listOf(Pal.sun.copy(alpha = 0.45f), Color.Transparent), rc.center, rc.width * (if (PlayOptions.dusk) 0.65f else 0.75f)), rc.topLeft - Offset(rc.width * 0.15f, rc.height * 0.15f), Size(rc.width * 1.3f, rc.height * 1.3f), CornerRadius(rc.width * 0.4f)) }
        drawModeIcon(mode, rc, t)
        if (i == 0) { val bc = Offset(rc.right - rc.width * 0.1f, rc.top + rc.width * 0.1f); clayCircle(bc, rc.width * 0.075f, Pal.sun); drawStar(bc, rc.width * 0.05f, Color.White, t * 30f) }
      }
      if (idle && i == attract) drawHand(rc.center + Offset(rc.width * 0.15f, rc.height * 0.2f), rc.width * (if (i == 0) 0.07f else 0.11f), abs(sin(t * 2.5f)))
    }
    m.parts.draw(this)
  }
}

/** Shown in Parent settings › Credits. The music lines are incompetech's required attribution, verbatim (CC BY 4.0). */
internal val CREDITS = listOf("Monkeys Spinning Monkeys", "Beachfront Celebration").joinToString("\n\n") {
  "\"$it\" Kevin MacLeod (incompetech.com)\nLicensed under Creative Commons: By Attribution 4.0 License\nhttp://creativecommons.org/licenses/by/4.0/\n" +
    "Edited: trimmed/looped and re-encoded for Tap Zoo."
} + "\n\nBalloon pop: \"Pop 01\" by LilMati and \"Balloon Pop\" by Breviceps (freesound.org, CC0)." +
  "\nHorse whinny: Lemasson A, Remeuf K, Trabalon M, Cuir F, Hausberger M (2015), PLOS ONE 10(2): e0118468, S2 Sound, CC BY 4.0 " +
  "(creativecommons.org/licenses/by/4.0), trimmed. Sheep, rooster (PDSounds), owl (US National Park Service): public domain. " +
  "Pig: \"Pig grunt\" by erdie (Wikimedia Commons, CC BY 3.0, creativecommons.org/licenses/by/3.0), trimmed. " +
  "Monkey: chimpanzee recordings \"monkeys3\" and \"monkey2\" by Radio_fragola_gorizia (freesound.org, CC0). " +
  "Goat, hen and turkey (PDSounds): public domain. Elephant: Zagzav12 (CC0). " +
  "Donkey: \"Donkey Braying in mountain\" by Sacha.Julien; lion: \"LION ROAR\" by Podcapocalipsis; frog: \"Pacific Tree Frogs in Secluded Pond\" by CVLTIV8R (freesound.org, CC0). " +
  "Second sheep and elephant calls are from the same recordings; second goat call: \"Goat Baa\" by satoristudios3 (freesound.org, CC0). " +
  "\nBaby animals (v14): foal: \"Horse Small Whinny\" by DrinkingWindGames (freesound.org, CC BY 4.0, creativecommons.org/licenses/by/4.0), trimmed. " +
  "Puppy: \"Puppy Bark\" by AntumDeluge; kitten: \"Kitten Meowing\" by lolamadeus; calf and chick: TheKingOfGeeks360; lamb: \"Lambs bleating\" by satoristudios3; " +
  "piglet: \"Piglet_Squeal_01\" by wwstudioswastaken (freesound.org, CC0). " +
  "\nAll animal names, the Where's the cow? voice, and the other animal sounds, made with elevenlabs.io (voice \"Jessica\"). Other music and sounds are original to Tap Zoo."

/** Parent-only "App updates" row (this panel is behind the 3-second gear hold). Nothing here runs on its own. */
@Composable
fun UpdatesRow(label: TextStyle) {
  val act = androidx.activity.compose.LocalActivity.current as? MainActivity
  val u = Updater.ui
  val rel = u.release
  val (button, onClick) = when (u.phase) {
    UpdPhase.AVAILABLE -> "Install ${rel?.versionName}" to { act?.installUpdate() }
    UpdPhase.NEEDS_PERMISSION -> "Allow installs" to { act?.allowInstalls() }
    UpdPhase.CHECKING, UpdPhase.DOWNLOADING, UpdPhase.INSTALLING, UpdPhase.CONFIRM -> null to {}
    else -> "Check for updates" to { act?.checkForUpdates() }
  }
  val tint = when (u.phase) {
    UpdPhase.ERROR -> Color(0xFFD64545); UpdPhase.AVAILABLE, UpdPhase.DONE -> Color(0xFF2E9E4F); UpdPhase.NEEDS_PERMISSION -> Color(0xFFB7791F); else -> Color(0xFF666677)
  }
  val installed = remember(act) { act?.let { runCatching { it.packageManager.getPackageInfo(it.packageName, 0).versionName }.getOrNull() } }
  Column(Modifier.fillMaxWidth().background(Color(0xFFF2F4FA), RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        BasicText("App updates", style = label)
        BasicText(u.message.ifEmpty { "Installed: version ${installed ?: "?"}. Updates come from Tap Zoo's GitHub releases." },
          style = TextStyle(fontSize = 13.sp, color = tint), maxLines = 3)
      }
      if (button != null) Box(Modifier.padding(start = 10.dp).background(if (u.phase == UpdPhase.AVAILABLE) Color(0xFF2E9E4F) else Color(0xFF4D96FF), RoundedCornerShape(14.dp))
        .clickable { onClick() }.padding(horizontal = 16.dp, vertical = 10.dp)) { BasicText(button, style = label.copy(color = Color.White, fontSize = 15.sp)) }
    }
    if (u.phase == UpdPhase.DOWNLOADING || u.phase == UpdPhase.CHECKING || u.phase == UpdPhase.INSTALLING) {
      val p = u.progress
      Box(Modifier.fillMaxWidth().height(6.dp).background(Color(0xFFDDDDE6), RoundedCornerShape(3.dp))) {
        if (p != null) Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0f, 1f)).background(Color(0xFF4D96FF), RoundedCornerShape(3.dp)))
      }
    }
  }
}
