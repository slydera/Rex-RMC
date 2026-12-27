"""The songs of Natura, note by note. Every function returns a song and how many beats it has."""
from instruments import Song, chord, lowest

PIANO, CELESTA, GLOCKENSPIEL, MUSIC_BOX, VIBRAPHONE, MARIMBA = 0, 8, 9, 10, 11, 12
GUITAR, BASS, CELLO, HARP, STRINGS, SLOW_STRINGS, CHOIR = 24, 32, 42, 46, 48, 49, 52
HORN, CLARINET, FLUTE, WARM_PAD, KALIMBA = 60, 71, 73, 89, 108


def arpeggio(song, track, beat, names, beats, floor, pattern, step=0.5, force=0.36, ring=2.0):
    """Broken chords. The pattern counts up through the notes of the chord from the bass, over as many octaves as it needs. None is a rest."""
    for name in names:
        bass, classes = chord(name)
        notes = [lowest(bass, floor)]

        while len(notes) < 12:
            notes.append(min(lowest(pitch_class, notes[-1] + (3 if len(notes) > 1 else 5)) for pitch_class in classes[:4]))

        for index in range(round(beats / step)):
            place = pattern[index % len(pattern)]

            if place is not None:
                accent = 0.07 if index == 0 else 0.02 if index * step % 1 == 0 else -0.03
                # Rings on, but not into the next chord
                length = min(ring, beats - index * step + 0.1)
                song.note(track, beat + index * step, length, notes[place], force + accent)

        beat += beats


def bass(song, track, beat, names, beats, floor, force=0.4):
    for name in names:
        song.note(track, beat, beats * 0.97, lowest(chord(name)[0], floor), force)
        beat += beats


def world_tree():
    """Piano, harp and strings. The theme of Natura: wide, warm and a little proud."""
    song = Song(68, 1)
    song.track("piano", PIANO, gain=0, pan=-0.05, room=0.42, high=5000)
    song.track("left", PIANO, gain=-4, pan=-0.12, room=0.35, high=3000)
    song.track("harp", HARP, gain=-7, pan=0.35, room=0.5)
    song.track("strings", SLOW_STRINGS, gain=-7, pan=-0.1, room=0.6, low=120, high=5000)
    song.track("low", CELLO, gain=-6, pan=0.1, room=0.4, high=2500)
    song.track("flute", FLUTE, gain=-7, pan=-0.35, room=0.65, high=6000)

    verse = ["Dadd9", "A/C#", "Bm7", "Gmaj7", "D/F#", "Em7", "Asus", "A"]
    answer = ["Dadd9", "A/C#", "Bm7", "Gmaj7", "G", "A7", "D", "Dadd9"]
    bridge = ["Bm7", "F#m7", "Gmaj7", "D/F#", "Em7", "A/C#", "Gmaj7", "Asus"]
    end = ["Gmaj7", "D/F#", "Gm6", "D", "Dadd9"]
    theme = "A4:1 D5:1 E5:.5 F#5:1.5 | E5:2 C#5:1 A4:1 | D5:1 F#5:1 A5:1.5 F#5:.5 | F#5:3 r:1 |"
    first = theme + "A5:1 B5:.5 A5:.5 F#5:1 D5:1 | E5:1.5 F#5:.5 G5:1 B4:1 | D5:1 E5:3 | C#5:3 r:1"
    second = theme + "B5:1 A5:.5 G5:.5 F#5:1 D5:1 | E5:1 F#5:.5 E5:.5 C#5:1 A4:1 | D5:4 | r:4"
    middle = ("F#5:1.5 E5:.5 D5:1 B4:1 | C#5:2 A4:1 C#5:1 | D5:1.5 E5:.5 D5:1 B4:1 | A4:3 r:1 |"
              "G5:1.5 F#5:.5 E5:1 D5:1 | E5:1 C#5:1 E5:1 A5:1 | B5:2 A5:1 F#5:1 | A5:3 E5:1")
    roll = [0, 2, 3, 4, 5, 4, 3, 2]

    # The harp alone, then the piano joins
    arpeggio(song, "harp", 0, ["Dadd9", "Gmaj7", "Dadd9", "Gmaj7"], 4, 45, roll)
    song.melody("piano", 8, "r:1 A5:1 F#5:2 | r:1 B5:1 F#5:2", 0.36)
    beat = 16

    for tune, names, more in ((first, verse, 0), (second, answer, 1), (middle, bridge, 2), (first, verse, 3), (second, answer, 3)):
        song.melody("piano", beat, tune, 0.5 + 0.025 * more)
        bass(song, "left", beat, names, 4, 33, 0.4)
        arpeggio(song, "harp", beat, names, 4, 45, roll, force=0.34 + 0.02 * more)

        if more:
            song.chords("strings", beat, names, 4, 57, count=3, force=0.3 + 0.05 * more)

        if more >= 2:
            bass(song, "low", beat, names, 4, 38, 0.42)

        beat += 32

    # Over the last verses the flute answers in the gaps, and holds long notes above
    song.melody("flute", 80, "r:32 | r:12 D6:1 C#6:.5 B5:.5 A5:2 | r:12 A5:4 |", 0.4)
    song.melody("flute", 144, "F#5:4 | E5:4 | A5:4 | B5:2 A5:2 | G5:2 D5:2 | G5:2 E5:2 | F#5:1 A5:1 D6:2 | A5:4", 0.4)
    song.slow(beat - 6, beat, 0.12)
    arpeggio(song, "harp", beat, end[:4], 4, 45, roll, force=0.32)
    song.chords("strings", beat, end, 4, 57, count=3, force=0.36)
    bass(song, "low", beat, end, 4, 38, 0.38)
    song.melody("piano", beat, "B5:1 A5:1 F#5:2 | A5:3 F#5:1 | A#5:1 G5:1 E5:2 | F#5:4", 0.42)
    song.slow(beat + 8, beat + 16, 0.35)

    for index, note in enumerate(("D3", "A3", "D4", "E4", "F#4", "A4", "D5", "F#5")):
        song.note("harp", beat + 16 + index * 0.16, 6, note, 0.36)

    song.note("left", beat + 16, 6, "D2", 0.34)
    return song, beat + 22


