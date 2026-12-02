package com.peyton.toddlergame

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** v13.4: every animal clip is the animal's sound, a short gap, then its spoken name; the donkey and pig are real recordings; every source is credited. */
class AnimalNamesTest {
  private val raw = File("src/main/res/raw")
  private val privateRaw = File("../sounds/res/raw")
  private fun file(k: Critter): File? = listOf(raw, privateRaw).map { File(it, AnimalSounds.clipName.getValue(k) + ".ogg") }.firstOrNull { it.exists() }

  /** Seconds in an Ogg Vorbis file: the last page's granule position over the sample rate in the identification header. Null if it isn't Ogg Vorbis. */
  private fun oggSeconds(f: File): Double? {
    val b = f.readBytes(); if (b.size < 64 || String(b, 0, 4, Charsets.ISO_8859_1) != "OggS") return null
    val v = String(b, 28, 7, Charsets.ISO_8859_1).let { it.substring(1) }; if (v != "vorbis") return null
    val rate = ByteBuffer.wrap(b, 40, 4).order(ByteOrder.LITTLE_ENDIAN).int
    var last = -1; for (i in b.size - 14 downTo 0) if (b[i] == 'O'.code.toByte() && b[i + 1] == 'g'.code.toByte() && b[i + 2] == 'g'.code.toByte() && b[i + 3] == 'S'.code.toByte()) { last = i; break }
    if (last < 0 || rate <= 0) return null
    return ByteBuffer.wrap(b, last + 6, 8).order(ByteOrder.LITTLE_ENDIAN).long.toDouble() / rate
  }
  private fun wavSeconds(f: File): Double {
    val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
    assertEquals("RIFF", String(b.array(), 0, 4)); val rate = b.getInt(24); val bytes = b.getInt(40); return bytes / 2.0 / rate
  }

  /** Each public clip = the animal cut (see tools/prepare_animals.py CLIPS) + 0.15 s + the name callout, so its length gives the name away. */
  private val animalSecs = mapOf(Critter.HORSE to 2.05, Critter.SHEEP to 1.12, Critter.ROOSTER to 2.24, Critter.OWL to 0.95, Critter.DONKEY to 2.43, Critter.PIG to 0.61,
    Critter.ELEPHANT to 1.80, Critter.GOAT to 1.32, Critter.HEN to 1.27, Critter.TURKEY to 1.05, Critter.MONKEY to 2.00)
  private val word = mapOf(Critter.HORSE to "horsey", Critter.SHEEP to "sheep", Critter.ROOSTER to "rooster", Critter.OWL to "owl", Critter.DONKEY to "donkey", Critter.PIG to "piggy",
    Critter.ELEPHANT to "elephant", Critter.GOAT to "goat", Critter.HEN to "hen", Critter.TURKEY to "turkey", Critter.MONKEY to "monkey")

  @Test fun everyPublicClipEndsWithItsSpokenName() {
    assertEquals(AnimalSounds.PUBLIC, animalSecs.keys); assertEquals(animalSecs.keys, word.keys)
    for (k in AnimalSounds.PUBLIC) {
      val clip = File(raw, AnimalSounds.clipName.getValue(k) + ".ogg"); assertTrue("$clip is in the repo", clip.exists())
      val name = File("../tools/name_callouts/${word.getValue(k)}.wav"); assertTrue("$name exists", name.exists())
      val nameSecs = wavSeconds(name); assertTrue("$k name ${nameSecs}s is a short word", nameSecs in 0.25..0.8)
      assertEquals("$k: animal ${animalSecs.getValue(k)} s + 0.15 s gap + name $nameSecs s", animalSecs.getValue(k) + 0.15 + nameSecs, oggSeconds(clip)!!, 0.07)
    }
  }

  @Test fun everyAnimalTileHasAClipOfASaneLength() {
    for (k in Critter.entries) {
      val f = file(k) ?: run { assertTrue("only a private clip may be absent (public clone): $k", k !in AnimalSounds.PUBLIC); null } ?: continue
      val secs = oggSeconds(f)!!
      assertTrue("$k clip $secs s is 1.0-3.3 s (animal + name, short enough not to drag)", secs in 1.0..3.3)
      assertEquals("$k: the table the mouth uses matches the file", secs, AnimalSounds.talkSecs(k).toDouble(), 0.07)
      assertTrue("$k clip small: ${f.length()}", f.length() in 6_000L..40_000L)
    }
    assertEquals(Critter.entries.toSet(), AnimalSounds.clipName.keys)
    assertEquals("no two animals share a clip", Critter.entries.size, AnimalSounds.clipName.values.toSet().size)
  }

  @Test fun theOriginalSevenWithTheirNamesAreUntouchedAndPrivate() {
    val before = setOf(Critter.DOG, Critter.CAT, Critter.COW, Critter.FROG, Critter.LION, Critter.CHICK, Critter.DUCK)
    assertTrue("cat and dog keep their ElevenLabs clips", before.all { it !in AnimalSounds.PUBLIC })
    assertEquals("animal_dog", AnimalSounds.clipName[Critter.DOG]); assertEquals("animal_cat", AnimalSounds.clipName[Critter.CAT])
    assertFalse("no private clip was copied into the public repo", before.any { File(raw, AnimalSounds.clipName.getValue(it) + ".ogg").exists() })
  }

