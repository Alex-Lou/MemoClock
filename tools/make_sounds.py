"""Synthesises MemoClock's own alarm sounds (res/raw/*.ogg).

Everything is generated from scratch (additive synthesis, envelopes, a small
reverb), so the sounds are ours. Each one is rendered with its tail wrapped
around to the start, so it loops seamlessly on the alarm.

    python3 tools/make_sounds.py   # needs numpy and ffmpeg
"""
import os, subprocess, tempfile, wave
import numpy as np

SR = 44100
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")
rng = np.random.default_rng(7)

def hz(midi):
    return 440.0 * 2 ** ((midi - 69) / 12)

def env(n, attack, decay):
    t = np.arange(n) / SR
    a = np.clip(t / max(attack, 1e-4), 0, 1)
    return a * np.exp(-t / decay)

def bell(freq, dur, amp=1.0):
    """Bell: inharmonic partials, the higher ones dying faster."""
    n = int(dur * SR); t = np.arange(n) / SR
    out = np.zeros(n)
    for ratio, a, dec in [(1, 1, 1.6), (2.0, .35, .9), (2.76, .3, .6), (5.4, .12, .3), (8.93, .05, .15)]:
        out += a * np.sin(2 * np.pi * freq * ratio * t + rng.uniform(0, 6.28)) * env(n, .004, dec)
    return amp * out

def tine(freq, dur, amp=1.0):
    """Music-box tine: pure tone, a touch of 3rd harmonic, slight detune for warmth."""
    n = int(dur * SR); t = np.arange(n) / SR
    s = np.sin(2 * np.pi * freq * t) + .5 * np.sin(2 * np.pi * freq * 1.003 * t) + .18 * np.sin(2 * np.pi * freq * 3 * t) * np.exp(-t / .15)
    return amp * s * env(n, .002, .9)

def drop(freq, dur=.5, amp=1.0):
    """Water drop: a sine gliding up quickly, very short."""
    n = int(dur * SR); t = np.arange(n) / SR
    f = freq * (1 + 1.4 * (1 - np.exp(-t / .03)))
    phase = 2 * np.pi * np.cumsum(f) / SR
    return amp * np.sin(phase) * env(n, .001, .09)

def place(buf, sig, at):
    i = int(at * SR); j = min(len(buf), i + len(sig))
    buf[i:j] += sig[: j - i]

def reverb(x, mix=.25):
    """A small room: a few decaying echoes, gently low-passed."""
    y = x.copy()
    for d, g in [(.029, .5), (.037, .45), (.053, .4), (.071, .33), (.11, .25), (.16, .18)]:
        k = int(d * SR)
        e = np.zeros_like(x); e[k:] = x[:-k] * g
        y += e
    kernel = np.ones(6) / 6
    wet = np.convolve(y - x, kernel, mode="same")
    return x + mix * wet

def wrap_loop(x, loop_s):
    """Fold the tail past loop_s back onto the start: a seamless loop."""
    n = int(loop_s * SR)
    out = x[:n].copy()
    tail = x[n:]
    while len(tail):
        k = min(n, len(tail)); out[:k] += tail[:k]; tail = tail[k:]
    return out

def finish(name, x, loop_s, gain_db=-1.0):
    x = wrap_loop(reverb(x), loop_s)
    x = x / np.max(np.abs(x)) * 10 ** (gain_db / 20)
    pcm = (x * 32767).astype(np.int16)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as f:
        w = wave.open(f.name, "wb"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(pcm.tobytes()); w.close()
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", f.name, "-c:a", "libvorbis", "-q:a", "5",
                        os.path.join(OUT, name + ".ogg")], check=True)
    os.unlink(f.name)
    print(name, f"{loop_s}s")

# Carillon: a rising pentatonic arpeggio of bells, then a soft answer.
L = 4.0
x = np.zeros(int((L + 3) * SR))
for i, m in enumerate([76, 80, 83, 88]):            # E5 G#5 B5 E6
    place(x, bell(hz(m), 3, .9 - i * .1), .05 + i * .28)
for i, m in enumerate([85, 83]):                     # C#6 B5
    place(x, bell(hz(m), 3, .55), 1.75 + i * .32)
finish("carillon", x, L)

# Boîte à musique: a little original tune in C, 3/4 feel.
L = 4.8
x = np.zeros(int((L + 3) * SR))
tune = [(76, 0), (79, .4), (84, .8), (83, 1.2), (79, 1.4), (81, 1.6), (79, 2.0), (76, 2.4), (77, 2.8), (74, 3.2), (72, 3.6)]
for m, at in tune:
    place(x, tine(hz(m), 2.5, .8), at)
for m, at in [(48, 0), (55, 1.2), (53, 2.4), (55, 3.6)]:   # soft bass notes
    place(x, tine(hz(m + 12), 2.5, .35), at)
finish("boite", x, L)

# Ronron: purring (noise pulsed ~26 Hz, breathing in and out), plus a little
# bell each cycle so it still wakes you up.
L = 4.0
n = int((L + 2) * SR); t = np.arange(n) / SR
noise = rng.standard_normal(n)
low = np.convolve(noise, np.ones(60) / 60, mode="same")             # dark noise
pulse = (0.5 + 0.5 * np.sin(2 * np.pi * 26 * t)) ** 3                # the purr's flutter
breath = np.clip(np.sin(2 * np.pi * t / 2.0), 0, None) ** .6 * .9 + .1   # in / out every 2 s
purr = low * pulse * breath + .25 * np.sin(2 * np.pi * 52 * t) * pulse * breath
purr *= np.clip(t / .3, 0, 1)
x = purr / np.max(np.abs(purr)) * .7
place(x, bell(hz(88), 2.5, .35), .1)
place(x, bell(hz(91), 2.5, .25), 2.1)
finish("ronron", x, L, gain_db=-1.5)

# Gouttes: a few drops, a light, clear pattern for timers.
L = 2.4
x = np.zeros(int((L + 1) * SR))
for f, at, a in [(900, 0, 1), (1200, .22, .8), (760, .45, .9), (1350, .9, .7), (1000, 1.1, .85), (820, 1.5, .6)]:
    place(x, drop(f, amp=a), at)
finish("gouttes", x, L)
