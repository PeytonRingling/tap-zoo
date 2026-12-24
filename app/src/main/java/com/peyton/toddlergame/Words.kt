package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.*
import kotlin.random.Random

/** My words (v14.8, WordsTest): photos of her own things (cup, ball, shoes) that say their word in a parent's voice. A tap says it. The
 *  round button at the bottom starts a little game: "Where's your… cup!" The right thing gets a cheer and the next question; another one
 *  just says its own word and the question comes again, softly. Left alone it asks at most [MAX_IDLE] more times, glowing, and stops.
 *  Only things with a recorded word are asked for. [say] plays word i and [lead] the parent's "Where's your…"; both return seconds,
 *  or null if there is nothing to play. */
internal class WordsModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default,
                          private val voiced: (Int) -> Boolean, private val lead: () -> Float?, private val say: (Int) -> Float?) {
  companion object {
    const val IDLE = 6f; const val MAX_IDLE = 2; const val GAP = 0.12f; const val AGAIN = 0.5f; const val NEXT = 1.1f; const val CHEER = 1.15f
    /** Without any "Where's your…" the word alone is the question. */
    const val BUTTON_DP = 92f
  }
  val board = FamilyBoard(sink, say)
  val t get() = board.t
  var target = -1; private set
  var foundAt: Float? = null; private set
  var glowAt = -10f; private set
  var asks = 0; private set
  private var idle = 0; private var askAt: Float? = null; private var wordAt: Float? = null; private var nextAt: Float? = null
  private var busyUntil = 0f; private var lastTouch = 0f; private var last = -1
  var button = Rect.Zero; private set
  val asking get() = target >= 0
  val canAsk get() = (0 until board.count).count(voiced) >= 2

  /** [corner], [least]: see [FamilyBoard.setup]; [foot] is the room kept at the bottom for the question button. */
  fun setup(n: Int, w: Float, h: Float, corner: Float, least: Float, foot: Float) {
    if (n != board.count) stop()
    val room = if (n >= 2) foot else 0f
    board.setup(n, w, (h - room).coerceAtLeast(1f), corner, least)
    button = if (canAsk) Rect(Offset(w / 2, h - foot * 0.52f), foot * 0.46f) else Rect.Zero
  }
  fun stop() { target = -1; foundAt = null; askAt = null; wordAt = null; nextAt = null; idle = 0 }

  fun ask() {
    val all = (0 until board.count).filter(voiced); if (all.size < 2) return
    target = (all - last).random(rnd); last = target; foundAt = null; idle = 0; nextAt = null; question()
  }
  private fun question() {
    askAt = null; asks++
    val s = lead()
    if (s != null && s > 0f) { wordAt = t + s + GAP; busyUntil = t + s + 2f } else word()
  }
  private fun word() { wordAt = null; busyUntil = t + (say(target) ?: 0f) }

  fun step(dt: Float) {
    board.step(dt)
    if (!asking) return
    if (target >= board.count) { stop(); return }
    wordAt?.let { if (t >= it) word() }
    askAt?.let { if (t >= it) question() }
    nextAt?.let { if (t >= it) ask() }
    if (foundAt == null && askAt == null && wordAt == null && t - max(busyUntil, lastTouch) > IDLE) {
      if (idle >= MAX_IDLE) stop() else { idle++; glowAt = t; question() }
    }
  }

  fun touch(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t
    if (button.width > 0f && (p - button.center).getDistance() <= button.width * 0.6f) {
      if (foundAt != null) return
      sink.haptic(false); if (asking) { idle = 0; question() } else ask()
      return
    }
    val i = board.hit(p); if (i < 0) return
    if (!asking) { board.tap(p); return }
    if (foundAt != null) return   // enjoying it; the next question comes by itself
    askAt = null; wordAt = null; idle = 0
    if (i == target) {
      foundAt = t; board.bounceAt[i] = t
      sink.play(Sfx.chime, 0.4f); sink.haptic(true); sink.clip(AnimalSounds.YAY)
      if (sink === GameSound) Finds.award?.invoke("words")
      nextAt = t + CHEER + NEXT
    } else {
      board.tap(p); val s = if (voiced(i)) max(0f, (board.talkUntil[i] ?: t) - t) else 0.5f
      busyUntil = t + s; askAt = t + s + AGAIN; glowAt = t + s
    }
  }
}

