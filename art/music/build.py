"""Makes the music of Natura and writes it into the mod.

pip install numpy scipy mido, then python3 art/music/build.py, or only some with python3 art/music/build.py soft_rain
"""
import multiprocessing
import pathlib
import subprocess
import sys

import numpy as np

import instruments
import songs

OUT = pathlib.Path(__file__).resolve().parents[2] / "src/client/resources/assets/rex/sounds/music/natura"
# As loud as Minecraft's own calm music
LOUDNESS = -20.0


def encode(sound, path):
    samples = (np.clip(sound.T, -1, 1) * 32767).astype("<i2").tobytes()
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(instruments.RATE), "-ac", "2", "-i", "-",
                    "-c:a", "libvorbis", "-q:a", "2", "-bitexact", str(path)], input=samples, check=True)


def build(name):
    song, length = songs.ALL[name]()
    sound = song.render(length)
    sound *= 0.5 / np.abs(sound).max()
    path = OUT / f"{name}.ogg"
    encode(sound, path)
    sound *= 10 ** ((LOUDNESS - instruments.loudness(path)[0]) / 20)
    # The few highest peaks bend instead of clipping
    sound = np.where(np.abs(sound) > 0.7, np.sign(sound) * (0.7 + 0.25 * np.tanh((np.abs(sound) - 0.7) / 0.25)), sound)
    encode(sound, path)
    loud, peak = instruments.loudness(path)
    return f"{name}: {sound.shape[1] / instruments.RATE:.0f} s, {path.stat().st_size / 1e6:.2f} MB, {loud} LUFS, peak {peak} dB"


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)

    with multiprocessing.Pool(3) as pool:
        for line in pool.imap(build, sys.argv[1:] or songs.ALL):
            print(line, flush=True)
