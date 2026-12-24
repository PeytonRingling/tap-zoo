package com.peyton.toddlergame

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.hypot
import kotlin.random.Random

/** Two languages in My words: which word comes next. */
class WordVoicesTest {
  @Test fun twoWordsTakeTurnsPerPicture() {
    val v = WordVoices { _, _ -> true }; assertEquals(listOf(0, 1, 0, 1), List(4) { v.take(0) }); assertEquals("each picture for itself", 0, v.take(1)); assertEquals(0, v.next(0)); assertEquals("looking doesn't change it", 0, v.next(0))
  }
  @Test fun oneWordIsAlwaysThatOne() {
    val v = WordVoices { i, l -> i == l }; assertEquals(listOf(0, 0, 0), List(3) { v.take(0) }); assertEquals(listOf(1, 1), List(2) { v.take(1) }); assertNull(v.take(2))
  }
  @Test fun aWordDeletedOrAddedMidway() { var second = true; val v = WordVoices { _, l -> l == 0 || second }; v.take(0); second = false; assertEquals(0, v.take(0)); second = true; assertEquals(1, v.take(0)) }
}

/** The family's own story in the Storybooks. */
class FamilyStoryTest {
  private val sink = FakeSink(); private val finds = ArrayList<String>()
  private fun book(pages: Int, w: Float = 411f, h: Float = 797f) = ZooModel(sink, Random(1), award = { finds += it }).apply { this.w = w; this.h = h; own = pages }
  private fun ZooModel.touch(p: Offset) { tick(0.21f); tap(p) }

  @Test fun itOpensFirstAndTheArrowTurnsThePages() {
    val m = book(4); m.touch(m.tab(3)); assertTrue(m.inOwn); assertEquals(0 to 4, m.leaf to m.leaves)
    repeat(4) { assertEquals(it, m.leaf); m.touch(m.nextSpot); m.tick(2.3f) }
    assertEquals(listOf("zoo.TALEfamily"), finds); assertEquals("then the first built-in story", 0, m.page)
  }
  @Test fun thePhotoReadsItsLineAgain() { val m = book(2); m.touch(m.tab(3)); m.touch(m.photoSpot); m.touch(m.photoSpot); assertEquals(2, m.rereads); assertEquals(0, m.leaf); assertTrue("no other sound over the voice", sink.animals.isEmpty()) }
  @Test fun theBookTabGoesThroughAllStories() {
    val m = book(1); m.touch(m.tab(3)); val seen = List(4) { m.page.also { m.touch(m.tab(3)) } }; assertEquals(listOf(6, 0, 3, 6), seen)
  }
  @Test fun withoutAFamilyStoryNothingChanged() { val m = book(0); m.touch(m.tab(3)); assertEquals(List(5) { if (it % 2 == 0) 0 else 3 }, List(5) { m.page.also { m.touch(m.tab(3)) } }) }
  @Test fun aStoryTakenAwayMidPageIsFine() { val m = book(3); m.touch(m.tab(3)); m.touch(m.nextSpot); m.tick(2.3f); assertEquals(1, m.leaf); m.own = 1; m.tick(0.1f); assertEquals(0, m.page); assertFalse(m.inOwn) }
  @Test fun photoAndArrowFitEveryScreen() {
    for ((w, h) in listOf(841f to 701f, 411f to 797f, 393f to 851f, 851f to 393f)) { val m = book(4, w, h); m.touch(m.tab(3)); val half = m.photoSize / 2
      assertTrue("$w x $h photo ${m.photoSize}", m.photoSize >= 130f && m.photoSpot.x - half >= 0f && m.photoSpot.y - half >= 0f && m.photoSpot.y + half < m.tab(3).y - 40f)
      assertTrue("arrow on screen", m.nextSpot.x + 45f <= w); assertTrue("and beside the photo", m.nextSpot.x - 30f > m.photoSpot.x + half)
      assertTrue("clear of the home button", m.photoSpot.x - half >= Layout.HOME_DP || m.photoSpot.y - half >= 60f || w < 420f) }
  }
}

