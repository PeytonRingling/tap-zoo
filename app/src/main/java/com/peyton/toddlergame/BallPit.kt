package com.peyton.toddlergame

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.*
import kotlin.random.Random

/** One bouncy ball. [critter] != null: an animal-face ball (it giggles when tapped). */
internal class Ball(var x: Float, var y: Float, var r: Float, val size: Int, val color: Color, val critter: Critter?) {
  var vx = 0f; var vy = 0f
  var lastBoing = -10f; var squashAt = -10f; var squash = 0f; var born = 0f
  /** Finger holding it (-1 = free), where on the ball it was grabbed, and how far the finger moved since the last frame. */
  var finger = -1L; var gx = 0f; var gy = 0f; var dx = 0f; var dy = 0f; var travel = 0f
}

/** Ball pit for an 18-month-old: up to [MAX_BALLS] big bouncy balls in three sizes fall, bounce off the screen edges and each other.
 *  Tap a ball: it squashes with a boing (big = low, small = high) and jumps when the finger lifts. Drag one and let go: it flies.
 *  Tap the floor/air: a new ball drops in (or, when full, every ball does a little hop). About one ball in [FACE_ODDS] has an animal
 *  face and giggles. With "tilt to roll" on, gravity follows the phone ([tilt]). Nothing to win or lose. Physics is a few dozen
 *  float ops per ball per frame and nothing is allocated per frame. */
