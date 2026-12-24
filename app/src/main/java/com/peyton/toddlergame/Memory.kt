package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.*
import kotlin.random.Random

/** One closed box and who is inside. */
internal class SoundBox(val friend: Critter, val color: Color) { var tapAt = -10f; var openAt: Float? = null; var hintAt = -10f }

/** Sound memory (v16, MemoryTest): closed boxes that make a sound when tapped. Two of them hide the same friend: tap one after the other and
 *  both spring open. There is no wrong tap, a box simply says who is in it, and nothing closes again. First two boxes, then three (one
 *  lives alone and comes out when the others have), then two pairs, and three pairs for older children. */
internal class MemoryModel(private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default) {
  companion object {
    val FRIENDS = listOf(Critter.DOG, Critter.CAT, Critter.COW, Critter.FROG, Critter.LION, Critter.DUCK, Critter.HORSE, Critter.SHEEP, Critter.ROOSTER, Critter.OWL, Critter.DONKEY, Critter.PIG, Critter.ELEPHANT, Critter.MONKEY)
    const val PARTY = 3.4f; const val ALONE = 1.3f; const val IDLE = 8f; const val MAX_IDLE = 3; const val OPEN = 0.35f; const val PAUSE = 0.12f
  }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  var round = 0; private set; var roundAt = 0f; private set
  var boxes: List<SoundBox> = emptyList(); private set
  var rects: List<Rect> = emptyList(); private set
  /** The box she tapped last: the next one is compared with it. */
  var last = -1; private set
  var doneAt: Float? = null; private set
  private var aloneAt: Float? = null; private var taps = 0; private var idle = 0; private var lastTouch = 0f; private var corner = 0f
  private val bag = Bag(FRIENDS, rnd); private val guide = Guide()
  val parts = Particles(200); internal val tune = TuneBits(sink)

  fun count(): Int = if (PlayOptions.adaptive) Ages.most(2 + guide.level.coerceAtMost(2)) else Ages.steps(round, 2, 2, 4).let { if (Ages.extra(round) > 0) 6 else it }
  fun resize(width: Float, height: Float, home: Float = 0f) {
    if (!(width >= 2f && height >= 2f) || (width == w && height == h && home == corner)) return
    w = width; h = height; corner = home
    if (boxes.isEmpty()) deal() else lay()
  }
  private fun lay() { rects = Layout.clearOfHome(w, h, corner) { a, b -> val n = boxes.size; if (n == 4) Layout.grid(2, a, b / 2, min(w, h) * 0.09f, square = true, tidy = true).let { r -> if (b > a) r + r.map { it.translate(0f, b / 2) } else Layout.grid(n, a, b, min(w, h) * 0.09f, square = true, tidy = true) } else Layout.grid(n, a, b, min(w, h) * 0.09f, square = true, tidy = true) }.map { Rect(it.center, min(it.width / 2, min(w, h) * 0.24f)) } }
  private fun deal() {
    val n = count(); val pairs = n / 2; val who = ArrayList<Critter>(); repeat(pairs + n % 2) { who += bag.next(who) }
    val inside = (who.take(pairs).flatMap { listOf(it, it) } + who.drop(pairs)).shuffled(rnd); val cols = Pal.vivid.shuffled(rnd)
    boxes = inside.mapIndexed { i, k -> SoundBox(k, cols[i]) }
    lay(); last = -1; doneAt = null; aloneAt = null; taps = 0; idle = 0; roundAt = t; lastTouch = t
  }
  private fun closed() = boxes.filter { it.openAt == null }
  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt); tune.step(dt)
    if (boxes.isEmpty()) return
    aloneAt?.let { if (t >= it) { aloneAt = null; closed().forEach { b -> open(b); sink.animal(b.friend, 0.9f) }; done() } }
    doneAt?.let { if (t - it >= PARTY) { round++; deal() } }
    if (doneAt == null && aloneAt == null && idle < MAX_IDLE && t - lastTouch > IDLE) { idle++; lastTouch = t; closed().filter { boxes.indexOf(it) != last }.randomOrNull(rnd)?.let { it.hintAt = t; sink.play(Sfx.boings[1], 0.2f) } }
  }
  private fun open(b: SoundBox) { b.openAt = t; val r = rects[boxes.indexOf(b)]; parts.burst(r.center.x, r.top, 12, kind = 1, speed = r.width * 2f, size = r.width * 0.06f, up = r.width, decay = 0.9f) }
  private fun done() { doneAt = t; guide.hit(taps <= boxes.size + 2); tune.next(); if (sink === GameSound) Finds.award?.invoke("memory") }
  fun at(p: Offset): Int = rects.indices.minByOrNull { (rects[it].center - p).getDistance() }?.takeIf { (rects[it].center - p).getDistance() < rects[it].width * 0.72f * Ease.reach } ?: -1
  fun tap(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    val i = at(p); if (i < 0) return
    lastTouch = t; idle = 0; val b = boxes[i]; sink.haptic()
    if (b.openAt != null) { b.tapAt = t; sink.animalTap(b.friend, 0); return }
    if (aloneAt != null) return
    taps++; b.tapAt = t; sink.animalTap(b.friend, 0)
    val before = boxes.getOrNull(last)
    if (before != null && before !== b && before.openAt == null && before.friend == b.friend) {
      open(before); open(b); last = -1; sink.play(Sfx.chime, 0.4f); sink.haptic(true)
      val left = closed(); if (left.isEmpty()) done() else if (left.size == 1) aloneAt = t + max(ALONE, AnimalSounds.talkSecs(b.friend) + PAUSE)
    } else last = i
  }
}