def mossy_path():
    """Guitar and flute, as if somebody walked along a brook."""
    song = Song(84, 2)
    song.track("guitar", GUITAR, gain=-2, pan=0.2, room=0.28, low=70, high=6000, loose=0.011)
    song.track("flute", FLUTE, gain=-4, pan=-0.2, room=0.5, high=2200)
    song.track("clarinet", CLARINET, gain=-9, pan=0.35, room=0.5, high=4000)
    song.track("strings", SLOW_STRINGS, gain=-9, pan=-0.1, room=0.6, low=150, high=4500)
    song.track("bass", BASS, gain=-6, room=0.12, high=1500)
    song.track("bells", GLOCKENSPIEL, gain=-19, pan=-0.45, room=0.7, high=4000)

    verse = ["G", "Cadd9", "G/B", "Am7", "C", "G/B", "Am7", "D7sus"]
    answer = ["G", "Cadd9", "G/B", "Am7", "C", "D", "G", "G"]
    bridge = ["Em7", "C", "G", "D/F#", "Em7", "C", "Am7", "D"]
    theme = "D5:.5 E5:.5 G5:1 E5:.5 D5:.5 B4:1 | D5:1 E5:.5 D5:.5 G4:2 | B4:.5 D5:.5 G5:1 A5:.5 G5:.5 D5:1 | E5:3 r:1 |"
    first = theme + "G5:1 E5:.5 G5:.5 A5:1 G5:1 | D5:1.5 B4:.5 D5:2 | C5:1 B4:.5 A4:.5 C5:1 E5:1 | D5:3 r:1"
    second = theme + "G5:1 A5:.5 B5:.5 A5:1 G5:1 | A5:1 F#5:.5 E5:.5 D5:2 | B4:.5 D5:.5 G5:3 | r:4"
    middle = ("B5:1.5 A5:.5 G5:1 E5:1 | E5:2 G5:1 E5:1 | D5:1.5 E5:.5 G5:1 D5:1 | A4:3 r:1 |"
              "B5:1.5 A5:.5 G5:1 B5:1 | C6:1.5 B5:.5 G5:2 | A5:1 G5:.5 E5:.5 G5:1 A5:1 | A5:2 F#5:1 D5:1")
    # The thumb plays the beats, the fingers go in between
    pick = [0, 3, 2, 4, 1, 3, 2, 4]

    arpeggio(song, "guitar", 0, ["G", "Cadd9", "G", "Cadd9"], 4, 43, pick, ring=1.6)
    beat = 16

    for tune, names, more in ((first, verse, 0), (second, answer, 1), (middle, bridge, 2), (None, verse, 1), (first, verse, 3), (second, answer, 3)):
        arpeggio(song, "guitar", beat, names, 4, 40, pick, force=0.36 + 0.015 * more, ring=1.6)

        if tune:
            song.melody("flute", beat, tune, 0.46, legato=0.96)
        else:
            # The guitar has the middle for itself, with a few bells
            song.melody("guitar", beat, "B5:1 G5:1 D5:2 | E5:1 G5:1 D5:2 | D5:1 G5:1 B5:2 | C6:1 B5:1 G5:2 | E5:1 G5:1 C6:2 | B5:1 G5:1 D5:2 | E5:1 G5:1 A5:2 | G5:3 r:1", 0.46)
            song.melody("bells", beat, "r:2 D6:1 G6:1 | r:4 | r:2 G6:1 D6:1 | r:4 | r:2 E6:1 G6:1 | r:4 | r:2 C6:1 E6:1 | D6:4", 0.4)

        if more:
            bass(song, "bass", beat, names, 4, 28, 0.42)

        if more >= 2:
            song.chords("strings", beat, names, 4, 55, count=3, force=0.34)

        beat += 32

    # The clarinet sings below the flute the second time
    song.melody("clarinet", 144, "B4:4 | G4:4 | D5:2 B4:2 | C5:4 | E5:4 | B4:4 | A4:2 C5:2 | A4:3 r:1", 0.38)
    song.melody("clarinet", 176, "B4:4 | G4:4 | D5:2 B4:2 | C5:4 | E5:2 C5:2 | A4:4 | B4:4 | r:4", 0.38)
    song.slow(beat, beat + 12, 0.3)
    arpeggio(song, "guitar", beat, ["Cadd9", "G/B", "Am7"], 4, 40, pick, force=0.32, ring=1.6)
    song.melody("flute", beat, "E5:2 D5:2 | B4:4 | C5:2 E5:2 | D5:5", 0.4)

    for index, note in enumerate(("G2", "D3", "G3", "B3", "D4", "G4")):
        song.note("guitar", beat + 12 + index * 0.07, 6, note, 0.36)

    song.melody("bells", beat + 13, "B5:1 D6:1 G6:3", 0.34)
    return song, beat + 18


