# AGENTS.md: Tap Zoo (com.peyton.toddlergame)

Kotlin + Jetpack Compose toddler game (ages ~1–3). Targets a Pixel Fold (inner and outer screens). Current
release: **v15.1** (versionCode 28); the source is at **v16.0** (29, defaults in `app/build.gradle.kts`). Classic Balloons mode: BALLOONS_CLASSIC_NOTES.md; audio credits: SOUND_CREDITS.md.

## Checkout: the sounds submodule
Animal voice clips (ElevenLabs, `animal_*.ogg`) live in the **private** repo `PeytonRingling/tap-zoo-sounds`, mounted as a git
submodule at `sounds/` (`sounds/res/raw/`), which Gradle adds as an extra res dir. Clone with
`git clone --recurse-submodules https://github.com/PeytonRingling/tap-zoo.git` (or run `git submodule update --init` after a plain clone).
Without it (public clones, no access) the app still builds and plays the synthesized animal voices. Shipped APKs must be built
WITH the submodule: check `unzip -l app/build/outputs/apk/release/app-release.apk | grep -c animal_` prints 23, all private (6 ElevenLabs incl.
the unused animal_pig + 17 made from free recordings + ElevenLabs names by tools/prepare_animals.py; lion, frog and donkey changed in v13.9, credited in SOUND_CREDITS.md and in-app `CREDITS`).
v13.9 adds 19 private `where_*.ogg` (18 "Where's the ...?" prompts + `where_yay`, ElevenLabs Jessica, same settings as the names;
`grep -c where_` prints 19), played through `SoundSink.clip`; a build without them says the animal's clip instead.
v14 adds 7 private `baby_*.ogg` (puppy, kitten, calf, lamb, piglet, chick, foal: CC0/CC BY calls + ElevenLabs Jessica names, built by
`tools/prepare_animals.py` `BABIES`; `grep -c baby_` prints 7), played through `SoundSink.clip`; without them a baby squeaks.
Never copy the `.ogg` files into this repo or make tap-zoo-sounds public (ElevenLabs terms: no standalone distribution).
Load sounds by name (`getIdentifier`), never `R.raw.animal_*`, so the build works without them.

## Build / test
```bash
./gradlew test             # GameTest, MixerTest, AudioOutputTest, GameModelsTest, MusicDirectorTest, BgMusicTest, SamplesTest, BalloonsTest (logic) + ScreensTest (Robolectric renders -> screens/, git-ignored)
./gradlew assembleRelease  # the shipped APK (since v15) -> app/build/outputs/apk/release/app-release.apk
```
`./gradlew lintDebug` succeeds even with lint errors (`abortOnError = false`); CI fails on them, so look for severity Error or Fatal in `app/build/reports/lint-results-debug.xml`.
Needs JDK 17+ and an Android SDK with platform 35 (`local.properties` `sdk.dir=…` or `ANDROID_HOME`).

## Hard rules
* **Game models make sound only through `SoundSink`** (`GameSound` in the app, `FakeSink` in tests) and take an injectable
  `Random`, so their behaviour is unit-tested in GameModelsTest. Don't call `Audio.play`/`AnimalSounds.play`/`Fx.tap` from model code.
* Background music: which track plays where is the `MusicDirector` table (pure, MusicDirectorTest); tracks load by name and a
  missing one is silence. Music volume (`mvol`) and per-slot switches (`musslots`) are separate from the SFX volume (`vol`).
  `musknown` records which slots existed when `musslots` was saved; a slot added later starts ON (`MusicDirector.migrate`), so a
  new mode's music is never off by accident after an update. When adding a slot, keep `V10_SLOTS` as is.
* Downloaded audio in `app/src/main/res/raw` (Kevin MacLeod music, CC BY 4.0; CC0 balloon pop) is rebuilt by tools/prepare_audio.py and
  must stay credited in SOUND_CREDITS.md **and** in the app (`CREDITS` in Menu.kt, Parent settings › Credits). Recorded one-shots
  (`Samples`) are 16-bit WAV loaded by name with a synthesized fallback.
