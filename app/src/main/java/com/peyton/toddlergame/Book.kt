package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import kotlin.math.*

sealed interface BookTap {
  data class Play(val s: Sticker) : BookTap
  data class Locked(val s: Sticker) : BookTap
  data class Page(val page: Int) : BookTap
  data object Nothing : BookTap
}

/** The sticker book (v14, BookTest): pages of six big stickers with round page arrows (no words). An unlocked sticker plays its
 *  sound and dances when tapped; a locked one is a soft silhouette that just wiggles (no fail sound, no "you need N stars").
 *  Stickers unlocked since her last look glow, and the book opens on the page of the first new one. Pure layout + state. */
internal class BookModel(val stars: Int, seen: Int) {
  companion object { const val PER_PAGE = 6 }
  val pages = (Sticker.entries.size + PER_PAGE - 1) / PER_PAGE
  val unlocked = Sticker.unlocked(stars)
  val fresh: IntRange; var page: Int; private set
  init { val (f, p) = bookStart(stars, seen, PER_PAGE); fresh = f; page = p }
  var w = 0f; private set; var h = 0f; private set
  var slots: List<Rect> = emptyList(); private set
  var prev = Rect.Zero; private set; var next = Rect.Zero; private set
  var bookRect = Rect.Zero; private set
  var t = 0f; private set
  val pressAt = HashMap<Sticker, Float>(); var turnedAt = -10f; private set

  fun setup(width: Float, height: Float, corner: Float) {
    if (width == w && height == h) return
    w = width; h = height
    if (!(w > 0f && h > 0f)) { slots = emptyList(); return }
    val land = w >= h; val arrow = max(corner * 1.15f, min(w, h) * 0.14f)
    if (land) {   // arrows at the sides, the open book in between
      bookRect = Rect(arrow * 1.1f, corner, w - arrow * 1.1f, h - min(w, h) * 0.05f)
      prev = Rect(arrow * 0.05f, h / 2 - arrow / 2 + corner / 2, arrow * 1.05f, h / 2 + arrow / 2 + corner / 2)
      next = Rect(w - arrow * 1.05f, prev.top, w - arrow * 0.05f, prev.bottom)
    } else {      // arrows along the bottom
      bookRect = Rect(min(w, h) * 0.04f, corner, w - min(w, h) * 0.04f, h - arrow * 1.25f)
      prev = Rect(w * 0.25f - arrow / 2, h - arrow * 1.1f, w * 0.25f + arrow / 2, h - arrow * 0.1f)
      next = Rect(w * 0.75f - arrow / 2, prev.top, w * 0.75f + arrow / 2, prev.bottom)
    }
    val gap = min(bookRect.width, bookRect.height) * 0.05f
    slots = Layout.grid(PER_PAGE, bookRect.width, bookRect.height, gap, square = true, tidy = true).map { it.translate(bookRect.topLeft) }
  }
  fun onPage(): List<Pair<Sticker, Rect>> = slots.mapIndexedNotNull { i, r -> Sticker.entries.getOrNull(page * PER_PAGE + i)?.let { it to r } }
  fun isUnlocked(s: Sticker) = s.ordinal < unlocked
  fun step(dtIn: Float) { t += if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f }

  fun tap(p: Offset): BookTap {
    if (!p.x.isFinite() || !p.y.isFinite() || slots.isEmpty()) return BookTap.Nothing
    if (page > 0 && prev.contains(p)) { page--; turnedAt = t; return BookTap.Page(page) }
    if (page < pages - 1 && next.contains(p)) { page++; turnedAt = t; return BookTap.Page(page) }
    val (s, _) = onPage().firstOrNull { (_, r) -> Offset(p.x, p.y).let { r.inflate(r.width * 0.02f).contains(it) } } ?: return BookTap.Nothing
    pressAt[s] = t
    return if (isUnlocked(s)) BookTap.Play(s) else BookTap.Locked(s)
  }
}

