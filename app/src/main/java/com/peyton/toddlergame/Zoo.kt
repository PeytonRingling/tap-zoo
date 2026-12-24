package com.peyton.toddlergame

import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.*
import kotlin.random.Random

internal enum class ZooPlace { GARDEN, DIG, CLINIC, TALE }

internal data class Page(val friend: Critter, val line: String, val item: Int)
internal val pages = listOf(
  Page(Critter.DUCK, "Pip found a seed. Tap the seed!", 0),
  Page(Critter.FROG, "Frog brought a drop of rain. Splash!", 1),
  Page(Critter.DUCK, "Up popped a flower for Pip!", 2),
  Page(Critter.OWL, "Owl found a tiny star. Can you touch it?", 3),
  Page(Critter.CAT, "Kitten gave the star a hug.", 4),
  Page(Critter.OWL, "The moon took it home. Good night, star!", 5)
)

internal class ZooModel(
  val sink: SoundSink = GameSound,
  private val random: Random = Random.Default,
  saved: List<Int> = emptyList(),
  private val save: (List<Int>) -> Unit = {},
  private val award: (String) -> Unit = {}
) {
  var w = 1f
  var h = 1f
  var t = 0f
  var place by mutableStateOf(ZooPlace.GARDEN)
    private set
  var page by mutableIntStateOf(0)
    private set
  var stars = 0
  /** Pages of the family's own story ([StoryPhotos]); they come after the two built-in stories, but open first. */
  var own = 0
  val inOwn get() = page >= pages.size
  /** Which page of its own story this is, and how many that story has. */
  val leaf get() = if (inOwn) page - pages.size else page % 3
  val leaves get() = if (inOwn) own else 3
  private fun lastPage() = leaf == leaves - 1
  private fun turned(p: Int) = when { p == pages.size + own -> 0; p == pages.size && own == 0 -> 0; else -> p }
  /** When a family photo was tapped: its line is read again. */
  var rereads by mutableIntStateOf(0)
    private set
  /** A family page: the photo and, beside it, the round arrow that turns the page, together in the middle. */
  val photoSize get() = min(w - 3.2f * r, h * .5f)
  private val left get() = (w - photoSize - 2.3f * r) / 2
  val photoSpot get() = Offset(left + photoSize / 2, h * .4f)
  val nextSpot get() = Offset(left + photoSize + 1.35f * r, h * .4f)
  private val friends = listOf(Critter.DUCK, Critter.CAT, Critter.FROG, Critter.DOG, Critter.ELEPHANT, Critter.LION)
  val unlocked get() = (2 + stars / 2).coerceIn(2, friends.size)
  // Save two independent decoration choices per resident, plus the last open habitat.
  private val home = IntArray(1 + friends.size * 2) { i ->
    if (i == 0) (saved.firstOrNull() ?: 0).coerceIn(friends.indices)
    else (saved.getOrNull(i) ?: ((i + 1) / 2 + i) % 2).coerceIn(0, 4)
  }
  val resident get() = home[0] % unlocked
  val friend get() = friends[resident]
  private fun plot(i: Int) = 1 + 2 * resident + i / 2
  fun decoration(i: Int) = home[plot(i)] % min(5, unlocked)
  private val careGuide = Guide()
  private val digGuide = Guide()
  val guide get() = if (place == ZooPlace.DIG) digGuide else careGuide
  var patient = random.nextInt(3)
    private set
  val animal get() = friends[patient]
  var need = random.nextInt(3)
    private set
  val dug = IntArray(3)
  var built = 0
    private set
  val assembly get() = dug.all { it >= 2 }
  var finished = false
    private set
  var last = -10f
    private set
  var hint = -10f
    private set
  var chosen = -1
    private set
  private var lastDig = -1f
  private val tools = mutableListOf(0, 1, 2)
  fun tool(i: Int) = tools[i]
  private var options = 3
  val count get() = if (place == ZooPlace.CLINIC) options else 3
  val target get() = when (place) {
    ZooPlace.CLINIC -> tools.indexOf(need)
    ZooPlace.DIG -> if (assembly) built else dug.indexOfFirst { it < 2 }
    else -> 1
  }
  val r get() = min(w * .135f, h * .105f)
  val middle get() = Offset(w * .5f, h * .325f)
  fun slot(i: Int) = Offset(w * (.5f + (i - (count - 1) / 2f) * min(.31f, 3.4f * r / w)), h * .62f)
  fun tab(i: Int) = Offset(w * (.5f + (i - 1.5f) * min(.245f, r * 2.7f / w)), h * .875f)
  private fun shuffle() {
    options = if (PlayOptions.adaptive && careGuide.level < 2) 2 else 3
    tools.shuffle(random)
    if (tools.indexOf(need) >= count) java.util.Collections.swap(tools, 2, random.nextInt(count))
  }
  init { shuffle() }

  fun tick(dt: Float) {
    if (!dt.isFinite() || dt <= 0f) return
    t += dt
    if (page >= pages.size + own) page = 0   // the story was taken away
    if (finished && t - last > 2.1f) {
      if (place == ZooPlace.TALE) { page = turned(page + 1); last = t }
      if (place == ZooPlace.DIG) { built = 0; dug.fill(0) }
      if (place == ZooPlace.CLINIC) {
        patient = (patient + 1 + random.nextInt(2)) % 3
        need = (need + 1 + random.nextInt(2)) % 3
        shuffle()
      }
      finished = false
      chosen = -1
    }
  }
  private fun win() {
    finished = true
    sink.play(Sfx.twinkle, .44f)
    sink.haptic(true)
    award("zoo." + place.name + if (place != ZooPlace.TALE) "" else if (inOwn) "family" else page / 3)
  }
  fun tap(p: Offset, rub: Boolean = false) {
    if (!p.x.isFinite() || !p.y.isFinite() || w < 2 || h < 2) return
    if (p.y >= h * .755f) {
      if (rub) return
      val tab = (0..3).minBy { abs(p.x - tab(it).x) }
      if (place.ordinal == tab) {
        if (place == ZooPlace.TALE) page = turned(if (inOwn) 0 else if (page < 3) 3 else pages.size)
        else return
      } else if (tab == ZooPlace.TALE.ordinal && own > 0) page = pages.size
      place = ZooPlace.entries[tab]
      last = t - .1f
      if (built == 3) { built = 0; dug.fill(0) }
      finished = false; chosen = -1; hint = -10f
      shuffle()
      sink.play(Sfx.xylo[tab], .32f)
      return
    }
    if (finished || (rub && (place != ZooPlace.DIG || assembly || t - lastDig < .15f))) return
    if (!rub && t - last < .09f) return
    last = t
    val i = (0 until count).minBy { abs(p.x - slot(it).x) }
    chosen = i
    when (place) {
      ZooPlace.GARDEN -> {
        if (i == 1) home[0] = (resident + 1) % unlocked
        else home[plot(i)] = (decoration(i) + 1) % min(5, unlocked)
        save(home.toList())
        if (i == 1) sink.animalTap(friend, 0) else sink.play(Sfx.xylo[decoration(i)], .4f)
      }
      ZooPlace.DIG -> {
        lastDig = t
        if (!assembly) {
          val hole = if (dug[i] < 2) i else target
          chosen = hole
          dug[hole]++
          sink.play(if (dug[hole] == 2) Sfx.chime else Sfx.scrub, .32f)
          sink.haptic()
        } else {
          val match = i == built
          if (PlayOptions.adaptive) guide.hit(match)
          if (!match && PlayOptions.adaptive && guide.level > 0 && t - hint > 2f) {
            hint = t; sink.play(Sfx.plip, .3f); return
          }
          chosen = built
          sink.play(Sfx.xylo[built++], .42f)
          if (built == 3) win()
        }
      }
      ZooPlace.CLINIC -> {
        if (p.y < .49f * h) {
          hint = t; sink.animal(animal, .65f); return
        }
        val match = tool(i) == need
        val assisted = t - hint < 2f
        if (PlayOptions.adaptive) guide.hit(match && !assisted)
        if (match || assisted) {
          chosen = target
          sink.animal(animal, .65f)
          win()
        } else { hint = t; sink.play(Sfx.plip, .3f) }
      }
      ZooPlace.TALE -> {
        if (inOwn && (p - nextSpot).getDistance() > r * 1.15f && p.x < nextSpot.x) { rereads++; return }
        if (!inOwn && p.x < w * .46f) { sink.animal(pages[page].friend); return }
        sink.play(Sfx.bells[page % Sfx.bells.size], .4f)
        if (lastPage()) win() else finished = true
      }
    }
  }

}

