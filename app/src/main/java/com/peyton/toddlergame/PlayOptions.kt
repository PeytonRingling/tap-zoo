package com.peyton.toddlergame

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.*

internal fun insideHold(p: Offset, w: Int, h: Int) = p.x >= 0 && p.y >= 0 && p.x < w && p.y < h

internal object PlayOptions {
  /** The parent's own switch ([calm] is also on in the evening). */
  var calmChosen by mutableStateOf(false)
  /** Evening mode is on right now ([Evening.check]). */
  var dusk by mutableStateOf(false)
  var calm: Boolean get() = calmChosen || dusk || car; set(v) { calmChosen = v }
  /** Quiet car mode (v16): soft, no vibration, and only games that ask for no tilting, shouting or fast tapping ([RIDE]). */
  var car by mutableStateOf(false)
  /** How old the child is ([Ages]); the child who is playing, like the three below. */
  var age by mutableStateOf(Ages.ANY)
  /** Easier to see and tap (v16, [Ease]): outlines and stronger colors, fewer and bigger things, less that moves by itself. */
  var contrast by mutableStateOf(false)
  var big by mutableStateOf(false)
  var lessMotion by mutableStateOf(false)
  /** Less motion, by the parent's switch or because the phone's own animations are off. */
  val still get() = lessMotion || Ease.phoneStill
  /** The holidays that decorate the map ([Holiday]). None until a parent picks them. */
  var holidays by mutableStateOf(emptySet<Holiday>())
  /** When evening mode starts, in minutes after midnight; 0 = never ([Evening]). */
  var evening by mutableIntStateOf(0)
  /** About eight games on the home screen, some of them new each week ([Rotation]). */
  var few by mutableStateOf(true)
  var skips by mutableIntStateOf(0)
  /** My words: a second word per picture, taking turns ([WordVoices]). */
  var twoWords by mutableStateOf(false)
  var adaptive by mutableStateOf(false)
  /** The parrot may listen ([ParrotModel]). Off until a parent turns it on. */
  var parrot by mutableStateOf(false)
  var minutes by mutableIntStateOf(0)
  /** [minutes] is for the whole day ([DayUse]) instead of for one session. */
  var daily by mutableStateOf(false)
  var pins by mutableStateOf(emptyList<Mode>())
  var slowMotion = true
  /** Snow, leaves or flowers on the world map and in three games, by the phone's date ([Season]). */
  var seasons by mutableStateOf(true)
  var hasPin by mutableStateOf(false)
  fun load() {
    val p = Prefs.sp ?: return
    calmChosen = p.getBoolean("calm", false)
    evening = p.getInt("evening", 0).takeIf { it in Evening.TIMES } ?: 0
    dusk = Evening.now()
    few = p.getBoolean("few", true)
    twoWords = p.getBoolean("twowords", false)
    skips = p.getInt("fewskips", 0).coerceIn(0, 9999)
    adaptive = p.getBoolean("adaptive", false)
    parrot = p.getBoolean("parrot", false)
    minutes = p.getInt("limit", 0)
    daily = p.getBoolean("limitdaily", false)
    seasons = p.getBoolean("seasons", true)
    car = p.getBoolean("car", false)
    age = Ages.entries.find { it.name == p.getString("age", "") } ?: Ages.ANY
    contrast = p.getBoolean("contrast", false); big = p.getBoolean("bigtaps", false); lessMotion = p.getBoolean("lessmotion", false)
    holidays = p.getString("holidays", "")!!.split(",").mapNotNull { n -> Holiday.entries.find { it.name == n } }.toSet()
    pins = p.getString("pinned", "")!!.split(",").mapNotNull { n -> Mode.TILES.find { it.name == n } }
    hasPin = p.contains("parentCode")
  }
  /** Pinned games lead the tile menu; in the evening Bedtime leads them. */
  fun pinnedFirst(list: List<Mode>) = front().filter { it in list }.let { f -> f + list.filterNot { it in f } }
  fun front() = if (dusk) listOf(Mode.BEDTIME) + (pins - Mode.BEDTIME) else pins
  /** The games on the home screen today, out of those a parent left on. */
  fun shown(enabled: Set<Mode>, day: Long): Set<Mode> {
    val on = if (car) enabled.filter { it in RIDE }.toSet().ifEmpty { enabled } else enabled
    return if (few) Rotation.shown(on, pins, day, skips) else on
  }
  /** Slow games that are fine on a lap in a moving car. */
  val RIDE = setOf(Mode.PAINT, Mode.AQUARIUM, Mode.ANIMALS, Mode.FLAP, Mode.PEEKABOO, Mode.ZOO, Mode.SHADOW, Mode.SORT, Mode.PUZZLE, Mode.POST, Mode.DRESS, Mode.FACES, Mode.TEA, Mode.PLANTS, Mode.FAMILY, Mode.WORDS, Mode.WORDBOOK, Mode.BARN, Mode.BEDTIME)
  fun save() {
    Prefs.sp?.edit()?.putBoolean("calm", calmChosen)?.putInt("evening", evening)?.putBoolean("few", few)?.putInt("fewskips", skips)?.putBoolean("twowords", twoWords)?.putBoolean("adaptive", adaptive)?.putBoolean("parrot", parrot)?.putInt("limit", minutes)?.putBoolean("limitdaily", daily)?.putBoolean("seasons", seasons)
      ?.putBoolean("car", car)?.putString("age", age.name)?.putBoolean("contrast", contrast)?.putBoolean("bigtaps", big)?.putBoolean("lessmotion", lessMotion)
      ?.putString("holidays", holidays.joinToString(",") { it.name })?.putString("pinned", pins.joinToString(",") { it.name })?.apply()
    applyVolume()
  }
  fun applyVolume() {
    Audio.volume = Prefs.volumeGain(Prefs.volume)
    BgMusic.musicGain = Prefs.volumeGain(Prefs.musicVolume)
    BgMusic.refresh()
  }
  private fun key(digits: String, salt: ByteArray): ByteArray {
    val spec = PBEKeySpec(digits.toCharArray(), salt, 120000, 256)
    return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
  }
  suspend fun setCode(digits: String?) {
    val code = digits?.let {
      val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
      withContext(Dispatchers.Default) { Base64.encodeToString(salt + key(it, salt), Base64.NO_WRAP) }
    }
    Prefs.sp?.edit()?.putString("parentCode", code)?.apply()
    hasPin = code != null
  }
  suspend fun matches(digits: String): Boolean {
    val encoded = Prefs.sp?.getString("parentCode", null) ?: return false
    return withContext(Dispatchers.Default) {
      val data = Base64.decode(encoded, Base64.NO_WRAP)
      data.size == 48 && java.security.MessageDigest.isEqual(data.copyOfRange(16, 48), key(digits, data.copyOf(16)))
    }
  }
}

