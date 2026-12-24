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

/** One toy block. While [falling] it drops into its [slot] on the tower; while [loose] it sits or slides on the floor. */
internal class Block(var x: Float, var y: Float, val color: Color, val symbol: Int, var slot: Int, val born: Float) {
  var vy = 0f; var vx = 0f; var rot = 0f; var vrot = 0f; var g = 0f
  var falling = true; var loose = false; var landedAt = -10f; var fadeAt = -10f
  fun fading() = fadeAt >= 0f
  fun fade(t: Float) = if (!fading()) 1f else (1f - (t - fadeAt) / BlocksModel.FADE_SECS).coerceIn(0f, 1f)
}

/** Block tower for an 18-month-old: a tap on empty space drops a bright block onto the tower, with a xylophone note that climbs
 *  as it grows. A tap or a sideways swipe on a tower of 2+ knocks it over (giggle + the friend's call). After a tumble the
 *  blocks stay on the floor so she can drag, fling and restack them; a new tap still drops a fresh block. At about 12 the
 *  oldest loose block fades away. Knocking it down is the reward: nothing to win or lose. */
internal class BlocksModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  companion object {
    const val SIZE = 0.13f; const val MAX_HEIGHT = 8; const val KNOCK_MIN = 2; const val MAX_BLOCKS = 12
    /** Every drop takes [DROP_SECS] from above the screen to its slot, on any screen; a knocked block falls with [TUMBLE_G] (sizes/s²). */
    const val DROP_SECS = 0.5f; const val TUMBLE_G = 12f; const val FADE_SECS = 0.7f; const val CLATTER_GAP = 0.09f; const val IDLE_HINT = 6f
    const val SWIPE = 0.12f
  }
  val tower = ArrayList<Block>(MAX_HEIGHT); val loose = ArrayList<Block>(MAX_BLOCKS)
  val parts = Particles(220)
  var w = 1f; var h = 1f; var t = 0f; var lastTouch = 0f
  /** Taps that came while a block was still dropping: they drop as soon as it lands, so no tap is lost (at most 2 wait). */
  var queued = 0; private set
  var toppledAt = -10f; private set
  var rounds = 0; private set
  /** The friend riding the top block; a new one each round. */
  var friend: Critter = Critter.entries[rnd.nextInt(Critter.entries.size)]; private set
  /** The loose block currently being dragged, if any. */
  var held: Block? = null; private set
  private var colorIdx = rnd.nextInt(Pal.vivid.size); private var lastClatter = -10f
  private var heldId = -1L; private var lastMoveT = 0f
  private val downAt = HashMap<Long, Offset>(); private val lastPos = HashMap<Long, Offset>()
  /** Touches that landed next to a 2+ tower and are waiting to see if they become a swipe. */
  private val pending = HashSet<Long>()

  fun size() = min(w, h) * SIZE
  fun floor() = h * 0.9f
  /** How tall the tower may get on this screen: [MAX_HEIGHT], fewer on a short screen so the top block and friend stay on screen. */
  fun height() = ((floor() - h * 0.12f - size() * 0.9f) / size()).toInt().coerceIn(KNOCK_MIN, MAX_HEIGHT)
  fun towerX() = w * 0.5f
  fun slotY(slot: Int) = floor() - size() * (slot + 0.5f)
  fun falling() = tower.lastOrNull()?.falling == true
  fun live() = tower.size + loose.count { !it.fading() }
  /** The tower's outline (for a tap that knocks it over). */
  fun towerRect(): Rect {
    if (tower.isEmpty()) return Rect.Zero
    return Rect(towerX() - size() * 0.75f, slotY(tower.size - 1) - size() * 0.8f, towerX() + size() * 0.75f, floor())
  }
  private fun nearTower(p: Offset) = tower.isNotEmpty() && towerRect().inflate(size()).contains(p)
  private fun crossesTower(a: Offset, b: Offset): Boolean {
    for (i in 1..4) { val u = i / 5f; if (nearTower(Offset(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * u))) return true }
    return false
  }

  /** A tap: grab a loose block, knock a 2+ tower, or drop a new block onto empty space. */
  fun tap(p: Offset) { down(1L, p); up(1L) }

  fun down(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || w < 2f || h < 2f) return
    lastTouch = t; downAt[id] = p; lastPos[id] = p; lastMoveT = t
    if (held != null) return
    if (PlayOptions.adaptive) {
      val chip = choices.indices.firstOrNull { (p - sample(it)).getDistance() < size() * 0.56f }
      if (chip != null) {
        downAt.remove(id); lastPos.remove(id)
        if (!falling()) { selected = choices[chip]; dropOrQueue() }
        return
      }
    }
    val grabR = size() * 0.85f
    val grab = loose.filter { !it.fading() }.minByOrNull { hypot(it.x - p.x, it.y - p.y) }?.takeIf { hypot(it.x - p.x, it.y - p.y) < grabR }
    if (grab != null) { held = grab; heldId = id; grab.vx = 0f; grab.vy = 0f; grab.vrot = 0f; sink.haptic(); return }
    val landed = tower.count { !it.falling }
    if (landed >= KNOCK_MIN && !falling() && towerRect().contains(p)) { topple(if (p.x < towerX()) 1f else -1f); downAt.remove(id); return }
    // a touch next to a 2+ tower might become a swipe; wait for move/up before dropping
    if (landed >= KNOCK_MIN && !falling() && nearTower(p)) { pending += id; return }
    dropOrQueue()
  }

  fun move(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t
    val dt = (t - lastMoveT).coerceIn(1f / 240f, 0.05f)
    val b = held
    if (b != null && id == heldId) {
      b.vx = (p.x - b.x) / dt; b.vy = (p.y - b.y) / dt
      val half = size() * 0.5f
      b.x = p.x.coerceIn(half, w - half); b.y = p.y.coerceIn(half, floor() - half)
      b.rot *= (1f - 8f * dt).coerceAtLeast(0f)
    } else maybeSwipe(id, p)
    lastPos[id] = p; lastMoveT = t
  }

  fun up(id: Long) {
    val p = lastPos[id]
    val b = held
    if (b != null && id == heldId) {
      held = null; heldId = -1L; downAt.remove(id); lastPos.remove(id); pending.remove(id)
      if (t - lastMoveT > 0.12f) { b.vx = 0f; b.vy = 0f }
      val maxV = size() * 14f; val sp = hypot(b.vx, b.vy)
      if (sp > maxV) { b.vx *= maxV / sp; b.vy *= maxV / sp }
      tryRestack(b, released = true); return
    }
    if (p != null) maybeSwipe(id, p)
    pending.remove(id); downAt.remove(id); lastPos.remove(id)
  }

  private fun maybeSwipe(id: Long, p: Offset) {
    val a = downAt[id] ?: return
    val landed = tower.count { !it.falling }
    if (landed < KNOCK_MIN || falling()) return
    val dx = p.x - a.x; val dy = p.y - a.y
    if (abs(dx) > w * SWIPE && abs(dx) > abs(dy) * 1.5f && (nearTower(a) || nearTower(p) || crossesTower(a, p))) {
      topple(dx.sign); downAt.remove(id); pending.remove(id)
    }
  }

  private fun dropOrQueue() {
    parts.burst(lastPos.values.lastOrNull()?.x ?: towerX(), lastPos.values.lastOrNull()?.y ?: h * 0.3f, 6, kind = 1, speed = size() * 3f, size = size() * 0.1f)
    if (falling() || tower.size >= height()) { if (queued < 2 && tower.size + queued < height()) queued++; sink.haptic(); return }
    drop()
  }

  private fun drop() {
    makeRoom(); val s = size(); colorIdx = (colorIdx + 1 + rnd.nextInt(2)) % Pal.vivid.size
    val b = Block(towerX() + (rnd.nextFloat() - 0.5f) * s * 0.16f, -s, selected ?: Pal.vivid[colorIdx], tower.size % 3, tower.size, t)
    selected = null
    val v0 = s * 2f; val dist = slotY(b.slot) - b.y
    b.vy = v0; b.g = (2f * (dist - v0 * DROP_SECS) / (DROP_SECS * DROP_SECS)).coerceAtLeast(0f); tower += b
    sink.play(Sfx.swish, 0.2f); sink.haptic()
  }

  /** Fade the oldest loose block (not the one in her hand) so a new one can arrive without going past [MAX_BLOCKS]. */
  private fun makeRoom() {
    if (live() < MAX_BLOCKS) return
    val victim = loose.filter { it !== held && !it.fading() }.minByOrNull { it.born } ?: return
    victim.fadeAt = t
  }

  var goal = 2
  val choices = listOf(Pal.coral, Pal.sky, Pal.sun)
  private var selected: Color? = null
  fun template(slot: Int) = choices[(rounds + slot * 2) % choices.size]
  fun sample(i: Int) = Offset(w * 0.13f, h * 0.42f + size() * 1.14f * i)
  private fun land(b: Block) {
    if (tower.size == goal) {
      if (sink === GameSound) Finds.award?.invoke("tower")
      if (PlayOptions.adaptive && tower.indices.all { tower[it].color == template(it) }) {
        sink.play(Sfx.twinkle, 0.4f); goal = min(goal + 1, height())
      }
    }
    b.falling = false; b.y = slotY(b.slot); b.x = towerX(); b.vx = 0f; b.vy = 0f; b.rot = 0f; b.vrot = 0f; b.landedAt = t
    sink.play(Sfx.comboNotes[b.slot.coerceIn(0, Sfx.comboNotes.size - 1)], 0.5f); sink.play(Sfx.boings[1], 0.18f)
    parts.burst(b.x, b.y + size() * 0.5f, 8, listOf(Color.White, b.color.lighten(0.4f)), kind = 0, speed = size() * 2.5f, size = size() * 0.06f, up = 0f, decay = 2f)
    if (tower.size >= height()) topple(if (rnd.nextBoolean()) 1f else -1f)
    else if (queued > 0) { queued--; drop() }
  }

  /** Knock it over toward [dir]: higher blocks fly further; the friend calls out; the blocks stay on the floor to play with. */
  private fun topple(dir: Float) {
    val s = size(); queued = 0
    for (b in tower) { b.falling = false; b.loose = true
      val lift = (b.slot + 1f) / MAX_HEIGHT
      b.vx = dir * s * (2.5f + 6f * lift) * (0.8f + rnd.nextFloat() * 0.4f); b.vy = -s * (1.5f + 3f * lift); b.vrot = dir * (120f + 260f * lift) }
    loose += tower; tower.clear()
    toppledAt = t; rounds++
    sink.play(Sfx.giggle, 0.45f); sink.animal(friend, 0.9f, 250); sink.haptic(true)
    friend = Critter.entries[(Critter.entries.indexOf(friend) + 1 + rnd.nextInt(Critter.entries.size - 1)) % Critter.entries.size]
  }

  /** A released or slowly falling loose block that is over the tower drops into the next slot. */
  private fun tryRestack(b: Block, released: Boolean): Boolean {
    if (b.fading() || b !in loose || falling() || tower.size >= height()) return false
    val s = size(); val ty = slotY(tower.size)
    if (abs(b.x - towerX()) >= s * 0.75f || b.y > ty + s * 0.3f) return false
    if (!released || hypot(b.vx, b.vy) > s * 3.5f) return false   // only a careful drop, not a fling or a tumble
    loose.remove(b); b.loose = false; b.slot = tower.size; b.vx = 0f; b.vrot = 0f; b.rot = 0f
    val dist = ty - b.y
    if (dist <= 1f) { b.y = ty; b.falling = false; b.g = 0f; tower += b; land(b) }
    else { val v0 = s * 2f; b.vy = v0; b.g = (2f * (dist - v0 * DROP_SECS) / (DROP_SECS * DROP_SECS)).coerceAtLeast(0f); b.falling = true; tower += b }
    return true
  }

  private val fold = FoldWatch()
  /** Folded or unfolded: the tower stands on the new floor, the rest keeps its place. Too tall for this screen now? It tumbles. */
  private fun moved(kx: Float, ky: Float, km: Float) {
    goal = min(goal, height()); queued = 0
    for (b in tower) { b.x = towerX()
      if (!b.falling) b.y = slotY(b.slot)
      else { b.y = min(b.y * ky, slotY(b.slot)); b.vy = size() * 2f
        b.g = (2f * (slotY(b.slot) - b.y - b.vy * DROP_SECS) / (DROP_SECS * DROP_SECS)).coerceAtLeast(0f) } }
    val oldFloor = floor() / ky
    for (b in loose) { b.x *= kx; b.y = floor() - (oldFloor - b.y) * km; b.vx *= km; b.vy *= km }
    if (tower.size >= height() && !falling()) topple(if (rnd.nextBoolean()) 1f else -1f)
  }

  fun step(dtIn: Float) {
    if (w < 2f || h < 2f) return
    fold.check(w, h, ::moved)
    val dt = if (dtIn.isNaN()) 0f else dtIn.coerceIn(0f, 0.05f); val s = size(); val half = s * 0.5f
    tower.lastOrNull()?.takeIf { it.falling }?.let { b -> b.vy += b.g * dt; b.y += b.vy * dt; if (b.y >= slotY(b.slot)) land(b) }
    val gone = ArrayList<Block>(2)
    for (b in loose) {
      if (b === held) continue
      if (b.fading() && t - b.fadeAt >= FADE_SECS) { gone += b; continue }
      b.vy += TUMBLE_G * s * dt; b.x += b.vx * dt; b.y += b.vy * dt; b.rot += b.vrot * dt
      if (b.y > floor() - half) { b.y = floor() - half
        if (b.vy > s * 1.2f) { clatter(b); b.vy = -b.vy * 0.35f; b.vrot *= 0.6f } else { b.vy = 0f; b.vrot *= 0.85f }
        b.vx *= (1f - 3f * dt).coerceAtLeast(0f)
        if (hypot(b.vx, b.vy) < s * 0.15f) { b.vx = 0f; b.vy = 0f; b.vrot *= 0.7f; b.rot *= (1f - 6f * dt).coerceAtLeast(0f) } }
      if (b.x < half) { b.x = half; b.vx = abs(b.vx) * 0.5f }; if (b.x > w - half) { b.x = w - half; b.vx = -abs(b.vx) * 0.5f }
      if (!b.x.isFinite() || !b.y.isFinite()) { b.x = towerX(); b.y = floor() - half; b.vx = 0f; b.vy = 0f }
    }
    loose.removeAll(gone)
    separate(dt)
    parts.step(dt)
  }

  /** Keep loose blocks (and the tower) from overlapping; a light bounce when they bump. */
  private fun separate(dt: Float) {
    val s = size(); val minD = s * 0.98f; val half = s * 0.5f
    val blocks = loose.filter { it !== held }
    for (i in blocks.indices) for (j in i + 1 until blocks.size) {
      val a = blocks[i]; val b = blocks[j]; val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy)
      if (d < 1e-3f) { a.x -= half * 0.2f; b.x += half * 0.2f; continue }
      if (d >= minD) continue
      val nx = dx / d; val ny = dy / d; val push = (minD - d) / 2f
      a.x -= nx * push; a.y -= ny * push; b.x += nx * push; b.y += ny * push
      val vn = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny
      if (vn < 0f) { val imp = vn * 0.65f; a.vx += imp * nx; a.vy += imp * ny; b.vx -= imp * nx; b.vy -= imp * ny }
    }
    for (b in blocks) for (tb in tower) {
      if (tb.falling) continue
      val dx = b.x - tb.x; val dy = b.y - tb.y; val d = hypot(dx, dy)
      if (d < 1e-3f) { b.x += half; continue }
      if (d >= minD) continue
      val nx = dx / d; val ny = dy / d
      b.x += nx * (minD - d); b.y += ny * (minD - d)
      val vn = b.vx * nx + b.vy * ny; if (vn < 0f) { b.vx -= vn * 1.3f * nx; b.vy -= vn * 1.3f * ny }
    }
    for (b in blocks) {
      if (b.y > floor() - half) b.y = floor() - half
      if (b.x < half) b.x = half; if (b.x > w - half) b.x = w - half
    }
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
fun BlocksScreen() = BlocksScreenFor(remember { BlocksModel() })

