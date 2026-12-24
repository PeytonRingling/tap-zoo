package com.peyton.toddlergame

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag

internal object Finds { var award: ((String) -> Unit)? = null }

internal class Guide {
  var level = Ages.level(); private set
  private var run = 0
  fun hit(correct: Boolean) {
    run = if (correct) max(0, run) + 1 else min(0, run) - 1
    if (abs(run) >= 2) { level = (level + run / 2).coerceIn(0, 4); run = 0 }
  }
}

internal fun hasNewStickers() = Sticker.unlocked(Prefs.starBank().stars) > Prefs.stickersSeen

@Composable internal fun StickerCelebration(sticker: Sticker, done: () -> Unit) {
  val time = rememberTicker()
  LaunchedEffect(sticker) { kotlinx.coroutines.delay(2600); done() }
  Canvas(Modifier.fillMaxSize()) {
    val t = time.value
    val c = Offset(size.width * 0.77f, size.height * 0.24f)
    val r = size.minDimension * 0.082f * min(1f, t * 4)
    if (r > 0f) {
      drawCircle(Color.White.copy(alpha = 0.92f), r * 1.2f, c)
      drawSticker(sticker, c, r, t, true, glow = true)
    }
  }
}

@Composable internal fun PinRow(enabled: Set<Mode>, open: (Mode) -> Unit) {
  val pins = PlayOptions.front().filter { it in enabled }
  if (pins.isEmpty()) return
  Row(Modifier.fillMaxWidth().padding(top = 10.dp, end = 78.dp, start = 12.dp), horizontalArrangement = Arrangement.Center) {
    pins.forEach { mode ->
      Canvas(Modifier.size(if (mode == Mode.BEDTIME && PlayOptions.dusk) 66.dp else 56.dp).clickable { open(mode) }.padding(3.dp)) {
        drawCircle(Color.White)
        drawModeIcon(mode, Rect(Offset.Zero, size), 0f)
      }
    }
  }
}

internal class Garden {
  private var target = Offset.Zero
  private var touched = -10f
  private var reveal = -10f
  private var rain = -10f
  private var cloud = Offset.Zero
  private val late = java.time.LocalTime.now().hour !in 7..18
  private val night get() = late || PlayOptions.dusk
  private var count = Sticker.unlocked(Prefs.starBank().stars)
  private val seen = Prefs.stickersSeen
  fun follow(p: Offset, t: Float) { target = p; touched = t }
  private fun tree(w: Float, h: Float) = Offset(w * 0.085f, h * 0.965f)
  fun touch(p: Offset, m: WorldModel, sink: SoundSink): Boolean {
    follow(p, m.t)
    val mm = min(m.w, m.h)
    val hidden = (p - tree(m.w, m.h)).getDistance() < mm * 0.065f
    if (hidden) reveal = m.t
    else if (p.y < min(m.h * 0.16f, mm * 0.18f) && m.places.none { it.second.contains(p) }) {
      cloud = p; rain = m.t
    } else return false
    sink.play(Sfx.twinkle, 0.3f)
    if (sink === GameSound) Finds.award?.invoke(if (hidden) "tree" else "cloud")
    count = Sticker.unlocked(Prefs.starBank().stars)
    return true
  }
  fun draw(d: DrawScope, m: WorldModel) = with(d) {
    val t = m.t; val mm = size.minDimension
    if (mm <= 1f) return@with
    if (night) {
      drawRect(Color(0x30283779))
      for (i in 0..16) drawStar(Offset(size.width * ((i * 37) % 100) / 100, mm * (0.03f + (i % 5) * 0.03f)), mm * 0.007f, Color.White)
      drawCircle(Color(0xFFFFF4CC), mm * 0.041f, Offset(size.width * 0.13f, mm * 0.084f))
    }
    val base = tree(size.width, size.height)
    drawLine(Color(0xFFA76B47), base, base - Offset(0f, mm * 0.052f), mm * 0.017f)
    drawCircle(Color(0xFF438A62), mm * 0.041f, base - Offset(0f, mm * 0.061f))
    drawCircle(Color(0xFF85C867), mm * 0.034f, base - Offset(mm * 0.019f, mm * 0.075f))
    drawCircle(Color(0xFF869BA1), mm * 0.025f, base + Offset(mm * 0.043f, 0f))
    if (t - reveal < 3f) drawCritter(Critter.FROG, base + Offset(mm * 0.075f, -mm * 0.075f), mm * 0.051f, Offset.Zero, 0f, 0.3f)
    if (t - rain < 1.8f) {
      softCloud(cloud, mm * 0.06f, 0.92f)
      for (i in 0..5) drawCircle(Pal.sky, mm * 0.006f, cloud + Offset((i - 2.5f) * mm * 0.025f, mm * (0.05f + ((t - rain + i * 0.3f) % 1f) * 0.12f)))
    }
    if (m.places.size > 1 && !PlayOptions.calm && !PlayOptions.still) {
      val u = t / 6f
      val a = m.places[u.toInt() % m.places.size].second
      val b = m.places[(u.toInt() + 1) % m.places.size].second
      val p = Offset(a.center.x, a.bottom) * (1f - u % 1f) + Offset(b.center.x, b.bottom) * (u % 1f)
      drawCritter(Critter.CHICK, p - Offset(0f, mm * (0.032f + abs(sin(t * 4f)) * 0.012f)), mm * 0.032f, Offset.Zero, 0f, 0.1f)
    }
    m.places.firstOrNull { it.first == Area.BOOK }?.second?.let { rect ->
      if (count > seen) drawStar(Offset(rect.right - rect.width * 0.14f, rect.top + rect.height * 0.15f), min(rect.width, rect.height) * 0.14f, Pal.coral)
    }
    if (count > 0) drawSticker(Sticker.entries[count - 1], Offset(size.width * 0.9f, size.height * 0.94f), mm * 0.043f, t, true)
    if (t - touched < 2.5f) {
      val c = target + Offset(mm * 0.028f * sin(t * 3f), -mm * 0.08f)
      val r = mm * 0.021f
      for (sign in listOf(-1f, 1f)) drawCircle(Pal.lilac, r, c + Offset(sign * r * (1f + 0.24f * sin(10f * t)), 0f))
      drawLine(Pal.ink, c - Offset(0f, r), c + Offset(0f, r), r * 0.38f)
    }
  }
}

