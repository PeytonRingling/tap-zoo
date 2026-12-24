package com.peyton.toddlergame

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

private const val FOLDED = "w411dp-h797dp-port-xxhdpi"
private const val PHONE_LAND = "w851dp-h393dp-land-xxhdpi"

/** Renders of everything new in v14.9, to look at (screens/v149). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class V149ShotsTest {
  @get:Rule val rule = createComposeRule()
  private val out = (System.getProperty("screens.dir") ?: "../screens") + "/v149"
  private val c = ApplicationProvider.getApplicationContext<Context>()
  @Before fun fresh() { c.getSharedPreferences("toddler", Context.MODE_PRIVATE).edit().clear().commit(); Prefs.init(c); PlayOptions.load() }

  private fun shot(name: String, ms: Long = 600, content: @Composable () -> Unit) {
    rule.mainClock.autoAdvance = false; rule.setContent { Box(Modifier.fillMaxSize()) { content() } }; rule.mainClock.advanceTimeBy(ms); save(name)
  }
  private fun save(name: String) { rule.onRoot().captureRoboImage("$out/$name.png") }
  private fun tap(p: Offset, ms: Long = 300) { rule.onRoot().performTouchInput { down(p); up() }; rule.mainClock.advanceTimeBy(ms) }

  private fun nose(n: String, seed: Int) { val m = NoseModel(FakeSink(), Random(seed)); shot("nose_$n", 2600) { NoseScreenFor(m) }
    assertNotNull(m.asked); rule.mainClock.advanceTimeBy(8500); save("nose_${n}_hint")
    tap(m.at(m.asked!!)[0].first, 350); assertNotNull(m.foundAt); save("nose_${n}_found")
    repeat(2) { rule.mainClock.advanceTimeBy(2500); tap(m.at(m.asked!!)[0].first, 200) }; rule.mainClock.advanceTimeBy(2600); assertNotNull(m.danceAt); save("nose_${n}_dance") }
  @Test fun noseUnfolded() = nose("unfolded", 3)
  @Config(qualifiers = FOLDED) @Test fun noseFolded() = nose("folded", 4)
  @Config(qualifiers = PHONE_LAND) @Test fun nosePhoneLand() = nose("phone_land", 9)
  /** Every friend with the middle of every target marked. */
  @Test fun noseFriends() = shot("nose_friends") { Canvas(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.White)) {
    NoseModel.FRIENDS.forEachIndexed { i, k -> val r = size.width / 5 / 3.4f; val f = Offset(size.width * ((i % 5) + 0.5f) / 5, size.height * (i / 5) / 2 + r * 1.9f)
      drawWholeFriend(k, f, r, 0.3f, 0f, 0f)
      Part.entries.forEachIndexed { j, p -> for ((o, s) in NoseModel.spots(k, p)) drawCircle(RAINBOW[j], s * r, f + o * r, style = androidx.compose.ui.graphics.drawscope.Stroke(4f)) } } } }
}
