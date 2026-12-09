package com.peyton.toddlergame

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** The soundboard has 18 animals: 7 fully ElevenLabs clips plus 11 built from real free recordings + ElevenLabs names (v13.3 horse, sheep, rooster, owl, donkey; v13.4 pig, elephant, goat, hen, turkey, monkey). */
class NewAnimalsTest {
  private val added = listOf(Critter.HORSE, Critter.SHEEP, Critter.ROOSTER, Critter.OWL, Critter.DONKEY, Critter.ELEPHANT, Critter.GOAT, Critter.HEN, Critter.TURKEY, Critter.MONKEY)

  @Test fun theyreOnTheSoundboard() {
    assertTrue(Critter.entries.containsAll(added)); assertEquals(18, Critter.entries.size)
    assertEquals("no animal twice", Critter.entries.size, Critter.entries.map { it.name }.toSet().size)
  }

  @Test fun eachHasAShortRealRecordingThatsCredited() {
    val credits = File("../SOUND_CREDITS.md").readText()
    val priv = File("../sounds/res/raw"); val hasSubmodule = (priv.listFiles { f -> f.name.startsWith("animal_") }?.size ?: 0) > 0
    for (k in added) { val f = File(priv, "animal_${k.name.lowercase()}.ogg")
      assertTrue("$f exists", !hasSubmodule || f.exists()); if (!f.exists()) continue; assertTrue("$f small: ${f.length()}", f.length() in 3_000L..40_000L)
      assertTrue("animal_${k.name.lowercase()}.ogg credited", credits.contains("animal_${k.name.lowercase()}.ogg")) }
    assertTrue("CC BY credit in the app", CREDITS.contains("Lemasson") && CREDITS.contains("CC BY 4.0"))
    assertFalse("only free licences", Regex("animal_(horse|sheep|rooster|owl|donkey|piggy|elephant|goat|hen|turkey|monkey).*(NC|ND|BY-SA)").containsMatchIn(credits))
  }

  @Test fun eachStillHasASynthFallback() {
    for (k in added) { val s = Sfx.animal.getValue(k); assertTrue(s.size > Sfx.RATE / 5); assertTrue(s.all { it.isFinite() && kotlin.math.abs(it) <= 1.5f }) }
  }

  @Test fun theAnimalsThatWereSkippedAreNotThere() { assertTrue(Critter.entries.none { it.name in setOf("WOLF", "BEAR") }) }
}