/** A present that rattles, and its friend once it is open ([open] 0..1). */
internal fun DrawScope.drawSoundBox(b: Rect, color: Color, friend: Critter?, open: Float, talk: Float, t: Float) {
  val s = b.width; val body = Rect(b.left + s * 0.08f, b.top + s * 0.36f, b.right - s * 0.08f, b.bottom)
  if (friend != null && open > 0f) drawCritter(friend, Offset(b.center.x, body.top + s * (0.2f - 0.3f * open)), s * 0.27f, Offset(sin(t) * 0.5f, 0f), if (t % 3.1f < 0.14f) 1f else 0f, talk)
  clayRect(body, s * 0.09f, color); val rib = Color.White.copy(alpha = 0.75f)
  drawRect(rib, Offset(body.center.x - s * 0.05f, body.top), Size(s * 0.1f, body.height))
  val lift = s * (0.05f * talk + 0.5f * open); val lid = Rect(b.left + s * 0.02f, b.top + s * 0.24f, b.right - s * 0.02f, b.top + s * 0.42f).translate(open * s * 0.52f, -lift + open * s * 0.36f)
  rotate(open * 62f - talk * 5f * (1f - open), Offset(lid.right, lid.bottom)) {
    clayRect(lid, s * 0.06f, color.darken(0.08f), if (open > 0f) 0f else 0.5f); drawRect(rib, Offset(lid.center.x - s * 0.05f, lid.top), Size(s * 0.1f, lid.height))
    for (d in listOf(-1f, 1f)) rotate(d * 24f, Offset(lid.center.x, lid.top)) { drawOval(Color.White, Offset(lid.center.x + (if (d < 0) -s * 0.2f else 0f), lid.top - s * 0.11f), Size(s * 0.2f, s * 0.11f), style = Stroke(s * 0.045f)) }
  }
}

@Composable fun MemoryScreen() = MemoryScreenFor(remember { MemoryModel() })

@Composable internal fun MemoryScreenFor(m: MemoryModel) {
  val time = rememberTicker { dt, _ -> m.step(dt) }; val home = Layout.HOME_DP * LocalDensity.current.density
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat(), home) }.multiTouch(Unit, onDown = { _, p -> m.tap(p) })) {
    m.resize(size.width, size.height, home)
    val t = time.value; val mt = m.t; val (c1, c2) = MODE_BG.getValue(Mode.MEMORY); modeBackdrop(c1, c2, t)
    val pop = min(1f, (mt - m.roundAt) * 3.5f).coerceAtLeast(0.01f)
    m.boxes.forEachIndexed { i, b -> val r = m.rects.getOrNull(i) ?: return@forEachIndexed; val s = r.width
      val open = b.openAt?.let { ((mt - it) / MemoryModel.OPEN).coerceIn(0f, 1f) } ?: 0f; val since = mt - b.tapAt; val secs = AnimalSounds.talkSecs(b.friend)
      val talk = if (since in 0f..secs) 0.35f + 0.35f * abs(sin(since * 11f)) else 0f; val hint = mt - b.hintAt
      val shake = (if (since in 0f..0.6f) sin(since * 36f) * 5f * (1f - since / 0.6f) else 0f) + (if (hint in 0f..0.9f) sin(hint * 30f) * 4f * (1f - hint / 0.9f) else 0f)
      if (i == m.last && b.openAt == null) drawCircle(softRadial(listOf(Color.White.copy(alpha = 0.85f), Color.Transparent), r.center, s * 0.8f), s * 0.8f, r.center)   // the one the next is compared with
      if (talk > 0f && open < 0.5f) for (d in listOf(-1f, 1f)) for (k in 0..1) { val q = s * (0.58f + 0.12f * k + 0.05f * sin(since * 9f)); drawArc(b.color.darken(0.15f).copy(alpha = 0.7f), if (d < 0) 150f else -30f, 60f, false, r.center - Offset(q, q), Size(q * 2, q * 2), style = Stroke(s * 0.035f, cap = StrokeCap.Round)) }
      val dance = m.doneAt?.let { abs(sin((mt - it) * 6f + i)) * s * 0.06f } ?: 0f
      rotate(shake, Offset(r.center.x, r.bottom)) { scale(pop, pop, r.center) { drawSoundBox(r.translate(0f, -dance), b.color, b.friend.takeIf { open > 0f }, open, talk, t) } }
    }
    m.parts.draw(this)
    if (m.round == 0 && m.last < 0 && m.doneAt == null && m.boxes.none { it.openAt != null } && mt > 2.5f) m.rects.firstOrNull()?.let { drawHand(it.center, size.minDimension * 0.06f, abs(sin(mt * 2.4f))) }
  }
}
