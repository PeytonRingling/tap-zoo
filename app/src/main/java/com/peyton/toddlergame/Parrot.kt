package com.peyton.toddlergame

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.*
import kotlin.random.Random

/** Finds one thing she said in what the microphone hears (ParrotTest). Pure: give it samples (-1..1) in blocks; when somebody spoke and
 *  has gone quiet again (or [MAX] seconds are full) it returns those samples once. It gets used to a steady noise around it. */
internal class Echo(private val rate: Int = Sfx.RATE) {
  companion object { const val MAX = 4f; const val QUIET = 0.55f; const val SHORTEST = 0.16f; const val BEFORE = 0.15f; const val LEAST = 0.018f; const val OVER = 3f }
  private val buf = FloatArray((rate * MAX).toInt()); private var n = 0; private var on = false; private var loud = 0; private var quiet = 0
  private var floor = 0.006f
  /** How loud it is right now, 0..1. */
  @Volatile var level = 0f; private set
  val hearing get() = on
  fun reset() { n = 0; on = false; loud = 0; quiet = 0; level = 0f }
  fun feed(block: FloatArray, size: Int = block.size): FloatArray? {
    if (size <= 0) return null
    var e = 0f; for (i in 0 until size) e += block[i] * block[i]
    val rms = sqrt(e / size); val limit = max(LEAST, floor * OVER); val isLoud = rms > limit
    level = (rms * 6f).coerceIn(0f, 1f)
    if (!on && !isLoud) floor += (rms - floor) * 0.05f
    if (!on) { // keep the moment before, so the first sound of the word isn't cut
      val keep = (rate * BEFORE).toInt(); if (n + size > keep) { val drop = min(n, n + size - keep); System.arraycopy(buf, drop, buf, 0, n - drop); n -= drop }
      val m = min(size, buf.size - n); System.arraycopy(block, 0, buf, n, m); n += m
      if (isLoud) { on = true; loud = size; quiet = 0 }
      return null
    }
    val m = min(size, buf.size - n); System.arraycopy(block, 0, buf, n, m); n += m
    if (isLoud) { loud += size; quiet = 0 } else quiet += size
    val full = n >= buf.size
    if (quiet < rate * QUIET && !full) return null
    val said = if (loud >= rate * SHORTEST) buf.copyOf(max(1, n - max(0, quiet - (rate * 0.12f).toInt()))) else null
    if (full && said != null && quiet == 0) floor = min(0.06f, max(floor, rms / OVER * 1.4f))   // something that never stops is noise, not her
    reset(); return said
  }
}

/** The parrot's voice: higher, quicker and a bit wobbly, never louder than the other sounds. */
internal fun funny(said: FloatArray, pitch: Float = 1.42f): FloatArray {
  if (said.isEmpty()) return said
  val out = FloatArray((said.size / pitch).toInt().coerceAtLeast(1)); var peak = 0.001f
  for (i in out.indices) { val x = i * pitch + 34f * sin(i * 2f * PI.toFloat() * 7f / Sfx.RATE); val a = x.toInt().coerceIn(0, said.size - 1); val b = min(said.size - 1, a + 1); val f = (x - a).coerceIn(0f, 1f); out[i] = said[a] * (1 - f) + said[b] * f; peak = max(peak, abs(out[i])) }
  val k = min(12f, 0.75f / peak); val fade = min(out.size / 2, Sfx.RATE / 100)
  for (i in out.indices) out[i] *= k * min(1f, min(i, out.size - 1 - i) / max(1f, fade.toFloat()))
  return out
}

internal enum class ParrotToy(val color: Color) { BELL(Pal.sun), DRUM(Pal.coral), DUCK(Pal.sky), COW(Pal.mint)
  ; val sound: FloatArray get() = when (this) { BELL -> Sfx.bells[6]; DRUM -> Sfx.tom; DUCK -> Sfx.animal.getValue(Critter.DUCK); COW -> Sfx.animal.getValue(Critter.COW) } }

/** Copycat parrot (v15, ParrotTest): it repeats what she says in a funny voice, if a parent switched its ears on ([PlayOptions.parrot]), and
 *  always what she plays on its four toys. What the microphone hears stays in memory for the moment it takes to say it back; it is never
 *  written anywhere. While the parrot (or a toy) makes a sound its ears are shut, so it never copies itself. */
