package com.peyton.toddlergame

import android.app.Activity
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
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.*
import kotlin.random.Random

/** Half-folded play (v15, TabletopTest): with the Fold standing like a small laptop, the game moves to the half that lies down, where her
 *  hands are, and the upright half shows friends who follow her finger (in Paint: her picture, standing up). Every game works there as it
 *  is, because all of them follow the size they get. Opened flat or folded shut, nothing is different. */
internal object Tabletop {
  /** Where the lying half starts, in px from the top of the window, or null when the phone isn't half folded. */
  var split by mutableStateOf<Float?>(null)
  /** From the fold's bounds in the window: only a half-opened fold lying across, near the middle, counts. */
  fun split(half: Boolean, across: Boolean, top: Int, bottom: Int, height: Int): Float? {
    if (!half || !across || height <= 0) return null
    val mid = (top + bottom) / 2f / height
    return if (mid in 0.35f..0.65f) bottom.toFloat() else null
  }
  /** Games where a sound is the question (or it is night): the friends above keep still and quiet there. */
  fun still(m: Mode?) = m == Mode.BEDTIME || m == Mode.WHERE || m == Mode.HIDE || m == Mode.BARN || m == Mode.MEMORY
  /** Games where somebody speaks: the friends above hop when touched, but don't talk over them. */
  fun hush(m: Mode?) = still(m) || m in setOf(Mode.FAMILY, Mode.WORDS, Mode.NOSE, Mode.COUNT, Mode.PHONE, Mode.PARROT, Mode.CAKE, Mode.ZOO, Mode.CARE, Mode.FACES, Mode.BAND, Mode.WORDBOOK)
}

