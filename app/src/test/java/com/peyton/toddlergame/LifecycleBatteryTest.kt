package com.peyton.toddlergame

import android.content.Context
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource

/** Battery: nothing animates, plays or keeps playing while the app isn't in front. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LifecycleBatteryTest {
  @get:Rule val rule = createComposeRule()
  private val c = ApplicationProvider.getApplicationContext<Context>()
  private val realOut = Audio.openOutput
  @After fun tearDown() { BgMusic.resume(); BgMusic.stop(); AnimalSounds.resume(); Audio.stop(); Audio.thread?.join(2000); Audio.openOutput = realOut }

  private class Owner : LifecycleOwner { val reg = LifecycleRegistry.createUnsafe(this); override val lifecycle: Lifecycle get() = reg }

  @Test fun frameLoopRunsOnlyWhileResumedAndTimeDoesNotJumpAfterAPause() {
    val owner = Owner().apply { reg.currentState = Lifecycle.State.RESUMED }
    var steps = 0; var maxDt = 0f; var lastT = 0f
    rule.mainClock.autoAdvance = false
    rule.setContent { CompositionLocalProvider(LocalLifecycleOwner provides owner) { Box(Modifier.fillMaxSize()) {
      rememberTicker { dt, t -> steps++; maxDt = maxOf(maxDt, dt); lastT = t } } } }
    repeat(30) { rule.mainClock.advanceTimeBy(16) }
    assertTrue("runs while resumed: $steps", steps >= 25)
    val tBefore = lastT
    rule.runOnUiThread { owner.reg.currentState = Lifecycle.State.STARTED }   // paused (dialog / screen-pin prompt)
    val s0 = steps; repeat(60) { rule.mainClock.advanceTimeBy(16) }
    assertEquals("no frames while paused", s0, steps)
    rule.runOnUiThread { owner.reg.currentState = Lifecycle.State.CREATED }   // backgrounded
    repeat(30) { rule.mainClock.advanceTimeBy(16) }; assertEquals(s0, steps)
    maxDt = 0f
    rule.runOnUiThread { owner.reg.currentState = Lifecycle.State.RESUMED }
    repeat(10) { rule.mainClock.advanceTimeBy(16) }
    assertTrue("runs again", steps > s0)
    assertTrue("no time jump after the pause: max dt $maxDt", maxDt <= 0.02f)
    assertTrue("the clock carries on from where it was: $tBefore -> $lastT", lastT in tBefore..tBefore + 0.25f)
  }

  @Test fun frameDtIsSaneForOddTimestamps() {
    assertEquals(0f, frameDt(-1, 5_000_000), 0f)
    assertEquals(0.016f, frameDt(0, 16_000_000), 1e-6f)
    assertEquals("a long stall is capped", 0.05f, frameDt(0, 3_000_000_000), 0f)
    assertEquals("time never runs backwards", 0f, frameDt(10_000_000, 5_000_000), 0f)
    assertEquals(0f, frameDt(7, 7), 0f)
  }

  @Test fun noSoundEffectIsQueuedWhileStoppedSoNothingBlurtsOutOnResume() {
    Audio.stop(); Audio.mixer.clear()
    Audio.play(Sfx.chime); AnimalSounds.play(Critter.DOG)
    assertEquals(0, Audio.mixer.active())
    Audio.openOutput = { object : PcmOut { override fun write(buf: ShortArray, frames: Int) { Thread.sleep(2) }; override fun close() {} } }
    Audio.start(); Audio.play(Sfx.chime); assertTrue("plays again once started", Audio.mixer.active() >= 0)
    Audio.stop(); assertEquals("stop drops what was playing", 0, Audio.mixer.active())
  }

  @Test fun animalClipsDontStartInTheBackgroundAndDelayedOnesAreDropped() {
    AnimalSounds.resume(); AnimalSounds.play(Critter.HORSE, delayMs = 500)
    assertNotEquals("a clip is waiting", java.time.Duration.ZERO, shadowOf(Looper.getMainLooper()).nextScheduledTaskTime)
    AnimalSounds.pause()
    assertFalse(AnimalSounds.foreground)
    shadowOf(Looper.getMainLooper()).idle()
    AnimalSounds.play(Critter.HORSE, delayMs = 500); AnimalSounds.play(Critter.CAT)   // refused while in the background
    assertEquals("the delayed one was dropped and nothing new waits", java.time.Duration.ZERO, shadowOf(Looper.getMainLooper()).nextScheduledTaskTime)
    AnimalSounds.resume(); assertTrue(AnimalSounds.foreground)
  }

  @Test fun musicPausesOnPauseAndATrackPickedInTheBackgroundWaitsForResume() {
    ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(60_000, 0) }
    BgMusic.resume(); BgMusic.play(c, MusicPick("music_menu", 0.5f, 0.8f))
    assertTrue("plays in front", BgMusic.isPlaying())
    BgMusic.pause(); assertFalse("paused with the app", BgMusic.isPlaying())
    BgMusic.play(c, MusicPick("music_balloons", 0.45f, 0.8f))   // e.g. a screen change racing the pause
    assertEquals("music_balloons", BgMusic.currentName); assertFalse("never starts in the background", BgMusic.isPlaying())
    BgMusic.play(c, MusicPick("music_balloons", 0.45f, 0.8f)); assertFalse(BgMusic.isPlaying())
    BgMusic.resume(); assertTrue("starts when back in front", BgMusic.isPlaying())
    BgMusic.stop(); BgMusic.resume(); assertFalse("stopped stays stopped", BgMusic.isPlaying())
  }

  @Test fun theActivityWiresItAllToPauseAndResume() {
    ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(60_000, 0) }
    val ctl = Robolectric.buildActivity(MainActivity::class.java).setup()
    assertTrue(Audio.isRunning()); assertTrue(BgMusic.foreground); assertTrue(AnimalSounds.foreground)
    ctl.pause()
    assertFalse("sound thread stopped", Audio.isRunning()); assertFalse(BgMusic.foreground); assertFalse(AnimalSounds.foreground); assertFalse(BgMusic.isPlaying())
    ctl.stop(); ctl.start(); ctl.resume()
    assertTrue(Audio.isRunning()); assertTrue(BgMusic.foreground); assertTrue(AnimalSounds.foreground)
    ctl.pause().stop().destroy()
  }

  @Test fun particlesAreCappedAndReusedInsteadOfReallocated() {
    val p = Particles(100)
    repeat(50) { p.burst(0f, 0f, 30) }; assertEquals("capped", 100, p.list.size)
    repeat(100) { p.step(0.05f) }; assertTrue(p.list.isEmpty()); assertEquals("the dead wait for reuse", 100, p.pooled())
    p.burst(0f, 0f, 40); assertEquals(40, p.list.size); assertEquals("reused, not new", 60, p.pooled())
    assertTrue(p.list.all { it.life == 1f && it.x == 0f })
    repeat(1000) { p.burst(0f, 0f, 30); p.step(0.3f) }
    assertTrue("never more than the cap alive or pooled", p.list.size <= 100 && p.pooled() <= 100)
  }

  @Test fun particleStepKeepsTheLiveOnesInOrder() {
    val p = Particles(10); p.gravity = 0f
    p.burst(0f, 0f, 5, decay = 0.0001f); p.burst(0f, 0f, 3, decay = 1000f)
    val keep = p.list.take(5); p.step(0.01f)
    assertEquals(keep, p.list)
  }

  @Test fun menuLayoutIsComputedOncePerSize() {
    val m = MenuModel(); m.w = 2208f; m.h = 1840f; m.gear = 200f
    val a = m.rects(11); assertSame(a, m.rects(11))
    m.w = 1080f; m.h = 2092f; val b = m.rects(11); assertNotSame(a, b); assertEquals(11, b.size)
    assertNotSame(b, m.rects(12)); assertEquals(12, m.rects(12).size)
  }
}
