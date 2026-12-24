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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.*
import kotlin.random.Random

internal class Flake(var x: Float, var y: Float, val kind: Int, val size: Float) { var vx = 0f; var vy = 0f; var turn = kind * 40f }

/** Snow globe (v14.9, GlobeTest), in the sticker book: the season swirls around one of her animals. Shaking the phone or stirring with a
 *  finger lifts it all up, then it sinks slowly to whichever side is down. A tap on the animal makes it call; a tap on the wooden foot
 *  brings the next of her stickers. Everything is in globe sizes (1 = its radius), so folding the phone changes nothing. */
internal class GlobeModel(private val friends: List<Critter>, start: Critter? = null, private val sink: SoundSink = GameSound, rnd: Random = Random.Default, private val save: (Critter) -> Unit = {}) {
  companion object {
    const val FLAKES = 90
    /** How fast things may fall, and fly when shaken (globe sizes per second). */
    const val SINK = 0.32f; const val FAST = 3.2f
    /** A jolt this much stronger than holding still counts as a shake (m/s²). */
    const val JOLT = 3.5f
    const val CHIME_GAP = 0.9f
  }
  var t = 0f; private set
  var w = 0f; private set; var h = 0f; private set
  var c = Offset.Zero; private set; var r = 1f; private set
  var foot = Rect.Zero; private set
  private var at = friends.indexOf(start).coerceAtLeast(0)
  val friend get() = friends.getOrElse(at) { Critter.DOG }
  val flakes = List(FLAKES) { i -> val a = rnd.nextFloat() * 6.28f; val d = sqrt(rnd.nextFloat()) * 0.93f; Flake(cos(a) * d, sin(a) * d, i, 0.7f + 0.6f * rnd.nextFloat()) }
  var friendAt = -10f; private set; var talkAt = -10f; private set
  /** Which way is down, eased, at most 1 long. */
  var gx = 0f; private set; var gy = 1f; private set
  private var tx = 0f; private var ty = 1f; private var sx = 0f; private var sy = 9.8f
  private var chimeAt = -10f; private val fingers = HashMap<Long, Offset>()
  /** 0 = all settled, 1 = a real blizzard: how fast things move on average. */
  val storm get() = min(1f, flakes.sumOf { hypot(it.vx, it.vy).toDouble() }.toFloat() / FLAKES / 0.9f)

