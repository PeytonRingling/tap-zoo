package com.peyton.toddlergame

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
import kotlin.math.*
import kotlin.random.Random

/** The birthday cake (v15, BirthdayTest): only on a family birthday. A tap (or a finger brushing past) blows a candle out with a puff and the
 *  next note; when the last one is out there is confetti, the birthday song on the piano and the person's own voice if a parent recorded it.
 *  Then the candles light again, for the next one when two share the day. [cakes] = everybody's candles; [voice] plays person i's recording. */
internal class CakeModel(private val cakes: List<Int>, private val sink: SoundSink, private val voice: (Int) -> Float?) {
  constructor(candles: Int, sink: SoundSink = GameSound, voice: () -> Float? = { null }) : this(listOf(candles), sink, { voice() })
  /** Whose cake it is now. */
  var who = 0; private set
  val candles get() = cakes[who]
  companion object {
    const val AGAIN = 1.4f
    /** Good Morning to All / Happy Birthday (public domain): the keys of [Sfx.birthday] and beats. */
    val SONG = "60 60 62- 60- 65- 64--- 60 60 62- 60- 67- 65--- 60 60 72- 69- 65- 64- 62- 70 70 69- 65- 67- 65---".split(' ').map { it.trimEnd('-').toInt() to 1 + it.count { c -> c == '-' } }
    const val BEAT = 0.24f
  }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  /** When each candle went out, or -1 while it burns. */
  var outAt = FloatArray(candles) { -1f }; private set
  var doneAt: Float? = null; private set
  var litAt = 0f; private set; var times = 0; private set
  private var note = 0; private var due = 0f; private var spoke = false; private var endAt = 0f
  val parts = Particles(260)
  val m get() = min(w, h)
  val cake get() = min(w * 0.72f, h * 0.92f).let { cw -> val ch = min(h * 0.27f, cw * 0.5f); Rect(w / 2 - cw / 2, h * 0.94f - ch, w / 2 + cw / 2, h * 0.94f) }
  fun resize(width: Float, height: Float) { if (width >= 2f && height >= 2f) { w = width; h = height } }
  /** The flame of candle [i]; the outer ones stand a little lower, on the edge of the cake. */
  fun flame(i: Int): Offset { val c = cake; val f = if (candles == 1) 0f else (i / (candles - 1f)) * 2f - 1f; return Offset(c.center.x + f * c.width * 0.38f, c.top - c.height * (0.62f - 0.12f * f * f)) }
  val reach get() = max(m * 0.1f, cake.width * 0.38f / max(1, candles - 1))
  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt)
    if (doneAt == null) return
    if (note < SONG.size) { due -= dt; if (due <= 0f) { val (k, b) = SONG[note++]; due += b * BEAT; sink.play(Sfx.birthday.getValue(k), 0.45f); parts.burst(w * (0.1f + 0.8f * ((note * 0.37f) % 1f)), h * 0.3f, 1, Pal.vivid, kind = 3, speed = m * 0.2f, size = m * 0.028f, up = m * 0.25f, decay = 0.6f); if (note == SONG.size) endAt = t + b * BEAT + 0.3f } }
    else if (!spoke) { if (t >= endAt) { spoke = true; endAt = t + (voice(who) ?: run { sink.play(Sfx.giggle, 0.4f); 1f }) } }
    else if (t - endAt > AGAIN) { who = (who + 1) % cakes.size; outAt = FloatArray(candles) { -1f }; doneAt = null; litAt = t; note = 0; spoke = false; sink.play(Sfx.twinkle, 0.3f) }
  }
  fun touch(p: Offset, moving: Boolean = false) {
    if (!p.x.isFinite() || !p.y.isFinite() || w == 0f) return
    if (doneAt != null) { if (!moving) { sink.play(Sfx.plip, 0.25f); parts.burst(p.x, p.y, 10, Pal.vivid, kind = 4, speed = m * 0.7f, size = m * 0.016f, up = m * 0.4f, decay = 0.7f) }; return }
    val i = (0 until candles).filter { outAt[it] < 0f }.minByOrNull { (flame(it) - p).getDistance() }?.takeIf { val f = flame(it); abs(p.x - f.x) < reach && p.y > f.y - reach * 1.3f && p.y < cake.top + cake.height * 0.35f }
    if (i == null) { if (!moving) { sink.play(Sfx.boings[3], 0.2f) }; return }
    outAt[i] = t; val out = outAt.count { it >= 0f }; val f = flame(i)
    sink.play(Sfx.puff, 0.5f); sink.play(Sfx.xylo[(out - 1).coerceAtMost(9)], 0.4f); sink.haptic()
    parts.burst(f.x, f.y, 5, listOf(Color(0xFFDDDDE6), Color.White), speed = m * 0.12f, size = m * 0.018f, up = m * 0.4f, decay = 0.8f)
    if (out == candles) { doneAt = t; due = 0.7f; times++; sink.haptic(true); for (k in 0..3) parts.burst(w * (0.2f + 0.2f * k), h * 0.25f, 18, Pal.vivid, kind = 4, speed = m * 0.9f, size = m * 0.016f, up = m * 0.4f, decay = 0.45f); if (sink === GameSound) Finds.award?.invoke("cake") }
  }
}