internal class ParrotModel(private val sink: SoundSink = GameSound) {
  companion object { const val WAIT = 1f; const val MOST = 5; const val GAP = 0.12f; const val DEAF = 0.35f }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  /** The middle of the bird and its size. */
  var bird = Offset.Zero; private set; var r = 1f; private set
  var toys: List<Rect> = emptyList(); private set
  val struck = FloatArray(4) { -10f }
  var talkFrom = -10f; private set; var talkUntil = -10f; private set
  var flapAt = -10f; private set
  private val played = ArrayList<ParrotToy>(); private var playedAt = -10f; private var deafUntil = 0f
  private val queue = ArrayDeque<Pair<Float, FloatArray>>()
  val parts = Particles(140)
  val talking get() = t < talkUntil && t >= talkFrom
  /** True while it must not listen. */
  val deaf get() = t < deafUntil || queue.isNotEmpty() || played.isNotEmpty()

  fun resize(width: Float, height: Float) {
    if (!(width >= 2f && height >= 2f)) return
    w = width; h = height
    val gap = min(w, h) * 0.04f
    if (w > h) { val s = min(h * 0.36f, w * 0.18f); bird = Offset(w * 0.34f, h * 0.5f); r = min(h * 0.3f, w * 0.19f); val x = w * 0.6f + (w * 0.4f - s * 2 - gap) / 2 - gap; toys = List(4) { val l = x + it % 2 * (s + gap); val u = h / 2 - s - gap / 2 + it / 2 * (s + gap); Rect(l, u, l + s, u + s) } }
    else { val s = min(w * 0.38f, h * 0.18f); bird = Offset(w * 0.5f, h * 0.31f); r = min(w * 0.3f, h * 0.18f); val u0 = h * 0.96f - s * 2 - gap; toys = List(4) { val l = w / 2 - s - gap / 2 + it % 2 * (s + gap); val u = u0 + it / 2 * (s + gap); Rect(l, u, l + s, u + s) } }
  }
  private fun say(what: List<FloatArray>) {
    var at = t + 0.12f; talkFrom = at
    for (f in what) { queue += at to f; at += f.size / Sfx.RATE.toFloat() + GAP }
    talkUntil = at; deafUntil = at + DEAF; flapAt = t
    if (sink === GameSound) Finds.award?.invoke("parrot")
  }
  /** Something she said (from [Echo]). */
  fun heard(said: FloatArray) { if (!deaf) say(listOf(funny(said))) }

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt)
    while (queue.isNotEmpty() && t >= queue.first().first) { val (_, f) = queue.first(); queue.removeAt(0); sink.play(f, 0.8f)
      parts.burst(bird.x + r * 0.6f, bird.y - r * 0.7f, 2, RAINBOW, kind = 3, speed = r * 1.2f, size = r * 0.13f, up = r * 0.9f, decay = 0.8f) }
    if (played.isNotEmpty() && t - playedAt >= WAIT) { val all = played.map { funny(it.sound, 1.3f) }; played.clear(); say(all) }
  }
  fun touch(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || w == 0f) return
    val i = toys.indexOfFirst { it.contains(p) }
    if (i >= 0) { struck[i] = t; sink.haptic(); val toy = ParrotToy.entries[i]; when (toy) { ParrotToy.DUCK -> sink.animal(Critter.DUCK, 0.9f); ParrotToy.COW -> sink.animal(Critter.COW, 0.9f); else -> sink.play(toy.sound, 0.7f) }
      if (queue.isEmpty() && !talking) { if (played.size < MOST) played += toy; playedAt = t + when (toy) { ParrotToy.DUCK -> 0.8f; ParrotToy.COW -> 1f; else -> 0f } }
      deafUntil = max(deafUntil, t + 1.6f); return }
    if ((p - bird).getDistance() < r * 1.5f) { if (t - flapAt > 0.35f) { flapAt = t; sink.haptic(); if (!talking) { sink.play(Sfx.squawk, 0.5f); deafUntil = max(deafUntil, t + 0.9f) }
      parts.burst(p.x, p.y, 5, listOf(Color(0xFF39B86A), Pal.sun, Pal.coral), kind = 5, speed = r * 1.6f, size = r * 0.09f, up = r * 0.6f, decay = 0.8f) }; return }
    sink.play(Sfx.plip, 0.25f); deafUntil = max(deafUntil, t + 0.4f)
  }
}

