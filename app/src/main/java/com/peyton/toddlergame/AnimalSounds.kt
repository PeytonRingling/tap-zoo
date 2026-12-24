package com.peyton.toddlergame

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper

/** Animal voice clips played through SoundPool: res/raw/animal_*.ogg. Every clip is the animal's sound, a short gap, then its spoken name
 *  ("Piggy!"), every name in the same ElevenLabs "Jessica" voice. All clips live in the private `sounds/` submodule: 7 (dog, cat, cow,
 *  frog, lion, chick, duck) are fully ElevenLabs; the other 11 ([RECORDED]) are real public-domain/CC recordings plus an ElevenLabs name,
 *  built by tools/prepare_animals.py, see SOUND_CREDITS.md. Clips are looked up by name, so a build without the submodule (or a missing
 *  clip, or one still loading) plays the synthesized voice instead. */
object AnimalSounds {
  /** Milliseconds that only ever go forward: the wall clock can be set back, which would silence every animal until it caught up. */
  private fun clock() = System.nanoTime() / 1_000_000
  private var pool: SoundPool? = null
  private val ids = HashMap<Critter, Int>(); private var ready = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
  private val main by lazy { Handler(Looper.getMainLooper()) }
  private var lastPlay = clock() - 350; private var lastStream = 0
  /** Resource name of each critter's clip. The pig's is `animal_piggy` (real grunt + "Piggy!"), not the private `animal_pig`. */
  internal val clipName: Map<Critter, String> = Critter.entries.associateWith { if (it == Critter.PIG) "animal_piggy" else "animal_${it.name.lowercase()}" }
  /** The clips built from real free recordings by tools/prepare_animals.py (the other 5 are fully ElevenLabs; lion and frog since v13.9). */
  internal val RECORDED = setOf(Critter.LION, Critter.FROG, Critter.PIG, Critter.HORSE, Critter.SHEEP, Critter.ROOSTER, Critter.OWL, Critter.DONKEY, Critter.ELEPHANT, Critter.GOAT, Critter.HEN, Critter.TURKEY, Critter.MONKEY)
  /** Length of each clip in seconds (animal + name); an animal "talks" (mouth moves) that long. Checked against the files by AnimalNamesTest. */
  internal val CLIP_SECS = mapOf(Critter.DOG to 1.38f, Critter.CAT to 1.31f, Critter.COW to 1.33f, Critter.FROG to 1.66f, Critter.LION to 1.74f, Critter.CHICK to 1.17f,
    Critter.DUCK to 1.24f, Critter.PIG to 1.16f, Critter.HORSE to 2.67f, Critter.SHEEP to 1.61f, Critter.ROOSTER to 2.91f, Critter.OWL to 1.52f, Critter.DONKEY to 3.00f,
    Critter.ELEPHANT to 2.40f, Critter.GOAT to 1.85f, Critter.HEN to 1.84f, Critter.TURKEY to 1.72f, Critter.MONKEY to 2.84f)
  fun talkSecs(k: Critter, variant: Int = 0): Float = (if (variant % 2 == 1) VARIANT_SECS[k] else null) ?: CLIP_SECS[k] ?: 1.3f
  /** A second real call from the same recording (+ the same name), played on a quick second tap. Only where the recording had a clear one. */
  internal val VARIANTS = mapOf(Critter.SHEEP to "animal_sheep_2", Critter.GOAT to "animal_goat_2", Critter.ELEPHANT to "animal_elephant_2", Critter.MONKEY to "animal_monkey_2")
  internal val VARIANT_SECS = mapOf(Critter.SHEEP to 1.93f, Critter.GOAT to 1.75f, Critter.ELEPHANT to 2.40f, Critter.MONKEY to 2.39f)
  private val ids2 = HashMap<Critter, Int>()
  /** v13.9 "Where's the cow?" prompts (`where_<animal>`, same Jessica names as the clips) and the "Yay, you found it!" cheer. */
  internal val PROMPTS: Map<Critter, String> = Critter.entries.associateWith { "where_${it.name.lowercase()}" }
  internal const val YAY = "where_yay"
  private val named = HashMap<String, Int>()

  /** Raw resource id for [name], or 0 if this build doesn't include it (public clone without the sounds submodule). */
  @android.annotation.SuppressLint("DiscouragedApi")
  private fun rawId(c: Context, name: String): Int = c.resources.getIdentifier(name, "raw", c.packageName)

