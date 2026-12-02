#!/usr/bin/env python3
"""Make the spoken name callouts (tools/name_callouts/<word>.wav) that tools/prepare_animals.py appends to each animal sound.

  tools/make_name_callouts.py [voice dir]

Voice: Piper (https://github.com/OHF-Voice/piper1-gpl, offline neural TTS) with the "en_US-ljspeech-high" model trained on the
LJ Speech dataset, which is public domain (https://keithito.com/LJ-Speech-Dataset/). Each word is spoken at length_scale 0.9
(brisk), then pitched up 3 semitones (rubberband, same speed) so it sits near the cheerful ~220 Hz of the original ElevenLabs "Jessica"
callouts, trimmed to the speech, and written as mono 44.1 kHz 16-bit WAV. Piper's sampling is random, so each word is spoken TRIES times and, if faster-whisper (small.en, prompted with the animal names, so it is
a pick-from-the-list test) is installed, the take it reads back correctly is kept (first take otherwise). That check is a rough proxy for
a toddler hearing the word clearly, not a replacement for listening.
Needs `pip install piper-tts numpy` (+ faster-whisper for the check), ffmpeg with rubberband.
The two voice files (.onnx and .onnx.json) are downloaded from huggingface.co/rhasspy/piper-voices (en/en_US/ljspeech/high).
"""
import os, subprocess, sys, urllib.request, wave
import numpy as np
from piper import PiperVoice, SynthesisConfig

# word: (text to speak, length_scale). Spelling/pace tweaks only where the default was misheard: "Pig-gy" for Piggy, slower Monkey and Sheep.
WORDS = {"Piggy": ("Pig-gy!", 0.9), "Horsey": ("Horsey!", 0.9), "Sheep": ("Sheep!", 1.1), "Rooster": ("Rooster!", 0.9), "Owl": ("Owl!", 0.9),
         "Donkey": ("Donkey!", 0.9), "Elephant": ("Elephant!", 0.9), "Goat": ("Goat!", 0.9), "Hen": ("Hen!", 0.9), "Turkey": ("Turkey!", 0.9), "Monkey": ("Monkey!", 1.1)}
HINT = ("Animal names: Piggy, Horsey, Sheep, Rooster, Owl, Donkey, Elephant, Goat, Hen, Turkey, Monkey, Kitty, Doggy, Ducky, Froggy, Cow, Lion, Chick.")
TRIES = 16
BASE = "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/ljspeech/high/en_US-ljspeech-high"
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "name_callouts")

def voice(d):
    os.makedirs(d, exist_ok=True)
    for ext in ("onnx", "onnx.json"):
        p = os.path.join(d, f"en_US-ljspeech-high.{ext}")
        if not os.path.exists(p): urllib.request.urlretrieve(f"{BASE}.{ext}", p)
    return PiperVoice.load(os.path.join(d, "en_US-ljspeech-high.onnx"))

def take(v, text, ls):
    cfg = SynthesisConfig(length_scale=ls, noise_scale=0.8, noise_w_scale=0.9)
    a = np.concatenate([c.audio_float_array for c in v.synthesize(text, cfg)]).astype(np.float32)
    pcm = subprocess.run(["ffmpeg", "-v", "error", "-f", "f32le", "-ar", str(v.config.sample_rate), "-ac", "1", "-i", "-",
                          "-af", "rubberband=pitch=1.19:pitchq=quality", "-ar", "44100", "-f", "f32le", "-"], input=a.tobytes(), check=True, capture_output=True).stdout
    x = np.frombuffer(pcm, np.float32); on = np.where(np.abs(x) > 0.005 * np.abs(x).max())[0]
    return x[max(0, on[0] - 441):on[-1] + 2646]

def heard(model, x):
    import re
    y = np.frombuffer(subprocess.run(["ffmpeg", "-v", "error", "-f", "f32le", "-ar", "44100", "-ac", "1", "-i", "-", "-ar", "16000", "-f", "f32le", "-"],
                                     input=x.tobytes(), check=True, capture_output=True).stdout, np.float32)
    out = []
    for pad in (8000, 4000, 12000):  # must be read the same way with different silence around it
        z = np.zeros(pad, np.float32)
        segs, _ = model.transcribe(np.concatenate([z, y, z]), language="en", beam_size=5, condition_on_previous_text=False, initial_prompt=HINT)
        out.append(re.sub("[^a-z]", "", "".join(s.text for s in segs).lower()))
    return out[0] if len(set(out)) == 1 else ""

def main():
    v = voice(sys.argv[1] if len(sys.argv) > 1 else "/tmp/piper-voices"); os.makedirs(OUT, exist_ok=True)
    try:
        from faster_whisper import WhisperModel; model = WhisperModel("small.en", compute_type="int8")
    except ImportError: model = None
    for w, (text, ls) in WORDS.items():
        best = None
        for _ in range(TRIES):
            x = take(v, text, ls); best = best if best is not None else x
            if model is None or heard(model, x) == w.lower(): best = x; break
        else: print("  (never heard right:", w, ")")
        with wave.open(os.path.join(OUT, w.lower() + ".wav"), "wb") as f:
            f.setnchannels(1); f.setsampwidth(2); f.setframerate(44100); f.writeframes((np.clip(best, -1, 1) * 32767).astype("<i2").tobytes())
        print(w, f"{len(best) / 44100:.2f} s")

if __name__ == "__main__": main()