/** Each sticker's sound: critters say their real sound, objects make a matching effect. */
internal fun stickerSound(s: Sticker, sink: SoundSink) {
  val k = s.critter
  if (k != null) { sink.animalTap(k, 0); return }
  when (s) {
    Sticker.BALLOON -> sink.play(Sfx.balloonPop, 0.6f)
    Sticker.STAR -> sink.play(Sfx.twinkle, 0.7f)
    Sticker.HEART -> sink.play(Sfx.chime, 0.6f)
    Sticker.RAINBOW -> sink.play(Sfx.wheee, 0.5f)
    Sticker.FISH -> sink.play(Sfx.blub, 0.7f)
    Sticker.ROCKET -> sink.play(Sfx.whoosh, 0.6f)
    else -> sink.play(Sfx.chime, 0.5f)
  }
}

@Composable
fun BookScreen() {
  val stars = remember { Prefs.starBank().stars }
  val m = remember { BookModel(stars, Prefs.stickersSeen) }
  LaunchedEffect(Unit) { Prefs.stickersSeen = m.unlocked }   // seen now: they glow this visit only
  SceneOrBook(m)
}

@Composable
internal fun BookScreenFor(m: BookModel, sink: SoundSink = GameSound) {
  val time = rememberTicker { dt, _ -> m.step(dt) }
  val corner = with(androidx.compose.ui.platform.LocalDensity.current) { 80.dp.toPx() }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.setup(it.width.toFloat(), it.height.toFloat(), corner) }.multiTouch(Unit, onDown = { _, p ->
    when (val r = m.tap(p)) {
      is BookTap.Play -> { stickerSound(r.s, sink); sink.haptic(false) }
      is BookTap.Locked -> sink.play(Sfx.plip, 0.3f)
      is BookTap.Page -> sink.play(Sfx.swish, 0.4f)
      BookTap.Nothing -> {}
    }
  })) {
    m.setup(size.width, size.height, corner)   // v14.1: lay out for the size being drawn, never a size remembered from composition
    val t = time.value
    worldBackdrop(t)
    if (m.slots.isEmpty()) return@Canvas
    drawBook(m.bookRect, w = m.w >= m.h)
    val turn = (t - m.turnedAt).coerceAtLeast(0f); val slide = if (turn < 0.35f) (1f - turn / 0.35f) else 0f
    m.onPage().forEachIndexed { i, (s, r) ->
      val since = t - (m.pressAt[s] ?: -10f); val on = m.isUnlocked(s)
      val dance = if (since < 1.2f) exp(-since * 3f) else 0f
      val bounce = 1f + (if (on) 0.18f else 0.05f) * dance * abs(sin(since * 9f)) + 0.02f * sin(t * 1.5f + i)
      val tilt = if (on) dance * 14f * sin(since * 12f) else dance * 8f * sin(since * 30f)
      val c = r.center + Offset(slide * r.width * 0.3f, 0f)
      scale(bounce, bounce, c) { rotate(tilt, c) { drawSticker(s, c, r.width * 0.42f, t, on, glow = s.ordinal in m.fresh, talk = if (on) dance else 0f) } }
    }
    if (m.page > 0) drawArrow(m.prev, left = true, t)
    if (m.page < m.pages - 1) drawArrow(m.next, left = false, t)
    // page dots: where she is in the book, no numbers
    val dr = min(m.w, m.h) * 0.012f; val dy = if (m.w >= m.h) m.bookRect.bottom + (m.h - m.bookRect.bottom) / 2 else m.bookRect.bottom + dr * 2
    for (i in 0 until m.pages) drawCircle(if (i == m.page) Pal.coral else Color.White.copy(alpha = 0.8f), dr * (if (i == m.page) 1.3f else 1f), Offset(m.w / 2 + (i - (m.pages - 1) / 2f) * dr * 4f, dy))
  }
}