internal class BallPitModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  companion object {
    const val MAX_BALLS = 14; const val START = 9; const val FACE_ODDS = 6
    /** Ball radius per size, as a fraction of the short screen side. */
    val SIZES = floatArrayOf(0.11f, 0.085f, 0.065f)
    const val GRAVITY = 2.4f; const val BOUNCE = 0.72f; const val BALL_BOUNCE = 0.85f; const val DRAG = 0.35f
    const val BOING_GAP = 0.15f; const val MAX_BOINGS = 6; const val MIN_IMPACT = 0.35f
    const val JUMP = 1.9f; const val MAX_FLING = 7f; const val TAP_TRAVEL = 0.04f
    /** Tilt in the screen plane under this (as a fraction of g, about 10 degrees) counts as lying flat: no sideways pull at all, so
     *  sensor bias and hand jitter can't roll the balls. Above it the pull ramps up smoothly to full gravity when the phone is upright. */
    const val DEAD_ZONE = 0.17f
    /** Extra rolling friction (per second) when the phone lies flat, scaled by how flat it is: balls settle like on a carpet. */
    const val FLAT_FRICTION = 2.8f
    /** A free ball slower than this (fraction of the short side per second) on a flat phone stops dead, so a pile is perfectly still. */
    const val REST_SPEED = 0.03f
  }
  val balls = ArrayList<Ball>(MAX_BALLS)
  val parts = Particles(200)
  var w = 1f; var h = 1f; var t = 0f; var lastTouch = 0f; private var started = false
  /** Gravity direction in screen space after the [DEAD_ZONE] (length 0..1; 0 when the phone lies flat). Down by default. */
  var gx = 0f; private set
  var gy = 1f; private set
  /** The smoothed raw tilt, before the dead zone. */
  private var rx = 0f; private var ry = 1f
  private val boingTimes = FloatArray(MAX_BOINGS) { -10f }; private var boingIdx = 0
  private var colorIdx = rnd.nextInt(Pal.vivid.size)
  private var made = 0
  private val fold = FoldWatch()

  fun m() = min(w, h)

  /** Phone tilt (accelerometer, already turned into screen x/y in m/s², +y = towards the bottom of the screen). Smoothed. */
  fun tilt(sx: Float, sy: Float) {
    if (!sx.isFinite() || !sy.isFinite()) return
    val g = SensorManager.GRAVITY_EARTH
    val tx = (sx / g).coerceIn(-1f, 1f); val ty = (sy / g).coerceIn(-1f, 1f)
    rx += (tx - rx) * 0.25f; ry += (ty - ry) * 0.25f
    val mag = hypot(rx, ry)
    val k = if (mag <= DEAD_ZONE) 0f else ((mag - DEAD_ZONE) / (1f - DEAD_ZONE)).coerceAtMost(1f) / mag
    gx = rx * k; gy = ry * k
  }
  fun tiltOff() { gx = 0f; gy = 1f; rx = 0f; ry = 1f }
  /** 0 = held upright (full gravity) .. 1 = lying flat. */
  fun flatness() = 1f - hypot(gx, gy).coerceAtMost(1f)

  fun add(x: Float, y: Float, size: Int = rnd.nextInt(SIZES.size), face: Boolean = rnd.nextInt(FACE_ODDS) == 0): Ball? {
    if (balls.size >= MAX_BALLS || w < 2f || h < 2f) return null
    val r = m() * SIZES[size.coerceIn(0, SIZES.size - 1)]
    colorIdx = (colorIdx + 1 + rnd.nextInt(2)) % Pal.vivid.size
    val crit = if (face && balls.none { it.critter != null }) Critter.entries[rnd.nextInt(Critter.entries.size)] else null
    val b = Ball(x.coerceIn(r, max(r, w - r)), y.coerceIn(r, max(r, h - r)), r, size.coerceIn(0, SIZES.size - 1), Pal.vivid[colorIdx], crit)
    b.vx = (rnd.nextFloat() - 0.5f) * m() * 0.4f; b.born = t
    balls += b; made++
    return b
  }

  private fun start() {
    started = true
    for (i in 0 until START) add(w * (0.1f + 0.8f * (i + 0.5f) / START), h * (0.1f + 0.3f * rnd.nextFloat()), size = i % SIZES.size, face = i == 4)
  }

  fun step(dtIn: Float) {
    if (w < 2f || h < 2f) return
    val dt = if (dtIn.isNaN()) 0f else dtIn.coerceIn(0f, 0.05f)
    fold.check(w, h) { kx, ky, km -> for (b in balls) { b.x *= kx; b.y *= ky; b.r *= km; b.vx *= km; b.vy *= km } }
    if (!started) start()
    val m = m(); val gAcc = GRAVITY * m
    val flat = flatness(); val friction = DRAG + FLAT_FRICTION * flat * flat; val rest = REST_SPEED * m
    for (b in balls) {
      if (b.finger >= 0) {   // held: it follows the finger; its speed is what the finger did this frame (for the fling)
        if (dt > 0f) { b.vx = b.vx * 0.4f + b.dx / dt * 0.6f; b.vy = b.vy * 0.4f + b.dy / dt * 0.6f }
        b.dx = 0f; b.dy = 0f; continue
      }
      b.vx += gx * gAcc * dt; b.vy += gy * gAcc * dt
      val k = (1f - friction * dt).coerceAtLeast(0f); b.vx *= k; b.vy *= k
      if (flat > 0.5f && b.vx * b.vx + b.vy * b.vy < rest * rest) { b.vx = 0f; b.vy = 0f }
      b.x += b.vx * dt; b.y += b.vy * dt
      if (b.x < b.r) { b.x = b.r; if (b.vx < 0f) { impact(b, -b.vx); b.vx = -b.vx * BOUNCE } }
      if (b.x > w - b.r) { b.x = w - b.r; if (b.vx > 0f) { impact(b, b.vx); b.vx = -b.vx * BOUNCE } }
      if (b.y < b.r) { b.y = b.r; if (b.vy < 0f) { impact(b, -b.vy); b.vy = -b.vy * BOUNCE } }
      if (b.y > h - b.r) { b.y = h - b.r; if (b.vy > 0f) { impact(b, b.vy); b.vy = -b.vy * BOUNCE } }
    }
    // ball against ball: push apart, swap the speed along the line between them (bigger = heavier); a held ball is a wall
    for (i in balls.indices) for (j in i + 1 until balls.size) {
      val a = balls[i]; val c = balls[j]
      val dx = c.x - a.x; val dy = c.y - a.y; val md = a.r + c.r; val d2 = dx * dx + dy * dy
      if (d2 >= md * md) continue
      val d = sqrt(d2).coerceAtLeast(0.01f); val nx = dx / d; val ny = dy / d; val over = md - d
      val ma = if (a.finger >= 0) 1e6f else a.r * a.r; val mc = if (c.finger >= 0) 1e6f else c.r * c.r; val sum = ma + mc
      a.x -= nx * over * mc / sum; a.y -= ny * over * mc / sum; c.x += nx * over * ma / sum; c.y += ny * over * ma / sum
      val rel = (c.vx - a.vx) * nx + (c.vy - a.vy) * ny
      if (rel < 0f) { val jj = -(1 + BALL_BOUNCE) * rel / (1 / ma + 1 / mc)
        if (a.finger < 0) { a.vx -= jj / ma * nx; a.vy -= jj / ma * ny }; if (c.finger < 0) { c.vx += jj / mc * nx; c.vy += jj / mc * ny }
        if (-rel > MIN_IMPACT * m * 1.5f) impact(if (a.r >= c.r) a else c, -rel * 0.6f) }
    }
    for (b in balls) { b.x = b.x.coerceIn(b.r, max(b.r, w - b.r)); b.y = b.y.coerceIn(b.r, max(b.r, h - b.r))
      if (!b.vx.isFinite() || !b.vy.isFinite()) { b.vx = 0f; b.vy = 0f } }
    parts.step(dt)
  }

  /** A hard landing squashes the ball and boings (pitched by its size), at most [MAX_BOINGS] a second so a pile never gets noisy. */
  private fun impact(b: Ball, speed: Float) {
    val m = m(); if (speed < MIN_IMPACT * m) return
    b.squashAt = t; b.squash = (speed / (m * 4f)).coerceIn(0.05f, 0.3f)
    if (t - b.lastBoing < BOING_GAP) return
    if (t - boingTimes[boingIdx] < 1f) return   // the oldest of the last MAX_BOINGS was under a second ago
    boingTimes[boingIdx] = t; boingIdx = (boingIdx + 1) % MAX_BOINGS; b.lastBoing = t
    sink.play(Sfx.boings[boingFor(b)], (speed / (m * 3f)).coerceIn(0.12f, 0.5f))
  }
  /** Big balls get the low boings, small ones the high ones. */
  fun boingFor(b: Ball) = (b.size * 2).coerceIn(0, Sfx.boings.size - 1)

  fun hit(p: Offset) = balls.filter { it.finger < 0 && hypot(it.x - p.x, it.y - p.y) < it.r * 1.25f * Ease.reach }.minByOrNull { hypot(it.x - p.x, it.y - p.y) }

  fun down(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || w < 2f) return
    lastTouch = t
    val b = hit(p)
    if (b != null) {
      b.finger = id; b.gx = b.x - p.x; b.gy = b.y - p.y; b.dx = 0f; b.dy = 0f; b.travel = 0f; b.vx = 0f; b.vy = 0f
      b.squashAt = t; b.squash = 0.22f
      sink.play(Sfx.boings[boingFor(b)], 0.5f); sink.haptic()
      if (b.critter != null) sink.play(Sfx.giggle, 0.5f)
      return
    }
    val nb = add(p.x, p.y)
    if (nb != null) { nb.vy = m() * 0.3f; sink.play(Sfx.inflate, 0.35f); sink.haptic(); parts.burst(p.x, p.y, 8, kind = 1, speed = m() * 0.4f, size = m() * 0.015f) }
    else { for (o in balls) if (o.finger < 0) { o.vy -= m() * 0.9f * (0.7f + rnd.nextFloat() * 0.6f); o.vx += (o.x - p.x).sign * m() * 0.25f }   // full: everyone hops
      sink.play(Sfx.boings[2], 0.4f); sink.haptic() }
  }

  fun move(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t
    val b = balls.firstOrNull { it.finger == id } ?: return
    val nx = (p.x + b.gx).coerceIn(b.r, max(b.r, w - b.r)); val ny = (p.y + b.gy).coerceIn(b.r, max(b.r, h - b.r))
    b.dx += nx - b.x; b.dy += ny - b.y; b.travel += hypot(nx - b.x, ny - b.y); b.x = nx; b.y = ny
  }

  /** Let go: a short tap makes it jump; a drag throws it (speed capped so it can't vanish). Also called for a cancelled finger. */
  fun up(id: Long) {
    val b = balls.firstOrNull { it.finger == id } ?: return
    b.finger = -1L; val m = m()
    if (b.travel < TAP_TRAVEL * m) { b.vx = (rnd.nextFloat() - 0.5f) * m * 0.8f; b.vy = -JUMP * m * (1.2f - b.size * 0.1f) }
    else { val s = hypot(b.vx, b.vy); val cap = MAX_FLING * m; if (s > cap) { b.vx *= cap / s; b.vy *= cap / s }
      if (s > m * 1.5f) sink.play(Sfx.whoosh, 0.25f) }
    b.dx = 0f; b.dy = 0f
  }
}

