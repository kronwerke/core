"""Movement as data: keys per bone, and the pose they give at any moment.

An animation is written as keys (a time and angles) on the figure's bones, plus what lies
over the face when. `Tracks.at(t)` gives the pose, `place(figure, pose)` every bone's place in
the world. Nothing here knows about drawing; the same poses are meant to be written out as
GeckoLib keys later, sampled, so the game shows what the previews show.

Angles are in degrees, away from the bone's rest: x nods forward (for a hanging arm: back),
y turns to her left, z leans to her left.
"""
import math

import numpy as np


def rot(x=0.0, y=0.0, z=0.0):
    a, b, c = math.radians(x), math.radians(y), math.radians(z)
    cx, sx, cy, sy, cz, sz = math.cos(a), math.sin(a), math.cos(b), math.sin(b), math.cos(c), math.sin(c)
    nod = np.array([[1, 0, 0], [0, cx, sx], [0, -sx, cx]])
    turn = np.array([[cy, 0, -sy], [0, 1, 0], [sy, 0, cy]])
    lean = np.array([[cz, sz, 0], [-sz, cz, 0], [0, 0, 1]])
    return turn @ lean @ nod


def curve(keys, t):
    """The value at t of keys [(time, value)]: eased between keys, no swing past a key that holds."""
    if t <= keys[0][0]:
        return keys[0][1]
    if t >= keys[-1][0]:
        return keys[-1][1]
    i = 0
    while keys[i + 1][0] < t:
        i += 1
    (t0, v0), (t1, v1) = keys[i], keys[i + 1]

    def slope(k):
        if k == 0 or k == len(keys) - 1:
            return 0.0
        a, b, c = keys[k - 1], keys[k], keys[k + 1]
        if (b[1] - a[1]) * (c[1] - b[1]) <= 0:
            return 0.0                                 # a turning point or a hold: come to rest there
        return (c[1] - a[1]) / (c[0] - a[0])

    h = t1 - t0
    u = (t - t0) / h
    m0, m1 = slope(i) * h, slope(i + 1) * h
    return (2 * u ** 3 - 3 * u ** 2 + 1) * v0 + (u ** 3 - 2 * u ** 2 + u) * m0 + (-2 * u ** 3 + 3 * u ** 2) * v1 + (u ** 3 - u ** 2) * m1


class Tracks:
    def __init__(self, seconds):
        self.seconds = seconds
        self.rots, self.moves, self.waves, self.shows, self.values = {}, {}, [], {}, {}

    def key(self, bone, t, x=0.0, y=0.0, z=0.0):
        self.rots.setdefault(bone, []).append((t, (x, y, z)))

    def keys(self, bone, rows):
        """Rows of (t, x, y, z)."""
        for t, x, y, z in rows:
            self.key(bone, t, x, y, z)

    def move(self, bone, t, dx=0.0, dy=0.0, dz=0.0):
        self.moves.setdefault(bone, []).append((t, (dx, dy, dz)))

    def wave(self, bone, fn):
        """Something that never stops (breath, cloth): fn(t) gives angles laid on top of the keys."""
        self.waves.append((bone, fn))

    def show(self, group, times):
        """What of a group lies over the face when: [(second, name or None)]."""
        self.shows[group] = sorted(times, key=lambda e: e[0])

    def value(self, name, rows):
        self.values[name] = list(rows)

    def at(self, t):
        pose = {"time": t, "rot": {}, "move": {}, "shown": set(), "value": {}}
        for bone, keys in self.rots.items():
            keys.sort(key=lambda k: k[0])
            pose["rot"][bone] = [curve([(k[0], k[1][i]) for k in keys], t) for i in range(3)]
        for bone, fn in self.waves:
            r = pose["rot"].setdefault(bone, [0.0, 0.0, 0.0])
            for i, v in enumerate(fn(t)):
                r[i] += v
        for bone, keys in self.moves.items():
            keys.sort(key=lambda k: k[0])
            pose["move"][bone] = [curve([(k[0], k[1][i]) for k in keys], t) for i in range(3)]
        for times in self.shows.values():
            now = None
            for at, which in times:
                if at <= t + 1e-6:
                    now = which
            if now:
                pose["shown"].add(now)
        for name, rows in self.values.items():
            pose["value"][name] = curve(rows, t)
        return pose


def place(figure, pose):
    """Every bone's turn and place in the world for a pose: {bone: (3x3, origin)} in model units."""
    world = {}
    for name, parent, pivot, rest in figure.BONES:
        r = rest or (0, 0, 0)
        a = list(pose["rot"].get(name, (0, 0, 0)))
        for axis, (offset, swing, speed, phase) in getattr(figure, "SWAY", {}).get(name, {}).items():
            a["xyz".index(axis)] += offset + swing * math.sin(pose.get("time", 0.0) * speed + phase)
        local = rot(r[0] + a[0], r[1] + a[1], r[2] + a[2])
        shift = np.array(pose["move"].get(name, (0, 0, 0)), dtype=float)
        if parent is None:
            world[name] = (local, np.array(pivot, dtype=float) + shift)
            continue
        pr, po = world[parent]
        origin = po + pr @ (np.array(pivot, dtype=float) - np.array(figure.PIVOT[parent], dtype=float) + shift)
        if name in figure.UPRIGHT:                     # stands in the world as told, turning only with the whole figure
            world[name] = (world["root"][0] @ rot(*figure.UPRIGHT[name]) @ local, origin)
        else:
            world[name] = (pr @ local, origin)
    return world
