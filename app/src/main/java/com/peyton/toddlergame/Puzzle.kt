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

/** One piece: which part of the picture it is ([cell]) and where it waits ([slot]). */
internal class PuzzlePiece(val cell: Int, val slot: Int) {
  var x = 0f; var y = 0f; var gx = 0f; var gy = 0f; var finger = -1L; var travel = 0f
  var placed = false; var placedAt = -10f; var glowAt = -10f
}

/** Photo puzzle (v15, PuzzleTest): a picture in 2, then 3, then 4 big pieces. A piece snaps in from anywhere near its place; let go
 *  elsewhere it floats back and its place glows, so nothing is ever wrong. A tap makes a piece wiggle and shows its place. When the picture
 *  is whole it says its sound ([done] plays picture i and returns how long that takes), and the next one comes. */
internal class PuzzleModel(val pictures: Int, private val sink: SoundSink = GameSound, private val rnd: Random = Random.Default, private val done: (Int) -> Float? = { null }) {
  companion object {
    const val EASY_ROUNDS = 2; const val MID_ROUNDS = 4
    /** How near counts as home, and how far from a piece a finger may land, in piece sizes. */
    const val SNAP = 0.6f; const val REACH = 0.62f; const val TAP = 0.12f
    const val PARTY = 2.6f; const val GLOW = 1.8f; const val IDLE = 9f; const val KNOB = 0.075f
    /** The pieces as (left, top, right, bottom) in parts of the picture: halves, three strips, quarters, and sixths for older children. */
    fun cells(n: Int): List<Rect> = when (n) {
      2 -> List(2) { Rect(it / 2f, 0f, (it + 1) / 2f, 1f) }
      3 -> List(3) { Rect(it / 3f, 0f, (it + 1) / 3f, 1f) }
      6 -> List(6) { Rect(it % 3 / 3f, it / 3 / 2f, (it % 3 + 1) / 3f, it / 3 / 2f + 0.5f) }
      else -> List(4) { Rect(it % 2 / 2f, it / 2 / 2f, it % 2 / 2f + 0.5f, it / 2 / 2f + 0.5f) }
    }
  }
  var w = 0f; private set; var h = 0f; private set
  var t = 0f; private set
  var round = 0; private set; var roundAt = 0f; private set
  var picture = 0; private set
  var doneAt: Float? = null; private set
  private var party = PARTY
  var pieces: List<PuzzlePiece> = emptyList(); private set
  /** Where the picture is put together, and where the pieces wait. */
  var board = Rect.Zero; private set; var tray = Rect.Zero; private set
  val parts = Particles(200); internal val tune = TuneBits(sink)
  private val bag = Bag((0 until max(1, pictures)).toList(), rnd); private val fold = FoldWatch(); private val guide = Guide()
  private var lastTouch = 0f; private var lastHint = 0f

  fun count() = if (PlayOptions.adaptive) Ages.most(2 + guide.level.coerceAtMost(2)) else Ages.steps(round, 2, EASY_ROUNDS, MID_ROUNDS).let { if (Ages.extra(round) > 0) 6 else it }
  fun cell(i: Int): Rect = cells(pieces.size)[i].let { Rect(board.left + it.left * board.width, board.top + it.top * board.height, board.left + it.right * board.width, board.top + it.bottom * board.height) }
  fun home(slot: Int): Offset { val c = cells(pieces.size)[slot].center; return tray.center + Offset((c.x - 0.5f) * tray.width, (c.y - 0.5f) * tray.height) }