private fun DrawScope.drawBook(r: Rect, w: Boolean) {
  val rad = min(r.width, r.height) * 0.05f
  drawRoundRect(Pal.shadow.copy(alpha = 0.18f), r.topLeft + Offset(0f, rad * 0.4f), r.size, CornerRadius(rad))
  drawRoundRect(Color(0xFFE98A6B), r.topLeft - Offset(rad * 0.3f, rad * 0.3f), Size(r.width + rad * 0.6f, r.height + rad * 0.6f), CornerRadius(rad * 1.2f))
  drawRoundRect(Color(0xFFFFF8EC), r.topLeft, r.size, CornerRadius(rad))
  if (w) { drawLine(Color(0x22000000), Offset(r.center.x, r.top + rad), Offset(r.center.x, r.bottom - rad), rad * 0.25f)
    drawRect(Brush.horizontalGradient(listOf(Color(0x00000000), Color(0x14000000), Color(0x00000000)), r.center.x - rad * 2, r.center.x + rad * 2), Offset(r.center.x - rad * 2, r.top), Size(rad * 4, r.height)) }
}

private fun DrawScope.drawArrow(r: Rect, left: Boolean, t: Float) {
  val c = r.center + Offset((if (left) -1 else 1) * sin(t * 2.5f) * r.width * 0.03f, 0f); val rad = r.width * 0.42f
  drawCircle(Pal.shadow.copy(alpha = 0.15f), rad * 1.04f, c + Offset(0f, rad * 0.1f))
  drawCircle(Color.White, rad, c)
  val d = if (left) -1f else 1f; val a = rad * 0.45f; val ink = Pal.coral
  drawLine(ink, c + Offset(-d * a * 0.4f, -a), c + Offset(d * a * 0.5f, 0f), rad * 0.18f, StrokeCap.Round)
  drawLine(ink, c + Offset(-d * a * 0.4f, a), c + Offset(d * a * 0.5f, 0f), rad * 0.18f, StrokeCap.Round)
}

/** A die-cut sticker: white rim, art inside. Locked = soft grey silhouette on a dashed spot. [talk] opens critter mouths. */
internal fun DrawScope.drawSticker(s: Sticker, c: Offset, r: Float, t: Float, unlocked: Boolean, glow: Boolean = false, talk: Float = 0f) {
  if (!unlocked) {
    drawCircle(Color(0x14000000), r, c)
    drawCircle(Color(0x33000000), r, c, style = Stroke(r * 0.03f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(r * 0.12f, r * 0.1f))))
    drawIntoCanvas { cv -> cv.saveLayer(Rect(c, r * 1.2f), Paint().apply { colorFilter = ColorFilter.tint(Color(0x33505070), BlendMode.SrcIn) }) }
    drawStickerArt(s, c, r * 0.72f, t, 0f)
    drawIntoCanvas { it.restore() }
    return
  }
  if (glow) { val g = 0.5f + 0.5f * sin(t * 3f); drawCircle(softRadial(listOf(Pal.sun.copy(alpha = 0.55f * g + 0.25f), Color.Transparent), c, r * 1.35f), r * 1.35f, c)
    for (i in 0 until 5) { val a = t * 0.8f + i * 1.2566f; drawStar(c + Offset(cos(a), sin(a)) * r * 1.12f, r * 0.08f, Pal.sun.copy(alpha = 0.6f + 0.4f * sin(t * 4 + i))) } }
  drawCircle(Pal.shadow.copy(alpha = 0.2f), r, c + Offset(r * 0.03f, r * 0.07f))
  drawCircle(Color.White, r, c)
  drawCircle(MODE_BG_STICKER[s.ordinal % MODE_BG_STICKER.size], r * 0.88f, c)
  drawStickerArt(s, c, r * 0.72f, t, talk)
  // a little shine across the top: it's a glossy sticker
  drawArc(Color.White.copy(alpha = 0.35f), 200f, 70f, false, c - Offset(r * 0.75f, r * 0.75f), Size(r * 1.5f, r * 1.5f), style = Stroke(r * 0.07f, cap = StrokeCap.Round))
}
private val MODE_BG_STICKER = listOf(Color(0xFFDFF3D2), Color(0xFFD8ECFF), Color(0xFFFFE4EC), Color(0xFFFFF2C9), Color(0xFFEBE1FF), Color(0xFFD5F5EE))

