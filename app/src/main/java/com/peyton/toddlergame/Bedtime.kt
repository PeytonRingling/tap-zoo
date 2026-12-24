package com.peyton.toddlergame

import android.provider.Settings
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import kotlin.math.*
import kotlin.random.Random

/** One star in the bedtime sky: [x],[y] are fractions of the screen; [depth] 0.3..1 sets size, brightness and drift speed (near stars drift faster). */
internal class SkyStar(var x: Float, val y: Float, val depth: Float, val phase: Float)
internal class Twinkle(val x: Float, val y: Float, val t0: Float, val note: Int)

/** Bedtime (v13.9, BedtimeTest): a calm night sky that winds down by itself over [minutes]. Stars drift slowly; a tap makes a soft
 *  twinkle (a quiet bell, quieter as the night goes on). Everything dims gradually: the picture ([dim]), the phone's own brightness
 *  ([windowBrightness]) and the lullaby ([musicFade]). At the end it is "asleep": very dim, silent, taps do nothing, the screen may sleep.
 *  Nothing chases, flashes or startles. Sound only through [SoundSink]. */
internal class BedtimeModel(minutes: Int, private val sink: SoundSink = GameSound, rnd: Random = Random.Default) {
  companion object {
    const val STARS = 70; const val MAX_TWINKLES = 10; const val TWINKLE_SECS = 2.5f
    /** Taps closer together than this make a twinkle but no extra bell, so a tap storm stays soft. */
    const val SOUND_GAP = 0.12f
    const val TWINKLE_GAIN = 0.15f
    /** Fastest drift, in screen widths per second (a near star crosses the screen in about 4 minutes). */
    const val DRIFT = 0.004f
    const val GOODNIGHT = 25f; const val GOODNIGHT_GAIN = 0.6f
  }
  /** Session length in seconds; a bad setting falls back to 15 minutes and stays within 1..60 minutes. */
  val total = (if (minutes in 1..60) minutes else 15) * 60f
  var t = 0f; private set
  val stars = List(STARS) { SkyStar(rnd.nextFloat(), rnd.nextFloat() * 0.7f, 0.3f + 0.7f * rnd.nextFloat(), rnd.nextFloat() * 6.28f) }
  val twinkles = ArrayList<Twinkle>()
  var w = 1f; var h = 1f
  private var lastSound = -10f
  val asleep get() = t >= total
  /** 0 at the start, 1 at the end. */
  val progress get() = (t / total).coerceIn(0f, 1f)

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt
    val slow = 1f - 0.5f * progress   // the sky slows down as the night goes on
    for (s in stars) { s.x -= DRIFT * s.depth * slow * dt; if (s.x < -0.02f) s.x += 1.04f }
    twinkles.removeAll { t - it.t0 > TWINKLE_SECS }
  }

  /** Picture brightness: 1 at the start, easing down to 0.6 a minute before the end, then to 0.25 asleep. */
  fun dim(): Float {
    val lastMin = (total - 60f).coerceAtLeast(total * 0.5f)
    return if (t < lastMin) 1f - 0.4f * (t / lastMin) else if (!asleep) 0.6f - 0.35f * ((t - lastMin) / (total - lastMin)) else 0.25f
  }
  /** The lullaby: full for the first two thirds, then fading out to silence at the end. */
  fun musicFade(): Float = if (asleep) 0f else (3f * (1f - progress)).coerceIn(0f, 1f)
  /** Phone brightness (0..1) from the brightness it had when bedtime began ([start], null = unknown): eases down to 30% of it
   *  (never below 0.05) by the end, and 0.02 asleep. Null = leave the phone's brightness alone. */
  fun windowBrightness(start: Float?): Float? {
    if (asleep) return 0.02f
    val s = start?.takeIf { it.isFinite() && it > 0f }?.coerceAtMost(1f) ?: return null
    val end = max(0.05f, s * 0.3f).coerceAtMost(s)
    return s + (end - s) * progress
  }
  /** The parent's "sleep tight" (v14.8): due once, [GOODNIGHT] seconds before everyone is asleep, when the lullaby is almost gone. */
  private var said = false
  fun goodnightDue(): Boolean { if (said || asleep || t < total - GOODNIGHT) return false; said = true; return true }
  /** Bell loudness for a tap: softer as the night goes on (to 40% at the end). */
  fun twinkleGain() = TWINKLE_GAIN * (1f - 0.6f * progress)

  private val tuckedAt = FloatArray(3) { Float.POSITIVE_INFINITY }
  fun pillow(i: Int) = Offset(w * (.28f + i * .22f), h * .72f - min(w,h) * .02f)
  fun quilt(i: Int): Float {
    // Even without interaction, everyone settles before the final fade.
    val start = min(tuckedAt[i], total * (.24f + .15f * i))
    val k = ((t - start) / 1.8f).coerceIn(0f, 1f)
    return k * k * (3f - 2f * k)
  }

  fun tap(p: Offset) {
    if (asleep || !p.x.isFinite() || !p.y.isFinite()) return
    val friend = tuckedAt.indices.minBy { (pillow(it) - p).getDistanceSquared() }
    if ((pillow(friend) - p).getDistance() <= min(w,h) * .16f)
      tuckedAt[friend] = min(tuckedAt[friend], t)
    val note = ((p.x / max(1f, w)) * 6).toInt().coerceIn(0, 6)
    twinkles += Twinkle(p.x, p.y, t, note); if (twinkles.size > MAX_TWINKLES) twinkles.removeAt(0)
    if (t - lastSound >= SOUND_GAP) { lastSound = t; sink.play(Sfx.bells[note + 3], twinkleGain()) }
  }
}

@Composable
fun BedtimeScreen() = BedtimeScreenFor(remember { BedtimeModel(Prefs.bedtimeMinutes) })