  fun resize(width: Float, height: Float) {
    if (!(width >= 2f && height >= 2f)) return
    w = width; h = height
    val m = min(w, h); val spread = 1.22f
    if (w > h) { val s = min(h * 0.8f, w * 0.4f); board = Rect(Offset(w * 0.04f + s / 2 + (w * 0.92f - s * (1 + spread)) * 0.3f, h / 2), s / 2); tray = Rect(Offset(w * 0.96f - s * spread / 2, h / 2), s * spread / 2) }
    else { val s = min(w * 0.8f, h * 0.4f); board = Rect(Offset(w / 2, h * 0.03f + s / 2 + (h * 0.94f - s * (1 + spread)) * 0.3f), s / 2); tray = Rect(Offset(w / 2, h * 0.97f - s * spread / 2), s * spread / 2) }
    if (pieces.isEmpty()) next() else fold.check(w, h) { kx, ky, _ -> for (p in pieces) { p.x *= kx; p.y *= ky } }
  }
  private fun next() {
    fold.check(w, h) { _, _, _ -> }
    val n = count(); picture = bag.next()
    // never already in order: with two or more pieces at least two wait in the wrong place
    var slots = (0 until n).shuffled(rnd); if (slots == (0 until n).toList()) slots = slots.drop(1) + slots.first()
    pieces = List(n) { PuzzlePiece(it, slots[it]) }
    pieces.forEach { val c = home(it.slot); it.x = c.x; it.y = c.y }
    doneAt = null; roundAt = t; lastHint = t
  }
  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; parts.step(dt); tune.step(dt)
    val k = 1f - exp(-10f * dt)
    for (p in pieces) if (p.finger < 0) { val to = if (p.placed) cell(p.cell).center else home(p.slot); p.x += (to.x - p.x) * k; p.y += (to.y - p.y) * k }
    doneAt?.let { if (t - it >= party) { round++; next() } }
    if (doneAt == null && t - max(lastTouch, lastHint) > IDLE) { lastHint = t; pieces.firstOrNull { !it.placed }?.glowAt = t }
  }
  private fun off(q: PuzzlePiece, p: Offset): Float { val c = cell(q.cell); return max(abs(p.x - q.x) / c.width, abs(p.y - q.y) / c.height) }
  fun down(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite() || pieces.isEmpty()) return
    lastTouch = t
    val q = pieces.filter { it.finger < 0 && !it.placed }.minByOrNull { off(it, p) }?.takeIf { off(it, p) < REACH * Ease.reach }
    if (q == null) { if (board.contains(p)) sink.play(Sfx.plip, 0.3f); return }
    sink.play(Sfx.plip, 0.4f); sink.haptic()
    q.finger = id; q.gx = q.x - p.x; q.gy = q.y - p.y; q.travel = 0f
  }
  fun move(id: Long, p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    lastTouch = t
    val q = pieces.firstOrNull { it.finger == id } ?: return
    val nx = (p.x + q.gx).coerceIn(0f, w); val ny = (p.y + q.gy).coerceIn(0f, h); q.travel += hypot(nx - q.x, ny - q.y); q.x = nx; q.y = ny
  }
  fun up(id: Long) {
    lastTouch = t
    val q = pieces.firstOrNull { it.finger == id } ?: return
    q.finger = -1L
    if (q.travel > board.width * TAP && off(q, cell(q.cell).center) < SNAP) { place(q); return }
    q.glowAt = t
    if (q.travel > board.width * TAP) { sink.play(Sfx.swish, 0.3f); if (board.contains(Offset(q.x, q.y))) guide.hit(false) } else sink.play(Sfx.boings[3], 0.25f)
  }
  private fun place(q: PuzzlePiece) {
    q.placed = true; q.placedAt = t; guide.hit(true)
    val n = pieces.count { it.placed }; val c = cell(q.cell).center; val s = board.width
    sink.play(Sfx.snap, 0.45f); sink.play(Sfx.comboNotes[(n * 2 - 1).coerceIn(0, Sfx.comboNotes.size - 1)], 0.45f); sink.haptic(true)
    parts.burst(c.x, c.y, 14, kind = 1, speed = s * 1.1f, size = s * 0.03f, up = s * 0.4f, decay = 1f)
    if (n < pieces.size) return
    doneAt = t; val secs = done(picture)
    if (secs == null) { sink.play(Sfx.twinkle, 0.35f); tune.next() }
    party = max(PARTY, (secs ?: 0f) + 0.8f)
    if (sink === GameSound) Finds.award?.invoke("puzzle")
  }
}

