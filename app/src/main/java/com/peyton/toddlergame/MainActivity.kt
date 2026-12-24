package com.peyton.toddlergame

import android.os.Build
import android.os.Bundle
import android.os.Vibrator
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.max
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    Problems.install(this)
    super.onCreate(savedInstanceState)
    Prefs.init(this)
    val app = applicationContext
    window.decorView.postOnAnimation {
      if (!isDestroyed && !isFinishing) {
        AnimalSounds.init(app)
        Sfx.warmOnce(app)
      }
    }
    Audio.volume = Prefs.volumeGain(Prefs.volume); BgMusic.musicGain = Prefs.volumeGain(Prefs.musicVolume); Fx.haptics = Prefs.haptics
    @Suppress("DEPRECATION") run { Fx.vib = getSystemService(Vibrator::class.java) }
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    WindowCompat.setDecorFitsSystemWindows(window, false)
    // Draw under the camera cutout on every edge (outer + inner Pixel Fold screens).
    if (Build.VERSION.SDK_INT >= 30) window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    else if (Build.VERSION.SDK_INT >= 28) window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) { override fun handleOnBackPressed() {} })
    hideBars()
    intent?.let { handleInstallResult(it) }
    val start = (if (savedInstanceState == null) Shortcuts.game(intent) else null)?.also { Prefs.recordPlay(it) }?.name ?: if (!PlayOptions.hasPin && PlayOptions.minutes == 0) intent?.getStringExtra("screen") else null
    setContent { App(start, onExit = { unlock(); finishAndRemoveTask() }, onLock = { on -> if (on) lock() else unlock() }) }
  }
  override fun onResume() { super.onResume(); Audio.start(); BgMusic.resume(); Lullaby.resume(); AnimalSounds.resume(); Ease.load(this); hideBars()
    if (Prefs.kidLock && !askedThisSession) { askedThisSession = true; window.decorView.post { lock() } }
    Updater.onResume(this, lifecycleScope) }

  // ------------------------------------------------------------ app updates (Parent settings only)
  // Screen pinning blocks Android's install prompt and the "install unknown apps" page, so updates unpin first;
  // "Back to play" pins again.
  fun checkForUpdates() = Updater.checkNow(this, lifecycleScope)
  fun installUpdate() { unlock(); Updater.downloadAndInstall(this, lifecycleScope) }
  fun allowInstalls() { unlock(); try { startActivity(Updater.permissionIntent(this)) } catch (_: Exception) {} }
  override fun onNewIntent(intent: android.content.Intent) {
    super.onNewIntent(intent)
    handleInstallResult(intent)
    Shortcuts.game(intent)?.let { Shortcuts.asked = it }
  }
  private fun handleInstallResult(intent: android.content.Intent) {
    if (intent.action == Updater.ACTION_STATUS) Updater.onStatus(this, intent)?.let { confirm ->
      askedThisSession = true
      unlock()
      try { startActivity(confirm) } catch (_: Exception) { Updater.ui = Updater.ui.copy(phase = UpdPhase.ERROR, message = "Android didn't show the install prompt.") }
    }
  }
  private var askedThisSession = false
  /** Screen pinning (lock task). Without device-owner, Android shows a one-time confirm; unpinning then needs the PIN if enabled. */
  fun lock() { if (!Prefs.kidLock || isLocked()) return; try { startLockTask() } catch (_: Exception) {} }
  fun unlock() { if (!isLocked()) return; try { stopLockTask() } catch (_: Exception) {} }
  private fun isLocked() = (getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager).lockTaskModeState != android.app.ActivityManager.LOCK_TASK_MODE_NONE
  override fun onPause() { super.onPause(); VoicePlayer.stop(); Audio.stop(); BgMusic.pause(); Lullaby.pause(); AnimalSounds.pause() }
  override fun onDestroy() { super.onDestroy(); if (isFinishing) AnimalSounds.release() }
  override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) hideBars() }
  private fun hideBars() {
    WindowInsetsControllerCompat(window, window.decorView).apply {
      hide(WindowInsetsCompat.Type.systemBars())
      systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
  }
}