/** Two languages (v14.9, WordVoicesTest): a picture with two recorded words says them in turn, each picture for itself; one with a single
 *  word always says that one. [has] = picture i has a word in language 0 or 1. */
internal class WordVoices(private val has: (Int, Int) -> Boolean) {
  private val turn = HashMap<Int, Int>()
  /** The language it speaks next, or null when nothing is recorded. */
  fun next(i: Int): Int? = (turn[i] ?: 0).let { l -> listOf(l, 1 - l).firstOrNull { has(i, it) } }
  fun take(i: Int): Int? = next(i)?.also { turn[i] = 1 - it }
}

/** A thing from home for the picture on the tile: [kind] 0 cup, 1 ball, 2 shoe. */
internal fun DrawScope.drawThing(kind: Int, c: Offset, s: Float) = when (kind) {
  0 -> { drawArc(Pal.sky.darken(0.15f), -80f, 160f, false, c + Offset(s * 0.02f, -s * 0.13f), androidx.compose.ui.geometry.Size(s * 0.34f, s * 0.3f), style = androidx.compose.ui.graphics.drawscope.Stroke(s * 0.07f))
    clayRect(Rect(c.x - s * 0.26f, c.y - s * 0.26f, c.x + s * 0.2f, c.y + s * 0.28f), s * 0.1f, Pal.sky, 0.3f)
    drawStar(c + Offset(-s * 0.03f, s * 0.02f), s * 0.1f, Color.White) }
  1 -> { clayCircle(c, s * 0.29f, Pal.coral, false); drawArc(Color.White, 200f, 140f, false, c - Offset(s * 0.22f, s * 0.06f), androidx.compose.ui.geometry.Size(s * 0.44f, s * 0.3f), style = androidx.compose.ui.graphics.drawscope.Stroke(s * 0.07f)) }
  else -> { clayRect(Rect(c.x - s * 0.3f, c.y + s * 0.14f, c.x + s * 0.32f, c.y + s * 0.26f), s * 0.05f, Color.White, 0.3f)
    drawPath(tmpPath().apply { moveTo(c.x - s * 0.28f, c.y - s * 0.22f); lineTo(c.x + s * 0.02f, c.y - s * 0.22f); quadraticTo(c.x + s * 0.06f, c.y - s * 0.02f, c.x + s * 0.3f, c.y + s * 0.04f); lineTo(c.x + s * 0.3f, c.y + s * 0.16f); lineTo(c.x - s * 0.28f, c.y + s * 0.16f); close() }, Pal.grape)
    for (i in 0..1) drawLine(Color.White, c + Offset(s * (0.0f + 0.07f * i), -s * (0.12f - 0.08f * i)), c + Offset(-s * (0.12f - 0.07f * i), -s * (0.06f - 0.08f * i)), s * 0.035f, androidx.compose.ui.graphics.StrokeCap.Round) }
}

@Composable
fun WordsScreen() {
  val ctx = LocalContext.current; val store = remember { FamilyStore(WordPhotos.root(ctx)) }
  val faces = WordPhotos.faces(); val now = rememberUpdatedState(faces)
  // asked for every frame by the button: remember which things have a word
  val shelves = listOf(store, store.second)
  val known = remember(faces) { faces.map { f -> shelves.mapIndexed { l, s -> (l == 0 || PlayOptions.twoWords) && s.hasVoice(f.first) } } }; val has = rememberUpdatedState(known)
  val m = remember {
    val voices = WordVoices { i, l -> has.value.getOrNull(i)?.get(l) == true }
    lateinit var words: WordsModel
    words = WordsModel(voiced = { voices.next(it) != null },
      // the question comes in the language of the word that follows it
      lead = { (if (voices.next(words.target) == 1) Message.WHERE2 else Message.WHERE).play(ctx) },
      say = { i -> now.value.getOrNull(i)?.let { f -> voices.take(i)?.let { l -> VoicePlayer.play(shelves[l].voiceFor(f.first)) } } })
    words
  }
  DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }
  WordsScreenFor(m, faces)
}

