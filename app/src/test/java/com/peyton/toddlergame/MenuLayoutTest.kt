package com.peyton.toddlergame

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.*
import org.junit.Test

/** The whole menu (including Train) fits every screen Tap Zoo runs on: big tiles, inside the screen, apart, and clear of the parent gear. */
class MenuLayoutTest {
  private val screens = mapOf("phone" to (1179f to 2553f), "phone land" to (2553f to 1179f), "Fold folded" to (1233f to 2391f),
    "Fold unfolded" to (2523f to 2103f), "Fold unfolded portrait" to (2103f to 2523f))
  private val gearPx = 80f * 3   // 80 dp at xxhdpi

  @Test fun everyTileFitsEveryScreen() {
    assertEquals(11 + V13_5_NEW.size + V13_9_NEW.size + 2 + V14_7_NEW.size + V14_8_NEW.size + V14_9_NEW.size + V15_NEW.size + V16_NEW.size, Mode.TILES.size)
    for (n in 2..MenuModel.ONE_PAGE) for ((screen, wh) in screens) {
      val name = "$screen ($n tiles)"
      val (w, h) = wh; val m = MenuModel().apply { this.w = w; this.h = h; this.gear = gearPx }
      val r = m.rects(n); assertEquals(name, n, r.size)
      val g = Rect(w - gearPx, 0f, w, gearPx)
      r.forEachIndexed { i, a ->
        assertTrue("$name tile $i on screen", a.left >= 0f && a.top >= 0f && a.right <= w && a.bottom <= h)
        assertFalse("$name tile $i under the gear: $a vs $g", a.overlaps(g))
        assertTrue("$name tile $i ≥ 90 dp (about 14 mm), big enough to smack: ${a.width}", a.width >= 90f * 3)
        for (j in i + 1 until r.size) assertFalse("$name tiles $i/$j overlap", a.overlaps(r[j]))
      }
    }
  }

  /** v15: with more games than fit well, the menu has pages. Every game is on exactly one, in order, and the page tile always fits too. */
  @Test fun everyGameIsOnOnePage() {
    for (n in 0..60) { val all = (0 until n).toList(); val k = MenuModel.pages(n); val pages = List(k) { MenuModel.onPage(all, it) }
      assertEquals("$n", all, pages.flatten()); if (n > 0) assertTrue(pages.all { it.isNotEmpty() })
      for (p in pages) assertTrue("$n: ${p.size}", p.size + (if (k > 1) 1 else 0) <= MenuModel.ONE_PAGE) }
    assertEquals(1, MenuModel.pages(MenuModel.ONE_PAGE)); assertEquals(2, MenuModel.pages(MenuModel.ONE_PAGE + 1)); assertEquals(3, MenuModel.pages(Mode.TILES.size))
    assertEquals("a page that no longer exists is the last one", listOf(18, 19), MenuModel.onPage((0 until 20).toList(), 7).takeLast(2))
  }
}
