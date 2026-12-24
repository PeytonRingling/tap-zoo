package com.peyton.toddlergame

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Parent settings, in five pages (v15): one long list had grown to more than a dozen screens. The page stays where it was when a parent
 *  comes back. Every page is a column of cards that scrolls; the pages, the title and "Back to play" are always in view. */
internal enum class SettingsPage(val title: String) { PLAY("Play"), SOUND("Sound"), FAMILY("Family"), TIME("Time"), PHONE("Phone");
  companion object { var now by mutableStateOf(PLAY) } }

private val LABEL = TextStyle(fontSize = 18.sp, color = Color(0xFF333344), fontWeight = FontWeight.SemiBold)
private val NOTE = TextStyle(fontSize = 14.sp, color = Color(0xFF666677), lineHeight = 19.sp)
private val INK = Color(0xFF26558C)

@Composable
fun SettingsPanel(enabled: Set<Mode>, onToggle: (Mode) -> Unit, onClose: () -> Unit, onExit: () -> Unit, onKidLock: (Boolean) -> Unit = {},
                  onMusicSlots: (Set<MusicSlot>) -> Unit = {}, onMusicVolume: (Int) -> Unit = {}, onBedtime: () -> Unit = {},
                  homeMap: Boolean = Prefs.homeMap, onHome: (Boolean) -> Unit = {}) {
  val rec = rememberRecording()
  BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xCC101020)).pointerInput(Unit) { detectTapGestures { } }, contentAlignment = Alignment.Center) {
    // the pages stand beside the content where the screen is wide or low, above it on the folded phone
    val rail = maxWidth >= 680.dp; val low = maxHeight < 480.dp
    val body: @Composable (Modifier) -> Unit = { m ->
      val scroll = key(SettingsPage.now) { rememberScrollState() }
      Column(m.testTag("settings_panel").verticalScroll(scroll).padding(horizontal = 14.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (SettingsPage.now) {
          SettingsPage.PLAY -> PlayPage(enabled, onToggle, homeMap, onHome)
          SettingsPage.SOUND -> SoundPage(onMusicSlots, onMusicVolume)
          SettingsPage.FAMILY -> FamilyPage(rec)
          SettingsPage.TIME -> TimePage(onBedtime)
          SettingsPage.PHONE -> PhonePage(rec, onKidLock, onExit)
        }
      }
    }
    val frame = Modifier.padding(if (low) 8.dp else 18.dp).background(Color(0xFFEFF2F9), RoundedCornerShape(26.dp))
    if (rail) Row(frame.widthIn(max = 820.dp).fillMaxSize()) {
      Column(Modifier.width(150.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(if (low) 4.dp else 8.dp)) {
        BasicText("Parent settings", style = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color(0xFF222233)), modifier = Modifier.padding(6.dp))
        for (p in SettingsPage.entries) PageTab(p, true, low, rec, Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp)); BackToPlay(Modifier.fillMaxWidth(), onClose)
      }
      body(Modifier.weight(1f).fillMaxHeight())
    } else Column(frame.fillMaxSize()) {
      Row(Modifier.padding(start = 18.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText("Parent settings", style = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color(0xFF222233)), modifier = Modifier.weight(1f)); BackToPlay(Modifier, onClose) }
      Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (p in SettingsPage.entries) PageTab(p, false, low, rec, Modifier.weight(1f)) }
      body(Modifier.weight(1f).fillMaxWidth())
    }
  }
}

@Composable private fun BackToPlay(modifier: Modifier, onClose: () -> Unit) = Box(modifier.background(Color(0xFF2F9E55), RoundedCornerShape(16.dp)).clickable { onClose() }.padding(horizontal = 16.dp, vertical = 13.dp), contentAlignment = Alignment.Center) {
  BasicText("Back to play", style = LABEL.copy(color = Color.White, fontSize = 16.sp)) }

