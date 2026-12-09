package com.peyton.toddlergame

/** Records what a game model asked to play, instead of making noise. */
class FakeSink : SoundSink {
  data class Play(val data: FloatArray, val gain: Float)
  val plays = ArrayList<Play>(); val animals = ArrayList<Pair<Critter, Long>>(); val haptics = ArrayList<Boolean>()
  override fun play(data: FloatArray, gain: Float) { plays += Play(data, gain) }
  override fun animal(k: Critter, gain: Float, delayMs: Long) { animals += k to delayMs }
  val taps = ArrayList<Pair<Critter, Int>>()
  override fun animalTap(k: Critter, variant: Int) { taps += k to variant }
  override fun haptic(strong: Boolean) { haptics += strong }
  /** Named clips this build "has" (empty = none, like a public clone without the sounds). */
  val clipsAvailable = HashSet<String>(); val clips = ArrayList<Pair<String, Float>>()
  override fun clip(name: String, gain: Float): Boolean { if (name !in clipsAvailable) return false; clips += name to gain; return true }
  fun clear() { clips.clear(); plays.clear(); animals.clear(); haptics.clear(); taps.clear() }
}
