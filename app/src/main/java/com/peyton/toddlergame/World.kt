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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import kotlin.math.*

/** The play world's places (v14, WorldTest). Every menu tile lives in exactly one place; a place shows only the games a parent left on
 *  (non-tile screens like the sticker book are always shown). */
enum class Area(val modes: List<Mode>) {
  FARM(listOf(Mode.ANIMALS, Mode.FLAP, Mode.FEED, Mode.WASH, Mode.ZOO, Mode.BARN)),
  POND(listOf(Mode.POND, Mode.AQUARIUM, Mode.BUBBLES, Mode.COUNT, Mode.PLANTS)),
  FAIR(listOf(Mode.BALLOONS, Mode.BALLPIT, Mode.BLOCKS, Mode.PEEKABOO, Mode.SORT, Mode.TOGETHER, Mode.POST)),
  STAGE(listOf(Mode.DRUMS, Mode.PIANO, Mode.TRAIN, Mode.BAND)),
  ART(listOf(Mode.PAINT, Mode.FIREWORKS, Mode.SHADOW, Mode.PUZZLE, Mode.DRESS, Mode.FACES)),
  /** v15: the little wood, for finding and listening. */
  WOODS(listOf(Mode.WHERE, Mode.HIDE, Mode.NOSE, Mode.PARROT, Mode.MEMORY)),
  HOME(listOf(Mode.FAMILY, Mode.WORDS, Mode.WORDBOOK, Mode.PHONE, Mode.TEA, Mode.CARE, Mode.BEDTIME)),
  /** v14 sticker book: always there (it isn't a game a parent switches off). */
  BOOK(listOf(Mode.BOOK)),
  /** v15: only on a family birthday ([Birthdays]). */
  PARTY(listOf(Mode.CAKE));
  companion object { fun of(m: Mode): Area? = entries.firstOrNull { m in it.modes } }
}

/** What a tap on the world did. */
sealed interface WorldTap {
  data class Open(val mode: Mode, val at: Offset) : WorldTap
  data class Enter(val area: Area) : WorldTap
  data object Back : WorldTap
  /** One of her paintings on the line in the art corner (0 = the newest), or putting it back. */
  data class Look(val painting: Int) : WorldTap
  data object Seen : WorldTap
  data object Nothing : WorldTap
}

/** The play world (v14, WorldTest): a friendly farm-and-zoo scene she explores by tapping, instead of a grid of tiles. The places
 *  (barn, pond, fair, stage, art corner, home) are big landmarks; a tap walks in (the camera zooms into that place) and shows its
 *  games as big picture cards; a tap on a card opens it. A place with one game left on opens it straight away. The big round back
 *  button (top left, no words) walks back out. Nothing to read, no fail state, every target ≥ 90 dp. Pure layout + state. */
internal class WorldModel {
  companion object { const val LOOK = 6f }
  var w = 0f; private set; var h = 0f; private set
  /** Reserved corner size: the parent gear (top right) and the back button (top left). 80 dp in px. */
  var corner = 0f; private set
  var enabled: Set<Mode> = Mode.TILES.toSet(); private set
  /** Each place shown and where it is, as one list so a place can never be without its rect (v14.1: the first frame on a
   *  phone drew 7 places with 0 rects and crashed). Empty until there's a real size. */
  var places: List<Pair<Area, Rect>> = emptyList(); private set
  val areas: List<Area> get() = places.map { it.first }
  val areaRects: List<Rect> get() = places.map { it.second }
  var focus: Area? = null; private set
  /** The place the camera is (or was last) zoomed toward, so zooming back out stays anchored there. */
  var lastFocus: Area? = null; private set
  var cards: List<Pair<Mode, Rect>> = emptyList(); private set
  var back = Rect.Zero; private set
  /** 0 = whole world, 1 = inside [focus]; eases toward the target. */
  var zoom = 0f; private set
  var t = 0f; private set
  val pressAt = HashMap<Any, Float>()

  /** How many paintings she has kept ([Paintings]); as many as fit hang on a line across the top of the art corner. */
  var paintings = 0
  /** The painting she is looking at, or -1, and since when. */
  var look = -1; private set
  var lookAt = 0f; private set
  fun wall(): List<Rect> {
    if (focus != Area.ART || paintings <= 0 || back.width <= 0f) return emptyList()
    val slot = corner * 1.16f; val x0 = back.right; val x1 = w - corner; val n = min(paintings, ((x1 - x0) / slot).toInt()); if (n < 1) return emptyList()
    val from = (x0 + x1 - n * slot) / 2
    return List(n) { Rect(from + it * slot, 0f, from + (it + 1) * slot, back.bottom) }
  }