def town_lanterns():
    """A slow waltz for a celesta, for the old town when the lanterns are lit."""
    song = Song(92, 3)
    song.track("celesta", CELESTA, gain=-1, pan=0.1, room=0.5, high=1800)
    song.track("harp", HARP, gain=-6, pan=-0.3, room=0.45)
    song.track("strings", SLOW_STRINGS, gain=-7, pan=0.05, room=0.6, low=130, high=4500)
    song.track("clarinet", CLARINET, gain=-4, pan=0.3, room=0.5, high=4500)
    song.track("low", CELLO, gain=-6, pan=-0.05, room=0.4, high=2200)
    song.track("box", MUSIC_BOX, gain=-12, pan=-0.4, room=0.6, high=3000)

    verse = ["F", "C/E", "Dm7", "Am", "Bb", "F/A", "Gm7", "C7sus", "F", "C/E", "Dm7", "Am", "Bb", "C7", "F", "F"]
    bridge = ["Dm", "C", "Bb", "F/A", "Gm7", "Dm", "Ebmaj7", "C"] * 2
    tune = ("A5:2 C6:1 | G5:2 E5:1 | F5:1 A5:1 D6:1 | C6:2 A5:1 | D6:1 C6:1 Bb5:1 | A5:2 F5:1 | G5:1 A5:1 Bb5:1 | G5:3 |"
            "A5:2 C6:1 | G5:1 C6:1 E6:1 | F6:1.5 E6:.5 D6:1 | C6:2 A5:1 | D6:1 C6:1 Bb5:1 | G5:1 A5:1 Bb5:1 | F5:3 | r:3")
    middle = ("F5:2 E5:1 | E5:1 D5:1 C5:1 | D5:2 F5:1 | C5:3 | Bb4:1 D5:1 F5:1 | A5:2 F5:1 | G5:1 F5:1 D5:1 | E5:3 |"
              "F5:2 E5:1 | E5:1 D5:1 C5:1 | D5:2 F5:1 | C5:3 | Bb5:2 A5:1 | F5:2 A5:1 | G5:2 F5:1 | E5:1 G5:1 C6:1")
    # One low, two high, the way a waltz goes, with the harp filling in
    waltz = [0, 2, 3, 4, 3, 2]

    arpeggio(song, "harp", 0, ["F", "C/E", "F", "C7sus"], 3, 41, waltz)
    beat = 12

    for part, names in enumerate((verse, bridge, verse, bridge, verse)):
        arpeggio(song, "harp", beat, names, 3, 41, waltz, force=0.35 + (0.03 if part >= 2 else 0))

        if part in (1, 3):
            song.melody("clarinet", beat, middle, 0.42)
            song.chords("strings", beat, names, 3, 53, count=3, force=0.36)
            bass(song, "low", beat, names, 3, 36, 0.4)
        else:
            song.melody("celesta", beat, tune, 0.5, up=-12)

            if part == 4:
                # The music box joins in for the last time round
                song.melody("box", beat, tune, 0.32)

            if part:
                song.chords("strings", beat, names, 3, 53, count=3, force=0.34)
                bass(song, "low", beat, names, 3, 36, 0.4)

        beat += 48

    # Little lights in the second bridge
    song.melody("box", 156, "r:3 | G5:1 C6:1 E6:1 | r:3 | A5:1 C6:1 F6:1 | r:3 | A5:1 D6:1 F6:1 | r:3 | G5:1 C6:1 E6:1 |"
                            "r:3 | G5:1 C6:1 E6:1 | r:3 | A5:1 C6:1 F6:1 | r:3 | A5:1 D6:1 F6:1 | r:3 | r:3", 0.4)
    song.slow(beat - 9, beat, 0.1)
    song.slow(beat, beat + 12, 0.35)
    arpeggio(song, "harp", beat, ["Bb", "F/A", "Gm7", "C7sus"], 3, 41, waltz, force=0.32)
    song.chords("strings", beat, ["Bb", "F/A", "Gm7", "C7sus", "F", "F"], 3, 53, count=3, force=0.32)
    song.melody("celesta", beat, "D6:2 Bb5:1 | A5:3 | Bb5:2 G5:1 | G5:2 F5:1 | F5:3", 0.4, up=-12)

    for index, note in enumerate(("F2", "C3", "F3", "A3", "C4", "G4", "A4", "C5")):
        song.note("harp", beat + 12 + index * 0.16, 6, note, 0.34)

    song.note("box", beat + 15, 3, "F6", 0.3)
    return song, beat + 19