/** Accelerometer x/y (device axes) to screen x/y for the current display rotation (+x right, +y down on the screen). Pure. */
internal fun tiltToScreen(ax: Float, ay: Float, rotation: Int): Pair<Float, Float> = when (rotation) {
  Surface.ROTATION_90 -> ay to ax
  Surface.ROTATION_180 -> ax to -ay
  Surface.ROTATION_270 -> -ay to -ax
  else -> -ax to ay
}

/** Listens to the accelerometer only while [enabled] and the screen is RESUMED (paused or backgrounded: unregistered, no battery). */
@Composable
internal fun TiltListener(enabled: Boolean, onTilt: (Float, Float) -> Unit) {
  val ctx = LocalContext.current; val owner = LocalLifecycleOwner.current; val cb = rememberUpdatedState(onTilt)
  DisposableEffect(enabled, owner) {
    val sm = if (enabled) ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager else null
    val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    if (sm == null || sensor == null) return@DisposableEffect onDispose { }
    val l = object : SensorEventListener {
      override fun onSensorChanged(e: SensorEvent) {
        @Suppress("DEPRECATION") val rot = runCatching { (ctx.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.rotation }.getOrDefault(Surface.ROTATION_0)
        val (sx, sy) = tiltToScreen(e.values[0], e.values[1], rot); cb.value(sx, sy)
      }
      override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    }
    val obs = LifecycleEventObserver { _, ev -> when (ev) {
      Lifecycle.Event.ON_RESUME -> sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_GAME)
      Lifecycle.Event.ON_PAUSE -> sm.unregisterListener(l)
      else -> {}
    } }
    owner.lifecycle.addObserver(obs)
    onDispose { owner.lifecycle.removeObserver(obs); sm.unregisterListener(l) }
  }
}

