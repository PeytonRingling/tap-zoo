package com.peyton.toddlergame

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max

/** How long each game was played on each of the last [DAYS] days (PlayLogTest), for the parent summary. Kept on the phone only, as
 *  `day:MODE=secs,MODE=secs;day:...` in Prefs `playlog`; bad pieces are skipped, older days are dropped. */
internal data class PlayLog(val days: Map<Long, Map<Mode, Int>> = emptyMap()) {
  fun add(day: Long, mode: Mode, secs: Int): PlayLog {
    if (secs <= 0) return this
    val today = days[day].orEmpty()
    return PlayLog((days + (day to (today + (mode to ((today[mode] ?: 0) + secs).coerceAtMost(DAY_MAX))))).filterKeys { it in day - DAYS + 1..day + 1 })   // + 1: flying west can turn the date back a day
  }
  /** Seconds per game over the week ending [today], most played first. */
  fun week(today: Long): List<Pair<Mode, Int>> = days.filterKeys { it in today - DAYS + 1..today }.values.flatMap { it.entries }
    .groupBy({ it.key }, { it.value }).map { (m, s) -> m to s.sum() }.sortedByDescending { it.second }
  fun day(d: Long) = days[d].orEmpty().values.sum()
  fun format() = days.entries.sortedBy { it.key }.joinToString(";") { (d, m) -> "$d:" + m.entries.joinToString(",") { "${it.key.name}=${it.value}" } }
  companion object {
    const val DAYS = 7; const val DAY_MAX = 86_400
    fun parse(raw: String?): PlayLog = PlayLog(raw.orEmpty().split(';').mapNotNull { part ->
      val day = part.substringBefore(':', "").toLongOrNull() ?: return@mapNotNull null
      val games = part.substringAfter(':').split(',').mapNotNull { g ->
        val m = Mode.entries.firstOrNull { it.name == g.substringBefore('=') }; val s = g.substringAfter('=', "").toIntOrNull()
        if (m == null || s == null || s !in 1..DAY_MAX) null else m to s }.toMap()
      if (games.isEmpty()) null else day to games }.toMap())
    /** For a narrow bar: "4m", "1h 5m". */
    fun short(secs: Int): String { val m = (secs + 30) / 60; return if (m < 1) "<1m" else if (m < 60) "${m}m" else if (m % 60 == 0) "${m / 60}h" else "${m / 60}h ${m % 60}m" }
    fun text(secs: Int): String { val m = (secs + 30) / 60; return when { secs <= 0 -> "0 min"; m < 1 -> "under a minute"; m < 60 -> "$m min"; m % 60 == 0 -> "${m / 60} h"; else -> "${m / 60} h ${m % 60} min" } }
  }
}

/** Collects play seconds and saves them every [EVERY] seconds, or when the game changes. Only time with a touch in the last minute counts
 *  ([idle] = seconds since the last one), so a phone left on the sofa isn't "played". */
internal class PlayCounter(private val today: () -> Long = { java.time.LocalDate.now().toEpochDay() }, private val load: () -> PlayLog = { Prefs.playLog }, private val save: (PlayLog) -> Unit = { Prefs.playLog = it }) {
  companion object { const val EVERY = 10f; const val IDLE = 60f }
  private var mode: Mode? = null; private var secs = 0f
  fun tick(m: Mode?, dt: Float, idle: Float) {
    if (m != mode) { flush(); mode = m }
    if (m == null || m == Mode.BEDTIME || idle > IDLE || !dt.isFinite() || dt <= 0f) return
    secs += dt.coerceAtMost(5f)
    if (secs >= EVERY) flush()
  }
  fun flush() { val m = mode; val s = secs.toInt(); if (m != null && s > 0) { save(load().add(today(), m, s)); secs -= s } else if (m == null) secs = 0f }
}