def soft_rain():
    """Almost only a piano, with much room between the notes."""
    song = Song(60, 4)
    song.track("piano", PIANO, gain=0, pan=-0.05, room=0.55, high=4200, loose=0.014)
    song.track("left", PIANO, gain=-6, pan=-0.15, room=0.5, high=3000, loose=0.014)
    song.track("pad", WARM_PAD, gain=-13, room=0.6, low=150, high=2600)
    song.track("strings", SLOW_STRINGS, gain=-12, pan=0.1, room=0.65, low=150, high=4000)
    song.track("vibes", VIBRAPHONE, gain=-9, pan=0.4, room=0.65, high=4500)

    # The melody has the sevenths and ninths, so nothing here gets in its way
    verse = ["Ebadd9", "Ebadd9", "Cm7", "Cm7", "Abadd9", "Abadd9", "Bb7sus", "Bb"]
    bridge = ["Fm7", "Fm7", "Gm7", "Gm7", "Abmaj7", "Abmaj7", "Bb", "Bb7"]
    first = ("r:1 Bb4:1 G5:1 F5:1 | Eb5:2 D5:1 Bb4:1 | r:1 G4:1 Eb5:1 D5:1 | Bb4:2 G4:2 |"
             "r:1 C5:1 G5:1 F5:1 | Eb5:2 C5:1 Bb4:1 | r:1 Bb4:1 Eb5:1 F5:1 | D5:3 r:1")
    second = ("r:1 Bb4:1 G5:1 F5:.5 G5:.5 | Bb5:2 G5:1 F5:1 | r:1 G4:1 Eb5:1 D5:.5 Eb5:.5 | G5:2 D5:2 |"
              "r:1 C5:1 G5:1 F5:1 | Eb5:1 F5:1 G5:1 C5:1 | r:1 Bb4:1 Eb5:1 F5:1 | D5:3 r:1")
    middle = ("C5:1 Ab5:1.5 G5:.5 F5:1 | Eb5:2 C5:2 | D5:1 Bb5:1.5 G5:.5 F5:1 | D5:2 Bb4:2 |"
              "C5:1 Eb5:1 G5:1 Bb5:1 | C6:2 Bb5:1 G5:1 | F5:3 G5:1 | Ab5:1 F5:1 D5:2")
    drops = [0, 2, 3, 5, 4, None, 3, None]

    arpeggio(song, "left", 0, ["Ebadd9", "Abadd9"], 4, 39, drops, ring=3.5)
    song.chords("pad", 0, ["Ebadd9", "Abadd9"], 4, 55, force=0.4)
    beat = 8

    for part, (tune, names) in enumerate(((first, verse), (second, verse), (middle, bridge), (second, verse))):
        song.melody("piano", beat, tune, 0.42 + (0.04 if part == 2 else 0), legato=1.3)
        arpeggio(song, "left", beat, names, 4, 36, drops, force=0.32 + (0.03 if part == 2 else 0), ring=3.5)
        song.chords("pad", beat, names, 4, 55, force=0.4)

        if part >= 2:
            song.chords("strings", beat, names, 4, 58, count=3, force=0.34)

        beat += 32

    # Drops after the phrases
    drip = "r:7 Bb5:.5 D6:.5 | r:7 G5:.5 Bb5:.5 | r:7 C6:.5 Eb6:.5 | r:6 F5:.5 Bb5:.5 D6:1"
    song.melody("vibes", 40, drip, 0.36, legato=2)
    song.melody("vibes", 104, drip, 0.36, legato=2)
    song.slow(beat, beat + 8, 0.35)
    arpeggio(song, "left", beat, ["Abadd9", "Bb7sus"], 4, 36, drops, force=0.3, ring=3.5)
    song.chords("pad", beat, ["Abadd9", "Bb7sus", "Ebadd9", "Ebadd9"], 4, 55, force=0.38)
    song.melody("piano", beat, "r:1 C5:1 G5:1 F5:1 | Eb5:2 F5:2 | G5:4", 0.36, legato=1.3)

    for index, note in enumerate(("Eb2", "Bb2", "G3", "Bb3", "F4", "Bb4")):
        song.note("left", beat + 8 + index * 0.2, 7, note, 0.32)

    return song, beat + 16


