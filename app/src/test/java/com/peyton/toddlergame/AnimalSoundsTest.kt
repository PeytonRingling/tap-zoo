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

/** The 11 public clips are always in the build; the 7 private ElevenLabs ones come from the optional `sounds/` submodule. Every clip that is
 *  in the tree must be used (the pig plays the public `animal_piggy`, never the private squealy `animal_pig`), and init/play must still work. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnimalSoundsTest {
  @Test fun clipsMatchSubmoduleAndPlaybackNeverCrashes() {
    val c = ApplicationProvider.getApplicationContext<Context>()
    val skipped = listOf("animal_pig.ogg")
    val inTree = listOf("../sounds/res/raw", "src/main/res/raw").sumOf { d -> File(d).listFiles { f -> f.name.startsWith("animal_") && f.name.endsWith(".ogg") && f.name !in skipped }?.size ?: 0 }
    assertTrue("the 11 public recordings are always there", AnimalSounds.available(c) >= 11)
    assertEquals(inTree, AnimalSounds.available(c))
    AnimalSounds.init(c)
    Critter.entries.forEach { AnimalSounds.play(it) }
    AnimalSounds.release()
  }
}