  /** Syncs size, the parent's game list and the place the app remembers (e.g. coming back from a game lands inside its place,
   *  already zoomed in). A remembered place that no longer has 2+ games is the whole world. */
  fun setup(width: Float, height: Float, corner: Float, enabled: Set<Mode>, focus: Area?) {
    val same = width == w && height == h && corner == this.corner && enabled == this.enabled && party == partyLaid
    if (same && focus == this.focus) return
    partyLaid = party
    val ar = Area.entries.filter { a -> a.modes.any { on(it, enabled) } }
    val f = focus?.takeIf { it in ar && it.modes.count { m -> on(m, enabled) } > 1 }
    if (same && f == this.focus) return
    val jump = f != this.focus
    w = width; h = height; this.corner = corner; this.enabled = enabled; this.focus = f; if (f != null) lastFocus = f
    if (jump) zoom = if (f != null) 1f else 0f
    layout(ar)
  }
  /** Lays out for the real size (layout and the draw pass call this), keeping the parent's games and the place. */
  fun fit(width: Float, height: Float) = setup(width, height, corner, enabled, focus)
  /** Somebody in the family has a birthday today. */
  var party = false; private var partyLaid = false
  private fun on(m: Mode, en: Set<Mode>) = m in en || (!m.tile && (m != Mode.CAKE || party))
  fun shown(a: Area) = a.modes.filter { on(it, enabled) }

  private fun layout(ar: List<Area> = areas) {
    if (!(w > 0f && h > 0f)) { places = emptyList(); cards = emptyList(); return }
    val top = max(corner, min(w, h) * 0.08f)
    val rs = placeGrid(ar.size, w, h - top, min(w, h) * 0.04f).map { it.translate(Offset(0f, top)) }
    places = if (rs.all { it.width > 0f && it.height > 0f }) ar.zip(rs) else emptyList()   // too small to draw a place: show none
    back = Rect(0f, 0f, corner * 1.25f, corner * 1.25f)
    val ct = back.bottom   // cards sit below the back button, so the two never overlap
    cards = focus?.let { a -> val ms = shown(a)
      fun grid(tidy: Boolean) = Layout.grid(ms.size, w, h - ct, min(w, h) * 0.06f, square = true, tidy = tidy)
      // full rows look best, but not when they make the cards small (7 in one row on a phone held sideways); [corner] is 80 dp
      val rs = grid(true).let { r -> if (r.isNotEmpty() && r[0].width < corner * 1.13f) grid(false) else r }
      rs.mapIndexed { i, r -> ms[i] to r.translate(Offset(0f, ct)) } } ?: emptyList()
  }

  /** Places in two rows on a wide screen, two columns on a tall one (a single long row would make thin places on a phone held
   *  sideways); a short last row is centred. */
  private fun placeGrid(n: Int, w: Float, h: Float, gap: Float): List<Rect> {
    if (n <= 0) return emptyList()
    val cols = if (w >= h) (n + 1) / 2 else min(2, n); val rows = (n + cols - 1) / cols
    val cw = (w - gap * (cols + 1)) / cols; val ch = (h - gap * (rows + 1)) / rows
    return List(n) { i -> val r = i / cols; val inRow = if (r == rows - 1) n - r * cols else cols
      val x0 = (w - (inRow * cw + (inRow - 1) * gap)) / 2 + (i % cols) * (cw + gap)
      Rect(x0, gap + r * (ch + gap), x0 + cw, gap + r * (ch + gap) + ch) }
  }

  fun step(dtIn: Float) {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 0.1f) else 0f
    t += dt; val target = if (focus != null) 1f else 0f; zoom += (target - zoom) * if (PlayOptions.still) 1f else min(1f, dt * 6f); if (abs(target - zoom) < 0.002f) zoom = target
    if (look >= 0 && t - lookAt > LOOK) look = -1
  }

  fun tap(p: Offset): WorldTap {
    if (!p.x.isFinite() || !p.y.isFinite() || places.isEmpty()) return WorldTap.Nothing
    if (look >= 0) { look = -1; return WorldTap.Seen }
    val f = focus
    if (f != null) {
      wall().indexOfFirst { it.contains(p) }.let { if (it >= 0) { look = it; lookAt = t; return WorldTap.Look(it) } }
      if (back.contains(p)) { pressAt[WorldTap.Back] = t; focus = null; cards = emptyList(); return WorldTap.Back }
      val c = cards.firstOrNull { it.second.contains(p) } ?: return WorldTap.Nothing
      pressAt[c.first] = t; return WorldTap.Open(c.first, p)
    }
    val a = places.firstOrNull { it.second.contains(p) }?.first ?: return WorldTap.Nothing
    pressAt[a] = t
    val ms = shown(a)
    if (ms.size == 1) return WorldTap.Open(ms[0], p)
    focus = a; lastFocus = a; layout(); return WorldTap.Enter(a)
  }
}

