package com.peyton.toddlergame

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Perf harness, skipped unless PERF_LABEL is set: for every screen, 240 frames (16 ms each, a tap every 10th frame) on the Fold inner
 *  screen, measuring JVM bytes allocated on the UI thread per frame and wall time per frame (Robolectric software rendering: only useful
 *  as a before/after comparison, not as phone numbers). Writes build/perf/<label>.tsv. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w841dp-h701dp-land-xxhdpi")
class PerfBenchTest {
  @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
  private val label: String? = System.getenv("PERF_LABEL")
  // java.lang.management isn't on the Android compile classpath, but the test JVM has it
  private val mx = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
  private val alloc = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
  private fun allocated(tid: Long) = alloc.invoke(mx, tid) as Long

  private fun bench(start: String?) {
    Assume.assumeTrue(label != null)
    rule.mainClock.autoAdvance = false
    rule.setContent { Box(Modifier.fillMaxSize()) { App(start, onExit = {}) } }
    rule.mainClock.advanceTimeBy(2000)
    val tid = Thread.currentThread().id
    val view = rule.activity.window.decorView
    val bmp = android.graphics.Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    var stepBytes = 0L; var drawBytes = 0L; var stepNs = 0L; var drawNs = 0L
    fun frames(n: Int) { for (i in 0 until n) {
      if (i % 10 == 0) rule.onRoot().performTouchInput { val k = (i / 10) % 7; down(Offset(width * (0.15f + 0.11f * k), height * (0.3f + 0.06f * (k % 4)))); up() }
      val a0 = allocated(tid); val n0 = System.nanoTime()
      rule.mainClock.advanceTimeBy(16)
      val a1 = allocated(tid); val n1 = System.nanoTime()
      view.draw(canvas)   // a real draw pass every frame (Robolectric doesn't draw on its own)
      stepBytes += a1 - a0; drawBytes += allocated(tid) - a1; stepNs += n1 - n0; drawNs += System.nanoTime() - n1 } }
    frames(20)   // warm up
    stepBytes = 0; drawBytes = 0; stepNs = 0; drawNs = 0
    frames(90)
    File("build/perf").mkdirs()
    File("build/perf/$label.tsv").appendText("${start ?: "MENU"}\t${stepBytes / 90}\t${drawBytes / 90}\t${stepNs / 90 / 1000}\t${drawNs / 90 / 1000}\n")
  }
  @Test fun menu() = bench(null)
  @Test fun balloons() = bench("BALLOONS")
  @Test fun animals() = bench("ANIMALS")
  @Test fun bubbles() = bench("BUBBLES")
  @Test fun paint() = bench("PAINT")
  @Test fun aquarium() = bench("AQUARIUM")
  @Test fun drums() = bench("DRUMS")
  @Test fun peekaboo() = bench("PEEKABOO")
  @Test fun fireworks() = bench("FIREWORKS")
  @Test fun feed() = bench("FEED")
  @Test fun wash() = bench("WASH")
  @Test fun pond() = bench("POND")
}