  /** Whether this build has the clip [name]. */
  internal fun has(c: Context, name: String): Boolean = rawId(c, name) != 0
  /** How many animal clips this build uses: 22 (18 + 4 second calls) with the sounds submodule, 0 without. */
  internal fun available(c: Context): Int = (clipName.values + VARIANTS.values).count { has(c, it) }
  /** v14 baby calls in this build (7 with the private sounds, 0 in a public clone: the babies squeak instead). */
  internal fun babiesAvailable(c: Context): Int = BABIES.count { has(c, it.clip) }

  private var generation = 0
  private var loading = false
  fun init(c: Context) {
    if (pool != null || loading) return
    loading = true
    val ticket = ++generation
    val app = c.applicationContext
    // Construct and enqueue the clips off the UI thread. Publish one complete set on main.
    Thread {
      val voices = HashMap<Critter, Int>()
      val variants = HashMap<Critter, Int>()
      val prompts = HashMap<String, Int>()
      val loaded = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
      val p = runCatching {
        SoundPool.Builder().setMaxStreams(3).setAudioAttributes(AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
      }.getOrNull()
      if (p != null) {
        p.setOnLoadCompleteListener { _, id, status -> if (status == 0) loaded.add(id) }
        fun load(name: String) = runCatching {
          rawId(app, name).takeIf { it != 0 }?.let { p.load(app, it, 1) }
        }.getOrNull()
        clipName.forEach { (k, n) -> load(n)?.let { voices[k] = it } }
        VARIANTS.forEach { (k, n) -> load(n)?.let { variants[k] = it } }
        (PROMPTS.values + YAY + BABIES.map { it.clip }).forEach { n -> load(n)?.let { prompts[n] = it } }
      }
      Handler(Looper.getMainLooper()).post {
        if (ticket != generation) p?.release()
        else {
          loading = false
          ids.putAll(voices); ids2.putAll(variants); named.putAll(prompts)
          ready = loaded
          pool = p
        }
      }
    }.apply { name = "zoo-voices"; isDaemon = true; start() }
  }
  /** False between onPause and onResume: no clip starts (a delayed one is dropped) and playing ones are paused. */
  @Volatile var foreground = true; private set
  fun pause() { foreground = false; main.removeCallbacksAndMessages(null); pool?.autoPause() }
  fun resume() { foreground = true; pool?.autoResume() }
  /** Leaving a screen: an animal it asked for "in a moment" must not call out over the next one. */
  fun dropPending() = main.removeCallbacksAndMessages(null)
  fun release() { generation++; loading = false; pool?.release(); pool = null; ids.clear(); ids2.clear(); named.clear(); ready.clear() }

  /** [variant] odd = the second call where there is one ([VARIANTS]), else the usual clip. [cut]: stop the clip playing now and
   *  skip the 350 ms pile-up guard (the soundboard, where each tap is one deliberate animal); other modes keep the guard. */
  fun play(k: Critter, gain: Float = 1f, delayMs: Long = 0, variant: Int = 0, cut: Boolean = false) {
    if (!foreground) return
    if (delayMs > 0) { main.postDelayed({ play(k, gain, 0, variant, cut) }, delayMs); return }
    val vol = (Audio.volume * gain).coerceIn(0f, 1f); if (vol <= 0f) return
    val now = clock(); if (!cut && now - lastPlay < 350) return; lastPlay = now
    val p = pool; val id = (if (variant % 2 == 1) ids2[k] else null) ?: ids[k]
    BgMusic.duck()
    if (cut && lastStream != 0) p?.stop(lastStream)
    if (p != null && id != null && ready.contains(id)) lastStream = p.play(id, vol, vol, 1, 0, 1f)
    else Audio.play(Sfx.voice(k), 0.7f * gain)
  }

  /** Plays the named clip ([PROMPTS], [YAY]) now, stopping the clip before it so voices never overlap. False when it isn't in this
   *  build or not loaded yet (the caller then says it another way); true when muted, so nothing tries to say it again. */
  fun playNamed(name: String, gain: Float = 1f): Boolean {
    if (!foreground) return true
    val p = pool ?: return false; val id = named[name] ?: return false
    if (!ready.contains(id)) return false
    val vol = (Audio.volume * gain).coerceIn(0f, 1f); if (vol <= 0f) return true
    BgMusic.duck(); if (lastStream != 0) p.stop(lastStream)
    lastStream = p.play(id, vol, vol, 1, 0, 1f)
    return true
  }
}
