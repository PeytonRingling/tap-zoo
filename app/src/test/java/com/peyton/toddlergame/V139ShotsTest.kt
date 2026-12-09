package com.peyton.toddlergame

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val FOLDED = "w411dp-h797dp-port-xxhdpi"

/** v13.9 review renders for Peyton, folded (outer screen) and unfolded (inner screen). REVIEW_V139=<dir> writes <dir>/<name>.png;
 *  skipped when unset, so the normal test run never writes outside the build. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class V139ShotsTest {
  @get:Rule val rule = createComposeRule()
  private val dir = System.getenv("REVIEW_V139")

  /** Balloons with a scripted model: each step runs [setup] then lets [ms] pass. */
  private fun balloonShot(name: String, vararg steps: Pair<(BalloonModel) -> Unit, Long>) {
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    val m = BalloonModel(FakeSink(), kotlin.random.Random(4), { Sfx.balloonPop }, stream = true, surpriseRnd = kotlin.random.Random(2))
    rule.setContent { Box(Modifier.fillMaxSize()) { BalloonsScreenFor(m) } }
    rule.mainClock.advanceTimeBy(2500)
    for ((setup, ms) in steps) { rule.runOnIdle { m.touched(); setup(m) }; rule.mainClock.advanceTimeBy(ms) }
    rule.onRoot().captureRoboImage("$dir/$name.png")
  }
  private val surprise: (BalloonModel) -> Unit = { m -> m.make(m.w * 0.55f, m.h * 0.45f, kind = BKind.ANIMAL) }
  private val popSurprise: (BalloonModel) -> Unit = { m -> m.balloons.first { it.kind == BKind.ANIMAL }.let { m.pop(it) } }

  @Test fun balloonSurpriseBeforeUnfolded() = balloonShot("1a_balloons_surprise_balloon_unfolded", surprise to 600L)
  @Test fun balloonRevealUnfolded() = balloonShot("1b_balloons_reveal_unfolded", surprise to 600L, popSurprise to 420L)
  @Test fun balloonParachuteUnfolded() = balloonShot("1c_balloons_reveal_then_parachute_unfolded", surprise to 600L, popSurprise to 2600L)
  @Config(qualifiers = FOLDED) @Test fun balloonRevealFolded() = balloonShot("1d_balloons_reveal_folded", surprise to 600L, popSurprise to 420L)
}