@Composable
internal fun BedtimeScreenFor(m: BedtimeModel) {
  val ctx = LocalContext.current; val act = androidx.activity.compose.LocalActivity.current
  val startBright = remember { runCatching { Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, -1) }.getOrDefault(-1).let { if (it > 0) it / 255f else null } }
  var applied by remember { mutableFloatStateOf(-1f) }; var slept by remember { mutableStateOf(false) }
  val time = rememberTicker { dt, _ ->
    m.step(dt)
    BgMusic.setFade(m.musicFade()); Lullaby.setFade(m.musicFade())
    if (m.goodnightDue()) Message.GOODNIGHT.play(ctx, BedtimeModel.GOODNIGHT_GAIN)
    m.windowBrightness(startBright)?.let { b -> if (abs(b - applied) > 0.01f) { applied = b; act?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = b } } } }
    if (m.asleep && !slept) { slept = true; BgMusic.stop(); Lullaby.stop(); act?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
  }
  DisposableEffect(Unit) { onDispose { VoicePlayer.stop(); act?.window?.let { w -> w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }; BgMusic.setFade(1f) } }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.w = it.width.toFloat(); m.h = it.height.toFloat() }.multiTouch(Unit, onDown = { _, p -> m.tap(p) })) {
    val t = time.value; val mm = min(size.width, size.height); val dim = m.dim(); val slow = 1f - 0.5f * m.progress
    modeBackdrop(Color(0xFF0B1030), Color(0xFF2B2660), t * slow, night = true, calm = true)   // its own stars twinkle; nothing extra
    for (s in m.stars) drawStar(Offset(s.x * size.width, s.y * size.height), mm * (0.003f + 0.006f * s.depth),
      Color.White.copy(alpha = ((0.2f + 0.35f * s.depth) * (0.7f + 0.3f * sin(t * 0.6f * slow + s.phase)) * dim).coerceIn(0f, 1f)))
    val mc = Offset(size.width * 0.78f, size.height * 0.2f); val mr = mm * 0.11f
    drawCircle(softRadial(listOf(Color(0x55FFF1B0), Color(0x00FFF1B0)), mc, mr * 2.4f), mr * 2.4f, mc, alpha = dim)
    drawCircle(Color(0xFFFFF1B8).copy(alpha = dim), mr, mc)
    for (dx in listOf(-0.45f, 0.15f)) drawArc(Color(0xFF6A5A2A).copy(alpha = dim), 20f, 140f, false, mc + Offset(mr * dx, -mr * 0.25f), Size(mr * 0.3f, mr * 0.2f), style = Stroke(mr * 0.06f))
    // cloud bed with sleeping friends, breathing slowly
    val bedY = size.height * 0.72f
    for (i in 0 until 5) drawCircle(Color(0xFF5B5A9C).copy(alpha = 0.9f * dim), mm * 0.16f, Offset(size.width * (0.1f + i * 0.2f), bedY + mm * 0.12f))
    drawRect(Color(0xFF5B5A9C).copy(alpha = 0.9f * dim), Offset(0f, bedY + mm * 0.12f), Size(size.width, size.height))
    listOf(Critter.CAT, Critter.DOG, Critter.DUCK).forEachIndexed { i, k ->
      val c = m.pillow(i); val br = 1f + 0.03f * sin(t * 1.2f * slow + i)
      val q = m.quilt(i)
      val r = mm * .105f
      val head = c + Offset(0f, r * .12f * q)
      drawCircle(Color(0xFF9891CC).copy(alpha = dim), r, c)
      drawCritter(k, head, mm * .085f * br, Offset.Zero, q, 0f)
      val top = c + Offset(-r, r * (1.12f - .66f * q + br - 1f))
      val color = when (i) { 0 -> Pal.grape; 1 -> Pal.blue; else -> Color(0xFF397E92) }
      val corner = androidx.compose.ui.geometry.CornerRadius(r * .27f)
      drawRoundRect(color.copy(alpha = dim), top, Size(r * 2, r * 1.24f), corner)
      drawRoundRect(Color.White.copy(alpha = dim * .5f), top, Size(r * 2, r * .23f), corner)
      for (j in 0..2) drawStar(top + Offset(.43f + j * .57f, .6f + j%2 * .19f) * r,
        r * .14f, Pal.sun.copy(alpha = dim * .8f))
      if (q > 0f && q < 1f) drawHeart(c - Offset(0f,r * (1f + q)), r * .23f,
        Pal.pink.copy(alpha = dim * sin(q * PI.toFloat()).coerceIn(0f,1f)))
      val zt = ((t * 0.3f * slow + i * 0.33f) % 1f)
      drawStar(c + Offset(mm * 0.08f + zt * mm * 0.05f, -mm * 0.12f - zt * mm * 0.15f), mm * 0.015f, Color.White.copy(alpha = (1 - zt) * 0.6f * dim * q))
    }
    drawRect(Color(0xFF05061A).copy(alpha = (1f - dim) * 0.5f))   // the sleepy friends dim with the sky
    for (tw in m.twinkles) { val k = ((m.t - tw.t0) / BedtimeModel.TWINKLE_SECS).coerceIn(0f, 1f); val c = Offset(tw.x, tw.y - k * mm * 0.05f)
      drawCircle(softRadial(listOf(Pal.sun.copy(alpha = 0.25f * (1 - k)), Color.Transparent), c, mm * 0.06f), mm * 0.06f, c)
      drawStar(c, mm * 0.03f * (1 - k * 0.5f), Pal.sun.copy(alpha = (1 - k) * 0.8f), k * 90f) }
    if (m.asleep) drawRect(Color.Black.copy(alpha = 0.55f))
  }
}
