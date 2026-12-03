#!/usr/bin/env python3
"""Synthesizes the obelisk's own sounds and writes them as ogg into assets/kronwerke/sounds.

  hum       an eight second drone that loops, the stone's voice; pitch and volume are set in game
  riser     the four seconds of the intake, noise and a rising tone that end on the burst
  tear      the moment the sky opens, a low boom with a long shimmer
  fanfare   the roll call, three brass like chords over a bell
  whisper   the stone noticing a gaze, two seconds of breath and a bending tone
  vortex    the twenty seconds of the pull: a storm that winds up around a rising drone
  implode   the last two seconds before the burst: everything drawn in, then silence
  boom      the burst itself: a sub-bass drop, a crack and a long ringing tail
  edge_void the nothing behind the world's edge: a tone that sinks for ever, looped
  edge_back the world giving somebody back: a fall onto one point and a soft thump

Everything is additive synthesis with numpy, no samples, so the same script makes the
same files. ffmpeg turns the wav into ogg.
"""
import math
import os
import subprocess

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "..", "src", "main", "resources", "assets", "kronwerke", "sounds")
RATE = 44100


def t(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def env(n, attack, release, hold=1.0):
    """A linear attack, a hold and an exponential release, over n samples."""
    a = int(attack * RATE)
    r = int(release * RATE)
    e = np.ones(n) * hold
    e[:a] = np.linspace(0, hold, a)
    tail = np.exp(-np.linspace(0, 6, r))
    e[n - r:] *= tail[: n - (n - r)] if r <= n else tail[:n]
    return e


def saw(freq, tt, harmonics=12):
    out = np.zeros_like(tt)
    for k in range(1, harmonics + 1):
        out += np.sin(2 * np.pi * freq * k * tt) / k
    return out


def lowpass(x, cutoff):
    """A one pole low pass, enough to take the edge off."""
    rc = 1.0 / (2 * np.pi * cutoff)
    dt = 1.0 / RATE
    a = dt / (rc + dt)
    y = np.zeros_like(x)
    acc = 0.0
    for i in range(len(x)):
        acc += a * (x[i] - acc)
        y[i] = acc
    return y


def normalize(x, peak=0.85):
    m = np.max(np.abs(x))
    return x / m * peak if m > 0 else x


def hum():
    tt = t(8.0)
    base = 55.0
    out = np.zeros_like(tt)
    for mult, amp in ((1, 1.0), (2, 0.5), (3, 0.3), (4.01, 0.12), (6, 0.08)):
        lfo = 1 + 0.02 * np.sin(2 * np.pi * (0.11 * mult) * tt)
        out += amp * np.sin(2 * np.pi * base * mult * lfo * tt)
    # a slow breath in the volume, one cycle per loop so it joins seamlessly
    out *= 0.75 + 0.25 * np.sin(2 * np.pi * tt / 8.0 - np.pi / 2)
    # a faint shimmer high up
    out += 0.05 * np.sin(2 * np.pi * 880 * tt) * (0.5 + 0.5 * np.sin(2 * np.pi * 0.25 * tt))
    # a little wind
    rng = np.random.default_rng(3)
    wind = lowpass(rng.normal(0, 1, len(tt)), 400) * 0.15
    out += wind
    return normalize(out, 0.6)


def riser():
    tt = t(4.0)
    rng = np.random.default_rng(5)
    noise = rng.normal(0, 1, len(tt))
    sweep = lowpass(noise, 200) * np.linspace(0.2, 1.0, len(tt)) ** 2
    # a tone rising two octaves
    freq = 110 * 2 ** (np.linspace(0, 2, len(tt)))
    phase = np.cumsum(freq) / RATE
    tone = np.sin(2 * np.pi * phase) * np.linspace(0.1, 0.9, len(tt)) ** 1.5
    tone += 0.4 * np.sin(2 * np.pi * phase * 1.5) * np.linspace(0, 0.6, len(tt)) ** 2
    out = sweep * 1.2 + tone
    out *= env(len(tt), 0.3, 0.15)
    return normalize(out, 0.8)


def tear():
    tt = t(5.0)
    boom = np.sin(2 * np.pi * 42 * tt * np.exp(-tt * 0.8)) * np.exp(-tt * 1.4)
    boom += 0.5 * np.sin(2 * np.pi * 84 * tt) * np.exp(-tt * 2.5)
    rng = np.random.default_rng(7)
    crack = lowpass(rng.normal(0, 1, len(tt)), 3000) * np.exp(-tt * 6) * 0.6
    shimmer = np.zeros_like(tt)
    for f, a in ((1320, 0.3), (1760, 0.25), (2217, 0.2), (2637, 0.15)):
        shimmer += a * np.sin(2 * np.pi * f * tt) * np.exp(-tt * 0.9) * (0.5 + 0.5 * np.sin(2 * np.pi * 3.1 * tt))
    out = boom * 1.4 + crack + shimmer * 0.4
    return normalize(out, 0.9)


def fanfare():
    tt = t(6.0)
    out = np.zeros_like(tt)
    # three chords in D: D major, G major over D, A major, then D again with the fifth on top
    chords = [((146.83, 185.0, 220.0), 0.0, 1.2), ((196.0, 246.94, 293.66), 1.2, 1.2), ((220.0, 277.18, 329.63), 2.4, 1.2), ((146.83, 220.0, 293.66, 369.99), 3.6, 2.4)]
    for notes, start, length in chords:
        s, e = int(start * RATE), int((start + length) * RATE)
        seg = tt[s:e] - start
        voice = np.zeros_like(seg)
        for f in notes:
            voice += saw(f, seg, 10) * 0.25 + saw(f * 2, seg, 6) * 0.08
        voice = lowpass(voice, 1800)
        voice *= env(len(seg), 0.06, min(0.6, length * 0.5))
        out[s:e] += voice
    # a bell on the last chord
    s = int(3.6 * RATE)
    seg = tt[s:] - 3.6
    bell = np.zeros_like(seg)
    for f, a in ((587.33, 0.5), (1174.66, 0.25), (1468.3, 0.15), (2349.3, 0.08)):
        bell += a * np.sin(2 * np.pi * f * seg) * np.exp(-seg * (1.2 + f / 1500))
    out[s:] += bell * 0.6
    return normalize(out, 0.9)


def whisper():
    tt = t(2.2)
    rng = np.random.default_rng(11)
    breath = lowpass(rng.normal(0, 1, len(tt)), 900) * (0.5 + 0.5 * np.sin(2 * np.pi * 1.3 * tt - np.pi / 2)) * 0.5
    # a tone that bends up a fifth and back, soft and hollow
    freq = 330 * 2 ** (0.58 * np.sin(np.pi * tt / 2.2) ** 2)
    phase = np.cumsum(freq) / RATE
    tone = (np.sin(2 * np.pi * phase) + 0.3 * np.sin(2 * np.pi * phase * 2.01)) * 0.35
    out = (breath + tone) * env(len(tt), 0.4, 0.9)
    return normalize(out, 0.55)


def vortex():
    tt = t(20.0)
    rng = np.random.default_rng(13)
    ramp = np.linspace(0, 1, len(tt))
    # wind: noise through a low pass whose cutoff rises, swelling and gusting
    wind = rng.normal(0, 1, len(tt))
    low = lowpass(wind, 250)
    high = lowpass(wind, 1400) - lowpass(wind, 500)
    gust = 0.6 + 0.4 * np.sin(2 * np.pi * (0.15 + 0.6 * ramp) * tt) ** 2
    out = (low * (0.6 + 0.6 * ramp) + high * ramp ** 2 * 0.9) * gust
    # a drone that climbs a fifth over the whole pull, with a slow beat
    freq = 55 * 2 ** (ramp * 7 / 12)
    phase = np.cumsum(freq) / RATE
    drone = np.sin(2 * np.pi * phase) + 0.5 * np.sin(2 * np.pi * phase * 2.003) + 0.25 * np.sin(2 * np.pi * phase * 3.01)
    out += drone * (0.25 + 0.5 * ramp) * 0.7
    # whooshes passing by, faster towards the end
    whoosh = np.zeros_like(tt)
    k = 0.0
    while k < 19.0:
        s0 = int(k * RATE)
        n = int(0.9 * RATE)
        seg = lowpass(rng.normal(0, 1, n), 900) * np.hanning(n)
        whoosh[s0:s0 + n] += seg[: max(0, min(n, len(tt) - s0))]
        k += 1.6 - 1.2 * (k / 19.0)
    out += whoosh * 0.5 * (0.3 + ramp)
    out *= env(len(tt), 1.5, 0.4)
    return normalize(out, 0.8)


def implode():
    tt = t(2.5)
    rng = np.random.default_rng(17)
    # a reversed swell: noise and a falling tone that rush in and stop dead
    swell = np.linspace(0, 1, len(tt)) ** 3
    noise = lowpass(rng.normal(0, 1, len(tt)), 2000) * swell
    freq = 400 * 2 ** (-2 * np.linspace(0, 1, len(tt)))
    phase = np.cumsum(freq) / RATE
    tone = np.sin(2 * np.pi * phase) * swell
    out = noise * 0.8 + tone * 0.6
    cut = int(len(tt) * 0.96)
    out[cut:] *= np.linspace(1, 0, len(tt) - cut)
    return normalize(out, 0.85)


def boom():
    tt = t(6.0)
    rng = np.random.default_rng(19)
    sub = np.sin(2 * np.pi * 36 * tt * np.exp(-tt * 0.5)) * np.exp(-tt * 0.9)
    sub += 0.6 * np.sin(2 * np.pi * 52 * tt) * np.exp(-tt * 1.6)
    crack = lowpass(rng.normal(0, 1, len(tt)), 5000) * np.exp(-tt * 9) * 1.2
    rumble = lowpass(rng.normal(0, 1, len(tt)), 120) * np.exp(-tt * 0.7) * 1.4
    ring = np.zeros_like(tt)
    for f, a in ((660, 0.3), (990, 0.22), (1320, 0.16), (1980, 0.1)):
        ring += a * np.sin(2 * np.pi * f * tt) * np.exp(-tt * 0.6)
    out = sub * 1.6 + crack + rumble + ring * 0.35
    return normalize(out, 0.95)


def loopable(x, fade):
    """The same sound shortened by fade samples, its end folded over its beginning: a loop without a cut."""
    n = len(x) - fade
    out = x[:n].copy()
    ramp = np.linspace(0.0, 1.0, fade)
    out[:fade] = out[:fade] * ramp + x[n:] * (1 - ramp)
    return out


def void():
    """The nothing behind the world's edge, as it sounds to somebody walking into it: a tone
    that sinks for ever (seven voices an octave apart, each sliding down one octave per loop and
    fading in at the top as it fades out at the bottom), two slowly beating fifths over it and
    a far wind. Eight seconds, looped; the game sets volume and pitch by how deep the player is."""
    length = 8.0
    tt = t(length)
    voices = 7
    # the lowest voice starts at f0; f0 * length / ln 2 is a whole number, so every voice ends in the phase the one below starts in
    f0 = 318 * math.log(2) / length
    out = np.zeros_like(tt)
    for k in range(voices):
        place = (k - tt / length) / (voices - 1)            # 1 at the top, 0 and below at the bottom
        amp = np.exp(-((place - 0.45) ** 2) / (2 * 0.19 ** 2))
        phase = 2 * np.pi * f0 * 2 ** k * (length / math.log(2)) * (1 - 2 ** (-tt / length))
        out += amp * np.sin(phase)
    out *= 0.5
    for freq, beat, amp in ((82.5, 0.375, 0.10), (123.75, 0.25, 0.07)):
        out += amp * np.sin(2 * np.pi * freq * tt) * (0.55 + 0.45 * np.sin(2 * np.pi * beat * tt))
    rng = np.random.default_rng(11)
    fade = int(RATE * 1.0)
    wind = lowpass(rng.normal(0, 1, len(tt) + fade), 300)
    wind = loopable(wind, fade)
    out += 0.22 * wind * (0.6 + 0.4 * np.sin(2 * np.pi * tt / length))
    return normalize(out, 0.6)


def back():
    """The world giving somebody back: everything falls onto one point, a soft thump, a short breath of air."""
    tt = t(1.8)
    rng = np.random.default_rng(13)
    # the fall: a tone and a band of noise dropping fast over the first 0.35 s
    fall = np.clip(tt / 0.35, 0, 1)
    freq = 900 * 2 ** (-4.2 * fall)
    tone = np.sin(2 * np.pi * np.cumsum(freq) / RATE) * np.clip(1 - fall, 0, 1) ** 0.5 * (tt < 0.36)
    hiss = lowpass(rng.normal(0, 1, len(tt)), 2500) * np.clip(1 - fall, 0, 1) ** 2 * 0.5
    # the point: a low thump at 0.35 s
    since = np.clip(tt - 0.35, 0, None)
    thump = np.sin(2 * np.pi * (52 * since + 40 * (1 - np.exp(-since * 18)) / 18)) * np.exp(-since * 7) * (tt >= 0.35)
    # the air after it
    air = lowpass(rng.normal(0, 1, len(tt)), 900) * np.exp(-since * 3.2) * (tt >= 0.35) * 0.35
    bell = 0.12 * np.sin(2 * np.pi * 660 * since) * np.exp(-since * 5) * (tt >= 0.35)
    out = 0.6 * tone + hiss + 1.0 * thump + air + bell
    out *= env(len(tt), 0.004, 0.25)
    return normalize(out, 0.8)


def write(name, data):
    os.makedirs(OUT, exist_ok=True)
    wav = os.path.join(OUT, name + ".wav")
    ogg = os.path.join(OUT, name + ".ogg")
    pcm = (np.clip(data, -1, 1) * 32767).astype(np.int16)
    import wave
    with wave.open(wav, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(pcm.tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-c:a", "libvorbis", "-q:a", "4", ogg], check=True)
    os.remove(wav)


if __name__ == "__main__":
    write("hum", hum())
    write("riser", riser())
    write("tear", tear())
    write("fanfare", fanfare())
    write("whisper", whisper())
    write("vortex", vortex())
    write("implode", implode())
    write("boom", boom())
    write("edge_void", void())
    write("edge_back", back())
    print("ok", os.path.abspath(OUT))