private fun DrawScope.drawStickerArt(s: Sticker, c: Offset, r: Float, t: Float, talk: Float) {
  val k = s.critter
  if (k != null) { drawCritter(k, c, r * 0.78f, Offset.Zero, if ((t + s.ordinal) % 4f < 0.12f) 1f else 0f, talk * abs(sin(t * 14f))); return }
  when (s) {
    Sticker.BALLOON -> drawBalloon(c - Offset(0f, r * 0.15f), r * 0.55f, Pal.coral, t, 0f)
    Sticker.STAR -> drawStar(c, r * 0.8f, Pal.sun)
    Sticker.HEART -> drawHeart(c, r * 0.75f, Pal.pink)
    Sticker.RAINBOW -> for (i in 0 until 6) drawArc(RAINBOW[i], 180f, 180f, false, Offset(c.x - r * (0.9f - i * 0.11f), c.y - r * (0.6f - i * 0.11f)), Size(r * (1.8f - i * 0.22f), r * (1.8f - i * 0.22f)), style = Stroke(r * 0.1f))
    Sticker.FISH -> { drawPath(tmpPath().apply { moveTo(c.x + r * 0.35f, c.y); lineTo(c.x + r * 0.85f, c.y - r * 0.35f); lineTo(c.x + r * 0.85f, c.y + r * 0.35f); close() }, Color(0xFFFF8A3D))
      drawOval(Color(0xFFFF9F43), c - Offset(r * 0.7f, r * 0.42f), Size(r * 1.2f, r * 0.84f))
      drawRect(Color.White, Offset(c.x - r * 0.15f, c.y - r * 0.4f), Size(r * 0.14f, r * 0.8f))
      drawCircle(Color.White, r * 0.12f, c - Offset(r * 0.42f, r * 0.08f)); drawCircle(Color(0xFF222233), r * 0.06f, c - Offset(r * 0.42f, r * 0.08f)) }
    Sticker.ROCKET -> { drawRoundRect(Pal.blue, c - Offset(r * 0.22f, r * 0.7f), Size(r * 0.44f, r * 1.2f), CornerRadius(r * 0.22f))
      drawCircle(Color.White, r * 0.13f, c - Offset(0f, r * 0.25f)); drawCircle(Pal.sky, r * 0.09f, c - Offset(0f, r * 0.25f))
      drawPath(tmpPath().apply { moveTo(c.x - r * 0.12f, c.y + r * 0.5f); lineTo(c.x, c.y + r * (0.85f + 0.08f * sin(t * 20f))); lineTo(c.x + r * 0.12f, c.y + r * 0.5f); close() }, Pal.sun) }
    else -> drawStar(c, r * 0.6f, Pal.sun)
  }
}

/** A star just earned: it pops up, floats down into a little jar in the bottom corner with a soft twinkle, then all of it fades.
 *  Purely decorative (no touch handling), drawn over the game. [earned] counts stars earned this run; [stars] = the total. */
@Composable
fun StarToast(earned: Int, stars: Int) {
  var shownAt by remember { mutableStateOf(-10f) }
  var seen by remember { mutableIntStateOf(earned) }
  val time = rememberTicker()
  val t = time.value
  if (earned != seen) { seen = earned; shownAt = t }
  val k = t - shownAt
  if (k > 3f || k < 0f) return
  Canvas(Modifier.fillMaxSize()) { drawStarToast(k, stars) }
}

