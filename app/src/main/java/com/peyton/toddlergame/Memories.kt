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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import android.content.Intent
import android.graphics.BitmapFactory
import java.io.*
import java.util.UUID
import java.util.zip.*
import kotlinx.coroutines.*

internal fun nameKey(f: File) = "name." + f.name
internal fun faceName(f: File) = Prefs.sp?.getString(nameKey(f), "").orEmpty()

@Composable internal fun FamilyName(file: File) {
  var name by remember(file) { mutableStateOf(faceName(file)) }
  BasicTextField(name, { name = it.take(24); Prefs.sp?.edit()?.putString(nameKey(file), name)?.apply() },
    singleLine = true, modifier = Modifier.width(100.dp).background(Color(0xFFF1F5FA), RoundedCornerShape(10.dp)).padding(10.dp),
    decorationBox = { field -> Box { if (name.isEmpty()) BasicText("Name", style = TextStyle(color = Color.Gray)); field() } })
}

@Composable internal fun FaceCaption(r: Rect, name: String) {
  val width = with(LocalDensity.current) { r.width.toDp() }
  Box(Modifier.offset { IntOffset(r.left.roundToInt(), (r.bottom - 18.dp.toPx()).roundToInt()) }.width(width),
    contentAlignment = Alignment.Center) {
    BasicText(name, maxLines = 1, style = TextStyle(color = Color(0xFF253958), fontSize = 14.sp),
      modifier = Modifier.background(Color.White, RoundedCornerShape(10.dp)).padding(horizontal = 6.dp))
  }
}

@Composable internal fun FamilyDialog(title: String, close: () -> Unit, cancel: String = "Cancel", body: @Composable () -> Unit) {
  androidx.compose.ui.window.Dialog(onDismissRequest = close) {
    Column(Modifier.background(Color.White, RoundedCornerShape(22.dp)).verticalScroll(rememberScrollState()).padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)) {
      BasicText(title, style = TextStyle(fontSize = 18.sp))
      body()
      Chip(cancel, click = close)
    }
  }
}

internal object Memories {
  fun export(store: FamilyStore, faces: List<File>, stream: OutputStream) {
    ZipOutputStream(stream.buffered()).use { zip ->
      fun entry(name: String, write: () -> Unit) {
        zip.putNextEntry(ZipEntry(name)); write(); zip.closeEntry()
      }
      faces.forEachIndexed { i, f ->
        entry("$i.jpg") { f.inputStream().use { it.copyTo(zip) } }
        entry("$i.txt") { zip.write(faceName(f).toByteArray()) }
        if (store.hasVoice(f)) entry("$i.m4a") { store.voiceFor(f).inputStream().use { it.copyTo(zip) } }
      }
    }
  }

  // Never use archive paths on disk. Stage bounded entries before adding any new faces.
  data class Restored(val count: Int, val placeholders: Int) {
    fun summary() = "Added $count photos." + if (placeholders == 0) "" else
      " $placeholders unreadable photos use placeholders. Their names and available voices were kept."
  }

  private fun readablePhoto(photo: File): Boolean {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    return try {
      BitmapFactory.decodeFile(photo.path, bounds)
      if (bounds.outWidth !in 1..1600 || bounds.outHeight !in 1..1600 || bounds.outMimeType != "image/jpeg") return false
      val bitmap = BitmapFactory.decodeFile(photo.path) ?: return false
      bitmap.recycle()
      true
    } catch (_: RuntimeException) { false }
  }

