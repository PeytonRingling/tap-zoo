package com.peyton.toddlergame

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The three v13.5 screens draw and take taps, slides and multi-finger chords on both Fold screens without crashing. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class NewModesScreenTest {
  @get:Rule val rule = createComposeRule()

  private fun play(name: String, screen: @Composable () -> Unit) {
    rule.mainClock.autoAdvance = false
    rule.setContent { Box(Modifier.fillMaxSize()) { screen() } }
    rule.mainClock.advanceTimeBy(600)
    rule.onRoot().performTouchInput {
      for (i in 0 until 6) { down(Offset(width * (0.15f + 0.14f * i), height * 0.6f)); up() }
      down(0, Offset(width * 0.1f, height * 0.5f)); down(1, Offset(width * 0.6f, height * 0.4f))
      for (k in 1..10) { moveTo(0, Offset(width * (0.1f + 0.08f * k), height * 0.5f)); moveTo(1, Offset(width * 0.6f, height * (0.4f + 0.03f * k))) }
      up(0); up(1)
      down(Offset(width * 0.5f, height * 0.5f)); moveTo(Offset(width * 0.9f, height * 0.2f)); cancel()
    }
    repeat(30) { rule.mainClock.advanceTimeBy(16) }
    rule.onRoot().captureRoboImage("build/newmode-$name.png")   // a real draw pass
    repeat(60) { rule.mainClock.advanceTimeBy(50) }
  }

  @Test fun ballPit() = play("ballpit") { BallPitScreen() }
  @Test fun liftTheFlap() = play("flap") { LiftFlapScreen() }
  @Test fun piano() = play("piano") { PianoScreen() }
  @Test fun blocks() = play("blocks") { BlocksScreen() }
  @Config(qualifiers = "w411dp-h797dp-port-xxhdpi") @Test fun blocksFolded() = play("blocks-f") { BlocksScreen() }
  @Config(qualifiers = "w411dp-h797dp-port-xxhdpi") @Test fun ballPitFolded() = play("ballpit-f") { BallPitScreen() }
  @Config(qualifiers = "w411dp-h797dp-port-xxhdpi") @Test fun liftTheFlapFolded() = play("flap-f") { LiftFlapScreen() }
  @Config(qualifiers = "w411dp-h797dp-port-xxhdpi") @Test fun pianoFolded() = play("piano-f") { PianoScreen() }
}
