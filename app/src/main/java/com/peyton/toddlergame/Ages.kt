package com.peyton.toddlergame

/** How old the child is (v16, AgesTest). A parent picks a range, never a birthday; it decides how hard games start, when they add something, and
 *  which games "A few games at a time" brings out. Without a choice everything is as it always was. Each child has their own. */
internal enum class Ages(val label: String) {
  ANY("Not set"), ONE("1 to 2"), TWO("2 to 3"), THREE("3 to 5");
  companion object {
    val now: Ages get() = PlayOptions.age
    /** Rounds go by slower for the little ones, and the older ones begin where the others arrive. */
    fun round(r: Int): Int = when (now) { ONE -> r / SLOW; THREE -> r + AHEAD; else -> r }
    const val SLOW = 4; const val AHEAD = 4
    /** One more choice than anyone else gets, once an older child has warmed up. */
    fun extra(r: Int): Int = if (now == THREE && r >= WARM && !PlayOptions.big) 1 else 0
    const val WARM = 3
    /** The most choices at once: fewer, and so bigger, for the little ones and for "Bigger targets". */
    fun most(n: Int): Int = if (now == ONE || PlayOptions.big) minOf(n, 3) else n
    /** How many choices: the first round starts with [lo], and one is added after each of the rounds in [after]. */
    fun steps(r: Int, lo: Int, vararg after: Int): Int = most(lo + after.count { round(r) >= it })
    /** The level Adaptive play starts from. */
    fun level(): Int = when (now) { THREE -> 2; TWO -> 1; else -> 0 }
    /** Games that ask for more than a one-year-old can enjoy yet. They stay on, they just aren't brought out by themselves. */
    val LATER = setOf(Mode.SORT, Mode.SHADOW, Mode.COUNT, Mode.PUZZLE, Mode.POST, Mode.MEMORY, Mode.TOGETHER)
    /** And the ones an older child has mostly grown out of. */
    val EARLY = setOf(Mode.PEEKABOO, Mode.FLAP)
    fun suits(m: Mode) = when (now) { ONE -> m !in LATER; THREE -> m !in EARLY; else -> true }
  }
}
