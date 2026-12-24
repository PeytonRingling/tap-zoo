package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.*
import kotlin.random.Random

/** "Where's the cow?" (v13.9, WhereTest): Jessica asks for one of the animals on screen. The right one gets a gentle "Yay, you found
 *  it!", sparkles and its own sound + name, then a new round. A different animal just says its sound + name and the question comes
 *  again, softly. No score, no fail state, no timer pressure: a quiet stretch only brings a soft re-ask with a glow on the answer
 *  (at most [MAX_IDLE_ASKS] in a row). Tapping the speech bubble asks again. 3 animals for the first rounds, then 4.
 *  Sound only through [SoundSink]: the prompt is a named clip; a build without it says the animal's clip instead. */
internal class WhereModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  companion object {
    const val EASY_ROUNDS = 3; const val EASY = 3; const val HARD = 4
    const val FIRST_ASK = 0.7f; const val NEXT_ASK = 0.5f
    /** Longest prompt (0.95 s) and the cheer (1.09 s), rounded up. */
    const val PROMPT_SECS = 1.0f; const val YAY_SECS = 1.15f
    const val IDLE_SECS = 7f; const val MAX_IDLE_ASKS = 3
    const val SOFT = 0.7f; const val CHIME_GAIN = 0.35f
    const val REASK_GAP = 0.35f; const val NEXT_ROUND_GAP = 0.7f
  }
  var t = 0f; private set
  var round = 0; private set
  var target = Critter.COW; private set
  var choices: List<Critter> = emptyList(); private set
  var rects: List<Rect> = emptyList(); private set
  var bubble = Rect.Zero; private set
  var w = 0f; private set; var h = 0f; private set
  /** When this round's animals arrived (they pop in). */
  var roundAt = 0f; private set
  /** Time of the right tap this round, or null while still looking. */
  var foundAt: Float? = null; private set
  var hintAt: Float? = null; private set
  var lastAskAt = -100f; private set
  var asks = 0; private set
  var idleAsks = 0; private set
  /** When each animal's mouth moves (its clip playing). */
  val talkFrom = FloatArray(6); val talkUntil = FloatArray(6); val wiggleAt = FloatArray(6) { -100f }
  private var askAt: Float? = null; private var askSoft = false
  private var nextRoundAt: Float? = null
  private var lastTouch = 0f; private var voiceUntil = 0f
  private val bag = ArrayList<Critter>(); private var last: Critter? = null

  /** Picks the next asked-for animal: every animal once before any repeats, never the same one twice in a row. */
  internal fun nextTarget(): Critter {
    if (bag.isEmpty()) { bag += Critter.entries.shuffled(rnd); if (bag.size > 1 && bag[0] == last) bag.add(bag.removeAt(0)) }
    return bag.removeAt(0).also { last = it }
  }

  private val guide = Guide()
  fun count() = if (PlayOptions.adaptive) Ages.most(2 + guide.level) else Ages.steps(round, EASY, EASY_ROUNDS) + Ages.extra(round)

  fun resize(width: Float, height: Float) {
    if (!(width > 0f && height > 0f) || (width == w && height == h)) return
    w = width; h = height
    if (choices.isEmpty()) newRound(FIRST_ASK) else layout()
  }

  private fun layout() {
    val m = min(w, h); val top = m * 0.2f; val gap = m * 0.05f
    bubble = Rect(w / 2 - m * 0.13f, m * 0.03f, w / 2 + m * 0.13f, m * 0.17f)
    rects = Layout.grid(choices.size, w, h - top, gap, square = true).map { it.translate(0f, top) }
  }

  private fun newRound(delay: Float) {
    target = nextTarget()
    val others = (Critter.entries - target).shuffled(rnd).take(count() - 1)
    choices = (others + target).shuffled(rnd)
    roundAt = t; foundAt = null; hintAt = null; idleAsks = 0; nextRoundAt = null
    talkFrom.fill(0f); talkUntil.fill(0f); wiggleAt.fill(-100f)
    layout(); ask(delay, soft = false)
  }

  private fun ask(delay: Float, soft: Boolean) { askAt = t + delay; askSoft = soft }

  private fun sayPrompt() {
    askAt = null; lastAskAt = t; asks++
    val g = if (askSoft) SOFT else 1f
    if (!sink.clip(AnimalSounds.PROMPTS.getValue(target), g)) { sink.animal(target, g); voiceUntil = t + AnimalSounds.talkSecs(target) }
    else voiceUntil = t + PROMPT_SECS
  }

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt
    if (choices.isEmpty()) return
    nextRoundAt?.let { if (t >= it) { round++; newRound(NEXT_ASK) } }
    askAt?.let { if (t >= it) sayPrompt() }
    if (foundAt == null && askAt == null && idleAsks < MAX_IDLE_ASKS && t - max(lastAskAt, lastTouch) > IDLE_SECS && t >= voiceUntil) {
      idleAsks++; hintAt = t; askSoft = true; sayPrompt()
    }
  }

  /** Index of the animal under [p] (anywhere in its big card), or -1. */
  fun hit(p: Offset): Int = rects.indexOfFirst { it.contains(p) }

  fun touch(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || choices.isEmpty()) return
    lastTouch = t
    if (foundAt != null) return                       // celebrating: enjoy it, the next round comes by itself
    if (bubble.contains(p)) { if (t >= voiceUntil && askAt == null) { idleAsks = 0; ask(0f, soft = false); sayPrompt() }; return }
    val i = hit(p); if (i < 0) return
    idleAsks = 0
    val k = choices[i]
    if (k == target) {
      if (sink === GameSound) Finds.award?.invoke("where")
      guide.hit(true)
      foundAt = t; askAt = null; hintAt = null
      sink.play(Sfx.chime, CHIME_GAIN); sink.haptic(false)
      val cheer = sink.clip(AnimalSounds.YAY)
      val delay = if (cheer) YAY_SECS else 0.25f
      sink.animal(k, 1f, (delay * 1000).toLong())
      talkFrom[i] = t + delay; talkUntil[i] = t + delay + AnimalSounds.talkSecs(k)
      voiceUntil = talkUntil[i]
      nextRoundAt = talkUntil[i] + NEXT_ROUND_GAP
    } else {
      guide.hit(false)
      wiggleAt[i] = t
      if (t < talkUntil[i]) return                    // already saying its name: one voice, no pile-up
      sink.animal(k)
      talkFrom[i] = t; talkUntil[i] = t + AnimalSounds.talkSecs(k); voiceUntil = talkUntil[i]
      ask(AnimalSounds.talkSecs(k) + REASK_GAP, soft = true)
    }
  }
}

