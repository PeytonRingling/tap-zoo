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

@Composable internal fun FamilyName(file: File, hint: String = "Name", max: Int = 24) {
  var name by remember(file) { mutableStateOf(faceName(file)) }
  BasicTextField(name, { name = it.take(max); Prefs.sp?.edit()?.putString(nameKey(file), name)?.apply() },
    singleLine = true, modifier = Modifier.width(100.dp).background(Color(0xFFF1F5FA), RoundedCornerShape(10.dp)).padding(10.dp),
    decorationBox = { field -> Box { if (name.isEmpty()) BasicText(hint, style = TextStyle(color = Color.Gray)); field() } })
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
  /** Everything a backup can hold, and where it lives on this phone. Tests leave out what they don't need. */
  class Places(val family: FamilyStore, val words: FamilyStore? = null, val messages: FamilyStore? = null, val story: FamilyStore? = null,
               val paintings: FamilyStore? = null, val prefs: android.content.SharedPreferences? = null,
               /** The second child's ([Kids]). */
               val paintings2: FamilyStore? = null, val prefs2: android.content.SharedPreferences? = null) {
    constructor(c: android.content.Context) : this(FamilyStore(c.filesDir), FamilyStore(WordPhotos.root(c)), Message.store(c),
      FamilyStore(StoryPhotos.root(c)), FamilyStore(File(c.filesDir, Paintings.folder(0))), Prefs.of(0), FamilyStore(File(c.filesDir, Paintings.folder(1))), Prefs.of(1))
    /** The photo sets with the letter their entries start with and how many fit. */
    val shelves = listOfNotNull(Shelf("", family, Photos.MAX), words?.let { Shelf("w", it, WordPhotos.LIMIT) },
      story?.let { Shelf("s", it, StoryPhotos.LIMIT, StoryPhotos.WORDS) }, paintings?.let { Shelf("p", it, Paintings.LIMIT) },
      paintings2?.let { Shelf("q", it, Paintings.LIMIT) })
  }
  class Shelf(val mark: String, val store: FamilyStore, val max: Int, val words: Int = 24)
  private const val PROGRESS = "progress.txt"; private const val PROGRESS2 = "progress2.txt"

  /** A backup: the family's photos as `0.jpg`, their names and voices beside them; her own things (My words) as `w0.jpg`, their
   *  second language as `v0.m4a`; the family story `s0`; her paintings `p0` (the second child's `q0`); the parent's messages by name;
   *  and [Progress], once per child. */
  fun export(from: Places, lists: Map<String, List<File>>, stream: OutputStream) {
    ZipOutputStream(stream.buffered()).use { zip ->
      fun entry(name: String, write: () -> Unit) {
        zip.putNextEntry(ZipEntry(name)); write(); zip.closeEntry()
      }
      fun file(name: String, f: File) = entry(name) { f.inputStream().use { it.copyTo(zip) } }
      for (s in from.shelves) lists[s.mark].orEmpty().forEachIndexed { i, f ->
        file("${s.mark}$i.jpg", f)
        entry("${s.mark}$i.txt") { zip.write(faceName(f).toByteArray()) }
        if (s.store.hasVoice(f)) file("${s.mark}$i.m4a", s.store.voiceFor(f))
        if (s.mark == "w" && s.store.second.hasVoice(f)) file("v$i.m4a", s.store.second.voiceFor(f))
      }
      from.messages?.let { for (m in Message.entries) if (it.hasVoice(m.file)) file("${m.key}.m4a", it.voiceFor(m.file)) }
      from.prefs?.let { entry(PROGRESS) { zip.write(Progress.write(it).toByteArray()) } }
      from.prefs2?.takeIf { it.getInt("stars", 0) > 0 || from.prefs?.getBoolean("kids", false) == true }?.let { entry(PROGRESS2) { zip.write(Progress.write(it).toByteArray()) } }
    }
  }

  /** [progress] = the backup's stars, stickers, decorations and settings were put on this phone too. */
  data class Restored(val count: Int, val placeholders: Int, val progress: Boolean = false) {
    fun summary() = "Added $count photos." + (if (placeholders == 0) "" else
      " $placeholders unreadable photos use placeholders. Their names and available voices were kept.") +
      if (progress) " Stars, stickers, decorations and settings are back." else ""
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

  /** Adds what is in the backup. Archive paths are never used on disk, and everything is staged and checked before anything is added.
   *  Photos of family and words that don't fit stop the restore; paintings fill the room there is; a story or a message already on
   *  this phone stays. [everything] also brings back [Progress]. */
  fun restore(to: Places, stream: InputStream, everything: Boolean = false): Restored {
    var placeholders = 0
    to.shelves.forEach { it.store.photos.mkdirs(); it.store.voices.mkdirs(); it.store.second.voices.mkdirs() }
    // the photo's mark and number, and what kind; "second" is the word in the other language
    val staged = mutableMapOf<Triple<Shelf, Int, String>, File>()
    val spoken = mutableMapOf<Message, File>()
    var progress: File? = null; var progress2: File? = null
    val added = mutableListOf<Pair<FamilyStore, File>>()
    try {
      ZipInputStream(stream.buffered()).use { zip ->
        while (true) {
          val entry = zip.nextEntry ?: break
          val message = if (to.messages == null) null else Message.entries.firstOrNull { entry.name == "${it.key}.m4a" }
          val own = entry.name == PROGRESS && to.prefs != null; val own2 = entry.name == PROGRESS2 && to.prefs2 != null
          val parts = Regex("([wvspq]?)([0-9]{1,2})[.](jpg|m4a|txt)").matchEntire(entry.name)
          require(message != null || own || own2 || parts != null)
          val tmp = File.createTempFile("import", ".part", to.family.photos.parentFile)
          val limit = when {
            own -> { require(progress == null) { tmp.delete() }; progress = tmp; Progress.MAX_CHARS }
            own2 -> { require(progress2 == null) { tmp.delete() }; progress2 = tmp; Progress.MAX_CHARS }
            message != null -> { require(message !in spoken) { tmp.delete() }; spoken[message] = tmp; if (message.maxMs > 60_000) 3_000_000 else 500_000 }
            else -> {
              val (mark, number, kind) = parts!!.destructured; val second = mark == "v"
              val shelf = to.shelves.firstOrNull { it.mark == if (second) "w" else mark }
              val key = shelf?.let { Triple(it, number.toInt(), if (second) "second" else kind) }
              require(key != null && key.second < key.first.max && key !in staged && (!second || kind == "m4a")) { tmp.delete() }
              staged[key!!] = tmp
              when (kind) { "txt" -> 512; "jpg" -> 4_000_000; else -> 500_000 }
            }
          }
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
      require(staged.isNotEmpty() || spoken.isNotEmpty() || progress != null)
      val names = mutableMapOf<File, String>()
      val plan = to.shelves.associateWith { s ->
        val ids = staged.keys.filter { it.first === s }.map { it.second }.distinct().sorted()
        val room = s.max - (s.store.photos.listFiles() ?: error("Can't read photos")).size
        when (s.mark) {
          "s" -> if (room == s.max) ids else emptyList()
          "p", "q" -> ids.takeLast(max(0, room))
          else -> ids.also { require(it.size <= room) }
        }
      }
      val now = System.currentTimeMillis()
      for ((s, ids) in plan) ids.forEachIndexed { n, i ->
        val photo = staged.getValue(Triple(s, i, "jpg"))
        // Photos.load treats an empty image as a placeholder and still looks up the matching voice.
        if (!readablePhoto(photo)) {
          photo.writeBytes(byteArrayOf())
          placeholders++
        }
        val target = File(s.store.photos, UUID.randomUUID().toString() + ".jpg")
        check(photo.renameTo(target)); added += s.store to target
        target.setLastModified(now - (ids.size - n) * 1000L)   // the order they are shown in
        staged[Triple(s, i, "m4a")]?.let { check(it.renameTo(s.store.voiceFor(target))) }
        staged[Triple(s, i, "second")]?.let { check(it.renameTo(s.store.second.voiceFor(target))) }
        names[target] = staged[Triple(s, i, "txt")]?.readText()?.take(s.words).orEmpty()
      }
      // a message recorded on this phone wins over the backup's
      to.messages?.let { o -> o.voices.mkdirs(); for ((m, f) in spoken) if (!o.hasVoice(m.file)) f.renameTo(o.voiceFor(m.file)) }
      Prefs.sp?.edit()?.apply { names.forEach { (file, name) -> putString(nameKey(file), name) } }?.apply()
      if (everything) progress2?.let { Progress.restore(to.prefs2!!, it.readText()) }
      val back = everything && progress != null && Progress.restore(to.prefs!!, progress!!.readText())
      return Restored(added.size, placeholders, back)
    } catch (e: Exception) {
      added.forEach { (owner, f) -> owner.removePhoto(f) }
      throw e
    } finally { (staged.values + spoken.values + listOfNotNull(progress, progress2)).forEach { it.delete() } }
  }
}

/** The parent's three choices; [EVERYTHING] is a restore for a new phone. */
internal enum class Archive { SAVE, PHOTOS, EVERYTHING }
internal class ArchiveActions(val message: String, val choose: (Archive) -> Unit)
internal val LocalFamilyArchive = staticCompositionLocalOf<ArchiveActions?> { null }

// Register the launchers for the lifetime of App, even if the parent panel was closed on recreation.
@Composable internal fun rememberFamilyArchive(): ArchiveActions {
  val ctx = LocalContext.current
  val places = remember(ctx) { Memories.Places(ctx) }
  val shelves = listOf("" to Photos, "w" to WordPhotos, "s" to StoryPhotos, "p" to Paintings)
  // the paintings of the child who isn't playing aren't loaded: their files, oldest first
  fun paintings(child: Int) = FamilyStore(File(ctx.filesDir, Paintings.folder(child))).photos.listFiles().orEmpty().filter { it.isFile }.sortedBy { it.lastModified() }.takeLast(Paintings.LIMIT)
  val scope = rememberCoroutineScope()
  var busy by remember { mutableStateOf(false) }
  var message by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
  fun receive(what: Archive, result: androidx.activity.result.ActivityResult) {
    if (result.resultCode != android.app.Activity.RESULT_OK || busy) return
    val uri = result.data?.data ?: return
    busy = true; val save = what == Archive.SAVE
    scope.launch {
      try {
        if (save) shelves.forEach { it.second.load(ctx) }
        val files = shelves.associate { (mark, shelf) -> mark to (if (mark == "") familyFaces() else shelf.faces()).map { it.first }.filter { it.isFile } } + (0..1).associate { (if (it == 0) "p" else "q") to paintings(it) }
        val restored = withContext(Dispatchers.IO) {
          if (save) { requireNotNull(ctx.contentResolver.openOutputStream(uri, "wt")).use { Memories.export(places, files, it) }; null }
          else requireNotNull(ctx.contentResolver.openInputStream(uri)).use { Memories.restore(places, it, what == Archive.EVERYTHING) }
        }
        message = restored?.summary() ?: "Saved ${files.values.sumOf { it.size }} photos with their voices, and the stars, stickers, decorations and settings."
        if (!save) shelves.forEach { it.second.reset(); it.second.load(ctx) }
        if (restored?.progress == true) Prefs.reload()
      } catch (e: CancellationException) { throw e }
      catch (_: Exception) { message = if (save) "Backup failed. Check storage." else "Restore failed. Check the backup and the photo limits (20 family, 12 words)." }
      finally { busy = false }
    }
  }
  val pickers = Archive.entries.associateWith { what -> rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { receive(what, it) } }
  fun choose(what: Archive) {
    val save = what == Archive.SAVE
    val action = if (save) Intent.ACTION_CREATE_DOCUMENT else Intent.ACTION_OPEN_DOCUMENT
    try {
      pickers.getValue(what).launch(Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip")
        .putExtra(Intent.EXTRA_LOCAL_ONLY, true).apply { if (save) putExtra(Intent.EXTRA_TITLE, "Tap-Zoo-Backup.zip") })
    } catch (_: Exception) { message = "No local file picker available." }
  }
  if (busy) androidx.compose.ui.window.Dialog(onDismissRequest = {}) {
    BasicText("Working…", modifier = Modifier.background(Color.White).padding(24.dp))
  }
  return ArchiveActions(message, ::choose)
}

@Composable internal fun FamilyArchiveControls() {
  val actions = LocalFamilyArchive.current ?: return
  var ask by remember { mutableStateOf(false) }
  BasicText("A backup is one unlocked ZIP file on this phone: photos, names, voices, words, story, paintings, messages, stars, stickers, decorations and settings. The parent code and the play log stay out of it.", style = TextStyle(fontSize = 14.sp, color = Color(0xFF666677), lineHeight = 19.sp))
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Chip("Back up") { actions.choose(Archive.SAVE) }
    Chip("Restore") { ask = true }
  }
  if (actions.message.isNotEmpty()) BasicText(actions.message)
  if (ask) FamilyDialog("What should come back?", { ask = false }) {
    Chip("Everything") { ask = false; actions.choose(Archive.EVERYTHING) }
    BasicText("For a new phone. Settings, the aquarium and the sticker scene become the backup's. The higher star count stays.", style = SMALL)
    Chip("Photos and voices") { ask = false; actions.choose(Archive.PHOTOS) }
    BasicText("Adds copies: up to 20 family photos, 12 words and 12 paintings. A story or a message already on this phone stays.", style = SMALL)
  }
}