  @Test fun pigIsARealGruntPlusPiggyAndTheSynthOinkIsOnlyTheFallback() {
    assertEquals("animal_piggy", AnimalSounds.clipName[Critter.PIG]); assertTrue(File(raw, "animal_piggy.ogg").exists())
    assertSame(Sfx.oinkOink, Sfx.animal.getValue(Critter.PIG))
    assertFalse("the squealy generated pig clip isn't referenced", AnimalSounds.clipName.values.contains("animal_pig"))
  }

  @Test fun donkeyIsTheBremerRecordingNotTheOldOne() {
    val credits = File("../SOUND_CREDITS.md").readText()
    assertTrue(credits.contains("BremerLoch-Esel") && credits.contains("Public domain", ignoreCase = true))
    assertFalse("the felix.blume clip is gone from the donkey", Regex("animal_donkey.ogg[^\\n]*felix", RegexOption.IGNORE_CASE).containsMatchIn(credits))
    val secs = oggSeconds(File(raw, "animal_donkey.ogg"))!!; assertTrue("hee + haws + name, $secs s", secs in 2.5..3.4)
  }

  @Test fun everySourceAndTheVoiceAreCredited() {
    val credits = File("../SOUND_CREDITS.md").readText()
    for (k in AnimalSounds.PUBLIC) assertTrue("${AnimalSounds.clipName[k]}.ogg credited", credits.contains(AnimalSounds.clipName.getValue(k) + ".ogg"))
    for (s in listOf("Lemasson", "Sheep bleating", "Medium rooster crowing", "Barred Owl", "BremerLoch-Esel", "Pig grunt", "Elephant sound effect", "Herd of goats bleating",
      "Hen announcing", "Gobbler", "monkeys3", "Goat Baa", "Piper", "LJ Speech", "ljspeech-high")) assertTrue("credits mention $s", credits.contains(s))
    for (s in listOf("Lemasson", "erdie", "Radio_fragola_gorizia", "satoristudios3", "CC BY 4.0", "CC BY 3.0", "LJ Speech", "Piper")) assertTrue("in-app credits mention $s", CREDITS.contains(s))
    assertFalse("only free licences (no NC, ND or share-alike)", Regex("animal_\\w+\\.ogg.*(CC BY-NC|CC BY-ND|BY-SA)").containsMatchIn(credits))
  }

  @Test fun secondCallsAreRealClipsCreditedAndAboutAsLongAsTheTalk() {
    val credits = File("../SOUND_CREDITS.md").readText()
    for ((k, n) in AnimalSounds.VARIANTS) { val f = File(raw, "$n.ogg"); assertTrue("$n exists", f.exists())
      assertTrue("$n credited", credits.contains("$n.ogg")); assertNotEquals(AnimalSounds.clipName[k], n)
      val secs = oggSeconds(f)!!; assertEquals("$n talk length", AnimalSounds.VARIANT_SECS.getValue(k).toDouble(), secs, 0.08) }
    assertFalse("dog and cat stay as they are", AnimalSounds.VARIANTS.keys.any { it == Critter.DOG || it == Critter.CAT })
  }

  @Test fun everyAnimalStillHasASynthFallbackVoice() {
    for (k in Critter.entries) { val s = Sfx.animal.getValue(k); assertTrue("$k fallback", s.size > Sfx.RATE / 5 && s.all { it.isFinite() && kotlin.math.abs(it) <= 1.5f }) }
  }

  @Test fun failurePaths() {
    val junk = File.createTempFile("not", ".ogg").apply { writeBytes(ByteArray(100) { 7 }); deleteOnExit() }
    assertNull("a file that isn't Ogg Vorbis is rejected, not misread", oggSeconds(junk))
  }

  @Test fun v136MonkeyAndGoatCallsAreTheCleanCC0Recordings() {
    val credits = File("../SOUND_CREDITS.md").readText()
    assertFalse("the hissy Fedurek pant-hoot is gone from the monkey", Regex("animal_monkey(_2)?\\.ogg[^\\n]*Fedurek").containsMatchIn(credits))
    assertTrue(Regex("animal_monkey\\.ogg[\\s\\S]{0,300}CC0").containsMatchIn(credits) && Regex("animal_monkey_2\\.ogg[\\s\\S]{0,300}CC0").containsMatchIn(credits))
    assertTrue(Regex("animal_goat_2\\.ogg[^\\n]*Goat Baa[\\s\\S]{0,200}CC0").containsMatchIn(credits))
    val tool = File("../tools/prepare_animals.py").readText()
    assertTrue("rebuildable from the same sources", tool.contains("400086_7681954") && tool.contains("400087_7681954") && tool.contains("677217_14166079"))
  }
}