internal data class Placed(val sticker: Sticker, val x: Float, val y: Float)
/** Her sticker scene as text (`night;DOG,0.5,0.5;...`), in fractions of the scene so it survives folding. Bad pieces are skipped. */
internal object Scene {
  const val MAX = 24
  fun encode(night: Boolean, items: List<Placed>) = (listOf(if (night) "night" else "day") + items.map { "${it.sticker.name},${it.x},${it.y}" }).joinToString(";")
  fun decode(s: String): Pair<Boolean, List<Placed>> = s.startsWith("night") to s.split(';').drop(1).mapNotNull { part ->
    val f = part.split(','); val k = Sticker.entries.firstOrNull { it.name == f[0] }
    val x = f.getOrNull(1)?.toFloatOrNull()?.takeIf { it in 0f..1f }; val y = f.getOrNull(2)?.toFloatOrNull()?.takeIf { it in 0f..1f }
    if (k == null || x == null || y == null) null else Placed(k, x, y)
  }.takeLast(MAX)
}

@Composable internal fun SceneOrBook(model: BookModel) {
  val saved = remember { Scene.decode(Prefs.sp?.getString("scene", null).orEmpty()) }
  var dusk by remember { mutableStateOf(saved.first) }
  var scene by remember { mutableStateOf(false) }
  var globe by remember { mutableStateOf(false) }
  val tray = remember { mutableStateListOf<Placed>().apply { addAll(saved.second) } }
  fun save() { Prefs.sp?.edit()?.putString("scene", Scene.encode(dusk, tray))?.apply() }
  var chosen by remember { mutableStateOf(Sticker.DOG) }
  Box(Modifier.fillMaxSize()) {
    if (globe) GlobeScreen(model.unlocked)
    else if (!scene) BookScreenFor(model)
    else {
      val clock = rememberTicker()
      var drag by remember { mutableIntStateOf(-1) }
      var owner by remember { mutableStateOf<Long?>(null) }
      var bounds by remember { mutableStateOf(Offset.Zero) }
      fun place(p: Offset) {
        if (bounds.x <= 0 || bounds.y <= 0 || drag !in tray.indices) return
        tray[drag] = tray[drag].copy(x = (p.x / bounds.x).coerceIn(0.07f, 0.93f), y = (p.y / bounds.y).coerceIn(0.1f, 0.88f))
      }
      Canvas(Modifier.fillMaxSize().padding(bottom = 80.dp).onSizeChanged { bounds = Offset(it.width.toFloat(), it.height.toFloat()) }.multiTouch(Unit, onDown = { id, p ->
        if (owner != null) return@multiTouch
        owner = id
        val index = tray.indexOfLast { (Offset(it.x * bounds.x, it.y * bounds.y) - p).getDistance() < min(bounds.x, bounds.y) * 0.12f }
        if (index >= 0) drag = index else {
          if (tray.size >= Scene.MAX) tray.removeAt(0)
          tray.add(Placed(chosen, 0.5f, 0.5f)); drag = tray.lastIndex
        }
        place(p); stickerSound(tray[drag].sticker, GameSound)
      }, onMove = { id, p -> if (owner == id) place(p) }, onUp = { if (owner == it) { drag = -1; owner = null; save() } })) {
        val t = clock.value
        if (size.minDimension > 0f) {
          if (dusk) modeBackdrop(Color(0xFF35326B), Color(0xFF965D8B), t, night = true) else worldBackdrop(t)
          tray.forEach { drawSticker(it.sticker, Offset(it.x * size.width, it.y * size.height), size.minDimension * 0.102f, t, true) }
        }
      }
      Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.White).horizontalScroll(rememberScrollState()).padding(8.dp)) {
        Chip(if (dusk) "Day" else "Night") { dusk = !dusk; save() }
        for (s in Sticker.entries.take(model.unlocked)) Canvas(Modifier.size(64.dp).clickable { chosen = s }) {
          if (s == chosen) drawCircle(Pal.sun.copy(alpha = 0.45f))
          drawSticker(s, center, size.width * 0.39f, 0f, true)
        }
      }
    }
    if (model.unlocked > 0) Row(Modifier.align(Alignment.TopEnd).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      if (!scene) { val clock = rememberTicker()
        if (globe) Chip("Book", true) { globe = false }
        else Canvas(Modifier.size(64.dp).testTag("globe").clickable { globe = true; GameSound.play(Sfx.twinkle, 0.3f) }) { drawGlobeButton(clock.value) } }
      if (globe) return@Row
      if (scene) Chip("Undo") { if (tray.isNotEmpty()) { tray.removeAt(tray.lastIndex); save() } }
      Chip(if (scene) "Book" else "Play scene", true) { scene = !scene }
    }
  }
}
