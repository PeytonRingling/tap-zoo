package com.peyton.toddlergame

import kotlin.math.max
import kotlin.math.min

/** Gentle stars (v14, StarsTest): playing earns them; nothing is ever taken away, there is no timer to beat and no score shown.
 *  A star needs [SECS_PER_STAR] seconds of *active* play (a touch within the last [ACTIVE_WINDOW] s), so a game left running alone
 *  earns nothing. At most [DAILY_CAP] a day, so stickers stay a nice surprise rather than a reason to keep playing. Bedtime and the
 *  sticker book itself never earn. Pure: the app feeds it frame time, touches and today's day number. */
class StarBank(stars: Int = 0, secs: Float = 0f, day: Long = 0L, today: Int = 0) {
  companion object {
    const val SECS_PER_STAR = 40f
    const val ACTIVE_WINDOW = 10f
    const val DAILY_CAP = 20
    fun earns(m: Mode?) = m != null && m != Mode.BEDTIME && m != Mode.BOOK
  }
  var stars = max(0, stars); private set
  var secs = if (secs.isFinite()) secs.coerceIn(0f, SECS_PER_STAR) else 0f; private set
  var day = day; private set
  var today = today.coerceIn(0, DAILY_CAP); private set
  private var clock = 0f
  private var lastTouch = Float.NEGATIVE_INFINITY

  /** Takes over what a restored backup saved. */
  internal fun adopt(b: StarBank) { stars = b.stars; secs = b.secs; day = b.day; today = b.today }
  fun pause() { lastTouch = Float.NEGATIVE_INFINITY }
  fun touch() { lastTouch = clock }

  fun discovery(dayNow: Long): Boolean {
    if (dayNow != day) { day = dayNow; today = 0 }
    if (today >= DAILY_CAP || stars == Int.MAX_VALUE) return false
    today++; stars++
    return true
  }

  /** Advances time by [dtIn] seconds in [mode] on day [dayNow]; true when a star was just earned. */
  fun tick(dtIn: Float, mode: Mode?, dayNow: Long): Boolean {
    val dt = if (dtIn.isFinite()) dtIn.coerceIn(0f, 1f) else 0f
    clock += dt
    if (dayNow != day) { day = dayNow; today = 0 }
    if (!earns(mode) || clock - lastTouch > ACTIVE_WINDOW || today >= DAILY_CAP || stars == Int.MAX_VALUE) return false
    secs += dt
    if (secs < SECS_PER_STAR) return false
    secs -= SECS_PER_STAR; stars++; today++
    return true
  }
}

/** Stickers in the book, in unlock order: favourites early, then everyone else. Each critter has one; a few objects too. */
enum class Sticker(val critter: Critter? = null) {
  DOG(Critter.DOG), BALLOON, CAT(Critter.CAT), STAR, COW(Critter.COW), PIG(Critter.PIG), DUCK(Critter.DUCK), HEART,
  CHICK(Critter.CHICK), LION(Critter.LION), RAINBOW, FROG(Critter.FROG), HORSE(Critter.HORSE), SHEEP(Critter.SHEEP), FISH,
  ROOSTER(Critter.ROOSTER), OWL(Critter.OWL), ROCKET, DONKEY(Critter.DONKEY), ELEPHANT(Critter.ELEPHANT), GOAT(Critter.GOAT),
  HEN(Critter.HEN), TURKEY(Critter.TURKEY), MONKEY(Critter.MONKEY);

  /** Total stars that unlock this sticker: 1, 2, 3, 5, 7, 10, 13 … gently spreading out (the 24th needs 112). Derived, never spent. */
  val need: Int get() = 1 + ordinal + ordinal * ordinal / 6

  companion object {
    fun unlocked(stars: Int): Int = entries.count { it.need <= stars }
    /** Stars until the next sticker; null when the book is full. */
    fun toNext(stars: Int): Int? = entries.firstOrNull { it.need > stars }?.let { it.need - max(0, stars) }
  }
}

/** What the book shows on open: which stickers are newly unlocked since she last looked (they glow), and the page to start on. */
internal fun bookStart(stars: Int, seen: Int, perPage: Int): Pair<IntRange, Int> {
  val got = Sticker.unlocked(stars); val s = seen.coerceIn(0, got)
  val fresh = s until got
  return fresh to (if (fresh.isEmpty() || perPage <= 0) 0 else min(fresh.first / perPage, (Sticker.entries.size - 1) / perPage))
}