@Composable internal fun Chip(text: String, active: Boolean = false, tag: String = "", click: () -> Unit) {
  Box((if (tag.isEmpty()) Modifier else Modifier.testTag(tag)).defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
    .background(if (active) Color(0xFF26558C) else Color(0xFFE7EFFB), RoundedCornerShape(16.dp))
    .clickable(onClick = click).padding(12.dp), contentAlignment = Alignment.Center) {
    BasicText(text, style = TextStyle(fontSize = 16.sp, color = if (active) Color.White else Color(0xFF213451)))
  }
}

@Composable internal fun CodePad(setup: Boolean, cancel: () -> Unit, accept: () -> Unit) {
  var first by remember { mutableStateOf("") }
  var digits by remember { mutableStateOf("") }
  var error by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  // the pad takes every touch on it: a miss between two keys fell through to the dimmed background and closed the pad
  Column(Modifier.pointerInput(Unit) { detectTapGestures { } }.background(Color.White, RoundedCornerShape(24.dp)).verticalScroll(rememberScrollState()).padding(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
    if (setup) BasicText("Keep this PIN somewhere safe. You need it to reopen settings.")
    BasicText(if (!setup) "Parent PIN" else if (first.isEmpty()) "Choose four digits" else "Repeat your PIN")
    BasicText(error + "  " + "●".repeat(digits.length) + "○".repeat(4 - digits.length))
    for (row in listOf("123","456","789","←0×")) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      for (key in row) Chip(key.toString()) {
        if (!busy) when (key) {
          '×' -> cancel()
          '←' -> digits = digits.dropLast(1)
          else -> {
            error = ""; digits += key
            if (digits.length == 4) {
              val code = digits; digits = ""
              if (setup && first.isEmpty()) first = code
              else {
                busy = true
                scope.launch {
                  if (setup && first == code) { PlayOptions.setCode(code); accept() }
                  else if (!setup && PlayOptions.matches(code)) accept()
                  else { first = ""; error = "Try again"; delay(700) }
                  busy = false
                }
              }
            }
          }
        }
      }
    }
    Chip("Cancel", click = cancel)
  }
}

