"""Builds the hack's window sounds (app/src/main/assets/audio/hack). Run: python -I tools/sfx/hackwin/build.py

The owner found the old ones (a sine swept up for open, down for close, made in Sfx.kt) cartoonish, a "pop". These are
techy: data blips, a glitch, a shimmer, generated with ComfyUI (recipe sfx_from_text_medium_base, Stable Audio 3,
prompts below, reprompt off; negative "music, voice, cartoon, boing, pop, bubble, melody"). raw/ keeps the takes.
Each is cut to its first [length] seconds, faded out, band-limited (180 Hz to 9 kHz: the takes are very bright, and
eight windows open in a row) and normalised. The game picks one at random per window, so a run does not repeat.

  open:  "high-tech hacking interface window opening: a fast burst of tiny digital data blips and a crisp electronic
          shimmer, sci-fi spy thriller computer UI, very short, dry, no reverb" (open_a*)
         "holographic computer display panel snapping open, short glitchy digital transient with a brief rising
          electronic sweep and quantized data chatter, military command center UI sound, dry" (open_b*)
         "secure data link connecting: short modem-like digital handshake chirp, rapid high-pitched telemetry bleeps,
          spy movie surveillance computer, very short, dry" (open_c*)
  close: "computer terminal window closing: a short descending digital glitch and a soft electronic click,
          bit-crushed, hacking interface, very short, dry" (close_*)

Also writes preview.wav (kept out of the game): the old pop, then every new one, 0.6 s apart, for the owner to hear.
"""
import os, subprocess, wave
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "..", "..", "app", "src", "main", "assets", "audio", "hack")
SR = 44100
TAU = 2 * np.pi

# (output name, raw take, length in seconds, peak dB)
PICKS = [
    ("open_1", "open_b1.mp3", 0.28, -5),
    ("open_2", "open_c1.mp3", 0.32, -5),
    ("open_3", "open_a2.mp3", 0.34, -6),
    ("open_4", "open_b2.mp3", 0.34, -6),
    ("close_1", "close_1.mp3", 0.34, -6),
    ("close_2", "close_2.mp3", 0.30, -7),
]

def load(path):
    b = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-ac", "1", "-ar", str(SR), "-f", "f32le", "-"],
                       capture_output=True, check=True).stdout
    return np.frombuffer(b, np.float32).astype(np.float64)

def band(x, lo, hi):
    X = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1 / SR)
    g = np.clip((f - lo * 0.7) / (lo * 0.3), 0, 1) * np.clip((hi * 1.3 - f) / (hi * 0.3), 0, 1)
    return np.fft.irfft(X * g, len(x))

def shape(x, seconds):
    x = x[np.argmax(np.abs(x) > 0.02 * np.max(np.abs(x))):]  # start at the onset
    n = int(SR * seconds); x = x[:n].copy()
    na = int(SR * 0.002); x[:na] *= np.linspace(0, 1, na)
    nf = int(SR * min(0.12, seconds * 0.45)); x[-nf:] *= np.linspace(1, 0, nf) ** 2
    return x

def write_wav(path, x):
    w = wave.open(path, "wb"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes((np.clip(x, -1, 1) * 32767).astype(np.int16).tobytes()); w.close()

def old_pop(open_=True):
    t = np.arange(int(SR * (0.12 if open_ else 0.1))) / SR
    if open_: return 0.35 * np.sin(TAU * (900 + 5200 * t) * t) * (1 - np.exp(-t * 600)) * np.exp(-t * 28)
    return 0.3 * np.sin(TAU * (1500 - 5000 * t) * t) * (1 - np.exp(-t * 600)) * np.exp(-t * 34)

def main():
    os.makedirs(OUT, exist_ok=True)
    gap = np.zeros(int(SR * 0.6)); preview = [old_pop(), gap, old_pop(False), gap, gap]
    for name, raw, seconds, peak in PICKS:
        x = shape(band(load(os.path.join(HERE, "raw", raw)), 180, 9000), seconds)
        x *= 10 ** (peak / 20) / np.max(np.abs(x))
        wav = os.path.join(OUT, name + ".wav"); write_wav(wav, x)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", wav, "-c:a", "libvorbis", "-q:a", "6",
                        os.path.join(OUT, name + ".ogg")], check=True)
        os.remove(wav); preview += [x, gap]
        print("%-8s %-12s %.2f s" % (name, raw, len(x) / SR))
    write_wav(os.path.join(HERE, "preview.wav"), np.concatenate(preview))

if __name__ == "__main__":
    main()
