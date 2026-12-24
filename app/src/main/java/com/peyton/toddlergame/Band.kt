package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.*

internal enum class Player(val friend: Critter, val color: Color) { DRUM(Critter.DOG, Color(0xFFFF6B6B)), SHAKER(Critter.MONKEY, Color(0xFFFFB03A)), MARIMBA(Critter.FROG, Color(0xFF4CC38A)), BELLS(Critter.CHICK, Color(0xFF9B7BF0)) }

/** Family band (v16, BandTest): tap a player and they join in, tap again and they rest. Whatever is tapped waits for its place in the bar, so
 *  it always sounds like music. Each time a player joins they bring another little pattern. Family photos with a recorded voice sing in the
 *  band too ([voices] of them, [sing] plays one and returns its seconds); they take turns, a bar each, because the phone has one voice at
 *  a time. Without any, the cow sings. After [REST] seconds without a touch everyone nods off. */
internal class BandModel(val voices: Int = 0, private val sink: SoundSink = GameSound, private val sing: (Int) -> Float? = { null }) {
  companion object {
    const val STEPS = 8; const val BEAT = 0.3f; const val MOST = 2; const val REST = 90f; const val HIT = 0.22f
    /** What each player plays in a bar: a list of patterns, each step a note or -1. */
    val PATTERNS: Map<Player, List<IntArray>> = mapOf(
      Player.DRUM to listOf(intArrayOf(0, -1, 1, -1, 0, -1, 1, -1), intArrayOf(0, -1, 1, 0, -1, 0, 1, -1), intArrayOf(0, 0, 1, -1, 0, 0, 1, 1)),
      Player.SHAKER to listOf(intArrayOf(-1, 0, -1, 0, -1, 0, -1, 0), intArrayOf(0, 0, -1, 0, 0, 0, -1, 0)),
      Player.MARIMBA to listOf(intArrayOf(0, -1, 2, -1, 3, -1, 2, -1), intArrayOf(3, 2, -1, 0, 2, -1, 3, -1), intArrayOf(0, 0, 3, 3, 4, 4, 3, -1)),
      Player.BELLS to listOf(intArrayOf(7, -1, -1, -1, 5, -1, -1, 6), intArrayOf(5, -1, 6, -1, 7, -1, 8, -1), intArrayOf(-1, 5, -1, 7, -1, 8, -1, 7)))
  }
  val singers = min(voices, MOST).coerceAtLeast(1); val size = Player.entries.size + singers
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  var rects: List<Rect> = emptyList(); private set
  val on = BooleanArray(size); private val pattern = IntArray(size) { -1 }
  val hitAt = FloatArray(size) { -10f }; val tapAt = FloatArray(size) { -10f }; val singUntil = FloatArray(size) { -10f }
  /** The step that sounded last, counted from the first one since the band began. */
  var step = -1; private set; private var due = 0f; private var turn = 0; private var lastTouch = 0f; private var corner = 0f
  val playing get() = on.any { it }; val all get() = on.all { it }
  val parts = Particles(160)

  fun resize(width: Float, height: Float, home: Float = 0f) {
    if (!(width >= 2f && height >= 2f) || (width == w && height == h && home == corner)) return
    w = width; h = height; corner = home; val g = min(w, h) * 0.04f
    rects = Layout.clearOfHome(w, h, corner) { a, b -> Layout.grid(size, a, b, g, square = false, tidy = true) }
  }
  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt); if (!playing) { step = -1; due = 0f; return }
    if (t - lastTouch > REST) { on.fill(false); sink.play(Sfx.bells[2], 0.2f); return }
    due -= dt; if (due > 0f) return
    due += BEAT; step++; sound(step)
  }
  private fun sound(n: Int) {
    val s = n % STEPS; val bar = n / STEPS
    for (p in Player.entries) { val i = p.ordinal; if (!on[i]) continue
      val all = PATTERNS.getValue(p); val note = all[pattern[i].coerceAtLeast(0) % all.size][s]; if (note < 0) continue
      hitAt[i] = t
      when (p) { Player.DRUM -> sink.play(if (note == 0) Sfx.kick else Sfx.snare, if (note == 0) 0.5f else 0.25f); Player.SHAKER -> sink.play(Sfx.swish, 1f); Player.MARIMBA -> sink.play(Sfx.xylo[note], 0.36f); Player.BELLS -> sink.play(Sfx.bells[note], 0.24f) }
      rects.getOrNull(i)?.let { r -> parts.burst(r.center.x, r.top + r.height * 0.2f, 1, listOf(p.color), kind = 3, speed = r.width * 0.5f, size = r.width * 0.07f, up = r.width * 0.9f, decay = 0.9f) }
    }
    if (s != 0) return
    val now = (Player.entries.size until size).filter { on[it] }; if (now.isEmpty()) return
    if (t < singUntil.maxOrNull()!!) return   // a long voice may run on into the next bar
    val i = now[turn++ % now.size]
    val secs = if (voices > 0) sing(i - Player.entries.size) ?: 0f else { if (bar % 2 == 0) { sink.animal(Critter.COW, 0.7f); AnimalSounds.talkSecs(Critter.COW) } else 0f }
    if (secs > 0f) { singUntil[i] = t + secs; hitAt[i] = t }
  }
  fun tap(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    val i = rects.indices.minByOrNull { val r = rects[it]; hypot(max(0f, abs(p.x - r.center.x) - r.width / 2), max(0f, abs(p.y - r.center.y) - r.height / 2)) }?.takeIf { rects[it].inflate(min(w, h) * 0.04f).contains(p) } ?: return
    lastTouch = t; tapAt[i] = t; sink.haptic()
    if (on[i]) { on[i] = false; sink.play(Sfx.boings[0], 0.22f); return }
    if (!playing) { step = -1; due = 0.05f }
    on[i] = true; pattern[i]++; sink.play(Sfx.plip, 0.35f)
    if (all && sink === GameSound) Finds.award?.invoke("band")
  }
}

