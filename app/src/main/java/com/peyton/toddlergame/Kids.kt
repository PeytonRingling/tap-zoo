package com.peyton.toddlergame

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.*

/** Two children on one phone (v15, KidsTest): each has their own stars, stickers, finds, aquarium, little world, paintings, favorites and
 *  playtime; the family's photos, voices and the parent's settings are shared. The first child's things are simply everything saved
 *  before v15. A round picture on the home screen shows who is playing and changes it. */
internal object Kids {
  var two by mutableStateOf(false); private set
  /** Who is playing: 0 or 1. Always 0 while there is one child. */
  var now by mutableIntStateOf(0); private set
  /** The family photo each child is shown as (its file's name), or "" = [friend]. */
  private val faces = mutableStateListOf("", "")
  fun load() { val p = Prefs.base
    two = p?.getBoolean("kids", false) ?: false; now = if (two) (p?.getInt("kid", 0) ?: 0).coerceIn(0, 1) else 0
    for (i in 0..1) faces[i] = p?.getString("kidface$i", "").orEmpty() }
  /** Turning it off goes back to the first child; the second one's things stay saved for next time. */
  fun setTwo(c: Context, on: Boolean) { if (!on) choose(c, 0); two = on; Prefs.base?.edit()?.putBoolean("kids", on)?.apply() }
  /** Everything saved is this child's from here on. [Prefs.reload] tells the screens. */
  fun choose(c: Context, child: Int) {
    if (child == now || child !in 0..1) return
    now = child; Prefs.base?.edit()?.putInt("kid", child)?.apply()
    Prefs.view(); Paintings.reset(); Paintings.load(c); Prefs.reload()
  }
  fun setFace(child: Int, name: String) { faces[child] = name; Prefs.base?.edit()?.putString("kidface$child", name)?.apply() }
  fun faceName(child: Int) = faces[child]
  fun face(child: Int): ImageBitmap? = faces[child].takeIf { it.isNotEmpty() }?.let { n -> Photos.images.firstOrNull { it.first.name == n }?.second }
  /** Who stands in for a child without a photo. */
  fun friend(child: Int) = if (child == 0) Critter.CAT else Critter.DOG
}

/** The saved values as the second child sees them: their own for the keys in [OWN], the family's for the rest. */
internal class ChildPrefs(private val base: SharedPreferences) : SharedPreferences {
  companion object {
    const val MARK = "kid2."
    private val OWN = setOf("stars", "starsecs", "starday", "startoday", "stkseen", "scene", "reef", "zoo.home", "globe", "garden", "age", "contrast", "bigtaps", "lessmotion", "plays", "pinned", "playlog", "dayuse")
    fun own(key: String) = key in OWN || key.startsWith("found.")
    internal fun key(k: String?) = if (k != null && own(k)) MARK + k else k
  }
  override fun getAll(): Map<String, *> = base.all.filterKeys { !own(it) && !it.startsWith(MARK) } + base.all.filterKeys { it.startsWith(MARK) }.mapKeys { it.key.removePrefix(MARK) }
  override fun getString(k: String?, d: String?): String? = base.getString(key(k), d)
  override fun getStringSet(k: String?, d: Set<String>?): Set<String>? = base.getStringSet(key(k), d)
  override fun getInt(k: String?, d: Int) = base.getInt(key(k), d)
  override fun getLong(k: String?, d: Long) = base.getLong(key(k), d)
  override fun getFloat(k: String?, d: Float) = base.getFloat(key(k), d)
  override fun getBoolean(k: String?, d: Boolean) = base.getBoolean(key(k), d)
  override fun contains(k: String?) = base.contains(key(k))
  override fun edit(): SharedPreferences.Editor = Edit(base.edit())
  override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = base.registerOnSharedPreferenceChangeListener(l)
  override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = base.unregisterOnSharedPreferenceChangeListener(l)