// Only use an installed offline English voice. A missing engine leaves the illustrated text playable.
internal class Speaker(private val tts: TextToSpeech, private val owner: androidx.lifecycle.LifecycleOwner) {
  /** Says [text] at the sound effects volume, cutting off what it was saying. Silent while the app is behind something else. */
  fun say(text: String) {
    if (Audio.volume <= 0 || !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
    val args = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, Audio.volume.coerceIn(0f, 1f)) }
    runCatching { tts.speak(text, TextToSpeech.QUEUE_FLUSH, args, text) }
  }
}

/** The phone's own offline English voice, or null while it starts and on phones without one. */
@Composable internal fun rememberSpeaker(): State<Speaker?> {
  val context = LocalContext.current.applicationContext
  val owner = LocalLifecycleOwner.current
  val speaker = remember { mutableStateOf<Speaker?>(null) }
  DisposableEffect(owner) {
    var alive = true
    var engine: TextToSpeech? = null
    val main = android.os.Handler(android.os.Looper.getMainLooper())
    engine = runCatching {
      TextToSpeech(context) { status ->
        main.post {
          val tts = engine
          if (alive && status == TextToSpeech.SUCCESS && tts != null) runCatching configure@{
            val voice = tts.voices.firstOrNull { it.locale.language == "en" && !it.isNetworkConnectionRequired &&
              "notInstalled" !in it.features } ?: return@configure
            if (tts.setVoice(voice) == TextToSpeech.SUCCESS) {
              tts.setSpeechRate(.82f)
              speaker.value = Speaker(tts, owner)
            }
          }
        }
      }
    }.getOrNull()
    val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) engine?.stop() }
    owner.lifecycle.addObserver(observer)
    onDispose { alive = false; owner.lifecycle.removeObserver(observer); engine?.stop(); engine?.shutdown() }
  }
  return speaker
}