/** What a player plays, in front of them; [hit] 1..0 after each note. */
private fun DrawScope.drawInstrument(p: Player, c: Offset, s: Float, hit: Float) = when (p) {
  Player.DRUM -> { clayRect(Rect(c.x - s * 0.3f, c.y - s * 0.1f, c.x + s * 0.3f, c.y + s * 0.22f), s * 0.07f, p.color, 0.4f); drawOval(Color(0xFFFFF1D6), Offset(c.x - s * 0.3f, c.y - s * (0.18f - 0.02f * hit)), Size(s * 0.6f, s * 0.17f)); for (i in 0..3) drawLine(Color.White, Offset(c.x + (i - 1.8f) * s * 0.15f, c.y), Offset(c.x + (i - 1.2f) * s * 0.15f, c.y + s * 0.18f), s * 0.02f)
    for (d in listOf(-1f, 1f)) { val e = Offset(c.x + d * s * 0.1f, c.y - s * (0.13f + 0.2f * (1 - hit))); drawLine(Color(0xFFB07A4A), c + Offset(d * s * 0.34f, -s * 0.3f), e, s * 0.035f, StrokeCap.Round); drawCircle(Color.White, s * 0.04f, e) } }
  Player.SHAKER -> for (d in listOf(-1f, 1f)) { val q = c + Offset(d * s * 0.24f, -s * 0.02f + d * hit * s * 0.08f); rotate(d * (24f - hit * 20f), q) { drawLine(Color(0xFFB07A4A), q, q + Offset(0f, s * 0.25f), s * 0.05f, StrokeCap.Round); clayCircle(q, s * 0.12f, p.color, false); drawArc(Color.White, 20f, 140f, false, q - Offset(s * 0.1f, s * 0.07f), Size(s * 0.2f, s * 0.12f), style = Stroke(s * 0.025f)) } }
  Player.MARIMBA -> for (i in 0 until 5) { val x = c.x + (i - 2) * s * 0.145f; val q = s * (0.2f - i * 0.018f); clayRect(Rect(x - s * 0.058f, c.y - q, x + s * 0.058f, c.y + q), s * 0.035f, RAINBOW[i * 2 % 8].lighten(if (i % 2 == 0) 0.3f * hit else 0f), 0.3f) }
  Player.BELLS -> for (i in -1..1) { val q = c + Offset(i * s * 0.22f, 0f); rotate(sin(hit * 9f) * 16f * hit * (if (i == 0) -1f else 1f), q - Offset(0f, s * 0.14f)) { drawCircle(Pal.sun.darken(0.1f), s * 0.035f, q + Offset(0f, s * 0.15f)); drawPath(tmpPath().apply { moveTo(q.x - s * 0.1f, q.y + s * 0.13f); quadraticTo(q.x - s * 0.07f, q.y - s * 0.15f, q.x, q.y - s * 0.15f); quadraticTo(q.x + s * 0.07f, q.y - s * 0.15f, q.x + s * 0.1f, q.y + s * 0.13f); close() }, Pal.sun) } }
}
private fun DrawScope.drawMic(c: Offset, s: Float) { drawLine(Color(0xFF59607A), c, c + Offset(0f, s * 0.26f), s * 0.035f, StrokeCap.Round); clayCircle(c, s * 0.075f, Color(0xFF8A92B0), false); drawLine(Color.White.copy(alpha = 0.6f), c - Offset(s * 0.06f, 0f), c + Offset(s * 0.06f, 0f), s * 0.012f) }