/** One sound per place when she walks in, so each place has a voice. */
private fun enterSound(a: Area, sink: SoundSink) = when (a) {
  Area.FARM -> sink.animal(Critter.COW, 0.8f)
  Area.POND -> sink.animal(Critter.DUCK, 0.8f)
  Area.FAIR -> sink.play(Sfx.wheee, 0.4f)
  Area.STAGE -> sink.play(Sfx.xylo[4], 0.5f)
  Area.ART -> sink.play(Sfx.twinkle, 0.45f)
  Area.HOME -> sink.play(Sfx.chime, 0.4f)
  Area.BOOK, Area.PARTY -> sink.play(Sfx.twinkle, 0.45f)
  Area.WOODS -> sink.animal(Critter.OWL, 0.7f)
}

@Composable
fun WorldScreen(enabled: Set<Mode>, focus: Area?, onFocus: (Area?) -> Unit, onPick: (Mode) -> Unit) =
  WorldScreenFor(remember { WorldModel() }, enabled, focus, onFocus, onPick)

@Composable
internal fun WorldScreenFor(m: WorldModel, enabled: Set<Mode>, focus: Area?, onFocus: (Area?) -> Unit, onPick: (Mode) -> Unit, sink: SoundSink = GameSound) {
  val garden = remember { Garden() }; val season = remember { Season.now() }; val holidays = remember(PlayOptions.holidays) { Holiday.today() }
  val pick by rememberUpdatedState(onPick); val setFocus by rememberUpdatedState(onFocus)
  var opening by remember { mutableStateOf<Pair<Mode, Float>?>(null) }
  val time = rememberTicker { dt, _ -> m.step(dt); opening?.let { (mo, at) -> if (m.t - at > 0.15f) { opening = null; pick(mo) } } }   // a quick pop, then the iris (App) takes her in
  val cornerPx = with(androidx.compose.ui.platform.LocalDensity.current) { 80.dp.toPx() }
  m.paintings = Paintings.images.size; m.party = Birthdays.today != null
  m.setup(m.w, m.h, cornerPx, enabled, focus)   // the parent's games and the place; the size comes from layout and draw, never composition
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.fit(it.width.toFloat(), it.height.toFloat()) }.multiTouch(Unit, onDown = { _, p ->
    if (opening != null) return@multiTouch
    if (m.focus == null && garden.touch(p, m, sink)) return@multiTouch
    when (val r = m.tap(p)) {
      is WorldTap.Open -> { sink.play(Sfx.chime, 0.5f); sink.haptic(false); opening = r.mode to m.t }
      is WorldTap.Enter -> { enterSound(r.area, sink); sink.haptic(false); setFocus(r.area) }
      WorldTap.Back -> { sink.play(Sfx.whoosh, 0.3f); setFocus(null) }
      is WorldTap.Look -> { sink.play(Sfx.twinkle, 0.35f); sink.haptic(false) }
      WorldTap.Seen -> sink.play(Sfx.swish, 0.3f)
      WorldTap.Nothing -> sink.play(Sfx.bells[(p.x / max(1f, m.w) * 9).toInt().coerceIn(0, 9)], 0.25f)
    }
  }, onMove = { _, p -> garden.follow(p, m.t) })) { drawWorld(m, time.value, season, holidays = holidays); drawPaintingLine(m, time.value); if (m.focus == null && m.zoom < 0.1f) garden.draw(this, m) }
  if (focus == null) PinRow(enabled, onPick)
}

/** The world as drawn: the whole scene zooming toward the place she walked into, then that place's cards. */
internal fun DrawScope.drawWorld(m: WorldModel, now: Float, season: Season? = null, dusk: Boolean = PlayOptions.dusk, holidays: List<Holiday> = emptyList()) {
  val t = if (PlayOptions.still) 1.6f else now
  m.fit(size.width, size.height)   // the size being drawn, not one remembered from composition (a phone's first frame draws before that catches up)
  val z = m.zoom
  val fr = m.lastFocus?.let { f -> m.places.firstOrNull { it.first == f }?.second }
  val pivot = fr?.center ?: center; val k = 1f + z * 1.6f
  // the whole world, zooming toward the place she walked into
  scale(k, k, pivot) { worldBackdrop(t, 1f - z * 0.35f, dusk); season?.let { seasonGround(it, t) }
    // in the open snow under the first place, clear of the road, the little tree and the holidays
    if (season == Season.WINTER) m.areaRects.firstOrNull()?.let { val u = min(size.width, size.height); drawSnowman(Offset(it.left + u * 0.05f, it.bottom + u * 0.13f), u) }
    drawTrail(m.places)
    m.places.forEachIndexed { i, (a, r) -> val since = now - (m.pressAt[a] ?: -10f)
      val s = 1f + (if (since < 0.6f) 0.1f * exp(-since * 7f) * sin(since * 24f) else 0f) + (if (m.focus == null) 0.015f * sin(t * 1.4f + i) else 0f)
      scale(s, s, r.center) { drawLandmark(a, r, t, if (m.lastFocus == null || m.lastFocus == a) 1f else 1f - z) } } }
  if (z < 0.5f) drawHolidays(holidays, m.corner, t)
  if (season != null && z < 0.5f) seasonAir(season, t)
  if (m.party && z < 0.5f) for (i in 0 until 8) { val x = size.width * ((i * 0.381966f + 0.08f) % 1f); val y = size.height * (1.1f - ((t * 0.035f + i * 0.13f) % 1.3f)); drawBalloon(Offset(x + sin(t + i) * size.minDimension * 0.02f, y), size.minDimension * 0.035f, Pal.vivid[i].copy(alpha = 0.85f), t, i.toFloat()) }
  if (z > 0.01f) {
    drawRect((if (dusk) Color(0xFF4B4788) else Color.White).copy(alpha = 0.55f * z))   // the place behind softens so the cards read clearly
    m.cards.forEachIndexed { i, (mo, r) -> val since = now - (m.pressAt[mo] ?: -10f)
      val pop = z * (1f + (if (since < 0.6f) 0.12f * exp(-since * 7f) * sin(since * 24f) else 0f)) * (1f + 0.012f * sin(t * 1.6f + i))
      scale(pop, pop, r.center) { drawModeIcon(mo, r, t) } }
    drawBackButton(m.back, z)
  }
}

