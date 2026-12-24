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
internal enum class Message(val title: String, val tip: String, val say: String) {
  GOODNIGHT("Goodnight", "Plays softly once, just before the end of Bedtime.", "say \"Sleep tight\" or a little goodnight"),
  GOODBYE("Goodbye", "Plays when the owl waves at the end of playtime.", "say \"All done for now\""),
  WHERE("Where's your…?", "Asks before each word in My words: \"Where's your…\" + \"cup!\"", "say \"Where's your\"");
  val key = name.lowercase()
  /** Not a real photo: only the name its voice is kept under. */
  val file = File("$key.jpg")
  /** Seconds it lasts, or null when the parent hasn't recorded it. */
  fun play(c: Context, gain: Float = 1f): Float? = store(c).let { if (it.hasVoice(file)) VoicePlayer.play(it.voiceFor(file), gain) else null }
  companion object { fun store(c: Context) = FamilyStore(File(c.filesDir, "messages")) }
}

/** Parent settings › In your voice. */
@Composable
internal fun MessageSettings(label: TextStyle, rec: Recording) {
  val ctx = LocalContext.current; val store = remember { Message.store(ctx) }
  val small = TextStyle(fontSize = 13.sp, color = Color(0xFF666677))
  Column(Modifier.testTag("messages"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    BasicText("In your voice", style = label)
    for (m in Message.entries) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      BasicText(m.title, style = label.copy(fontSize = 15.sp))
      BasicText(m.tip, style = small)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RecordButtons(rec, store, m.file, "message_${m.key}")
        val has = remember(rec.version) { store.hasVoice(m.file) }
        if (has && !rec.isNow(store, m.file)) Pill("✕ Remove", Color(0xFFE4E2F2), Color(0xFF333344), Modifier.testTag("message_clear_${m.key}")) { rec.delete(store, m.file) }
      }
    }
    RecordingNote(rec, store, rec.now?.takeIf { it.store === store }?.let { t -> Message.entries.first { it.file == t.file }.say } ?: "")
  }
}
