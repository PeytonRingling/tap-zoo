package com.peyton.toddlergame

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The menu after the round-2 cuts: 8 kept tiles plus the new ones, Bedtime only from Parent settings, and old saved settings never break it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ModeListTest {
  private val c = ApplicationProvider.getApplicationContext<Context>()

  @Test fun tilesAndBedtimeIsNotOne() {
    assertEquals(listOf(Mode.BALLOONS, Mode.ANIMALS, Mode.BUBBLES, Mode.PAINT, Mode.AQUARIUM, Mode.DRUMS, Mode.PEEKABOO, Mode.FIREWORKS, Mode.FEED, Mode.WASH, Mode.POND), Mode.TILES)
    assertFalse(Mode.BEDTIME in Mode.TILES)
    assertEquals(Mode.TILES + Mode.BEDTIME, Mode.entries)
  }

  /** Cars & trains (v13.4) is gone: a saved menu that had it, or a start name for it, just loses it. */
  @Test fun carsAndTrainsIsGoneAndSavedSettingsDropIt() {
    assertTrue(Mode.entries.none { it.name == "VEHICLES" })
    assertEquals("only the 11 tiles are left", 11, Mode.TILES.size)
    val v13 = setOf("BALLOONS", "ANIMALS", "AQUARIUM", "BUBBLES", "VEHICLES", "DRUMS", "PEEKABOO", "PAINT", "FIREWORKS", "FEED", "WASH", "POND")
    assertEquals("a v13 menu with every tile keeps the other 11", Mode.TILES.toSet(), enabledFrom(v13, v13))
    assertEquals(setOf(Mode.PAINT, Mode.BALLOONS), enabledFrom(setOf("VEHICLES", "PAINT", "BALLOONS"), v13))
    assertEquals("only the dropped tile saved: everything shows", Mode.TILES.toSet(), enabledFrom(setOf("VEHICLES"), v13))
    assertNull("a saved/starting screen name for it opens the menu", runCatching { Mode.valueOf("VEHICLES") }.getOrNull())
    assertTrue("no vehicle honks or sounds left", Sfx::class.java.declaredMethods.none { it.name.contains("honks") })
  }

  @Test fun savedTilesKeepTheOnesThatStillExist() {
    assertEquals("Pond is new since that set was saved, so it's on", setOf(Mode.BUBBLES, Mode.PAINT, Mode.POND),
      enabledFrom(setOf("BUBBLES", "GARDEN", "PAINT", "SKY", "MUSIC", "STICKERS")))
    val now = Mode.TILES.map { it.name }.toSet()
    assertEquals("saved by v13: a parent who hid Pond keeps it hidden", setOf(Mode.BUBBLES, Mode.PAINT), enabledFrom(setOf("BUBBLES", "PAINT"), now))
    assertEquals(setOf(Mode.POND), enabledFrom(setOf("POND", "STICKERS"), now))
  }

  @Test fun savedSetWithOnlyRemovedOrHiddenModesShowsEveryTile() {
    assertEquals(Mode.TILES.toSet(), enabledFrom(setOf("GARDEN", "MUSIC", "SKY", "STICKERS")))
    assertEquals("bedtime alone can't empty the menu", Mode.TILES.toSet(), enabledFrom(setOf("BEDTIME")))
    assertEquals(Mode.TILES.toSet(), enabledFrom(emptySet()))
    assertEquals(Mode.TILES.toSet(), enabledFrom(null))
    assertEquals(Mode.TILES.toSet(), enabledFrom(setOf("", "balloons", "NOT_A_MODE")))
  }

  @Test fun prefsFromAnOlderVersionLoadWithoutCrashing() {
    val sp = c.getSharedPreferences("toddler", Context.MODE_PRIVATE)
    sp.edit().clear().putStringSet("modes", setOf("BALLOONS", "GARDEN", "MUSIC", "SKY", "BEDTIME", "STICKERS")).putBoolean("bsym", false).commit()
    Prefs.init(c)
    assertEquals("old tiles kept, Stickers dropped, new Pond tile on", setOf(Mode.BALLOONS, Mode.POND), Prefs.enabled)
    Prefs.enabled = setOf(Mode.BALLOONS, Mode.PAINT)
    assertEquals(setOf("BALLOONS", "PAINT"), sp.getStringSet("modes", null))
    assertEquals("after saving, Pond stays hidden", setOf(Mode.BALLOONS, Mode.PAINT), Prefs.enabled)
    sp.edit().clear().commit()
  }
}
