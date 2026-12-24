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
/** The v13.5 modes, newest last: they go after the old default order (Favorites first moves them up once played). */
/** Tiles added since v13.4 (v13.5: ball pit, flap, piano; v13.6: block tower): all start on after an update. */
internal val V13_5_NEW = listOf(Mode.BALLPIT, Mode.FLAP, Mode.PIANO, Mode.BLOCKS)
/** Tiles added in v13.9: Where's the cow?, Family, and Bedtime became a tile. They start on after an update too. */
internal val V13_9_NEW = listOf(Mode.WHERE, Mode.FAMILY, Mode.BEDTIME)
/** Added after v14.6: Who's hiding?, Shadow match, Color sorting. */
internal val V14_7_NEW = listOf(Mode.HIDE, Mode.SHADOW, Mode.SORT)
internal val V14_8_NEW = listOf(Mode.WORDS, Mode.TOGETHER, Mode.COUNT, Mode.DRESS, Mode.BARN)
/** The last one that fits on the tile menu at 90 dp. */
internal val V14_9_NEW = listOf(Mode.NOSE)
/** v15: five more. */
internal val V15_NEW = listOf(Mode.PHONE, Mode.PUZZLE, Mode.CARE, Mode.PARROT, Mode.TEA)
internal val V16_NEW = listOf(Mode.MEMORY, Mode.FACES, Mode.PLANTS, Mode.POST, Mode.BAND, Mode.WORDBOOK)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ModeListTest {
  private val c = ApplicationProvider.getApplicationContext<Context>()

  @Test fun tilesIncludingBedtimeSinceV139() {
    assertEquals(listOf(Mode.BALLOONS, Mode.ANIMALS, Mode.BUBBLES, Mode.PAINT, Mode.AQUARIUM, Mode.DRUMS, Mode.PEEKABOO, Mode.FIREWORKS, Mode.FEED, Mode.WASH, Mode.POND) + V13_5_NEW + V13_9_NEW + Mode.TRAIN + Mode.ZOO + V14_7_NEW + V14_8_NEW + V14_9_NEW + V15_NEW + V16_NEW, Mode.TILES)
    assertTrue(Mode.BEDTIME in Mode.TILES)
    assertEquals("every mode is a tile except the v14 sticker book and the v15 birthday cake", Mode.TILES + Mode.BOOK + Mode.CAKE, Mode.entries)
    assertFalse(Mode.BOOK.tile || Mode.CAKE.tile)
  }

  /** Cars & trains (v13.4) is gone: a saved menu that had it, or a start name for it, just loses it. */
  @Test fun carsAndTrainsIsGoneAndSavedSettingsDropIt() {
    assertTrue(Mode.entries.none { it.name == "VEHICLES" })
    assertEquals("old and new tiles", 11 + V13_5_NEW.size + V13_9_NEW.size + 2 + V14_7_NEW.size + V14_8_NEW.size + V14_9_NEW.size + V15_NEW.size + V16_NEW.size, Mode.TILES.size)
    val v13 = setOf("BALLOONS", "ANIMALS", "AQUARIUM", "BUBBLES", "VEHICLES", "DRUMS", "PEEKABOO", "PAINT", "FIREWORKS", "FEED", "WASH", "POND")
    assertEquals("a v13 menu with every tile keeps the other 11 and shows the new ones", Mode.TILES.toSet(), enabledFrom(v13, v13))
    assertEquals("a parent's v13.4 custom menu keeps its choice, and the new v13.5 modes start on", setOf(Mode.PAINT) + V13_5_NEW + V13_9_NEW + Mode.TRAIN + Mode.ZOO + V14_7_NEW + V14_8_NEW + V14_9_NEW + V15_NEW + V16_NEW, enabledFrom(setOf("PAINT"), v13 - "VEHICLES"))
    assertEquals(setOf(Mode.PAINT, Mode.BALLOONS) + V13_5_NEW + V13_9_NEW + Mode.TRAIN + Mode.ZOO + V14_7_NEW + V14_8_NEW + V14_9_NEW + V15_NEW + V16_NEW, enabledFrom(setOf("VEHICLES", "PAINT", "BALLOONS"), v13))
    assertEquals("only the dropped tile saved: everything shows", Mode.TILES.toSet(), enabledFrom(setOf("VEHICLES"), v13))
    assertNull("a saved/starting screen name for it opens the menu", runCatching { Mode.valueOf("VEHICLES") }.getOrNull())
    assertTrue("no vehicle honks or sounds left", Sfx::class.java.declaredMethods.none { it.name.contains("honks") })
  }

  @Test fun savedTilesKeepTheOnesThatStillExist() {
    assertEquals("Pond (and the v13.5 modes) are new since that set was saved, so they're on", setOf(Mode.BUBBLES, Mode.PAINT, Mode.POND) + V13_5_NEW + V13_9_NEW + Mode.TRAIN + Mode.ZOO + V14_7_NEW + V14_8_NEW + V14_9_NEW + V15_NEW + V16_NEW,
      enabledFrom(setOf("BUBBLES", "GARDEN", "PAINT", "SKY", "MUSIC", "STICKERS")))
    val now = Mode.TILES.map { it.name }.toSet()
    assertEquals("saved by v13: a parent who hid Pond keeps it hidden", setOf(Mode.BUBBLES, Mode.PAINT), enabledFrom(setOf("BUBBLES", "PAINT"), now))
    assertEquals(setOf(Mode.POND), enabledFrom(setOf("POND", "STICKERS"), now))
  }

  @Test fun savedSetWithOnlyRemovedOrHiddenModesShowsEveryTile() {
    assertEquals(Mode.TILES.toSet(), enabledFrom(setOf("GARDEN", "MUSIC", "SKY", "STICKERS")))
    assertEquals("a very old saved Bedtime tile is a tile again; tiles newer than that set start on", setOf(Mode.BEDTIME, Mode.POND) + V13_5_NEW + V13_9_NEW + Mode.TRAIN + Mode.ZOO + V14_7_NEW + V14_8_NEW + V14_9_NEW + V15_NEW + V16_NEW, enabledFrom(setOf("BEDTIME")))
    assertEquals(Mode.TILES.toSet(), enabledFrom(emptySet()))
    assertEquals(Mode.TILES.toSet(), enabledFrom(null))
    assertEquals(Mode.TILES.toSet(), enabledFrom(setOf("", "balloons", "NOT_A_MODE")))
  }

  @Test fun prefsFromAnOlderVersionLoadWithoutCrashing() {
    val sp = c.getSharedPreferences("toddler", Context.MODE_PRIVATE)
    sp.edit().clear().putStringSet("modes", setOf("BALLOONS", "GARDEN", "MUSIC", "SKY", "BEDTIME", "STICKERS")).putBoolean("bsym", false).commit()
    Prefs.init(c)
    assertEquals("old tiles kept, Stickers dropped, new Pond (and v13.5, v13.9) tiles on", setOf(Mode.BALLOONS, Mode.POND) + V13_5_NEW + V13_9_NEW + Mode.TRAIN + Mode.ZOO + V14_7_NEW + V14_8_NEW + V14_9_NEW + V15_NEW + V16_NEW, Prefs.enabled)
    Prefs.enabled = setOf(Mode.BALLOONS, Mode.PAINT)
    assertEquals(setOf("BALLOONS", "PAINT"), sp.getStringSet("modes", null))
    assertEquals("after saving, Pond stays hidden", setOf(Mode.BALLOONS, Mode.PAINT), Prefs.enabled)
    sp.edit().clear().commit()
  }
}
