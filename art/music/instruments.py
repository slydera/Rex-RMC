"""Turns notes into sound: real instruments from a soundfont, one track for each, mixed in a room of our own.

Needs numpy, scipy, mido, fluidsynth, ffmpeg and the free soundfont MuseScore General (MIT licence, the package
musescore-general-soundfont of Debian and Ubuntu).
"""
import pathlib
import re
import subprocess
import tempfile
import warnings

import mido
import numpy as np
from scipy import signal
from scipy.io import wavfile

# Fluidsynth writes a chunk into its files that scipy doesn't know
warnings.filterwarnings("ignore", category=wavfile.WavFileWarning)

RATE = 44100
SOUNDFONT = "/usr/share/sounds/sf3/MuseScore_General.sf3"
TICKS_PER_SECOND = 1920
PITCHES = {"C": 0, "D": 2, "E": 4, "F": 5, "G": 7, "A": 9, "B": 11}
CHORDS = {
    "": (0, 4, 7), "m": (0, 3, 7), "7": (0, 4, 7, 10), "maj7": (0, 4, 7, 11), "m7": (0, 3, 7, 10), "sus": (0, 5, 7), "sus2": (0, 2, 7),
    "add9": (0, 4, 7, 14), "maj9": (0, 4, 7, 11, 14), "m9": (0, 3, 7, 10, 14), "6": (0, 4, 7, 9), "m6": (0, 3, 7, 9), "7sus": (0, 5, 7, 10),
}


def pitch(name):
    """The MIDI number of a note like F#4 or Bb3."""
    letter, sign, octave = re.fullmatch(r"([A-G])([#b]?)(-?\d)", name).groups()
    return PITCHES[letter] + {"": 0, "#": 1, "b": -1}[sign] + 12 * (int(octave) + 1)


def chord(name):
    """The pitch class of the bass, and those of the chord from its root up. A/C# has C# in the bass."""
    name, _, bass = name.partition("/")
    root, kind = re.fullmatch(r"([A-G][#b]?)(.*)", name).groups()
    root = pitch(root + "4") % 12
    return (pitch(bass + "4") % 12 if bass else root), [(root + step) % 12 for step in CHORDS[kind]]


def lowest(pitch_class, floor):
    """The lowest note of this pitch class that isn't below the floor."""
    return floor + (pitch_class - floor) % 12


def cost(voices, last, middle):
    """How little a chord suits the one before it. Two notes right next to each other sound harsh."""
    harsh = sum(8 for a, b in zip(voices, voices[1:]) if b - a == 1)
    return harsh + abs(np.mean(voices) - middle) * 0.4 + (0 if last is None else sum(min(abs(a - b) for b in last) for a in voices))


