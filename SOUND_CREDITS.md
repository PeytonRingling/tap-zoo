# Tap Zoo sound credits
## Animal sounds (animal_*.ogg)
These files are NOT in this repo. They live in the private repo PeytonRingling/tap-zoo-sounds, checked out as the `sounds/`
submodule (`sounds/res/raw/`). Builds without it use the synthesized animal voices instead (Sound.kt).
Generated with ElevenLabs (elevenlabs.io) on the owner's account. No API key is stored in this repo. Credit: sounds made with elevenlabs.io.
- Animal noise: ElevenLabs Sound Effects API (/v1/sound-generation). 3 variants per animal; the best was picked by trimmed duration and loudness.
  Since v13.9 this is dog, cat, cow, chick and duck (and the unused animal_pig); lion and frog are real recordings now (below).
- v13.9 "Where's the cow?" prompts (`where_<animal>.ogg`, 18) and the cheer (`where_yay.ogg`, "Yay, you found it!"): ElevenLabs Text to Speech,
  voice "Jessica", eleven_multilingual_v2 (stability 0.35, similarity 0.75, style 0.6), trimmed at -40 dB and loudness-normalized like the names.
- Spoken name ("Cow!", "Doggy!"...): ElevenLabs Text to Speech, premade voice "Jessica", model eleven_multilingual_v2.
The noise and name were joined, trimmed to under 1.6 s, peak-normalized to -1 dBFS, and saved as Ogg Vorbis.
License note: ElevenLabs output from a free plan is non-commercial only and must be credited to "elevenlabs.io" when shared; paid plans allow
commercial use. ElevenLabs' Sound Effects terms also say generated sound effects may be distributed as part of an app/production, not
as standalone audio files or a sound library. That's why they're kept in a private repo and only ship inside the APK; do not reuse them separately.
## Animal clips from real recordings (sounds/res/raw/animal_{horse,sheep,rooster,owl,donkey,piggy,elephant,goat,hen,turkey,monkey,lion,frog}.ogg)
Real recordings under free licences (public domain, CC0, CC BY) plus an ElevenLabs spoken name. Since v13.8 the finished clips contain
ElevenLabs output, so they live in the private `sounds/` submodule like the 7 above, not in this public repo. tools/prepare_animals.py downloads each
source from Wikimedia Commons or freesound.org (CC0 public previews) and makes the clip: the animal sound (one or more cuts, mono 44.1 kHz, 80 Hz high-pass, short fades, loudness-matched
to the private clips at about -19 dBFS RMS, peak at most -1 dBFS) + 0.15 s of silence + the spoken name (below), saved as Ogg Vorbis q4.
All 18 animals say their name after the sound, all in the same ElevenLabs "Jessica" voice.
- animal_horse.ogg (whinny, 2.05 s from 0.66 s; "Horsey!"): S2 Sound from Lemasson A, Remeuf K, Trabalon M, Cuir F, Hausberger M (2015),
  "Mares Prefer the Voices of Highly Fertile Stallions", PLOS ONE 10(2): e0118468. **CC BY 4.0**
  (https://creativecommons.org/licenses/by/4.0/). Edited: trimmed, filtered, loudness-matched.
  https://commons.wikimedia.org/wiki/File:Mares-Prefer-the-Voices-of-Highly-Fertile-Stallions-pone.0118468.s002.oga
- animal_sheep.ogg (baa, 1.12 s from 0.58 s; "Sheep!"): "Sheep bleating" by earthcalling (PDSounds), **public domain**.
  https://commons.wikimedia.org/wiki/File:Sheep_bleating.ogg
- animal_rooster.ogg (cock-a-doodle-doo, 2.25 s from 2.86 s; "Rooster!"): "Medium rooster crowing" by alys (PDSounds), **public domain**.
  https://commons.wikimedia.org/wiki/File:Medium_rooster_crowing.ogg
- animal_owl.ogg (two hoots, 0.95 s from 1.80 s; "Owl!"): "Barred Owl, Yellowstone National Park", US National Park Service (a work of the
  US federal government), **public domain**. https://commons.wikimedia.org/wiki/File:Barred_Owl,_Yellowstone_National_Park.oga
- animal_donkey.ogg (v13.9: hee-haw, two cycles, 2.40 s from 8.00 s; "Donkey!"): "Donkey Braying in mountain (Blumlein)" by Sacha.Julien,
  **CC0 1.0**, credited anyway; from the freesound.org public HQ preview. https://freesound.org/people/Sacha.Julien/sounds/759893/
  (v13.3 used felix.blume's CC0 clip 157763 and v13.4-v13.8 "BremerLoch-Esel.ogg" by Jürgen Howaldt (public domain); the Bremer cut rated as
  music rather than a donkey, so v13.9 picked this one from three CC0 candidates by a listening model and spectrograms.)
- animal_lion.ogg (v13.9: roar, 1.10 s from 11.40 s; "Lion!"): "LION ROAR" by Podcapocalipsis, **CC0 1.0**, credited anyway; from the
  freesound.org public HQ preview. https://freesound.org/people/Podcapocalipsis/sounds/559600/ (replaces the ElevenLabs lion noise, which rated as a cat)
- animal_frog.ogg (v13.9: ribbits, 1.05 s from 22.25 s; "Froggy!"): "Pacific Tree Frogs in Secluded Pond, Petrolia, CA" by CVLTIV8R, **CC0 1.0**,
  credited anyway; from the freesound.org public HQ preview. https://freesound.org/people/CVLTIV8R/sounds/852657/ (replaces the ElevenLabs frog noise, which rated as a pig)
  Lion and frog keep their original ElevenLabs names ("Lion!", "Froggy!"), now in sounds/names/lion.wav and froggy.wav.
- animal_piggy.ogg (grunt, 0.60 s from 0.04 s; "Piggy!"): "Pig grunt" by erdie (originally from freesound.org), **CC BY 3.0**
  (https://creativecommons.org/licenses/by/3.0/). Edited: trimmed, filtered, loudness-matched. https://commons.wikimedia.org/wiki/File:Pig_grunt_-_Erdie.ogg
  The synthesized cartoon oink (Sound.kt) is only the fallback before this clip loads. The generated ElevenLabs `animal_pig.ogg` is not used.
- animal_elephant.ogg (trumpet, 1.80 s from 12.18 s; "Elephant!"): "Elephant sound effect.wav" by Zagzav12, **CC0 1.0**.
  https://commons.wikimedia.org/wiki/File:Elephant_sound_effect.wav
- animal_goat.ogg (two bleats, 0.5 s from 3.0 s and 0.7 s from 4.3 s; "Goat!"): "Herd of goats bleating" by stephan (PDSounds), **public domain**.
  https://commons.wikimedia.org/wiki/File:Herd_of_goats_bleating.ogg
- animal_hen.ogg (cluck-cluck-cackle, 1.27 s from 4.18 s; "Hen!"): "Hen announcing she's lain an egg" by alys (PDSounds), **public domain**.
  https://commons.wikimedia.org/wiki/File:Hen_announcing_shes_lain_an_egg.ogg
- animal_turkey.ogg (gobble, 1.05 s from 0 s; "Turkey!"): "Gobbler" by bod (PDSounds), **public domain**. https://commons.wikimedia.org/wiki/File:Gobbler.ogg
- animal_monkey.ogg (v13.6: hoots, 1.00 s from 10.00 s, crossfaded into screams, 1.30 s from 12.00 s; "Monkey!"): "monkeys3.wav" by Radio_fragola_gorizia
  (chimpanzees, Zoom H4n, Gorizia), **CC0 1.0**, credited anyway. A chimpanzee (an ape) for the monkey tile: hoots into screams are what a child knows as a monkey call.
  Made from the freesound.org public HQ preview. https://freesound.org/people/Radio_fragola_gorizia/sounds/400086/
  (v13.3-v13.5 used "Pant-hoot call made by a male chimpanzee" by Pawel Fedurek et al., CC BY 4.0; that recording is band-limited and hisses, so it was replaced.)
Second calls (v13.5; a quick second tap on the tile plays these): same edit chain + name. Sheep and elephant are cut from the same recordings as above; goat and monkey (v13.6) come from the CC0 recordings named here.
- animal_sheep_2.ogg (a longer baa, 1.44 s from 5.62 s; "Sheep!"): "Sheep bleating" by earthcalling (PDSounds), **public domain**.
- animal_goat_2.ogg (v13.6: one long quavering "maa", 1.22 s from 0.04 s; "Goat!"): "Goat Baa.mp3" by satoristudios3 (a yearling mini dairy goat), **CC0 1.0**,
  credited anyway; from the freesound.org public HQ preview. https://freesound.org/people/satoristudios3/sounds/677217/
- animal_elephant_2.ogg (another trumpet, 1.80 s from 8.18 s; "Elephant!"): "Elephant sound effect.wav" by Zagzav12, **CC0 1.0**.
- animal_monkey_2.ogg (v13.6: a run of pant-hoots, 1.80 s from 0 s; "Monkey!"): "monkey2.wav" by Radio_fragola_gorizia (chimpanzees, Zoom H4n), **CC0 1.0**,
  credited anyway; from the freesound.org public HQ preview. https://freesound.org/people/Radio_fragola_gorizia/sounds/400087/
No second call for the other animals: their recordings had no second clean call (or, for dog, cat, cow, chick and duck, they stay as they are).
Not used: wolf ("Wolf howls", public domain: a noisy pack recording) and bear ("Bear growl", CC BY 3.0: a cub), as neither was convincing enough.

### Spoken names (v13.8; private: sounds/names/*.wav)
"Piggy!", "Horsey!", "Sheep!", "Rooster!", "Owl!", "Donkey!", "Elephant!", "Goat!", "Hen!", "Turkey!", "Monkey!" are made with elevenlabs.io:
Text to Speech, premade voice "Jessica", model eleven_multilingual_v2 (stability 0.35, similarity 0.75, style 0.6), the same voice as the
original callouts "Kitty!", "Chick!", "Cow!", "Doggy!", "Ducky!", "Froggy!", "Lion!". Three takes per word; the one closest to the originals
in length, pitch, loudness and brightness was kept. Each is trimmed of silence (-40 dB), loudness-normalized (-16 LUFS, -1.5 dBTP), mono 44.1 kHz,
capped at 0.65 s. (v13.4-v13.7 used Piper text-to-speech names; they didn't match the originals and were removed.)
v13.9: "Horsey!" is the same take with its bright "s" softened by a de-esser (energy above 4.5 kHz cut by up to 9 dB where it dominated;
pitch, length and loudness unchanged), so the voice stays the same.

## Baby animals (v14; private: sounds/res/raw/baby_{puppy,kitten,calf,lamb,piglet,chick,foal}.ogg)
Each clip = a real baby-animal call (trimmed, levelled 3 dB softer than the grown-ups) + 0.15 s + the ElevenLabs "Jessica" name
(voice cgSgspJ2msm6clMCkdW9, eleven_multilingual_v2, stability 0.35, similarity 0.75, style 0.6; private sounds/names/<word>.wav).
Built by tools/prepare_animals.py (`BABIES`) from Freesound's public HQ previews:
- Puppy: "Puppy Bark" by AntumDeluge, https://freesound.org/people/AntumDeluge/sounds/583142/ (CC0 1.0), 0.05–0.90 s
- Kitten: "Kitten Meowing.wav" by lolamadeus, https://freesound.org/people/lolamadeus/sounds/196251/ (CC0 1.0), 0.42–1.17 s
- Calf: "Bovines - Cattle; Calf Bawling, Single" by TheKingOfGeeks360, https://freesound.org/people/TheKingOfGeeks360/sounds/860984/ (CC0 1.0), 0.10–1.55 s
- Lamb: "Lambs bleating" by satoristudios3, https://freesound.org/people/satoristudios3/sounds/692899/ (CC0 1.0), 0.05–1.10 s
- Piglet: "Piglet_Squeal_01.flac" by wwstudioswastaken, https://freesound.org/people/wwstudioswastaken/sounds/618483/ (CC0 1.0), 0.00–1.35 s
- Chick: "Fowl - Chicken; Baby Chick, Peep" by TheKingOfGeeks360, https://freesound.org/people/TheKingOfGeeks360/sounds/826677/ (CC0 1.0), 3.30–4.70 s
- Foal: "Horse Small Whinny" by DrinkingWindGames, https://freesound.org/people/DrinkingWindGames/sounds/439670/ (CC BY 4.0,
  https://creativecommons.org/licenses/by/4.0/), 0.10–1.15 s, trimmed, faded and levelled. No real foal recording under a free
  licence was found; this small whinny stands in. Credited in the app too (Parent settings › Credits).

## Music
### music_balloons.ogg (Balloons, Splash pond) and music_bubbles.ogg (Bubbles, Wash, Ball pit): Kevin MacLeod, CC BY 4.0
In this public repo (CC BY 4.0 allows redistribution with credit). The same credit appears in the app: Parent settings › Credits.
```
"Monkeys Spinning Monkeys" Kevin MacLeod (incompetech.com)
Licensed under Creative Commons: By Attribution 4.0 License
http://creativecommons.org/licenses/by/4.0/
Edited: trimmed/looped and re-encoded for Tap Zoo.
```
```
"Beachfront Celebration" Kevin MacLeod (incompetech.com)
Licensed under Creative Commons: By Attribution 4.0 License
http://creativecommons.org/licenses/by/4.0/
Edited: trimmed/looped and re-encoded for Tap Zoo.
```
Source: `https://incompetech.com/music/royalty-free/mp3-royaltyfree/<title>.mp3` (ISRC USUAN1400011 and USUAN1200022).
Edits (tools/prepare_audio.py): Monkeys Spinning Monkeys is the whole track cut to exactly 75 bars from its first note. Beachfront
Celebration is 28 bars (56.0 s from 43.88 s) with a 20 ms crossfade at the loop seam. Both are loudness-matched to about -16 LUFS and
re-encoded as Ogg Vorbis.
### music_menu.ogg, music_lullaby.ogg
Original compositions synthesized in code for this app (tools/music.py). No third-party material.

## Balloon pop (pop_balloon.wav): CC0
A layer of two CC0 (public domain) recordings from freesound.org, credited anyway:
- "Pop 01" (cartoon balloon pop) by LilMati, https://freesound.org/people/LilMati/sounds/506546/ (CC0 1.0)
- "Balloon Pop" by Breviceps, https://freesound.org/people/Breviceps/sounds/458398/ (CC0 1.0), the first 120 ms at -8 dB for the snap
Made from Freesound's public previews. It's one 119 ms hit, 16-bit mono 44.1 kHz, peak -1 dBFS (tools/prepare_audio.py). The app plays
it at 7 pitch steps (±8%, bigger balloon = lower). If the file is missing, the synthesized pop in Sound.kt is used.

## Other effects
Synthesized in code at runtime (Sound.kt), including the bubble pops, Ball pit boings and the Rainbow piano notes. The piano's idle demo is
"Twinkle Twinkle Little Star" (traditional melody, public domain), played from the note list in Piano.kt. The synthesized animal voices (including the pig's oink) only play as a fallback before a clip loads or if one is missing.