/** The microphone, only while the parrot's screen is in front. Samples go to [Echo] and nowhere else. */
internal class Ear(private val deaf: () -> Boolean, private val open: () -> Mic? = ::microphone, private val heard: (FloatArray) -> Unit) {
  /** What is being read; closing ends a waiting [read]'s loop by its next answer. */
  interface Mic { fun read(into: ShortArray): Int; fun close() }
  /** One listening. Each has its own flag and its own [Echo]: one that is still closing can neither stop nor disturb the next (the app
   *  left and opened again within a moment used to leave the parrot deaf). */
  private inner class Turn : Thread("parrot-ear") {
    val echo = Echo(); @Volatile var on = true
    override fun run() {
      var mic: Mic? = null
      try {
        mic = open() ?: return
        val s = ShortArray(Sfx.RATE / 40); val f = FloatArray(s.size); val main = android.os.Handler(android.os.Looper.getMainLooper())
        while (on) { val got = mic.read(s); if (got <= 0) break
          if (deaf()) { echo.reset(); continue }
          for (i in 0 until got) f[i] = s[i] / 32768f
          echo.feed(f, got)?.let { said -> main.post { if (on) heard(said) } } }
      } catch (_: Exception) {} finally { try { mic?.close() } catch (_: Exception) {} }
    }
  }
  @Volatile private var turn: Turn? = null
  val level get() = turn?.echo?.level ?: 0f
  fun start() { if (turn?.isAlive == true) return; turn = Turn().apply { isDaemon = true; start() } }
  fun stop() { turn?.on = false; turn = null }
}
@android.annotation.SuppressLint("MissingPermission")   // the screen checks it first; a refusal ends quietly in [Ear]
private fun microphone(): Ear.Mic? {
  val n = Sfx.RATE / 40; val least = AudioRecord.getMinBufferSize(Sfx.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
  val rec = AudioRecord(MediaRecorder.AudioSource.MIC, Sfx.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(least, n * 8))
  if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return null }
  try { rec.startRecording() } catch (e: IllegalStateException) { rec.release(); return null }
  return object : Ear.Mic { override fun read(into: ShortArray) = rec.read(into, 0, into.size); override fun close() { try { rec.stop() } catch (_: IllegalStateException) {}; rec.release() } }
}

