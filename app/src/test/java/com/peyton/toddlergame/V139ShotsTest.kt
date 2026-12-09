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

  /** Bedtime: [late] = fraction of the night already gone; [taps] = soft twinkles just made. */
  private fun bedtimeShot(name: String, late: Float, taps: List<Pair<Float, Float>>) {
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    val m = BedtimeModel(10, FakeSink(), kotlin.random.Random(5))
    var k = 0f; while (k < late * m.total) { m.step(0.1f); k += 0.1f }
    rule.setContent { Box(Modifier.fillMaxSize()) { BedtimeScreenFor(m) } }
    rule.mainClock.advanceTimeBy(800)
    rule.runOnIdle { for ((x, y) in taps) m.tap(androidx.compose.ui.geometry.Offset(x * m.w, y * m.h)) }
    rule.mainClock.advanceTimeBy(400)
    rule.onRoot().captureRoboImage("$dir/$name.png")
  }
  private val twinkleTaps = listOf(0.2f to 0.3f, 0.45f to 0.45f, 0.62f to 0.25f)
  @Test fun bedtimeStartUnfolded() = bedtimeShot("4a_bedtime_start_with_twinkles_unfolded", 0f, twinkleTaps)
  @Test fun bedtimeLateUnfolded() = bedtimeShot("4b_bedtime_winding_down_90pct_unfolded", 0.9f, listOf(0.4f to 0.35f))
  @Config(qualifiers = FOLDED) @Test fun bedtimeStartFolded() = bedtimeShot("4c_bedtime_start_with_twinkles_folded", 0f, twinkleTaps)
  @Config(qualifiers = FOLDED) @Test fun bedtimeLateFolded() = bedtimeShot("4d_bedtime_winding_down_90pct_folded", 0.9f, emptyList())

  /** The menu with every tile, so the new tiles can be checked for size and fit. */
  private fun menuShot(name: String) {
    Assume.assumeTrue(dir != null)
    rule.mainClock.autoAdvance = false
    Prefs.init(androidx.test.core.app.ApplicationProvider.getApplicationContext()); Prefs.enabled = Mode.TILES.toSet()
    rule.setContent { Box(Modifier.fillMaxSize()) { App("MENU", onExit = {}) } }
    rule.mainClock.advanceTimeBy(1500)
    rule.onRoot().captureRoboImage("$dir/$name.png")
  }
  @Test fun menuUnfolded() = menuShot("0a_menu_all_tiles_unfolded")
  @Config(qualifiers = FOLDED) @Test fun menuFolded() = menuShot("0b_menu_all_tiles_folded")
}