* Balloons is tuned for an 18-month-old: plain round balloons only, 5-7 on screen (hard cap 10), a surprise animal balloon about 1 in 15 (v13.9, BalloonsSurpriseTest: it looks like the
  others; popping it reveals one of the 18 animals from a shuffled bag, which plays its Animals clip, springs out for `REVEAL_SECS`, then parachutes),
  a soft combo note, an idle wiggle at 5 s that never pops anything, quiet after 90 s. `BalloonModel`
  constants are pinned in BalloonsTest; v13.6 (BalloonsPolishTest): a tap within `TAP_REACH` radii or on the string under the knot pops
  (drags don't pop by the string), the pop pitch step never repeats twice in a row, and a pop's puff nudges close neighbours sideways/up
  (never down, never pops, risers left alone); the classic "only what you make" behaviour (`Prefs.balloonStream` off) stays pinned in GameModelsTest.
* Modes: `Mode` in Common.kt; `Mode.TILES` are the menu tiles. Bedtime is a tile again since v13.9 and can also be started from
  Parent settings › Start bedtime; `BedtimeModel` (Bedtime.kt, BedtimeTest) owns the wind-down: drifting stars, one gradual dim of
  picture, phone brightness and lullaby (never brightening back), capped/throttled twinkles that get quieter, asleep = taps ignored. Saved tile sets go through `enabledFrom`, which drops names from older versions (Garden, Music pads, Night sky were
  removed in round 2; Stickers in v13) and never returns an empty menu (ModeListTest). `modeknown` records which tiles existed
  when the set was saved (missing = v12 tiles), so a tile added later (Splash pond) starts on.
* Where's the cow? (`WhereModel` in Where.kt, WhereTest): asks for one of 3 (later 4) big animals; right = soft chime + "Yay, you
  found it!" + its clip, then a new round; wrong = that animal's clip and a soft re-ask after it; a quiet stretch brings at most 3
  soft re-asks with a glow. No score, no fail state. Targets come from a shuffle bag (all 18 before repeats, never twice in a row).
  The animal parade is off here and in Bedtime. Menu layout must fit every tile of a page (v15: `MenuModel.ONE_PAGE` = 18, more tiles are dealt over pages with a turn-the-page tile) ≥ 90 dp on every screen (MenuLayoutTest).
* Family (Family.kt, FamilyTest): family photos (system photo picker, no storage permission; at most `Photos.MAX` = 20) each get
  one voice recorded by a parent in Parent settings (`RECORD_AUDIO`, asked only on Record; `Mic.state` covers never asked / ask
  again / denied for good → app settings). Photos and voices live only in filesDir (`photos/`, `voices/<photo>.m4a`, `FamilyStore`);
  nothing is uploaded. Deleting a photo deletes its voice; orphans and crash leftovers are cleaned on load; an undecodable photo is
  a placeholder face. On the board a tap always answers: the voice, or a soft chime + bounce. Never ship placeholder family photos;
  screenshot tests draw cartoon stand-ins in the test only.
* Touch: every screen goes through `Modifier.multiTouch` → `FingerTracker` (FingerTrackerTest), which guarantees one `onUp` per
  `onDown`, even if a release is lost or the gesture is cancelled. Don't hand-roll pointer loops in modes.
* Animal parade (`Parade`/`ParadeGate` in Extras.kt, ParadeTest): every 45th real finger-down, at most once per 120 s. It's counted
  in `multiTouch`, never from `Fx.tap`/haptics (those fire on every rub step and auto-launch and made it run nonstop in Wash).
* Pig voice: the public `animal_piggy` clip (real pig grunt + spoken "Piggy!"), in Animals and Wash alike; `Sfx.oinkOink` is only the
  fallback before it loads (PigSoundTest, AnimalNamesTest). The generated private `animal_pig` clip squeals at ~500 Hz: still packaged, unused. Synth animal voices target `Sfx.ANIMAL_RMS` to match the clips.
* Aquarium (`AquaModel`, AquariumTest): motion is velocity-based. Taps, food, wandering and walls only change the velocity a fish
  *wants* (`desired`); the real velocity eases toward it (`STEER`), and `face` eases through the turn (`TURN`). Never set a fish's
  x/y or direction directly: that was the old bumpiness. Tap a fish: own-pitch blub (`Sfx.blubs`), darts away, blows bubbles.
  Tap the water: food sinks, nearest 2 fish swim to it; every 5th sprinkle is a golden treat (chime + happy wiggle). Bubbles pop.
* Animals soundboard: all 18 `Critter`s on one page, in a tidy 6×3 (landscape) or 3×6 (portrait) grid (`Layout.grid(tidy = true)`), with no habitat pages or swiping. Dog, cat, cow, frog, lion, chick, duck are private
  ElevenLabs clips (never touch dog/cat: Peyton likes them). Horse, sheep, rooster, owl, donkey, pig, elephant, goat, hen, turkey, monkey are
  CC0/PD/CC BY recordings + an ElevenLabs "Jessica" name (sounds/names), built by tools/prepare_animals.py (SOUND_CREDITS.md). Every clip is animal + 0.15 s + name,
  and a tap makes the animal bounce, glow (ring in its own colour, wraps) and "talk" for `AnimalSounds.CLIP_SECS`. Critter.entries also feeds
  Peekaboo, Balloons and the parade, so a new critter needs art in `drawCritter`, a clip name, `CLIP_SECS` and an `Sfx.animal` fallback.
  v13.6: `AnimalsModel` plays through `SoundSink.animalTap` (variant + cut): a tap stops the clip before it instead of being dropped by the
  350 ms guard (other modes keep the guard). A tap in the gap between tiles goes to the nearest tile (`tileAt`). Sound-wave arcs while talking.
  Monkey (both calls) and goat_2 are CC0 freesound recordings (v13.6); check any new clip with an audio classifier + spectrogram, not by name.
  v13.7: the three habitat pages and their arrows, dots and swipe-to-turn are gone; `ANIMALS_BOARD` is the one-page order (favourites first).
* Play world (v14, `World.kt`, WorldTest/WorldUiTest): the default home screen. `Area` maps every tile to exactly one place (farm,
  pond, fair, stage, art, home); places with no enabled games disappear; tapping a place zooms in and shows its games as big cards
  (a place with one game opens it directly); a round back button (top left, no words) zooms out. App remembers the place, so leaving a
  game lands back inside it. Parent settings › Home screen switches between "World map" (`Prefs.homeMap`, default) and the classic
  "Tile menu". `App("MENU")` / `App("WORLD")` force one (screenshots). Targets ≥ 90 dp on every screen; no text, no fail states.
* Stars and stickers (v14, `Stars.kt`, `Book.kt`, StarsTest/BookTest): `StarBank` earns a star per 40 s of *active* play (a touch in the
  last 10 s, seen by a non-consuming `PointerEventPass.Initial` input around the screens in App), max 20 a day, never in Bedtime, the
  book or on the home screen; stars never decrease. `Sticker` (24: every critter + 6 objects) unlocks from the total (`need`), nothing
  is spent. `Mode.BOOK` (not a tile) is the book: pages of 6, round arrows, unlocked stickers sing and dance, locked ones are soft
  silhouettes that wiggle, new ones glow (`Prefs.stickersSeen`). Opened from the world's book place or the tile menu's book button.
  `StarToast` shows a new star flying into a jar (decorative, no touches). Saved in Prefs `stars/starsecs/starday/startoday`.
* House look (v14, Theme.kt `modeBackdrop`/`edgeGlow`, `Transition.kt`, TransitionTest): every screen paints its backdrop with
  `modeBackdrop(top, bottom, t, night, calm)` in its own colours (Balloons, Bubbles, Pond, Paint and Bedtime are `calm`: nothing extra
  moving behind the play) or keeps its meshBg and adds `edgeGlow`. Every trip between screens goes through `go()` in App: an `Iris`
  grows from her last touch in the next screen's `MODE_BG` colour, the screen swaps at 0.26 s, and it opens by 0.62 s; taps are
  swallowed while it runs. A new mode needs a `MODE_BG` entry (TransitionTest checks).
* Radial gradients (v14.2, GradientGuardTest): always `softRadial(colors, center, radius)` (Theme.kt), never `Brush.radialGradient`. Android throws
  for a radius <= 0 and glows start at 0 (the star toast's first frame crashed v14.1); the test fails on a raw call.
* Baby animals (v14, `Baby` in Animals.kt, BabyAnimalsTest): puppy, kitten, calf, piglet, foal, lamb and (by the hen) a chick sit in
  the bottom-right corner of their parent's tile (`AnimalsModel.babySpot`), drawn with `drawCritter(baby = true)` (bigger eyes). A tap
  inside 1.6× the baby's radius goes to the baby (`babyAt`, checked before the parent). All 18 parents stay on one page, unchanged.
* Menu order (`Favorites.kt`, FavoritesTest): per-mode play counts kept on the device (`Prefs.playCounts`); most played first, ties and
  never-played in the default `Mode.TILES` order (Balloons, Animals, Bubbles, Paint first on a fresh install). `MenuOrder` snapshots the order
  when the menu is entered, so tiles never move under a finger. Parent settings: "Favorites first" (default on) and "Reset favorites".
  Bad stored data only ever means the default order. Cars & trains was removed in v13.4 (`modeknown` handles old saved settings).
* Fireworks (`FireworksModel`, FireworksTest): any touch launches a rocket under the finger that bursts where it is; holding fires
  every 0.3 s, at most `HOLD_MAX` (8) times per touch, so a stuck finger can't fire forever. Caps: 6 rockets (the oldest bursts early), 900 sparks (the oldest drop), whoosh/boom throttled. No music.
  Each shape has its own sound (ring = `bigBoom`, heart = `twinkle`, star = loud crackle); quick taps on one spot build up to 3
  extra spark layers; every 6th rocket is a smiley or cat face; 12 silent fireflies drift and glow brighter between taps.
* Feed the monster (`FeedModel`, FeedTest): tap a food, or anywhere (feeds the nearest), and it flies into the mouth; drag and let
  go anywhere hops it in. Burp every 5th bite. Foods always respawn. No music.
  Foods: apple, banana, lemon (pucker), carrot (crunch), cupcake (wiggle). Food within 1.6 monster radii: mouth extra wide + lean.
  Each bite turns the tummy the food's colour and shifts the body hue 20% (`hueToward`, never grey); bite 10 = round belly + 3 s dance.
* Wash the animal (`WashModel`, WashTest): rub or tap the mud (3 rubs a splat, twice as hard after 10 s); every touch foams and
  squeaks. At 20% mud left: RINSE (shower) → SHAKE (splash) → DRY (blow-dryer, rubbing speeds it, finishes alone in 1.6 s) →
  FLUFFY (voice + sparkles) → next friend. Animals: `WashAnimal` (pig, dog, elephant, sheep + 4 critters; each plays its Animals clip; elephant/sheep are
  drawn in Wash.kt). Belly rub giggles (0.8 s gap); up to 6 soap bubbles float up and pop on tap. Music: the `WASH` slot.
* Splash pond (`PondModel`, PondTest): every water tap = ripple + droplets + a plop (`Sfx.plops`, 0.05 s sound gap); every 2nd
  splash pops up a friend (duck on the water, then a frog on the nearest free lily pad, max 4, 9 s each); tapping a friend
  quacks/ribbits (0.35 s gap); tapping a pad bobs it and seats a frog. Drags leave wake ripples every 6% of the short side
  (`Sfx.swish`, 0.18 s gap). Every 5th splash a fish jumps; every 12th (or after 9 s idle) a surprise: big frog leap / duck
  family. Caps: 48 ripples, 2 fish, 300 particles. Music: the `POND` slot (Monkeys Spinning Monkeys, quiet), on after update.
* Ball pit tilt (BallPitTest): in-plane tilt under `DEAD_ZONE` (~10°) is "flat": no pull; above it the pull ramps smoothly to full.
  Flat adds `FLAT_FRICTION` and stops balls under `REST_SPEED`, so a phone on a table keeps the pile still. Held up, tilt rolls as before.
* Block tower (`BlocksModel`, BlocksTest, v13.7): a tap on empty space drops a block on the middle tower (lands < 0.6 s, xylophone
  note climbs); taps during a fall queue (max 2). Full tower (`height()`, max 8, fewer on short screens) or a tap or sideways swipe
  on a 2+ tower tumbles it (giggle + the top friend's call). Blocks stay on the floor to drag, fling and restack; at `MAX_BLOCKS`
  (12) the oldest loose block fades. No music slot. No fail state.
* Menu layout (`MenuModel.rects`/`pages`/`onPage`, MenuLayoutTest): every number of tiles up to `ONE_PAGE` must fit phone, phone landscape and both Fold screens, ≥ 90 dp each and
  clear of the parent gear corner.
* Audio: one output thread at a time (generation counter in `Audio`); the `Mixer` fades a stolen voice over 5 ms instead of cutting it.
  A lost output (`checkWrite`: AudioTrack reports it as a negative code) is reopened up to `REOPEN_TRIES` times (AudioOutputTest).
* Fold/unfold doesn't recreate the activity. A model that keeps absolute positions must call `FoldWatch.check` in `step` and move
  its things to the new screen (Blocks, Ball pit, Aquarium, Balloons, Pond; FoldResizeTest). Add new modes to that test.
* Nothing tappable under the home button: grids that can reach the corner go through `Layout.clearOfHome` (Animals, Family).
* The screen stays on while she plays; after `Awake.IDLE_MINUTES` without a touch, or when playtime is over, the phone may sleep.
  Bedtime handles its own. `BgMusic.hold` silences the music while a family voice is recorded.
* Who's hiding? (`HideModel` in Hide.kt, HideTest): 3 bushes (4 after `EASY_ROUNDS`), one animal from a shuffle bag. It calls, its bush rustles, and each call
  lets it peek out further. A different bush = a butterfly and another call, never a "wrong" sound. At most `MAX_IDLE_CALLS` calls without a touch. No parade,
  no slow motion here (the sound is the question).
* Shadow match (`ShadowModel` in ShadowMatch.kt, ShadowTest): 2, 3, then 4 animals (3 at most on a tall screen). `GROUPS` keeps look-alike outlines out of the
  same round; a new critter must be added to it (tested). A miss floats home and its shadow glows.
* Color sorting (`SortModel` in SortBalls.kt, SortTest): 2 then 3 buckets, `EACH` balls per color; every color has its own shape for color-blind players. A tap
  hops a ball into its own bucket.
* Family faces in Peekaboo (PeekFamilyTest): `PeekModel(faces, faceVoice, hush)`; one face at a time, after `FACE_EVERY` animals. With no photos it behaves
  exactly as before (tested), so face picks use their own `Random`.
* End of playtime (Goodbye.kt, GoodbyeTest): the last 60 s dim and quiet the music, an owl waves for the last 12 s. The overlay never takes touches.
* Seasons (Season.kt, SeasonTest): month + time-zone id decide the season on the device, no lookups. Nothing falls in Calm mode. `PlayOptions.seasons` switches it.
* Play log (PlayLog.kt, PlayLogTest): seconds per game per day in Prefs `playlog`, 7 days, only while touched in the last minute; not Bedtime or the menu. It must
  never leave the phone.
* My words (`WordsModel` in Words.kt, WordsTest, v14.8): photos of things with a recorded word, on the `FamilyBoard`. `WordPhotos` (max 12, filesDir/words) and `Photos` are both a
  `PhotoShelf`. The owl button starts "Where's your ...?" rounds, only with 2+ recorded words; another picture just says its own word; at most `MAX_IDLE` idle re-asks.
* Voice messages (Messages.kt, MessagesTest): `Message.GOODNIGHT` (once, `BedtimeModel.GOODNIGHT` s before the end, quiet), `GOODBYE` (after the owl's twinkle), `WHERE` (before each word). Files in
  filesDir/messages. One `Recording` is shared by every recorder in Parent settings, so only one can run. `Memories` backs up family, words and messages; a restore never replaces a message that is already on the phone.
* Play together (`TogetherModel`, TogetherTest): the longer screen side is the way across, so it works folded too. `ROLLS` rolls, then a balloon that needs `PUMPS` from both sides.
* Counting ducks (`CountModel`, CountTest): one duck per tap, at least `GAP` s apart so every number is heard; 3, then 4, then 5. Numbers are the parent's recording, else `rememberSpeaker()` (offline voice only, silent without one).
* Dress-up (`DressModel`, DressTest): one `Cloth` per `Wear` place, dropped anywhere on the friend it goes where it belongs; all four places filled = the big dance, then a new friend.
* Flashlight (`BarnModel`, BarnTest): dusk at `DARK`, never black; holding the light on a sleeper wakes it, a flick past doesn't. No parade here.
* Color mixing (`MixModel` in Mixing.kt, MixTest): inside Paint behind its round button. Blobs are bitmasks (1 red, 2 yellow, 4 blue); resting blobs never mix by themselves.
* Songs (`Tunes`, `TuneBits`, TunesTest): public-domain tunes only, on `Sfx.piano`; a line must be over before the next round starts.
* Seasons in games (`pondSeason`, `blocksSeason`, `feedSeason` in Season.kt): drawing only, behind the play, never a target. Models don't know about them.
* Daily limit (`DayUse`, DayUseTest/DailyLimitTest): `PlayOptions.daily`; used seconds in Prefs `dayuse` as `day:secs`. A new day resets it, also on resume; going back to play from settings after the end gives another full turn.
* Android 15 (v14.9): compile and target SDK 35, AGP 8.9.3 (8.7 crashes in lint with lifecycle 2.9), Gradle 8.11.1, build tools 35.0.0 (signed.yml, release.sh and RELEASING.md name them too). Edge-to-edge is enforced there: the app already draws under the bars and the cutout.
  Never call `removeFirst()`, `removeLast()`, `getFirst()`, `getLast()` or `reversed()` on a Java list type: with SDK 35 they compile to Java 21 methods that crash before Android 15 (use `removeAt`, `first()`, `asReversed()`). The updater's
  PendingIntent needs `Updater.mayOpen()`, or Android 15 may block the install prompt.
* Libraries: the newest that build against platform 35 (Compose 1.9.5). Compose 1.10, activity 1.11 and core 1.17 need compileSdk 36. Kotlin 2's strong skipping stays off (app/build.gradle.kts): models change in place, and skipped canvases would not redraw.
* A few games at a time (`Rotation`, RotationTest, v14.9): `PlayOptions.shown(enabled, day)` is what the home screens get; everything else (settings, shortcuts, Favorites) still works on
  `enabled`. 8 games, a window of 3 moves on every Monday, pins and Bedtime always stay. On by default (`few`). Tests that expect every tile set `PlayOptions.few = false`.
* Evening mode (`Evening`, EveningTest): `PlayOptions.dusk` is only ever set by `Evening.check`/`load`, on the home screen, never mid-game. `calm` = the parent's `calmChosen` or dusk; save only `calmChosen`.
* Shortcuts (Shortcuts.kt): dynamic, at most 4, Bedtime + pins. An intent only names a game that is on; it never opens settings and waits while they or the parent code are open.
* Problem report (Problems.kt, V149AppTest): one file, filesDir/problem.txt, shown in Parent settings, never sent. The handler always passes the crash on to Android.
* Where's my nose? (`NoseModel` in Nose.kt, NoseTest): the spots of every friend are drawn and tested together (`spots`); another part says its own name, never a "wrong" sound.
* Family storybook: `StoryPhotos` (max 4) comes after the two built-in stories in `ZooModel` (`own`, `inOwn`, `leaf`) but opens first. The order is the files' times (`PhotoShelf.earlier`).
* Two languages: the second word is the same photo's voice in `FamilyStore.second`; `WordVoices` takes the turns. `Message.WHERE2` asks before second words.
* Lullaby (`Lullaby` in Messages.kt, LullabyTest): plays in Bedtime instead of the music, at the music volume, with `musicFade()`. Music volume 0 = silent.
* Paintings (Paintings.kt, PaintingsTest): `PaintModel.ink` keeps the un-faded strokes (90 s, 3000 points); `Paintings` holds 12, the oldest makes room. The line in the art corner (`WorldModel.wall`) lies beside the back button.
* Snow globe (`GlobeModel`, GlobeTest): inside the sticker book, not a tile; everything is in globe sizes. No flashing, chimes at least `CHIME_GAP` apart.
* Backup (`Memories` + `Progress`, ProgressTest): every key the app saves must be in `Progress.KEYS` or in the test's list of what stays out, with a reason. Never the parent code, play log, play counts or names of files.
  Restoring never lowers stars or finds, never replaces a message or story already on the phone. After "Everything", `Prefs.reload()` bumps `Prefs.loaded`, which is what screens with remembered settings watch.
* Tests that change what screens watch (photo lists, `PlayOptions`, `Updater.ui`) without a Compose rule must call `settle()` in their `@After`, or the next UI test in the same JVM hangs for a minute. With
  `mainClock.autoAdvance = false`, call `rule.waitForIdle()` after a click before advancing the clock: Compose 1.9 delivers the change on the next main-thread turn.
* The sticker scene (Book › Play scene) is saved as text in Prefs `scene` (`Scene` in Discoveries.kt).
* Release build (v15): R8, `-dontobfuscate`, not debuggable, same signing key. Nothing may depend on reflection by name without a keep rule. Resources are looked up by name, so never turn on
  `isShrinkResources`, and keep `android.enableResourceOptimizations=false` (release.sh counts the sounds by path). CI runs `minifyReleaseWithR8`; assembling needs the real keystore.
* `app/src/main/baseline-prof.txt` (v15.1) has the whole app compiled ahead of time at install. It names our package: keep `-dontobfuscate` or the rules stop matching.
* Parent settings (Settings.kt, SettingsPagesTest): five `SettingsPage`s; a new setting goes into a `Card` on the page it belongs to, as a `SwitchRow` or `Chips`. Tests set `SettingsPage.now` first. A page can't be left while recording.
* World places (v15): `Area.WOODS` holds the finding and listening games; `Area.PARTY` exists only while `WorldModel.party`. `Mode.CAKE` and `Mode.BOOK` are not tiles.
* Two children (`Kids`, KidsTest): `Prefs.sp` is what the child who is playing sees; the second child's own keys (`ChildPrefs.OWN`) are saved as `kid2.<key>`. A new per-child key must be added to `OWN`.
  `Prefs.base` is only for `kids`, `kid` and `kidface*`. Always change child through `Kids.choose`. With one child nothing is different.
* Birthdays (`Birthdays`, BirthdayTest): month, day, candles and a name; never a year. `todays` can be more than one (twins). Checked on the home screen only, so nothing changes in the middle of a game.
* Half-folded (Tabletop.kt, TabletopTest): the game is the same composable with top padding, never recreated. Models must follow `resize` as for a fold. The upper half is silent by itself and still in games where the sound is the question (`Tabletop.still`), and doesn't talk over a voice (`Tabletop.hush`): add a new game with a voice there.
* Pretend phone (`PhoneModel`, PhoneTest): only family photos with a voice can be called. At most `MAX_CALLS` incoming calls without a touch.
* Photo puzzle (`PuzzleModel`, PuzzleTest): the knobs are drawing only; snapping and touch use the plain `cells`. Tall and wide pieces: a round always starts out of order.
* Teeth and hands (`CareModel`, CareTest): `TEETH` = 120 s and 20 s of rubbing are the point: touches never shorten them. `SongLoop` never leaves a hole.
* Copycat parrot (`ParrotModel`, `Echo`, `Ear`, ParrotTest): the microphone needs the parent's switch (`PlayOptions.parrot`, off by default, not in the backup) and runs only while the screen is resumed. Samples stay in memory;
  ParrotTest fails if Parrot.kt mentions files, preferences, logs or the network. While anything sounds its ears are shut. Each listening (`Ear.Turn`) has its own flag, so one that is still closing can't stop the next (EarTest).
* Tea party (`TeaModel`, TeaTest): any order works; the nearest thing answers a touch. Birthday cake (`CakeModel`, BirthdayTest): `Sfx.birthday` has the song's own keys (B flat).
* Own voice (Messages.kt): `Message.group` COUNT and NOSE; games try the recording first, then `rememberSpeaker()`.
* Sound boxes (`MemoryModel`, MemoryTest): a friend that doesn't match is never "wrong": the next tap is compared with the one before. At most 3 rattles when left alone.
* Build a face (`FacesModel`, FacesTest): six pieces, two of each `Feature`. On a friend a piece snaps to its spot, on a family photo (every third face) it stays where it lands. `drawCritter(bare = true)` is the head without a face.
* Little garden (`PlantModel`, PlantsTest): a plant grows one step per real day it is watered; never wilts, also after weeks or with the clock set back. Saved as text in Prefs `garden`, per child; damaged text only means an emptier garden.
* Post box (`PostModel`, PostTest) and Family band (`BandModel`, BandTest): everything the band plays waits for its place in the bar; family voices take turns because there is one voice player, and never overlap.
* First words (`WordBookModel`, WordBookTest): the one game that shows a written word. It reads itself through once, then rests.
* Age (`Ages`, AgesTest): `Ages.steps/round/extra/most` decide how many choices a game gives; `ANY` must stay exactly as it was before v16. `Ages.suits` only chooses who takes turns in `Rotation`, never what is enabled. A new game with a number of choices uses `Ages.steps`.
* Easier to see and tap (`Ease`, EaseTest): Stronger colors = outlines in `clayCircle`/`clayRect`/`drawCritter`/`drawBalloon`, plain `modeBackdrop`, and `strongColors` over the screen. Bigger targets = multiply small hit radii by `Ease.reach`. Less motion = `PlayOptions.still`: decoration uses `Ease.drift(t)`.
* Quiet car mode (`PlayOptions.car`): makes `calm` true without touching the parent's own `calmChosen`; home screens show `PlayOptions.RIDE` only. Not in the backup.
* Holidays (`Holiday` in Holidays.kt, HolidayTest): off until a parent picks them; drawing on the map only. Lunar New Year, Diwali and Hanukkah are tables from 2026 to 2040; extend them before they run out.
* **Never run the Android emulator.** It crashes the build box. Verify UI with the Robolectric renders.
* **Signing:** must stay `~/.android/debug.keystore`, cert SHA-256 `65f0d4cb5041d1d60f2fbbb44d0bc73174de9ea1668be0038129630a6a4d113f`.
  On a new machine, restore that keystore before the first build (see RELEASING.md). Never create or commit a key.
* Versions: v1–v8 were all versionCode 1; v9 = versionCode 2 / versionName "9" (gradle defaults). Bump with `-Pvc/-Pvn`, only upward.
* Kid-safe: no ads, no links out, nothing that leaves the app without the parent lock. The only network use is Parent settings ›
  App updates (GitHub Releases), started by a parent tap. Never add automatic checks or any update UI outside that panel.
* Never commit APKs, keystores or `local.properties`.
* The repo is public: never commit personal data (family names/photos, the child's age, location, device serials, Drive links).

## Delivery
* Preferred: GitHub Releases via `tools/release.sh <vc> <vn> [--publish]`: tag `v<vn>`, asset `tap-zoo-v<vn>-vc<vc>.apk` (the app
  parses this name). The phone installs it from Parent settings › App updates. See RELEASING.md.
* Fallback: upload the APK to Peyton's Google Drive. Publishing, uploading or sending anything needs his approval.
* Updater code: `GitHubReleases.kt` (same file as the TV Launcher's), `Updater.kt`, `UpdatesRow` in Menu.kt.
  Tests: `GitHubReleasesTest`, `UpdaterTest`, `ScreensTest.upd*`.