/** The outline of piece [i] of [n] in a picture filling [b]: straight sides with one round knob on every cut. */
internal fun puzzlePath(i: Int, n: Int, b: Rect): Path {
  val cs = PuzzleModel.cells(n); val c = cs[i]; val k = PuzzleModel.KNOB * b.width
  fun at(x: Float, y: Float) = Offset(b.left + x * b.width, b.top + y * b.height)
  var out = Path().apply { addRect(Rect(at(c.left, c.top), at(c.right, c.bottom))) }
  fun knob(o: Offset, add: Boolean, across: Boolean) { val d = if (across) Offset(k * 0.55f, 0f) else Offset(0f, k * 0.55f)
    out = Path.combine(if (add) PathOperation.Union else PathOperation.Difference, out, Path().apply { addOval(Rect(o + d, k)) }) }
  // the knob belongs to the piece on the left (or above) and is cut out of its neighbour
  if (c.right < 0.99f) knob(at(c.right, c.center.y), true, true)
  if (c.left > 0.01f) knob(at(c.left, c.center.y), false, true)
  if (c.bottom < 0.99f) knob(at(c.center.x, c.bottom), true, false)
  if (c.top > 0.01f) knob(at(c.center.x, c.top), false, false)
  return out
}

/** A picture for families without photos: a whole friend on a meadow. */
internal fun puzzleFriend(k: Critter, side: Int = 700): ImageBitmap {
  val img = ImageBitmap(side, side); val s = side.toFloat()
  CanvasDrawScope().draw(androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(img), Size(s, s)) {
    modeBackdrop(MODE_BG.getValue(Mode.TRAIN).first, Color(0xFFFFF3D0), 0f, calm = true)
    drawCircle(Color(0xFFFFE27A), s * 0.1f, Offset(s * 0.84f, s * 0.15f)); softCloud(Offset(s * 0.22f, s * 0.16f), s * 0.09f)
    hills(Color(0xFFA9DE85), s * 0.8f, s * 0.05f, 0f)
    drawWholeFriend(k, Offset(s * 0.5f, s * 0.36f), s * 0.19f, 0.4f, 0f, 0.5f)
    for (i in 0 until 5) drawHeart(Offset(s * (0.08f + 0.21f * i), s * (0.94f - 0.03f * (i % 2))), s * 0.025f, RAINBOW[i])
  }
  return img
}

@Composable
fun PuzzleScreen() {
  val ctx = LocalContext.current
  // the family's and her own things' photos, her paintings, and friends when there are only a few of them. Fixed while the game is open.
  val pics = remember {
    val fam = FamilyStore(ctx.filesDir); val words = FamilyStore(WordPhotos.root(ctx)); val out = ArrayList<Pair<() -> ImageBitmap, () -> Float?>>()
    for ((f, img) in Photos.images) out += { img } to { VoicePlayer.play(fam.voiceFor(f)) }
    for ((f, img) in WordPhotos.images) out += { img } to { VoicePlayer.play(words.voiceFor(f)) }
    for ((_, img) in Paintings.images.takeLast(3)) out += { img } to { null }
    if (out.size < 5) for (k in Critter.entries.shuffled().take(8 - out.size)) { val art by lazy(LazyThreadSafetyMode.NONE) { puzzleFriend(k) }; out += { art } to { GameSound.animal(k); AnimalSounds.talkSecs(k) } }
    out
  }
  val m = remember { PuzzleModel(pics.size, done = { pics[it].second() }) }
  DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }
  PuzzleScreenFor(m) { pics[it].first() }
}

