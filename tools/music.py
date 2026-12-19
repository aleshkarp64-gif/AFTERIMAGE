"""Original AFTERIMAGE scores. Run with Python 3 + NumPy to rebuild the bundled WAV loops.
The Windows game needs only the finished audio. Durations and offsets are in beats.
"""
from pathlib import Path
import wave
import numpy as np

RATE = 22050
OUT = Path(__file__).resolve().parents[1] / "resources" / "music"
TAU = 2 * np.pi
sin, exp = np.sin, np.exp


def pitch(name):
    return 12 * (int(name[-1]) + 1) + "C D EF G A B".index(name[0]) + ("#" in name)


def envelope(t, attack, body, release):
    return np.minimum(1, t / attack) * np.clip((body + release - t) / release, 0, 1) ** 2


class Score:
    def __init__(self, name, tempo, bars, seed):
        self.name = name
        self.beat = 60 / tempo
        self.size = round(4 * bars * self.beat * RATE)
        self.dry = np.zeros(self.size)
        self.send = np.zeros(self.size)
        self.rng = np.random.default_rng(seed)

    def put(self, beat, data, gain, wet):
        # Fold the tails into the first bar so that reverb and long notes survive the loop.
        start = round(beat * self.beat * RATE) % self.size
        stop = min(len(data), self.size - start)
        for track, level in [(self.dry, gain), (self.send, wet * gain)]:
            if not level:
                continue
            track[start:start + stop] += level * data[:stop]
            track[:len(data) - stop] += level * data[stop:]

    def note(self, voice, beat, key, length, level, wet=.24):
        key = pitch(key) if isinstance(key, str) else key
        hz = 440 * 2 ** ((key - 69) / 12)
        body = length * self.beat
        attack, release = {
            "pad": (.42, 1.45), "bass": (.009, .065), "keys": (.007, .45),
            "mallet": (.005, .28), "pulse": (.005, .055), "glass": (.014, 1.7),
            "flute": (.058, .3), "iron": (.003, .48), "drive": (.009, .09)
        }[voice]
        t = np.arange(round((body + release) * RATE)) / RATE
        p = TAU * hz * t
        if voice == "pad":
            slow = .28 * sin(TAU * .335 * t + key)
            v = .48 * sin(p + slow) + .26 * sin(p * 1.003) + .26 * sin(.997 * p)
            v += .19 * sin(2 * p - slow) + .08 * sin(3 * p + slow)
            v *= 1 + .12 * sin(TAU * .47 * t + key)
        elif voice == "keys":
            v = sin(p + 1.32 * sin(2 * p) * exp(-8 * t)) * exp(-1.65 * t)
            v += .25 * sin(2.002 * p) * exp(-4 * t) + .06 * sin(p * 5) * exp(-12 * t)
        elif voice == "mallet":
            v = sin(p + .09 * sin(2 * p)) * exp(-4 * t)
            v += .23 * sin(3.99 * p) * exp(-11 * t) + .11 * sin(p * 6.02) * exp(-28 * t)
        elif voice == "glass":
            v = (.56 * sin(p) + .44 * sin(1.0028 * p)) * exp(-.95 * t)
            v += (.27 * sin(2.003 * p) + .13 * sin(3.007 * p)) * exp(-2 * t)
        elif voice == "flute":
            a = p + .12 * sin(29 * t) * (1 - exp(-4 * t))
            v = (sin(a) + .14 * sin(2 * a) + .1 * sin(3 * a)) * (.82 + .18 * exp(-6 * t))
        elif voice == "pulse":
            a = p + .065 * sin(32 * t)
            v = (sin(a) + .33 * sin(3 * a) + .10 * sin(5 * a) + .09 * sin(7 * a))
            v = (v + .36 * sin(1.005 * p)) * (.49 + .51 * exp(-6 * t))
        elif voice == "iron":
            v = sin(p) * exp(-3 * t) + .41 * sin(2.01 * p) * exp(-7 * t)
            v += (.36 * sin(2.72 * p) + .18 * sin(5.41 * p)) * exp(-13 * t)
        else:
            a = p + .25 * exp(-45 * t)
            v = sin(a) + .34 * sin(2 * a) + .16 * sin(3 * a)
            if voice == "drive":
                v = np.tanh(1.75 * v + .25 * sin(4 * a)) + .20 * sin(2.004 * a)
            v *= .74 + .26 * exp(-7 * t)
        self.put(beat, v * envelope(t, attack, body, release), level, wet)

    def hit(self, kind, beat, gain):
        seconds = {"kick": .34, "tom": .47, "snare": .22, "hat": .083, "open": .27, "clang": .6}[kind]
        t = np.arange(round(RATE * seconds)) / RATE
        noise = self.rng.normal(size=len(t))
        hiss = np.diff(noise, prepend=0) * .44
        if kind in ("kick", "tom"):
            base = 55 if kind == "kick" else 98
            p = TAU * (base * t + 2.9 * (1 - exp(-42 * t)))
            v = (sin(p) + .21 * sin(2 * p)) * exp(-10 * t) + .21 * noise * exp(-180 * t)
        elif kind == "snare":
            v = sin(1120 * t - 1.4 * exp(-65 * t)) * exp(-27 * t) + .45 * noise * exp(-20 * t)
        elif kind == "clang":
            p = TAU * 146.83 * t
            v = .65 * sin(2 * p) + .42 * sin(3.01 * p) + .33 * sin(6.77 * p) + .2 * sin(11.83 * p)
            v = v * exp(-9 * t) + .45 * noise * exp(-54 * t)
        else:
            v = hiss * exp(-6.5 * t / seconds)
        self.put(beat, v * envelope(t, .0018, seconds - .025, .025), gain, .04 if kind == "kick" else .32)

    def phrase(self, voice, start, phrase, gain, wet=.35):
        # Tokens like "A4:1.5" specify note and length. A dash is a rest.
        at = 0
        for token in phrase.split():
            name, beats = token.split(":") if ":" in token else (token, ".5")
            length = float(beats)
            if name != "-":
                self.note(voice, start + at, name, length * .87, gain * (1 if at % 1 == 0 else .82), wet)
            at += length
        assert at == 4, (phrase, at)

    def chord(self, voice, start, notes, length, gain, wet=.3):
        for i, key in enumerate(notes):
            self.note(voice, start + .017 * i, key, length, gain, wet)

    def save(self, echo, room, tail, target):
        # A circular convolution keeps the room ambience continuous through the seam.
        size = int(tail * RATE)
        ir = self.rng.normal(size=size) * exp(-5 * np.arange(size) / size)
        ir = np.convolve(ir, [1, 2, 3, 2, 1], mode="same")
        ir *= room / np.linalg.norm(ir)
        response = np.zeros(self.size)
        response[700:700 + size] = ir
        for i in range(1, 5):
            response[round(echo * i * RATE * self.beat)] += .62 ** i
        room_audio = np.fft.irfft(np.fft.rfft(self.send) * np.fft.rfft(response), n=self.size)
        audio = self.dry + room_audio
        audio -= audio.mean()
        audio *= target / np.sqrt(np.mean(audio ** 2))
        samples = np.rint(1850 * np.tanh(audio / 1850)).astype("<i2")
        OUT.mkdir(exist_ok=True)
        with wave.open(str(OUT / (self.name + ".wav")), "wb") as f:
            f.setparams((1, 2, RATE, 0, "NONE", "not compressed"))
            f.writeframes(samples.tobytes())
        print(self.name, round(self.size / RATE, 2), "s, peak", max(abs(samples)),
              "RMS", round(samples.astype(float).std()), "seam", abs(samples[0] - samples[-1]))