@Composable private fun PageTab(p: SettingsPage, wide: Boolean, low: Boolean, rec: Recording, modifier: Modifier) {
  val on = SettingsPage.now == p; val ink = if (on) Color.White else INK
  // a recording is never left behind on another page
  val m = modifier.testTag("page_${p.name.lowercase()}").background(if (on) INK else Color.White, RoundedCornerShape(16.dp)).clickable { if (rec.idle) SettingsPage.now = p }
  val icon: @Composable () -> Unit = { Canvas(Modifier.size(24.dp)) { drawPageIcon(p, ink) } }
  val text: @Composable () -> Unit = { BasicText(p.title, style = TextStyle(fontSize = if (wide) 16.sp else 13.sp, color = ink, fontWeight = FontWeight.SemiBold), maxLines = 1) }
  if (wide) Row(m.padding(horizontal = 12.dp, vertical = if (low) 8.dp else 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { icon(); text() }
  else Column(m.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) { icon(); text() }
}
private fun DrawScope.drawPageIcon(p: SettingsPage, ink: Color) { val s = size.minDimension; val c = center; val st = Stroke(s * 0.1f, cap = StrokeCap.Round)
  when (p) {
    SettingsPage.PLAY -> { for (i in 0..3) drawRoundRect(ink, Offset(c.x + (if (i % 2 == 0) -s * 0.42f else s * 0.06f), c.y + (if (i < 2) -s * 0.42f else s * 0.06f)), Size(s * 0.36f, s * 0.36f), CornerRadius(s * 0.1f)) }
    SettingsPage.SOUND -> drawNote(c + Offset(-s * 0.1f, s * 0.28f), s * 0.42f, ink)
    SettingsPage.FAMILY -> drawHeart(c + Offset(0f, -s * 0.02f), s * 0.4f, ink)
    SettingsPage.TIME -> { drawCircle(ink, s * 0.4f, c, style = st); drawLine(ink, c, c - Offset(0f, s * 0.24f), s * 0.1f, StrokeCap.Round); drawLine(ink, c, c + Offset(s * 0.17f, 0f), s * 0.1f, StrokeCap.Round) }
    SettingsPage.PHONE -> { drawRoundRect(ink, Offset(c.x - s * 0.26f, c.y - s * 0.43f), Size(s * 0.52f, s * 0.86f), CornerRadius(s * 0.1f), style = st); drawCircle(ink, s * 0.06f, c + Offset(0f, s * 0.26f)) }
  } }

/** One subject on a page. */
@Composable internal fun Card(title: String?, note: String? = null, body: @Composable ColumnScope.() -> Unit = {}) = Column(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
  if (title != null) BasicText(title, style = LABEL)
  if (note != null) BasicText(note, style = NOTE)
  body()
}
@Composable internal fun Note(text: String) = BasicText(text, style = NOTE)

/** A setting that is on or off, with what it does. The whole row is the switch. */
@Composable internal fun SwitchRow(title: String, note: String?, on: Boolean, tag: String, change: (Boolean) -> Unit) =
  Row(Modifier.fillMaxWidth().testTag(tag).clickable { change(!on) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    Column(Modifier.weight(1f)) { BasicText(title, style = LABEL.copy(fontSize = 16.sp)); if (note != null) BasicText(note, style = NOTE) }
    Box(Modifier.size(56.dp, 32.dp).background(if (on) Color(0xFF3FAE61) else Color(0xFFC5C9D6), RoundedCornerShape(16.dp)), contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
      Box(Modifier.padding(4.dp).size(24.dp).background(Color.White, RoundedCornerShape(12.dp))) }
  }

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun Chips(body: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { body() }

// ---------------------------------------------------------------- Play

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun PlayPage(enabled: Set<Mode>, onToggle: (Mode) -> Unit, homeMap: Boolean, onHome: (Boolean) -> Unit) {
  val o = PlayOptions; val time = rememberTicker(); val ctx = LocalContext.current
  Card(null) { SwitchRow("Quiet car mode", "Soft sounds, no vibration, and only slow games on the home screen. It stays on until you turn it off here.", o.car, "car") { o.car = it; o.save() } }
  Card("Home screen") {
    Chips { for ((map, text) in listOf(true to "World map", false to "Tile menu")) Chip(text, homeMap == map, if (map) "home_map" else "home_tiles") { onHome(map) } }
    if (!homeMap) { var fav by remember(Prefs.loaded) { mutableStateOf(Prefs.favoritesFirst) }; var reset by remember { mutableStateOf(false) }
      SwitchRow("Favorites first", "Pinned games come first, then the most played.", fav, "favorites_toggle") { fav = it; Prefs.favoritesFirst = it }
      Chip(if (reset) "Favorites reset" else "Reset favorites", tag = "favorites_reset") { Prefs.resetFavorites(); reset = true } }
  }
  Card("Games") {
    val out = o.shown(enabled, DayUse.today()); var pins by remember { mutableStateOf(false) }
    SwitchRow("A few games at a time", if (!o.few) "Every game you leave on is on the home screen."
      else if (out.size == enabled.size) "You left on ${enabled.size} games, so all of them stay out."
      else "Out this week: " + Mode.TILES.filter { it in out }.joinToString(", ") { it.label } + ". A few swap every Monday; pinned games and Bedtime always stay.", o.few, "few") { o.few = it; o.save() }
    Chips { if (out.size < enabled.size) Chip("Swap some now") { o.skips++; o.save() }; Chip("Pin favorite games (" + o.pins.size + "/3)", pins) { pins = !pins } }
    if (pins) Chips { for (m in Mode.TILES.filter { it in enabled }) Chip(m.label, m in o.pins) { o.pins = if (m in o.pins) o.pins - m else (o.pins + m).takeLast(3); o.save() } }
    Note("Tap a game to leave it out. " + if (o.few) "The ones left on take turns." else "")
    FlowRow(Modifier.testTag("games"), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Mode.TILES.forEach { mode -> val on = mode in enabled
        Column(Modifier.width(70.dp).testTag("game_${mode.name}").clickable { onToggle(mode) }, horizontalAlignment = Alignment.CenterHorizontally) {
          Canvas(Modifier.size(66.dp)) {
            drawModeIcon(mode, Rect(Offset.Zero, size), time.value, 0f)
            if (!on) { drawRoundRect(Color.White.copy(alpha = 0.72f), cornerRadius = CornerRadius(size.width * 0.24f)); drawLine(Color(0xFFFF5D5D), Offset(size.width * 0.22f, size.height * 0.22f), Offset(size.width * 0.78f, size.height * 0.78f), size.width * 0.1f, StrokeCap.Round) }
            else { drawCircle(Color.White, size.width * 0.14f, Offset(size.width * 0.86f, size.height * 0.14f)); drawCircle(Color(0xFF3FAE61), size.width * 0.115f, Offset(size.width * 0.86f, size.height * 0.14f)) }
          }
          BasicText(mode.label, style = TextStyle(fontSize = 11.sp, color = if (on) Color(0xFF333344) else Color(0xFF9A9AA8), textAlign = androidx.compose.ui.text.style.TextAlign.Center), minLines = 2, maxLines = 2)
        } }
    }
  }
  Card(if (Kids.two) "For the ${if (Kids.now == 0) "first" else "second"} child" else "For your child", if (Kids.two) "Each child has their own. These are for the one who is playing now; change who is playing on the home screen." else null) {
    BasicText("Age", style = LABEL.copy(fontSize = 16.sp))
    Chips { for (a in Ages.entries) Chip(a.label, o.age == a, "age_${a.name}") { o.age = a; o.save() } }
    Note(when (o.age) { Ages.ANY -> "Games start easy and grow a little as they are played."
      Ages.ONE -> "Fewer choices, slower steps. Sorting, matching and puzzles wait until later unless you pin them."
      Ages.TWO -> "Games start easy and grow a little as they are played."
      Ages.THREE -> "Games start with more choices and add another one later." })
    SwitchRow("Stronger colors", "Plain backgrounds, more contrast and dark outlines around most things.", o.contrast, "contrast") { o.contrast = it; o.save() }
    SwitchRow("Bigger targets", "Fewer and bigger things, and a finger that lands close still counts.", o.big, "bigtaps") { o.big = it; o.save() }
    SwitchRow("Less motion", if (Ease.phoneStill) "Already on: this phone's animations are off." else "Backgrounds stand still, and screens fade.", o.still, "lessmotion") { o.lessMotion = it; o.save() }
  }
  Card("How it plays") {
    SwitchRow("Calm mode", "Quieter, with fewer sparkles and slower changes.", o.calmChosen, "calm") { o.calmChosen = it; o.save() }
    SwitchRow("Adaptive play", "Adds little challenges in Where, Feed, Piano, Blocks, Balloons and Family, and fits the number of choices to how play is going. Off = free play.", o.adaptive, "adaptive") { o.adaptive = it; o.save() }
    SwitchRow("Seasons", "Snow, leaves or flowers by the phone's date, on the map and in three games.", o.seasons, "seasons") { o.seasons = it; o.save() }
    BasicText("Holidays", style = LABEL.copy(fontSize = 16.sp)); Note("Pick yours: the map is decorated around the day.")
    Chips { for (h in Holiday.entries) Chip(h.label, h in o.holidays, "holiday_${h.name}") { o.holidays = if (h in o.holidays) o.holidays - h else o.holidays + h; o.save() } }
    // the parrot's ears: the microphone is asked for here, never while she plays
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> refused = !ok; o.parrot = ok; o.save() }
    SwitchRow("Copycat parrot listens", "The parrot repeats what your child says in a funny voice. The microphone is on only while that game is open, and nothing is recorded or saved. Off = it copies only its toys.", o.parrot, "parrot") { on ->
      if (!on) { o.parrot = false; o.save() }
      else if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) { o.parrot = true; o.save() }
      else { Prefs.micAsked = true; ask.launch(android.Manifest.permission.RECORD_AUDIO) } }
    if (refused) Note("The microphone isn't allowed for Tap Zoo. You can turn it on in the phone's Settings › Apps › Tap Zoo › Permissions.")
    var tilt by remember(Prefs.loaded) { mutableStateOf(Prefs.ballTilt) }; var stream by remember(Prefs.loaded) { mutableStateOf(Prefs.balloonStream) }
    SwitchRow("Ball pit follows the phone", "Tilt it to roll the balls. Off = they always fall down.", tilt, "tilt") { tilt = it; Prefs.ballTilt = it }
    SwitchRow("Balloons keep coming", "Off = only the ones your child makes.", stream, "stream") { stream = it; Prefs.balloonStream = it }
  }
}

// ---------------------------------------------------------------- Sound

@Composable private fun SoundPage(onMusicSlots: (Set<MusicSlot>) -> Unit, onMusicVolume: (Int) -> Unit) {
  var slots by remember(Prefs.loaded) { mutableStateOf(Prefs.musicSlots) }; var mvol by remember(Prefs.loaded) { mutableIntStateOf(Prefs.musicVolume) }
  var vol by remember(Prefs.loaded) { mutableIntStateOf(Prefs.volume) }; var hap by remember(Prefs.loaded) { mutableStateOf(Prefs.haptics) }
  Card("Sound effects volume") { VolumeBars(vol, LABEL) { i -> vol = i; Prefs.volume = i; Audio.volume = Prefs.volumeGain(i); Audio.play(Sfx.chime) } }
  Card("Music volume") {
    VolumeBars(mvol, LABEL) { i -> mvol = i; Prefs.musicVolume = i; BgMusic.musicGain = Prefs.volumeGain(i); BgMusic.refresh(); onMusicVolume(i) }
    BasicText("Music in", style = LABEL.copy(fontSize = 16.sp))
    Chips { for (sl in MusicSlot.entries) { val on = sl in slots; Chip((if (on) "♪ " else "") + sl.label, on, "music_chip_${sl.name}") { slots = if (on) slots - sl else slots + sl; Prefs.musicSlots = slots; onMusicSlots(slots) } } }
  }
  Card(null) { SwitchRow("Vibration on taps", null, hap, "vibration") { hap = it; Prefs.haptics = it; Fx.haptics = it; Fx.tap() } }
}

/** Six bars, 0 = muted (red). */
@Composable
private fun VolumeBars(value: Int, label: TextStyle, onPick: (Int) -> Unit) {
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
    for (i in 0..5) Box(Modifier.weight(1f, fill = false).widthIn(max = 44.dp).fillMaxWidth().height((18 + i * 9).dp).background(if (i == 0) (if (value == 0) Color(0xFFFF5D5D) else Color(0xFFF2C4C4)) else if (i <= value) Color(0xFF4D96FF) else Color(0xFFDDDDE6), RoundedCornerShape(10.dp))
      .clickable { onPick(i) })
    BasicText(if (value == 0) "Muted" else "${value * 20}%", style = label, maxLines = 1, modifier = Modifier.widthIn(min = 56.dp))
  }
}

// ---------------------------------------------------------------- Family

@Composable private fun photoPicker(shelf: PhotoShelf, most: Int): () -> Unit {
  val ctx = LocalContext.current
  val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(most)) { uris -> if (uris.isNotEmpty()) shelf.add(ctx, uris) }
  return { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

@Composable private fun FamilyPage(rec: Recording) {
  val family = photoPicker(Photos, Photos.MAX); val things = photoPicker(WordPhotos, WordPhotos.LIMIT); val pages = photoPicker(StoryPhotos, StoryPhotos.LIMIT)
  Card("Family photos", "Photos and voices stay on this phone unless you export a backup. A tap on a face plays its voice in Family; the photos also float out of balloons, hide in Peekaboo, answer the pretend phone and make puzzles.") {
    ShelfSettings(Photos, Photos.MAX, "family", "Name", "say the name", LABEL, rec, onAdd = family) }
  Card(null) { MessageSettings(LABEL, rec) }
  Card("My words", "Photograph things from home (cup, ball, shoes) and record the word. With two or more, the owl asks where they are.") {
    SwitchRow("Two languages", "Record a second word per picture (cup, taza). They take turns.", PlayOptions.twoWords, "two_words") { PlayOptions.twoWords = it; PlayOptions.save() }
    ShelfSettings(WordPhotos, WordPhotos.LIMIT, "words", "Word", "say the word", LABEL, rec, second = PlayOptions.twoWords, onAdd = things) }
  Card("Family storybook", "Up to four photos in order, each with a line you read aloud (10 seconds). It opens first in Tap Zoo's Storybooks.") {
    ShelfSettings(StoryPhotos, StoryPhotos.LIMIT, "story", "What happens", "read the page", LABEL, rec, ordered = true, maxMs = StoryPhotos.LINE_MS, nameMax = StoryPhotos.WORDS, onAdd = pages) }
  Card("Birthdays", "On the day, the map has balloons and a cake with candles to tap out. A family photo with the same name looks over the cake, and its voice says hello.") { BirthdaySettings() }
  Card(null) { KidSettings() }
  if (Paintings.images.isNotEmpty()) Card(null) { PaintingSettings(LABEL) }
}

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** − value + */
@Composable private fun Stepper(text: String, tag: String, width: Int = 46, step: (Int) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
  for (d in listOf(-1, 1)) { if (d == 1) BasicText(text, style = LABEL.copy(fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center), modifier = Modifier.width(width.dp))
    Box(Modifier.testTag(tag + if (d < 0) "_less" else "_more").size(40.dp).background(Color(0xFFE7EFFB), RoundedCornerShape(12.dp)).clickable { step(d) }, contentAlignment = Alignment.Center) { BasicText(if (d < 0) "−" else "+", style = LABEL) } }
}

@Composable internal fun BirthdaySettings() {
  val list = Birthdays.list; var edit by remember { mutableIntStateOf(-1) }
  fun change(i: Int, b: Birthday) = Birthdays.save(list.mapIndexed { j, o -> if (i == j) b else o }).also { edit = Birthdays.list.indexOf(b) }
  list.forEachIndexed { i, b -> key(i) {
    Row(Modifier.fillMaxWidth().testTag("birthday_$i").clickable { edit = if (edit == i) -1 else i }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      BasicText(b.name.ifBlank { "Name" }, style = LABEL.copy(fontSize = 16.sp, color = if (b.name.isBlank()) Color(0xFF9A9AA8) else LABEL.color), modifier = Modifier.weight(1f)); Note("${MONTHS[b.month - 1]} ${b.day}  •  ${b.candles} candle" + (if (b.candles == 1) "" else "s") + if (edit == i) "  ▴" else "  ▾") }
    if (edit == i) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      var name by remember { mutableStateOf(b.name) }
      BasicTextField(name, { name = it.take(Birthdays.NAME); change(i, Birthdays.list[i].copy(name = name)) }, singleLine = true, textStyle = LABEL.copy(fontSize = 16.sp), modifier = Modifier.testTag("birthday_name").fillMaxWidth().background(Color(0xFFF1F5FA), RoundedCornerShape(10.dp)).padding(12.dp),
        decorationBox = { f -> Box { if (name.isEmpty()) BasicText("Name", style = LABEL.copy(fontSize = 16.sp, color = Color(0xFF9A9AA8))); f() } })
      Chips {
        Stepper(MONTHS[b.month - 1], "month") { d -> val m = (b.month - 1 + d + 12) % 12 + 1; change(i, b.copy(month = m, day = minOf(b.day, Birthdays.days(m)))) }
        Stepper("${b.day}", "day", 30) { d -> val n = Birthdays.days(b.month); change(i, b.copy(day = (b.day - 1 + d + n) % n + 1)) }
        Stepper("${b.candles} 🕯", "candles") { d -> change(i, b.copy(candles = (b.candles + d).coerceIn(Birthdays.CANDLES))) }
        Chip("Remove") { edit = -1; Birthdays.save(list - b) }
      }
    }
  } }
  if (list.size < Birthdays.MAX) Chip("+ Add a birthday", tag = "birthday_add") { val d = LocalDate.now(); val b = Birthday("", d.monthValue, d.dayOfMonth); Birthdays.save(list + b); edit = Birthdays.list.indexOfLast { it == b } }
}

@Composable internal fun KidSettings() {
  val ctx = LocalContext.current; var who by remember { mutableIntStateOf(0) }
  SwitchRow("Two children", "Each has their own stars, stickers, paintings, favorites, pinned games and playtime. Their picture on the home screen changes who is playing. Photos, voices and these settings are shared.", Kids.two, "two_kids") { Kids.setTwo(ctx, it) }
  if (!Kids.two) return
  val time = rememberTicker()
  Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
    for (i in 0..1) Column(Modifier.testTag("kid_$i").background(if (who == i) Color(0xFFE7EFFB) else Color.White, RoundedCornerShape(16.dp)).clickable { who = i }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Canvas(Modifier.size(76.dp)) { drawKid(i, center, size.width * 0.44f, time.value, false) }; Note(if (Kids.now == i) "playing now" else if (i == 0) "first child" else "second child") }
  }
  if (Photos.images.isEmpty()) Note("Add family photos above to use a photo of each child.") else {
    Note("Pick the photo of the ${if (who == 0) "first" else "second"} child:")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Canvas(Modifier.testTag("kid_face_none").size(56.dp).clickable { Kids.setFace(who, "") }) { drawCircle(Color(0xFFF1F5FA)); drawCritter(Kids.friend(who), center + Offset(0f, size.width * 0.04f), size.width * 0.28f, Offset.Zero, 0f, 0f) }
      Photos.images.forEachIndexed { n, (f, img) -> Canvas(Modifier.testTag("kid_face_$n").size(56.dp).clickable { Kids.setFace(who, f.name) }) { if (Kids.faceName(who) == f.name) drawCircle(Color(0xFF3FAE61)); drawRoundPhoto(img, center, size.width * 0.44f) } }
    }
  }
}