/** The snow globe. */
class GlobeTest {
  private val sink = FakeSink(); private val saved = ArrayList<Critter>(); private val friends = listOf(Critter.DOG, Critter.CAT, Critter.COW)
  private fun globe(w: Float = 2523f, h: Float = 2103f) = GlobeModel(friends, Critter.CAT, sink, Random(1)) { saved += it }.apply { resize(w, h) }
  private fun GlobeModel.run(secs: Float) = repeat((secs * 60).toInt()) { step(1 / 60f) }
  private fun GlobeModel.inside() = flakes.all { it.x.isFinite() && it.y.isFinite() && hypot(it.x, it.y) <= 0.95f }

  @Test fun itSettlesAtTheBottomAndRests() {
    val m = globe(); m.run(14f); assertTrue(m.inside()); assertTrue("lies low: ${m.flakes.map { it.y }.average()}", m.flakes.map { it.y }.average() > 0.55); assertTrue("at rest ${m.storm}", m.storm < 0.12f); assertTrue("silent", sink.plays.isEmpty())
  }
  @Test fun aShakeLiftsItAllUpAndChimesOnce() {
    val m = globe(); m.run(14f); val low = m.flakes.map { it.y }.average(); m.tilt(0f, 9.8f); m.tilt(18f, -6f); m.run(0.6f)
    assertTrue(m.storm > 0.3f); assertTrue("up: $low to ${m.flakes.map { it.y }.average()}", m.flakes.map { it.y }.average() < low - 0.15); assertEquals(1, sink.plays.count { it.data === Sfx.twinkle }); assertTrue(m.inside())
    repeat(40) { m.tilt(if (it % 2 == 0) 25f else -25f, 9.8f); m.step(1 / 60f) }; assertTrue(m.inside()); assertTrue("chimes don't pile up", sink.plays.count { it.data === Sfx.twinkle } <= 2)
  }
  @Test fun holdingStillIsNotAShakeAndTiltingPours() {
    val m = globe(); repeat(60) { m.tilt(0f, 9.8f + 0.3f * (it % 2)); m.step(1 / 60f) }; assertTrue(sink.plays.isEmpty())
    var a = 0f; while (a < 1.5f) { a += 0.02f; m.tilt(9.8f * kotlin.math.sin(a), 9.8f * kotlin.math.cos(a)); m.step(1 / 60f) }; assertTrue("turned slowly: no shake", sink.plays.isEmpty())
    repeat(900) { m.tilt(9.8f, 0f); m.step(1 / 60f) }; assertTrue("everything lies on the right", m.flakes.map { it.x }.average() > 0.5)
  }
  @Test fun flatOnATableDownIsStillDown() { val m = globe(); repeat(800) { m.tilt(0.2f, 0.1f); m.step(1 / 60f) }; assertEquals(1f, m.gy, 0.05f); assertTrue(m.flakes.map { it.y }.average() > 0.5) }
  @Test fun aFingerStirs() { val m = globe(); m.run(14f); val c = m.c; m.down(1, c + Offset(-m.r * 0.6f, m.r * 0.7f)); repeat(12) { m.move(1, c + Offset(m.r * (-0.6f + 0.1f * it), m.r * 0.7f)); m.step(1 / 60f) }; assertTrue(m.storm > 0.15f); m.up(1); m.move(1, c); assertTrue(m.inside()) }
  @Test fun theAnimalCallsAndTheFootBringsTheNext() {
    val m = globe(); assertEquals(Critter.CAT, m.friend); m.run(1f); m.down(1, m.c + Offset(0f, m.r * 0.2f)); assertEquals(listOf(Critter.CAT to 0), sink.taps)
    m.down(2, m.foot.center); assertEquals(Critter.COW, m.friend); m.down(2, m.foot.center); assertEquals(Critter.DOG, m.friend); assertEquals(listOf(Critter.COW, Critter.DOG), saved); assertEquals(listOf(Critter.COW, Critter.DOG), sink.animals.map { it.first })
  }
  @Test fun footAndGlobeAreBigAndClearOfTheButtons() {
    for ((w, h) in listOf(2523f to 2103f, 1233f to 2391f, 1179f to 2553f, 2553f to 1179f)) { val m = globe(w, h); val d = 3f
      assertTrue("$w x $h foot ${m.foot}", m.foot.width >= 90 * d && m.foot.bottom <= h); assertTrue(m.c.x - m.r >= 0 && m.c.y - m.r >= 0)
      for (x in listOf(38f * d, w - 90f * d)) assertTrue("$w x $h the glass is clear of the corner at $x", hypot(m.c.x - x, m.c.y - 38f * d) > m.r) }
  }
  @Test fun oddInput() {
    val m = GlobeModel(emptyList(), null, sink, Random(1)); m.down(1, Offset(3f, 3f)); m.step(1f); m.resize(0f, 0f); m.resize(1233f, 2391f); m.down(1, m.foot.center); assertEquals(Critter.DOG, m.friend)
    for (p in listOf(Offset(Float.NaN, 1f), Offset(1f, Float.POSITIVE_INFINITY))) { m.down(3, p); m.move(3, p) }; m.tilt(Float.NaN, 1f); m.tilt(1e9f, -1e9f); m.step(Float.NaN); m.run(1f); assertTrue(m.inside())
  }
}