def reef():
    # D major, 6ths and 9ths. A wooden mallet answers the electric piano.
    s = Score("reef", 84, 24, 11)
    chords = [
        "D2 F#3 A3 C#4 E4", "A2 E3 G3 B3 C#4", "B2 F#3 A3 C#4 D4", "F#2 E3 A3 C#4 F#4",
        "G2 D3 F#3 A3 B3", "D2 F#3 A3 D4 E4", "E2 G3 B3 D4 F#4", "A2 G3 B3 C#4 E4",
    ]
    tune = [
        "F#4:1 A4 B4 - E5 D5:1", "C#5:1.5 B4 A4:1 -:1",
        "D5:1 F#5 E5 C#5:1 B4 A4", "F#4:1.5 - A4:1 C#5:1",
        "B4 D5 F#5:1 E5:1 D5:1", "A4:1.5 F#4 - A4 B4 D5",
        "E5:1 D5 B4 G4:1 F#4 G4", "A4:1.5 - E4 A4 C#5:1",
    ]
    bridge = [
        "A4:1.5 - F#4 A4 E5:1", "E5:1 C#5 B4 A4:2",
        "F#5:1 - D5 E5 F#5 B4:1", "- F#4 A4 B4 C#5:1.5 -",
        "D5:1 B4 A4 G4:1 - B4", "F#4:1 A4:1 E5:1.5 -",
        "B4:1.5 G4 F#4 E4 G4:1", "E4:1 - A4 B4:1 C#5:1",
    ]
    for bar in range(24):
        b, i = 4 * bar, bar % 8
        root, *ch = map(pitch, chords[i].split())
        s.chord("pad", b - .27, ch, 3.55, .123, .52)
        s.note("bass", b, root, 1.49, .36, .05)
        s.note("bass", b + 2.5, root + 7, .9, .23, .08)
        for j, n in enumerate([0, 2, 1, 3, 2, 0]):
            s.note("keys", b + [.02, .54, 1.5, 2, 2.58, 3.5][j], ch[n], .83, .17, .42)
        s.phrase("flute" if 8 <= bar < 16 else "mallet", b,
                 (bridge if 8 <= bar < 16 else tune)[i], .265 if 8 <= bar < 16 else .53, .67)
        if bar % 2 or bar >= 16:
            for j, n in enumerate([1, 3, 2]):
                s.note("glass", b + 2.25 + j * .55, ch[n] + 12, .38, .09, .83)
        if 3 < bar < 23:
            s.hit("kick", b, .35)
            s.hit("hat", b + 1, .10)
            s.hit("hat", b + 3, .12)
    s.save(.75, .68, 2.2, 314)