@Composable fun BandScreen() {
  val ctx = LocalContext.current; val store = remember { FamilyStore(ctx.filesDir) }
  val people = remember { Photos.images.filter { store.hasVoice(it.first) }.shuffled().take(BandModel.MOST) }
  val m = remember { BandModel(people.size) { i -> people.getOrNull(i)?.let { VoicePlayer.play(store.voiceFor(it.first), 0.9f) } } }
  DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }
  BandScreenFor(m) { people.getOrNull(it)?.second }
}

@Composable internal fun BandScreenFor(m: BandModel, face: (Int) -> ImageBitmap?) {
  val time = rememberTicker { dt, _ -> m.step(dt) }; val home = Layout.HOME_DP * LocalDensity.current.density
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat(), home) }.multiTouch(Unit, onDown = { _, p -> m.tap(p) })) {
    m.resize(size.width, size.height, home)
    val t = time.value; val mt = m.t; val mm = size.minDimension; val (c1, c2) = MODE_BG.getValue(Mode.BAND); modeBackdrop(c1, c2, t, night = true)
    if (m.playing) for (i in 0..2) { val a = sin(t * 0.7f + i * 2.1f) * 0.4f; val from = Offset(size.width * (0.2f + 0.3f * i), 0f); drawPath(tmpPath().apply { moveTo(from.x, from.y); lineTo(from.x + (a - 0.13f) * size.height, size.height); lineTo(from.x + (a + 0.13f) * size.height, size.height); close() }, Pal.vivid[i * 3].copy(alpha = 0.10f)) }   // slow stage lights
    m.rects.forEachIndexed { i, r -> val on = m.on[i]; val part = Player.entries.getOrNull(i); val col = part?.color ?: Pal.sky; val tap = mt - m.tapAt[i]; val hit = (1f - (mt - m.hitAt[i]) / BandModel.HIT).coerceIn(0f, 1f)
      val s = min(r.width, r.height); val sq = if (tap in 0f..0.6f) 0.08f * exp(-tap * 6f) * sin(tap * 26f) else 0f
      scale(1f + sq, 1f - sq, r.center) {
        clayRect(r, mm * 0.045f, if (on) col.lighten(0.45f) else Color(0xFF6B6498), 0.6f)
        if (on) drawCircle(softRadial(listOf(Color.White.copy(alpha = 0.75f), Color.Transparent), r.center, s * 0.6f), s * 0.6f, r.center)
        val c = r.center + Offset(0f, -s * 0.09f - if (on) s * 0.05f * hit else 0f); val sing = mt < m.singUntil[i]; val talk = if (sing) 0.35f + 0.4f * abs(sin(mt * 10f)) else 0f
        val asleep = if (on) (if ((mt + i) % 3.4f < 0.14f) 1f else 0f) else 1f; val sway = if (on) sin(mt * PI.toFloat() / BandModel.BEAT / 2f + i) * 4f else 0f
        rotate(sway, c + Offset(0f, s * 0.3f)) {
          if (part != null) drawCritter(part.friend, c, s * 0.215f, Offset(0f, 0.2f), asleep, if (hit > 0.3f) 0.3f else 0f)
          else { val img = face(i - Player.entries.size); if (img != null) { drawCircle(Color.White, s * 0.27f, c); drawRoundPhoto(img, c, s * 0.25f) } else drawCritter(Critter.COW, c, s * 0.215f, Offset(0f, 0.2f), asleep, talk) }
        }
        val at = r.center + Offset(0f, s * 0.27f); if (part != null) drawInstrument(part, at, s * 0.72f, hit) else drawMic(at - Offset(0f, s * 0.06f), s * 0.85f)
        if (sing) for (d in listOf(-1f, 1f)) drawNote(c + Offset(d * s * 0.36f, -s * (0.1f + 0.1f * ((mt * 1.2f + d) % 1f))), s * 0.055f, col.darken(0.1f))
      }
      if (!on && !m.playing) { val k = (sin(t * 2f + i) + 1f) / 2f; drawRoundRect(Color.White.copy(alpha = 0.25f * k), r.topLeft, r.size, CornerRadius(mm * 0.045f), style = Stroke(mm * 0.008f)) }
    }
    m.parts.draw(this)
  }
}
