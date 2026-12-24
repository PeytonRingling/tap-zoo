package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.*

/** One page: a thing from home with its recorded word (and maybe its second one), or a friend who says its own name. */
internal class WordPage(val word: String, val photo: File? = null, val friend: Critter? = null)

/** First words flip book (v16, WordBookTest): one big picture and its word to a page, and the book reads itself: it says the word, lets it
 *  sink in, and turns. A tap on the picture says it again; the round arrows (or a tap on the edge) turn the page either way. It reads
 *  through once and rests on the last page with a friend waving, until it is touched. [say] plays a word (0, or 1 for the other
 *  language) of page i and returns its seconds, or null when there is none. */
internal class WordBookModel(val pages: Int, private val sink: SoundSink = GameSound, private val say: (Int, Int) -> Float?) {
  companion object { const val HELLO = 0.9f; const val LOOK = 2.6f; const val SILENT = 1.2f; const val TURN = 0.55f; const val GAP = 0.45f }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  /** The open page; [pages] itself is the last one, "the end". */
  var page = 0; private set
  var turnAt = -10f; private set; var from = 0; private set
  var bounceAt = -10f; private set; var talkUntil = -10f; private set
  /** It is reading by itself. */
  var reading = true; private set
  private var sayAt: Float? = HELLO; private var second: Float? = null; private var nextAt: Float? = null
  var book = Rect.Zero; private set; var prev = Rect.Zero; private set; var next = Rect.Zero; private set
  val end get() = page >= pages
  val parts = Particles(160)
  /** 0..1 while a page turns. */
  val turn get() = ((t - turnAt) / TURN).coerceIn(0f, 1f)

  fun resize(width: Float, height: Float, home: Float = 0f) {
    if (!(width >= 2f && height >= 2f)) return
    w = width; h = height; val m = min(w, h); val a = max(home * 1.2f, m * 0.13f)
    if (w > h) { book = Rect(a * 1.15f, m * 0.05f, w - a * 1.15f, h - m * 0.05f); val y = h * 0.55f; prev = Rect(Offset(a * 0.6f, y), a / 2); next = Rect(Offset(w - a * 0.6f, y), a / 2) }
    else { book = Rect(m * 0.05f, home, w - m * 0.05f, h - a * 1.3f); prev = Rect(Offset(w * 0.25f, h - a * 0.65f), a / 2); next = Rect(Offset(w * 0.75f, h - a * 0.65f), a / 2) }
  }
  /** Where the picture and the word go on a page: side by side where the page is wide. */
  fun picture(): Rect { val b = book; val s = if (b.width > b.height * 1.15f) min(b.height * 0.8f, b.width * 0.46f) else min(b.width * 0.86f, b.height * 0.68f)
    return if (b.width > b.height * 1.15f) Rect(Offset(b.left + b.width * 0.26f, b.center.y), s / 2) else Rect(Offset(b.center.x, b.top + b.height * 0.06f + s / 2), s / 2) }
  fun label(): Rect { val b = book; val p = picture(); return if (b.width > b.height * 1.15f) Rect(b.center.x + b.width * 0.03f, b.top, b.right - b.width * 0.03f, b.bottom) else Rect(b.left + b.width * 0.05f, p.bottom, b.right - b.width * 0.05f, b.bottom) }

