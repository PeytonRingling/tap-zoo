package com.peyton.toddlergame

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Favorites-first menu: how often each mode was picked (kept on the device only) decides the menu order. */
object Favorites {
  const val MAX_COUNT = 1_000_000

  /** Saved form "BALLOONS=12,ANIMALS=7". Anything else (unknown or removed modes, Bedtime, junk numbers, negatives, a missing or
   *  garbled string) is dropped, so bad data can only ever mean "no favorites yet", never a crash. */
  fun parse(raw: String?): Map<Mode, Int> {
    if (raw.isNullOrBlank()) return emptyMap()
    val out = LinkedHashMap<Mode, Int>()
    for (part in raw.split(',')) {
      val (name, num) = part.split('=', limit = 2).takeIf { it.size == 2 } ?: continue
      val mode = Mode.TILES.firstOrNull { it.name == name.trim() } ?: continue
      val n = num.trim().toIntOrNull()?.takeIf { it > 0 } ?: continue
      out[mode] = n.coerceAtMost(MAX_COUNT)
    }
    return out
  }

  fun format(counts: Map<Mode, Int>): String = counts.entries.filter { it.value > 0 }.joinToString(",") { "${it.key.name}=${it.value.coerceAtMost(MAX_COUNT)}" }

  fun bump(counts: Map<Mode, Int>, mode: Mode): Map<Mode, Int> =
    if (!mode.tile) counts else counts + (mode to ((counts[mode] ?: 0) + 1).coerceAtMost(MAX_COUNT))

  /** Most played first. Ties (and modes never played) keep their order in [modes], the default order, because the sort is stable.
   *  With [favoritesFirst] off the default order is returned as given. */
  fun order(modes: List<Mode>, counts: Map<Mode, Int>, favoritesFirst: Boolean = true): List<Mode> =
    if (favoritesFirst) modes.sortedByDescending { counts[it] ?: 0 } else modes
}

/** The order the menu shows. It is fixed when the menu comes up ([refresh], called when a game is left or Parent settings closes) and
 *  never changes while the tiles are on screen, so a toddler's second tap never lands on a tile that moved. */
class MenuOrder(private val counts: () -> Map<Mode, Int> = { Prefs.playCounts }, private val on: () -> Boolean = { Prefs.favoritesFirst }) {
  var order: List<Mode> by mutableStateOf(compute()); private set
  private fun compute() = Favorites.order(Mode.TILES, counts(), on())
  fun refresh() { order = compute() }
}