  private inner class Edit(private val e: SharedPreferences.Editor) : SharedPreferences.Editor {
    override fun putString(k: String?, v: String?) = apply { e.putString(key(k), v) }
    override fun putStringSet(k: String?, v: Set<String>?) = apply { e.putStringSet(key(k), v) }
    override fun putInt(k: String?, v: Int) = apply { e.putInt(key(k), v) }
    override fun putLong(k: String?, v: Long) = apply { e.putLong(key(k), v) }
    override fun putFloat(k: String?, v: Float) = apply { e.putFloat(key(k), v) }
    override fun putBoolean(k: String?, v: Boolean) = apply { e.putBoolean(key(k), v) }
    override fun remove(k: String?) = apply { e.remove(key(k)) }
    /** Only this child's own things, never the family's. */
    override fun clear() = apply { base.all.keys.filter { it.startsWith(MARK) }.forEach { e.remove(it) } }
    override fun commit() = e.commit()
    override fun apply() = e.apply()
  }
}

/** A child's round picture: their photo, or the animal that stands in for it. */
internal fun DrawScope.drawKid(child: Int, c: Offset, r: Float, t: Float, chosen: Boolean) {
  val ring = if (child == 0) Pal.sun else Pal.sky
  clayCircle(c, r, Color.White); drawCircle(ring, r * 0.95f, c)
  val img = Kids.face(child)
  if (img != null) drawRoundPhoto(img, c, r * 0.84f)
  else { drawCircle(ring.lighten(0.65f), r * 0.84f, c); drawCritter(Kids.friend(child), c + Offset(0f, r * 0.08f), r * 0.55f, Offset(sin(t * 0.8f + child) * 0.4f, 0f), if ((t + child) % 3.3f < 0.14f) 1f else 0f, if (chosen) 0.6f else 0f) }
}

/** Shows who is playing (home screen, top left); a tap asks who it is now. */
@Composable internal fun KidButton(modifier: Modifier, onTap: () -> Unit) {
  val time = rememberTicker()
  Canvas(modifier.testTag("kid_button").size(98.dp).pointerInput(Unit) { detectTapGestures { onTap() } }) { drawKid(Kids.now, Offset(size.width * 0.52f, size.height * 0.52f), size.width * 0.34f, time.value, false) }
}

/** "Who's playing?" without words: two big faces side by side, one above the other on a tall screen. */
@Composable internal fun KidPicker(onPick: (Int) -> Unit) {
  val seen = remember { arrayOf(androidx.compose.ui.geometry.Size.Zero) }
  var picked by remember { mutableIntStateOf(-1) }; var at by remember { mutableFloatStateOf(0f) }
  val pick by rememberUpdatedState(onPick)
  val time = rememberTicker { _, t -> if (picked >= 0 && t - at > 0.35f) { val p = picked; picked = -1; pick(p) } }
  Canvas(Modifier.fillMaxSize().testTag("kid_picker").onSizeChanged { seen[0] = androidx.compose.ui.geometry.Size(it.width.toFloat(), it.height.toFloat()) }.multiTouch(Unit, onDown = { _, p -> if (picked < 0) { val i = kidAt(p, seen[0]); picked = i; at = time.value; Audio.play(Sfx.xylo[3 + i * 3], 0.5f); Fx.tap() } })) {
    val t = time.value
    if (PlayOptions.dusk) duskBackdrop(t) else modeBackdrop(Color(0xFFCDEBFF), Color(0xFFFFE6F0), t)
    for (i in 0..1) { val (c, r) = kidSpot(i, size); drawKid(i, c + Offset(0f, sin(t * 2f + i * 1.6f) * r * 0.03f), r * (if (picked == i) 1.1f else 1f), t, picked == i) }
  }
}
internal fun kidSpot(i: Int, s: androidx.compose.ui.geometry.Size): Pair<Offset, Float> {
  val land = s.width > s.height; val r = if (land) min(s.width * 0.21f, s.height * 0.38f) else min(s.width * 0.38f, s.height * 0.21f)
  return (if (land) Offset(s.width * (0.27f + 0.46f * i), s.height * 0.52f) else Offset(s.width * 0.5f, s.height * (0.29f + 0.46f * i))) to r
}
/** Anywhere on a child's half counts. */
internal fun kidAt(p: Offset, s: androidx.compose.ui.geometry.Size) = if (if (s.width > s.height) p.x < s.width / 2 else p.y < s.height / 2) 0 else 1
