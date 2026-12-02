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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.*
import kotlin.random.Random

/** One toy block. While [falling] it drops into its [slot] on the tower; while [loose] it tumbles after a knock-over. */
internal class Block(var x: Float, var y: Float, val color: Color, val symbol: Int, val slot: Int, val born: Float) {
  var vy = 0f; var vx = 0f; var rot = 0f; var vrot = 0f; var g = 0f
  var falling = true; var loose = false; var landedAt = -10f
}

/** Block tower for an 18-month-old: every tap drops a big bright block onto the tower in the middle, with a xylophone note that climbs
 *  as it grows. When the tower is [height] blocks tall, or she taps the tower (3+ blocks), it tumbles down with a clatter, a giggle and
 *  the friend on top calling out; then the floor clears and she builds again. Knocking it down is the reward: nothing to win or lose. */
internal class BlocksModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  companion object {
    const val SIZE = 0.13f; const val MAX_HEIGHT = 8; const val KNOCK_MIN = 3
    /** Every drop takes [DROP_SECS] from above the screen to its slot, on any screen; a knocked block falls with [TUMBLE_G] (sizes/s²). */
    const val DROP_SECS = 0.5f; const val TUMBLE_G = 12f; const val CLEAR_AFTER = 2.6f; const val CLATTER_GAP = 0.09f; const val IDLE_HINT = 6f
  }
  val tower = ArrayList<Block>(MAX_HEIGHT); val loose = ArrayList<Block>(MAX_HEIGHT)
  val parts = Particles(220)
  var w = 1f; var h = 1f; var t = 0f; var lastTouch = 0f
  /** Taps that came while a block was still dropping: they drop as soon as it lands, so no tap is lost (at most 2 wait). */
  var queued = 0; private set
  var toppledAt = -10f; private set
  var rounds = 0; private set
  /** The friend riding the top block; a new one each round. */
  var friend: Critter = Critter.entries[rnd.nextInt(Critter.entries.size)]; private set
  private var colorIdx = rnd.nextInt(Pal.vivid.size); private var lastClatter = -10f

  fun size() = min(w, h) * SIZE
  fun floor() = h * 0.9f
  /** How tall the tower may get on this screen: [MAX_HEIGHT], fewer on a short screen so the top block and friend stay on screen. */
  fun height() = ((floor() - h * 0.12f - size() * 0.9f) / size()).toInt().coerceIn(KNOCK_MIN, MAX_HEIGHT)
  fun towerX() = w * 0.5f
  fun slotY(slot: Int) = floor() - size() * (slot + 0.5f)
  fun falling() = tower.lastOrNull()?.falling == true
  /** The tower's outline (for a tap that knocks it over). */
  fun towerRect(): Rect = Rect(towerX() - size() * 0.75f, slotY(tower.size - 1) - size() * 0.8f, towerX() + size() * 0.75f, floor())

  fun tap(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || w < 2f || h < 2f) return
    lastTouch = t
    val landed = tower.count { !it.falling }
    if (landed >= KNOCK_MIN && !falling() && towerRect().contains(p)) { topple(if (p.x < towerX()) 1f else -1f); return }
    val hit = loose.firstOrNull { hypot(it.x - p.x, it.y - p.y) < size() * 0.8f }
    if (hit != null) { hit.vy = -size() * 6f; hit.vx += (hit.x - p.x).sign * size() * 2f; hit.vrot += 400f; sink.play(Sfx.boings[2], 0.35f); sink.haptic(); return }
    parts.burst(p.x, p.y, 6, kind = 1, speed = size() * 3f, size = size() * 0.1f)
    if (falling() || tower.size >= height()) { if (queued < 2 && tower.size + queued < height()) queued++; sink.haptic(); return }
    drop()
  }

  private fun drop() {
    val s = size(); colorIdx = (colorIdx + 1 + rnd.nextInt(2)) % Pal.vivid.size
    val b = Block(towerX() + (rnd.nextFloat() - 0.5f) * s * 0.16f, -s, Pal.vivid[colorIdx], tower.size % 3, tower.size, t)
    val v0 = s * 2f; val dist = slotY(b.slot) - b.y
    b.vy = v0; b.g = (2f * (dist - v0 * DROP_SECS) / (DROP_SECS * DROP_SECS)).coerceAtLeast(0f); tower += b
    sink.play(Sfx.swish, 0.2f); sink.haptic()
  }

  private fun land(b: Block) {
    b.falling = false; b.y = slotY(b.slot); b.landedAt = t; b.vy = 0f
    sink.play(Sfx.comboNotes[b.slot.coerceIn(0, Sfx.comboNotes.size - 1)], 0.5f); sink.play(Sfx.boings[1], 0.18f)
    parts.burst(b.x, b.y + size() * 0.5f, 8, listOf(Color.White, b.color.lighten(0.4f)), kind = 0, speed = size() * 2.5f, size = size() * 0.06f, up = 0f, decay = 2f)
    if (tower.size >= height()) topple(if (rnd.nextBoolean()) 1f else -1f)
    else if (queued > 0) { queued--; drop() }
  }

  /** Knock it over toward [dir]: higher blocks fly further; the friend calls out; the floor clears [CLEAR_AFTER] s later. */
  private fun topple(dir: Float) {
    val s = size(); queued = 0
    for (b in tower) { b.falling = false; b.loose = true
      val lift = (b.slot + 1f) / MAX_HEIGHT
      b.vx = dir * s * (2.5f + 6f * lift) * (0.8f + rnd.nextFloat() * 0.4f); b.vy = -s * (1.5f + 3f * lift); b.vrot = dir * (120f + 260f * lift) }
    loose.clear(); loose += tower; tower.clear()
    toppledAt = t; rounds++
    sink.play(Sfx.giggle, 0.45f); sink.animal(friend, 0.9f, 250); sink.haptic(true)
    friend = Critter.entries[(Critter.entries.indexOf(friend) + 1 + rnd.nextInt(Critter.entries.size - 1)) % Critter.entries.size]
  }

  fun step(dtIn: Float) {
    if (w < 2f || h < 2f) return
    val dt = if (dtIn.isNaN()) 0f else dtIn.coerceIn(0f, 0.05f); val s = size()
    tower.lastOrNull()?.takeIf { it.falling }?.let { b -> b.vy += b.g * dt; b.y += b.vy * dt; if (b.y >= slotY(b.slot)) land(b) }   // only the top one ever falls
    for (b in loose) {
      b.vy += TUMBLE_G * s * dt; b.x += b.vx * dt; b.y += b.vy * dt; b.rot += b.vrot * dt
      val half = s * 0.5f
      if (b.y > floor() - half) { b.y = floor() - half
        if (b.vy > s * 1.2f) { clatter(b); b.vy = -b.vy * 0.35f; b.vrot *= 0.6f } else { b.vy = 0f; b.vrot *= 0.85f }
        b.vx *= (1f - 3f * dt).coerceAtLeast(0f) }
      if (b.x < half) { b.x = half; b.vx = abs(b.vx) * 0.5f }; if (b.x > w - half) { b.x = w - half; b.vx = -abs(b.vx) * 0.5f }
      if (!b.x.isFinite() || !b.y.isFinite()) { b.x = towerX(); b.y = floor() - half; b.vx = 0f; b.vy = 0f }
    }
    if (loose.isNotEmpty() && t - toppledAt > CLEAR_AFTER) loose.clear()
    parts.step(dt)
  }

  private fun clatter(b: Block) {
    if (t - lastClatter < CLATTER_GAP) return
    lastClatter = t; sink.play(Sfx.boings[(b.slot % 3) + 1], 0.3f)
  }
}