@Composable internal fun ParentGate(cancel: () -> Unit, accept: () -> Unit) {
  Box(Modifier.fillMaxSize().background(Color(0xCC152444)).clickable(enabled = true) { cancel() },
    contentAlignment = Alignment.Center) { CodePad(false, cancel, accept) }
}

@Composable internal fun SessionClock(active: Boolean, tick: (Float) -> Unit) {
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  val update by rememberUpdatedState(tick)
  LaunchedEffect(active, lifecycle) {
    if (active) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      var last = android.os.SystemClock.elapsedRealtime()
      while (true) {
        delay(1000)
        val now = android.os.SystemClock.elapsedRealtime()
        update((now - last) / 1000f)
        last = now
      }
    }
  }
}

@Composable internal fun RestScreen(daily: Boolean = false) {
  Box(Modifier.fillMaxSize().background(Color(0xFF203257)), contentAlignment = Alignment.Center) {
    // the owl from the goodbye has fallen asleep; a still picture, so the phone can rest too
    Canvas(Modifier.fillMaxSize()) { val mm = size.minDimension
      for (i in 0 until 9) drawStar(Offset(size.width * ((i * 0.37f + 0.11f) % 1f), size.height * ((i * 0.23f + 0.07f) % 0.35f)), mm * 0.009f, Color.White.copy(alpha = 0.6f))
      drawCircle(Color(0xFFFFF1B8), mm * 0.07f, Offset(size.width * 0.82f, mm * 0.17f))
      drawCritter(Critter.OWL, Offset(size.width / 2, size.height - mm * 0.18f), mm * 0.13f, Offset.Zero, 1f, 0f) }
    BasicText(if (daily) "All done for today\n\nHold the gear for another turn" else "Time for a little rest\n\nHold the gear to start again", style = TextStyle(color = Color.White, fontSize = 21.sp))
  }
}

/** The screen stays on while someone plays; after [Awake.IDLE_MINUTES] without a touch the phone may sleep as usual, so a phone left
 *  on the sofa doesn't run its battery down. True = keep it on. Counts only while the app is in front. */
@Composable internal fun rememberAwake(touched: BooleanArray): MutableState<Boolean> {
  val awake = remember { mutableStateOf(true) }
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(awake.value, lifecycle) {
    if (awake.value) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      var quiet = 0
      while (quiet < Awake.IDLE_MINUTES) { delay(60_000); if (touched[0]) { touched[0] = false; quiet = 0 } else quiet++ }
      awake.value = false
    }
  }
  return awake
}
internal object Awake {
  const val IDLE_MINUTES = 5
  fun apply(window: android.view.Window?, on: Boolean) {
    val flag = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
    if (on) window?.addFlags(flag) else window?.clearFlags(flag)
  }
}