@Composable
fun WhereScreen() = WhereScreenFor(remember { WhereModel() })

@Composable
internal fun WhereScreenFor(m: WhereModel) {
  val fx = remember { Particles(160) }
  var sparkled by remember { mutableStateOf<Float?>(null) }
  val time = rememberTicker { dt, _ ->
    m.step(dt); fx.step(dt)
    val f = m.foundAt
    if (f != null && sparkled != f) { sparkled = f; m.rects.getOrNull(m.choices.indexOf(m.target))?.let { r ->
      fx.burst(r.center.x, r.center.y, 24, Pal.vivid, kind = 1, speed = r.width * 1.6f, size = r.width * 0.05f, up = r.width * 0.5f, decay = 0.7f) } }
  }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat()) }.multiTouch(Unit, onDown = { _, p -> m.touch(p) })) {
    val t = time.value; val mm = min(size.width, size.height)
    modeBackdrop(Color(0xFFE6F6FF), Color(0xFFD9F2C4), t)
    drawCircle(Color.White.copy(alpha = 0.5f), mm * 0.12f, Offset(size.width * 0.12f, mm * 0.12f))
    // speech bubble: tap to hear the question again; its dots bounce while she is asking
    val b = m.bubble
    if (b.width > 0f) {
      clayRect(b, b.height * 0.45f, Color.White, 0.6f)
      drawPath(tmpPath().apply { moveTo(b.center.x - b.height * 0.15f, b.bottom - 1f); lineTo(b.center.x, b.bottom + b.height * 0.28f); lineTo(b.center.x + b.height * 0.15f, b.bottom - 1f); close() }, Color.White)
      val asking = t - m.lastAskAt < WhereModel.PROMPT_SECS
      for (i in 0 until 3) drawCircle(Pal.grape.copy(alpha = 0.75f), b.height * 0.1f, Offset(b.center.x + (i - 1) * b.height * 0.32f, b.center.y - (if (asking) abs(sin(t * 9f + i)) * b.height * 0.12f else 0f)))
    }
    val found = m.foundAt
    m.choices.forEachIndexed { i, k ->
      val r = m.rects.getOrNull(i) ?: return@forEachIndexed
      val age = t - m.roundAt; val pop = (1f - exp(-age * 7f) * cos(age * 11f)).coerceIn(0f, 1.15f)
      val isT = k == m.target
      val wig = (t - m.wiggleAt[i]).let { if (it in 0f..0.5f) sin(it * 40f) * 8f * (1f - it / 0.5f) else 0f }
      val joy = if (found != null && isT) (t - found).let { 1f + 0.12f * abs(sin(it * 6f)) * exp(-it * 0.8f) } else 1f
      val fade = if (found != null && !isT) (1f - (t - found) * 1.5f).coerceIn(0.35f, 1f) else 1f
      scale(pop * joy, pop * joy, r.center) { rotate(wig, r.center) {
        m.hintAt?.let { h -> if (isT && found == null) { val g = 0.5f + 0.5f * sin((t - h) * 4f)
          drawRoundRect(Pal.sun.copy(alpha = 0.35f + 0.3f * g), r.topLeft - Offset(mm * 0.02f, mm * 0.02f), Size(r.width + mm * 0.04f, r.height + mm * 0.04f), CornerRadius(r.width * 0.2f), style = Stroke(mm * 0.022f)) } }
        clayRect(r, r.width * 0.18f, Pal.vivid[(k.ordinal * 3) % Pal.vivid.size].lighten(0.55f).copy(alpha = fade))
        val talking = t >= m.talkFrom[i] && t < m.talkUntil[i]
        val mouth = if (talking) 0.5f + 0.5f * abs(sin(t * 12f)) else if (found != null && isT) 0.6f else 0f
        val blink = if (((t + i * 1.3f) % 3.4f) < 0.14f) 1f else 0f
        drawCritter(k, r.center + Offset(0f, r.height * 0.04f), r.width * 0.3f, Offset(0f, 0.2f), blink, mouth)
        if (fade < 1f) drawRoundRect(Color.White.copy(alpha = (1f - fade) * 0.6f), r.topLeft, r.size, CornerRadius(r.width * 0.18f))
      } }
    }
    fx.draw(this)
  }
}
