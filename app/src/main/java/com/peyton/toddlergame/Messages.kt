package com.peyton.toddlergame

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/** Short things a parent can say in their own voice (v14.8, WordsTest). Kept like the family voices, only on this phone, but in their own
 *  folder: they belong to no photo, so the family's clean-up of leftover voices must never see them. */
internal enum class Message(val title: String, val tip: String, val say: String, val maxMs: Int = FamilyStore.MAX_MS, val group: Group = Group.TALK) {
  GOODNIGHT("Goodnight", "Plays softly once, just before the end of Bedtime.", "say \"Sleep tight\" or a little goodnight"),
  GOODBYE("Goodbye", "Plays when the owl waves at the end of playtime.", "say \"All done for now\""),
  WHERE("Where's your…?", "Asks before each word in My words: \"Where's your…\" + \"cup!\"", "say \"Where's your\""),
  /** Asked before the word in the other language ([PlayOptions.twoWords]). */
  WHERE2("Where's your…? (other language)", "The same question for the second word.", "say \"Where's your\" in the other language"),
  /** Bedtime plays it over and over instead of the music ([Lullaby]). */
  LULLABY("Your lullaby", "Sing or hum for up to 3 minutes. Bedtime plays it over and over instead of the music, softer and softer.", "sing or hum your lullaby", 180_000),
  // v15: the words of two games, so they speak in the parent's voice and language (and speak at all on a phone without an English voice)
  ONE("1", "", "say \"one\"", group = Group.COUNT), TWO("2", "", "say \"two\"", group = Group.COUNT), THREE("3", "", "say \"three\"", group = Group.COUNT),
  FOUR("4", "", "say \"four\"", group = Group.COUNT), FIVE("5", "", "say \"five\"", group = Group.COUNT),
  ASK_NOSE("Where's my nose?", "", "ask \"Where's my nose?\"", group = Group.NOSE), ASK_EYES("Where are my eyes?", "", "ask \"Where are my eyes?\"", group = Group.NOSE),
  ASK_EARS("Where are my ears?", "", "ask \"Where are my ears?\"", group = Group.NOSE), ASK_TUMMY("Where's my tummy?", "", "ask \"Where's my tummy?\"", group = Group.NOSE),
  ASK_TOES("Where are my toes?", "", "ask \"Where are my toes?\"", group = Group.NOSE),
  MY_NOSE("My nose!", "", "say \"My nose!\"", group = Group.NOSE), MY_EYES("My eyes!", "", "say \"My eyes!\"", group = Group.NOSE), MY_EARS("My ears!", "", "say \"My ears!\"", group = Group.NOSE),
  MY_TUMMY("My tummy!", "", "say \"My tummy!\"", group = Group.NOSE), MY_TOES("My toes!", "", "say \"My toes!\"", group = Group.NOSE);
  enum class Group(val title: String) { TALK("Talking to your child"), COUNT("Counting ducks: 1 to 5"), NOSE("Where's my nose?") }
  val key = name.lowercase()
  /** Not a real photo: only the name its voice is kept under. */
  val file = File("$key.jpg")
  /** Seconds it lasts, or null when the parent hasn't recorded it. */
  fun play(c: Context, gain: Float = 1f): Float? = store(c).let { if (it.hasVoice(file)) VoicePlayer.play(it.voiceFor(file), gain) else null }
  companion object {
    fun number(n: Int) = entries.filter { it.group == Group.COUNT }.getOrNull(n - 1)
    fun question(p: Part) = valueOf("ASK_${p.name}")
    fun answer(p: Part) = valueOf("MY_${p.name}")
    fun store(c: Context) = FamilyStore(File(c.filesDir, "messages"))
  }
}

/** Parent settings › In your voice. */
@Composable
internal fun MessageSettings(label: TextStyle, rec: Recording) {
  val ctx = LocalContext.current; val store = remember { Message.store(ctx) }
  val small = TextStyle(fontSize = 13.sp, color = Color(0xFF666677))
  Column(Modifier.testTag("messages"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    BasicText("In your voice", style = label)
    for (m in Message.entries.filter { it.group == Message.Group.TALK }) if (m != Message.WHERE2 || PlayOptions.twoWords) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      BasicText(m.title, style = label.copy(fontSize = 15.sp))
      BasicText(m.tip, style = small)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RecordButtons(rec, store, m.file, "message_${m.key}", maxMs = m.maxMs)
        val has = remember(rec.version) { store.hasVoice(m.file) }
        if (has && !rec.isNow(store, m.file)) Pill("✕ Remove", Color(0xFFE4E2F2), Color(0xFF333344), Modifier.testTag("message_clear_${m.key}")) { rec.delete(store, m.file) }
      }
    }
    BasicText("Games in your voice, in any language. What you don't record, the phone says in English if it has a voice for it.", style = small)
    var open by remember { mutableStateOf<Message.Group?>(null) }
    for (g in listOf(Message.Group.COUNT, Message.Group.NOSE)) {
      val all = Message.entries.filter { it.group == g }; val done = remember(rec.version) { all.count { store.hasVoice(it.file) } }
      Box(Modifier.testTag("messages_${g.name.lowercase()}")) { Chip("${g.title} ($done/${all.size})", open == g) { if (rec.idle) open = if (open == g) null else g } }
      if (open == g) for (m in all) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        BasicText(m.title, style = label.copy(fontSize = 15.sp), modifier = Modifier.width(if (g == Message.Group.COUNT) 24.dp else 150.dp))
        RecordButtons(rec, store, m.file, "message_${m.key}", maxMs = m.maxMs)
      }
    }
    RecordingNote(rec, store, rec.now?.takeIf { it.store === store }?.let { t -> Message.entries.first { it.file == t.file }.say } ?: "")
  }
}

/** A parent's own lullaby in Bedtime (v14.9, LullabyTest), over and over, at the music volume. It fades with the night exactly like the
 *  music does, stops in the background, and a recording that can't be played leaves Bedtime with its usual music. */
internal object Lullaby {
  const val GAIN = 0.9f
  private var mp: android.media.MediaPlayer? = null
  private var fade = 1f; private var front = true
  val playing get() = mp != null
  fun has(c: Context) = Message.store(c).hasVoice(Message.LULLABY.file)
  /** True when it plays (or waits for the app to come back to the front). */
  fun start(c: Context): Boolean {
    if (mp != null) return true
    if (!has(c)) return false
    fade = 1f
    return try {
      val p = android.media.MediaPlayer(); mp = p
      p.setDataSource(Message.store(c).voiceFor(Message.LULLABY.file).path); p.prepare(); p.isLooping = true; volume()
      if (front) p.start(); true
    } catch (_: Exception) { stop(); false }
  }
  fun level() = (fade * GAIN * BgMusic.musicGain).coerceIn(0f, 1f)
  private fun volume() { val v = level(); try { mp?.setVolume(v, v) } catch (_: Exception) {} }
  fun setFade(f: Float) { if (f != fade) { fade = f; volume() } }
  fun pause() { front = false; try { mp?.pause() } catch (_: Exception) {} }
  fun resume() { front = true; try { mp?.start() } catch (_: Exception) {} }
  fun stop() { try { mp?.release() } catch (_: Exception) {}; mp = null }
}