internal fun DrawScope.drawBirthdayCake(b: Rect, candles: Int, t: Float, flame: (Int) -> Offset, lit: (Int) -> Boolean) {
  val w = b.width; val ch = b.height
  drawOval(Pal.shadow.copy(alpha = 0.16f), Offset(b.left - w * 0.07f, b.bottom - ch * 0.16f), Size(w * 1.14f, ch * 0.3f)); drawOval(Color.White, Offset(b.left - w * 0.06f, b.bottom - ch * 0.2f), Size(w * 1.12f, ch * 0.28f))
  clayRect(Rect(b.left, b.top + ch * 0.12f, b.right, b.bottom - ch * 0.04f), ch * 0.16f, Color(0xFFFFC2DA)); drawRoundRect(Color(0xFFFFF3E2), Offset(b.left, b.top + ch * 0.55f), Size(w, ch * 0.12f))
  drawOval(Color(0xFFFFF7EE), Offset(b.left - w * 0.01f, b.top), Size(w * 1.02f, ch * 0.3f))
  for (i in 0 until 9) { val x = b.left + w * (0.055f + 0.111f * i); val d = ch * (0.2f + 0.1f * ((i * 7) % 3)); drawRoundRect(Color(0xFFFFF7EE), Offset(x - w * 0.045f, b.top + ch * 0.13f), Size(w * 0.09f, d), CornerRadius(w * 0.045f)) }
  for (i in 0 until 7) drawStar(Offset(b.left + w * (0.1f + 0.133f * i), b.top + ch * 0.8f), ch * 0.08f, Pal.vivid[i], t * 20f)
  for (i in 0 until candles) { val f = flame(i); val cw = min(w * 0.045f, w * 0.3f / candles); val foot = b.top + ch * 0.16f; val top = f.y + ch * 0.16f
    drawRoundRect(Pal.vivid[(i * 2) % 9], Offset(f.x - cw / 2, top), Size(cw, foot - top), CornerRadius(cw * 0.3f)); for (k in 0..2) drawLine(Color.White.copy(alpha = 0.7f), Offset(f.x - cw / 2, top + (foot - top) * (0.25f + 0.27f * k)), Offset(f.x + cw / 2, top + (foot - top) * (0.14f + 0.27f * k)), cw * 0.2f)
    drawLine(Color(0xFF6A5A50), Offset(f.x, top), Offset(f.x, top - ch * 0.05f), cw * 0.14f)
    if (lit(i)) { val fl = 1f + 0.12f * sin(t * 13f + i * 2f); val q = ch * 0.13f * fl; drawCircle(softRadial(listOf(Color(0x99FFE680), Color.Transparent), f, q * 2.6f), q * 2.6f, f)
      drawPath(tmpPath().apply { moveTo(f.x + sin(t * 9f + i) * q * 0.12f, f.y - q); quadraticTo(f.x + q * 0.75f, f.y + q * 0.2f, f.x, f.y + q * 0.85f); quadraticTo(f.x - q * 0.75f, f.y + q * 0.2f, f.x + sin(t * 9f + i) * q * 0.12f, f.y - q); close() }, Color(0xFFFF9F43)); drawOval(Color(0xFFFFE680), f + Offset(-q * 0.2f, -q * 0.05f), Size(q * 0.4f, q * 0.75f)) } }
}