private fun DrawScope.drawBlock(b: Block, s: Float, t: Float, alpha: Float = 1f) {
  val c = Offset(b.x, b.y); val st = t - b.landedAt
  val sq = if (st in 0f..0.3f) 0.14f * exp(-st * 10f) * cos(st * 30f) else 0f
  scale(1 + sq, 1 - sq, Offset(c.x, c.y + s / 2)) { rotate(b.rot, c) {
    val tl = c - Offset(s / 2, s / 2); val cr = CornerRadius(s * 0.16f)
    drawRoundRect(b.color.darken(0.25f).copy(alpha = alpha), tl + Offset(0f, s * 0.06f), Size(s, s), cr)
    drawRoundRect(Brush.verticalGradient(listOf(b.color.lighten(0.3f), b.color), tl.y, tl.y + s), tl, Size(s, s), cr, alpha = alpha)
    drawRoundRect(Color.White.copy(alpha = 0.35f * alpha), tl + Offset(s * 0.1f, s * 0.08f), Size(s * 0.8f, s * 0.16f), CornerRadius(s * 0.08f))
    val sc = Color.White.copy(alpha = 0.92f * alpha)
    when (b.symbol) { 0 -> drawStar(c, s * 0.27f, sc); 1 -> drawHeart(c, s * 0.2f, sc); else -> drawCircle(sc, s * 0.2f, c) }
  } }
}

@Composable
fun BlocksScreen() {
  val m = remember { BlocksModel() }
  val time = rememberTicker { dt, t -> m.t = t; m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.w = it.width.toFloat(); m.h = it.height.toFloat() }.multiTouch(Unit, onDown = { _, p -> m.tap(p) })) {
    val t = time.value; m.w = size.width; m.h = size.height; val s = m.size(); val fl = m.floor()
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFFF3D6), Color(0xFFFFE2EC)), 0f, fl))
    drawRect(Brush.verticalGradient(listOf(Color(0xFFE9B98A), Color(0xFFD69E6E)), fl, size.height), Offset(0f, fl), Size(size.width, size.height - fl))
    for (i in 0..8) drawLine(Color(0xFFC98E5E), Offset(size.width * i / 8f, fl), Offset(size.width * i / 8f, size.height), s * 0.02f)
    // a soft rug under the tower
    drawOval(Color(0xFF9FD8F5).copy(alpha = 0.55f), Offset(m.towerX() - s * 1.5f, fl - s * 0.12f), Size(s * 3f, s * 0.4f))
    for (b in m.tower) drawBlock(b, s, t)
    val fade = ((BlocksModel.CLEAR_AFTER - (t - m.toppledAt)) / 0.5f).coerceIn(0f, 1f)
    for (b in m.loose) drawBlock(b, s, t, fade)
    // the friend rides on top, bobbing; after a tumble it waits on the rug for the next tower
    val top = m.tower.lastOrNull { !it.falling }
    val fc = if (top != null) Offset(top.x, top.y - s * 0.95f) else Offset(m.towerX(), fl - s * 0.55f)
    if (m.loose.isEmpty() || top != null) drawCritter(m.friend, fc + Offset(0f, sin(t * 3f) * s * 0.04f), s * 0.42f, Offset(0f, 0.2f), 0f, if (top != null && t - top.landedAt < 0.4f) 0.8f else 0.15f)
    m.parts.draw(this)
    if (t - m.lastTouch > BlocksModel.IDLE_HINT) drawHand(Offset(m.towerX() + s * 1.4f, fl - s * 2f), s * 0.45f, abs(sin(t * 3f)))
  }
}
