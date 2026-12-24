"""Builds the network's static (chapter 6, the shock balls): app/src/main/assets/audio/static/*.wav.
Run: python -I tools/sfx/static/build.py

Third pass (18 Dec; the owner asked for more effort on these sounds). The design of the second pass stands (AGENTS.md,
"Phantom touch, second pass"): a crack and a spit of crackle at the fingertip on contact, a buzz pulsed 30 times a
second while the finger is in, a crackle bed that follows the rub, a release snap, the neck thump. What changes is the
material: the crackle, sizzle and grains were noise made in code and sounded it. They are now cut from recordings of
real-sounding electricity generated with ComfyUI (sfx_from_text_medium_base, Stable Audio 3, reprompt off; raw/ keeps
the takes, the prompts are in PROMPTS below). The pulsed 110 Hz buzz stays synthesised (its rhythm is the point) with a
plasma ball's hum under it, and the neck thump stays in Sfx.kt.

Out (mono, 44.1 kHz, 16 bit; the spatial player wants WAV paths), the same names and counts Sfx.kt makes in code when
these are missing:
  grain_0_0..3   tick: a single doorknob-sized snap, 40-90 ms            (raw/ticks_1)
  grain_1_0..2   snap: a crack and a short fierce crackle, ~0.2 s         (raw/stun_1)
  grain_2_0..1   discharge: a loud arc, ~0.7 s                            (raw/zaps_1)
  grain_3_0..2   the arc snapping on the way out: the tiniest ticks, 60 ms (raw/ticks_1, high-passed)
  buzz_pulse, buzz_pulse_harsh, sizzle, sizzle_harsh   seamless 2 s loops
Also preview.wav (not in the game): each grain, then 3 s of each loop, for listening.
"""
import os, subprocess, wave
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
RAW = os.path.join(HERE, "raw")
OUT = os.path.join(HERE, "..", "..", "..", "app", "src", "main", "assets", "audio", "static")
SR = 44100
TAU = 2 * np.pi

PROMPTS = {
    "ticks_1": "a few separate static shocks from touching a doorknob, each a single tiny sharp electric snap with a "
               "little crackle, one every second with total silence between, extremely close microphone, dry",
    "stun_1": "separate electric shock discharges from a stun device: a loud crack, a short fierce crackling electric "
              "buzz for half a second, then silence, repeated four times, close-up, dry",
    "zaps_1": "close-up high voltage electric arc zaps, short violent electrical discharges with a buzzing crackle tail, "
              "isolated with silence between each zap, dry studio recording, no reverb",
    "sizzle_1": "continuous crackling sizzle of a small high-voltage electric arc at a fingertip, tesla coil plasma, "
                "dense fizzing sparks, close-up, dry, steady and constant",
    "harsh_1": "harsh loud buzzing high voltage electrical arc, jacob's ladder, violent sizzling crackle over a raw mains "
               "hum, close-up, dry, steady and constant",
    "plasma_1": "electric plasma ball humming with a pulsing electrical buzz and faint crackle, a finger touching the "
                "glass, close-up, dry, steady and constant",
}

def load(name):
    b = subprocess.run(["ffmpeg", "-v", "error", "-i", os.path.join(RAW, name + ".mp3"), "-ac", "1", "-ar", str(SR),
                        "-f", "f32le", "-"], capture_output=True, check=True).stdout
    return np.frombuffer(b, np.float32).astype(np.float64)

def band(x, lo, hi=16000):
    X = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1 / SR)
    g = np.clip((f - lo * 0.6) / (lo * 0.4), 0, 1) * np.clip((hi * 1.25 - f) / (hi * 0.25), 0, 1)
    return np.fft.irfft(X * g, len(x))

