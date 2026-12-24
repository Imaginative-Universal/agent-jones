"""Builds the key viewer's four sounds (app/src/main/assets/audio/esper). Run: python -I tools/sfx/esper/build.py

Each is synthesised here from sines, to numbers measured off a reference clip the owner chose (reference/, kept out of
git; nothing of the clip itself is used): pitches, lengths and pulse patterns. See AGENTS.md.
  scan      the room scan (the ping while searching; the reference at 2.5 to 4.3 s): three notes held together
            (1.8, 2.7, 3.6 kHz), chopped about 27 times a second for 1.55 s, a short gap, then 0.25 s held clean
  pass      the second pass, as the viewer opens on a possible object (the reference at 5 to 6 s): five 95 ms bursts
            at 5.36 kHz, 205 ms apart
  zoom_click_1..4  one step of the zoom: a camera shutter taking pictures quickly (the owner's words; the reference
            from 9 s on has a clack every 240 ms with lighter ticks between). A sharp click, a heavier one 30 ms
            later, both noise shaped to the measured spectrum (1.2 to 5 kHz, strongest near 2.5 to 3 kHz) with a
            short metallic ring at 1.7 and 3.1 kHz, then one or two fainter ticks near 4.8 kHz before the next.
            Four of them, the ticks placed differently in each; the game plays one per step, 250 ms apart
  identify  the thing is named: 504 and 641 Hz together, five pulses of 80 ms, 180 ms apart
"""
import os, subprocess, wave
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "..", "..", "app", "src", "main", "assets", "audio", "esper")
SR = 44100
TAU = 2 * np.pi

def edges(n, a=0.004, b=0.004):
    e = np.ones(n); na = int(SR * a); nb = int(SR * b)
    e[:na] = np.linspace(0, 1, na); e[-nb:] = np.linspace(1, 0, nb)
    return e

def smooth(x, seconds):
    k = max(1, int(SR * seconds)); return np.convolve(x, np.ones(k) / k, mode="same")

def save(name, x, peak_db, ogg=True):
    x = x * (10 ** (peak_db / 20) / np.max(np.abs(x)))
    path = os.path.join(OUT, name + ".wav")
    w = wave.open(path, "wb"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes((x * 32767).astype(np.int16).tobytes()); w.close()
    if ogg:
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", path, "-c:a", "libvorbis", "-q:a", "7", os.path.join(OUT, name + ".ogg")], check=True)
        os.remove(path)
    print("%-10s %.2f s" % (name, len(x) / SR))

os.makedirs(OUT, exist_ok=True)
for old in os.listdir(OUT): os.remove(os.path.join(OUT, old))

# 1. The room scan.
def chord(n):
    t = np.arange(n) / SR
    return 0.45 * np.sin(TAU * 1808 * t) + 1.0 * np.sin(TAU * 2708 * t + 0.4) + 0.7 * np.sin(TAU * 3608 * t + 1.3)
rnd = np.random.default_rng(1982)
slot = int(SR / 27); slots = int(1.55 * 27)
gate = np.repeat(np.where(rnd.random(slots) < 0.78, 1.0, 0.12), slot)
half = np.tile(np.concatenate([np.ones(int(slot * 0.62)), np.full(slot - int(slot * 0.62), 0.2)]), slots)   # each slot: on, then a dip
body = chord(len(gate)) * smooth(gate * half, 0.003) * edges(len(gate))
tail = chord(int(SR * 0.25)) * edges(int(SR * 0.25), 0.004, 0.02)
save("scan", np.concatenate([body, np.zeros(int(SR * 0.1)), tail]), -8, ogg=False)   # a WAV: the spatial player takes a file path

# 2. The second pass.
n = int(SR * 0.095); t = np.arange(n) / SR
burst = (np.sin(TAU * 5357 * t) + 0.3 * np.sin(TAU * 7380 * t)) * (1 - 0.35 * (0.5 + 0.5 * np.sin(TAU * 30 * t))) * edges(n, 0.004, 0.008)
rest = np.zeros(int(SR * 0.205) - n)
save("pass", np.concatenate([np.concatenate([burst, rest]) for _ in range(5)])[: 4 * int(SR * 0.205) + n], -10)

# 3. One step of the zoom: a clack, and lighter ticks after it.
# The clack's spectrum as measured, dB in 250 Hz bands from 250 Hz up.
CLACK = [-5, -9, -9, -10, -6, -2, -3, -5, 0, -2, -1, -2, -3, -4, -5, -8, -3, -5, -3, -7, -10, -13, -11, -11, -12, -12, -14,
         -16, -15, -17, -17, -17, -21, -19, -20]
def shaped(rnd, n, gain_db):
    """Noise with the spectrum [gain_db] gives (a function of Hz)."""
    sp = np.fft.rfft(rnd.standard_normal(n)); fr = np.fft.rfftfreq(n, 1 / SR)
    y = np.fft.irfft(sp * 10 ** (gain_db(fr) / 20), n); return y / np.max(np.abs(y))
def clack_db(fr):
    # Nothing under 1.1 kHz: what the clip has down there is the room, not the mechanism.
    return np.where(fr < 1100, -40, np.interp(fr, 375 + 250 * np.arange(len(CLACK)), CLACK, right=-30))
def tick_db(fr):
    return -((fr - 4800) / 420) ** 2 * 6 - np.where(fr < 3000, 20, 0)          # a narrow knock near 4.8 kHz
def hit(rnd, length, tau, db):
    n = int(SR * length); t = np.arange(n) / SR
    return shaped(rnd, n, db) * np.exp(-t / tau) * np.clip(t / 0.0004, 0, 1)
for i, ticks in enumerate([[0.110], [0.140], [0.100, 0.170], [0.125]]):
    r = np.random.default_rng(200 + i)
    out = np.zeros(int(SR * 0.215))
    # A camera shutter firing: it opens with a sharp click and shuts about 30 ms later with a heavier one, and the
    # metal rings briefly at the two pitches the clip's clacks are strongest at (1.7 and 3.1 kHz).
    def ring(length, f1, f2, tau):
        t = np.arange(int(SR * length)) / SR
        return (np.sin(TAU * f1 * t) + 0.8 * np.sin(TAU * f2 * t + 1.0)) * np.exp(-t / tau)
    a = hit(r, 0.025, 0.005, clack_db) + 0.5 * ring(0.025, 3150 * r.uniform(0.97, 1.03), 4300, 0.004)
    out[:len(a)] += 0.75 * a
    b = hit(r, 0.045, 0.010, clack_db) + 0.6 * ring(0.045, 1720 * r.uniform(0.97, 1.03), 3100 * r.uniform(0.97, 1.03), 0.008)
    o = int(SR * r.uniform(0.028, 0.034)); out[o:o + len(b)] += b
    for at in ticks:
        k = hit(r, 0.028, 0.007, tick_db); o = int(SR * at); out[o:o + len(k)] += r.uniform(0.3, 0.5) * k
    save("zoom_click_%d" % (i + 1), out * edges(len(out), 0.0005, 0.01), -5)

# 4. The thing is named.
on = int(SR * 0.08); off = int(SR * 0.10); t = np.arange(on) / SR
pulse = (np.sin(TAU * 504 * t) + 0.7 * np.sin(TAU * 641 * t) + 0.16 * np.sin(TAU * 891 * t) + 0.14 * np.sin(TAU * 1037 * t)) * edges(on, 0.005, 0.008)
save("identify", np.concatenate([np.concatenate([pulse, np.zeros(off)]) for _ in range(5)])[: 5 * on + 4 * off], -6)