internal fun DrawScope.drawBall(b: Ball, t: Float) {
  val c = Offset(b.x, b.y); val r = b.r
  val st = t - b.squashAt; val sq = if (st < 0.35f) b.squash * exp(-st * 9f) * cos(st * 30f) else 0f
  softShadow(Rect(c.x - r * 0.8f, c.y + r * 0.75f, c.x + r * 0.8f, c.y + r * 1.1f), r * 0.3f, r * 0.15f, Pal.shadow.copy(alpha = 0.15f))
  scale(1 + sq, 1 - sq, Offset(c.x, c.y + r)) {
    if (b.critter != null) drawCritter(b.critter, c, r, Offset(b.vx.sign * 0.4f, 0.3f), 0f, if (st < 0.6f) 0.9f else 0.2f)
    else {
      drawCircle(softRadial(listOf(b.color.lighten(0.45f), b.color, b.color.darken(0.25f)), c + Offset(-r * 0.35f, -r * 0.4f), r * 1.5f), r, c)
      drawOval(Color.White.copy(alpha = 0.55f), c + Offset(-r * 0.6f, -r * 0.7f), Size(r * 0.5f, r * 0.32f))
    }
  }
}

@Composable
fun BallPitScreen() {
  val m = remember { BallPitModel() }
  val tiltOn = remember { Prefs.ballTilt }
  LaunchedEffect(tiltOn) { if (!tiltOn) m.tiltOff() }
  TiltListener(tiltOn) { x, y -> m.tilt(x, y) }
  val time = rememberTicker { dt, t -> m.t = t; m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.w = it.width.toFloat(); m.h = it.height.toFloat() }
    .multiTouch(Unit, onDown = { id, p -> m.down(id, p) }, onMove = { id, p -> m.move(id, p) }, onUp = { m.up(it) })) {
    val t = time.value; m.w = size.width; m.h = size.height; val mm = size.minDimension
    modeBackdrop(Color(0xFFFFF4E0), Color(0xFFFFE1EC), t)   // v14 house backdrop, same colours
    // a soft pink glow low down, so it reads as a play pit, not a box
    drawRect(Brush.verticalGradient(listOf(Color(0x00FFC6D9), Color(0x55FFC6D9)), size.height * 0.6f, size.height), Offset(0f, size.height * 0.6f), Size(size.width, size.height * 0.4f))
    for (b in m.balls) drawBall(b, t)
    m.parts.draw(this)
  }
}