@Composable
internal fun PuzzleScreenFor(m: PuzzleModel, picture: (Int) -> ImageBitmap) {
  val time = rememberTicker { dt, _ -> m.step(dt) }
  val cuts = remember { HashMap<Triple<Int, Int, Rect>, Path>() }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.resize(it.width.toFloat(), it.height.toFloat()) }
    .multiTouch(Unit, onDown = { id, p -> m.down(id, p) }, onMove = { id, p -> m.move(id, p) }, onUp = { m.up(it) })) {
    m.resize(size.width, size.height)
    val t = time.value; val mt = m.t; val b = m.board; val n = m.pieces.size; val s = b.width; val done = m.doneAt
    if (n == 0) return@Canvas
    val img = picture(m.picture); val side = min(img.width, img.height); val src = androidx.compose.ui.unit.IntOffset((img.width - side) / 2, (img.height - side) / 2)
    fun photo(alpha: Float) = drawImage(img, src, androidx.compose.ui.unit.IntSize(side, side), androidx.compose.ui.unit.IntOffset(b.left.toInt(), b.top.toInt()), androidx.compose.ui.unit.IntSize(s.toInt(), s.toInt()), alpha)
    if (cuts.size > 24) cuts.clear()
    fun cut(i: Int) = cuts.getOrPut(Triple(i, n, b)) { puzzlePath(i, n, b) }
    modeBackdrop(Color(0xFFFFEFD6), Color(0xFFD9E8FF), t)
    if (done == null) { clayRect(b.inflate(s * 0.045f), s * 0.06f, Color(0xFFE2B27A)); drawRect(Color(0xFFFFFBF2), b.topLeft, b.size) }
    if (done == null) { photo(0.16f)
      for (i in 0 until n) drawPath(cut(i), Color(0xFFB9A58C).copy(alpha = 0.55f), style = Stroke(s * 0.006f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(s * 0.02f, s * 0.018f))))
      for (p in m.pieces) if (!p.placed) { val g = mt - p.glowAt; if (g in 0f..PuzzleModel.GLOW) { val a = sin(g / PuzzleModel.GLOW * PI.toFloat()); drawPath(cut(p.cell), Pal.sun.copy(alpha = 0.5f * a)); drawPath(cut(p.cell), Pal.tangerine.copy(alpha = a), style = Stroke(s * 0.012f)) } } }
    val pop = min(1f, (mt - m.roundAt) * 3.5f).coerceAtLeast(0.01f)
    val whole = done?.let { mt - it } ?: -1f; val hop = if (whole >= 0f) 1f + 0.05f * exp(-whole * 2.5f) * sin(whole * 14f) else 1f
    // the finished picture comes to the middle
    val e = if (whole > 0f) (whole * 1.6f).coerceAtMost(1f).let { it * it * (3 - 2 * it) } else 0f; val go = (Offset(size.width / 2, size.height / 2) - b.center) * e
    if (done != null) translate(go.x, go.y) { clayRect(b.inflate(s * 0.045f), s * 0.06f, Color(0xFFE2B27A)) }
    translate(go.x, go.y) { scale(hop, hop, b.center) {
      for (p in m.pieces.sortedBy { if (it.finger >= 0) 2 else if (it.placed) 0 else 1 }) {
        val c = m.cell(p.cell).center; val held = p.finger >= 0; val a = mt - p.placedAt; val g = mt - p.glowAt
        val k = pop * (if (held) 1.06f else if (p.placed && a < 0.4f) 1f + 0.08f * exp(-a * 8f) else 1f); val wig = if (!held && !p.placed && g in 0f..0.5f) sin(g * 40f) * 4f * (1 - g * 2f) else 0f
        translate(p.x - c.x, p.y - c.y) { rotate(wig, c) { scale(k, k, c) {
          if (!p.placed) translate(s * 0.008f, s * 0.018f * (if (held) 2f else 1f)) { drawPath(cut(p.cell), Pal.shadow.copy(alpha = 0.2f)) }
          clipPath(cut(p.cell)) { photo(1f) }
          drawPath(cut(p.cell), Color.White.copy(alpha = if (p.placed) 0.35f else 0.9f), style = Stroke(s * (if (p.placed) 0.004f else 0.012f)))
        } } }
      }
      if (whole >= 0f) { val k = min(1f, whole * 2f); photo(k) }
    } }
    if (whole >= 0f) for (i in 0 until 8) { val a = i * PI.toFloat() / 4 + t * 0.6f; drawStar(b.center + go + Offset(cos(a) * s * 0.66f, sin(a) * s * 0.6f), s * 0.035f * min(1f, whole * 3f), RAINBOW[i], t * 60f) }
    m.parts.draw(this)
    if (done == null && m.round == 0 && m.pieces.none { it.placed || it.finger >= 0 } && mt - m.roundAt > 3f) { // the first time: a hand shows the drag
      val p = m.pieces[0]; val k = ((mt - m.roundAt) * 0.45f % 1.3f).coerceAtMost(1f); val e = k * k * (3 - 2 * k); val to = m.cell(p.cell).center; val from = Offset(p.x, p.y); drawHand(from + (to - from) * e, size.minDimension * 0.055f, if (k < 1f) 1f else 0f) }
  }
}