  private fun go(to: Int) {
    val n = to.coerceIn(0, pages); if (n == page) { bounceAt = t; return }
    from = page; page = n; turnAt = t; second = null; nextAt = null; talkUntil = -10f; sink.play(Sfx.swish, 0.5f)
    if (n < pages) sayAt = t + TURN + 0.15f
    else { sayAt = null; reading = false; sink.play(Sfx.twinkle, 0.3f); parts.burst(w / 2, h * 0.4f, 24, kind = 1, speed = min(w, h) * 0.7f, size = min(w, h) * 0.02f, up = min(w, h) * 0.3f, decay = 0.6f); if (sink === GameSound) Finds.award?.invoke("wordbook") }
  }
  /** The word; then the other language, if this page has one, and a moment to look. */
  private fun speak() {
    sayAt = null; val s = say(page, 0)
    if (s != null) { talkUntil = t + s; bounceAt = t; second = t + s + GAP } else nextAt = t + SILENT + LOOK
  }
  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt)
    sayAt?.let { if (t >= it) speak() }
    second?.let { if (t >= it) { second = null; if (!end) { val s = say(page, 1); if (s != null) { talkUntil = t + s; bounceAt = t }; nextAt = t + (s ?: -GAP) + LOOK } } }
    nextAt?.let { if (reading && t >= it) go(page + 1) }
  }
  fun tap(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || t - turnAt < TURN) return
    sink.haptic(); second = null
    val back = near(prev, p); val on = near(next, p)
    when {
      end -> { reading = true; go(if (back) pages - 1 else 0) }
      on || (!back && p.x > book.right - book.width * 0.08f) -> { reading = true; go(page + 1) }
      back || p.x < book.left + book.width * 0.08f -> if (page > 0) { reading = true; go(page - 1) } else { bounceAt = t; sink.play(Sfx.boings[1], 0.25f) }
      else -> { reading = true; nextAt = null; speak() }
    }
  }
  private fun near(r: Rect, p: Offset) = (r.center - p).getDistance() < r.width * 0.68f
}

private fun DrawScope.pageArrow(r: Rect, right: Boolean, alpha: Float) { val c = r.center; val q = r.width * 0.42f; clayCircle(c, q, Color.White.copy(alpha = alpha), alpha > 0.9f); val d = if (right) 1f else -1f
  for (s in listOf(-1f, 1f)) drawLine(Color(0xFF4E6FD0).copy(alpha = alpha), c + Offset(d * q * 0.28f, 0f), c + Offset(-d * q * 0.2f, s * q * 0.42f), q * 0.2f, StrokeCap.Round) }

@Composable fun WordBookScreen() {
  val ctx = LocalContext.current; val store = remember { FamilyStore(WordPhotos.root(ctx)) }
  val mine = remember { WordPhotos.images.toList() }
  // her own things first; friends fill the book up while there are only a few of them
  val pages = remember { mine.map { WordPage(faceName(it.first), photo = it.first) } + (if (mine.size >= 6) emptyList() else Critter.entries.shuffled().take(8 - mine.size).map { WordPage(it.name.lowercase().replaceFirstChar(Char::uppercase), friend = it) }) }
  val m = remember { WordBookModel(pages.size) { i, l -> val p = pages[i]; when {
    p.friend != null -> if (l == 0) { GameSound.animalTap(p.friend, 0); AnimalSounds.talkSecs(p.friend) } else null
    l == 1 && !PlayOptions.twoWords -> null
    else -> VoicePlayer.play((if (l == 0) store else store.second).voiceFor(p.photo!!)) } } }
  DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }
  WordBookScreenFor(m, pages) { i -> mine.getOrNull(i)?.second }
}