private fun jpeg(f: File, color: Int = 0xFF3366CC.toInt()) { f.parentFile!!.mkdirs(); val b = android.graphics.Bitmap.createBitmap(40, 30, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(color) }; f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) } }

/** Keep the paintings. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34])
class PaintingsTest {
  private val c = ApplicationProvider.getApplicationContext<Context>(); private val sink = FakeSink()
  @Before fun fresh() { Prefs.init(c); Paintings.reset() }
  @After fun clean() { c.filesDir.deleteRecursively(); Paintings.reset(); settle() }
  private fun model() = PaintModel(sink, Random(1)).apply { w = 1000f; h = 800f; step(0f) }
  private fun PaintModel.run(secs: Float) = repeat((secs * 60).toInt()) { t += 1 / 60f; step(1 / 60f) }
  private fun PaintModel.stroke(y: Float, n: Int = 20, id: Long = 1) { down(id, Offset(100f, y)); for (i in 1..n) { t += 1 / 60f; move(id, Offset(100f + i * 30f, y)); step(1 / 60f) }; up(id) }

  @Test fun aDotIsNotAPaintingYet() { val m = model(); m.run(5f); assertFalse(m.canKeep); m.down(1, Offset(50f, 50f)); m.up(1); assertNull(m.keep()); m.stroke(200f); assertTrue(m.canKeep) }
  @Test fun strokesThatFadedAreStillInThePicture() {
    val m = model(); m.stroke(200f); m.run(8f); assertTrue("gone from the screen", m.trails.isEmpty()); m.stroke(500f); val ink = m.keep()!!; assertEquals(2, ink.size); assertEquals(200f, ink[0].pts[0].y, 0f); assertTrue(m.keptAt > 0f)
    assertFalse("a fresh sheet", m.canKeep); m.run(PaintModel.SHOW + 0.1f); assertNull("nothing new yet", m.keep())
  }
  @Test fun anHourOfPaintingStaysSmall() { val m = model(); repeat(300) { m.stroke(100f + it, 25) }; assertTrue(m.ink.sumOf { it.pts.size } <= PaintModel.INK_POINTS); assertTrue(m.t - m.ink[0].pts.last().t <= PaintModel.INK_SECS)
    m.down(5, Offset(0f, 0f)); repeat(8000) { m.move(5, Offset((it % 90) * 10f, (it % 7) * 9f)) }; assertTrue("one endless stroke too", m.ink.sumOf { it.pts.size } <= PaintModel.INK_POINTS) }
  @Test fun foldingStretchesTheSheet() { val m = model(); m.stroke(400f); m.w = 500f; m.h = 1600f; m.step(1 / 60f); val p = m.ink[0].pts; assertEquals(50f, p[0].x, 0.01f); assertEquals(800f, p[0].y, 0.01f); assertTrue(p.all { it.x <= 500f }) }
  @Test fun thePictureHasHerStrokesInFullColour() {
    val m = model(); m.stroke(400f); m.run(8f); val img = Paintings.picture(m.keep()!!, 1000f, 800f); assertEquals(Paintings.SIDE, img.width); assertEquals(720, img.height)
    val b = img.asAndroidBitmap(); val on = Color(b.getPixel(360, 360)); val off = Color(b.getPixel(360, 60)); assertTrue("bright on the stroke $on", on.red + on.green + on.blue > 2.2f); assertTrue("night around it $off", off.red + off.green + off.blue < 1.3f)
  }
  private fun waitFor(what: () -> Boolean) { val end = System.nanoTime() + 5_000_000_000L; while (!what() && System.nanoTime() < end) Thread.sleep(10); assertTrue(what()) }
  @Test fun keptOnThePhoneAndTheOldestMakesRoom() {
    repeat(Paintings.LIMIT) { val f = File(Paintings.root(c), "photos/old$it.jpg"); jpeg(f); f.setLastModified(1_000_000L + it * 10_000L) }
    Paintings.load(c); assertEquals(Paintings.LIMIT, Paintings.images.size); val img = ImageBitmap(30, 20); Paintings.keep(c, img)
    assertEquals(Paintings.LIMIT, Paintings.images.size); assertSame(img, Paintings.newest); assertFalse(File(Paintings.root(c), "photos/old0.jpg").exists()); assertTrue(File(Paintings.root(c), "photos/old1.jpg").exists())
    val f = Paintings.images.last().first; waitFor { f.isFile && f.length() > 100 }; Paintings.reset(); Paintings.load(c); assertEquals(f, Paintings.images.last().first); assertTrue("nothing left behind", c.cacheDir.listFiles().orEmpty().none { it.extension == "jpg" })
  }
  @Test fun theLineInTheArtCorner() {
    for ((w, h) in listOf(2523f to 2103f, 1233f to 2391f, 1179f to 2553f, 2553f to 1179f)) { val m = WorldModel(); m.paintings = 12; m.setup(w, h, 240f, Mode.TILES.toSet(), Area.ART); assertTrue("on every screen", m.wall().isNotEmpty())
      m.step(1f / 60f); repeat(120) { m.step(1 / 60f) }
      m.wall().forEach { r -> assertTrue("$w x $h $r big enough", r.width >= 270f && r.height >= 230f); assertFalse("under the back button", r.overlaps(m.back)); assertTrue("under the gear", r.right <= w - 240f)
        m.cards.forEach { (_, q) -> assertFalse("$w x $h over a game: $r $q", r.overlaps(q)) } }
      assertEquals(WorldTap.Look(0), m.tap(m.wall()[0].center)); assertEquals(0, m.look); assertEquals("any touch puts it back", WorldTap.Seen, m.tap(m.back.center)); assertEquals(-1, m.look); assertEquals(Area.ART, m.focus)
      m.tap(m.wall()[0].center); repeat(((WorldModel.LOOK + 0.2f) * 60).toInt()) { m.step(1 / 60f) }; assertEquals("or by itself", -1, m.look)
      m.paintings = 0; assertTrue(m.wall().isEmpty()) }
    val farm = WorldModel(); farm.paintings = 3; farm.setup(2523f, 2103f, 240f, Mode.TILES.toSet(), Area.FARM); assertTrue(farm.wall().isEmpty())
  }
}

/** The full backup. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34])
class ProgressTest {
  private val c = ApplicationProvider.getApplicationContext<Context>(); private val p get() = Prefs.sp!!
  @Before fun fresh() { Prefs.init(c); p.edit().clear().commit(); PlayOptions.load() }
  @After fun clean() { c.filesDir.deleteRecursively(); p.edit().clear().commit(); PlayOptions.load(); listOf(Photos, WordPhotos, StoryPhotos, Paintings).forEach { it.reset() }; settle() }
  private fun put(f: File, n: Int, b: Byte = 7) { f.parentFile!!.mkdirs(); f.writeBytes(ByteArray(n) { b }) }
  private fun line(k: String, v: String) = "$k\t" + java.net.URLEncoder.encode(v, "UTF-8")

  /** Every key the app saves is either in the backup or here, with the reason. A new setting has to be put in one of the two. */
  private val left = mapOf("parentCode" to "a backup isn't locked", "playlog" to "never leaves the phone", "plays" to "stays on the phone", "dayuse" to "today only", "starday" to "today only", "startoday" to "today only",
    "micasked" to "this phone's permission", "problemseen" to "this phone's problems", "mmus" to "old", "bmus" to "old",
    "parrot" to "the microphone is a choice for each phone", "car" to "only for this trip", "kid" to "who is playing right now", "kidface" to "names a file")
  @Test fun everySavedKeyIsAccountedFor() {
    val src = File("src/main/java/com/peyton/toddlergame"); val used = HashSet<String>()
    for (f in src.listFiles()!!.filter { it.name != "Updater.kt" }) Regex("put(?:Int|Boolean|String|StringSet|Float|Long)\\(\"([A-Za-z.]+)\"").findAll(f.readText()).forEach { used += it.groupValues[1] }
    assertTrue("$used", used.size > 25)
    val sample = p.edit(); for (k in used - left.keys) if (k !in setOf("EXTRA")) sample.putString(k, "x"); sample.commit()
    val known = File(src, "Progress.kt").readText()
    assertEquals("not in Progress and not left out on purpose", emptySet<String>(), used.filter { "\"$it\"" !in known && it !in left }.toSet())
    left.keys.forEach { assertFalse("$it must stay out", "\"$it\"" in known) }
  }
  @Test fun aNewPhoneStartsWhereTheOldOneLeftOff() {
    Prefs.volume = 2; Prefs.musicVolume = 1; Prefs.enabled = setOf(Mode.PAINT, Mode.POND); Prefs.homeMap = false; Prefs.bedtimeMinutes = 20; Prefs.musicSlots = setOf(MusicSlot.POND)
    PlayOptions.pins = listOf(Mode.POND); PlayOptions.few = false; PlayOptions.evening = 18 * 60; PlayOptions.twoWords = true; PlayOptions.minutes = 30; PlayOptions.daily = true; PlayOptions.save()
    p.edit().putInt("stars", 41).putFloat("starsecs", 12.5f).putInt("stkseen", 6).putString("reef", "a;b,1").putString("zoo.home", "1,2,3").putString("scene", "night;DOG,0.5,0.5").putString("globe", "COW")
      .putBoolean("found.zoo.TALE0", true).putBoolean("found.cloud", true).putString("parentCode", "secret").putString("playlog", "log").putString("plays", "PAINT=4").putString("dayuse", "1:2").putString("name.x.jpg", "Someone").commit()
    val text = Progress.write(p); for (no in listOf("secret", "parentCode", "playlog", "plays", "PAINT=4", "dayuse", "Someone", "name.")) assertFalse(no, no in text)
    p.edit().clear().commit(); PlayOptions.load(); val before = Prefs.loaded; assertTrue(Progress.restore(p, text)); Prefs.reload(); assertEquals(before + 1, Prefs.loaded)
    assertEquals(2, Prefs.volume); assertEquals(1, Prefs.musicVolume); assertEquals(setOf(Mode.PAINT, Mode.POND), Prefs.enabled); assertFalse(Prefs.homeMap); assertEquals(20, Prefs.bedtimeMinutes); assertEquals(setOf(MusicSlot.POND), Prefs.musicSlots)
    assertEquals(listOf(Mode.POND), PlayOptions.pins); assertFalse(PlayOptions.few); assertEquals(18 * 60, PlayOptions.evening); assertTrue(PlayOptions.twoWords); assertEquals(30, PlayOptions.minutes); assertTrue(PlayOptions.daily)
    assertEquals(41, Prefs.starBank().stars); assertEquals(12.5f, Prefs.starBank().secs, 0f); assertEquals(6, Prefs.stickersSeen); assertEquals("a;b,1", p.getString("reef", null)); assertEquals("1,2,3", p.getString("zoo.home", null)); assertEquals("night;DOG,0.5,0.5", p.getString("scene", null)); assertEquals("COW", p.getString("globe", null))
    assertTrue(p.getBoolean("found.zoo.TALE0", false) && p.getBoolean("found.cloud", false)); assertFalse(p.contains("parentCode"))
  }
  @Test fun sheNeverLosesStarsOrFinds() {
    p.edit().putInt("stars", 90).putInt("stkseen", 9).putFloat("starsecs", 3f).putBoolean("found.here", true).putString("parentCode", "mine").commit()
    assertTrue(Progress.restore(p, listOf(line("stars", "12"), line("starsecs", "39"), line("stkseen", "2"), line("found.there", "true")).joinToString("\n")))
    assertEquals(90, p.getInt("stars", 0)); assertEquals(3f, p.getFloat("starsecs", 0f), 0f); assertEquals(9, p.getInt("stkseen", 0)); assertTrue(p.getBoolean("found.here", false) && p.getBoolean("found.there", false)); assertEquals("the parent code stays", "mine", p.getString("parentCode", null))
  }
  @Test fun aMadeUpFileCanOnlySetWhatIsListedInItsRange() {
    val bad = listOf(line("vol", "999"), line("mvol", "-4"), line("bedmin", "0"), line("stars", "99999999999"), line("starsecs", "NaN"), line("stkseen", "9999"), line("parentCode", "x"), line("playlog", "x"), line("hap", "maybe"), line("modes", "PAINT,../x,DROP TABLE"), line("reef", "x".repeat(5000)),
      line("found.../../x", "true"), line("found.ok", "true"), line("name.a.jpg", "x"), "novalue", "\t", "calm\t%ZZ", "few").joinToString("\n")
    assertTrue(Progress.restore(p, bad)); assertEquals(setOf("modes", "stkseen", "found.ok"), p.all.keys); assertEquals(setOf("PAINT"), p.getStringSet("modes", null)); assertEquals(Sticker.entries.size, p.getInt("stkseen", 0))
    assertFalse("nothing usable", Progress.restore(p, "hello\nworld\tx")); assertFalse(Progress.restore(p, ""))
  }

  private fun fill() {
    jpeg(File(c.filesDir, "photos/a.jpg")); val words = FamilyStore(WordPhotos.root(c)); val cup = File(words.photos, "cup.jpg"); jpeg(cup); put(words.voiceFor(cup), 3000, 1); put(words.second.voiceFor(cup), 3500, 2)
    for (i in 0..2) { val f = File(StoryPhotos.root(c), "photos/s$i.jpg"); jpeg(f, 0xFF000000.toInt() or (i * 100)); f.setLastModified(1_000_000L * (9 - i)); p.edit().putString(nameKey(f), "Page $i, " + "é".repeat(40)).commit(); put(FamilyStore(StoryPhotos.root(c)).voiceFor(f), 4000 + i) }
    for (i in 0..1) jpeg(File(Paintings.root(c), "photos/p$i.jpg")); put(Message.store(c).voiceFor(Message.LULLABY.file), 1_600_000, 5); put(Message.store(c).voiceFor(Message.GOODNIGHT.file), 5000, 6); p.edit().putInt("stars", 33).commit()
  }
  private fun save(): ByteArray { val all = listOf("" to Photos, "w" to WordPhotos, "s" to StoryPhotos, "p" to Paintings); all.forEach { it.second.reset(); it.second.load(c) }
    val out = ByteArrayOutputStream(); Memories.export(Memories.Places(c), all.associate { (m, s) -> m to s.faces().map { it.first } }, out); all.forEach { it.second.reset() }; return out.toByteArray() }

  @Test fun everythingComesBack() {
    fill(); val zip = save(); c.filesDir.deleteRecursively(); p.edit().clear().commit()
    val r = Memories.restore(Memories.Places(c), zip.inputStream(), everything = true); assertEquals(Memories.Restored(7, 0, true), r); assertEquals(33, Prefs.starBank().stars)
    val words = FamilyStore(WordPhotos.root(c)); val cup = words.photos.listFiles()!!.single(); assertEquals(3000L, words.voiceFor(cup).length()); assertEquals("the second language", 3500L, words.second.voiceFor(cup).length())
    StoryPhotos.load(c); assertEquals("the pages in their order (2, 1, 0 by time)", listOf("Page 2", "Page 1", "Page 0"), StoryPhotos.faces().map { faceName(it.first).substringBefore(",") }); assertEquals("whole lines", 48, faceName(StoryPhotos.faces()[0].first).length)
    assertEquals(4002L, FamilyStore(StoryPhotos.root(c)).voiceFor(StoryPhotos.faces()[0].first).length()); assertEquals(2, File(Paintings.root(c), "photos").listFiles()!!.size); assertEquals(1_600_000L, Message.store(c).voiceFor(Message.LULLABY.file).length())
    assertTrue("no leftovers", c.filesDir.walk().none { it.extension == "part" })
  }
  @Test fun onlyPhotosAndVoicesLeavesHerProgressAlone() { fill(); val zip = save(); c.filesDir.deleteRecursively(); p.edit().clear().putInt("stars", 5).commit(); assertFalse(Memories.restore(Memories.Places(c), zip.inputStream()).progress); assertEquals(5, Prefs.starBank().stars) }
  @Test fun aStoryOnThisPhoneStaysAndPaintingsFillTheRoom() {
    fill(); val zip = save(); for (i in 0 until 9) jpeg(File(Paintings.root(c), "photos/more$i.jpg")); assertEquals(11, File(Paintings.root(c), "photos").listFiles()!!.size)
    Memories.restore(Memories.Places(c), zip.inputStream(), true); assertEquals(3, File(StoryPhotos.root(c), "photos").listFiles()!!.size); assertEquals(Paintings.LIMIT, File(Paintings.root(c), "photos").listFiles()!!.size)
  }
  @Test fun aBackupFromBeforeThisVersionStillWorks() {
    val out = ByteArrayOutputStream(); jpeg(File(c.cacheDir, "x.jpg")); ZipOutputStream(out).use { z -> for ((n, b) in listOf("0.jpg" to File(c.cacheDir, "x.jpg").readBytes(), "0.txt" to "Ann".toByteArray(), "0.m4a" to ByteArray(3000), "goodnight.m4a" to ByteArray(4000))) { z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
    assertEquals(Memories.Restored(1, 0, false), Memories.restore(Memories.Places(c), out.toByteArray().inputStream(), true)); assertTrue(Message.store(c).hasVoice(Message.GOODNIGHT.file))
  }
  @Test fun badFilesChangeNothing() {
    fun zip(vararg e: Pair<String, ByteArray>) = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> for ((n, b) in e) { z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } } }.toByteArray()
    val ok = ByteArray(10)
    for (z in listOf(zip(), zip("../x.jpg" to ok), zip("v0.jpg" to ok), zip("s4.jpg" to ok), zip("p12.jpg" to ok), zip("w0.exe" to ok), zip("progress.txt" to ByteArray(Progress.MAX_CHARS + 1)), zip("0.jpg" to ok, "goodnight.m4a" to ByteArray(500_001)), zip("v0.m4a" to ok), "not a zip".toByteArray())) {
      assertThrows(Exception::class.java) { Memories.restore(Memories.Places(c), z.inputStream(), true) }
      assertTrue(c.filesDir.walk().none { it.isFile }); assertTrue(p.all.isEmpty())
    }
  }
  @Test fun theFileSaysWhatItHolds() { fill(); val names = ArrayList<String>(); ZipInputStream(save().inputStream()).use { z -> while (true) names += (z.nextEntry ?: break).name }
    assertEquals(setOf("0.jpg", "0.txt", "w0.jpg", "w0.txt", "w0.m4a", "v0.m4a", "s0.jpg", "s0.txt", "s0.m4a", "s1.jpg", "s1.txt", "s1.m4a", "s2.jpg", "s2.txt", "s2.m4a", "p0.jpg", "p0.txt", "p1.jpg", "p1.txt", "lullaby.m4a", "goodnight.m4a", "progress.txt"), names.toSet()) }
}