class Song:
    """Beats are counted from 0. Notes are (beat, length in beats, pitch, how hard from 0 to 1)."""

    def __init__(self, bpm, seed):
        self.bpm = bpm
        self.random = np.random.default_rng(seed)
        self.tracks = {}
        self.slower = []

    def track(self, name, program, gain=0.0, pan=0.0, room=0.3, low=None, high=None, loose=0.009):
        """gain in dB, pan from -1 to 1, room is how much of the reverb, low and high cut off frequencies, loose is how far from the beat in seconds."""
        self.tracks[name] = {"program": program, "gain": gain, "pan": pan, "room": room, "low": low, "high": high, "loose": loose, "notes": []}

    def slow(self, start, end, by):
        """Slows down evenly from one beat to another, where it is this much slower. After it the tempo is as before."""
        self.slower.append((start, end, by))

    def note(self, track, beat, length, note, force=0.5):
        self.tracks[track]["notes"].append((beat, length, pitch(note) if isinstance(note, str) else int(note), force))

    def melody(self, track, beat, text, force=0.5, legato=1.0, up=0):
        """Notes like 'A4:1 F#5:.5 r:2', one after the other, with r for a rest. Returns the beat after them."""
        parts = [part.split(":") for part in text.replace("|", " ").split()]
        start = beat

        for index, (name, length) in enumerate(parts):
            length = float(length)

            if name != "r":
                note = pitch(name) + up
                # Long and high notes sing a little more, and a phrase swells towards its middle
                place = index / max(1, len(parts) - 1)
                swell = 0.09 * np.sin(np.pi * place) + 0.012 * (note - 72) / 2 + (0.03 if (beat - start) % 2 == 0 else -0.02)
                self.note(track, beat, length * legato, note, force + swell)

            beat += length

        return beat

    def chords(self, track, beat, names, beats, floor, count=4, force=0.35, overlap=0.15):
        """Held chords, in which every voice moves as little as it can."""
        last = None

        for name in names:
            if name != "-":
                classes = chord(name)[1]
                classes = (classes[1:] if len(classes) > count else classes)[:count]
                options = []

                for turn in range(len(classes)):
                    for start in (floor, floor + 5):
                        voices, at = [], start

                        for pitch_class in classes[turn:] + classes[:turn]:
                            at = lowest(pitch_class, at)
                            voices.append(at)
                            at += 1

                        options.append(voices)

                voices = min(options, key=lambda voices: cost(voices, last, floor + 6))
                last = voices

                for voice in voices:
                    self.note(track, beat, beats + overlap, voice, force)

            beat += beats

    def seconds(self, beat):
        """When a beat is, with all the slowing down before it."""
        time = beat

        for start, end, by in self.slower:
            reached = min(max(beat, start), end) - start
            time += by * reached * reached / (2 * (end - start))

        return time * 60 / self.bpm

    def render_track(self, track, folder):
        """Stereo sound of one instrument, dry."""
        events = [(0, mido.Message("control_change", control=91, value=0)), (0, mido.Message("control_change", control=93, value=0)),
                  (0, mido.Message("program_change", program=track["program"]))]

        for beat, length, note, force in track["notes"]:
            start = max(0, self.seconds(beat) + self.random.normal(0, track["loose"]))
            end = max(start + 0.05, self.seconds(beat + length))
            velocity = int(np.clip(127 * (force + self.random.normal(0, 0.025)), 8, 120))
            events.append((round(start * TICKS_PER_SECOND) + 1, mido.Message("note_on", note=note, velocity=velocity)))
            events.append((round(end * TICKS_PER_SECOND), mido.Message("note_off", note=note)))

        # At the same moment a note first ends, then the same one can start again
        events.sort(key=lambda event: (event[0], event[1].type == "note_on"))
        file = mido.MidiFile(ticks_per_beat=TICKS_PER_SECOND // 2)
        midi = mido.MidiTrack([mido.MetaMessage("set_tempo", tempo=500000)])
        now = 0

        for time, message in events:
            midi.append(message.copy(time=time - now))
            now = time

        file.tracks.append(midi)
        file.save(folder / "track.mid")
        subprocess.run(["fluidsynth", "-ni", "-q", "-R", "0", "-C", "0", "-g", "0.6", "-r", str(RATE), "-O", "float", "-T", "wav", "-F", str(folder / "track.wav"), SOUNDFONT, str(folder / "track.mid")],
                       check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        return wavfile.read(folder / "track.wav")[1].T.astype(np.float64)

    def render(self, length):
        """The whole song, with as many beats as this and the time that the room takes to fall silent."""
        samples = int((self.seconds(length) + 5) * RATE)
        dry = np.zeros((2, samples))
        wet = np.zeros((2, samples))

        with tempfile.TemporaryDirectory() as folder:
            for name, track in self.tracks.items():
                sound = self.render_track(track, pathlib.Path(folder))[:, :samples]
                sound = np.pad(sound, ((0, 0), (0, samples - sound.shape[1])))

                if track["low"]:
                    sound = signal.sosfilt(signal.butter(2, track["low"], "highpass", fs=RATE, output="sos"), sound)

                if track["high"]:
                    sound = signal.sosfilt(signal.butter(2, track["high"], "lowpass", fs=RATE, output="sos"), sound)

                # Every instrument gets the same loudness first, so that gain says how loud it is in the song
                loud = np.abs(sound).max(axis=0)
                loud = np.sqrt(np.mean(sound[:, loud > loud.max() * 0.05] ** 2))
                sound *= 10 ** (track["gain"] / 20) * 0.05 / loud
                left, right = np.cos((track["pan"] + 1) * np.pi / 4), np.sin((track["pan"] + 1) * np.pi / 4)
                middle = sound.mean(axis=0)
                # Narrower than recorded, and moved to its place
                sound = np.stack([0.55 * middle + 0.45 * sound[0], 0.55 * middle + 0.45 * sound[1]]) * np.array([[left], [right]]) * np.sqrt(2)
                dry += sound * (1 - 0.35 * track["room"])
                wet += sound * track["room"]

        mix = dry + 1.5 * reverb(wet)[:, :samples]
        return master(mix)


def reverb(sound, length=3.4):
    """A soft hall: noise that dies away, the high part of it sooner."""
    random = np.random.default_rng(7)
    t = np.arange(int(length * RATE)) / RATE
    room = np.zeros((2, len(t)))
    # Both ears hear a part of the same room, so that it doesn't sound hollow
    noise = random.normal(0, 1, (3, len(t)))
    noise = 0.7 * noise[:2] + 0.7 * noise[2]

    for low, high, time in ((150, 500, 3.0), (500, 1500, 2.6), (1500, 4000, 1.9), (4000, 9000, 1.0)):
        band = signal.sosfilt(signal.butter(2, (low, high), "bandpass", fs=RATE, output="sos"), noise)
        room += band * 10 ** (-3 * t / time)

    # It swells for a moment instead of starting with a bang
    room *= 1 - np.exp(-t / 0.018)
    room /= np.sqrt((room ** 2).sum(axis=1, keepdims=True))
    delay = int(0.024 * RATE)
    return np.pad(signal.oaconvolve(sound, room, axes=1), ((0, 0), (delay, 0)))


def master(sound):
    """Rounds off the highs and the rumble, and fades out the end."""
    sound = signal.sosfilt(signal.butter(2, 32, "highpass", fs=RATE, output="sos"), sound)
    sound = signal.sosfilt(signal.butter(1, 9500, "lowpass", fs=RATE, output="sos"), sound)
    fade = int(3 * RATE)
    sound[:, -fade:] *= np.cos(np.linspace(0, np.pi / 2, fade)) ** 2
    return sound


def loudness(path):
    """Integrated loudness in LUFS and the highest peak in dB."""
    text = subprocess.run(["ffmpeg", "-hide_banner", "-i", str(path), "-af", "ebur128=peak=true", "-f", "null", "-"], capture_output=True, text=True).stderr
    text = text[text.rindex("Summary"):]
    return float(re.search(r"I:\s+(-?[\d.]+)", text)[1]), float(re.search(r"Peak:\s+(-?[\d.]+)", text)[1])
