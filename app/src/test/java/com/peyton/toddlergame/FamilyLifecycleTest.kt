package com.peyton.toddlergame

import android.app.Activity
import android.content.Intent
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FamilyLifecycleTest {
  @get:Rule val rule = createComposeRule()

  @Test fun pausedTimeNeitherPlaysPromptNorUsesUndoWindow() {
    val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    val activity = controller.get()
    val main = shadowOf(Looper.getMainLooper())
    var prompts = 0; var removed = 0; var left = 10
    activity.lifecycleScope.launch { activity.lifecycle.familyPrompt(4500, 500, { prompts++ }, {}) }
    activity.lifecycleScope.launch { activity.lifecycle.undoCountdown({ left = it }, { removed++ }) }
    main.idleFor(3200, TimeUnit.MILLISECONDS)
    assertEquals(7, left)
    controller.pause()
    main.idleFor(20, TimeUnit.SECONDS)
    assertEquals(0, prompts); assertEquals(0, removed); assertEquals(7, left)
    controller.resume()
    main.idleFor(5, TimeUnit.SECONDS)
    assertEquals(1, prompts); assertEquals(0, removed)
    main.idleFor(2200, TimeUnit.MILLISECONDS)
    assertEquals(1, removed)
    controller.pause().stop().destroy()
  }

  @Test fun eachPickerKeepsItsOperationAcrossSavedStateRestoration() {
    var request = -1
    val registry = object : ActivityResultRegistry() {
      override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
        request = requestCode
      }
    }
    val owner = object : ActivityResultRegistryOwner { override val activityResultRegistry = registry }
    val restore = StateRestorationTester(rule)
    lateinit var actions: ArchiveActions
    restore.setContent {
      CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides owner) {
        actions = rememberFamilyArchive()
      }
    }
    for (what in Archive.entries) { val save = what == Archive.SAVE
      rule.runOnIdle { actions.choose(what) }
      assertNotEquals(-1, request)
      restore.emulateSavedInstanceStateRestore()
      // An unavailable provider must produce the error for the original action after recreation.
      rule.runOnIdle {
        val uri = android.net.Uri.fromFile(java.io.File(org.robolectric.RuntimeEnvironment.getApplication().cacheDir, "missing-tap-zoo-test-directory/missing.zip"))
        assertTrue(registry.dispatchResult(request, Activity.RESULT_OK, Intent().setData(uri)))
      }
      rule.waitUntil(5000) { actions.message.startsWith(if (save) "Backup failed" else "Restore failed") }
      request = -1
    }
  }
}