/** Plain names for the parent settings. */
internal val Mode.label: String get() = when (this) {
  Mode.BALLPIT -> "Ball pit"; Mode.FLAP -> "Lift the flap"; Mode.WHERE -> "Where's the cow?"; Mode.HIDE -> "Who's hiding?"; Mode.SHADOW -> "Shadow match"
  Mode.SORT -> "Color sorting"; Mode.POND -> "Splash pond"; Mode.BLOCKS -> "Block tower"; Mode.FEED -> "Feed the monster"; Mode.WASH -> "Wash the animals"; Mode.BOOK -> "Sticker book"
  Mode.WORDS -> "My words"; Mode.TOGETHER -> "Play together"; Mode.COUNT -> "Counting ducks"; Mode.DRESS -> "Dress-up"; Mode.BARN -> "Flashlight"; Mode.NOSE -> "Where's my nose?"
  Mode.PHONE -> "Pretend phone"; Mode.PUZZLE -> "Photo puzzle"; Mode.CARE -> "Teeth and hands"; Mode.PARROT -> "Copycat parrot"; Mode.TEA -> "Tea party"; Mode.CAKE -> "Birthday cake"
  Mode.MEMORY -> "Sound boxes"; Mode.FACES -> "Build a face"; Mode.PLANTS -> "Little garden"; Mode.POST -> "Post box"; Mode.BAND -> "Family band"; Mode.WORDBOOK -> "First words"
  else -> name.lowercase().replaceFirstChar { it.uppercase() }
}

/** One bar per day, oldest first, today last and in bold. One measure and one color, so no legend; the minutes stand on each bar. */
@Composable
internal fun WeekChart(log: PlayLog, today: Long) {
  val days = (today - PlayLog.DAYS + 1..today).toList(); val most = max(60, days.maxOf { log.day(it) })
  val ink = Color(0xFF333344); val soft = Color(0xFF666677)
  Column(Modifier.testTag("week_chart").fillMaxWidth()) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
      for (d in days) { val s = log.day(d)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
          if (s > 0) BasicText(PlayLog.short(s), style = TextStyle(fontSize = 12.sp, color = if (d == today) ink else soft, fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal), maxLines = 1)
          Box(Modifier.padding(top = 3.dp).width(24.dp).height((72f * s / most).coerceAtLeast(if (s > 0) 3f else 0f).dp).background(Color(0xFF6BCB77), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
        }
      }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFD5D8E2)))
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
      for (d in days) BasicText(if (d == today) "Today" else java.time.LocalDate.ofEpochDay(d).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH), maxLines = 1,
        modifier = Modifier.weight(1f), style = TextStyle(fontSize = 12.sp, textAlign = TextAlign.Center, color = if (d == today) ink else soft, fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal))
    }
  }
}

@Composable
internal fun PlaySummary(label: TextStyle) {
  // with two children each has their own; it opens on the one who is playing
  var who by remember(Kids.two) { mutableIntStateOf(Kids.now) }; var log by remember(who) { mutableStateOf(Prefs.playLogOf(who)) }
  val today = remember { java.time.LocalDate.now().toEpochDay() }
  val week = log.week(today); val small = TextStyle(fontSize = 14.sp, color = Color(0xFF666677))
  Column(Modifier.testTag("play_summary"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    BasicText("Playtime this week", style = label)
    if (Kids.two) { val time = rememberTicker()
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { for (i in 0..1) Box(Modifier.testTag("play_kid_$i").background(if (who == i) Color(0xFFD5E6FF) else Color(0xFFF1F5FA), RoundedCornerShape(16.dp)).clickable { who = i }.padding(6.dp)) {
        androidx.compose.foundation.Canvas(Modifier.size(52.dp)) { drawKid(i, center, size.width * 0.44f, time.value, false) } } } }
    if (week.isEmpty()) BasicText("Nothing yet. Minutes in each game show up here, kept only on this phone.", style = small)
    else {
      BasicText("${PlayLog.text(week.sumOf { it.second })} in the last 7 days, ${PlayLog.text(log.day(today))} today. Kept only on this phone.", style = small)
      WeekChart(log, today)
      val most = max(1, week[0].second)
      for ((m, s) in week.take(5)) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText(m.label, style = small.copy(color = Color(0xFF333344)), modifier = Modifier.width(130.dp))
        Box(Modifier.weight(1f)) { Box(Modifier.fillMaxWidth((s / most.toFloat()).coerceIn(0.03f, 1f)).height(12.dp).background(Color(0xFF6BCB77), RoundedCornerShape(6.dp))) }
        BasicText(PlayLog.text(s), style = small)
      }
      Chip("Clear playtimes") { Prefs.savePlayLog(who, PlayLog()); log = PlayLog() }
    }
  }
}