@Composable internal fun WordBookScreenFor(m: WordBookModel, pages: List<WordPage>, image: (Int) -> ImageBitmap?) {
  val density = LocalDensity.current; val home = Layout.HOME_DP * density.density; var size by remember { mutableStateOf(IntSize.Zero) }
  var shown by remember { mutableIntStateOf(m.page) }; var still by remember { mutableStateOf(true) }
  val time = rememberTicker { dt, _ -> m.step(dt); if (shown != m.page) shown = m.page; val s = m.turn >= 1f; if (still != s) still = s }
  Box(Modifier.fillMaxSize()) {
    Canvas(Modifier.fillMaxSize().onSizeChanged { size = it; m.resize(it.width.toFloat(), it.height.toFloat(), home) }.multiTouch(Unit, onDown = { _, p -> m.tap(p) })) {
      m.resize(this.size.width, this.size.height, home)
      val t = time.value; val mt = m.t; val b = m.book; val s = min(b.width, b.height); val (c1, c2) = MODE_BG.getValue(Mode.WORDBOOK); modeBackdrop(c1, c2, t)
      clayRect(b.inflate(s * 0.022f), s * 0.05f, Color(0xFFE8826B))
      for (i in 2 downTo 1) drawRoundRect(Color(0xFFEADFC9), b.topLeft + Offset(s * 0.008f * i, s * 0.008f * i), b.size, CornerRadius(s * 0.035f))
      fun paper(i: Int) { drawRoundRect(Color(0xFFFFFBF1), b.topLeft, b.size, CornerRadius(s * 0.035f)); drawRect(Brush.horizontalGradient(listOf(Color(0x22000000), Color.Transparent), b.left, b.left + s * 0.09f), b.topLeft, Size(s * 0.09f, b.height))
        val r = m.picture(); val p = pages.getOrNull(i); val since = mt - m.bounceAt; val k = 1f + if (i == m.page && since in 0f..0.8f) 0.07f * exp(-since * 5f) * sin(since * 20f) else 0f
        val talk = if (i == m.page && mt < m.talkUntil) 0.35f + 0.35f * abs(sin(mt * 11f)) else 0f
        if (p == null) { // the end: two friends wave goodbye
          for ((j, q) in listOf(Critter.CAT, Critter.DOG).withIndex()) { val c = Offset(b.center.x + (j - 0.5f) * b.width * 0.36f, b.center.y - s * 0.05f - abs(sin(t * 3f + j)) * s * 0.03f); drawCritter(q, c, s * 0.15f, Offset(0f, 0f), if ((t + j) % 3f < 0.14f) 1f else 0f, 0.4f) }
          drawHeart(Offset(b.center.x, b.center.y + s * 0.24f), s * 0.07f * (1f + 0.08f * sin(t * 4f)), Pal.coral) }
        else { if (talk > 0f) drawCircle(softRadial(listOf(Pal.sun.copy(alpha = 0.55f), Color.Transparent), r.center, r.width * 0.68f), r.width * 0.68f, r.center)
          scale(k, k, r.center) { if (p.friend != null) { drawCircle(p.friend.body.lighten(0.72f), r.width * 0.47f, r.center); drawCritter(p.friend, r.center + Offset(0f, r.width * 0.04f), r.width * 0.25f, Offset(sin(t) * 0.4f, 0f), if (t % 3.2f < 0.14f) 1f else 0f, talk) }
            else image(i)?.let { drawFramedPhoto(it, r.center, r.width * 0.92f, 0f) } ?: drawPlaceholderFace(r.center, r.width * 0.92f) } } }
      val e = m.turn.let { it * it * (3 - 2 * it) }; val on = m.page > m.from
      if (e >= 1f) paper(m.page) else { // a page turning about the spine on the left
        paper(if (on) m.page else m.from); val k = if (on) 1f - e else e
        if (k > 0.01f) scale(k, 1f, Offset(b.left, b.center.y)) { paper(if (on) m.from else m.page); drawRoundRect(Color.Black.copy(alpha = 0.14f * (1f - k)), b.topLeft, b.size, CornerRadius(s * 0.035f)) } }
      pageArrow(m.prev, false, if (m.page > 0) 1f else 0.45f); val hint = if (m.end) 0f else 0.04f * sin(t * 2.4f); scale(1f + hint, 1f + hint, m.next.center) { pageArrow(m.next, true, 1f) }
      for (i in 0..pages.size) drawCircle(if (i == m.page) Color(0xFFE8826B) else Color(0xFFD9CDB6), s * (if (i == m.page) 0.013f else 0.009f), Offset(b.center.x + (i - pages.size / 2f) * s * 0.045f, b.bottom - s * 0.035f))
      m.parts.draw(this)
    }
    // the word under (or beside) its picture
    val word = pages.getOrNull(shown)?.word.orEmpty(); if (still && size != IntSize.Zero && word.isNotBlank()) with(density) { val l = m.label(); val big = min(l.width / (word.length.coerceAtLeast(4) * 0.62f), l.height * 0.5f).coerceAtMost(min(l.width, m.book.height) * 0.24f)
      Box(Modifier.offset(l.left.toDp(), l.top.toDp()).size(l.width.toDp(), l.height.toDp()), contentAlignment = Alignment.Center) {
        BasicText(word, Modifier.testTag("book_word"), style = TextStyle(fontSize = (big / density.density / density.fontScale).sp, color = Color(0xFF3E3A5C), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis) } }
  }
}