@Composable
internal fun BlocksScreenFor(m: BlocksModel, season: Season? = Season.now()) {
  val time = rememberTicker { dt, t -> m.t = t; m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.w = it.width.toFloat(); m.h = it.height.toFloat() }.multiTouch(Unit, onDown = { id, p -> m.down(id, p) }, onMove = { id, p -> m.move(id, p) }, onUp = { m.up(it) })) {
    val t = time.value; m.w = size.width; m.h = size.height; val s = m.size(); val fl = m.floor()
    modeBackdrop(Color(0xFFFFF3D6), Color(0xFFFFE2EC), t)   // v14 house backdrop; the wooden floor still goes on top
    drawRect(Brush.verticalGradient(listOf(Color(0xFFE9B98A), Color(0xFFD69E6E)), fl, size.height), Offset(0f, fl), Size(size.width, size.height - fl))
    for (i in 0..8) drawLine(Color(0xFFC98E5E), Offset(size.width * i / 8f, fl), Offset(size.width * i / 8f, size.height), s * 0.02f)
    season?.let { blocksSeason(it, t, fl) }
    // a soft rug under the tower
    drawOval(Color(0xFF9FD8F5).copy(alpha = 0.55f), Offset(m.towerX() - s * 1.5f, fl - s * 0.12f), Size(s * 3f, s * 0.4f))
    if (PlayOptions.adaptive) for (i in m.choices.indices) {
      val c = m.sample(i)
      drawCircle(Color.White, s * 0.5f, c)
      drawCircle(m.choices[i], s * 0.43f, c)
      if (m.tower.size < m.goal && m.choices[i] == m.template(m.tower.size))
        drawStar(c, s * 0.23f, Color.White)
    }
    if (PlayOptions.adaptive) for (j in 0 until min(m.goal, m.height())) {
      val p = Offset(size.width * 0.82f, fl - (j + 0.5f) * s * 0.65f)
      val color = m.template(j)
      drawRoundRect(color, p - Offset(s * 0.29f, s * 0.29f), Size(s * 0.58f, s * 0.58f), androidx.compose.ui.geometry.CornerRadius(s * 0.09f))
      if (m.tower.getOrNull(j)?.color == color) drawStar(p, s * 0.19f, Color.White)
    }
    for (b in m.tower) drawBlock(b, s, t)
    val held = m.held
    for (b in m.loose) if (b !== held) drawBlock(b, s, t, b.fade(t))
    if (held != null) drawBlock(held, s, t)
    // the friend rides on top, bobbing; when the tower is empty it waits on the rug
    val top = m.tower.lastOrNull { !it.falling }
    val fc = if (top != null) Offset(top.x, top.y - s * 0.95f) else Offset(m.towerX(), fl - s * 0.55f)
    drawCritter(m.friend, fc + Offset(0f, sin(t * 3f) * s * 0.04f), s * 0.42f, Offset(0f, 0.2f), 0f, if (top != null && t - top.landedAt < 0.4f) 0.8f else 0.15f)
    m.parts.draw(this)
    if (t - m.lastTouch > BlocksModel.IDLE_HINT) drawHand(Offset(m.towerX() + s * 1.4f, fl - s * 2f), s * 0.45f, abs(sin(t * 3f)))
  }
}