/** Her paintings on a line across the top of the art corner, and the one she is looking at, big. */
private fun DrawScope.drawPaintingLine(m: WorldModel, t: Float) {
  val all = Paintings.images; val rs = m.wall(); val z = m.zoom
  if (rs.isNotEmpty() && z > 0.05f) {
    val y = rs[0].height * 0.1f; val a = rs.first().left - rs[0].width * 0.12f; val b = rs.last().right + rs[0].width * 0.12f
    drawPath(tmpPath().apply { moveTo(a, 0f); quadraticTo((a + b) / 2, y * 2.4f, b, 0f) }, Color(0xFFB98A5A).copy(alpha = z), style = Stroke(y * 0.22f, cap = StrokeCap.Round))
    rs.forEachIndexed { i, r -> val img = all.getOrNull(all.lastIndex - i)?.second ?: return@forEachIndexed
      rotate(sin(t * 1.1f + i * 1.7f) * 2.5f, Offset(r.center.x, 0f)) {
        drawPainting(img, r.center + Offset(0f, y * 0.5f), r.width * 0.78f, r.height * 0.7f, 0f, z)
        drawRoundRect(Pal.coral.copy(alpha = z), Offset(r.center.x - y * 0.25f, y * 0.4f), Size(y * 0.5f, y * 1.3f), CornerRadius(y * 0.15f))   // the peg
      } }
  }
  if (m.look >= 0) all.getOrNull(all.lastIndex - m.look)?.second?.let { img -> val k = min(1f, (m.t - m.lookAt) * 5f)
    drawRect(Color.Black.copy(alpha = 0.45f * k)); drawPainting(img, center, size.width * 0.8f * k.coerceAtLeast(0.05f), size.height * 0.76f * k.coerceAtLeast(0.05f), 0f, k) }
}

/** Shared sky + hills + path used by the world (and, from v14, the house style other screens borrow). */
internal fun DrawScope.worldBackdrop(t: Float, alpha: Float = 1f, dusk: Boolean = false) {
  val mm = min(size.width, size.height)
  if (dusk) { duskBackdrop(t); return }
  meshBg(Color(0xFFB9E2FF), Color(0xFFE9F7DC), listOf(Pal.lilac to Offset(0.9f, 0.2f), Color(0xFFFFF0C2) to Offset(0.1f, 0.05f), Pal.blush to Offset(0.3f, 0.95f)), t)
  val sunC = Offset(size.width * 0.5f, mm * 0.02f)
  drawCircle(softRadial(listOf(Color(0x88FFF1B0), Color(0x00FFF1B0)), sunC, mm * 0.3f), mm * 0.3f, sunC)
  for (i in 0 until 3) softCloud(Offset(((t * 10f + i * size.width / 2.4f) % (size.width * 1.4f)) - size.width * 0.2f, mm * (0.05f + 0.04f * i)), mm * 0.05f, 0.7f)
  hills(Color(0xFFCDEBC1), size.height * 0.35f, size.height * 0.05f, 0f)
  hills(Color(0xFFB5E1A7), size.height * 0.62f, size.height * 0.05f, 1f)
  hills(Color(0xFFA2D893), size.height * 0.86f, size.height * 0.04f, 0f)
  edgeGlow(Color(0xFFA2D893))   // the same soft edge as every game
  if (alpha < 1f) drawRect(Color.White.copy(alpha = (1f - alpha) * 0.5f))
}