// ---------------------------------------------------------------- Time

@Composable private fun TimePage(onBedtime: () -> Unit) {
  val o = PlayOptions; val ctx = LocalContext.current; val time = rememberTicker(); var bed by remember(Prefs.loaded) { mutableIntStateOf(Prefs.bedtimeMinutes) }
  Card(null) { PlaySummary(LABEL) }
  Card("Playtime", "The last minute dims gently and an owl waves goodbye. Bedtime and these settings pause the timer.") {
    Chips { for (m in if (o.daily) listOf(0, 15, 30, 45, 60) else listOf(0, 10, 15, 20, 30)) Chip(if (m == 0) "Off" else "$m min", o.minutes == m) { o.minutes = m; o.save() } }
    Chips { for (d in listOf(false, true)) Chip(if (d) "Each day" else "Each session", o.daily == d) { if (o.daily != d) { o.daily = d; if (o.minutes > 0) o.minutes = if (d) 30 else 20; o.save() } } }
    Note(if (o.daily) "Counts all play today and starts fresh tomorrow. When it's used up, opening these settings and going back to play gives another full turn."
      else "Starts again when the app is opened again.")
  }
  Card("Evening mode", "From this time until 5 in the morning the map turns to dusk, everything is quieter, Calm mode is on and Bedtime comes first.") {
    Chips { for (m in Evening.TIMES) Chip(Evening.label(ctx, m), o.evening == m) { o.evening = m; o.dusk = Evening.now(); o.save() } } }
  Card("Bedtime", "Calm night sky with a lullaby. Picture, screen and music dim slowly until the timer ends.") {
    Chips { for (mn in listOf(10, 15, 20)) Chip("$mn min", bed == mn) { bed = mn; Prefs.bedtimeMinutes = mn } }
    Row(Modifier.background(Color(0xFF5B5A9C), RoundedCornerShape(18.dp)).clickable { onBedtime() }.padding(end = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Canvas(Modifier.size(56.dp)) { drawModeIcon(Mode.BEDTIME, Rect(Offset.Zero, size), time.value, 0f) }; BasicText("Start bedtime", style = LABEL.copy(color = Color.White)) }
  }
}

// ---------------------------------------------------------------- Phone

@Composable private fun PhonePage(rec: Recording, onKidLock: (Boolean) -> Unit, onExit: () -> Unit) {
  val o = PlayOptions; var lock by remember(Prefs.loaded) { mutableStateOf(Prefs.kidLock) }; var pin by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope()
  UpdatesRow(LABEL)
  ProblemReport(LABEL)
  if (rec.idle) Card("Backup") { FamilyArchiveControls() }
  Card("Locks") {
    SwitchRow("Kid lock", "Pins Tap Zoo to the screen. The first time, Android asks to confirm; turn on Settings › Security & privacy › More security & privacy › App pinning, and 'Ask for PIN before unpinning'. Exit app unpins it.", lock, "kid_lock") { lock = it; onKidLock(it) }
    Chips { Chip(if (o.hasPin) "Remove parent PIN" else "Set parent PIN", o.hasPin) { if (o.hasPin) scope.launch { o.setCode(null) } else pin = true } }
  }
  Card(null) { Note("Hold the house 1.5 s to go back to the menu; hold the gear 3 s for these settings. No ads, no data collected. The internet is used only when you tap Check for updates here.")
    Box(Modifier.background(Color(0xFFFF5D5D), RoundedCornerShape(16.dp)).clickable { onExit() }.padding(horizontal = 22.dp, vertical = 14.dp)) { BasicText("Exit app", style = LABEL.copy(color = Color.White)) } }
  Card("Credits") { BasicText(CREDITS, style = TextStyle(fontSize = 13.sp, color = Color(0xFF666677))) }
  if (pin) androidx.compose.ui.window.Dialog(onDismissRequest = { pin = false }) { CodePad(true, { pin = false }, { pin = false }) }
}
