# Tap Zoo

A calm, ad-free tap game for toddlers (ages ~1–3), built with Kotlin and Jetpack Compose (`com.peyton.toddlergame`).
Children play offline with no ads or external links. Parents can check GitHub for updates behind the parent lock.

## Coming next (not released yet)

Three new games:

- **Who's hiding?** (at home on the map) An animal calls from behind a bush. Tap the bush it called from. Any other bush lets out a butterfly, then the animal calls again and peeks out a bit further.
- **Shadow match** (art corner) Drag each animal onto its shadow. It starts with two animals and grows to four, or three on a tall screen. Tap an animal to hear its name and see where it goes.
- **Color sorting** (fair) Drop the balls into the matching buckets. The wrong bucket laughs and hands the ball back. Every color also has its own shape.

And around them:

- **Peekaboo** hides a family photo now and then, with the voice you recorded, if you've added any.
- **Playtime** ends gently: the last minute dims, the music softens and an owl waves goodbye.
- **Seasons** on the world map follow the phone's date: snow, blossoms, sunflowers or leaves. Turn them off in Parent settings.
- **Playtime this week** in Parent settings shows the minutes in each game. It stays on the phone, and you can clear it.

Fixes:

- **Folding and unfolding** mid-game works in Blocks, Ball pit, Aquarium, Balloons and Splash pond: everything moves to the new screen at the right size. A tall tower no longer gets stuck when the phone opens.
- **Family photos** taken in portrait stay upright. Remove and re-add any that are already sideways. Menu music pauses while you record a voice.
- **Sound** comes back by itself if Android drops the audio output.
- **Battery**: the screen may sleep when playtime is over, or after five minutes without a touch.
- **Drums** are much bigger on the folded screen, and the dog no longer sits under the home button.
- **Sticker scenes** are saved. The elephant in Wash uses its real recording. A miss between two PIN keys no longer closes the pad.

## New in 14.6

On the farm, choose the **lion with a flower** to open Zoo. In tile mode the same lion opens it directly. Tap the four pictures along the bottom to switch activities.

- **Build a Zoo** starts with two friends. Every two stars unlock another friend up to six. Stars earned in other games count, including earlier versions, and never get spent. Tap the middle to switch friends and the plants on either side to redecorate. Each friend remembers its own garden.
- **Dinosaur Dig** lets children brush or tap the dirt away and tap the pieces to build a dinosaur.
- **Animal Hospital** shows what each friend needs. Match the picture to a bandage, a cup or a pillow. A second try helps the animal even if the child needs a hint.
- **Storybooks** includes two short stories. Tap the animal to hear its call or the object to turn the page. Tap the book again to switch stories. Narration uses an installed offline English Android voice and the game volume. Without one the pictures, text and sounds still work.

Adaptive Play adjusts the guidance and number of choices in the dig and hospital. The parent menu can hide the Zoo tile. Launch now loads animal clips and saved photos off the UI thread. Train passengers sing along, and flying treats leave a short sparkle trail outside Calm mode.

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
