"""Makes assets/audio/hack.ogg, the hack's music (chapter 6), from take_b.mp3 (ComfyUI music_from_text_medium_base,
Stable Audio 3 Medium Base, 100 s, reprompt off; the prompt is in AGENTS.md). Cuts the quiet intro and the tail, finds
the end point whose rhythm best matches the start (so the loop keeps the beat), crossfades the last 4 s into the first
4 s (equal power), and levels it to the network track's loudness. python -I tools/music/hack/make_loop.py [take]"""
import os, sys, subprocess, numpy as np
HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, sys.argv[1] if len(sys.argv) > 1 else "take_b.mp3")
OUT = os.path.join(HERE, "..", "..", "..", "app", "src", "main", "assets", "audio", "hack.ogg")
SR = 44100; X = 4.0; START = 11.0; TARGET_DB = -17.0
x = np.frombuffer(subprocess.run(["ffmpeg", "-v", "error", "-i", SRC, "-ac", "2", "-ar", str(SR), "-f", "f32le", "-"],
                                 capture_output=True, check=True).stdout, np.float32).reshape(-1, 2).astype(np.float64)
mono = x.mean(axis=1); hop = 256
fr = np.array([np.sum(np.abs(np.fft.rfft(mono[i:i + 1024] * np.hanning(1024)))) for i in range(0, len(mono) - 1024, hop)])
on = np.maximum(np.diff(np.log(fr + 1e-6)), 0)
s = int(START * SR / hop); w = int(8 * SR / hop)  # compare 8 s of rhythm after each point
ref = on[s:s + w] - on[s:s + w].mean()
# The beat's exact length: the onset curve's autocorrelation peak near 16 beats, refined to a fraction of a hop.
ac = np.correlate(on - on.mean(), on - on.mean(), "full")[len(on) - 1:]
fps = SR / hop; guess = 60 / 129 * fps
k16 = int(round(16 * guess)); r = int(guess * 0.5)
i = k16 - r + int(np.argmax(ac[k16 - r:k16 + r])); y0, y1, y2 = ac[i - 1], ac[i], ac[i + 1]
beat = (i + 0.5 * (y0 - y2) / (y0 - 2 * y1 + y2)) / 16  # in hops
print("tempo %.2f BPM" % (60 * fps / beat))
best, bc = None, -1
for bars in range(30, 40):  # whole bars of four, the loop as close to the take's good part as fits
    e = s + int(round(bars * 4 * beat))
    for d in range(-3, 4):
        if e + d + w > len(on): continue
        seg = on[e + d:e + d + w] - on[e + d:e + d + w].mean()
        c = float(np.dot(ref, seg) / (np.linalg.norm(ref) * np.linalg.norm(seg) + 1e-9))
        if c > bc: bc, best, bb = c, e + d, bars
print("bars", bb)
a, b = int(START * SR), best * hop  # the loop is a..b; b's rhythm continues like a's
n = int(X * SR); t = np.linspace(0, np.pi / 2, n)[:, None]
body = x[a:b].copy()
body[:n] = x[a:a + n] * np.sin(t) + x[b:b + n] * np.cos(t)  # what follows the end fades into the start
gain = 10 ** ((TARGET_DB - 20 * np.log10(np.sqrt(np.mean(body ** 2)))) / 20)
body = np.clip(body * gain, -0.98, 0.98)
print("loop %.2f-%.2f s (%.1f s), rhythm match %.2f, gain %.1f dB" % (a / SR, b / SR, (b - a) / SR, bc, 20 * np.log10(gain)))
subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(SR), "-ac", "2", "-i", "-", "-c:a", "libvorbis",
                "-q:a", "4", OUT], input=body.astype(np.float32).tobytes(), check=True)
print(OUT, os.path.getsize(OUT) // 1024, "KB")
