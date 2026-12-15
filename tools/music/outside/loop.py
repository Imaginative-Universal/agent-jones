"""Makes a seamless loop of a generated take: the last X seconds are crossfaded into the first X (equal power),
so the end runs into the start. python -I loop.py take_a.wav out.wav"""
import sys, wave, numpy as np
src, dst = sys.argv[1], sys.argv[2]; X = 6.0
w = wave.open(src); sr = w.getframerate(); ch = w.getnchannels()
x = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).reshape(-1, ch) / 32768.0
# trim silence at the ends
env = np.abs(x).max(axis=1); on = np.where(env > 0.003)[0]; x = x[on[0]:on[-1] + 1]
n = int(X * sr); t = np.linspace(0, np.pi / 2, n)[:, None]
head = x[:n] * np.sin(t) + x[-n:] * np.cos(t)
y = np.concatenate([head, x[n:-n]])
rms = lambda a: 20 * np.log10(np.sqrt(np.mean(a ** 2)) + 1e-9)
k = sr * 10; parts = [rms(y[i:i + k]) for i in range(0, len(y) - k, k)]
print(dst, '%.1f s' % (len(y) / sr), 'rms per 10 s:', ' '.join('%.0f' % p for p in parts))
o = wave.open(dst, 'w'); o.setnchannels(ch); o.setsampwidth(2); o.setframerate(sr)
o.writeframes((np.clip(y, -1, 1) * 32767).astype(np.int16).tobytes())
