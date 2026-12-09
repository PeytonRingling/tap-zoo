package com.peyton.toddlergame

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** All animal clips come from the optional private `sounds/` submodule (v13.8 moved the 11 recordings there too). Every clip that is
 *  in the tree must be used (the pig plays the public `animal_piggy`, never the private squealy `animal_pig`), and init/play must still work. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnimalSoundsTest {
  @Test fun clipsMatchSubmoduleAndPlaybackNeverCrashes() {
    val c = ApplicationProvider.getApplicationContext<Context>()
    val skipped = listOf("animal_pig.ogg")
    val inTree = listOf("../sounds/res/raw", "src/main/res/raw").sumOf { d -> File(d).listFiles { f -> f.name.startsWith("animal_") && f.name.endsWith(".ogg") && f.name !in skipped }?.size ?: 0 }
    assertEquals(inTree, AnimalSounds.available(c))
    if ((File("../sounds/res/raw").listFiles { f -> f.name.startsWith("animal_") }?.size ?: 0) > 0) assertEquals("all 22 clips (18 + 4 second calls)", 22, AnimalSounds.available(c))
    else assertEquals("no submodule: no clips, synth voices", 0, AnimalSounds.available(c))
    AnimalSounds.init(c)
    Critter.entries.forEach { AnimalSounds.play(it) }
    AnimalSounds.release()
  }
}