  fun resize(width: Float, height: Float) {
    if (!(width >= 2f && height >= 2f)) return
    w = width; h = height
    r = min(w * 0.42f, h * 0.37f); c = Offset(w / 2, h * 0.45f)
    foot = Rect(c.x - r * 0.72f, c.y + r * 0.84f, c.x + r * 0.72f, c.y + r * 1.24f)
  }
  /** The phone's gravity on the screen's axes (m/s²), as in the ball pit; a sudden change is a shake. */
  fun tilt(x: Float, y: Float) {
    if (!x.isFinite() || !y.isFinite()) return
    val jx = x - sx; val jy = y - sy; sx += jx * 0.2f; sy += jy * 0.2f
    val g = hypot(sx, sy); if (g > 2.5f) { tx = sx / max(g, 9.8f); ty = sy / max(g, 9.8f) } else { tx = 0f; ty = 1f }   // flat on a table: down is still down
    val j = hypot(jx, jy); if (j > JOLT) swirl(-jx / 9.8f, -jy / 9.8f, min(1f, (j - JOLT) / 12f + 0.25f))
  }
  /** Lifts everything: a push the same way for all, and a swirl of its own for each. */
  fun swirl(px: Float, py: Float, k: Float) {
    for (f in flakes) { val s = if (f.kind % 2 == 0) 1f else -1f
      f.vx += (px * 1.6f + -f.y * s * 1.9f + sin(f.kind * 1.7f)) * k; f.vy += (py * 1.6f + f.x * s * 1.9f - abs(cos(f.kind * 2.3f)) * 1.6f * gy) * k; cap(f) }
    if (t - chimeAt > CHIME_GAP) { chimeAt = t; sink.play(Sfx.twinkle, 0.15f + 0.25f * min(1f, k)); sink.haptic(false) }
  }
  private fun cap(f: Flake) { val s = hypot(f.vx, f.vy); if (s > FAST) { f.vx *= FAST / s; f.vy *= FAST / s } }

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.05f) else 0f; t += dt
    val e = min(1f, dt * 6f); gx += (tx - gx) * e; gy += (ty - gy) * e
    val drag = exp(-dt * 1.5f)
    for (f in flakes) {
      val slow = SINK * (0.6f + 0.4f * f.size)
      f.vx = f.vx * drag + (gx * slow + sin(t * 1.3f + f.kind) * 0.05f) * (1 - drag); f.vy = f.vy * drag + gy * slow * (1 - drag)
      f.x += f.vx * dt; f.y += f.vy * dt; f.turn += (20f + 200f * hypot(f.vx, f.vy)) * dt * (if (f.kind % 2 == 0) 1 else -1)
      // the glass: slide along it, never through; what lies at the bottom is at rest
      val d = hypot(f.x, f.y); val edge = 0.94f - 0.05f * (f.kind % 4)
      if (d > edge) { val nx = f.x / d; val ny = f.y / d; f.x = nx * edge; f.y = ny * edge; val out = f.vx * nx + f.vy * ny; if (out > 0) { f.vx -= out * nx * 1.2f; f.vy -= out * ny * 1.2f }; f.vx *= drag; f.vy *= drag }
    }
  }

  fun down(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || w == 0f) return
    fingers[id] = p
    if (foot.inflate(r * 0.08f).contains(p) && (p - c).getDistance() > r * 0.94f) {
      if (friends.size > 1) { at = (at + 1) % friends.size; save(friend) }
      friendAt = t; sink.animal(friend, 0.8f); talkAt = t; swirl(0f, -1f, 0.6f); return
    }
    if ((p - c).getDistance() > r * 1.1f) return
    if ((p - c - Offset(0f, r * 0.2f)).getDistance() < r * 0.42f && t - talkAt > 0.6f) { talkAt = t; sink.animalTap(friend, 0) }
    swirl(0f, -0.4f, 0.35f)
  }
  fun move(id: Long, p: Offset) {
    val q = fingers[id] ?: return; if (!p.x.isFinite() || !p.y.isFinite()) return
    fingers[id] = p; val d = (p - q) / r; val at = (p - c) / r
    if (at.getDistance() > 1.1f) return
    for (f in flakes) { val near = 1f - hypot(f.x - at.x, f.y - at.y) / 0.55f; if (near > 0f) { f.vx += d.x * near * 9f; f.vy += d.y * near * 9f; cap(f) } }
  }
  fun up(id: Long) { fingers.remove(id) }
}

@Composable
internal fun GlobeScreen(unlocked: Int) {
  val m = remember { val friends = Sticker.entries.take(unlocked).mapNotNull { it.critter }.ifEmpty { listOf(Critter.DOG) }
    GlobeModel(friends, Prefs.sp?.getString("globe", null)?.let { n -> friends.firstOrNull { it.name == n } } ?: friends.last()) { Prefs.sp?.edit()?.putString("globe", it.name)?.apply() } }
  GlobeScreenFor(m, remember { Season.now() })
}

@Composable
internal fun GlobeScreenFor(m: GlobeModel, season: Season?) {
  TiltListener(true) { x, y -> m.tilt(x, y) }
  val time = rememberTicker { dt, _ -> m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat()) }.multiTouch(Unit, onDown = { id, p -> m.down(id, p) }, onMove = { id, p -> m.move(id, p) }, onUp = { m.up(it) })) {
    m.resize(size.width, size.height); drawGlobe(m, time.value, season)
  }
}