def deep_roots():
    """For the mine: a kalimba that keeps going like dripping water, a cello and a warm dark below."""
    song = Song(76, 5)
    song.track("kalimba", KALIMBA, gain=-6, pan=0.25, room=0.5, high=5000)
    song.track("marimba", MARIMBA, gain=-7, pan=-0.3, room=0.45, high=4000)
    song.track("cello", CELLO, gain=-3, pan=-0.05, room=0.55, high=3500)
    song.track("pad", WARM_PAD, gain=-8, room=0.6, low=90, high=2200)
    song.track("choir", CHOIR, gain=-14, pan=0.05, room=0.8, low=180, high=3000)
    song.track("horn", HORN, gain=-7, pan=0.2, room=0.7, high=2500)
    song.track("bass", BASS, gain=-4, room=0.15, high=900)
    song.track("drops", CELESTA, gain=-13, pan=-0.5, room=0.8, high=6000)

    verse = ["Em7", "Cmaj7", "G", "Dadd9"]
    bridge = ["Am7", "Em7/G", "Cmaj7", "Dsus"]
    # Notes that fit every chord of the verse, but for the G over the D
    water = ["E4", "B4", "G4", "D5", "B4", "E5", "D5", "B4", "E4", "B4", "A4", "D5", "B4", "G4", "D5", "A4"]
    above = ["E4", "A4", "G4", "D5", "A4", "E5", "D5", "A4", "E4", "G4", "A4", "D5", "A4", "G4", "D5", "G4"]
    tune = "B3:3 D4:1 | E4:4 | G4:3 E4:1 | D4:4 | B3:3 D4:1 | G4:2 F#4:1 D4:1 | A4:3 F#4:1 | E4:4"
    reply = "B3:3 D4:1 | E4:4 | G4:3 A4:1 | B4:4 | D5:3 B4:1 | G4:2 A4:1 B4:1 | A4:3 F#4:1 | E4:3 r:1"
    middle = "E4:3 G4:1 | A4:4 | B4:3 G4:1 | E4:4 | E4:2 G4:2 | B4:4 | A4:3 G4:1 | D4:4"

    def drip(beat, bars, notes, force, names=("Em7",)):
        for index in range(bars * 8):
            # Every now and then a drop is missing
            if index % 16 not in (7, 13):
                over_d = names[index // 16 % len(names)] == "Dadd9" and notes[index % 16] == "G4"
                song.note("kalimba", beat + index / 2, 1.5, "F#4" if over_d else notes[index % 16], force + (0.06 if index % 8 == 0 else 0))

    drip(0, 8, water, 0.36)
    song.chords("pad", 0, ["Em7", "Cmaj7"], 16, 52, count=3, force=0.4)
    beat = 32

    for part, (melody, names, notes) in enumerate(((tune, verse, water), (reply, verse, water), (middle, bridge, above), (None, verse, water), (tune, verse, water), (reply, verse, water))):
        drip(beat, 8, notes, 0.38, names)
        song.chords("pad", beat, names, 8, 52, count=3, force=0.42)
        bass(song, "bass", beat, names, 8, 28, 0.4)

        if part == 2:
            song.melody("horn", beat, melody, 0.42)
        elif melody:
            song.melody("cello", beat, melody, 0.46)

        if part in (1, 4, 5):
            arpeggio(song, "marimba", beat, [name for name in names for _ in range(2)], 4, 40, [0, None, None, 2, None, 3, None, None], force=0.36, ring=1)

        if part >= 2:
            song.chords("choir", beat, names, 8, 57, count=3, force=0.36)

        if part in (3, 5):
            song.melody("drops", beat, "r:2 B5:1 E6:1 | r:4 | r:2 G5:1 B5:1 | r:4 | r:2 D6:1 G6:1 | r:4 | r:2 A5:1 D6:1 | r:4", 0.38, legato=2)

        beat += 32

    drip(beat, 4, water, 0.32)
    song.slow(beat + 8, beat + 16, 0.3)
    song.chords("pad", beat, ["Em7", "Cmaj7", "Em7"], 8, 52, count=3, force=0.38)
    song.melody("cello", beat, "B3:3 D4:1 | E4:4 | G4:3 E4:1 | D4:4 | E4:7", 0.4)

    for note in ("E2", "B2"):
        song.note("bass", beat + 16, 7, note, 0.36)

    song.melody("drops", beat + 17, "E5:1 B5:1 E6:4", 0.32, legato=2)
    return song, beat + 24


ALL = {"world_tree": world_tree, "mossy_path": mossy_path, "town_lanterns": town_lanterns, "soft_rain": soft_rain, "deep_roots": deep_roots}
