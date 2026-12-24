package com.peyton.toddlergame

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule

/** Scrolls until this node is fully in view, moving the test clock itself. The library's performScrollTo waits for the scroll to finish, and
 *  these screens are tested with the clock held (they animate forever), so from Compose 1.7 on it would wait for good. */
internal fun SemanticsNodeInteraction.scrollIntoView(rule: ComposeTestRule): SemanticsNodeInteraction {
  repeat(20) {
    val node = fetchSemanticsNode()
    var up: SemanticsNode? = node.parent; while (up != null && SemanticsActions.ScrollBy !in up.config) up = up.parent
    val box = checkNotNull(up) { "nothing here scrolls" }
    val view = box.positionInRoot; val top = node.positionInRoot.y - view.y
    val by = if (top < 0f) top else (top + node.size.height - box.size.height).coerceAtLeast(0f)
    if (by == 0f) return this
    rule.runOnUiThread { box.config[SemanticsActions.ScrollBy].action!!.invoke(0f, by) }; rule.mainClock.advanceTimeBy(1000)
  }
  error("couldn't scroll it into view")
}
