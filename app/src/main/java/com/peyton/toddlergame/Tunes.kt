package com.peyton.toddlergame

/** Songs for the end of a round (v14.8, TunesTest): each finished round of Color sorting or Shadow match plays the next line of a tune she
 *  knows, so a few rounds make a whole song; then the next song. All are traditional (public domain), on the piano's eight keys. */
internal object Tunes {
  /** Lines of (key of [Sfx.piano], beats). */
  val SONGS: List<List<List<Pair<Int, Int>>>> = listOf(
    // Twinkle, Twinkle, Little Star
    listOf(line("0 0 4 4 5 5 4-"), line("3 3 2 2 1 1 0-"), line("4 4 3 3 2 2 1-"), line("4 4 3 3 2 2 1-"), line("0 0 4 4 5 5 4-"), line("3 3 2 2 1 1 0-")),
    // Mary Had a Little Lamb
    listOf(line("2 1 0 1 2 2 2-"), line("1 1 1- 2 4 4-"), line("2 1 0 1 2 2 2"), line("2 1 1 2 1 0-")),
    // Row, Row, Row Your Boat
    listOf(line("0- 0- 0 1 2-"), line("2 1 2 3 4-"), line("7 7 4 4 2 2 0-"), line("4 3 2 1 0-")))
  private fun line(s: String) = s.split(' ').map { it.trimEnd('-').toInt() to if (it.endsWith('-')) 2 else 1 }
  /** Every line is over within this long, so it ends before the next round begins. */
  const val SECS = 1.75f; const val WAIT = 0.35f
}

/** Plays [Tunes] a line at a time. [next] starts the following line, [step] sounds the notes that are due. */
internal class TuneBits(private val sink: SoundSink) {
  var song = 0; private set; var line = 0; private set
  private var notes: List<Pair<Int, Int>> = emptyList(); private var i = 0; private var due = 0f; private var beat = 0f
  fun next() {
    notes = Tunes.SONGS[song][line]; i = 0; due = Tunes.WAIT
    beat = ((Tunes.SECS - Tunes.WAIT) / notes.sumOf { it.second }.coerceAtLeast(6))
    line++; if (line >= Tunes.SONGS[song].size) { line = 0; song = (song + 1) % Tunes.SONGS.size }
  }
  /** Returns true when a note sounded (for a little music note on screen). */
  fun step(dt: Float): Boolean {
    if (i >= notes.size) return false
    due -= dt; if (due > 0f) return false
    val (k, b) = notes[i++]; due += b * beat; sink.play(Sfx.piano[k], 0.45f); return true
  }
}