/** Evening mode's map: the sun just gone behind the hills, slow violet clouds, everything a little darker. */
internal fun DrawScope.duskBackdrop(t: Float) {
  val w = size.width; val h = size.height; val mm = min(w, h)
  meshBg(Color(0xFF5F5AAE), Color(0xFFFFC19C), listOf(Color(0xFF8A6FC9) to Offset(0.9f, 0.15f), Color(0xFFF29AA5) to Offset(0.2f, 0.4f)), t)
  val sun = Offset(w * 0.5f, h * 0.36f); drawCircle(softRadial(listOf(Color(0xBBFFD59A), Color.Transparent), sun, mm * 0.55f), mm * 0.55f, sun)
  for (i in 0 until 2) { val c = Offset(((t * 5f + i * w / 1.8f) % (w * 1.4f)) - w * 0.2f, mm * (0.07f + 0.05f * i)); val s = mm * 0.05f
    for ((dx, r) in listOf(-0.6f to 0.42f, 0f to 0.6f, 0.6f to 0.45f)) drawCircle(Color(0x55E7C6F5), s * r, c + Offset(dx * s, 0f)) }
  hills(Color(0xFF7F9A9B), h * 0.35f, h * 0.05f, 0f)
  hills(Color(0xFF6C8C80), h * 0.62f, h * 0.05f, 1f)
  hills(Color(0xFF5C7E70), h * 0.86f, h * 0.04f, 0f)
  edgeGlow(Color(0xFF46466F), night = true)
}

/** A soft sandy trail winding from place to place, so the world reads as one walkable map. */
private fun DrawScope.drawTrail(ps: List<Pair<Area, Rect>>) {
  if (ps.size < 2) return
  val pts = ps.map { (_, r) -> val s = min(r.width, r.height); Offset(r.center.x, r.center.y + s * 0.3f) }
  val path = tmpPath().apply { moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) { val a = pts[i - 1]; val b = pts[i]; quadraticTo((a.x + b.x) / 2, max(a.y, b.y) + min(size.width, size.height) * 0.08f, b.x, b.y) } }
  val wid = min(size.width, size.height) * 0.035f
  drawPath(path, Color(0xFFF3E2B8), style = Stroke(wid, cap = StrokeCap.Round))
  drawPath(path, Color(0xFFFFF3D6), style = Stroke(wid * 0.25f, cap = StrokeCap.Round, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(wid * 0.6f, wid * 0.9f))))
}

/** Big round "walk back out" button: a white disc with a left arrow, no words. */
private fun DrawScope.drawBackButton(r: Rect, alpha: Float) {
  val c = r.center; val rad = r.width * 0.36f
  drawCircle(Pal.shadow.copy(alpha = 0.15f * alpha), rad * 1.05f, c + Offset(0f, rad * 0.12f))
  drawCircle(Color.White.copy(alpha = 0.95f * alpha), rad, c)
  val ink = Pal.blue.copy(alpha = alpha); val a = rad * 0.5f
  drawLine(ink, c + Offset(a * 0.9f, 0f), c + Offset(-a * 0.8f, 0f), rad * 0.16f, StrokeCap.Round)
  drawLine(ink, c + Offset(-a * 0.8f, 0f), c + Offset(-a * 0.15f, -a * 0.65f), rad * 0.16f, StrokeCap.Round)
  drawLine(ink, c + Offset(-a * 0.8f, 0f), c + Offset(-a * 0.15f, a * 0.65f), rad * 0.16f, StrokeCap.Round)
}