/** One frame of the star toast, [k] seconds after the star was earned (0 on the very first frame). */
internal fun DrawScope.drawStarToast(k: Float, stars: Int) {
  val mm = min(size.width, size.height); val jar = Offset(size.width - mm * 0.12f, size.height - mm * 0.14f)
  val fade = if (k > 2.4f) 1f - (k - 2.4f) / 0.6f else min(1f, k * 4f)
  val jr = mm * 0.07f
  // the jar: a round glass with the stars she has so far (up to 12 drawn) inside
  drawRoundRect(Color.White.copy(alpha = 0.55f * fade), jar - Offset(jr, jr), Size(jr * 2, jr * 2.1f), CornerRadius(jr * 0.6f))
  drawRoundRect(Color(0xFFE98A6B).copy(alpha = fade), jar - Offset(jr * 0.8f, jr * 1.2f), Size(jr * 1.6f, jr * 0.3f), CornerRadius(jr * 0.15f))
  for (i in 0 until min(12, max(0, stars - 1))) drawStar(jar + Offset(((i % 4) - 1.5f) * jr * 0.42f, jr * 0.75f - (i / 4) * jr * 0.4f), jr * 0.2f, Pal.sun.copy(alpha = fade))
  // the new star: pops up in the upper middle, then swoops into the jar
  val start = Offset(size.width / 2, size.height * 0.3f)
  val fly = ((k - 0.7f) / 0.9f).coerceIn(0f, 1f); val e = fly * fly * (3 - 2 * fly)
  val p = Offset(start.x + (jar.x - start.x) * e, start.y + (jar.y - start.y) * e - sin(e * PI.toFloat()) * mm * 0.15f)
  val pop = if (k < 0.7f) min(1f, k / 0.25f) * (1f + 0.15f * sin(k * 18f) * exp(-k * 4f)) else 1f - e * 0.6f
  if (fly < 1f) { drawCircle(softRadial(listOf(Pal.sun.copy(alpha = 0.5f), Color.Transparent), p, mm * 0.12f * pop), mm * 0.12f * pop, p)
    rotate(k * 120f, p) { drawStar(p, mm * 0.07f * pop, Pal.sun) } }
  else drawStar(jar + Offset(0f, jr * 0.2f), jr * 0.28f * (1f + 0.3f * exp(-(k - 1.6f) * 5f)), Pal.sun.copy(alpha = fade))
}

/** The tile menu's way into the sticker book (top left; the world map has its own book place). A plain tap: it's hers. */
@Composable
fun BookButton(modifier: Modifier, onTap: () -> Unit) {
  val time = rememberTicker()
  val fresh = remember { hasNewStickers() }
  Canvas(modifier.padding(22.dp).size(54.dp).testTag("book_button").pointerInput(Unit) { detectTapGestures { onTap() } }) {
    val r = size.minDimension / 2; val c = center; val t = time.value
    drawCircle(Color.White.copy(alpha = 0.9f), r, c)
    val b = Rect(c.x - r * 0.55f, c.y - r * 0.4f, c.x + r * 0.55f, c.y + r * 0.42f)
    drawRoundRect(Color(0xFFE98A6B), b.topLeft, b.size, CornerRadius(r * 0.1f))
    drawRoundRect(Color(0xFFFFF8EC), b.topLeft + Offset(r * 0.07f, r * 0.07f), Size(b.width - r * 0.14f, b.height - r * 0.14f), CornerRadius(r * 0.06f))
    drawLine(Color(0x33000000), Offset(c.x, b.top + r * 0.08f), Offset(c.x, b.bottom - r * 0.08f), r * 0.05f)
    drawStar(Offset(c.x + r * 0.27f, c.y), r * 0.2f * (1 + 0.08f * sin(t * 3f)), Pal.sun)
    drawHeart(Offset(c.x - r * 0.27f, c.y), r * 0.17f, Pal.pink)
    if (fresh) drawStar(Offset(c.x + r * 0.68f, c.y - r * 0.65f), r * 0.39f, Pal.coral)
  }
}
