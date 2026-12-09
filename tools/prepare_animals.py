#!/usr/bin/env python3
"""Rebuild the animal clips made from public-domain / CC recordings (animal_<name>.ogg, v14 babies baby_<name>.ogg) into the PRIVATE sounds submodule.

  tools/prepare_animals.py [download dir] [clip names to rebuild, default all]

Each clip = the animal sound + 0.15 s of silence + the spoken name, like the private ElevenLabs clips (animal noise, then "Piggy!").
 * Animal sound: one or more cuts from a recording (start, length in s, gap before in s; gap None = 50 ms crossfade into the
   previous cut), mono 44.1 kHz, 80 Hz high-pass, 8 ms fade-in and 60 ms fade-out, loudness-matched to the private clips (RMS over the
   loud part about -19 dBFS), peak at most -1 dBFS.
 * Name: sounds/names/<word>.wav, the ElevenLabs "Jessica" callout (lion/froggy: the original ElevenLabs names of those clips;
   horsey: v13.9 the same take with its bright "s" softened by a de-esser) (ElevenLabs TTS, same processing as the originals), RMS about -17.5 dBFS like the
   original private callouts (about 2 dB louder than their animal noise), peak at most -1 dBFS.
The names are ElevenLabs output, so the finished clips live in sounds/res/raw (private repo), never in this public repo.
Encoded as Ogg Vorbis q4. Sources and licences: SOUND_CREDITS.md. Needs ffmpeg and numpy.
"""
import os, subprocess, sys, urllib.parse, urllib.request, wave
import numpy as np

RATE = 44100
RAW = "sounds/res/raw"
CALLOUTS = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "sounds", "names")
UA = {"User-Agent": "TapZoo-prepare-animals/1.0 (github.com/PeytonRingling/tap-zoo)"}
NAME_GAP = 0.15
FS = "https://cdn.freesound.org/previews/"   # freesound.org public HQ previews (CC0 sounds only, see SOUND_CREDITS.md)
# clip name: (Commons file, [(start, length, gap before)], spoken name)
CLIPS = {
    "horse":    ("Mares-Prefer-the-Voices-of-Highly-Fertile-Stallions-pone.0118468.s002.oga", [(0.66, 2.05, 0)], "horsey"),
    "sheep":    ("Sheep bleating.ogg", [(0.58, 1.12, 0)], "sheep"),
    "rooster":  ("Medium rooster crowing.ogg", [(2.86, 2.25, 0)], "rooster"),
    "owl":      ("Barred Owl, Yellowstone National Park.oga", [(1.80, 0.95, 0)], "owl"),
    # v13.9: a real hee-haw (two hee/haw cycles; the Bremer recording rated as music, not a donkey)
    "donkey":   (FS + "759/759893_14889307-hq.mp3", [(8.00, 2.40, 0)], "donkey"),
    # v13.9: real recordings replace the ElevenLabs lion and frog noises (they rated as a cat and a pig); same ElevenLabs names
    "lion":     (FS + "559/559600_11490791-hq.mp3", [(11.40, 1.10, 0)], "lion"),
    "frog":     (FS + "852/852657_2520418-hq.mp3", [(22.25, 1.05, 0)], "froggy"),
    "piggy":    ("Pig grunt - Erdie.ogg", [(0.04, 0.60, 0)], "piggy"),
    "elephant": ("Elephant sound effect.wav", [(12.18, 1.80, 0)], "elephant"),
    "goat":     ("Herd of goats bleating.ogg", [(3.00, 0.50, 0), (4.30, 0.70, 0.12)], "goat"),
    "hen":      ("Hen announcing shes lain an egg.ogg", [(4.18, 1.27, 0)], "hen"),
    "turkey":   ("Gobbler.ogg", [(0.00, 1.05, 0)], "turkey"),
    # v13.6: clean chimpanzee recordings (the Fedurek pant-hoot was band-limited and hissed): hoots, then the screams
    "monkey":   (FS + "400/400086_7681954-hq.mp3", [(10.00, 1.00, 0), (12.00, 1.30, None)], "monkey"),
    # second variants (v13.5): a different call from the same recording, played on a quick second tap
    "sheep_2":    ("Sheep bleating.ogg", [(5.62, 1.44, 0)], "sheep"),
    "goat_2":     (FS + "677/677217_14166079-hq.mp3", [(0.04, 1.22, 0)], "goat"),
    "elephant_2": ("Elephant sound effect.wav", [(8.18, 1.80, 0)], "elephant"),
    "monkey_2":   (FS + "400/400087_7681954-hq.mp3", [(0.00, 1.80, 0)], "monkey"),
}
# v14 baby animals (baby_<name>.ogg): naturally higher calls, levelled 3 dB softer than the grown-ups, then the Jessica name.
# All CC0 except the foal (CC BY 4.0, credited); see SOUND_CREDITS.md.
BABIES = {
    "puppy":  (FS + "583/583142_3403708-hq.mp3", [(0.05, 0.85, 0)], "puppy"),     # Puppy Bark, AntumDeluge (CC0): two yips
    "kitten": (FS + "196/196251_544580-hq.mp3", [(0.42, 0.75, 0)], "kitten"),     # Kitten Meowing, lolamadeus (CC0): one mew
    "calf":   (FS + "860/860984_15895934-hq.mp3", [(0.10, 1.45, 0)], "calf"),     # Calf Bawling, Single, TheKingOfGeeks360 (CC0)
    "lamb":   (FS + "692/692899_14166079-hq.mp3", [(0.05, 1.05, 0)], "lamb"),     # Lambs bleating, satoristudios3 (CC0)
    "piglet": (FS + "618/618483_13582756-hq.mp3", [(0.00, 1.35, 0)], "piglet"),   # Piglet_Squeal_01, wwstudioswastaken (CC0)
    "chick":  (FS + "826/826677_15895934-hq.mp3", [(3.30, 1.40, 0)], "chick"),    # Baby Chick, Peep, TheKingOfGeeks360 (CC0): four peeps
    "foal":   (FS + "439/439670_7965922-hq.mp3", [(0.10, 1.05, 0)], "foal"),      # Horse Small Whinny, DrinkingWindGames (CC BY 4.0)
}
BABY_SOFTER_DB = 3.0
ANIMAL_RMS_DB = -19.0
NAME_RMS_DB = -17.5
PEAK = 10 ** (-1 / 20)