/** One illustrated place. [alpha] fades the others while the camera zooms into one. */
internal fun DrawScope.drawLandmark(a: Area, r: Rect, t: Float, alpha: Float) {
  if (alpha <= 0.01f) return
  val s = min(r.width, r.height); val c = r.center; val g = Offset(c.x, c.y + s * 0.3f)   // ground line: drawings sit centred in their place
  // soft ground island under every place: the shared style
  drawOval(Pal.shadow.copy(alpha = 0.10f * alpha), Offset(c.x - s * 0.46f, g.y - s * 0.02f), Size(s * 0.92f, s * 0.16f))
  drawOval(Color(0xFF9ED68B).copy(alpha = alpha), Offset(c.x - s * 0.44f, g.y - s * 0.06f), Size(s * 0.88f, s * 0.16f))
  when (a) {
    Area.FARM -> { // red barn with a cow peeking out and a little fence
      val b = Rect(c.x - s * 0.25f, g.y - s * 0.42f, c.x + s * 0.25f, g.y)
      drawPath(tmpPath().apply { moveTo(b.left - s * 0.05f, b.top + s * 0.02f); lineTo(c.x, b.top - s * 0.2f); lineTo(b.right + s * 0.05f, b.top + s * 0.02f); close() }, Color(0xFF8A3B32).copy(alpha = alpha))
      drawRoundRect(Color(0xFFD9483B).copy(alpha = alpha), b.topLeft, b.size, CornerRadius(s * 0.02f))
      val d = Rect(c.x - s * 0.1f, b.top + s * 0.16f, c.x + s * 0.1f, b.bottom); drawRect(Color(0xFF4A2A22).copy(alpha = alpha), d.topLeft, d.size)
      drawCritter(Critter.COW, d.center + Offset(0f, s * 0.04f), s * 0.085f, Offset(0f, 0.3f), if ((t % 3.5f) < 0.15f) 1f else 0f, 0f)
      for (i in 0 until 4) drawRoundRect(Color(0xFFFFF2DE).copy(alpha = alpha), Offset(b.right + s * 0.06f + i * s * 0.035f, g.y - s * 0.12f), Size(s * 0.018f, s * 0.12f), CornerRadius(s * 0.008f))
      drawCritter(Critter.CHICK, Offset(b.left - s * 0.09f, g.y - s * 0.05f - abs(sin(t * 3f)) * s * 0.02f), s * 0.05f, Offset.Zero, 0f, 0f)
    }
    Area.POND -> { // blue pond with a lily pad, a duck bobbing and ripples
      val p = Rect(c.x - s * 0.4f, g.y - s * 0.3f, c.x + s * 0.4f, g.y + s * 0.02f)
      drawOval(Color(0xFF4FB3E8).copy(alpha = alpha), p.topLeft, p.size)
      drawOval(Color(0xFF8ED6F5).copy(alpha = alpha), p.topLeft + Offset(s * 0.06f, s * 0.04f), Size(p.width - s * 0.12f, p.height - s * 0.1f))
      for (i in 0 until 2) { val k = ((t * 0.5f + i * 0.5f) % 1f); drawOval(Color.White.copy(alpha = (1 - k) * 0.6f * alpha), p.center + Offset(-s * 0.1f * (1 + k * 2), -s * 0.03f * (1 + k * 2)), Size(s * 0.2f * (1 + k * 2), s * 0.06f * (1 + k * 2)), style = Stroke(s * 0.008f)) }
      drawCircle(Color(0xFF5DBB63).copy(alpha = alpha), s * 0.06f, Offset(p.left + s * 0.18f, p.center.y + s * 0.02f))
      drawCritter(Critter.DUCK, Offset(c.x + s * 0.08f, p.center.y - s * 0.05f + sin(t * 2f) * s * 0.01f), s * 0.08f, Offset.Zero, 0f, 0f)
      drawCritter(Critter.FROG, Offset(p.left + s * 0.18f, p.center.y - s * 0.03f), s * 0.05f, Offset.Zero, 0f, 0f)
    }
    Area.FAIR -> { // striped tent with a flag and three balloons
      val tw = s * 0.5f; val tt = g.y - s * 0.4f
      drawPath(tmpPath().apply { moveTo(c.x - tw / 2, g.y); lineTo(c.x - tw / 2, tt + s * 0.16f); lineTo(c.x, tt); lineTo(c.x + tw / 2, tt + s * 0.16f); lineTo(c.x + tw / 2, g.y); close() }, Color.White.copy(alpha = alpha))
      // stripes fan from the top of the tent; the tent is convex, so each fan slice stays inside it
      for (i in 0 until 6 step 2) drawPath(tmpPath().apply { val x0 = c.x - tw / 2 + i * tw / 6; moveTo(c.x, tt); lineTo(x0, g.y); lineTo(x0 + tw / 6, g.y); close() }, Pal.coral.copy(alpha = alpha))
      drawLine(Pal.ink.copy(alpha = alpha), Offset(c.x, tt), Offset(c.x, tt - s * 0.1f), s * 0.01f)
      drawPath(tmpPath().apply { moveTo(c.x, tt - s * 0.1f); lineTo(c.x + s * 0.07f + sin(t * 4f) * s * 0.01f, tt - s * 0.08f); lineTo(c.x, tt - s * 0.06f); close() }, Pal.sun.copy(alpha = alpha))
      listOf(Pal.sky, Pal.sun, Pal.pink).forEachIndexed { i, col -> drawBalloon(Offset(c.x + s * (0.28f + i * 0.06f), tt + s * (0.02f + 0.04f * i) + sin(t * 1.8f + i) * s * 0.015f), s * 0.05f, col.copy(alpha = alpha), t, i.toFloat()) }
    }
    Area.STAGE -> { // little round stage with a drum and bouncing notes
      val st = Rect(c.x - s * 0.36f, g.y - s * 0.1f, c.x + s * 0.36f, g.y)
      drawRoundRect(Color(0xFFB07A4A).copy(alpha = alpha), st.topLeft, st.size, CornerRadius(s * 0.04f))
      drawArc(Pal.grape.copy(alpha = alpha), 180f, 180f, true, Offset(st.left, st.top - s * 0.36f), Size(st.width, s * 0.6f))
      drawArc(Color(0xFF7B49C9).copy(alpha = alpha), 180f, 180f, true, Offset(st.left + s * 0.08f, st.top - s * 0.28f), Size(st.width - s * 0.16f, s * 0.48f))
      drawRoundRect(Pal.coral.copy(alpha = alpha), Offset(c.x - s * 0.1f, st.top - s * 0.12f), Size(s * 0.2f, s * 0.12f), CornerRadius(s * 0.03f))
      drawOval(Color(0xFFFFF0D0).copy(alpha = alpha), Offset(c.x - s * 0.1f, st.top - s * 0.15f), Size(s * 0.2f, s * 0.06f))
      for (i in 0 until 3) { val k = ((t * 0.6f + i / 3f) % 1f); drawNote(Offset(c.x + (i - 1) * s * 0.18f, st.top - s * 0.2f - k * s * 0.18f), s * 0.05f, RAINBOW[i * 2].copy(alpha = (1 - k) * alpha)) }
    }
    Area.ART -> { // easel with a rainbow and a rocket ready for fireworks
      val e = Rect(c.x - s * 0.22f, g.y - s * 0.44f, c.x + s * 0.12f, g.y - s * 0.12f)
      drawLine(Color(0xFF9A6A3A).copy(alpha = alpha), Offset(e.left + s * 0.03f, g.y), Offset(e.center.x, e.top - s * 0.02f), s * 0.018f)
      drawLine(Color(0xFF9A6A3A).copy(alpha = alpha), Offset(e.right - s * 0.03f, g.y), Offset(e.center.x, e.top - s * 0.02f), s * 0.018f)
      drawRoundRect(Color.White.copy(alpha = alpha), e.topLeft, e.size, CornerRadius(s * 0.02f))
      val hers = Paintings.newest
      if (hers != null) drawPainting(hers, e.center, e.width * 0.98f, e.height * 0.98f, 0f, alpha)   // what she kept last
      else for (i in 0 until 5) drawArc(RAINBOW[i].copy(alpha = alpha), 180f, 180f, false, Offset(e.left + s * (0.05f + i * 0.02f), e.top + s * (0.08f + i * 0.02f)), Size(e.width - s * (0.1f + i * 0.04f), e.height * 1.1f - s * i * 0.04f), style = Stroke(s * 0.018f))
      val rk = Offset(c.x + s * 0.27f, g.y - s * 0.16f - abs(sin(t * 1.2f)) * s * 0.03f)
      drawRoundRect(Pal.blue.copy(alpha = alpha), rk - Offset(s * 0.035f, s * 0.12f), Size(s * 0.07f, s * 0.2f), CornerRadius(s * 0.035f))
      drawCircle(Pal.sun.copy(alpha = alpha), s * 0.02f, rk - Offset(0f, s * 0.05f))
      drawStar(rk - Offset(0f, s * 0.2f), s * 0.03f, Pal.sun.copy(alpha = alpha * (0.6f + 0.4f * sin(t * 4f))))
    }
    Area.BOOK -> { // a big open sticker book with a star and stickers peeking out
      val b = Rect(c.x - s * 0.36f, g.y - s * 0.34f, c.x + s * 0.36f, g.y - s * 0.02f)
      drawRoundRect(Color(0xFFE98A6B).copy(alpha = alpha), b.topLeft - Offset(s * 0.02f, s * 0.02f), Size(b.width + s * 0.04f, b.height + s * 0.04f), CornerRadius(s * 0.04f))
      drawRoundRect(Color(0xFFFFF8EC).copy(alpha = alpha), b.topLeft, b.size, CornerRadius(s * 0.03f))
      drawLine(Color(0x22000000), Offset(c.x, b.top + s * 0.02f), Offset(c.x, b.bottom - s * 0.02f), s * 0.01f)
      val wob = sin(t * 2f) * 6f
      rotate(-8f + wob, Offset(b.left + b.width * 0.25f, b.center.y)) { drawCritter(Critter.DOG, Offset(b.left + b.width * 0.25f, b.center.y), s * 0.08f, Offset.Zero, 0f, 0f) }
      drawHeart(Offset(b.left + b.width * 0.72f, b.top + b.height * 0.32f), s * 0.05f, Pal.pink.copy(alpha = alpha))
      drawStar(Offset(b.left + b.width * 0.72f, b.top + b.height * 0.7f), s * 0.06f * (1 + 0.1f * sin(t * 3f)), Pal.sun.copy(alpha = alpha))
      for (i in 0 until 3) { val a2 = t * 1.2f + i * 2.1f; drawStar(Offset(c.x + cos(a2) * s * 0.42f, b.top - s * 0.04f + sin(a2) * s * 0.06f), s * 0.025f, Pal.sun.copy(alpha = alpha * (0.5f + 0.5f * sin(t * 4 + i)))) }
    }
    Area.WOODS -> { // round trees, an owl in a hollow, someone's ears behind a bush
      for ((dx, hh, col) in listOf(Triple(-0.26f, 0.44f, Color(0xFF57B061)), Triple(0.24f, 0.38f, Color(0xFF6CC36F)))) { drawRoundRect(Color(0xFF9A6A3A).copy(alpha = alpha), Offset(c.x + dx * s - s * 0.03f, g.y - hh * s * 0.6f), Size(s * 0.06f, hh * s * 0.6f), CornerRadius(s * 0.02f))
        for ((ox, oy, q) in listOf(Triple(-0.08f, 0f, 0.1f), Triple(0.08f, 0f, 0.1f), Triple(0f, -0.09f, 0.12f))) drawCircle(col.copy(alpha = alpha), s * q, Offset(c.x + (dx + ox) * s + sin(t * 1.1f + dx) * s * 0.006f, g.y - hh * s * 0.72f + oy * s)) }
      drawRoundRect(Color(0xFFB07A4A).copy(alpha = alpha), Offset(c.x - s * 0.085f, g.y - s * 0.4f), Size(s * 0.17f, s * 0.42f), CornerRadius(s * 0.05f))
      for ((ox, oy, q) in listOf(Triple(-0.14f, -0.44f, 0.12f), Triple(0.14f, -0.44f, 0.12f), Triple(0f, -0.52f, 0.15f))) drawCircle(Color(0xFF7ED07F).copy(alpha = alpha), s * q, Offset(c.x + ox * s, g.y + oy * s))
      drawCircle(Color(0xFF6A4427).copy(alpha = alpha), s * 0.065f, Offset(c.x, g.y - s * 0.24f)); drawCritter(Critter.OWL, Offset(c.x, g.y - s * 0.235f), s * 0.045f, Offset(sin(t * 0.8f), 0f), if (t % 3.7f < 0.2f) 1f else 0f, 0f)
      drawCritter(Critter.MONKEY, Offset(c.x + s * 0.3f, g.y - s * 0.09f - abs(sin(t * 1.3f)) * s * 0.03f), s * 0.05f, Offset.Zero, 0f, 0f); drawBush(Rect(c.x + s * 0.18f, g.y - s * 0.11f, c.x + s * 0.42f, g.y + s * 0.02f), Color(0xFF4DB35A).copy(alpha = alpha), 0f)
    }
    Area.PARTY -> { // the birthday cake
      val b = Rect(c.x - s * 0.27f, g.y - s * 0.22f, c.x + s * 0.27f, g.y); drawBirthdayCake(b, 3, t, { i -> Offset(c.x + (i - 1) * s * 0.15f, b.top - s * 0.14f) }) { true }
      for (i in listOf(-1f, 1f)) drawBalloon(Offset(c.x + i * s * 0.36f, g.y - s * 0.4f + sin(t * 1.6f + i) * s * 0.02f), s * 0.07f, (if (i < 0) Pal.sky else Pal.coral).copy(alpha = alpha), t, i)
    }
    Area.HOME -> { // cozy house with a heart window and a moon over the roof
      val b = Rect(c.x - s * 0.22f, g.y - s * 0.32f, c.x + s * 0.22f, g.y)
      drawPath(tmpPath().apply { moveTo(b.left - s * 0.05f, b.top + s * 0.01f); lineTo(c.x, b.top - s * 0.18f); lineTo(b.right + s * 0.05f, b.top + s * 0.01f); close() }, Color(0xFF6F6AC9).copy(alpha = alpha))
      drawRoundRect(Color(0xFFFFE3B8).copy(alpha = alpha), b.topLeft, b.size, CornerRadius(s * 0.02f))
      drawRoundRect(Color(0xFFB0744A).copy(alpha = alpha), Offset(c.x - s * 0.06f, b.bottom - s * 0.16f), Size(s * 0.12f, s * 0.16f), CornerRadius(s * 0.05f, s * 0.05f))
      drawHeart(Offset(b.left + s * 0.1f, b.top + s * 0.12f), s * 0.05f * (1 + 0.06f * sin(t * 3f)), Pal.pink.copy(alpha = alpha))
      drawCircle(Color(0xFFFFF1B8).copy(alpha = alpha), s * 0.05f, Offset(b.right + s * 0.06f, b.top - s * 0.14f))
      drawCircle(Color(0xFFB9E2FF).copy(alpha = alpha), s * 0.042f, Offset(b.right + s * 0.085f, b.top - s * 0.155f))
      drawCritter(Critter.CAT, Offset(b.right + s * 0.1f, g.y - s * 0.05f), s * 0.055f, Offset.Zero, 1f, 0f)
    }
  }
}