@Composable private fun ReadPage(page: Int) {
  val speaker by rememberSpeaker()
  LaunchedEffect(speaker, page) { speaker?.say(pages[page].line) }
}

/** The parent's own voice, or the phone's voice reading the words under the photo. */
@Composable private fun ReadOwnPage(photo: java.io.File, again: Int) {
  val c = LocalContext.current; val speaker by rememberSpeaker(); val store = remember { FamilyStore(StoryPhotos.root(c)) }
  LaunchedEffect(photo, again) { if (store.hasVoice(photo)) VoicePlayer.play(store.voiceFor(photo)) }
  LaunchedEffect(speaker, photo, again) { if (!store.hasVoice(photo)) speaker?.say(faceName(photo)) }
  DisposableEffect(photo) { onDispose { VoicePlayer.stop() } }
}

@Composable internal fun ZooScreen(stars: Int) {
  val m = remember {
    ZooModel(saved = Prefs.sp?.getString("zoo.home", null)?.split(",")?.map { it.toIntOrNull() ?: 0 }.orEmpty(),
      save = { Prefs.sp?.edit()?.putString("zoo.home", it.joinToString(","))?.apply() },
      award = { Finds.award?.invoke(it) })
  }
  m.stars = stars
  val story = StoryPhotos.faces(); m.own = story.size
  val mine = if (m.place == ZooPlace.TALE && m.inOwn) story.getOrNull(m.leaf) else null
  if (mine != null) ReadOwnPage(mine.first, m.rereads) else if (m.place == ZooPlace.TALE && !m.inOwn) ReadPage(m.page)
  val clock = rememberTicker { dt, _ -> m.tick(dt) }
  Box(Modifier.fillMaxSize()) {
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.w = it.width.toFloat(); m.h = it.height.toFloat() }
    .multiTouch(m, onDown = { _, p -> m.tap(p) }, onMove = { _, p -> m.tap(p, true) })) {
    drawZoo(m, clock.value, mine?.second)
  }
    val line = if (mine != null) faceName(mine.first) else pages.getOrNull(m.page)?.line.orEmpty()
    if (m.place == ZooPlace.TALE && line.isNotBlank()) BasicText(line,
      Modifier.align(Alignment.TopCenter).padding(top = 24.dp, start = 72.dp, end = 40.dp),
      style = TextStyle(color = if (m.page !in 3..5) Color(0xFF174957) else Color.White,
        fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center))
  }
}