/** Games where the sounds are the point: nothing else marches or calls over them. */
private val QUIET = setOf(Mode.BEDTIME, Mode.WHERE, Mode.HIDE, Mode.FAMILY, Mode.WORDS, Mode.NOSE, Mode.PHONE, Mode.CARE, Mode.PARROT, Mode.CAKE, Mode.MEMORY, Mode.BAND, Mode.WORDBOOK)

@Composable
fun App(start: String?, onExit: () -> Unit, onLock: (Boolean) -> Unit = {}) {
  var screen by remember { mutableStateOf(start?.let { runCatching { Mode.valueOf(it) }.getOrNull() }) }
  var settings by remember { mutableStateOf(start == "SETTINGS" && !PlayOptions.hasPin) }
  var gate by remember { mutableStateOf(false) }
  // playtime: per session it lives in this activity; per day it carries on from what was used today (DayUse)
  var expired by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(PlayOptions.daily && PlayOptions.minutes > 0 && DayUse.read() >= PlayOptions.minutes * 60) }
  var elapsed by androidx.compose.runtime.saveable.rememberSaveable(PlayOptions.minutes, PlayOptions.daily) { mutableStateOf(if (PlayOptions.daily) DayUse.read() else 0f) }
  var playDay by androidx.compose.runtime.saveable.rememberSaveable { mutableLongStateOf(DayUse.today()) }
  var gamesDay by remember { mutableLongStateOf(DayUse.today()) }   // which week's games are out; it only moves on between games
  fun newDay() { val d = DayUse.today(); if (screen == null) gamesDay = d; if (d != playDay) { playDay = d; if (PlayOptions.daily) { elapsed = 0f; expired = false } } }
  fun parents() { if (PlayOptions.hasPin) gate = true else settings = true }
  fun resumePlay() {
    elapsed = DayUse.afterSettings(elapsed, PlayOptions.minutes, expired); if (PlayOptions.daily) DayUse.write(elapsed)
    expired = false; settings = false; onLock(true)
  }
  // v14: home is the play world unless a parent picked the tile menu; "MENU"/"WORLD" force one (screenshots, tests).
  var homeMap by remember { mutableStateOf(when (start) { "MENU" -> false; "WORLD" -> true; else -> Prefs.homeMap }) }
  var area by remember { mutableStateOf<Area?>(null) }
  // v14 stars: active play earns them (StarBank); the toast shows each new one flying into the jar
  val bank = remember { Prefs.starBank() }
  var earned by remember { mutableIntStateOf(0) }
  var celebration by remember { mutableStateOf<Sticker?>(null) }
  fun reward(discovery: String? = null) {
    Prefs.saveStars(bank, discovery); earned++
    GameSound.play(Sfx.twinkle, 0.35f)
    celebration = Sticker.entries.firstOrNull { it.need == bank.stars }
  }
  DisposableEffect(bank) {
    Finds.award = { key ->
      if (Prefs.sp?.contains("found.$key") == false && bank.discovery(java.time.LocalDate.now().toEpochDay())) {
        reward(key)
      }
    }
    onDispose { Finds.award = null }
  }
  var enabled by remember { mutableStateOf(Prefs.enabled) }
  // v14: every trip between screens goes through one iris (Transition.kt) that opens from her last touch
  var iris by remember { mutableStateOf<Iris?>(null) }
  val lastDown = remember { floatArrayOf(Float.NaN, Float.NaN) }
  val touched = remember { booleanArrayOf(false) }; val touchedAt = remember { longArrayOf(android.os.SystemClock.elapsedRealtime()) }; val awake = rememberAwake(touched)
  fun go(to: Mode?) { if (iris == null && to != screen) iris = Iris(to, Offset(lastDown[0], lastDown[1])) }
  val menuOrder = remember { MenuOrder() }
  val shown = PlayOptions.shown(enabled, gamesDay)
  var musicSlots by remember { mutableStateOf(Prefs.musicSlots) }
  var musicVol by remember { mutableIntStateOf(Prefs.musicVolume) }
  // a restored backup: this screen takes over everything it had read before
  val seen = remember { Prefs.loaded }
  fun adopt() { bank.adopt(Prefs.starBank()); enabled = Prefs.enabled; homeMap = Prefs.homeMap; area = null; musicSlots = Prefs.musicSlots; musicVol = Prefs.musicVolume; menuOrder.refresh() }
  LaunchedEffect(Prefs.loaded) { if (Prefs.loaded != seen) adopt() }
  val ctx = androidx.compose.ui.platform.LocalContext.current
  LaunchedEffect(Unit) { Photos.loadAsync(ctx.applicationContext); WordPhotos.loadAsync(ctx.applicationContext); StoryPhotos.loadAsync(ctx.applicationContext); Paintings.loadAsync(ctx.applicationContext) }
  val archive = rememberFamilyArchive()
  // two children: who is playing is asked when the app opens and when the picture on the home screen is tapped; each has their own playtime
  var asking by remember { mutableStateOf(Kids.two && start == null) }
  val other = androidx.compose.runtime.saveable.rememberSaveable { floatArrayOf(0f, 0f) }
  val playing = remember { intArrayOf(Kids.now) }
  fun changed() { val child = Kids.now; if (child == playing[0]) return
    other[playing[0]] = elapsed; playing[0] = child; adopt()
    elapsed = if (PlayOptions.daily) DayUse.read() else other[child]; expired = PlayOptions.minutes > 0 && elapsed >= PlayOptions.minutes * 60
  }
  fun play(child: Int) { asking = false; if (child != Kids.now) { Prefs.saveStars(bank); Kids.choose(ctx.applicationContext, child); changed() } }
  LaunchedEffect(Kids.two, Kids.now) { if (!Kids.two) asking = false; changed() }   // switched off in Parent settings: back to the first child
  WatchFold()
  // Bedtime looks after the screen itself (it lets the phone sleep once everyone is asleep)
  LaunchedEffect(awake.value, expired, screen) { if (screen != Mode.BEDTIME) Awake.apply((ctx as? android.app.Activity)?.window, awake.value && !expired) }
  // hold the app icon: Bedtime and the pinned games
  LaunchedEffect(settings, enabled, PlayOptions.pins) { if (!settings) Shortcuts.update(ctx.applicationContext) }
  LaunchedEffect(Shortcuts.asked, settings, gate) { Shortcuts.asked?.let { if (!settings && !gate) { Shortcuts.asked = null; if (!expired) { Prefs.recordPlay(it); go(it) } } } }
  SideEffect { Problems.game = screen; PlayOptions.slowMotion = screen !in QUIET && screen != Mode.PIANO }
  SessionClock(!settings && !gate && !expired && !asking && screen != Mode.BEDTIME && PlayOptions.minutes > 0) { seconds ->
    newDay(); elapsed += seconds; if (PlayOptions.daily) DayUse.write(elapsed)
    if (elapsed >= PlayOptions.minutes * 60) {
      expired = true; iris = null; screen = null; area = null
    }
  }
  // the last minute of playtime sinks gently instead of stopping dead (Goodbye); Bedtime has its own wind-down
  val left by remember(PlayOptions.minutes) { derivedStateOf { Goodbye.left(PlayOptions.minutes, elapsed) } }
  val ending = !expired && screen != Mode.BEDTIME && left < Goodbye.LAST
  LaunchedEffect(left, ending, screen, expired) { if (screen != Mode.BEDTIME && !expired) BgMusic.setFade(if (ending) Goodbye.music(left) else 1f) }
  // minutes per game for the parent summary
  val counter = remember { PlayCounter() }
  SessionClock(screen != null && !settings && !gate && !expired) { s -> counter.tick(screen, s, (android.os.SystemClock.elapsedRealtime() - touchedAt[0]) / 1000f) }
  DisposableEffect(screen, settings) { onDispose { counter.flush() } }
  LaunchedEffect(screen, musicSlots, musicVol, expired) {
    val pick = MusicDirector.trackFor(screen, musicSlots, musicVol) { BgMusic.has(ctx, it) }
    // a parent's own lullaby takes the music's place at bedtime
    if (!expired && screen == Mode.BEDTIME && musicVol > 0 && Lullaby.start(ctx)) { BgMusic.stop(); return@LaunchedEffect }
    Lullaby.stop()
    if (!expired && pick != null) BgMusic.play(ctx, pick) else BgMusic.stop()
  }
  val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
  // opened again on another day: the rest is over
  LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) { newDay() } }
  // evening comes, and next week's games appear, only while she is on the home screen
  LaunchedEffect(lifecycle, screen, PlayOptions.evening) { if (screen == null) lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
    while (true) { Evening.check(); Birthdays.check(); newDay(); kotlinx.coroutines.delay(30_000) } } }
  LaunchedEffect(lifecycle, screen, settings, gate, expired) {
    if (!StarBank.earns(screen) || settings || gate || expired) return@LaunchedEffect
    lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
      var last = withFrameNanos { it }
      var day = java.time.LocalDate.now().toEpochDay()
      var dayAt = last
      try {
        while (true) {
          val n = withFrameNanos { it }
          if (n - dayAt > 60_000_000_000L) { day = java.time.LocalDate.now().toEpochDay(); dayAt = n }
          if (bank.tick((n - last) / 1e9f, screen, day)) reward()
          last = n
        }
      } finally {
        bank.pause()
        Prefs.saveStars(bank)
      }
    }
  }
  // half folded: the game lies on the lower half, friends stand on the upper one (Tabletop)
  val split = Tabletop.split?.takeIf { !settings && !gate && !expired && !asking }; val friends = remember { TableFriends() }
  val canvas = androidx.compose.ui.graphics.rememberGraphicsLayer(); val width = remember { intArrayOf(1) }
  val lower = with(androidx.compose.ui.platform.LocalDensity.current) { (split ?: 0f).toDp() }
  Box(Modifier.fillMaxSize().onSizeChanged { width[0] = max(1, it.width) }.pointerInput(Unit) {
    // sees every touch first without taking it, so games work exactly as before; a touch marks "she's playing"
    awaitPointerEventScope { while (true) { val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial); e.changes.firstOrNull { it.pressed && !it.previousPressed }?.let { bank.touch(); touched[0] = true; touchedAt[0] = android.os.SystemClock.elapsedRealtime(); awake.value = true; lastDown[0] = it.position.x; lastDown[1] = it.position.y; Tabletop.split?.let { s -> if (lastDown[1] > s) friends.follow(lastDown[0] / width[0]) } } } }
  }) {
   if (split != null) TopShow(Modifier.fillMaxWidth().height(lower), screen, friends, if (screen == Mode.PAINT) canvas else null)
   Box(Modifier.fillMaxSize().padding(top = lower).strongColors(PlayOptions.contrast).then(if (split != null && screen == Mode.PAINT) Modifier.drawWithContent { canvas.record { this@drawWithContent.drawContent() }; drawLayer(canvas) } else Modifier)) {
    // the iris hides the swap, so the content itself just changes (a short fade only for any direct jump without an iris)
    if (!expired) AnimatedContent(screen, transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(120)) }, label = "screens") { scr ->
      when (scr) {
        null -> if (homeMap) WorldScreen(shown, area, onFocus = { area = it }) { Prefs.recordPlay(it); go(it); onLock(true) }
                else MenuScreen(listOfNotNull(Mode.CAKE.takeIf { Birthdays.today != null }) + PlayOptions.pinnedFirst(menuOrder.order.filter { it in shown }) + listOfNotNull(Mode.BOOK.takeIf { Kids.two })) { Prefs.recordPlay(it); go(it); onLock(true) }
        Mode.BALLOONS -> BalloonsScreen()
        Mode.AQUARIUM -> AquariumScreen()
        Mode.DRUMS -> DrumsScreen()
        Mode.BEDTIME -> BedtimeScreen()
        Mode.ANIMALS -> AnimalsScreen()
        Mode.BUBBLES -> BubblesScreen()
        Mode.PAINT -> PaintScreen()
        Mode.PEEKABOO -> PeekabooScreen()
        Mode.FIREWORKS -> FireworksScreen()
        Mode.FEED -> FeedScreen()
        Mode.WASH -> WashScreen()
        Mode.POND -> PondScreen()
        Mode.BALLPIT -> BallPitScreen()
        Mode.FLAP -> LiftFlapScreen()
        Mode.PIANO -> PianoScreen()
        Mode.ZOO -> ZooScreen(bank.stars)
        Mode.TRAIN -> TrainScreen()
        Mode.HIDE -> HideScreen()
        Mode.SHADOW -> ShadowScreen()
        Mode.SORT -> SortScreen()
        Mode.WORDS -> WordsScreen()
        Mode.TOGETHER -> TogetherScreen()
        Mode.COUNT -> CountScreen()
        Mode.DRESS -> DressScreen()
        Mode.BARN -> BarnScreen()
        Mode.NOSE -> NoseScreen()
        Mode.BLOCKS -> BlocksScreen()
        Mode.WHERE -> WhereScreen()
        Mode.FAMILY -> FamilyScreen()
        Mode.BOOK -> BookScreen()
        Mode.PHONE -> PhoneScreen()
        Mode.PUZZLE -> PuzzleScreen()
        Mode.CARE -> CareScreen()
        Mode.PARROT -> ParrotScreen()
        Mode.TEA -> TeaScreen()
        Mode.CAKE -> CakeScreen()
        Mode.MEMORY -> MemoryScreen()
        Mode.FACES -> FacesScreen()
        Mode.PLANTS -> PlantsScreen()
        Mode.POST -> PostScreen()
        Mode.BAND -> BandScreen()
        Mode.WORDBOOK -> WordBookScreen()
      }
    }
    if (!PlayOptions.calm && !PlayOptions.still && screen != null && screen !in QUIET && screen != Mode.BARN && screen != Mode.BOOK && screen != Mode.ZOO) ParadeOverlay()   // no surprise animals over a quiet night, a question or a voice
    // Block accidental edge back-swipes (Android caps exclusion at ~200dp per edge, so cover the middle band).
    for (al in listOf(Alignment.CenterStart, Alignment.CenterEnd)) Box(Modifier.align(al).width(28.dp).height(200.dp).systemGestureExclusion())
    if (screen == null && !homeMap && !Kids.two) BookButton(Modifier.align(Alignment.TopStart)) { go(Mode.BOOK); onLock(true) }
    if (screen == null && area == null && Kids.two) KidButton(Modifier.align(Alignment.TopStart)) { asking = true }
   }
    if (ending) GoodbyeOverlay(left)
    if (!expired) StarToast(earned, bank.stars)   // home too: the hidden tree and the clouds there give stars
    celebration?.let { s -> key(s) { StickerCelebration(s) { celebration = null } } }
    if (expired) RestScreen(PlayOptions.daily)
    if (expired && Kids.two) KidButton(Modifier.align(Alignment.TopStart)) { asking = true }   // the other one may have playtime left
    if (asking && !settings) KidPicker(::play)
    if (screen == null) HoldButton(Modifier.align(Alignment.TopEnd).padding(top = lower), gear = true) { parents() }
    else HoldButton(Modifier.align(Alignment.TopStart).padding(top = lower), gear = false) { menuOrder.refresh(); go(null) }
    iris?.let { ir -> IrisOverlay(ir, onSwap = { AnimalSounds.dropPending(); screen = it }, onDone = { iris = null }) }
    if (gate) ParentGate({ gate = false }, { gate = false; settings = true })
    if (settings) CompositionLocalProvider(LocalFamilyArchive provides archive) {
      SettingsPanel(enabled, onToggle = { mo ->
      val n = if (mo in enabled) enabled - mo else enabled + mo
      if (n.isNotEmpty()) { enabled = n; Prefs.enabled = n }
    }, onClose = { menuOrder.refresh(); asking = false; resumePlay() }, onExit = onExit, onKidLock = { on -> Prefs.kidLock = on; onLock(on) }, onMusicSlots = { musicSlots = it }, onMusicVolume = { musicVol = it },
      onBedtime = { resumePlay(); go(Mode.BEDTIME) },
      homeMap = homeMap, onHome = { homeMap = it; Prefs.homeMap = it; area = null })
    }
  }
}