/** Watches the hinge while the app is in front. */
@Composable internal fun WatchFold() {
  val act = androidx.activity.compose.LocalActivity.current ?: return
  val life = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(act, life) { life.repeatOnLifecycle(Lifecycle.State.STARTED) { try { follow(act) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { Tabletop.split = null } } }
}
private suspend fun follow(act: Activity) = androidx.window.layout.WindowInfoTracker.getOrCreate(act).windowLayoutInfo(act).collect { info ->
  val f = info.displayFeatures.filterIsInstance<androidx.window.layout.FoldingFeature>().firstOrNull()
  Tabletop.split = f?.let { Tabletop.split(it.state == androidx.window.layout.FoldingFeature.State.HALF_OPENED, it.orientation == androidx.window.layout.FoldingFeature.Orientation.HORIZONTAL,
    it.bounds.top, it.bounds.bottom, act.window.decorView.height) }
}

/** The friends on the upright half. */
internal class TableFriends(private val sink: SoundSink = GameSound, rnd: Random = Random.Default) {
  val who: List<Critter> = Critter.entries.shuffled(rnd).take(3)
  var t = 0f; private set
  val hopAt = FloatArray(3) { -10f }; val talkAt = FloatArray(3) { -10f }
  /** Where her finger last was, 0..1 across the game. */
  var eye = 0.5f; private set
  val parts = Particles(80); private var next = 0
  fun step(dt: Float) { val d = if (dt.isFinite()) dt.coerceIn(0f, 0.1f) else 0f; t += d; parts.step(d) }
  /** She touched the game below. */
  fun follow(x: Float) { if (!x.isFinite()) return; eye = x.coerceIn(0f, 1f); if (t - hopAt[next] > 0.25f) { next = (next + 1) % 3; hopAt[next] = t } }
  fun face(i: Int, w: Float, h: Float) = Offset(w * (0.2f + 0.3f * i), h * 0.56f)
  /** She touched the upright half: the nearest friend says hello. */
  fun touch(p: Offset, w: Float, h: Float, hush: Boolean = false) { if (!p.x.isFinite() || w <= 0f) return
    val i = (0..2).minBy { abs(face(it, w, h).x - p.x) }; hopAt[i] = t
    if (!hush && t - talkAt[i] > 1f) { talkAt[i] = t; sink.animal(who[i], 0.8f); sink.haptic(); parts.burst(face(i, w, h).x, face(i, w, h).y - h * 0.2f, 6, listOf(Pal.pink, Pal.sun), kind = 2, speed = h * 0.4f, size = h * 0.025f, up = h * 0.3f, decay = 0.9f) } }
}

/** The upright half: [mode]'s colors with three friends, a night sky in Bedtime, or [painting] (the picture she is making). */
@Composable internal fun TopShow(modifier: Modifier, mode: Mode?, m: TableFriends, painting: GraphicsLayer?) {
  val time = rememberTicker { dt, _ -> m.step(dt) }; val quiet by rememberUpdatedState(Tabletop.still(mode)); val hush by rememberUpdatedState(Tabletop.hush(mode))
  val seen = remember { arrayOf(Size.Zero) }
  Canvas(modifier.testTag("top_show").onSizeChanged { seen[0] = Size(it.width.toFloat(), it.height.toFloat()) }.multiTouch(Unit, onDown = { _, p -> if (!quiet) m.touch(p, seen[0].width, seen[0].height, hush) })) {
    val t = time.value; val w = size.width; val h = size.height; val mm = size.minDimension
    val (top, bottom) = mode?.let { MODE_BG[it] } ?: (Color(0xFFB9E2FF) to Color(0xFFE9F7DC)); val night = mode in listOf(Mode.BEDTIME, Mode.BARN, Mode.FIREWORKS, Mode.PAINT)
    modeBackdrop(top, if (night) top.darken(0.2f) else bottom, t, night = night, calm = true)
    if (night) for (i in 0 until 26) drawStar(Offset(w * ((i * 0.381966f) % 1f), h * ((i * 0.27f + 0.06f) % 0.9f)), mm * (0.006f + 0.004f * (i % 3)), Color.White.copy(alpha = 0.35f + 0.25f * sin(t * 0.8f + i)))
    if (mode == Mode.BEDTIME) { drawCircle(Color(0xFFFFF1B8), mm * 0.11f, Offset(w * 0.78f, h * 0.32f)); drawCircle(top, mm * 0.095f, Offset(w * 0.78f + mm * 0.05f, h * 0.32f - mm * 0.025f)); return@Canvas }
    if (painting != null && painting.size.width > 0) { // her picture on an easel, as she makes it
      val pw = painting.size.width.toFloat(); val ph = painting.size.height.toFloat(); val k = min(w * 0.8f / pw, h * 0.8f / ph); val a = Offset((w - pw * k) / 2, (h - ph * k) / 2 - h * 0.02f); val e = mm * 0.025f
      for (s in listOf(-1f, 1f)) drawLine(Color(0xFF9A6A3A), Offset(w / 2 + s * pw * k * 0.3f, h), Offset(w / 2 + s * pw * k * 0.12f, a.y), e, StrokeCap.Round)
      drawRoundRect(Color(0xFFD9A05B), a - Offset(e, e), Size(pw * k + e * 2, ph * k + e * 2), CornerRadius(e))
      translate(a.x, a.y) { scale(k, k, Offset.Zero) { drawLayer(painting) } }
      return@Canvas
    }
    drawOval(Color.White.copy(alpha = if (night) 0.12f else 0.45f), Offset(w * 0.04f, h * 0.84f), Size(w * 0.92f, h * 0.24f))
    val still = Tabletop.still(mode)
    for (i in 0..2) { val r = min(h * 0.19f, w * 0.11f); val hop = m.t - m.hopAt[i]; val up = if (!still && hop in 0f..0.45f) sin(hop / 0.45f * PI.toFloat()) * r * 0.45f else 0f; val talk = m.t - m.talkAt[i] in 0f..AnimalSounds.talkSecs(m.who[i]); val f = m.face(i, w, h) - Offset(0f, up + r * 0.7f)
      drawWholeFriend(m.who[i], f, r, t, if ((t + i) % 3.4f < 0.14f) 1f else 0f, if (talk) abs(sin(t * 10f)) else if (hop < 0.45f && !still) 0.5f else 0f, Offset(((m.eye * w - f.x) / w * 1.6f).coerceIn(-1f, 1f), 0.9f), arms = if (hop < 0.45f && !still) 1f else 0f) }
    m.parts.draw(this)
  }
}
