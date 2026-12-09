package com.peyton.toddlergame

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs

/** A tap on an animal whose clip isn't in this build (missing file, or a public clone without the sounds submodule) still makes
 *  a sound: the synthesized voice in Sound.kt goes to the app's audio output. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MissingClipFallbackTest {
  private val written = ConcurrentLinkedQueue<ShortArray>()
  private val realOutput = Audio.openOutput

  @After fun tearDown() { AnimalSounds.release(); Audio.stop(); Audio.openOutput = realOutput }

  private fun waitForSound(timeoutMs: Long): Boolean {
    val end = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < end) { if (written.any { b -> b.any { abs(it.toInt()) > 200 } }) return true; Thread.sleep(20) }
    return false
  }

  @Test fun theMissingPrivateClipFallsBackToTheSynthVoice() {
    val c = ApplicationProvider.getApplicationContext<Context>()
    assertFalse("a clip name that doesn't exist is reported missing", AnimalSounds.has(c, "no_such_animal"))
    for (k in Critter.entries) assertTrue("$k synth voice exists", Sfx.animal.getValue(k).isNotEmpty())
    Audio.openOutput = { object : PcmOut {
      override fun write(buf: ShortArray, frames: Int) { written += buf.copyOf(frames) }
      override fun close() {}
    } }
    Audio.start()
    written.clear()
    Thread.sleep(100)
    assertFalse("silent before the tap", written.any { b -> b.any { abs(it.toInt()) > 200 } })
    AnimalSounds.init(c)   // no clip has finished loading (a public clone has none at all), so play() takes the synth path
    AnimalSounds.play(Critter.HORSE, cut = true)
    assertTrue("the synth horse voice reached the output", waitForSound(3000))
  }
}