@Composable
fun CakeScreen() {
  val ctx = LocalContext.current; val all = remember { Birthdays.todays.ifEmpty { listOf(Birthday("", 1, 1)) } }; val who = remember { all.map { Birthdays.photo(it) } }
  val m = remember { CakeModel(all.map { it.candles }, GameSound) { i -> who[i]?.let { (f, _) -> VoicePlayer.play(FamilyStore(ctx.filesDir).voiceFor(f)) } } }
  DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }
  CakeScreenFor(m) { who[it]?.second }
}

@Composable
internal fun CakeScreenFor(m: CakeModel, faces: (Int) -> ImageBitmap?) {
  val time = rememberTicker { dt, _ -> m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat()) }.multiTouch(Unit, onDown = { _, p -> m.touch(p) }, onMove = { _, p -> m.touch(p, true) })) {
    m.resize(size.width, size.height)
    val t = time.value; val mm = m.m; val party = m.doneAt != null; val face = faces(m.who)
    modeBackdrop(Color(0xFFFFE3EF), Color(0xFFFFF1C9), t)
    for (i in 0 until 6) { val x = size.width * (if (i % 2 == 0) 0.07f + 0.05f * i else 0.96f - 0.05f * i); drawBalloon(Offset(x, size.height * (0.3f + 0.07f * i) + sin(t * 1.4f + i) * mm * 0.015f), mm * 0.055f, Pal.vivid[i], t, i.toFloat()) }
    val c = m.cake
    // whoever has the birthday, looking over the cake
    val top = m.flame(m.candles / 2).y - c.height * 0.25f; val r = min(top * 0.34f, size.width * 0.21f)   // its hat has to fit too
   ; val o = Offset(size.width / 2, top - r - (if (party) abs(sin(t * 5f)) * r * 0.12f else 0f))
    if (r > mm * 0.05f) { if (face != null) { clayCircle(o, r, Color.White); drawRoundPhoto(face, o, r * 0.92f) } else drawCritter(Critter.LION, o + Offset(0f, r * 0.1f), r * 0.68f, Offset(0f, 0.6f), if (t % 3.3f < 0.14f) 1f else 0f, if (party) 0.8f else 0.2f)
      drawPath(tmpPath().apply { moveTo(o.x - r * 0.42f, o.y - r * 0.8f); lineTo(o.x + r * 0.42f, o.y - r * 0.8f); lineTo(o.x, o.y - r * 1.65f); close() }, Pal.grape); drawCircle(Pal.sun, r * 0.13f, o - Offset(0f, r * 1.65f)); for (i in -1..1) drawCircle(Color.White, r * 0.06f, o + Offset(i * r * 0.2f, -r * (0.95f + 0.12f * (1 - abs(i))))) }
    drawBirthdayCake(c, m.candles, t, m::flame) { m.outAt[it] < 0f }
    m.parts.draw(this)
    if (!party && m.times == 0 && m.outAt.none { it >= 0f } && t > 3f) drawHand(m.flame(m.candles / 2) + Offset(mm * 0.01f, mm * 0.02f), mm * 0.055f, abs(sin(t * 3f)))
  }
}