private fun DrawScope.drawGlobe(m: GlobeModel, t: Float, season: Season?) {
  val c = m.c; val r = m.r; fun o(x: Float, y: Float) = c + Offset(x * r, y * r)
  val s = season ?: Season.WINTER
  modeBackdrop(Color(0xFFFFE8D6), Color(0xFFE3C9F2), t, calm = true)
  // the table
  drawOval(Color(0xFFB98058).copy(alpha = 0.35f), Offset(c.x - r * 1.5f, m.foot.bottom - r * 0.16f), Size(r * 3f, r * 0.36f))
  clipPath(tmpPath().apply { addOval(Rect(c, r)) }) {
    val (sky, low) = when (s) { Season.WINTER -> Color(0xFF9CC9F2) to Color(0xFFE4F2FF); Season.AUTUMN -> Color(0xFFFFC98F) to Color(0xFFFFEBC9); Season.SPRING -> Color(0xFFBDE7FF) to Color(0xFFFFE9F2); else -> Color(0xFF6C7FD8) to Color(0xFFFFC9A8) }
    drawRect(Brush.verticalGradient(listOf(sky, low), c.y - r, c.y + r), c - Offset(r, r), Size(r * 2, r * 2))
    val ground = when (s) { Season.WINTER -> Color.White; Season.AUTUMN -> Color(0xFFE3B06B); Season.SPRING -> Color(0xFF9AD88A); else -> Color(0xFF7DBB74) }
    drawOval(ground.darken(0.07f), o(-1.35f, 0.32f), Size(r * 1.9f, r * 1.3f)); drawOval(ground, o(-0.7f, 0.42f), Size(r * 2.2f, r * 1.3f))
    // two little trees behind the friend
    for ((x, k) in listOf(-0.62f to 1f, 0.66f to 0.8f)) { val b = o(x, 0.5f)
      drawLine(Color(0xFF9A6A3A), b, b - Offset(0f, r * 0.2f * k), r * 0.06f, StrokeCap.Round)
      val leaf = when (s) { Season.WINTER -> Color(0xFF4FA07E); Season.AUTUMN -> Color(0xFFE8743B); Season.SPRING -> Color(0xFFFFB7D0); else -> Color(0xFF3F8A62) }
      if (s == Season.WINTER) for (i in 0..2) { val y = b.y - r * (0.12f + 0.15f * i) * k; val hw = r * (0.2f - 0.045f * i) * k
        drawPath(tmpPath().apply { moveTo(b.x - hw, y); lineTo(b.x, y - r * 0.24f * k); lineTo(b.x + hw, y); close() }, leaf); drawLine(Color.White, Offset(b.x - hw * 0.8f, y), Offset(b.x + hw * 0.8f, y), r * 0.03f, StrokeCap.Round) }
      else for ((dx, dy, q) in listOf(Triple(-0.1f, -0.26f, 0.13f), Triple(0.1f, -0.27f, 0.13f), Triple(0f, -0.38f, 0.15f))) drawCircle(leaf.lighten(if (dx == 0f) 0.1f else 0f), r * q * k, b + Offset(dx * r * k, dy * r * k)) }
    val since = m.t - m.friendAt; val pop = if (since < 0.6f) 1f + 0.15f * exp(-since * 6f) * sin(since * 22f) else 1f; val talk = m.t - m.talkAt < 1.2f
    drawOval(Pal.shadow.copy(alpha = 0.12f), o(-0.4f, 0.55f), Size(r * 0.8f, r * 0.12f))
    drawCritter(m.friend, o(0f, 0.2f + 0.01f * sin(t * 2f)), r * 0.34f * pop, Offset(sin(t * 0.8f) * 0.6f, -0.3f * m.storm), if ((t % 3.7f) < 0.14f) 1f else 0f, if (talk) 0.5f + 0.5f * abs(sin(t * 12f)) else 0.25f * m.storm)
    for (f in m.flakes) { val p = o(f.x, f.y); val q = r * 0.022f * f.size
      when (s) {
        Season.WINTER -> { drawCircle(Color(0xFF8FB3D9).copy(alpha = 0.33f * min(1f, hypot(f.vx, f.vy) * 4f)), q * 1.25f, p); drawCircle(Color.White, q, p) }   // lying snow has no edge: it's a drift
        Season.AUTUMN -> leaf(p, q * 1.7f, f.turn, listOf(Color(0xFFE8743B), Color(0xFFD94F30), Color(0xFFF2B134), Color(0xFFB5651D))[f.kind % 4])
        Season.SPRING -> rotate(f.turn, p) { drawOval(listOf(Color(0xFFFF9DC0), Color(0xFFFFD6E4), Color.White)[f.kind % 3], p - Offset(q * 1.5f, q * 0.9f), Size(q * 3f, q * 1.8f)) }
        Season.SUMMER -> { drawCircle(Color(0x44FFF3A8), q * 2.4f, p); drawStar(p, q * 1.3f, Color(0xFFFFE680).copy(alpha = 0.6f + 0.4f * sin(t * 4f + f.kind)), f.turn) }
      } }
    drawCircle(softRadial(listOf(Color.Transparent, Color.Transparent, Color(0x33304A7A)), c, r), r, c)
  }
  // glass
  drawCircle(Color.White.copy(alpha = 0.75f), r, c, style = Stroke(r * 0.028f))
  drawArc(Color.White.copy(alpha = 0.6f), 195f, 60f, false, o(-0.86f, -0.86f), Size(r * 1.72f, r * 1.72f), style = Stroke(r * 0.055f, cap = StrokeCap.Round))
  drawCircle(Color.White.copy(alpha = 0.6f), r * 0.035f, o(-0.3f, -0.8f))
  // the wooden foot, with a paw that says "press me"
  val f = m.foot; val rad = CornerRadius(r * 0.12f)
  drawRoundRect(Pal.shadow.copy(alpha = 0.18f), f.topLeft + Offset(0f, r * 0.05f), f.size, rad)
  drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFD08A58), Color(0xFF9C5F38)), f.top, f.bottom), f.topLeft, f.size, rad)
  drawRoundRect(Color(0xFFE9B07F), f.topLeft + Offset(r * 0.06f, r * 0.05f), Size(f.width - r * 0.12f, r * 0.05f), CornerRadius(r * 0.03f))
  val p = f.center + Offset(0f, r * 0.05f); val ink = Color(0xFFFFE9CF)
  drawOval(ink, p - Offset(r * 0.075f, r * 0.03f), Size(r * 0.15f, r * 0.115f)); for (i in -1..1) drawCircle(ink, r * 0.032f, p + Offset(i * r * 0.07f, -r * (0.07f - 0.02f * abs(i))))
}

/** The button for it in the book: a tiny globe. */
internal fun DrawScope.drawGlobeButton(t: Float) {
  val r = size.minDimension * 0.36f; val c = Offset(size.width / 2, size.height * 0.45f)
  drawRoundRect(Color(0xFFB87446), c + Offset(-r * 0.75f, r * 0.7f), Size(r * 1.5f, r * 0.55f), CornerRadius(r * 0.18f))
  drawCircle(Color(0xFFA9D3F5), r, c); drawOval(Color.White, c + Offset(-r * 0.8f, r * 0.3f), Size(r * 1.6f, r * 0.6f))
  drawCritter(Critter.CAT, c + Offset(0f, r * 0.12f), r * 0.4f, Offset.Zero, 0f, 0f)
  for (i in 0 until 7) drawCircle(Color.White, r * 0.08f, c + Offset(sin(i * 2.1f + t * 0.6f) * r * 0.75f, ((i * 0.31f + t * 0.12f) % 1f * 1.5f - 0.8f) * r))
  drawCircle(Color.White, r, c, style = Stroke(r * 0.1f))
}
