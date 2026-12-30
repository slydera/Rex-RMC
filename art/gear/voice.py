"""The voice of the tinker: short, soft chirps, one for every few letters that she says. Needs numpy and ffmpeg.

python3 art/gear/voice.py
"""
import pathlib
import subprocess

import numpy as np

RATE = 44100
OUT = pathlib.Path(__file__).resolve().parents[2] / "src/client/resources/assets/rex/sounds/gear"
# How high each one starts, peaks and ends
CHIRPS = [(430, 560, 470), (480, 520, 610), (560, 640, 500), (400, 470, 450), (520, 690, 600)]


def chirp(start, peak, end, seed):
    random = np.random.default_rng(seed)
    length = int(RATE * 0.09)
    t = np.linspace(0, 1, length)
    pitch = np.where(t < 0.4, start + (peak - start) * np.sin(t / 0.4 * np.pi / 2), peak + (end - peak) * (1 - np.cos((t - 0.4) / 0.6 * np.pi / 2)))
    # The rattle in a heron's throat
    pitch *= 1 + 0.02 * np.sin(2 * np.pi * 46 * t * 0.09)
    phase = 2 * np.pi * np.cumsum(pitch) / RATE
    wave = np.sin(phase) + 0.34 * np.sin(2 * phase + 0.4) + 0.12 * np.sin(3 * phase) + 0.03 * random.normal(0, 1, length)
    wave *= 1 - 0.22 * (0.5 + 0.5 * np.sin(2 * np.pi * 62 * t * 0.09))
    wave *= np.minimum(1, t / 0.1) * np.minimum(1, (1 - t) / 0.5) ** 1.4
    return wave / np.abs(wave).max() * 0.3


OUT.mkdir(parents=True, exist_ok=True)

for number, pitches in enumerate(CHIRPS, 1):
    samples = (chirp(*pitches, number) * 32767).astype("<i2").tobytes()
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-",
                    "-c:a", "libvorbis", "-q:a", "4", "-bitexact", str(OUT / f"voice{number}.ogg")], input=samples, check=True)