def classic():
    # E minor. The bass skips onto the offbeat while the upper line alternates call and response.
    s = Score("classic", 136, 32, 22)
    chords = ["E2 E3 B3 D4 G4", "C2 G3 B3 D4 E4", "G2 G3 B3 D4 G4", "D2 F#3 A3 D4 E4",
              "E2 G3 B3 E4 F#4", "C2 E3 G3 B3 D4", "A2 G3 A3 C4 E4", "B2 F#3 A3 B3 D#4"]
    riff = [
        "E5:1 B4 D5 E5 G5 - E5", "D5 E5 G4:1 - B4 D5:1",
        "B4:1 - A4 B4 D5 G5 F#5", "E5 D5 A4:1 F#4:1 - D5",
        "E5 B4 - D5 E5 F#5 G5:1", "B5:1 G5 E5 D5:1 E5:1",
        "A4 C5 E5:1 - E5 D5 C5", "B4:1.5 - A4 B4 D#5:1",
    ]
    answer = [
        "B4:1.5 G4 - B4 E5:1", "C5:1 B4 G4 E4:1 - E4",
        "G4 A4 B4:1 D5:1.5 -", "A4:1 - F#4 A4 D5 E5 F#5",
        "G5:1.5 E5 B4:1 G4:1", "C5:1 - D5 E5:1.5 -",
        "E5:1 C5 A4 - G4 A4 C5", "B4:1 - F#4 D#4:1 B4:1",
    ]
    for bar in range(32):
        b, i = 4 * bar, bar % 8
        root, *ch = map(pitch, chords[i].split())
        drop = 16 <= bar < 20
        for j, offset in enumerate([0, .5, .75, 1.5, 2, 2.75, 3.5]):
            if drop and j not in (0, 3, 5):
                continue
            s.note("bass", b + offset, root + [0, 12, 0, 7, 0, 12, 7][j], .22 if j in (1, 2) else .41,
                   .42 if j in (0, 4) else .31, .04)
        s.phrase("keys" if drop else "pulse", b, (riff if bar // 8 in (0, 3) else answer)[i], .32, .35)
        for j, index in enumerate([0, 1, 2, 1, 3, 1, 2, 1]):
            s.note("pulse", b + j * .5 + .24, ch[index], .19, .165, .26)
        if bar >= 8:
            s.chord("pad", b - .22, ch[1:], 3.75, .095)
        if drop:
            s.hit("kick", b, .51)
            continue
        for t in ([0, 1.5, 2, 2.75] if i % 2 else [0, .75, 2, 3.5]):
            s.hit("kick", b + t, .76)
        for t in [1, 3]:
            s.hit("snare", b + t, .44)
        for j in range(8):
            s.hit("open" if j == 5 else "hat", b + j * .5, .18 if j % 2 else .09)
        if i == 7:
            for j in range(3):
                s.hit("snare", b + 3.25 + j * .25, .21 + j * .07)
    s.save(.75, .32, 1.12, 347)


def forge():
    # D minor. Alternating 3 + 3 + 2 bass accents and an answering struck-metal melody.
    s = Score("forge", 106, 24, 33)
    chords = ["D2 A2 D3 F3 A3", "D2 A2 C3 F3 A3", "A#1 F3 A3 C4 D4", "C2 G2 C3 E3 G3",
              "D2 A2 D3 F3 A3", "F2 C3 F3 A3 C4", "G2 D3 G3 A#3 D4", "A1 E3 A3 C#4 E4"]
    tune = [
        "D4:1.5 A3 D4 F4 A4:1", "- C4 D4 A3 F4:1 D4:1",
        "F4:1.5 D4 C4:1 A3:1", "G3 C4 E4:1 G4:1 - E4",
        "D4 F4 A4:1 - C5 A4 F4", "C4:1 F4 A4 C5:1.5 -",
        "A#4:1 G4 D4 G4 F4 D4:1", "E4:1.5 C#4 A3:1 - C#4",
    ]
    low = [
        "D3:1 A3:1 - F3 D3:1", "D3:1 F3:1 C4 A3 F3 D3",
        "A#3:1.5 F3 D3:2", "G3:1 - C4 E4:1 G3:1",
        "F3:1 D3:1 - F3 A3 C4", "A3:1.5 - C4:1 F3:1",
        "G3 D4 A#3:1 A3:1 G3:1", "A3:1 - E4 C#4:1 A3:1",
    ]
    for bar in range(24):
        b, i = 4 * bar, bar % 8
        root, *ch = map(pitch, chords[i].split())
        for j, offset in enumerate([0, .75, 1.5, 2.25, 3, 3.5]):
            s.note("drive", b + offset, root + [0, 12, 0, 7, 12, 0][j], .48 if j % 2 == 0 else .21,
                   .35 if j % 2 == 0 else .22, .08)
        s.chord("pad", b - .25, ch, 3.5, .105, .32)
        s.phrase("iron", b, (low if 8 <= bar < 16 else tune)[i], .45, .37)
        if bar >= 16:
            s.phrase("pulse", b, low[i], .17, .18)
        for t in [0, 1.5, 3]:
            s.hit("kick", b + t, .83)
        s.hit("tom", b + .75, .34)
        s.hit("clang", b + 2, .35 if i % 2 == 0 else .24)
        if not 8 <= bar < 12:
            for j in range(4):
                s.hit("hat", b + .5 + j, .16 if j % 2 else .1)
            s.hit("snare", b + 2, .43)
        if i in (3, 7):
            for j in range(3):
                s.hit("tom", b + 3.25 + j * .25, .32 + .09 * j)
    s.save(.5, .46, 1.65, 339)


def orbit():
    # A spacious melody in F# minor with upper-register chimes orbiting the sustained chords.
    s = Score("orbit", 72, 20, 44)
    chords = ["F#2 C#3 A3 C#4 E4 G#4", "D2 A2 F#3 A3 C#4 E4", "A2 E3 A3 B3 C#4 E4",
              "E2 B2 G#3 B3 E4 F#4", "B2 F#3 A3 C#4 D4 F#4", "D2 A2 F#3 A3 C#4 E4",
              "F#2 C#3 G#3 A3 C#4 E4", "E2 B2 G#3 B3 E4 F#4"]
    tune = [
        "C#5:1.5 E5 G#5:2", "-:1 F#5:1 E5 C#5 A4:1",
        "B4:1.5 C#5 E5:1.5 -", "G#4:1 B4:1 F#4:2",
        "A4:1 D5:1 - C#5 F#5:1", "E5:2 - A4 C#5 D5",
        "C#5:1 - G#4 A4:2", "B4:2 -:1 E4 F#4",
    ]
    second = [
        "- A4 E5:1 C#5:2", "F#4:1.5 A4 D5:2",
        "E5:2 - B4 C#5:1", "F#5:1 E5:1 B4:2",
        "D5:1.5 - C#5:1 B4:1", "A4:2 - F#4 E4:1",
        "F#4:1 A4:1 G#4:1 C#5:1", "B4:2 -:1 E5:1",
    ]
    for bar in range(20):
        b, i = 4 * bar, bar % 8
        if bar >= 16:
            i = [4, 5, 2, 7][bar - 16]
        root, *ch = map(pitch, chords[i].split())
        s.chord("pad", b - .53, ch, 3.98, .17, .64)
        s.note("pad", b - .36, root, 3.74, .39, .17)
        s.phrase("glass", b, (second if 8 <= bar < 16 else tune)[i], .39, .82)
        if 4 <= bar < 18:
            s.hit("kick", b, .33)
            s.hit("kick", b + 2.5, .21)
            s.note("bass", b + 1.5, root + 12, .69, .19, .25)
        for j, idx in enumerate([1, 3, 4, 2, 3, 1]):
            when = b + (j * 2 + .5) / 3
            s.note("glass", when, ch[idx] + (12 if j < 4 else 0), .52, .112, .86)
        if 8 <= bar < 16:
            s.phrase("flute", b, tune[i], .12, .5)
    s.save(1, .88, 4.2, 305)


def menu_scores():
    # Lighter arrangements for the title screen. Each has a two-part melody in its arena's key.
    themes = [
        ("classic", 112, "pulse", "E2 G3 B3 D4 / C2 G3 B3 E4 / G2 B3 D4 A4 / D2 A3 D4 F#4",
         ["B4:1 E5 - D5:1 G4 B4", "C5:1.5 B4 G4:1 -:1", "B4 D5 - E5 D5:1 B4 A4", "F#4:1 A4 B4 -:1 D5:1"]),
        ("reef", 76, "mallet", "D2 F#3 A3 E4 / B2 F#3 A3 D4 / G2 B3 D4 F#4 / A2 G3 B3 C#4",
         ["F#4:1 A4 D5 -:1 E5:1", "D5:1.5 B4 A4:1 F#4:1", "- G4 B4:1 D5:1 B4 A4", "E4:1.5 A4 C#5:1 -:1"]),
        ("forge", 94, "iron", "D2 A2 D3 F3 / A#1 F3 A3 D4 / G2 A#3 D4 F4 / A1 E3 G3 C#4",
         ["D4:1 - A3 D4:1 F4:1", "A4:1.5 F4 - D4:1 C4", "A#3:1 D4 F4 G4:1 D4:1", "E4:1 - C#4 A3:1.5 -"]),
        ("orbit", 66, "glass", "F#2 A3 C#4 G#4 / D2 A3 C#4 E4 / A2 B3 C#4 E4 / E2 G#3 B3 F#4",
         ["C#5:1.5 G#5:1 - F#5:1", "E5:2 -:1 C#5:1", "A4:1 B4 C#5:1.5 E5:1", "B4:2 - G#4 F#4:1"]),
    ]
    for n, (name, tempo, lead, harmony, tune) in enumerate(themes):
        s = Score("menu-" + name, tempo, 12, 100 + n)
        for bar in range(12):
            b, j = 4 * bar, bar % 4
            root, *ch = map(pitch, harmony.split(" / ")[j].split())
            s.chord("pad", b - .34, ch, 3.58, .094, .46)
            s.note("bass" if n != 3 else "pad", b, root, 1.8 if n != 3 else 3.5, .27, .15)
            for k, idx in enumerate([0, 1, 2, 1, 0, 2]):
                s.note("keys", b + [0, .5, 1.25, 2, 2.75, 3.5][k], ch[idx] + (12 if n == 2 else 0),
                       .47, .18, .48)
            if 4 <= bar < 8:
                for k, idx in enumerate([2, 1, 0, 1]):
                    s.note("flute" if n in (1, 3) else "keys", b + .5 + k, ch[idx] + 12, .67, .16, .55)
            else:
                s.phrase(lead, b, tune[j], [.19, .38, .31, .24][n], .54)
            if n in (0, 2):
                s.hit("kick", b, .37)
                s.hit("hat" if n == 0 else "clang", b + 2, .135)
                s.note("bass", b + 2.75, root + 7, .63, .21, .13)
            if bar >= 8:
                s.note("glass", b + 2.25, ch[1] + 12, .48, .11, .65)
        s.save(.75, .52, 2.4, 255)


def hazards():
    # Mono sound effects, one-shot rather than looped. Fade both edges to zero.
    def write(name, data, peak):
        data *= np.minimum(1, np.arange(len(data)) / 36)
        data[-440:] *= np.linspace(1, 0, 440)
        samples = np.rint(data * peak / np.max(np.abs(data))).astype("<i2")
        with wave.open(str(OUT / (name + ".wav")), "wb") as out:
            out.setparams((1, 2, RATE, 0, "NONE", "not compressed"))
            out.writeframes(samples.tobytes())

    rng = np.random.default_rng(732)
    t = np.arange(round(RATE * .51)) / RATE
    # Bright optical snap, descending pitch with a widening echo.
    phase = TAU * (108*t + 142*(1-exp(-12*t)))
    core = sin(phase + 1.17*sin(1.985*phase)*exp(-9*t)) + .36*sin(2.01*phase)
    beam = core*exp(-6.8*t) + .41*sin(TAU*(62*t+6*(1-exp(-46*t))))*exp(-11*t)
    beam += .16*rng.normal(size=t.size)*exp(-65*t)
    beam[1460:] += .22*beam[:-1460]
    write("laser", beam, 7200)

    # Three offset steel teeth and a low mechanical stop.
    steel = np.zeros_like(t)
    for ix, offset in enumerate([0, .025, .056]):
        u = np.maximum(0, t-offset)
        p = TAU * (613 + ix*83)*u
        steel += (sin(p) + .73*sin(2.712*p) + .52*sin(4.32*p))*exp(-23*u)
        steel += .57*rng.normal(size=t.size)*exp(-45*u)*(u > 0)
    steel += 1.6*sin(TAU*119*np.maximum(0, t-.063))*exp(-24*np.maximum(0, t-.063))
    write("spikes", steel[:round(.32*RATE)], 6750)

    # A short jet of air, pitched up then down, with a watery overtone.
    wind = np.convolve(rng.normal(size=t.size), np.hanning(21)/5, mode="same")
    p = TAU*np.cumsum(120 + 410*exp(-((t-.095)/.071)**2))/RATE
    jet = (.68*wind + .62*sin(p) + .19*sin(2.02*p))*np.minimum(1, t/.062)*exp(-8*t)
    write("dash", jet[:round(.39*RATE)], 6500)


if __name__ == "__main__":
    for score in (classic, reef, forge, orbit):
        score()
    menu_scores()
    hazards()