def events(x, floor_db=-28):
    """(start, end) sample spans of the loud events, from 1 ms before each onset (the crack must come at once)."""
    h = int(SR * 0.005); e = np.array([np.sqrt(np.mean(x[i:i + h] ** 2)) for i in range(0, len(x) - h, h)]) + 1e-9
    on = 20 * np.log10(e / e.max()) > floor_db
    out = []; i = 0
    while i < len(on):
        if on[i]:
            j = i
            while j < len(on) and on[j:j + 8].any(): j += 1
            out.append((max(0, i * h - SR // 1000), min(len(x), j * h))); i = j
        else: i += 1
    return out

def cut(x, span, seconds, fade=0.03):
    a, b = span; y = x[a:min(b, a + int(SR * seconds))].copy()
    na = int(SR * 0.001); y[:na] *= np.linspace(0, 1, na)
    nf = min(len(y) // 2, int(SR * fade)); y[-nf:] *= np.linspace(1, 0, nf) ** 2
    return y

def peak(x, db): return x * (10 ** (db / 20) / (np.max(np.abs(x)) + 1e-9))

def pulse_buzz(n, harmonics=6):
    t = np.arange(n) / SR
    h = sum(np.sin(TAU * 110 * k * t) / k for k in range(1, harmonics + 1))
    return h * (0.5 + 0.5 * np.sin(TAU * 30 * t)) ** 3

def pick(x, spans, seconds, count, min_len, fade):
    """The [count] loudest events at least [min_len] long, each cut to [seconds]."""
    good = [s for s in spans if (s[1] - s[0]) >= SR * min_len]
    good.sort(key=lambda s: -np.max(np.abs(x[s[0]:s[1]])))
    return [cut(x, s, seconds, fade) for s in good[:count]]

def loop(x, seconds, start, xfade=0.25):
    """A seamless loop of [seconds] from [start]: what follows the end crossfades (equal power) into the start."""
    n = int(SR * seconds); m = int(SR * xfade); a = int(SR * start)
    y = x[a:a + n].copy(); t = np.linspace(0, np.pi / 2, m)
    y[:m] = x[a:a + m] * np.sin(t) + x[a + n:a + n + m] * np.cos(t)
    return y

def write(name, x):
    os.makedirs(OUT, exist_ok=True)
    w = wave.open(os.path.join(OUT, name + ".wav"), "wb"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes((np.clip(x, -1, 1) * 32000).astype(np.int16).tobytes()); w.close()
    print("%-18s %.3f s" % (name, len(x) / SR))
    return x

def main():
    out = {}
    ticks = band(load("ticks_1"), 900); stun = band(load("stun_1"), 160); zaps = band(load("zaps_1"), 120)
    # Tick: the snap itself, a little crackle after it.
    for k, g in enumerate(pick(ticks, events(ticks, -30), 0.09, 4, 0.01, 0.025)):
        out["grain_0_%d" % k] = peak(g, -2)
    # Snap: the stun's bursts with the contact's pulse faintly under them, so the touch and the hold agree.
    for k, g in enumerate(pick(stun, events(stun, -20), 0.24, 3, 0.12, 0.06)):
        t = np.arange(len(g)) / SR
        out["grain_1_%d" % k] = peak(peak(g, -1) + 0.18 * pulse_buzz(len(g)) * np.exp(-t * 12), -1)
    # Discharge: a long arc, the pulse under it dying away.
    for k, g in enumerate(pick(zaps, events(zaps, -22), 0.7, 2, 0.25, 0.2)):
        t = np.arange(len(g)) / SR
        out["grain_2_%d" % k] = peak(peak(g, -1) + 0.22 * pulse_buzz(len(g)) * np.exp(-t * 4), -1)
    # Release: the thinnest ticks, high-passed hard, very short.
    thin = band(load("ticks_1"), 2500)
    for k, g in enumerate(pick(thin, events(thin, -30), 0.06, 3, 0.005, 0.02)):
        out["grain_3_%d" % k] = peak(g, -3)

    # Loops. The buzz: the pulsed 110 Hz harmonics (8, so small speakers carry the low pitch) with a 60 Hz body, as
    # before, over a plasma ball's hum (high-passed; its crackle is what makes it sound like a real ball).
    n = 2 * SR; t = np.arange(n) / SR
    plasma = band(load("plasma_1"), 300)
    hum = loop(plasma, 2.0, 1.0); hum = hum / np.sqrt(np.mean(hum ** 2))
    synth = 0.5 * pulse_buzz(n, 8) + 0.3 * np.sin(TAU * 60 * t) * (0.15 + 0.85 * (0.5 + 0.5 * np.sin(TAU * 30 * t)) ** 3)
    synth = synth / np.sqrt(np.mean(synth ** 2))
    out["buzz_pulse"] = peak(synth + 0.45 * hum, -2)
    # The guarded ball's: the old harsh recipe (a clipped 30 Hz push, a 120 Hz square, a beating pair, pulsed 40 times
    # a second, juddering 13), every partial a whole number of cycles in 2 s, over the harsh arc's raw hum.
    push = np.clip(1.4 * np.sin(TAU * 30 * t) + 0.5 * np.sin(TAU * 60 * t), -0.55, 0.55)
    square = np.sign(np.sin(TAU * 120 * t)); beat = 0.5 * (np.sin(TAU * 147 * t) + np.sin(TAU * 151 * t))
    harsh = (0.5 * push + 0.2 * square + 0.25 * beat) * (0.2 + 0.8 * (0.5 + 0.5 * np.sin(TAU * 40 * t)) ** 2) * (0.55 + 0.45 * np.abs(np.sin(TAU * 13 * t)))
    harsh = harsh / np.sqrt(np.mean(harsh ** 2))
    arc = band(load("harsh_1"), 200); arc_l = loop(arc, 2.0, 2.0); arc_l = arc_l / np.sqrt(np.mean(arc_l ** 2))
    out["buzz_pulse_harsh"] = peak(harsh + 0.55 * arc_l, -1)
    # The sizzle beds: the arcs themselves, steady.
    out["sizzle"] = peak(loop(band(load("sizzle_1"), 600), 2.0, 3.0), -3)
    out["sizzle_harsh"] = peak(loop(arc, 2.0, 5.0), -2)

    for name in sorted(out): write(name, out[name])
    gap = np.zeros(int(SR * 0.5)); prev = []
    for name in sorted(out):
        prev += ([np.tile(out[name], 2)[:3 * SR]] if not name.startswith("grain") else [out[name]]) + [gap]
    w = wave.open(os.path.join(HERE, "preview.wav"), "wb"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes((np.clip(np.concatenate(prev), -1, 1) * 32000).astype(np.int16).tobytes()); w.close()

if __name__ == "__main__":
    main()
