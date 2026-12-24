package com.peyton.toddlergame

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What went wrong the last time the app closed by itself (v14.9, ProblemsTest), so a parent can see it instead of guessing. One small
 *  text file in the app's private files: when, which game, which version, and where in the code. It never leaves the phone by itself;
 *  the parent can copy it. No names, photos or voices are in it, and it isn't part of the backup. */
internal object Problems {
  const val MAX = 12_000
  /** The game on screen, for the report. Set by App; read from whatever thread broke. */
  @Volatile var game: Mode? = null
  private val WHEN = DateTimeFormatter.ofPattern("MMM d, yyyy 'at' HH:mm", Locale.ENGLISH)
  fun file(c: Context) = File(c.filesDir, "problem.txt")

  fun report(what: String, game: Mode?, version: String, at: LocalDateTime, detail: String): String =
    ("Tap Zoo $what\n${at.format(WHEN)}\nIn: ${game?.label ?: "the home screen or settings"}\nVersion $version, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}\n\n" + detail.trim()).take(MAX)
  fun version(c: Context) = try { c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "?" } catch (_: Exception) { "?" }

  /** Writes the report before Android closes the app; Android's own handling still follows. Must never throw or hang. */
  fun install(c: Context) {
    val app = c.applicationContext; val before = Thread.getDefaultUncaughtExceptionHandler()
    if (before is Handler) return
    Thread.setDefaultUncaughtExceptionHandler(Handler(app, before))
  }
  internal class Handler(private val c: Context, private val next: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(t: Thread, e: Throwable) {
      try { save(c, e) } catch (_: Throwable) {}
      next?.uncaughtException(t, e)
    }
  }
  internal fun save(c: Context, e: Throwable, at: LocalDateTime = LocalDateTime.now()) {
    val trace = StringWriter().also { e.printStackTrace(PrintWriter(it)) }.toString()
    file(c).writeText(report("closed because of a problem.", game, version(c), at, trace))
  }

  /** Freezes and crashes below the app's own code never reach [Handler]; Android 11 and later remember them. Newer than [since] only. */
  internal fun system(c: Context, since: Long): String? {
    if (Build.VERSION.SDK_INT < 30) return null
    val hit = try { c.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 10)
      .firstOrNull { it.timestamp > since && (it.reason == ApplicationExitInfo.REASON_ANR || it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE) } } catch (_: Exception) { null } ?: return null
    val trace = if (hit.reason == ApplicationExitInfo.REASON_ANR) try { hit.traceInputStream?.bufferedReader()?.use { r -> CharArray(6000).let { b -> val n = r.read(b); if (n > 0) String(b, 0, n) else "" } } } catch (_: Exception) { null } else null
    return report(if (hit.reason == ApplicationExitInfo.REASON_ANR) "stopped answering." else "was closed by Android.", null, version(c),
      LocalDateTime.ofInstant(Instant.ofEpochMilli(hit.timestamp), ZoneId.systemDefault()), listOfNotNull(hit.description, trace).joinToString("\n"))
  }
  /** The newest report, or null when all is well. */
  fun read(c: Context): String? {
    val f = file(c); val seen = Prefs.sp?.getLong("problemseen", 0L) ?: 0L
    val own = try { f.takeIf { it.isFile && it.length() > 0 }?.readText()?.take(MAX) } catch (_: Exception) { null }
    return system(c, maxOf(seen, if (own != null) f.lastModified() + 60_000 else 0L)) ?: own
  }
  fun clear(c: Context) { file(c).delete(); Prefs.sp?.edit()?.putLong("problemseen", System.currentTimeMillis())?.apply() }
}

/** Parent settings, only after a problem: what happened, and a copy to pass on if the parent wants to. */
@Composable
internal fun ProblemReport(label: TextStyle) {
  val c = LocalContext.current; var text by remember { mutableStateOf(Problems.read(c)) }
  var open by remember { mutableStateOf(false) }; var copied by remember { mutableStateOf(false) }
  val report = text ?: return; val lines = report.lines()
  Column(Modifier.testTag("problem").fillMaxWidth().background(Color(0xFFFFF1E0), RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    BasicText(lines[0], style = label)
    BasicText(lines.drop(1).take(2).joinToString(". ") + ". The report stays on this phone unless you copy it.", style = TextStyle(fontSize = 14.sp, color = Color(0xFF666677)))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Chip(if (copied) "Copied" else "Copy report") {
        try { c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Tap Zoo report", report)); copied = true } catch (_: Exception) {}
      }
      Chip(if (open) "Hide" else "Show") { open = !open }
      Chip("Clear") { Problems.clear(c); text = null }
    }
    if (open) BasicText(report.take(3000), style = TextStyle(fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF333344)))
  }
}