/** The bird: [flap] and [crest] 0..1, [beak] 0..1 open, [lean] in degrees (it tilts its head to listen). */
internal fun DrawScope.drawParrot(c: Offset, r: Float, t: Float, flap: Float, crest: Float, beak: Float, lean: Float, blink: Float) {
  fun o(x: Float, y: Float) = c + Offset(x * r, y * r)
  val green = Color(0xFF39B86A)
  for (i in -1..1) rotate(i * 9f + sin(t * 2f) * 2f, o(0f, 0.8f)) { drawRoundRect(listOf(Pal.blue, Pal.coral, Pal.sun)[i + 1], o(-0.12f, 0.75f), Size(r * 0.24f, r * 1.05f), CornerRadius(r * 0.12f)) }
  for (s in listOf(-1f, 1f)) rotate(s * (-6f - 52f * flap * abs(sin(t * 18f))), o(s * 0.55f, -0.05f)) { drawOval(green.darken(0.18f), o(s * 0.62f - 0.25f, -0.15f), Size(r * 0.5f, r * 1.1f)); drawOval(Pal.blue, o(s * 0.62f - 0.17f, 0.42f), Size(r * 0.34f, r * 0.5f)) }
  drawOval(softRadial(listOf(green.lighten(0.25f), green, green.darken(0.12f)), o(-0.2f, 0f), r * 1.2f), o(-0.62f, -0.45f), Size(r * 1.24f, r * 1.5f)); drawOval(Color(0xFFFFE27A), o(-0.36f, -0.05f), Size(r * 0.72f, r * 0.95f))
  for (s in listOf(-1f, 1f)) for (i in -1..1) drawLine(Color(0xFFE08A2E), o(s * 0.24f, 1.02f), o(s * 0.24f + i * 0.11f, 1.16f), r * 0.07f, StrokeCap.Round)
  rotate(lean, o(0f, -0.3f)) {
    for (i in -1..1) rotate(i * (12f + 16f * crest), o(0f, -1.05f)) { drawOval(listOf(Pal.sun, Pal.coral, Pal.tangerine)[i + 1], o(-0.1f, -1.62f - 0.12f * crest), Size(r * 0.2f, r * 0.6f)) }
    drawCircle(softRadial(listOf(green.lighten(0.3f), green), o(-0.2f, -1f), r), r * 0.56f, o(0f, -0.78f))
    for (s in listOf(-1f, 1f)) { drawCircle(Color.White, r * 0.19f, o(s * 0.25f, -0.86f)); if (blink > 0.5f) drawLine(Pal.ink, o(s * 0.25f - 0.12f, -0.86f), o(s * 0.25f + 0.12f, -0.86f), r * 0.04f, StrokeCap.Round) else drawCircle(Pal.ink, r * 0.1f, o(s * 0.23f, -0.85f)); drawCircle(Pal.pink.copy(alpha = 0.5f), r * 0.08f, o(s * 0.42f, -0.62f)) }
    drawPath(tmpPath().apply { moveTo(o(-0.13f, -0.6f).x, o(0f, -0.6f).y); lineTo(o(0.13f, -0.6f).x, o(0f, -0.6f).y); lineTo(o(0f, -0.42f + 0.16f * beak).x, o(0f, -0.36f + 0.2f * beak).y); close() }, Color(0xFFD9772B))
    drawPath(tmpPath().apply { moveTo(o(-0.19f, -0.7f).x, o(0f, -0.7f).y); quadraticTo(o(0f, -0.86f).x, o(0f, -0.9f).y, o(0.19f, -0.7f).x, o(0f, -0.7f).y); quadraticTo(o(0.1f, -0.5f).x, o(0f, -0.5f).y, o(0f, -0.42f).x, o(0f, -0.4f).y); quadraticTo(o(-0.1f, -0.5f).x, o(0f, -0.5f).y, o(-0.19f, -0.7f).x, o(0f, -0.7f).y); close() }, Color(0xFFFFB347))
  }
}
private fun DrawScope.drawToy(toy: ParrotToy, rc: Rect, t: Float, hit: Float) {
  val c = rc.center; val s = rc.width; val k = 1f + (if (hit < 0.5f) 0.12f * exp(-hit * 7f) * sin(hit * 26f + 1.5f) else 0f)
  scale(k, k, c) { clayRect(rc, s * 0.2f, toy.color.lighten(0.55f), 0.7f)
    when (toy) {
      ParrotToy.BELL -> rotate(if (hit < 0.9f) sin(hit * 22f) * 16f * (1 - hit) else 0f, c - Offset(0f, s * 0.3f)) { drawCircle(Color(0xFFD99A1C), s * 0.07f, c + Offset(0f, s * 0.26f)); drawPath(tmpPath().apply { moveTo(c.x - s * 0.27f, c.y + s * 0.22f); quadraticTo(c.x - s * 0.17f, c.y + s * 0.1f, c.x - s * 0.17f, c.y - s * 0.1f); quadraticTo(c.x, c.y - s * 0.42f, c.x + s * 0.17f, c.y - s * 0.1f); quadraticTo(c.x + s * 0.17f, c.y + s * 0.1f, c.x + s * 0.27f, c.y + s * 0.22f); close() }, Pal.sun) }
      ParrotToy.DRUM -> { drawRoundRect(Pal.coral, c + Offset(-s * 0.27f, -s * 0.08f), Size(s * 0.54f, s * 0.32f), CornerRadius(s * 0.08f)); drawOval(Color(0xFFFFFBF2), c + Offset(-s * 0.27f, -s * 0.2f), Size(s * 0.54f, s * 0.24f)); for (q in listOf(-1f, 1f)) rotate(q * (24f + (if (hit < 0.3f) 14f * (1 - hit * 3.3f) else 0f)), c) { drawRoundRect(Color(0xFFB07A4A), c + Offset(-s * 0.02f, -s * 0.4f), Size(s * 0.045f, s * 0.32f), CornerRadius(s * 0.02f)) } }
      ParrotToy.DUCK -> drawCritter(Critter.DUCK, c + Offset(0f, s * 0.02f), s * 0.27f, Offset.Zero, 0f, if (hit < 1f) abs(sin(hit * 12f)) else 0f)
      ParrotToy.COW -> drawCritter(Critter.COW, c + Offset(0f, s * 0.02f), s * 0.26f, Offset.Zero, 0f, if (hit < 1.3f) abs(sin(hit * 9f)) else 0f)
    } }
}

