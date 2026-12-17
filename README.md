# Tap Zoo

A calm, ad-free tap game for toddlers (ages ~1–3), built with Kotlin and Jetpack Compose (`com.peyton.toddlergame`).
Children play offline with no ads or external links. Parents can check GitHub for updates behind the parent lock.

## New in 14.5

- **Train** lives on the Stage and has its own menu tile. Tap a wagon to swap singers or the engine to play a chord and speed up. The train slows down on its own.
- **Aquarium** has a castle button. Tap it, choose a castle, starfish or coral, then tap the tank to add one. Drag a decoration to move it or tap it again to remove it. The check mark returns to feeding the fish. The last 12 decorations stay on the device.
- **Bedtime** lets you tuck in the cat, dog and duck one by one. They also settle on their own as the lights dim.
- **Feed** has new illustrations and a gentler arc into the monster’s mouth. Waiting treats move with the screen when you unfold the phone.

## New in 14.4

- **Drums** remembers up to six notes from the drums and xylophone. Tap the purple play button after two notes to hear them back. Play a new note to interrupt. The game uses note numbers and timing, never the microphone.
- **Bubbles** hides a musical rainbow inside the giant bubbles. Tap the three stars in any order. Another rainbow will come along if this one fades.
- Completing a replay or finding all three stars for the first time can earn a discovery star. The existing daily limit still applies.
- **Paint** responds again after a finger rests on the screen long enough for its trail to disappear.
- Partial progress toward a star saves when the app pauses. Returning to the game requires a new touch before more play time counts.

## Build
```bash
git clone --recurse-submodules https://github.com/PeytonRingling/tap-zoo.git
cd tap-zoo
./gradlew test assembleDebug   # APK -> app/build/outputs/apk/debug/app-debug.apk
```
Needs JDK 17+ and the Android SDK (platform 34).

The recorded animal voices are in a **private** submodule (`sounds/`) because their licence doesn't allow redistributing
them as standalone files. If you can't fetch it, everything still builds and runs; the animals use synthesized voices instead.
Balloons and Bubbles music is by Kevin MacLeod (CC BY 4.0) and the balloon pop is CC0. The other music and effects are original and synthesized. See SOUND_CREDITS.md.

See AGENTS.md and RELEASING.md for signing and release details.