  fun restore(store: FamilyStore, stream: InputStream): Restored {
    var placeholders = 0
    store.photos.mkdirs(); store.voices.mkdirs()
    val staged = mutableMapOf<Pair<Int, String>, File>()
    val added = mutableListOf<File>()
    try {
      ZipInputStream(stream.buffered()).use { zip ->
        while (true) {
          val entry = zip.nextEntry ?: break
          require(entry.name.matches(Regex("[0-9]{1,2}[.](jpg|m4a|txt)")))
          val index = entry.name.substringBefore('.').toInt()
          val kind = entry.name.substringAfter('.')
          val key = index to kind
          require(index < Photos.MAX && key !in staged)
          val tmp = File.createTempFile("import", ".part", store.photos.parentFile)
          staged[key] = tmp
          val limit = when (kind) { "txt" -> 128; "jpg" -> 4_000_000; else -> 500_000 }
          tmp.outputStream().use { out ->
            val buf = ByteArray(8192); var total = 0
            while (true) {
              val n = zip.read(buf)
              if (n < 0) break
              total += n; require(total <= limit); out.write(buf, 0, n)
            }
          }
        }
      }
      val ids = staged.keys.map { it.first }.distinct()
      val existing = store.photos.listFiles() ?: error("Can't read photos")
      require(ids.isNotEmpty() && ids.size + existing.size <= Photos.MAX)
      val names = mutableMapOf<File, String>()
      for (i in ids) {
        val photo = staged.getValue(i to "jpg")
        // Photos.load treats an empty image as a placeholder and still looks up the matching voice.
        if (!readablePhoto(photo)) {
          photo.writeBytes(byteArrayOf())
          placeholders++
        }
        val target = File(store.photos, UUID.randomUUID().toString() + ".jpg")
        check(photo.renameTo(target)); added += target
        staged[i to "m4a"]?.let { check(it.renameTo(store.voiceFor(target))) }
        names[target] = staged[i to "txt"]?.readText()?.take(24).orEmpty()
      }
      Prefs.sp?.edit()?.apply { names.forEach { (file, name) -> putString(nameKey(file), name) } }?.apply()
      return Restored(added.size, placeholders)
    } catch (e: Exception) {
      added.forEach { store.removePhoto(it) }
      throw e
    } finally { staged.values.forEach { it.delete() } }
  }
}

internal class ArchiveActions(val message: String, val choose: (Boolean) -> Unit)
internal val LocalFamilyArchive = staticCompositionLocalOf<ArchiveActions?> { null }

// Register both launchers for the lifetime of App, even if the parent panel was closed on recreation.
@Composable internal fun rememberFamilyArchive(): ArchiveActions {
  val ctx = LocalContext.current
  val store = remember(ctx) { FamilyStore(ctx.filesDir) }
  val scope = rememberCoroutineScope()
  var busy by remember { mutableStateOf(false) }
  var message by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
  fun receive(save: Boolean, result: androidx.activity.result.ActivityResult) {
    if (result.resultCode != android.app.Activity.RESULT_OK || busy) return
    val uri = result.data?.data ?: return
    busy = true
    scope.launch {
      try {
        if (save) Photos.load(ctx)
        val files = familyFaces().map { it.first }
        message = withContext(Dispatchers.IO) {
          if (save) {
            require(files.isNotEmpty())
            requireNotNull(ctx.contentResolver.openOutputStream(uri, "wt")).use { Memories.export(store, files, it) }
            "Saved ${files.size} photos."
          } else requireNotNull(ctx.contentResolver.openInputStream(uri)).use { Memories.restore(store, it).summary() }
        }
        if (!save) { Photos.reset(); Photos.load(ctx) }
      } catch (e: CancellationException) { throw e }
      catch (_: Exception) { message = if (save) "Backup failed. Check storage." else "Restore failed. Check the backup and the 20-photo limit." }
      finally { busy = false }
    }
  }
  val backup = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { receive(true, it) }
  val restore = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { receive(false, it) }
  fun choose(save: Boolean) {
    val action = if (save) Intent.ACTION_CREATE_DOCUMENT else Intent.ACTION_OPEN_DOCUMENT
    try {
      val picker = if (save) backup else restore
      picker.launch(Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip")
        .putExtra(Intent.EXTRA_LOCAL_ONLY, true).apply { if (save) putExtra(Intent.EXTRA_TITLE, "Tap-Zoo-Family.zip") })
    } catch (_: Exception) { message = "No local file picker available." }
  }
  if (busy) androidx.compose.ui.window.Dialog(onDismissRequest = {}) {
    BasicText("Working…", modifier = Modifier.background(Color.White).padding(24.dp))
  }
  return ArchiveActions(message, ::choose)
}

@Composable internal fun FamilyArchiveControls() {
  val actions = LocalFamilyArchive.current ?: return
  BasicText("Local backup includes private photos, names and voices in an unencrypted ZIP. Restore adds copies, up to 20 photos total.")
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    if (familyFaces().isNotEmpty()) Chip("Back up") { actions.choose(true) }
    Chip("Restore") { actions.choose(false) }
  }
  if (actions.message.isNotEmpty()) BasicText(actions.message)
}