/** The second word, the story order and the lullaby on disk. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34])
class LullabyTest {
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @After fun clean() { Lullaby.stop(); Lullaby.setFade(1f); c.filesDir.deleteRecursively(); StoryPhotos.reset(); WordPhotos.reset(); settle() }
  private fun put(f: File, n: Int) { f.parentFile!!.mkdirs(); f.writeBytes(ByteArray(n) { 7 }) }

  @Test fun noneMeansTheUsualMusic() { assertFalse(Lullaby.has(c)); assertFalse(Lullaby.start(c)); assertFalse(Lullaby.playing) }
  @Test fun oneThatCannotBePlayedMeansTheUsualMusicToo() { put(Message.store(c).voiceFor(Message.LULLABY.file), 5000)
    org.robolectric.shadows.ShadowMediaPlayer.addException(org.robolectric.shadows.util.DataSource.toDataSource(Message.store(c).voiceFor(Message.LULLABY.file).path), java.io.IOException("bad")); assertFalse(Lullaby.start(c)); assertFalse(Lullaby.playing) }
  @Test fun itFadesWithTheNightAtTheMusicVolume() { val g = BgMusic.musicGain; try { BgMusic.musicGain = 0.8f; Lullaby.setFade(1f); assertEquals(0.72f, Lullaby.level(), 0.001f); Lullaby.setFade(0.5f); assertEquals(0.36f, Lullaby.level(), 0.001f); BgMusic.musicGain = 0f; assertEquals(0f, Lullaby.level(), 0f) } finally { BgMusic.musicGain = g } }
  @Test fun onlyTheLullabyIsLong() { Message.entries.forEach { assertEquals(it.name, if (it == Message.LULLABY) 180_000 else FamilyStore.MAX_MS, it.maxMs) }; assertEquals(Message.entries.size, Message.entries.map { it.key }.toSet().size) }
  @Test fun theSecondWordGoesWithItsPhoto() {
    val s = FamilyStore(WordPhotos.root(c)); val f = File(s.photos, "cup.jpg"); jpeg(f); put(s.voiceFor(f), 3000); put(s.second.voiceFor(f), 3000); put(s.second.voiceFor(File("gone.jpg")), 3000); put(File(s.second.voices, "cup.tmp"), 10)
    assertEquals(2, s.cleanOrphans()); assertTrue(s.hasVoice(f) && s.second.hasVoice(f)); assertTrue(s.removePhoto(f)); assertFalse(s.voiceFor(f).exists() || s.second.voiceFor(f).exists())
  }
  @Test fun aStoryPageCanMoveEarlierAndStaysThere() {
    val fs = (0..2).map { i -> File(StoryPhotos.root(c), "photos/$i.jpg").also { jpeg(it); it.setLastModified(1_000_000L + i * 5000L) } }; StoryPhotos.load(c)
    StoryPhotos.earlier(fs[2]); assertEquals(listOf("0", "2", "1"), StoryPhotos.images.map { it.first.nameWithoutExtension }); StoryPhotos.earlier(fs[0]); StoryPhotos.earlier(File("nope")); StoryPhotos.reset(); StoryPhotos.load(c); assertEquals(listOf("0", "2", "1"), StoryPhotos.images.map { it.first.nameWithoutExtension })
  }
}
