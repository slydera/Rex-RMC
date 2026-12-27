"""The voice of the blacksmith: short, low grunts, one for every few letters that they say. Needs numpy and ffmpeg.

python3 art/smith/voice.py
"""
import pathlib
import subprocess

import numpy as np

RATE = 44100
OUT = pathlib.Path(__file__).resolve().parents[2] / "src/client/resources/assets/rex/sounds/smith"
# Two resonances of the mouth for each vowel: o, a, u, e, oe
VOWELS = [(450, 800), (650, 1080), (330, 700), (480, 1500), (430, 1250)]


def resonance(wave, frequency, width):
    """A simple filter that lets one frequency ring."""
    radius = np.exp(-np.pi * width / RATE)
    a1, a2 = 2 * radius * np.cos(2 * np.pi * frequency / RATE), -radius * radius
    out = np.zeros_like(wave)

    for i in range(2, len(wave)):
        out[i] = wave[i] + a1 * out[i - 1] + a2 * out[i - 2]

    return out / np.abs(out).max()


def grunt(first, second, seed):
    random = np.random.default_rng(seed)
    length = int(RATE * 0.085)
    t = np.arange(length) / RATE
    # The pitch falls a little, as at the end of a word
    pitch = 104 * (1.06 - 1.1 * t)
    phase = np.cumsum(pitch) / RATE
    source = 2 * (phase % 1.0) - 1
    source += random.normal(0, 0.08, length)
    wave = resonance(source, first, 90) + 0.5 * resonance(source, second, 130) + 0.12 * np.sin(2 * np.pi * phase)
    wave *= np.minimum(1, t / 0.008) * np.minimum(1, (t[-1] - t) / 0.045) ** 1.5
    return wave / np.abs(wave).max() * 0.5


OUT.mkdir(parents=True, exist_ok=True)

for number, (first, second) in enumerate(VOWELS, 1):
    samples = (grunt(first, second, number) * 32767).astype("<i2").tobytes()
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-",
                    "-c:a", "libvorbis", "-q:a", "4", "-bitexact", str(OUT / f"voice{number}.ogg")], input=samples, check=True)