@Composable
internal fun WordsScreenFor(m: WordsModel, faces: List<Pair<File, ImageBitmap?>>) {
  var size by remember { mutableStateOf(IntSize.Zero) }; val d = LocalDensity.current.density
  val fx = remember { Particles(160) }; var cheered by remember { mutableStateOf<Float?>(null) }
  val time = rememberTicker { dt, _ -> m.step(dt); fx.step(dt)
    val f = m.foundAt
    if (f != cheered) { cheered = f; if (f != null) m.board.rects.getOrNull(m.target)?.let { r -> fx.burst(r.center.x, r.center.y, 26, Pal.vivid, kind = 1, speed = r.width * 1.8f, size = r.width * 0.06f, up = r.width * 0.6f, decay = 0.7f) } } }
  m.setup(faces.size, size.width.toFloat(), size.height.toFloat(), Layout.HOME_DP * d, 90f * d, WordsModel.BUTTON_DP * 1.12f * d)
  Box(Modifier.fillMaxSize()) {
    Canvas(Modifier.fillMaxSize().onSizeChanged { size = it }.multiTouch(Unit, onDown = { _, p -> m.touch(p) })) {
      val t = time.value; val mm = this.size.minDimension
      modeBackdrop(Color(0xFFFFF6DF), Color(0xFFDDF3FF), t)
      if (faces.isEmpty()) { for (i in 0..2) drawThing(i, Offset(this.size.width * (0.28f + 0.22f * i), this.size.height * 0.3f + sin(t * 2f + i) * mm * 0.01f), mm * 0.26f); return@Canvas }
      m.board.rects.forEachIndexed { i, r ->
        val img = faces.getOrNull(i)?.second
        val b = m.board.bounceAt[i]?.let { m.t - it }?.takeIf { it in 0f..FamilyBoard.BOUNCE_SECS }?.let { 1f + 0.1f * sin(it / FamilyBoard.BOUNCE_SECS * PI.toFloat()) } ?: 1f
        val g = m.t - m.glowAt
        if (m.asking && m.foundAt == null && i == m.target && g in 0f..2.4f) { val a = sin(g / 2.4f * PI.toFloat()); drawCircle(softRadial(listOf(Pal.sun.copy(alpha = 0.9f * a), Color.Transparent), r.center, r.width * 0.72f), r.width * 0.72f, r.center) }
        if (m.board.speaking == i || (m.foundAt != null && i == m.target)) drawCircle(softRadial(listOf(Pal.sun.copy(alpha = 0.7f), Color.Transparent), r.center, r.width * 0.7f), r.width * 0.7f, r.center)
        scale(b, b, r.center) { if (img != null) drawFramedPhoto(img, r.center, r.width * 0.92f, ((i % 3) - 1) * 2f) else drawPlaceholderFace(r.center, r.width * 0.92f) }
      }
      val q = m.button
      if (q.width > 0f) { // a speech bubble with a wondering owl: no words to read
        val k = if (m.asking) 1f + 0.05f * sin(t * 6f) else 1f + 0.02f * sin(t * 2f)
        clayCircle(q.center, q.width / 2 * k, if (m.asking) Pal.sun else Color.White)
        drawCritter(Critter.OWL, q.center + Offset(0f, q.width * 0.03f), q.width * 0.24f * k, Offset(sin(t) * 0.8f, 0f), if ((t % 3.1f) < 0.14f) 1f else 0f, if (m.asking) 0.5f else 0f)
      }
      fx.draw(this)
    }
    faces.forEachIndexed { i, (f, _) -> val r = m.board.rects.getOrNull(i); val name = faceName(f); if (r != null && name.isNotBlank()) FaceCaption(r, name) }
    if (faces.isEmpty()) BasicText("Photograph a cup, a ball or shoes and record the word in Parent settings (the gear on the menu).",
      style = TextStyle(fontSize = 22.sp, color = Color(0xFF5A4A6A), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
      modifier = Modifier.align(Alignment.Center).padding(top = 140.dp).widthIn(max = 420.dp).padding(24.dp).testTag("words_empty"))
  }
}