def fetch(title, d):
    path = os.path.join(d, title.rsplit("/", 1)[-1].replace(" ", "_"))
    if not os.path.exists(path):
        url = title if title.startswith("https://") else "https://commons.wikimedia.org/wiki/Special:FilePath/" + urllib.parse.quote(title.replace(" ", "_"))
        with urllib.request.urlopen(urllib.request.Request(url, headers=UA)) as r, open(path, "wb") as f: f.write(r.read())
    return path

def decode(path, start, length):
    pcm = subprocess.run(["ffmpeg", "-v", "error", "-ss", str(start), "-t", str(length), "-i", path, "-ac", "1", "-ar", str(RATE),
                          "-af", "highpass=f=80", "-f", "f32le", "-"], check=True, capture_output=True).stdout
    return np.frombuffer(pcm, dtype=np.float32).astype(np.float64)

def cut(path, pieces):
    y = np.zeros(0)
    for start, length, gap in pieces:
        p = decode(path, start, length)
        if gap is None:
            n = int(0.05 * RATE); w = np.linspace(0, 1, n); y = np.concatenate([y[:-n], y[-n:] * (1 - w) + p[:n] * w, p[n:]])
        else: y = np.concatenate([y, np.zeros(int(gap * RATE)), p])
    return y

def loud_rms(x):
    """RMS over the 10 ms windows within 30 dB of the loudest one (ignores the quiet gaps, like a person would)."""
    w = int(0.01 * RATE); r = np.sqrt([np.mean(x[i:i + w] ** 2) for i in range(0, len(x) - w, w)])
    return float(np.sqrt(np.mean(r[r > r.max() * 10 ** (-30 / 20)] ** 2)))

def level(x, target_db):
    g = 10 ** (target_db / 20) / loud_rms(x); g = min(g, PEAK / np.abs(x).max())
    return x * g, 20 * np.log10(g)

def shape(x, softer=0.0):
    fi, fo = int(0.008 * RATE), int(0.06 * RATE)
    x = x.copy(); x[:fi] *= np.linspace(0, 1, fi); x[-fo:] *= np.linspace(1, 0, fo)
    return level(x, ANIMAL_RMS_DB - softer)

def callout(word):
    with wave.open(os.path.join(CALLOUTS, word + ".wav")) as f:
        assert f.getframerate() == RATE and f.getnchannels() == 1
        x = np.frombuffer(f.readframes(f.getnframes()), dtype="<i2").astype(np.float64) / 32768
    return level(x, NAME_RMS_DB)[0]

def main():
    d = sys.argv[1] if len(sys.argv) > 1 else "/tmp/tapzoo-animals"; os.makedirs(d, exist_ok=True)
    only = set(sys.argv[2:])
    jobs = [(f"animal_{n}", v, 0.0) for n, v in CLIPS.items()] + [(f"baby_{n}", v, BABY_SOFTER_DB) for n, v in BABIES.items()]
    for clip, (title, pieces, word), softer in jobs:
        if only and clip.split("_", 1)[1] not in only and clip not in only: continue
        animal, gdb = shape(cut(fetch(title, d), pieces), softer)
        y = np.concatenate([animal, np.zeros(int(NAME_GAP * RATE)), callout(word)])
        out = f"{RAW}/{clip}.ogg"
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f64le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-c:a", "libvorbis", "-q:a", "4",
                        "-map_metadata", "-1", out], input=y.tobytes(), check=True)
        print(f"{out}: {len(y) / RATE:.2f} s (animal {len(animal) / RATE:.2f} s, gain {gdb:+.1f} dB), peak {20 * np.log10(np.abs(y).max()):.1f} dBFS, {os.path.getsize(out)} B")

if __name__ == "__main__": main()