@Composable
fun ParrotScreen() {
  val ctx = LocalContext.current; val m = remember { ParrotModel() }; val ear = remember { Ear({ m.deaf || Audio.activeVoices() > 0 }) { m.heard(it) } }
  val life = LocalLifecycleOwner.current.lifecycle
  val on = PlayOptions.parrot && androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
  if (on) LaunchedEffect(life) { life.repeatOnLifecycle(Lifecycle.State.RESUMED) { try { ear.start(); kotlinx.coroutines.awaitCancellation() } finally { ear.stop() } } }
  ParrotScreenFor(m, on) { ear.level }
}

@Composable
internal fun ParrotScreenFor(m: ParrotModel, listening: Boolean = false, level: () -> Float = { 0f }) {
  val time = rememberTicker { dt, _ -> m.step(dt) }; val lv = remember { floatArrayOf(0f) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat()) }.multiTouch(Unit, onDown = { _, p -> m.touch(p) })) {
    m.resize(size.width, size.height)
    val t = time.value; val r = m.r; val b = m.bird
    lv[0] += ((if (listening && !m.deaf) level() else 0f) - lv[0]) * 0.2f; val hear = lv[0]
    modeBackdrop(Color(0xFFCFF3E0), Color(0xFFFFF0C9), t)
    // a branch to sit on, with leaves
    drawLine(Color(0xFFA5754A), Offset(b.x - r * 2.1f, b.y + r * 1.25f), Offset(b.x + r * 1.9f, b.y + r * 1.14f), r * 0.2f, StrokeCap.Round)
    for (i in 0 until 5) rotate(-30f + i * 23f + sin(t + i) * 4f, Offset(b.x + (i - 2.3f) * r * 0.85f, b.y + r * 1.2f)) { drawOval(Color(0xFF6CC36F), Offset(b.x + (i - 2.3f) * r * 0.85f, b.y + r * (1.02f + 0.1f * (i % 2))), Size(r * 0.48f, r * 0.22f)) }
    // sound comes in: soft rings round its head
    if (hear > 0.04f) for (i in 0..2) drawCircle(Pal.sky.copy(alpha = 0.5f * hear * (1f - i * 0.25f)), r * (0.8f + 0.25f * i + 0.3f * hear), b - Offset(0f, r * 0.78f), style = Stroke(r * 0.05f))
    val flap = (1f - (m.t - m.flapAt) / 0.7f).coerceIn(0f, 1f); val bob = if (m.talking) abs(sin(t * 10f)) * r * 0.05f else sin(t * 1.8f) * r * 0.015f
    drawParrot(b + Offset(0f, bob), r, t, flap, max(hear, if (m.talking) 0.7f else 0f), if (m.talking) abs(sin(t * 13f)) else 0f, if (m.talking) sin(t * 6f) * 7f else sin(t * 0.9f) * 5f + hear * 16f, if (t % 3.2f < 0.14f) 1f else 0f)
    if (listening && !m.deaf) { // its ear is open: a little ear-shaped bubble, no words
      val e = b + Offset(r * 0.95f, -r * 1.38f); val k = 1f + 0.05f * sin(t * 3f) + hear * 0.4f; clayCircle(e, r * 0.3f * k, Color.White); drawArc(Pal.tangerine, 200f, 230f, false, e - Offset(r * 0.12f, r * 0.15f), Size(r * 0.24f, r * 0.28f), style = Stroke(r * 0.05f, cap = StrokeCap.Round)); drawCircle(Pal.tangerine, r * 0.04f, e + Offset(0f, r * 0.02f)) }
    m.toys.forEachIndexed { i, rc -> drawToy(ParrotToy.entries[i], rc, t, m.t - m.struck[i]) }
    m.parts.draw(this)
  }
}
