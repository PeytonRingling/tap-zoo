package com.peyton.toddlergame

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** v13.4: every animal clip is the animal's sound, a short gap, then its spoken name; the donkey and pig are real recordings; every source is credited.
 *  v13.8: the 11 names that were Piper are ElevenLabs "Jessica" like the originals, and those 15 clips moved into the private sounds submodule. */
class AnimalNamesTest {
  private val raw = File("src/main/res/raw")
  private val privateRaw = File("../sounds/res/raw")
  private val hasSubmodule = (privateRaw.listFiles { f -> f.name.startsWith("animal_") && f.name.endsWith(".ogg") }?.size ?: 0) > 0
  private fun file(k: Critter): File? = listOf(privateRaw, raw).map { File(it, AnimalSounds.clipName.getValue(k) + ".ogg") }.firstOrNull { it.exists() }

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
    val a = f.readBytes(); val b = ByteBuffer.wrap(a).order(ByteOrder.LITTLE_ENDIAN)
    assertEquals("RIFF", String(a, 0, 4)); val rate = b.getInt(24)
    var i = 12   // walk the chunks: ffmpeg may add a LIST chunk before "data"
    while (i + 8 <= a.size) {
      val size = b.getInt(i + 4)
      if (String(a, i, 4) == "data") return size / 2.0 / rate
      i += 8 + size + (size and 1)
    }
    error("$f has no data chunk")
  }

  /** Each clip from a real recording = the animal cut (see tools/prepare_animals.py CLIPS) + 0.15 s + the ElevenLabs name, so its length gives the name away. */
  private val animalSecs = mapOf(Critter.HORSE to 2.05, Critter.SHEEP to 1.12, Critter.ROOSTER to 2.24, Critter.OWL to 0.95, Critter.DONKEY to 2.40, Critter.PIG to 0.61,
    Critter.ELEPHANT to 1.80, Critter.GOAT to 1.32, Critter.HEN to 1.27, Critter.TURKEY to 1.05, Critter.MONKEY to 2.25, Critter.LION to 1.10, Critter.FROG to 1.05)
  private val word = mapOf(Critter.HORSE to "horsey", Critter.SHEEP to "sheep", Critter.ROOSTER to "rooster", Critter.OWL to "owl", Critter.DONKEY to "donkey", Critter.PIG to "piggy",
    Critter.ELEPHANT to "elephant", Critter.GOAT to "goat", Critter.HEN to "hen", Critter.TURKEY to "turkey", Critter.MONKEY to "monkey", Critter.LION to "lion", Critter.FROG to "froggy")

  private val originalSeven = setOf(Critter.DOG, Critter.CAT, Critter.COW, Critter.FROG, Critter.LION, Critter.CHICK, Critter.DUCK)

  @Test fun all18AnimalsHaveAnAnimalNameClipWhenTheSubmoduleIsPresent() {
    assertEquals(18, Critter.entries.size); assertEquals(18, AnimalSounds.clipName.values.toSet().size)
    assertEquals("the recorded clips: the 11 animals whose names were Piper + lion and frog (v13.9)", Critter.entries.toSet() - originalSeven + Critter.LION + Critter.FROG, word.keys)
    assertEquals(AnimalSounds.RECORDED, word.keys)
    assertEquals(word.keys, animalSecs.keys)
    if (!hasSubmodule) return   // public clone: see theMissingPrivateClipFallsBackToTheSynthVoice
    for (k in Critter.entries) assertTrue("$k: ${AnimalSounds.clipName[k]}.ogg is in the private submodule", File(privateRaw, AnimalSounds.clipName.getValue(k) + ".ogg").exists())
    for ((k, n) in AnimalSounds.VARIANTS) assertTrue("$k second call $n.ogg", File(privateRaw, "$n.ogg").exists())
  }

  /** v13.9: every animal has its "Where's the ...?" prompt, and there's the cheer, all private (never in the public res/raw). */
  @Test fun whereTheCowPromptsArePrivateAndComplete() {
    for (n in AnimalSounds.PROMPTS.values + AnimalSounds.YAY) {
      assertFalse("$n must not be in the public repo", File(raw, "$n.ogg").exists())
      if (privateRaw.isDirectory) { val f = File(privateRaw, "$n.ogg"); assertTrue("$n missing", f.exists())
        val secs = oggSeconds(f)!!; assertTrue("$n is a short prompt: $secs s", secs in 0.4..(if (n == AnimalSounds.YAY) 1.3 else WhereModel.PROMPT_SECS.toDouble())) }
    }
    assertEquals("one prompt per animal", Critter.entries.size, AnimalSounds.PROMPTS.values.toSet().size)
  }

  @Test fun everyRecordedClipEndsWithItsElevenLabsName() {
    if (!hasSubmodule) return
    for (k in AnimalSounds.RECORDED) {
      val clip = File(privateRaw, AnimalSounds.clipName.getValue(k) + ".ogg")
      val name = File("../sounds/names/${word.getValue(k)}.wav"); assertTrue("$name exists", name.exists())
      val nameSecs = wavSeconds(name); assertTrue("$k name ${nameSecs}s is a short word", nameSecs in 0.25..0.8)
      assertEquals("$k: animal ${animalSecs.getValue(k)} s + 0.15 s gap + name $nameSecs s", animalSecs.getValue(k) + 0.15 + nameSecs, oggSeconds(clip)!!, 0.07)
    }
  }

  @Test fun noElevenLabsOrPiperAssetIsInThePublicRepo() {
    val publicAnimals = (raw.listFiles { f -> f.name.startsWith("animal_") } ?: emptyArray()).map { it.name }
    assertEquals("animal clips with ElevenLabs names live only in the private submodule", emptyList<String>(), publicAnimals)
    assertFalse(File("../tools/name_callouts").exists()); assertFalse(File("../tools/make_name_callouts.py").exists())
  }

  @Test fun everyAnimalTileHasAClipOfASaneLength() {
    for (k in Critter.entries) {
      val f = file(k) ?: run { assertTrue("only a private clip may be absent (public clone): $k", !hasSubmodule); null } ?: continue
      val secs = oggSeconds(f)!!
      assertTrue("$k clip $secs s is 1.0-3.3 s (animal + name, short enough not to drag)", secs in 1.0..3.3)
      assertEquals("$k: the table the mouth uses matches the file", secs, AnimalSounds.talkSecs(k).toDouble(), 0.07)
      assertTrue("$k clip small: ${f.length()}", f.length() in 6_000L..40_000L)
    }
    assertEquals(Critter.entries.toSet(), AnimalSounds.clipName.keys)
    assertEquals("no two animals share a clip", Critter.entries.size, AnimalSounds.clipName.values.toSet().size)
  }

  @Test fun theOriginalSevenWithTheirNamesAreUntouchedAndPrivate() {
    val before = originalSeven - setOf(Critter.LION, Critter.FROG)   // v13.9: lion and frog are real recordings (+ their original names)
    assertTrue("cat and dog keep their ElevenLabs clips", before.all { it !in AnimalSounds.RECORDED })
    assertEquals("animal_dog", AnimalSounds.clipName[Critter.DOG]); assertEquals("animal_cat", AnimalSounds.clipName[Critter.CAT])
    assertFalse("no private clip was copied into the public repo", before.any { File(raw, AnimalSounds.clipName.getValue(it) + ".ogg").exists() })
  }

  @Test fun pigIsARealGruntPlusPiggyAndTheSynthOinkIsOnlyTheFallback() {
    assertEquals("animal_piggy", AnimalSounds.clipName[Critter.PIG]); assertTrue(!hasSubmodule || File(privateRaw, "animal_piggy.ogg").exists())
    assertSame(Sfx.oinkOink, Sfx.animal.getValue(Critter.PIG))
    assertFalse("the squealy generated pig clip isn't referenced", AnimalSounds.clipName.values.contains("animal_pig"))
  }

  /** v13.9: donkey, lion and frog are the picked CC0 recordings (credited), and the clips are about as long as their talk time. */
  @Test fun v139DonkeyLionAndFrogAreThePickedCC0Recordings() {
    val credits = File("../SOUND_CREDITS.md").readText()
    for ((clip, src) in listOf("animal_donkey.ogg" to "Sacha.Julien", "animal_lion.ogg" to "Podcapocalipsis", "animal_frog.ogg" to "CVLTIV8R"))
      assertTrue("$clip credits $src", Regex("$clip[^\\n]*$src").containsMatchIn(credits))
    assertFalse("the felix.blume clip is gone from the donkey", Regex("animal_donkey.ogg[^\\n]*felix", RegexOption.IGNORE_CASE).containsMatchIn(credits))
    for (s in listOf("Sacha.Julien", "Podcapocalipsis", "CVLTIV8R")) assertTrue("in-app credits mention $s", CREDITS.contains(s))
    if (!hasSubmodule) return
    val secs = oggSeconds(File(privateRaw, "animal_donkey.ogg"))!!; assertTrue("hee-haw + name, $secs s", secs in 2.5..3.4)
    for (n in listOf("lion", "froggy")) assertTrue("$n name kept privately", File("../sounds/names/$n.wav").exists())
  }

  @Test fun everySourceAndTheVoiceAreCredited() {
    val credits = File("../SOUND_CREDITS.md").readText()
    for (k in AnimalSounds.RECORDED) assertTrue("${AnimalSounds.clipName[k]}.ogg credited", credits.contains(AnimalSounds.clipName.getValue(k) + ".ogg"))
    for (s in listOf("Lemasson", "Sheep bleating", "Medium rooster crowing", "Barred Owl", "Sacha.Julien", "Podcapocalipsis", "CVLTIV8R", "Pig grunt", "Elephant sound effect", "Herd of goats bleating",
      "Hen announcing", "Gobbler", "monkeys3", "Goat Baa", "elevenlabs.io", "Jessica", "eleven_multilingual_v2")) assertTrue("credits mention $s", credits.contains(s))
    for (s in listOf("Lemasson", "erdie", "Radio_fragola_gorizia", "satoristudios3", "CC BY 4.0", "CC BY 3.0", "elevenlabs.io", "Jessica")) assertTrue("in-app credits mention $s", CREDITS.contains(s))
    assertFalse("the retired Piper voice isn't credited in the app", CREDITS.contains("Piper") || CREDITS.contains("LJ Speech"))
    assertFalse("only free licences (no NC, ND or share-alike)", Regex("animal_\\w+\\.ogg.*(CC BY-NC|CC BY-ND|BY-SA)").containsMatchIn(credits))
  }

  @Test fun secondCallsAreRealClipsCreditedAndAboutAsLongAsTheTalk() {
    val credits = File("../SOUND_CREDITS.md").readText()
    if (!hasSubmodule) return
    for ((k, n) in AnimalSounds.VARIANTS) { val f = File(privateRaw, "$n.ogg"); assertTrue("$n exists", f.exists())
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
