package com.peyton.toddlergame

import kotlin.math.max

/** "A few games at a time" (v14.9, RotationTest): home shows about [SHOWN] games and swaps [SWAP] of them each week, so 29 games never
 *  crowd a toddler and every game still gets its turn. Pinned games and Bedtime always stay. The choice is worked out from the week and
 *  the parent's list alone, so it is the same all week, on every start, with nothing to store. */
internal object Rotation {
  const val SHOWN = 8
  const val SWAP = 3
  /** With "Bigger targets": fewer games, so the pictures are bigger. */
  const val BIG = 5
  /** Weeks start on Monday (day 0 of the epoch was a Thursday). */
  fun week(day: Long): Long = Math.floorDiv(day + 3, 7L)

  /** Every place's games spread evenly along one line, so any stretch of it has something from nearly every place on the map. */
  private val LINE: List<Mode> = Area.entries.flatMap { a -> val ms = a.modes.filter { it.tile && it != Mode.BEDTIME }; ms.mapIndexed { i, m -> m to (i + 0.5f) / ms.size } }.sortedBy { it.second }.map { it.first }

  /** The games shown on [day]. [skips] = how often a parent asked for other games now. */
  fun shown(enabled: Set<Mode>, pins: List<Mode>, day: Long, skips: Int = 0): Set<Mode> {
    val most = if (PlayOptions.big) BIG else SHOWN
    if (enabled.size <= most) return enabled
    val stay = enabled.filter { it == Mode.BEDTIME || it in pins }.toSet()
    val all = LINE.filter { it in enabled && it !in stay }; val room = max(1, most - stay.size)
    // the ones that fit the child's age take the turns, as long as there are enough of them
    val line = all.filter { Ages.suits(it) }.takeIf { it.size >= room } ?: all
    if (all.size <= room) return enabled
    val from = Math.floorMod((week(day) + skips) * SWAP, line.size.toLong()).toInt()
    return stay + (0 until room).map { line[(from + it) % line.size] }
  }
}
