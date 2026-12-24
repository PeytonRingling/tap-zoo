package com.peyton.toddlergame

import android.content.SharedPreferences
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.math.max

/** What a full backup keeps besides the photos and voices (v14.9, ProgressTest): her stars, stickers, finds, aquarium, little world, sticker
 *  scene, the family's birthdays and the parent's settings (once per child, see [Kids]), as `key<tab>value` lines. Only the keys listed here are ever written or read, each with its own
 *  check, so a damaged or made-up file can't bring in anything else. The parent code, the play log and today's playtime are never
 *  part of it: a backup file isn't locked. */
internal object Progress {
  const val MAX_CHARS = 60_000
  private const val MAX_FINDS = 400

  private class Key(val read: (SharedPreferences, String) -> Any?, val write: (SharedPreferences.Editor, String, String) -> Unit)
  private fun number(range: IntRange) = Key({ p, k -> p.getInt(k, 0) }) { e, k, v -> v.toIntOrNull()?.takeIf { it in range }?.let { e.putInt(k, it) } }
  private val switch = Key({ p, k -> p.getBoolean(k, false) }) { e, k, v -> v.toBooleanStrictOrNull()?.let { e.putBoolean(k, it) } }
  /** Text a game parses itself, skipping bad pieces. */
  private val text = Key({ p, k -> p.getString(k, "") }) { e, k, v -> if (v.length <= 4000) e.putString(k, v) }
  /** Names of games or music slots. */
  private val names = Key({ p, k -> p.getStringSet(k, emptySet()).orEmpty().sorted().joinToString(",") }) { e, k, v ->
    v.split(',').filter { it.matches(NAME) }.let { if (it.size <= 200) e.putStringSet(k, it.toSet()) } }
  private val NAME = Regex("[A-Z0-9_]{1,40}")
  private val FIND = Regex("found[.][A-Za-z0-9_.]{1,40}")

  private val KEYS: Map<String, Key> = mapOf(
    "vol" to number(0..5), "mvol" to number(0..5), "bedmin" to number(1..120), "limit" to number(0..240), "evening" to number(0..1439), "fewskips" to number(0..9999),
    "modes" to names, "modeknown" to names, "musslots" to names, "musknown" to names,
    "pinned" to text, "birthdays" to text, "scene" to text, "reef" to text, "zoo.home" to text, "globe" to text, "garden" to text, "age" to text, "holidays" to text,
  ) + listOf("hap", "homemap", "klock", "btilt", "bstream", "favfirst", "calm", "adaptive", "limitdaily", "seasons", "few", "twowords", "kids", "contrast", "bigtaps", "lessmotion").associateWith { switch }

  fun write(p: SharedPreferences): String {
    val lines = ArrayList<String>()
    fun line(k: String, v: Any?) { if (v != null) lines += k + "\t" + URLEncoder.encode(v.toString(), "UTF-8") }
    for ((k, how) in KEYS) if (p.contains(k)) try { line(k, how.read(p, k)) } catch (_: ClassCastException) {}
    val b = StarBank(p.getInt("stars", 0), p.getFloat("starsecs", 0f)); line("stars", b.stars); line("starsecs", b.secs); line("stkseen", p.getInt("stkseen", 0))
    p.all.keys.filter { it.matches(FIND) && p.all[it] == true }.sorted().take(MAX_FINDS).forEach { line(it, true) }
    return lines.joinToString("\n")
  }

  /** Puts a backup on this phone. Nothing she has here gets less: the higher star count stays and finds add up. Settings, the
   *  aquarium, the little world and the sticker scene become the backup's. False = nothing in [text] was usable. */
  fun restore(p: SharedPreferences, text: String): Boolean {
    val got = LinkedHashMap<String, String>()
    for (l in text.lineSequence()) { val at = l.indexOf('\t'); if (at < 1) continue
      try { got.putIfAbsent(l.substring(0, at), URLDecoder.decode(l.substring(at + 1), "UTF-8")) } catch (_: IllegalArgumentException) {} }
    if (got.keys.none { it in KEYS || it == "stars" || it.matches(FIND) }) return false
    val e = p.edit()
    for ((k, v) in got) KEYS[k]?.write?.invoke(e, k, v)
    val stars = got["stars"]?.toIntOrNull()?.coerceIn(0, 1_000_000) ?: 0
    if (stars > p.getInt("stars", 0)) e.putInt("stars", stars).putFloat("starsecs", StarBank(secs = got["starsecs"]?.toFloatOrNull() ?: 0f).secs)
    e.putInt("stkseen", max(p.getInt("stkseen", 0), (got["stkseen"]?.toIntOrNull() ?: 0).coerceIn(0, Sticker.entries.size)))
    got.filter { (k, v) -> v == "true" && k.matches(FIND) }.keys.take(MAX_FINDS).forEach { e.putBoolean(it, true) }
    e.apply()
    return true
  }
}
