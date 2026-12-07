"""Movement as data: keys per bone, and the pose they give at any moment.

An animation is written as keys (a time and angles) on the figure's bones, plus what lies
over the face when. `Tracks.at(t)` gives the pose, `place(figure, pose)` every bone's place in
the world. Nothing here knows about drawing; export.py writes the same poses out, sampled, and
the game's renderer adds them up the same way, so the game shows what the previews show.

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
        self.rots, self.moves, self.sizes, self.waves, self.shows, self.values = {}, {}, {}, [], {}, {}

    def key(self, bone, t, x=0.0, y=0.0, z=0.0):
        self.rots.setdefault(bone, []).append((t, (x, y, z)))

    def keys(self, bone, rows):
        """Rows of (t, x, y, z)."""
        for t, x, y, z in rows:
            self.key(bone, t, x, y, z)

    def move(self, bone, t, dx=0.0, dy=0.0, dz=0.0):
        self.moves.setdefault(bone, []).append((t, (dx, dy, dz)))

    def size(self, bone, t, sx=1.0, sy=None, sz=None):
        """How large a bone and all that hangs on it is drawn, along its own axes (one number: all three)."""
        self.sizes.setdefault(bone, []).append((t, (sx, sx if sy is None else sy, sx if sz is None else sz)))

    def wave(self, bone, fn):
        """Something that never stops (breath, cloth): fn(t) gives angles laid on top of the keys."""
        self.waves.append((bone, fn))

    def show(self, group, times):
        """What of a group lies over the face when: [(second, name or None)]."""
        self.shows[group] = sorted(times, key=lambda e: e[0])

    def value(self, name, rows):
        self.values[name] = list(rows)

    def at(self, t):
        pose = {"time": t, "rot": {}, "move": {}, "size": {}, "shown": set(), "value": {}}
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
        for bone, keys in self.sizes.items():
            keys.sort(key=lambda k: k[0])
            pose["size"][bone] = [curve([(k[0], k[1][i]) for k in keys], t) for i in range(3)]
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


def heading(r):
    """How far a turn takes the x axis round the vertical, in degrees: for rot(x, y, z) that is y, whatever x and z (z within 90)."""
    return math.degrees(math.atan2(r[2, 0], r[0, 0]))


def speech(words, lead):
    """The mouth to a recorded line, for Tracks.show("mouth", ...): one small opening on a word, a second on a long one,
    a wide one now and then; shut between. words: [(start, end)] in seconds into the recording, which sets in at lead."""
    mouth = [(0, None)]
    for n, (a, e) in enumerate(words):
        long = e - a
        first = "mouth_wide" if long > 0.5 else "mouth_o" if n % 6 == 4 else "mouth_open"
        mouth += [(lead + a, first), (lead + a + min(long, 0.13), None)]
        if long > 0.42:
            mouth += [(lead + a + 0.27, "mouth_open"), (lead + a + 0.27 + 0.11, None)]
    return mouth


def place(figure, pose):
    """Every bone's turn and place in the world for a pose: {bone: (3x3, origin)} in model units.

    An upright bone (figure.UPRIGHT) stands level in the world as its figure tells, and faces the way the body faces
    (the whole figure, for a bone that does not hang below the body): it turns with her, but does not bend with
    her or with the arm that holds it. A staff stays upright and a tray level when she bows, and both turn when she turns.
    """
    world, trunk = {}, {}
    for name, parent, pivot, rest in figure.BONES:
        r = rest or (0, 0, 0)
        a = list(pose["rot"].get(name, (0, 0, 0)))
        for axis, (offset, swing, speed, phase) in getattr(figure, "SWAY", {}).get(name, {}).items():
            a["xyz".index(axis)] += offset + swing * math.sin(pose.get("time", 0.0) * speed + phase)
        local = rot(r[0] + a[0], r[1] + a[1], r[2] + a[2]) * np.array(pose.get("size", {}).get(name, (1, 1, 1)), dtype=float)
        shift = np.array(pose["move"].get(name, (0, 0, 0)), dtype=float)
        if parent is None:
            world[name] = (local, np.array(pivot, dtype=float) + shift)
            trunk[name] = name
            continue
        trunk[name] = name if name == "body" else trunk[parent]
        pr, po = world[parent]
        origin = po + pr @ (np.array(pivot, dtype=float) - np.array(figure.PIVOT[parent], dtype=float) + shift)
        if name in figure.UPRIGHT:
            world[name] = (rot(0, heading(world[trunk[parent]][0]), 0) @ rot(*figure.UPRIGHT[name]) @ local, origin)
        else:
            world[name] = (pr @ local, origin)
    return world


def tip(figure, pose, bone, point):
    """Where a point of the model (given as it lies at rest) is in the world when its bone is posed."""
    r, o = place(figure, pose)[bone]
    return o + r @ (np.array(point, dtype=float) - np.array(figure.PIVOT[bone], dtype=float))


def reach(figure, pose, bone, point, target, free, start=None, keep=0.002):
    """Angles for the bones in `free` ({bone: "xyz" axes that may turn}) that bring `point` of `bone` to `target`.

    Starts from `start` ({bone: (x, y, z)}) or from the pose and stays near it where the target
    leaves a choice. Returns {bone: (x, y, z)}.
    """
    from scipy.optimize import minimize
    names = [(b, "xyz".index(ax)) for b, axes in free.items() for ax in axes]
    base = {b: list((start or {}).get(b, pose["rot"].get(b, (0, 0, 0)))) for b in free}
    x0 = np.array([base[b][i] for b, i in names], dtype=float)
    target = np.array(target, dtype=float)

    def posed(x):
        p = dict(pose)
        p["rot"] = dict(pose["rot"])
        for b in free:
            p["rot"][b] = list(base[b])
        for (b, i), v in zip(names, x):
            p["rot"][b][i] = v
        return p

    def cost(x):
        d = tip(figure, posed(x), bone, point) - target
        return float(d @ d) + keep * float((x - x0) @ (x - x0)) / len(x)

    best = minimize(cost, x0, method="Powell", options={"xtol": 0.01, "ftol": 1e-7})
    return {b: tuple(round(v, 1) for v in posed(best.x)["rot"][b]) for b in free}
