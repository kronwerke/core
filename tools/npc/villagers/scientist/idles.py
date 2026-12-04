"""What the scientist does when nobody asks him anything: small moments and big numbers.

Every function builds one movement as anim.Tracks. ACTS lists them for export.py and for the
server's choice: name -> (builder, "small" or "big", weight). Angles are absolute; a bone a
movement does not touch stays as it stands at rest (villagers.act).

He stands bent with his hands behind his back, so nearly everything he does starts by bringing a
hand round from there (out to the side first, past the coat) and ends by putting it back.
Where a hand has to meet something (the lens, the jar, his mouth, the other hand, the net on his
back) its angles are solved for the place in the pose of that moment, so they meet whatever the
head and the body do meanwhile: anim.reach for one point, solve() here for a hand that has to be
in a place and turned a way (two or three points at once). Solving takes a while, so a movement
that does it is built once per run (once()).

What he takes up and lets go lives on bones of its own (the tubes, the notebook, the pencil, the
net): a bone drawn at no size is gone from where it lives, and a box shown in his hand meanwhile
(a group) is what he holds. The change happens where the two lie on each other.
"""
import math

import numpy as np

import anim
from anim import Tracks
from .figure import FIGURE as figure, TUFTS

# how he stands: bent forward to look, his hands behind his back, his knees not quite straight
STAND = {
    "head": (2, -8, 5),
    "arm_r": (22, 0, 4), "fore_r": (26, 0, -44),
    "arm_l": (22, 0, -4), "fore_l": (30, 0, 46),
    "leg_r": (-9, 0, 3), "shin_r": (15, 0, 0),
    "leg_l": (-7, 0, -3), "shin_l": (13, 0, 0),
}
HEAD = STAND["head"]
ZERO = (0, 0, 0)
# on the way out from behind his back: the hand out at his side, clear of the coat
OUT_R = {"arm_r": (10, 0, 13), "fore_r": (-16, 0, -4), "hand_r": ZERO}
OUT_L = {"arm_l": (10, 0, -13), "fore_l": (-16, 0, 4), "hand_l": ZERO}
BACK_R = {"arm_r": STAND["arm_r"], "fore_r": STAND["fore_r"], "hand_r": ZERO}
BACK_L = {"arm_l": STAND["arm_l"], "fore_l": STAND["fore_l"], "hand_l": ZERO}
# points of the model as it stands at rest (x to his left, y up, z to his back), on the bone named
TIP_R = ("hand_r", (-5.5, 11.0, -1.0))         # the right forefinger's end, when it points
TIP_L = ("hand_l", (5.5, 11.0, -1.0))
GRIP_R = ("hand_r", (-5.5, 14.25, -0.5))       # the middle of a fist
GRIP_L = ("hand_l", (5.5, 14.25, -0.5))
PINCH_R = ("hand_r", (-5.0, 13.25, -1.5))      # between thumb and fingers
PINCH_L = ("hand_l", (5.0, 13.25, -1.5))
LENS = ("lens", (-2.25, 30.75, -5.45))         # the middle of the great lens
LENS_RIM = ("lens", (-4.1, 30.75, -5.45))      # its outer edge
MOUTH = ("head", (-0.5, 27.4, -5.3))
CHIN = ("head", (0, 25.9, -5.4))
NOSE = ("head", (0, 29.6, -6.9))
JAR = ("lure", (0, 46.25, 4.6))                # the middle of the jar
EAR_R = ("head", (-5.3, 30.4, -1.2))
FREE_R = {"arm_r": "xyz", "fore_r": "x"}
FREE_L = {"arm_l": "xyz", "fore_l": "x"}


def rest():
    """How he stands when nothing happens."""
    tr = Tracks(1.0)
    for bone, (x, y, z) in STAND.items():
        tr.key(bone, 0, x, y, z)
    return tr


def begin(seconds):
    """A movement that starts from rest: every bone of the stance keyed at its start, so poses solved
    along the way see him as he stands."""
    tr = Tracks(seconds)
    for bone, v in STAND.items():
        tr.key(bone, 0, *v)
    return tr


def put(tr, t, p):
    """Keys every bone of a pose {bone: (x, y, z)} at t."""
    for bone, v in p.items():
        tr.key(bone, t, *v)


def blinks(times):
    out = []
    for t in times:
        out += [(t, "eyes_shut"), (t + 0.12, None)]
    return out


def at(tr, t, **rots):
    """The pose at t, with some bones set as given."""
    p = tr.at(t)
    p["rot"] = {b: list(v) for b, v in p["rot"].items()}
    for b, v in rots.items():
        p["rot"][b] = list(v)
    return p


def where(tr, t, mark, **rots):
    """Where a marked point (bone, point at rest) is at t."""
    bone, point = mark
    return anim.tip(figure, at(tr, t, **rots), bone, point)


def reach(tr, t, mark, target, start, hand=ZERO, **rots):
    """The arm's angles that bring a marked point of the hand to a place at t, starting from `start`
    ({arm: , fore: }); the wrist stands as `hand` meanwhile. Returns the pose for put()."""
    bone, point = mark
    side = bone[-1]
    pose = at(tr, t, **rots)
    pose["rot"]["hand_" + side] = list(hand)
    for b, v in start.items():
        pose["rot"][b] = list(v)
    free = FREE_R if side == "r" else FREE_L
    got = anim.reach(figure, pose, bone, point, target, free, {b: start[b] for b in free})
    got["hand_" + side] = tuple(hand)
    return got


PARENT = {name: parent for name, parent, _, _ in figure.BONES}
JOINT = {name: (pivot, rest) for name, _, pivot, rest in figure.BONES}


def chain(pose, bone):
    """The turn and place of one bone in the world, as anim.place gives it, working out only the bones it hangs on."""
    line = []
    while bone is not None:
        line.append(bone)
        bone = PARENT[bone]
    turn, origin = None, None
    root = None
    for name in reversed(line):
        pivot, rest = JOINT[name]
        r = rest or (0, 0, 0)
        a = list(pose["rot"].get(name, (0, 0, 0)))
        for axis, (offset, swing, speed, phase) in figure.SWAY.get(name, {}).items():
            a["xyz".index(axis)] += offset + swing * math.sin(pose.get("time", 0.0) * speed + phase)
        local = anim.rot(r[0] + a[0], r[1] + a[1], r[2] + a[2]) * np.array(pose.get("size", {}).get(name, (1, 1, 1)), dtype=float)
        shift = np.array(pose["move"].get(name, (0, 0, 0)), dtype=float)
        if turn is None:
            turn, origin = local, np.array(pivot, dtype=float) + shift
            root = turn
            last = name
            continue
        origin = origin + turn @ (np.array(pivot, dtype=float) - np.array(JOINT[last][0], dtype=float) + shift)
        turn = root @ anim.rot(*figure.UPRIGHT[name]) @ local if name in figure.UPRIGHT else turn @ local
        last = name
    return turn, origin


def point(pose, bone, p):
    turn, origin = chain(pose, bone)
    return origin + turn @ (np.array(p, dtype=float) - np.array(JOINT[bone][0], dtype=float))


def solve(tr, t, marks, start, keep=0.0015, limits=None, **rots):
    """Angles for the bones in `start` ({bone: (x, y, z)}, all three axes free; an elbow or a knee only bends,
    about x) that bring every marked point to its place: marks are (bone, point at rest, target, weight).
    With two or three marks on one hand this sets where it is and how it is turned. `limits` bounds an
    axis: {(bone, axis): (low, high)}."""
    from scipy.optimize import minimize
    pose = at(tr, t, **rots)
    names = [(b, i) for b in start for i in range(3) if not (b.startswith(("fore_", "shin_")) and i > 0)]
    x0 = np.array([start[b][i] for b, i in names], dtype=float)
    bounds = [(limits or {}).get((b, "xyz"[i]), (-150, 4) if b.startswith("fore_") else (-85, 85) if b.startswith("hand_") else (None, None)) for b, i in names]
    bounds = [(lo if lo is not None else -400, hi if hi is not None else 400) for lo, hi in bounds]
    goal = [(bone, p, np.array(target, dtype=float), w) for bone, p, target, w in marks]
    x0 = np.clip(x0, [lo for lo, _ in bounds], [hi for _, hi in bounds])

    def posed(x):
        for b in start:
            pose["rot"][b] = list(start[b])
        for (b, i), v in zip(names, x):
            pose["rot"][b][i] = v
        return pose

    def cost(x):
        q = posed(x)
        c = 0.0
        for bone, p, target, w in goal:
            d = point(q, bone, p) - target
            c += w * float(d @ d)
        return c + keep * float((x - x0) @ (x - x0)) / len(x)

    best = minimize(cost, x0, method="Powell", bounds=bounds, options={"xtol": 0.02, "ftol": 1e-6, "maxfev": 6000})
    q = posed(best.x)
    return {b: tuple(round(v, 1) for v in q["rot"][b]) for b in start}


def blend(a, b, k):
    """Between two poses of the same bones: k = 0 is a, 1 is b."""
    return {bone: tuple(x + (y - x) * k for x, y in zip(a[bone], b[bone])) for bone in a}


def once(build):
    """A movement built once per run: the solved ones take a while, and the tools ask for each more than once."""
    import copy
    made = []

    def get():
        if not made:
            made.append(build())
        return copy.deepcopy(made[0])
    get.__name__, get.__doc__ = build.__name__, build.__doc__
    return get


def ahead(p, dx=0.0, dy=0.0, dz=0.0):
    return (p[0] + dx, p[1] + dy, p[2] + dz)


def left(p):
    """A pose of the right arm as the left one takes it."""
    return {b[:-2] + "_l": (v[0], -v[1], -v[2]) for b, v in p.items()}


TUFT_REST = {name: rest for name, _, rest, _, _ in TUFTS}
WISPS = {"wisp": (14, 0, -10), "wisp2": (-12, 0, 18)}


def hair(tr, t, up=0.0, back=0.0, out=0.0):
    """His hair at t: `up` stands every lock that far towards straight up (1: on end), `back` lays it
    back against his head (1: flat), `out` throws it further out to the sides."""
    for name, (rx, ry, rz) in list(TUFT_REST.items()) + list(WISPS.items()):
        side = -1 if rz < 0 else 1
        tr.key(name, t, -rx * up - back * (40 + rx * 0.3), 0, -rz * up - back * rz * 0.7 + out * side * 22)


def settle(tr, t, k=1.0, every=0.14, n=4, up=0.0):
    """The hair springs back after a jolt: a few swings, each smaller, from `k` (as hair() takes `up`)."""
    for i in range(n + 1):
        hair(tr, t + i * every, up=up + k * (-0.45) ** i if i < n else up)


def size_keys(tr, bone, rows):
    for t, s in rows:
        tr.size(bone, t, s)


# ------------------------------------------------------------------------------------------
# small moments


def lens_peek():
    """He pulls the lens out before his eye to look closer: the eye swims huge behind it, looks about, blinks."""
    tr = begin(5.6)
    put(tr, 0, {"hand_r": ZERO})
    tr.keys("head", [(0, *HEAD), (0.5, 4, -4, 3), (1.5, 10, 0, 0), (2.1, 10, -16, 2), (2.6, 9, -15, 2), (3.0, 10, 14, -2), (3.5, 9, 12, -2),
                     (3.9, 8, 0, 0), (4.4, 0, -4, 4), (4.8, 4, -6, 5), (5.3, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (0.6, 0, 0, 0), (1.5, 6, 0, 0), (3.8, 6, 0, 0), (4.5, -1, 0, 0), (5.2, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    # the lens comes out and grows, wobbles while he looks about, and goes back
    for t, d, s in ((0, 0, 1), (1.1, 0, 1), (1.5, -3.0, 1.55), (1.7, -2.6, 1.45), (2.3, -2.8, 1.6), (2.8, -2.5, 1.45), (3.4, -2.9, 1.62), (3.75, -2.7, 1.5), (4.15, 0, 1), (tr.seconds, 0, 1)):
        tr.move("lens", t, 0, d * 0.15, d)
        tr.size("lens", t, s)
    hold = {"hand_r": (0, 0, 18)}
    start = {"arm_r": (-120, 0, 10), "fore_r": (-60, 0, 0)}
    for t in (1.1, 1.5, 1.7, 2.3, 2.8, 3.4, 3.75, 4.15):
        put(tr, t, reach(tr, t, PINCH_R, ahead(where(tr, t, LENS_RIM), -0.4, -0.6, 0.2), start, hold["hand_r"]))
    put(tr, 0, BACK_R)
    put(tr, 0.35, OUT_R)
    put(tr, 0.75, {"arm_r": (-70, 0, 20), "fore_r": (-60, 0, 0), "hand_r": (0, 0, 10)})
    put(tr, 4.55, {"arm_r": (-30, 0, 18), "fore_r": (-40, 0, 0), "hand_r": ZERO})
    put(tr, 4.9, OUT_R)
    put(tr, 5.35, BACK_R)
    put(tr, tr.seconds, BACK_R)
    tr.show("lens_eye", [(0, None), (1.42, "eye_big"), (2.55, None), (2.68, "eye_big"), (4.05, None)])
    tr.show("eyes", blinks([0.4]) + [(1.3, "eyes_wide"), (4.05, None)] + blinks([4.3]) + [(4.5, "eyes_happy"), (5.1, None)])
    tr.show("mouth", [(0, None), (1.45, "mouth_o"), (2.1, "mouth_pout"), (3.4, "mouth_o"), (3.9, None), (4.45, "mouth_smile"), (5.2, None)])
    return tr


def ear_pencil(tr, t):
    """The right hand at the pencil behind his ear."""
    return reach(tr, t, PINCH_R, ahead(where(tr, t, ("ear_pencil", (-5.4, 31.4, -1.0))), -0.3, -0.3, 0), {"arm_r": (-120, 0, 30), "fore_r": (-70, 0, 0)})


def take_pencil(tr, t_take, t_back):
    """The pencil goes from behind his ear into his hand at one moment and back at the other."""
    size_keys(tr, "ear_pencil", [(0, 1), (t_take - 0.01, 1), (t_take + 0.01, 0), (t_back - 0.01, 0), (t_back + 0.01, 1), (tr.seconds, 1)])
    tr.show("pencil", [(0, None), (t_take, "pencil"), (t_back, None)])


def jar_whistle():
    """He whistles up at his jar, two notes; the thing inside answers with two flashes. He tries three; it
    answers three and lights up the air. Delight."""
    tr = begin(6.0)
    tr.keys("head", [(0, *HEAD), (0.5, -10, -4, 2), (0.9, -24, 0, 0), (1.05, -27, 0, 3), (1.25, -24, 0, -2), (1.5, -26, 0, 0), (2.1, -26, 4, 0), (2.3, -22, 6, -6),
                     (2.65, -26, 0, 0), (2.8, -28, 0, 3), (2.95, -25, 0, -3), (3.1, -28, 0, 3), (3.4, -26, 0, 0), (4.3, -24, 2, -6), (4.55, -18, 0, 4), (4.8, -20, 0, -3),
                     (5.4, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (0.5, -2, 0, 0), (0.9, -7, 0, 0), (2.1, -7, 0, 0), (2.3, -5, 0, 0), (2.6, -8, 0, 0), (4.3, -8, 0, 0), (4.5, -4, 0, 0),
                     (4.7, -7, 0, 0), (4.9, -4, 0, 0), (5.5, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    # he rocks up onto his toes for the notes, down for the answers
    for t, d in ((0, 0), (0.85, 0), (1.05, 0.5), (1.3, 0.1), (1.5, 0), (2.65, 0), (2.85, 0.6), (3.15, 0.2), (3.4, 0), (4.45, 0), (4.6, 0.6), (4.75, 0), (4.9, 0.4), (5.1, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, d, 0)
    tr.show("mouth", [(0, None), (0.85, "mouth_o"), (1.0, "mouth_pout"), (1.08, "mouth_o"), (1.3, None), (1.75, "mouth_o"), (2.0, None), (2.3, "mouth_grin"), (2.55, None),
                      (2.7, "mouth_o"), (2.82, "mouth_pout"), (2.9, "mouth_o"), (3.0, "mouth_pout"), (3.08, "mouth_o"), (3.25, None), (3.9, "mouth_wide"), (4.3, "mouth_grin"), (5.3, None)])
    tr.show("eyes", blinks([0.3]) + [(1.45, "eyes_wide"), (2.25, "eyes_happy"), (2.6, None), (3.4, "eyes_wide"), (4.2, "eyes_happy"), (5.1, None)] + blinks([5.5]))
    tr.show("jar", [(0, None), (1.5, "jar_bright"), (1.62, None), (1.78, "jar_bright"), (1.9, None),
                    (3.45, "jar_bright"), (3.55, None), (3.68, "jar_bright"), (3.78, None), (3.9, "jar_bright"), (4.9, None)])
    tr.show("jar_glow", [(0, None), (3.95, "jar_glow"), (4.75, None)])
    tr.keys("lure", [(0, 0, 0, 0), (1.45, 0, 0, 0), (1.55, 6, 0, 0), (1.7, -2, 0, 0), (1.85, 6, 0, 0), (2.2, -3, 0, 0), (2.6, 0, 0, 0), (3.4, 0, 0, 0),
                     (3.5, 6, 0, 3), (3.62, -2, 0, -2), (3.74, 6, 0, 3), (3.86, -2, 0, -2), (4.0, 8, 0, 4), (4.5, -4, 0, -2), (5.0, 2, 0, 1), (5.5, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    size_keys(tr, "lure", [(0, 1), (3.85, 1), (4.0, 1.2), (4.25, 1.08), (4.5, 1.16), (4.85, 1.0), (tr.seconds, 1)])
    return tr


BOOK_PAGE = ("hand_l", (5.5, 14.5, -2.25))     # the middle of the open book in his left hand
BOOK_UP = ("hand_l", (5.5, 14.5, -3.25))       # a unit above it
BOOK_SPINE = ("hand_l", (5.5, 16.0, -2.25))    # along the spine, towards his wrist
NIB = ("hand_r", (-5.5, 14.25, 2.25))          # the pencil's point, when he holds it
ERASER = ("hand_r", (-5.5, 14.25, -1.75))


ELBOW_R = ("fore_r", (-5.5, 20.0, -0.5))


def hold_book(tr, t, at=(1.0, 22.0, -9.0)):
    """The left arm holding the book open before his chest, pages up, the spine running across him."""
    p = where(tr, t, ("body", at))
    return solve(tr, t, [BOOK_PAGE + (p, 1.0), BOOK_UP + (ahead(p, 0, 1, 0), 1.0), BOOK_SPINE + (ahead(p, 1.5, 0, 0), 0.5)],
                 {"arm_l": (-30, 0, 0), "fore_l": (-80, 0, 0), "hand_l": (0, 0, 0)})


def write_at(tr, t, dx=0.0, dz=0.0, lift=0.15):
    """The right hand with the pencil's point on the page, dx across it and dz along it."""
    q = ahead(where(tr, t, BOOK_PAGE), dx, 0, dz)
    up = ahead(where(tr, t, BOOK_UP), dx, lift, dz)
    q = tuple(a + (b - a) * lift for a, b in zip(q, up)) if lift > 0.15 else ahead(q, 0, 0.2, 0)
    elbow = where(tr, t, ("body", (-7.0, 19.0, -2.0)))
    return solve(tr, t, [NIB + (q, 1.0), ERASER + (ahead(q, -1.6, 3.0, 1.6), 0.3), ELBOW_R + (elbow, 0.15)],
                 {"arm_r": (-30, 0, 10), "fore_r": (-100, 0, 0), "hand_r": (30, 0, -10)})


@once
def scribble():
    """Out come the notebook and the pencil from behind his ear: he writes, thinks with the pencil on his chin,
    adds a line, underlines it, and puts everything back where it lives."""
    tr = begin(8.0)
    put(tr, 0, {"hand_r": ZERO, "hand_l": ZERO})
    tr.keys("head", [(0, *HEAD), (0.5, 6, 10, 2), (0.9, 4, -14, 6), (1.5, 22, 14, 4), (3.2, 24, 16, 2), (3.6, 4, 4, -2), (4.5, -10, -6, 6), (4.9, 20, 14, 4),
                     (5.6, 24, 16, 2), (5.85, 12, 12, 2), (6.0, 24, 14, 2), (6.4, 8, -10, 4), (7.0, 6, 6, 3), (7.6, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (1.5, 4, 6, 0), (3.4, 4, 6, 0), (4.5, -2, 0, 0), (5.0, 4, 6, 0), (6.2, 4, 6, 0), (7.2, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    # the left hand: notebook out of the pocket and up before his chest
    put(tr, 0, BACK_L)
    put(tr, 0.35, OUT_L)
    pocket = reach(tr, 0.8, GRIP_L, ahead(where(tr, 0.8, ("pocket_book", (2.625, 12.8, -3.1))), 0, 0.6, -0.3), left({"arm_r": (-14, 0, 6), "fore_r": (-24, 0, 0)}))
    put(tr, 0.75, pocket)
    put(tr, 0.9, pocket)
    book = hold_book(tr, 1.5)
    put(tr, 1.4, book)
    put(tr, 5.9, book)
    put(tr, 6.5, pocket)
    put(tr, 6.65, pocket)
    put(tr, 7.1, OUT_L)
    put(tr, 7.6, BACK_L)
    put(tr, tr.seconds, BACK_L)
    size_keys(tr, "pocket_book", [(0, 1), (0.85, 1), (0.87, 0), (6.6, 0), (6.62, 1), (tr.seconds, 1)])
    tr.show("book", [(0, None), (0.86, "book_shut"), (1.35, "book"), (5.95, "book_shut"), (6.61, None)])
    # the right hand: the pencil from behind the ear, writing, the chin, writing, an underline, back behind the ear
    put(tr, 0, BACK_R)
    put(tr, 0.3, OUT_R)
    put(tr, 0.8, ear_pencil(tr, 0.8))
    put(tr, 0.95, ear_pencil(tr, 0.95))
    put(tr, 6.3, ear_pencil(tr, 6.3))
    put(tr, 6.45, ear_pencil(tr, 6.45))
    take_pencil(tr, 0.91, 6.41)
    lines = [(write_at(tr, 1.6, -0.9, z), write_at(tr, 1.6, 0.9, z)) for z in (-0.8, 0.0)]
    put(tr, 1.3, write_at(tr, 1.3, -0.9, -0.8, 1.5))
    t = 1.6
    for a, b in lines:                                 # along a line in small hooks, and back for the next
        for i in range(8):
            put(tr, t, blend(a, b, i / 7 + (0.04 if i % 2 else -0.04)))
            t += 0.1
        t += 0.12
    chin = reach(tr, 3.9, ERASER, ahead(where(tr, 3.9, CHIN), -0.2, -0.2, -0.3), {"arm_r": (-60, 0, 20), "fore_r": (-110, 0, 0)}, (0, 0, 0))
    put(tr, 3.6, write_at(tr, 3.6, 0, 0.6, 2.0))
    put(tr, 3.95, chin)
    for i, tt in enumerate((4.15, 4.35, 4.55)):        # tap, tap, tap on the chin
        p = dict(chin)
        p["hand_r"] = (0, 0, 14 if i % 2 == 0 else 0)
        put(tr, tt, p)
    put(tr, 4.7, chin)
    a, b = write_at(tr, 5.0, -0.9, 0.7), write_at(tr, 5.0, 0.5, 0.7)
    put(tr, 4.95, write_at(tr, 4.95, -0.9, 0.7, 1.2))
    for i in range(5):
        put(tr, 5.05 + i * 0.1, blend(a, b, i / 4 + (0.05 if i % 2 else -0.05)))
    under_a, under_b = write_at(tr, 5.6, -0.9, 1.2), write_at(tr, 5.6, 0.9, 1.2)
    put(tr, 5.6, under_a)
    put(tr, 5.8, under_b)                              # and a line under it
    put(tr, 6.0, write_at(tr, 6.0, 0.9, 1.2, 1.5))
    put(tr, 6.95, OUT_R)
    put(tr, 7.5, BACK_R)
    put(tr, tr.seconds, BACK_R)
    tr.show("eyes", blinks([0.5, 2.5]) + [(3.7, "eyes_right"), (4.75, None), (5.95, "eyes_happy"), (6.4, None)] + blinks([7.2]))
    mouth = [(0, None)]
    t = 1.65
    while t < 3.2:                                     # he mutters what he writes
        mouth += [(t, "mouth_open"), (t + 0.12, None)]
        t += 0.42
    mouth += [(3.7, "mouth_pout"), (4.7, None), (5.1, "mouth_open"), (5.2, None), (5.95, "mouth_grin"), (6.6, "mouth_smile"), (7.4, None)]
    tr.show("mouth", mouth)
    return tr


def sniff_vial():
    """He takes a tube from his strap, sniffs it, and it bites back; he shakes it off, and finds it interesting."""
    tr = begin(6.6)
    put(tr, 0, {"hand_r": ZERO})
    vial = ahead(where(tr, 0.9, ("vial_a", (-2.375, 21.75, -2.3))), 0, 0.4, -0.4)
    take = reach(tr, 0.9, PINCH_R, vial, {"arm_r": (-40, 0, 20), "fore_r": (-80, 0, 0)}, (0, 0, 0))
    cork = ("hand_r", (-5.5, 14.275, -4.0))
    tr.keys("head", [(0, *HEAD), (0.6, 14, -6, 2), (1.1, 16, -6, 2), (1.6, 4, -2, 2), (1.9, 10, 0, 0), (2.1, 8, 0, 0), (2.25, 11, 0, 0), (2.4, 9, 0, 0),
                     (2.52, -24, 24, -6), (2.9, -18, 22, -4), (3.2, -6, 30, 0), (3.4, -6, 8, 0), (3.6, -6, 28, 0), (3.8, -6, 12, 0), (4.1, 2, 0, 0),
                     (4.6, 8, 6, 8), (5.2, 4, -4, 4), (5.9, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (0.8, 3, 0, 0), (2.4, 4, 0, 0), (2.55, -8, 0, 0), (3.0, -6, 0, 0), (3.6, -2, 0, 0), (4.4, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("root", [(0, 0, 0, 0), (2.5, 0, 0, 0), (2.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    for t, d in ((0, 0), (2.5, 0), (2.62, 0.8), (3.2, 0.5), (4.0, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, 0, d)                    # a little step back
    under_nose = lambda t: ahead(where(tr, t, NOSE), -0.2, -1.3, -1.0)
    up = {"arm_r": (-60, 0, 20), "fore_r": (-110, 0, 0)}
    put(tr, 0, BACK_R)
    put(tr, 0.35, OUT_R)
    put(tr, 0.8, take)
    put(tr, 1.0, take)
    nose_hold = (0, 0, 0)
    for t in (1.55, 1.9, 2.1, 2.25, 2.4):
        put(tr, t, reach(tr, t, cork, under_nose(t), up, nose_hold))
    away = {"arm_r": (-62, 0, 62), "fore_r": (-14, 0, 0), "hand_r": (0, 0, 0)}   # held off at arm's length
    put(tr, 2.6, away)
    put(tr, 3.9, away)
    look = reach(tr, 4.6, cork, ahead(where(tr, 4.6, NOSE), -2.5, 0.8, -5.5), up, (0, 0, 0))
    put(tr, 4.5, look)
    put(tr, 4.9, look)
    back = reach(tr, 5.4, PINCH_R, vial, {"arm_r": (-40, 0, 20), "fore_r": (-80, 0, 0)}, (0, 0, 0))
    put(tr, 5.4, back)
    put(tr, 5.5, back)
    put(tr, 5.95, OUT_R)
    put(tr, 6.35, BACK_R)
    put(tr, tr.seconds, BACK_R)
    size_keys(tr, "vial_a", [(0, 1), (0.95, 1), (0.97, 0), (5.45, 0), (5.47, 1), (tr.seconds, 1)])
    tr.show("tube_r", [(0, None), (0.96, "tube_a"), (5.46, None)])
    hair(tr, 0)
    hair(tr, 2.45)
    hair(tr, 2.58, up=0.8, out=0.5)
    hair(tr, 2.9, up=0.75, out=0.4)
    settle(tr, 3.1, 0.75, 0.16, 4)
    hair(tr, tr.seconds)
    tr.show("eyes", blinks([0.4]) + [(1.6, "eyes_half"), (2.5, "eyes_wide"), (3.1, "eyes_shut"), (3.9, None), (4.5, "eyes_wide"), (4.95, "eyes_happy"), (5.5, None)] + blinks([6.0]))
    tr.show("mouth", [(0, None), (1.85, "mouth_pout"), (2.0, None), (2.15, "mouth_pout"), (2.3, None), (2.5, "mouth_wide"), (3.0, "mouth_pout"), (4.0, None),
                      (4.5, "mouth_o"), (4.95, "mouth_smile"), (6.0, None)])
    return tr


def ponder():
    """A question: he strokes his little beard, eyes up, taps his chin with a finger, and nods it through."""
    tr = begin(6.0)
    put(tr, 0, {"hand_r": ZERO})
    tr.keys("head", [(0, *HEAD), (0.6, -2, -4, 6), (1.4, -12, -10, 8), (2.6, -14, -14, 10), (3.4, -10, -6, 4), (4.0, -12, 2, 2), (4.4, 4, 0, 0), (4.6, -2, 0, 0),
                     (4.8, 5, 0, 0), (5.6, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (1.2, -3, -4, 0), (3.6, -3, -4, 0), (4.6, 1, 0, 0), (5.4, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    beard = lambda t, d: reach(tr, t, ("hand_r", (-5.5, 13.6, -1.6)), ahead(where(tr, t, CHIN), -0.1, d, -0.3), {"arm_r": (-50, 0, 18), "fore_r": (-115, 0, 0)}, (10, 0, 6))
    put(tr, 0, BACK_R)
    put(tr, 0.35, OUT_R)
    put(tr, 0.8, {"arm_r": (-40, 0, 18), "fore_r": (-80, 0, 0), "hand_r": (10, 0, 6)})
    for i, t in enumerate((1.1, 1.45, 1.8, 2.15, 2.5)):                # stroke, stroke, stroke
        put(tr, t, beard(t, 0.6 if i % 2 == 0 else -0.9))
    tip = lambda t, d: reach(tr, t, TIP_R, ahead(where(tr, t, CHIN), -0.4 + d * 0.1, 0.1, -0.5 - d), {"arm_r": (-50, 0, 18), "fore_r": (-120, 0, 0)}, (20, 0, 0))
    for t, d in ((2.8, 0.8), (3.0, 0.0), (3.2, 0.8), (3.4, 0.0), (3.6, 0.8), (3.8, 0.0)):
        put(tr, t, tip(t, d))
    put(tr, 4.3, {"arm_r": (-50, 0, 18), "fore_r": (-80, 0, 0), "hand_r": (0, 0, 0)})
    put(tr, 4.9, OUT_R)
    put(tr, 5.5, BACK_R)
    put(tr, tr.seconds, BACK_R)
    tr.show("point_r", [(0, None), (2.65, "point_r"), (4.2, None)])
    tr.show("eyes", [(0, None), (1.0, "eyes_right"), (2.4, "eyes_half"), (2.6, "eyes_right"), (3.9, None), (4.35, "eyes_shut"), (4.5, "eyes_happy"), (5.2, None)])
    tr.show("mouth", [(0, None), (1.1, "mouth_pout"), (2.7, None), (3.0, "mouth_pout"), (3.9, None), (4.4, "mouth_smile"), (5.4, None)])
    return tr


def cold_hands():
    """Cold even in fingerless gloves: he blows into his hands, rubs them, and stamps a foot."""
    tr = begin(6.0)
    put(tr, 0, {"hand_r": ZERO, "hand_l": ZERO})
    cup_r = reach(tr, 1.0, ("hand_r", (-5.0, 13.5, -1.0)), ahead(where(tr, 1.0, MOUTH), -0.5, -0.6, -1.4), {"arm_r": (-50, 0, 20), "fore_r": (-115, 0, 0)}, (0, 0, -20))
    cup_l = reach(tr, 1.0, ("hand_l", (5.0, 13.5, -1.0)), ahead(where(tr, 1.0, MOUTH), 0.6, -0.6, -1.4), left({"arm_r": (-50, 0, 20), "fore_r": (-115, 0, 0)}), (0, 0, 20))
    for side, back, out, cup in (("r", BACK_R, OUT_R, cup_r), ("l", BACK_L, OUT_L, cup_l)):
        put(tr, 0, back)
        put(tr, 0.35 if side == "r" else 0.45, out)
        put(tr, 1.0, cup)
        put(tr, 2.2, cup)
    def rub(t, k):
        p = where(tr, t, ("body", (0, 21.5, -8.5)))
        r = solve(tr, t, [("hand_r", (-4.5, 14.75, -0.5), ahead(p, -0.15, 0.9 * k, 0), 1.0), ("hand_r", (-5.5, 13.0, -0.5), ahead(p, -0.6, 0.9 * k - 0.6, -2.6), 0.4)],
                  {"arm_r": (-38, 0, 22), "fore_r": (-80, 0, 0), "hand_r": (0, 0, -24)})
        l = solve(tr, t, [("hand_l", (4.5, 14.75, -0.5), ahead(p, 0.15, -0.9 * k, 0), 1.0), ("hand_l", (5.5, 13.0, -0.5), ahead(p, 0.6, -0.9 * k - 0.6, -2.6), 0.4)],
                  left({"arm_r": (-38, 0, 22), "fore_r": (-80, 0, 0), "hand_r": (0, 0, -24)}))
        return {**r, **l}
    a, b = rub(2.6, 1), rub(2.6, -1)
    for i in range(7):                                 # rubbing: one hand up while the other goes down
        put(tr, 2.45 + i * 0.15, a if i % 2 == 0 else b)
    for side, back, out in (("r", BACK_R, OUT_R), ("l", BACK_L, OUT_L)):
        put(tr, 3.6, {"arm_" + side: (-14, 0, 12 if side == "r" else -12), "fore_" + side: (-40, 0, 0), "hand_" + side: ZERO})
        put(tr, 4.9 if side == "r" else 5.05, out)
        put(tr, 5.35 if side == "r" else 5.5, back)
        put(tr, tr.seconds, back)
    tr.keys("head", [(0, *HEAD), (0.6, 4, -2, 0), (1.0, 10, 0, 0), (1.3, 12, 0, 0), (1.6, 10, 0, 0), (1.9, 12, 0, 0), (2.2, 9, 0, 0), (2.5, 6, 6, 4), (3.5, 6, -4, 4),
                     (3.9, 10, 0, 0), (4.6, 4, 0, -3), (5.4, *HEAD), (tr.seconds, *HEAD)])
    shiver = [(0, 0, 0, 0), (0.15, 2, 0, 0)]
    for i in range(6):
        shiver.append((0.2 + i * 0.05, 2, 0, 1.5 if i % 2 == 0 else -1.5))
    shiver += [(0.55, 3, 0, 0), (2.2, 5, 0, 0), (3.6, 3, 0, 0), (3.9, 2, 0, 0), (4.1, 2, 0, 2), (4.5, 2, 0, -2), (5.0, 0, 0, 0), (tr.seconds, 0, 0, 0)]
    tr.keys("body", shiver)
    # the stamp: the right foot up and down, then the left
    for bone, rows in (("leg_r", [(3.7, -9, 0, 3), (3.9, -34, 0, 3), (4.05, -9, 0, 3), (4.4, -9, 0, 3)]),
                       ("shin_r", [(3.7, 15, 0, 0), (3.9, 40, 0, 0), (4.05, 15, 0, 0), (4.4, 15, 0, 0)]),
                       ("leg_l", [(4.15, -7, 0, -3), (4.35, -32, 0, -3), (4.5, -7, 0, -3), (4.8, -7, 0, -3)]),
                       ("shin_l", [(4.15, 13, 0, 0), (4.35, 38, 0, 0), (4.5, 13, 0, 0), (4.8, 13, 0, 0)])):
        tr.keys(bone, rows + [(tr.seconds, *rows[-1][1:])])
    for t, d in ((0, 0), (3.8, 0), (3.9, 0.35), (4.05, -0.15), (4.15, 0), (4.35, 0.35), (4.5, -0.15), (4.65, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, d, 0)
    tr.show("eyes", [(0, None), (0.12, "eyes_shut"), (0.55, None), (1.0, "eyes_half"), (2.3, None), (2.5, "eyes_happy"), (3.5, None), (3.85, "eyes_shut"), (4.6, None)] + blinks([5.3]))
    tr.show("mouth", [(0, None), (0.15, "mouth_pout"), (0.55, None), (1.05, "mouth_o"), (1.5, None), (1.65, "mouth_o"), (2.1, None), (2.5, "mouth_grin"), (3.5, None), (3.85, "mouth_pout"), (4.6, "mouth_smile"), (5.4, None)])
    return tr


SCARF_MID = ("scarf", (2.4, 20.0, -4.2))       # where the scarf's two lengths meet
SCARF_END = ("scarf_tip", (2.4, 15.75, -4.2))
PALM_UP_L = ("hand_l", (5.5, 14.25, -1.6))     # a point before the left fist: up when he holds a hand out palm up


def fly_to(tr, t, p, bone="fly"):
    """Keys what flies about him (the bone "fly", or "puff") to a place in the world at t."""
    turn, origin = chain(at(tr, t), "root")
    d = turn.T @ (np.array(p, dtype=float) - origin)
    tr.move(bone, t, *[float(v) for v in d])


def lens_to(tr, t, d=0.0, s=1.0, flip=0.0):
    """The lens at t: d units out before his eye, s times its size, flipped up by `flip` degrees on its hinge."""
    tr.move("lens", t, 0, d * 0.15, -d)
    tr.size("lens", t, s)
    tr.key("lens", t, -flip, 0, 0)


@once
def polish_lens():
    """He breathes on his lens, it fogs, and he polishes it with the end of his scarf till it shines."""
    tr = begin(7.2)
    put(tr, 0, {"hand_r": ZERO, "hand_l": ZERO})
    tr.keys("head", [(0, *HEAD), (0.6, 4, -4, 3), (1.2, 8, -2, 0), (1.5, 12, 0, 0), (2.0, 6, 0, -4), (4.2, 6, 0, 4), (4.6, 0, -6, 2), (5.1, -4, -8, 6), (5.9, 2, -8, 5),
                     (6.6, *HEAD), (tr.seconds, *HEAD)])
    for t, d, sz in ((0, 0, 1), (0.9, 0, 1), (1.3, 1.5, 1.1), (4.4, 1.5, 1.1), (4.8, 0, 1), (tr.seconds, 0, 1)):
        lens_to(tr, t, d, sz)
    tr.show("lens_fog", [(0, None), (1.62, "fog"), (3.0, None)])
    # the right hand holds the lens out by its rim the while
    hold = lambda t: reach(tr, t, PINCH_R, ahead(where(tr, t, LENS_RIM), -0.4, -0.6, 0.2), {"arm_r": (-120, 0, 10), "fore_r": (-60, 0, 0)}, (0, 0, 18))
    put(tr, 0, BACK_R)
    put(tr, 0.35, OUT_R)
    put(tr, 0.7, {"arm_r": (-70, 0, 20), "fore_r": (-60, 0, 0), "hand_r": (0, 0, 10)})
    for t in (0.95, 1.3, 2.0, 3.0, 4.4, 4.8):
        put(tr, t, hold(t))
    put(tr, 5.3, {"arm_r": (-30, 0, 18), "fore_r": (-40, 0, 0), "hand_r": ZERO})
    put(tr, 5.75, OUT_R)
    put(tr, 6.2, BACK_R)
    put(tr, tr.seconds, BACK_R)
    # the left hand takes the scarf where its lengths meet and rubs it round on the glass
    put(tr, 0, BACK_L)
    put(tr, 0.5, OUT_L)
    grab = reach(tr, 1.4, PINCH_L, ahead(where(tr, 1.4, SCARF_MID), 0.3, 0, -0.5), left({"arm_r": (-30, 0, 10), "fore_r": (-70, 0, 0)}))
    put(tr, 1.3, grab)
    put(tr, 1.5, grab)
    tr.keys("scarf", [(0, 0, 0, 0), (1.5, 0, 0, 0)])
    tr.keys("scarf_tip", [(0, 0, 0, 0), (1.5, 0, 0, 0)])
    for b in ("scarf", "scarf_tip"):                   # its full length until he pulls it out
        tr.size(b, 0, 1)
        tr.size(b, 1.5, 1)
    keys = []
    for i in range(12):                                # three rounds on the glass
        t = 1.9 + i * 0.12
        a = i * math.pi / 2
        keys.append((t, ahead(where(tr, t, LENS), 0.6 * math.cos(a), 0.6 * math.sin(a), -0.7)))
    keys.append((3.6, ahead(where(tr, 3.6, LENS), 0.5, -0.6, -0.8)))
    start = {"scarf": (-120, 0, 30)}
    for t, q in keys:
        pose = at(tr, t)
        sc = anim.reach(figure, pose, "scarf", SCARF_MID[1], q, {"scarf": "xz"}, start)
        start = sc
        tr.key("scarf", t, *sc["scarf"])
        tr.key("scarf_tip", t, -sc["scarf"][0] * 0.8, 0, -sc["scarf"][2] * 0.5)
        dist = float(np.linalg.norm(np.array(q) - where(tr, t, ("scarf", JOINT["scarf"][0]))))
        tr.size("scarf", t, 1, max(1.0, dist / 5.5), 1)
        tr.size("scarf_tip", t, 1, 1 / max(1.0, dist / 5.5), 1)
        put(tr, t, reach(tr, t, PINCH_L, ahead(where(tr, t, SCARF_MID), 0.2, 0, -0.3), left({"arm_r": (-70, 0, 30), "fore_r": (-100, 0, 0)}), (0, 0, 0)))
    for t, r, k in ((4.0, (-40, 0, 10), 1.0), (4.35, (18, 0, -6), 1.0), (4.7, (-8, 0, 3), 1.0), (5.05, (4, 0, -1), 1.0), (5.4, (0, 0, 0), 1.0), (tr.seconds, (0, 0, 0), 1.0)):
        tr.key("scarf", t, *r)                         # let go: it drops and swings out
        tr.key("scarf_tip", t, -r[0] * 0.5, 0, 0)
        tr.size("scarf", t, 1, k, 1)
        tr.size("scarf_tip", t, 1, 1 / k, 1)
    put(tr, 4.0, left({"arm_r": (-40, 0, 20), "fore_r": (-70, 0, 0), "hand_r": ZERO}))
    put(tr, 4.6, OUT_L)
    put(tr, 5.1, BACK_L)
    put(tr, tr.seconds, BACK_L)
    tr.show("eyes", blinks([0.4]) + [(1.3, "eyes_half"), (1.9, "eyes_shut"), (3.7, None)] + blinks([4.9, 5.15]) + [(5.4, "eyes_happy"), (6.2, None)])
    tr.show("mouth", [(0, None), (1.35, "mouth_wide"), (1.75, "mouth_o"), (1.95, "mouth_pout"), (3.7, None), (5.3, "mouth_smile"), (6.4, None)])
    return tr


@once
def flake_peer():
    """A snowflake comes down; he holds out his hand for it, looks at it through the lens, and it melts."""
    tr = begin(7.6)
    put(tr, 0, {"hand_l": ZERO})
    tr.keys("head", [(0, *HEAD), (0.4, -18, 10, 2), (0.9, -12, 12, -2), (1.3, 4, 14, 2), (1.7, 14, 14, 0), (2.3, 16, 8, 4), (3.0, 14, 10, -4), (3.7, 16, 6, 3),
                     (4.3, 18, 6, 0), (4.8, 6, 2, 6), (5.3, 2, -4, 8), (6.2, 2, -8, 5), (7.0, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (1.6, 0, 0, 0), (2.3, 6, 4, 0), (4.4, 6, 4, 0), (4.9, 9, 0, 0), (5.4, 4, 0, 0), (6.4, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    out = lambda t, p: solve(tr, t, [GRIP_L + (where(tr, t, ("body", p)), 1.0), PALM_UP_L + (ahead(where(tr, t, ("body", p)), 0, 1.0, 0), 0.6)],
                             left({"arm_r": (-40, 0, 10), "fore_r": (-60, 0, 0), "hand_r": (0, 0, 0)}))
    low = out(1.3, (4.5, 20.0, -11.0))
    put(tr, 0, BACK_L)
    put(tr, 0.4, OUT_L)
    put(tr, 1.0, low)
    put(tr, 1.7, low)
    near = solve(tr, 2.4, [GRIP_L + (ahead(where(tr, 2.4, LENS), 1.2, -2.2, -4.2), 1.0), PALM_UP_L + (ahead(where(tr, 2.4, LENS), 1.2, -1.2, -4.4), 0.6)],
                 left({"arm_r": (-70, 0, 0), "fore_r": (-100, 0, 0), "hand_r": (0, 0, 0)}))
    put(tr, 2.4, near)
    put(tr, 4.2, near)
    put(tr, 4.9, low)
    put(tr, 5.3, low)
    put(tr, 5.9, OUT_L)
    put(tr, 6.5, BACK_L)
    put(tr, tr.seconds, BACK_L)
    # the flake: down out of the sky with a sway, into his hand
    land = where(tr, 1.65, ("palm_l", (5.5, 14.5, -2.65)))
    for i in range(16):
        t = 0.1 + i * 0.1
        k = i / 15
        fly_to(tr, t, (land[0] + 2.5 * math.sin(i * 0.9) * (1 - k), land[1] + 22 * (1 - k), land[2] - 1.5 * (1 - k)))
        tr.key("fly", t, 0, i * 25.0, math.sin(i) * 20)
    tr.show("air_flake", [(0, None), (0.1, "air_flake"), (1.62, None)])
    tr.show("flake", [(0, None), (1.62, "flake"), (4.75, None)])
    size_keys(tr, "palm_l", [(0, 1), (4.1, 1), (4.7, 0.15), (4.75, 1), (tr.seconds, 1)])
    for t, d, sz in ((0, 0, 1), (1.9, 0, 1), (2.4, 2.2, 1.45), (3.2, 2.5, 1.55), (4.1, 2.3, 1.5), (4.6, 0, 1), (tr.seconds, 0, 1)):
        lens_to(tr, t, d, sz)
    tr.show("lens_eye", [(0, None), (2.35, "eye_big"), (4.55, None)])
    tr.show("eyes", [(0, None), (0.4, "eyes_wide"), (1.6, None), (2.35, "eyes_wide"), (4.55, None), (4.75, "eyes_half"), (5.6, None)] + blinks([6.0]) + [(6.3, "eyes_happy"), (6.9, None)])
    tr.show("mouth", [(0, None), (0.5, "mouth_o"), (1.4, None), (2.4, "mouth_o"), (3.0, "mouth_grin"), (4.2, None), (4.75, "mouth_pout"), (5.8, None), (6.2, "mouth_smile"), (7.0, None)])
    return tr


@once
def wind_test():
    """He licks a finger, holds it up into the air, turns on the spot to feel the wind, and points where it comes from."""
    tr = begin(6.4)
    put(tr, 0, {"hand_r": ZERO})
    lick = reach(tr, 0.9, TIP_R, ahead(where(tr, 0.9, MOUTH), 0, 0.1, -0.4), {"arm_r": (-50, 0, 20), "fore_r": (-125, 0, 0)}, (0, 0, 0))
    up = {"arm_r": (-158, 0, 14), "fore_r": (-22, 0, 0), "hand_r": (0, 0, 0)}
    point = {"arm_r": (-74, 10, 62), "fore_r": (-6, 0, 0), "hand_r": (0, 0, 0)}
    put(tr, 0, BACK_R)
    put(tr, 0.35, OUT_R)
    put(tr, 0.85, lick)
    put(tr, 1.15, lick)
    put(tr, 1.7, up)
    put(tr, 3.6, up)
    put(tr, 4.1, point)
    put(tr, 4.7, point)
    put(tr, 5.3, OUT_R)
    put(tr, 5.8, BACK_R)
    put(tr, tr.seconds, BACK_R)
    tr.show("point_r", [(0, None), (0.6, "point_r"), (5.1, None)])
    tr.show("xmouth", [(0, None), (0.92, "tongue"), (1.12, None)])
    tr.keys("head", [(0, *HEAD), (0.6, 6, -4, 4), (0.9, 8, 0, 0), (1.2, 8, 0, 0), (1.7, -14, -4, 4), (2.4, -16, -10, -6), (3.1, -16, 8, 6), (3.6, -12, 0, 0),
                     (4.1, 0, -18, 4), (4.7, 6, -18, 4), (4.9, -2, -18, 4), (5.6, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("root", [(0, 0, 0, 0), (1.8, 0, 0, 0), (2.6, 0, -22, 0), (3.3, 0, 14, 0), (3.8, 0, -10, 0), (4.3, 0, -16, 0), (5.2, 0, -6, 0), (5.9, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("body", [(0, 0, 0, 0), (1.7, -5, 0, 0), (3.6, -5, 0, 0), (4.1, 2, -6, 0), (4.7, 2, -6, 0), (5.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.show("eyes", [(0, None), (0.8, "eyes_half"), (1.2, None), (1.8, "eyes_shut"), (3.4, None), (3.8, "eyes_wide"), (4.2, "eyes_left"), (4.9, "eyes_happy"), (5.6, None)])
    tr.show("mouth", [(0, None), (1.2, "mouth_pout"), (1.4, None), (1.9, "mouth_o"), (3.4, None), (3.9, "mouth_open"), (4.1, None), (4.2, "mouth_grin"), (5.6, None)])
    return tr


@once
def scarf_toss():
    """The scarf is in his way: he flings its end over his shoulder with a flourish. It slides straight back down."""
    tr = begin(6.0)
    put(tr, 0, {"hand_l": ZERO})
    tr.keys("head", [(0, *HEAD), (0.5, 12, 8, 2), (0.9, 14, 10, 2), (1.5, -6, 10, -6), (1.9, -8, -4, 6), (2.4, -6, -4, 6), (2.7, 4, 14, 2), (3.4, 14, 12, 4),
                     (4.0, 10, 6, 0), (4.6, 4, -6, 6), (5.4, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (0.8, 4, 4, 0), (1.3, 4, 4, 0), (1.6, -6, -8, -3), (2.4, -5, -6, -2), (3.2, 2, 4, 0), (4.5, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    grab = reach(tr, 1.1, PINCH_L, ahead(where(tr, 1.1, SCARF_END), 0.3, 0.8, -0.5), left({"arm_r": (-30, 0, 10), "fore_r": (-60, 0, 0)}))
    fling = {"arm_l": (-175, 0, -30), "fore_l": (-20, 0, 0), "hand_l": (0, 0, 0)}
    put(tr, 0, BACK_L)
    put(tr, 0.45, OUT_L)
    put(tr, 1.0, grab)
    put(tr, 1.2, grab)
    put(tr, 1.55, fling)
    put(tr, 1.95, {"arm_l": (-130, 0, -40), "fore_l": (-40, 0, 0), "hand_l": (0, 0, 0)})      # a flourish
    put(tr, 2.4, {"arm_l": (-60, 0, -40), "fore_l": (-30, 0, 0), "hand_l": (0, 0, 0)})
    put(tr, 3.6, {"arm_l": (-20, 0, -20), "fore_l": (-30, 0, 0), "hand_l": (0, 0, 0)})
    put(tr, 4.6, OUT_L)
    put(tr, 5.1, BACK_L)
    put(tr, tr.seconds, BACK_L)
    # the scarf: up with his hand, over the shoulder, a moment there, then it slips and swings down
    tr.keys("scarf", [(0, 0, 0, 0), (1.15, 0, 0, 0), (1.35, -80, 0, 34), (1.55, -170, 0, 58), (1.75, -205, 0, 52), (2.6, -205, 0, 52), (2.85, -190, 0, 52),
                      (3.05, -150, 0, 44), (3.25, -60, 0, 16), (3.45, 20, 0, -6), (3.75, -14, 0, 4), (4.05, 8, 0, -2), (4.4, -3, 0, 0), (4.8, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("scarf_tip", [(0, 0, 0, 0), (1.15, 0, 0, 0), (1.35, 30, 0, 0), (1.55, 10, 0, 0), (1.75, -60, 0, 0), (2.0, -95, 0, 0), (2.3, -74, 0, 0), (2.6, -82, 0, 0),
                          (2.85, -60, 0, 0), (3.05, -20, 0, 0), (3.25, 30, 0, 0), (3.45, -30, 0, 0), (3.75, 20, 0, 0), (4.05, -10, 0, 0), (4.4, 4, 0, 0), (4.8, 0, 0, 0),
                          (tr.seconds, 0, 0, 0)])        # its end flops down behind his shoulder, and is dragged back over by the rest
    tr.show("eyes", blinks([0.3]) + [(1.6, "eyes_happy"), (2.6, None), (3.1, "eyes_wide"), (3.6, "eyes_half"), (4.5, None)] + blinks([5.0]))
    tr.show("mouth", [(0, None), (1.6, "mouth_grin"), (2.6, None), (3.1, "mouth_o"), (3.6, "mouth_pout"), (4.6, None)])
    return tr


def hum():
    """A theory he likes: he hums it, sways to it, and conducts two bars of it with a finger."""
    tr = begin(6.6)
    beat = 0.5
    head, body, root = [(0, *HEAD), (0.3, *HEAD)], [(0, 0, 0, 0), (0.3, 0, 0, 0)], [(0, 0, 0, 0), (0.3, 0, 0, 0)]
    for i in range(10):
        t = 0.7 + i * beat
        k = 1 if i % 2 == 0 else -1
        head.append((t, HEAD[0] + (4 if i % 3 == 0 else 0), HEAD[1] + 4 * k, HEAD[2] + 7 * k))
        body.append((t, 0, 0, 3 * k))
        root.append((t, 0, 4 * k, 0))
    end = 0.7 + 10 * beat
    tr.keys("head", head + [(end + 0.4, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", body + [(end + 0.3, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("root", root + [(end + 0.3, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("lure", [(0, 0, 0, 0), (0.5, 0, 0, 0)] + [(0.7 + i * beat + 0.15, 0, 0, 6 if i % 2 else -6) for i in range(10)] + [(end + 0.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    # two bars conducted with the right forefinger
    a = {"arm_r": (-60, 0, 26), "fore_r": (-80, 0, 0), "hand_r": (0, 0, 0)}
    b = {"arm_r": (-70, 0, 14), "fore_r": (-100, 0, 0), "hand_r": (0, 0, 20)}
    c = {"arm_r": (-50, 0, 30), "fore_r": (-60, 0, 0), "hand_r": (0, 0, -10)}
    put(tr, 0, BACK_R)
    put(tr, 2.2, BACK_R)
    put(tr, 2.5, OUT_R)
    for i, t in enumerate((2.95, 3.2, 3.45, 3.7, 3.95, 4.2, 4.45)):
        put(tr, t, (a, b, c)[i % 3])
    put(tr, 4.75, {"arm_r": (-110, 0, 20), "fore_r": (-40, 0, 0), "hand_r": (0, 0, 0)})        # and a last flourish up
    put(tr, 5.2, OUT_R)
    put(tr, 5.7, BACK_R)
    put(tr, tr.seconds, BACK_R)
    tr.show("point_r", [(0, None), (2.7, "point_r"), (5.0, None)])
    tr.show("eyes", [(0, None), (0.6, "eyes_happy"), (2.8, "eyes_shut"), (4.8, "eyes_happy"), (end + 0.2, None)])
    mouth = [(0, None)]
    for i in range(10):
        t = 0.7 + i * beat
        mouth += [(t - 0.1, "mouth_o" if i % 4 != 3 else "mouth_pout"), (t + 0.25, "mouth_smile" if i % 2 else "mouth_pout")]
    tr.show("mouth", mouth + [(end, "mouth_smile"), (end + 0.6, None)])
    hair(tr, 0)
    for i in range(10):
        hair(tr, 0.7 + i * beat + 0.12, up=0.12 if i % 2 == 0 else -0.05)
    hair(tr, end + 0.4)
    hair(tr, tr.seconds)
    return tr


@once
def lens_lost():
    """He pushes his lens up to rub his eye, then wants it and cannot find it: pockets, the snow, the strap.
    He scratches his head, and there it is."""
    tr = begin(9.5)
    put(tr, 0, {"hand_r": ZERO, "hand_l": ZERO})
    rim = lambda t: reach(tr, t, PINCH_R, ahead(where(tr, t, LENS_RIM), -0.4, -0.6, 0.2), {"arm_r": (-120, 0, 10), "fore_r": (-60, 0, 0)}, (0, 0, 18))
    put(tr, 0, BACK_R)
    put(tr, 0.35, OUT_R)
    put(tr, 0.75, rim(0.75))
    for t, f in ((0, 0), (0.8, 0), (1.15, 175), (8.0, 175), (8.25, 70), (8.45, 0), (tr.seconds, 0)):
        lens_to(tr, t, 0, 1, f)
    put(tr, 1.15, {"arm_r": (-150, 0, 18), "fore_r": (-60, 0, 0), "hand_r": (0, 0, 0)})
    eye = lambda t, d: reach(tr, t, ("hand_r", (-5.5, 13.0, -1.0)), ahead(where(tr, t, ("head", (-2.0, 30.0, -5.2))), d, 0, -0.3), {"arm_r": (-60, 0, 20), "fore_r": (-120, 0, 0)}, (0, 0, 0))
    for i, t in enumerate((1.5, 1.7, 1.9, 2.1)):      # he rubs his eye
        put(tr, t, eye(t, 0.4 if i % 2 else -0.4))
    # both hands pat the pockets at the hips, the left one the strap, then he looks down round himself
    pat_r = lambda t, d: reach(tr, t, GRIP_R, ahead(where(tr, t, ("skirt", (-2.6, 11.0, -3.6))), 0, d, -0.4), {"arm_r": (-14, 0, 6), "fore_r": (-24, 0, 0)}, (0, 0, 0))
    pat_l = lambda t, d: reach(tr, t, GRIP_L, ahead(where(tr, t, ("skirt", (2.6, 11.0, -3.6))), 0, d, -0.4), left({"arm_r": (-14, 0, 6), "fore_r": (-24, 0, 0)}), (0, 0, 0))
    put(tr, 0, BACK_L)
    put(tr, 2.3, BACK_L)
    put(tr, 2.6, OUT_L)
    for i, t in enumerate((2.6, 2.75, 2.9, 3.05, 3.2)):
        put(tr, t, pat_r(t, 0.8 if i % 2 else 0))
        put(tr, t + 0.12, pat_l(t + 0.12, 0.8 if i % 2 else 0))
    strap = reach(tr, 3.7, GRIP_L, ahead(where(tr, 3.7, ("body", (-1.0, 21.5, -2.3))), 0, 0, -0.7), left({"arm_r": (-40, 0, -10), "fore_r": (-90, 0, 0)}), (0, 0, 0))
    put(tr, 3.7, strap)
    put(tr, 4.1, strap)
    put(tr, 3.6, {"arm_r": (-10, 0, 14), "fore_r": (-30, 0, 0), "hand_r": (0, 0, 0)})
    put(tr, 4.8, {"arm_r": (-10, 0, 14), "fore_r": (-30, 0, 0), "hand_r": (0, 0, 0)})
    put(tr, 4.6, left({"arm_r": (0, 0, 16), "fore_r": (-26, 0, 0), "hand_r": ZERO}))
    put(tr, 5.4, left({"arm_r": (0, 0, 16), "fore_r": (-26, 0, 0), "hand_r": ZERO}))
    put(tr, 5.9, OUT_L)
    put(tr, 6.4, BACK_L)
    put(tr, tr.seconds, BACK_L)
    # the scratch on the head finds it
    scratch = lambda t, d: reach(tr, t, ("hand_r", (-5.5, 13.0, -1.0)), ahead(where(tr, t, ("head", (-2.5, 34.6, -1.5))), d, 0.4, 0), {"arm_r": (-150, 0, 30), "fore_r": (-90, 0, 0)}, (0, 0, 0))
    for i, t in enumerate((5.6, 5.8, 6.0, 6.2)):
        put(tr, t, scratch(t, 0.6 if i % 2 else -0.6))
    feel = reach(tr, 6.8, PINCH_R, ahead(where(tr, 6.8, ("lens", (-2.25, 30.75, -5.45))), -1.8, 0, 0), {"arm_r": (-160, 0, 20), "fore_r": (-70, 0, 0)}, (0, 0, 0))
    put(tr, 6.5, feel)
    put(tr, 7.7, feel)
    put(tr, 8.0, reach(tr, 8.0, PINCH_R, ahead(where(tr, 8.0, LENS_RIM), -0.4, -0.6, 0.2), {"arm_r": (-150, 0, 20), "fore_r": (-70, 0, 0)}, (0, 0, 18)))
    put(tr, 8.45, rim(8.45))
    put(tr, 8.85, OUT_R)
    put(tr, 9.3, BACK_R)
    put(tr, tr.seconds, BACK_R)
    tr.keys("head", [(0, *HEAD), (0.7, 4, -4, 3), (1.2, 2, -4, 6), (2.2, 2, -4, 6), (2.6, 24, -10, 0), (3.2, 24, 10, 0), (3.7, 20, -6, 6), (4.2, 26, 20, 0),
                     (4.7, 26, -24, 0), (5.3, 10, 0, -4), (6.2, 4, -6, 8), (6.6, -6, 0, 0), (7.0, -10, 0, 0), (7.6, -8, -4, 6), (8.4, 4, -6, 4), (8.8, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (2.4, 0, 0, 0), (2.8, 8, 0, 0), (3.4, 8, 0, 0), (4.2, 12, 8, 0), (4.7, 12, -8, 0), (5.3, 2, 0, 0), (6.6, -3, 0, 0), (7.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.show("eyes", [(0, None), (1.4, "eyes_shut"), (2.2, None), (2.4, "eyes_wide"), (2.9, None), (4.2, "eyes_left"), (4.7, "eyes_right"), (5.3, "eyes_half"), (6.5, "eyes_wide"),
                     (7.3, None)] + blinks([7.5]) + [(8.4, "eyes_happy"), (9.1, None)])
    tr.show("mouth", [(0, None), (1.5, "mouth_pout"), (2.2, None), (2.5, "mouth_o"), (3.3, "mouth_pout"), (5.3, None), (6.6, "mouth_o"), (7.2, "mouth_grin"), (9.1, None)])
    return tr


def back_crack():
    """Bent all day: hands on his back, he straightens up slowly, something cracks, and he sinks back, relieved."""
    tr = begin(5.6)
    press_r = {"arm_r": (30, 0, 12), "fore_r": (20, 0, -30), "hand_r": (0, 0, 0)}
    put(tr, 0, {**BACK_R, **BACK_L})
    put(tr, 0.6, {**press_r, **left(press_r)})
    put(tr, 3.6, {**press_r, **left(press_r)})
    put(tr, 4.6, {**BACK_R, **BACK_L})
    put(tr, tr.seconds, {**BACK_R, **BACK_L})
    tr.keys("body", [(0, 0, 0, 0), (0.6, 2, 0, 0), (1.9, -16, 0, 0), (2.2, -17, 0, 0), (2.28, -22, 0, 0), (2.4, -16, 0, 0), (2.9, -15, 0, 0), (4.4, 1, 0, 0), (4.9, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("head", [(0, *HEAD), (0.6, 4, -6, 4), (1.9, -14, -4, 2), (2.2, -16, -4, 2), (2.28, -24, -4, 6), (2.45, -12, 0, -4), (3.2, -8, 0, 6), (4.4, 4, -6, 4), (5.0, *HEAD), (tr.seconds, *HEAD)])
    for bone, base in (("leg_r", STAND["leg_r"]), ("leg_l", STAND["leg_l"]), ("shin_r", STAND["shin_r"]), ("shin_l", STAND["shin_l"])):
        k = 0.2
        tr.keys(bone, [(0, *base), (0.6, *base), (1.9, base[0] * k, base[1], base[2]), (3.6, base[0] * k, base[1], base[2]), (4.6, *base), (tr.seconds, *base)])
    for t, d in ((0, 0), (0.6, 0), (1.9, 0.45), (3.6, 0.45), (4.6, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, d, 0)
    hair(tr, 0)
    hair(tr, 2.22)
    hair(tr, 2.3, up=0.35)
    settle(tr, 2.45, 0.35, 0.13, 4)
    hair(tr, tr.seconds)
    tr.show("eyes", [(0, None), (0.7, "eyes_half"), (1.3, "eyes_shut"), (2.27, "eyes_wide"), (2.7, "eyes_shut"), (3.4, "eyes_happy"), (4.6, None)] + blinks([5.1]))
    tr.show("mouth", [(0, None), (0.8, "mouth_pout"), (1.5, "mouth_wide"), (2.27, "mouth_o"), (2.7, "mouth_smile"), (3.2, "mouth_o"), (3.6, "mouth_smile"), (4.8, None)])
    return tr


@once
def tuft_smooth():
    """He tries to smooth his wild hair down with both hands. It stays, for a moment, proudly. Then it springs back up."""
    tr = begin(6.6)
    put(tr, 0, {"hand_r": ZERO, "hand_l": ZERO})
    tr.keys("head", [(0, *HEAD), (0.8, 6, 0, 0), (2.2, 8, 0, 0), (2.6, -4, 0, 4), (3.4, -6, 6, 2), (3.75, -4, 0, 0), (3.9, 6, 0, 0), (4.3, 2, 0, -4), (5.0, 4, -6, 6),
                     (5.8, *HEAD), (tr.seconds, *HEAD)])
    side = lambda t, k, d: reach(tr, t, ("hand_" + k, ((-5.0 if k == "r" else 5.0), 13.5, -1.0)), where(tr, t, ("head", ((-5.6 if k == "r" else 5.6), 31.5 - d * 0.5, -1.5 + d * 4.0))),
                                 {"arm_" + k: (-120, 0, 40 if k == "r" else -40), "fore_" + k: (-90, 0, 0)}, (0, 0, 0))
    for k, back, out in (("r", BACK_R, OUT_R), ("l", BACK_L, OUT_L)):
        put(tr, 0, back)
        put(tr, 0.4, out)
        put(tr, 0.95, side(0.95, k, 0))
        put(tr, 1.35, side(1.35, k, 0.5))
        put(tr, 1.75, side(1.75, k, 1.0))
        put(tr, 1.95, side(1.95, k, 0.3))
        put(tr, 2.25, side(2.25, k, 1.0))
        put(tr, 2.6, {"arm_" + k: (-40, 0, 20 if k == "r" else -20), "fore_" + k: (-60, 0, 0), "hand_" + k: ZERO})
        put(tr, 4.6, {"arm_" + k: (-10, 0, 16 if k == "r" else -16), "fore_" + k: (-40, 0, 0), "hand_" + k: ZERO})
        put(tr, 5.1, out)
        put(tr, 5.6, back)
        put(tr, tr.seconds, back)
    hair(tr, 0)
    hair(tr, 0.95)
    hair(tr, 1.75, back=1.0)
    hair(tr, 1.95, back=0.8)
    hair(tr, 2.25, back=1.0)
    hair(tr, 3.75, back=1.0)
    hair(tr, 3.85, up=0.9, out=0.3)                    # boing
    settle(tr, 4.0, 0.9, 0.14, 5)
    hair(tr, tr.seconds)
    tr.show("eyes", [(0, None), (0.9, "eyes_shut"), (2.4, "eyes_happy"), (3.75, None), (3.88, "eyes_wide"), (4.3, "eyes_half"), (5.4, None)])
    tr.show("mouth", [(0, None), (0.9, "mouth_pout"), (2.4, "mouth_grin"), (3.75, None), (3.88, "mouth_o"), (4.3, "mouth_pout"), (5.6, None)])
    return tr


@once
def sniffle():
    """A cold nose: two sniffs, and a wipe with the back of his glove."""
    tr = begin(4.6)
    put(tr, 0, {"hand_r": ZERO})
    tr.keys("head", [(0, *HEAD), (0.4, -4, -8, 5), (0.55, 2, -8, 5), (0.8, -4, -8, 5), (0.95, 2, -8, 5), (1.4, 6, -4, 2), (2.4, 6, 4, -2), (2.8, -2, 0, 3), (3.0, 2, 0, 3),
                     (3.6, 2, -8, 5), (tr.seconds, *HEAD)])
    wipe = lambda t, d: reach(tr, t, ("hand_r", (-4.6, 14.5, -0.5)), ahead(where(tr, t, NOSE), d, -0.6, -0.4), {"arm_r": (-60, 0, 20), "fore_r": (-120, 0, 0)}, (0, 0, -30))
    put(tr, 0, BACK_R)
    put(tr, 0.9, BACK_R)
    put(tr, 1.2, OUT_R)
    put(tr, 1.55, wipe(1.55, -2.5))
    put(tr, 2.05, wipe(2.05, 2.5))
    put(tr, 2.3, wipe(2.3, 3.0))
    put(tr, 2.7, {"arm_r": (-20, 0, 16), "fore_r": (-40, 0, 0), "hand_r": ZERO})
    put(tr, 3.2, OUT_R)
    put(tr, 3.7, BACK_R)
    put(tr, tr.seconds, BACK_R)
    tr.show("eyes", [(0, None), (0.38, "eyes_shut"), (1.0, None), (1.6, "eyes_half"), (2.4, None)] + blinks([3.3]))
    tr.show("mouth", [(0, None), (0.38, "mouth_pout"), (1.0, None), (2.85, "mouth_pout"), (3.05, "mouth_smile"), (3.9, None)])
    return tr


@once
def snow_nose():
    """A snowflake settles on the end of his nose. He looks at it cross-eyed, delighted; then it tickles."""
    tr = begin(6.4)
    nose_tip = lambda t: ahead(where(tr, t, ("head", (0, 31.3, -6.2))), 0, 0, 0)          # standing on the ridge of his nose
    tr.keys("head", [(0, *HEAD), (0.5, -10, -6, 3), (1.0, -6, -2, 2), (1.5, 2, 0, 0), (2.6, 4, 0, 0), (3.3, -10, 0, 0), (3.6, -14, 0, 0), (3.9, -18, 0, 0),
                     (4.0, 16, 0, 0), (4.3, 6, 0, 0), (4.8, 4, -6, 4), (5.6, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (3.3, -3, 0, 0), (3.9, -6, 0, 0), (4.0, 10, 0, 0), (4.35, 3, 0, 0), (5.0, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    land = nose_tip(1.5)
    for i in range(14):
        t = 0.1 + i * 0.1
        k = i / 13
        fly_to(tr, t, (land[0] + 2.0 * math.sin(i * 0.8) * (1 - k), land[1] + 16 * (1 - k), land[2] - 1.0 * (1 - k)))
        tr.key("fly", t, 0, i * 30.0, 0)
    for t in (1.5, 1.8, 2.1, 2.4, 2.7, 3.0, 3.3, 3.6, 3.9):
        fly_to(tr, t, nose_tip(t))                     # it stays on his nose while he looks at it
    tr.show("air_flake", [(0, None), (0.1, "air_flake"), (3.98, None)])
    hair(tr, 0)
    hair(tr, 3.98)
    hair(tr, 4.05, up=0.6, out=0.3)
    settle(tr, 4.2, 0.6, 0.14, 4)
    hair(tr, tr.seconds)
    tr.keys("lure", [(0, 0, 0, 0), (4.0, 0, 0, 0), (4.15, 14, 0, 4), (4.5, -8, 0, -3), (4.9, 5, 0, 2), (5.3, -2, 0, 0), (5.7, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.show("xeyes", [(0, None), (1.4, "eyes_cross"), (3.2, None)])
    tr.show("eyes", [(0, None), (0.5, "eyes_wide"), (1.4, "eyes_shut"), (1.42, None), (3.2, "eyes_half"), (3.6, "eyes_shut"), (4.4, None)] + blinks([4.7]) + [(5.0, "eyes_happy"), (5.8, None)])
    tr.show("mouth", [(0, None), (1.6, "mouth_grin"), (3.0, None), (3.25, "mouth_open"), (3.55, "mouth_wide"), (3.98, "mouth_pout"), (4.4, None), (5.0, "mouth_smile"), (5.9, None)])
    return tr


@once
def measure():
    """Thumb out at arm's length, one eye shut: he measures something far off, and nods at the result."""
    tr = begin(5.4)
    thumb = {"arm_r": (-86, 0, 28), "fore_r": (-4, 0, 0), "hand_r": (0, 0, 0)}      # the thumb stands up off the fist
    put(tr, 0, BACK_R)
    put(tr, 0.35, OUT_R)
    put(tr, 1.0, thumb)
    put(tr, 1.6, thumb)
    put(tr, 1.9, {"arm_r": (-90, 0, 28), "fore_r": (-4, 0, 0), "hand_r": (0, 0, 0)})
    put(tr, 2.3, {"arm_r": (-82, 0, 30), "fore_r": (-4, 0, 0), "hand_r": (0, 0, 0)})
    put(tr, 2.7, {"arm_r": (-90, 0, 28), "fore_r": (-4, 0, 0), "hand_r": (0, 0, 0)})
    put(tr, 3.0, thumb)
    put(tr, 3.5, {"arm_r": (-50, 0, 18), "fore_r": (-60, 0, 0), "hand_r": (0, 0, 0)})
    put(tr, 4.3, OUT_R)
    put(tr, 4.8, BACK_R)
    put(tr, tr.seconds, BACK_R)
    tr.keys("head", [(0, *HEAD), (0.6, 0, -6, 2), (1.0, -2, -6, 10), (3.0, -2, -6, 10), (3.4, 6, -2, 0), (3.6, -2, -2, 0), (3.8, 6, -2, 0), (4.6, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (1.0, -3, -6, -3), (3.0, -3, -6, -3), (3.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.show("xeyes", [(0, None), (1.0, "eyes_wink"), (3.0, None)])
    tr.show("eyes", [(0, None), (1.0, "eyes_shut"), (1.02, None), (3.2, "eyes_happy"), (4.0, None)] + blinks([4.6]))
    tr.show("mouth", [(0, None), (1.1, "mouth_pout"), (2.0, None), (2.2, "mouth_open"), (2.3, None), (2.5, "mouth_open"), (2.6, None), (3.3, "mouth_smile"), (4.4, None)])
    return tr


@once
def pocket_check():
    """Everything there? He pats his pockets, counts the tubes on his strap with a finger, one, two, three, and nods."""
    tr = begin(6.2)
    put(tr, 0, {"hand_r": ZERO, "hand_l": ZERO})
    pat_r = lambda t, d: reach(tr, t, GRIP_R, ahead(where(tr, t, ("skirt", (-2.6, 11.0, -3.6))), 0, d, -0.4), {"arm_r": (-14, 0, 6), "fore_r": (-24, 0, 0)}, (0, 0, 0))
    pat_l = lambda t, d: reach(tr, t, GRIP_L, ahead(where(tr, t, ("skirt", (2.6, 11.0, -3.6))), 0, d, -0.4), left({"arm_r": (-14, 0, 6), "fore_r": (-24, 0, 0)}), (0, 0, 0))
    vials = [("vial_a", (-2.375, 21.75, -2.3)), ("vial_b", (-1.125, 6.5 + 14, -2.3)), ("vial_c", (0.125, 5.25 + 14, -2.3))]
    count = lambda t, i: reach(tr, t, TIP_L, ahead(where(tr, t, vials[i]), 0, 0.2, -0.7), left({"arm_r": (-50, 0, -20), "fore_r": (-100, 0, 0)}), (0, 0, 0))
    put(tr, 0, BACK_R)
    put(tr, 0.35, OUT_R)
    for i, t in enumerate((0.8, 0.95, 1.1, 1.25)):
        put(tr, t, pat_r(t, 0.8 if i % 2 else 0))
    put(tr, 1.7, {"arm_r": (-10, 0, 14), "fore_r": (-30, 0, 0), "hand_r": ZERO})
    put(tr, 4.6, {"arm_r": (-10, 0, 14), "fore_r": (-30, 0, 0), "hand_r": ZERO})
    put(tr, 5.1, OUT_R)
    put(tr, 5.6, BACK_R)
    put(tr, tr.seconds, BACK_R)
    put(tr, 0, BACK_L)
    put(tr, 0.9, BACK_L)
    put(tr, 1.2, OUT_L)
    for i, t in enumerate((1.5, 1.65, 1.8, 1.95)):
        put(tr, t, pat_l(t, 0.8 if i % 2 else 0))
    for i, t in enumerate((2.5, 3.0, 3.5)):              # one, two, three
        put(tr, t - 0.12, count(t - 0.12, i))
        q = count(t, i)
        q["hand_l"] = (0, 0, 14)
        put(tr, t, q)
    put(tr, 4.0, left({"arm_r": (-30, 0, 16), "fore_r": (-60, 0, 0), "hand_r": ZERO}))
    put(tr, 4.7, OUT_L)
    put(tr, 5.2, BACK_L)
    put(tr, tr.seconds, BACK_L)
    tr.show("point_l", [(0, None), (2.2, "point_l"), (3.9, None)])
    tr.keys("head", [(0, *HEAD), (0.6, 18, -8, 2), (1.4, 18, 8, 0), (2.2, 22, -6, 0), (2.5, 22, -10, 0), (3.0, 22, -6, 0), (3.5, 24, -2, 0), (3.9, 2, 0, 0), (4.1, 8, 0, 0),
                     (4.3, 2, 0, 0), (5.2, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (0.8, 4, 0, 0), (3.6, 4, 0, 0), (4.2, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.show("eyes", blinks([0.4, 2.0]) + [(3.9, "eyes_happy"), (4.6, None)] + blinks([5.3]))
    tr.show("mouth", [(0, None), (2.45, "mouth_open"), (2.6, None), (2.95, "mouth_o"), (3.1, None), (3.45, "mouth_open"), (3.6, None), (3.9, "mouth_smile"), (4.8, None)])
    return tr


@once
def air_math():
    """He works something out in the air with a forefinger, muttering; it comes out wrong, he wipes it away, and tries again: right."""
    tr = begin(7.8)
    put(tr, 0, {"hand_r": ZERO})
    face_p = lambda t, dx, dy: ahead(where(tr, t, ("body", (-4.5, 30.5, -14.0))), dx * 1.4, dy * 1.3, 0)        # a slate in the air at arm's length
    stroke = lambda t, dx, dy: reach(tr, t, TIP_R, face_p(t, dx, dy), {"arm_r": (-100, 0, 20), "fore_r": (-30, 0, 0)}, (0, 0, 0))
    put(tr, 0, BACK_R)
    put(tr, 0.35, OUT_R)
    path = [(-1.5, 1.0), (-0.5, -1.0), (0.5, 1.0), (1.0, 0.0), (2.0, 0.6), (1.5, -0.8), (2.6, -0.8), (3.0, 1.0), (3.6, 0.2)]
    t = 0.9
    for dx, dy in path:                                # one figure after another
        put(tr, t, stroke(t, dx - 1.0, dy))
        t += 0.2
    put(tr, t + 0.1, stroke(t + 0.1, 3.0, 0.0))        # =
    put(tr, t + 0.3, stroke(t + 0.3, 3.8, 0.0))
    put(tr, t + 0.5, stroke(t + 0.5, 3.0, -0.6))
    put(tr, t + 0.7, stroke(t + 0.7, 3.8, -0.6))
    wrong = t + 1.0
    for i in range(4):                                 # wrong: wiped away
        tt = wrong + 0.3 + i * 0.15
        p = stroke(tt, 1.0 + (1.5 if i % 2 else -1.5), 0)
        p["hand_r"] = (0, 0, 30 if i % 2 else -30)
        put(tr, tt, p)
    t = wrong + 1.2
    for dx, dy in path[:5]:
        put(tr, t, stroke(t, dx - 1.0, dy))
        t += 0.16
    put(tr, t + 0.2, stroke(t + 0.2, 3.4, 1.6))         # and a tick
    right = t + 0.4
    put(tr, right + 0.4, {"arm_r": (-40, 0, 20), "fore_r": (-60, 0, 0), "hand_r": ZERO})
    put(tr, right + 0.8, OUT_R)
    put(tr, right + 1.2, BACK_R)
    put(tr, tr.seconds, BACK_R)
    tr.show("point_r", [(0, None), (0.7, "point_r"), (right + 0.3, None)])
    tr.keys("head", [(0, *HEAD), (0.8, -4, -14, 4), (wrong - 0.4, -4, 6, 0), (wrong, 0, 4, -6), (wrong + 0.4, 4, 0, 6), (wrong + 1.1, -4, -12, 4), (right, -4, 6, 0),
                     (right + 0.3, 6, 0, 0), (right + 0.5, 0, 0, 0), (right + 0.7, 6, 0, 0), (right + 1.4, *HEAD), (tr.seconds, *HEAD)])
    tr.show("eyes", [(0, None), (0.8, "eyes_right"), (wrong - 0.4, None), (wrong, "eyes_half"), (wrong + 1.0, None), (wrong + 1.1, "eyes_right"), (right, "eyes_wide"),
                     (right + 0.3, "eyes_happy"), (right + 1.0, None)])
    mouth = [(0, None)]
    k = 0
    t = 0.9
    while t < wrong - 0.3:
        mouth.append((t, ("mouth_open", "mouth_chew", "mouth_o", "mouth_chew2")[k % 4]))
        t += 0.16
        k += 1
    mouth += [(wrong - 0.3, None), (wrong, "mouth_pout"), (wrong + 1.1, None)]
    t = wrong + 1.2
    while t < right - 0.2:
        mouth.append((t, ("mouth_open", "mouth_chew", "mouth_o", "mouth_chew2")[k % 4]))
        t += 0.16
        k += 1
    mouth += [(right - 0.2, None), (right, "mouth_grin"), (right + 1.0, None)]
    tr.show("mouth", mouth)
    return tr


@once
def listen():
    """A sound from the trees: a hand cupped to his ear, his head turned after it. Nothing. He shrugs."""
    tr = begin(5.0)
    put(tr, 0, {"hand_r": ZERO})
    tr.keys("head", [(0, *HEAD), (0.3, 0, -20, 0), (0.8, 2, -30, -6), (2.4, 4, -34, -8), (2.8, 2, -10, 0), (3.2, 4, 14, 0), (3.6, 4, 0, 4), (4.4, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (0.3, 0, -6, 0), (0.8, 2, -10, -3), (2.4, 2, -12, -3), (3.2, 0, 4, 0), (3.8, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    cup = reach(tr, 1.0, ("hand_r", (-4.6, 14.5, -1.0)), ahead(where(tr, 1.0, EAR_R), -0.6, 0, -0.5), {"arm_r": (-100, 0, 40), "fore_r": (-110, 0, 0)}, (0, 0, -20))
    put(tr, 0, BACK_R)
    put(tr, 0.4, OUT_R)
    put(tr, 0.95, cup)
    cup2 = reach(tr, 2.3, ("hand_r", (-4.6, 14.5, -1.0)), ahead(where(tr, 2.3, EAR_R), -0.6, 0, -0.5), cup, (0, 0, -20))
    put(tr, 2.3, cup2)
    shrug = {"arm_r": (-30, 0, 34), "fore_r": (-70, 0, 0), "hand_r": (0, 0, 20)}
    put(tr, 3.2, shrug)
    put(tr, 3.5, shrug)
    put(tr, 4.0, OUT_R)
    put(tr, 4.5, BACK_R)
    put(tr, tr.seconds, BACK_R)
    tr.keys("tuft_r", [(0, 0, 0, 0), (0.8, -20, 0, 30), (2.4, -20, 0, 30), (2.9, 0, 0, -8), (3.3, 0, 0, 4), (3.7, 0, 0, 0), (tr.seconds, 0, 0, 0)])        # pressed down by the hand
    tr.show("eyes", [(0, None), (0.5, "eyes_left"), (2.5, None), (2.8, "eyes_half"), (3.6, None)] + blinks([4.2]))
    tr.show("mouth", [(0, None), (0.7, "mouth_o"), (2.4, None), (3.1, "mouth_pout"), (3.8, None)])
    for t, d in ((0, 0), (3.1, 0), (3.3, 0.4), (3.6, 0), (tr.seconds, 0)):
        tr.move("body", t, 0, d, 0)                    # the shrug
    return tr


@once
def peer_ground():
    """Tracks in the snow: he bends right down over them with the lens out, follows them a little way with his eye, and straightens up again, a hand in his back."""
    tr = begin(8.0)
    put(tr, 0, {"hand_r": ZERO, "hand_l": ZERO})
    tr.keys("body", [(0, 0, 0, 0), (0.5, -2, 0, 0), (1.5, 30, 0, 0), (2.6, 32, -6, 0), (3.6, 32, 10, 0), (4.6, 30, 14, 0), (5.2, 30, 14, 0), (6.4, -4, 0, 0), (7.2, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("head", [(0, *HEAD), (0.5, 14, 0, 0), (1.5, 6, -4, 0), (2.6, 4, -14, 0), (3.6, 4, 8, 0), (4.6, 2, 18, 4), (5.2, -6, 18, 4), (5.6, -8, 6, 0), (6.4, 4, -6, 4),
                     (7.4, *HEAD), (tr.seconds, *HEAD)])
    for bone, base, k in (("leg_r", STAND["leg_r"], 2.6), ("leg_l", STAND["leg_l"], 2.6), ("shin_r", STAND["shin_r"], 2.0), ("shin_l", STAND["shin_l"], 2.2)):
        bent = (base[0] * k, base[1], base[2])
        tr.keys(bone, [(0, *base), (0.5, *base), (1.5, *bent), (5.2, *bent), (6.4, *base), (tr.seconds, *base)])
    drop = []
    for t in (0, 0.5, 1.5, 5.2, 6.4, tr.seconds):
        p = at(tr, t)
        foot = min(point(p, "shin_r", (-1.75, 0, -2))[1], point(p, "shin_l", (1.75, 0, -2))[1])
        drop.append((t, -foot))
    drop = [(t, d - drop[0][1]) for t, d in drop]      # from where the feet stand at rest
    for t, d in drop:
        tr.move("root", t, 0, d, 0)
    for t, d, sz in ((0, 0, 1), (1.4, 0, 1), (1.9, 2.4, 1.5), (4.9, 2.6, 1.55), (5.4, 0, 1), (tr.seconds, 0, 1)):
        lens_to(tr, t, d, sz)
    tr.show("lens_eye", [(0, None), (1.85, "eye_big"), (5.3, None)])
    hold = lambda t: reach(tr, t, PINCH_R, ahead(where(tr, t, LENS_RIM), -0.4, -0.6, 0.2), {"arm_r": (-120, 0, 10), "fore_r": (-60, 0, 0)}, (0, 0, 18))
    put(tr, 0, BACK_R)
    put(tr, 0.6, OUT_R)
    for t in (1.5, 1.9, 2.6, 3.6, 4.6, 4.9, 5.4):
        put(tr, t, hold(t))
    knee = lambda t: reach(tr, t, GRIP_L, ahead(where(tr, t, ("leg_l", (2.0, 9.0, -2.5))), 0, 0.5, -0.5), left({"arm_r": (-30, 0, 10), "fore_r": (-30, 0, 0)}), (0, 0, 0))
    put(tr, 0, BACK_L)
    put(tr, 0.7, OUT_L)
    put(tr, 1.5, knee(1.5))
    put(tr, 5.2, knee(5.2))
    put(tr, 6.0, {"arm_l": (40, 0, -10), "fore_l": (30, 0, 40), "hand_l": ZERO})          # a hand in his back on the way up
    put(tr, 6.9, BACK_L)
    put(tr, tr.seconds, BACK_L)
    put(tr, 6.0, {"arm_r": (-30, 0, 18), "fore_r": (-40, 0, 0), "hand_r": ZERO})
    put(tr, 6.5, OUT_R)
    put(tr, 7.0, BACK_R)
    put(tr, tr.seconds, BACK_R)
    tr.show("eyes", [(0, None), (0.4, "eyes_wide"), (1.0, None), (1.85, "eyes_wide"), (5.3, None), (5.9, "eyes_shut"), (6.6, None)] + blinks([7.2]))
    tr.show("mouth", [(0, None), (0.5, "mouth_o"), (1.2, None), (2.2, "mouth_o"), (3.0, "mouth_pout"), (4.2, "mouth_o"), (5.0, None), (5.8, "mouth_pout"), (6.7, "mouth_smile"), (7.5, None)])
    return tr


# ------------------------------------------------------------------------------------------
# big numbers

TUBE_BOTTOM_R = ("hand_r", (-5.5, 14.275, -0.9))       # a tube in the right fist: its foot and its cork
TUBE_CORK_R = ("hand_r", (-5.5, 14.275, -4.0))
TUBE_BOTTOM_L = ("hand_l", (5.5, 14.275, -0.9))
TUBE_CORK_L = ("hand_l", (5.5, 14.275, -4.0))
VIALS = {"vial_a": (-2.375, 21.75, -2.3), "vial_b": (-1.125, 20.5, -2.3), "vial_c": (0.125, 19.25, -2.3)}
FRIZZ = [name + "_frizz" for name in TUFT_REST]


def tube_at(tr, t, side, p, tilt=(0.0, 2.75, 0.0), start=None):
    """A hand holding its tube with the foot at p and the cork `tilt` from it (upright unless told)."""
    bottom, cork = (TUBE_BOTTOM_R, TUBE_CORK_R) if side == "r" else (TUBE_BOTTOM_L, TUBE_CORK_L)
    first = start or ({"arm_r": (-50, 0, 20), "fore_r": (-90, 0, 0), "hand_r": (0, 0, 0)} if side == "r" else left({"arm_r": (-50, 0, 20), "fore_r": (-90, 0, 0), "hand_r": (0, 0, 0)}))
    return solve(tr, t, [bottom + (p, 1.0), cork + (ahead(p, *tilt), 0.6)], first)


def take_vial(tr, t, side, vial):
    """The hand at a tube on the strap."""
    p = ahead(where(tr, t, (vial, VIALS[vial])), 0, 0.3, -0.5)
    return tube_at(tr, t, side, ahead(p, 0, -0.8, 0), (0, 2.75, -0.4))


def swap(tr, home, held, group, t_take, t_back):
    """Something moves from where it lives (a bone shrunk to nothing meanwhile) to the hand (a box shown meanwhile) and back."""
    size_keys(tr, home, [(0, 1), (t_take - 0.01, 1), (t_take + 0.01, 0), (t_back - 0.01, 0), (t_back + 0.01, 1), (tr.seconds, 1)])
    tr.show(group, [(0, None), (t_take, held), (t_back, None)])


def soot(tr, t_on, t_off):
    tr.show("soot", [(0, None), (t_on, "soot"), (t_off, None)])
    tr.show("soot_nose", [(0, None), (t_on, "soot_nose"), (t_off, None)])


def frizz(tr, t_on, t_off):
    for name in FRIZZ:
        tr.show(name, [(0, None), (t_on, name), (t_off, None)])


@once
def boom():
    """Two tubes, one poured into the other, a careful swirl, a look: a puff of smoke in his face. His hair stands on
    end, his face is black, his eyes blink out of it. He coughs. And he is delighted."""
    tr = begin(12.4)
    put(tr, 0, {"hand_r": ZERO, "hand_l": ZERO})
    tr.keys("body", [(0, 0, 0, 0), (0.8, 3, 0, 0), (1.6, 0, 0, 0), (3.8, 4, 0, 0), (4.3, 5, 0, 0), (4.42, -12, 0, 0), (4.8, -9, 0, 0), (6.2, -8, 0, 0),
                     (6.35, 2, 0, 0), (6.6, -4, 0, 0), (7.0, -2, 0, 0), (8.6, 2, 0, 0), (10.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("head", [(0, *HEAD), (0.8, 14, -4, 2), (1.6, 2, -14, 4), (2.0, 2, 14, -4), (2.4, 4, 0, 0), (3.0, 10, 6, 0), (3.6, 8, 8, 6), (4.0, 10, 8, -6), (4.3, 12, 8, 0),
                     (4.42, -18, 0, 0), (4.8, -12, 0, 0), (6.2, -10, 0, 0), (6.35, 10, 0, 0), (6.6, 0, 0, 0), (7.0, -4, 0, 6), (7.6, -4, 0, -4), (8.0, 14, -6, 2),
                     (9.0, 4, -4, 2), (9.7, 2, 22, 0), (9.85, 2, -22, 0), (10.0, 2, 18, 0), (10.15, 2, -14, 0), (10.4, 0, 0, 2), (11.6, *HEAD), (tr.seconds, *HEAD)])
    for t, d in ((0, 0), (4.4, 0), (4.5, 0.9), (6.0, 0.9), (7.0, 0.3), (8.0, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, 0, d)
    # the tubes come off the strap
    for side, back, out, vial, group, held, t_take, t_back in (("r", BACK_R, OUT_R, "vial_c", "tube_r", "tube_c", 0.85, 8.45), ("l", BACK_L, OUT_L, "vial_b", "tube_l", "tube_b", 1.15, 8.75)):
        put(tr, 0, back)
        put(tr, 0.35 if side == "r" else 0.6, out)
        put(tr, t_take - 0.05, take_vial(tr, t_take - 0.05, side, vial))
        put(tr, t_take + 0.1, take_vial(tr, t_take + 0.1, side, vial))
        put(tr, t_back - 0.1, take_vial(tr, t_back - 0.1, side, vial))
        put(tr, t_back + 0.05, take_vial(tr, t_back + 0.05, side, vial))
        swap(tr, vial, held, group, t_take, t_back)
    show_r = lambda t: tube_at(tr, t, "r", where(tr, t, ("body", (-3.5, 24.0, -10.5))))
    show_l = lambda t: tube_at(tr, t, "l", where(tr, t, ("body", (3.0, 23.0, -10.5))))
    for t in (1.6, 2.2):
        put(tr, t, show_r(t))
        put(tr, t, show_l(t))
    # the pour: the orange over the blue, upside down
    mouth_l = lambda t: where(tr, t, TUBE_CORK_L)
    hold_l = show_l(2.6)
    put(tr, 2.6, hold_l)
    put(tr, 3.4, hold_l)
    pour = lambda t, k: tube_at(tr, t, "r", ahead(mouth_l(t), -1.6, 2.6, 0), (1.6 * k, -1.2 * k, 0))
    put(tr, 2.6, pour(2.6, 0.6))
    put(tr, 2.9, pour(2.9, 1.5))
    put(tr, 3.3, pour(3.3, 1.6))
    put(tr, 3.6, show_r(3.6))
    put(tr, 4.3, show_r(4.3))
    # the swirl, and up before his eye
    for i, t in enumerate((3.6, 3.75, 3.9, 4.05)):
        put(tr, t, tube_at(tr, t, "l", where(tr, t, ("body", (3.0 + (0.6 if i % 2 else -0.6), 23.5, -10.5 + (0.6 if i % 2 == 0 else -0.6))))))
    eye = lambda t: tube_at(tr, t, "l", ahead(where(tr, t, LENS), 2.5, -2.8, -4.0))
    put(tr, 4.3, eye(4.3))
    put(tr, 6.2, eye(4.3))
    # boom: everything stops; the cloud comes up out of the tube and drifts up off him
    cork = where(tr, 4.38, TUBE_CORK_L)
    for t, dy, s in ((0, 0, 0.01), (4.38, 0, 0.01), (4.42, 0, 0.8), (4.6, 0.4, 1.15), (5.0, 1.8, 1.25), (5.6, 4.6, 1.15), (6.0, 7.0, 0.7), (6.28, 8.5, 0.2), (6.3, 8.5, 0.01), (tr.seconds, 8.5, 0.01)):
        fly_to(tr, t, ahead(cork, -1.0, dy, -1.0), "puff")
        size_keys(tr, "puff", [(t, s)])
    for t, r in ((0, 0), (4.4, 0), (6.3, 60)):
        tr.key("puff", t, 0, r, r * 0.3)
    for g in ("puff_a", "puff_b", "puff_c"):
        tr.show(g, [(0, None), (4.4, g), (6.3, None)])
    soot(tr, 4.42, 9.45)
    frizz(tr, 4.45, 10.05)
    hair(tr, 0)
    hair(tr, 4.4)
    hair(tr, 4.48, up=1.05, out=0.25)
    hair(tr, 4.65, up=0.95, out=0.2)
    hair(tr, 9.6, up=0.95, out=0.2)
    settle(tr, 9.8, 0.95, 0.14, 5)
    hair(tr, tr.seconds)
    # he raises both tubes, delighted; puts them back; wipes his face; shakes the rest off
    for side, f in (("r", lambda t: tube_at(tr, t, "r", where(tr, t, ("body", (-4.5, 28.0, -9.0))))), ("l", lambda t: tube_at(tr, t, "l", where(tr, t, ("body", (4.5, 28.0, -9.0)))))):
        put(tr, 6.9, f(6.9))
        put(tr, 7.6, f(7.6))
    put(tr, 6.3, show_r(6.3))
    wipe = lambda t, d: reach(tr, t, ("hand_r", (-4.6, 14.5, -0.5)), ahead(where(tr, t, ("head", (0, 30.0, -6.5))), d, 0, -0.6), {"arm_r": (-70, 0, 30), "fore_r": (-120, 0, 0)}, (0, 0, -30))
    put(tr, 9.0, wipe(9.0, -3.5))
    put(tr, 9.45, wipe(9.45, 3.0))
    put(tr, 9.8, {"arm_r": (-30, 0, 18), "fore_r": (-50, 0, 0), "hand_r": ZERO})
    put(tr, 10.5, OUT_R)
    put(tr, 11.0, BACK_R)
    put(tr, tr.seconds, BACK_R)
    put(tr, 9.4, left({"arm_r": (-30, 0, 18), "fore_r": (-50, 0, 0), "hand_r": ZERO}))
    put(tr, 10.6, OUT_L)
    put(tr, 11.2, BACK_L)
    put(tr, tr.seconds, BACK_L)
    tr.show("eyes", blinks([0.4]) + [(1.5, "eyes_wide"), (2.4, "eyes_happy"), (2.6, None), (3.6, "eyes_wide"), (4.42, "eyes_wide"), (5.3, "eyes_shut"), (5.42, "eyes_wide"),
                                     (5.75, "eyes_shut"), (5.87, "eyes_wide"), (6.3, "eyes_shut"), (6.7, "eyes_happy"), (8.0, None), (9.5, "eyes_shut"), (10.4, None)] + blinks([11.3]))
    tr.show("mouth", [(0, None), (1.6, "mouth_grin"), (2.4, None), (2.7, "mouth_pout"), (3.6, None), (4.0, "mouth_o"), (4.42, "mouth_wide"), (4.8, "mouth_o"),
                      (6.25, "mouth_wide"), (6.5, "mouth_o"), (6.8, "mouth_grin"), (8.0, "mouth_smile"), (9.0, None), (10.4, "mouth_smile"), (11.6, None)])
    return tr


NET_BUTT = ("hnet_slide", (-5.5, 16.25, -0.5))         # the net in his hand: its butt, a point along the pole, the ring's middle
NET_ALONG = ("hnet_slide", (-5.5, 2.25, -0.5))
NET_RING = ("hnet_slide", (-5.5, -0.75, -0.5))
BACK_BUTT = ("net", (-3.4, 18.0, 3.6))                  # the net on his back: the same points
BACK_ALONG = ("net", (-3.4, 32.0, 3.6))
NET_LIMITS = {("hnet", "x"): (-150, 150), ("hnet", "y"): (-150, 150), ("hnet", "z"): (-150, 150),
              ("arm_r", "x"): (-200, 60), ("arm_r", "y"): (-90, 90), ("arm_r", "z"): (-40, 110)}


def draw_net(tr, t, slide=10.0):
    """At the moment he takes the net off his back (or puts it back): his hand on its pole over his right shoulder,
    and the net in his hand exactly where the one on his back is, so the change from one to the other cannot be
    seen. `slide` is how far up the pole from its usual grip he holds it then."""
    pose = at(tr, t)                                   # where the net on his back is, at its full size
    pose["size"] = dict(pose["size"], net=(1, 1, 1))
    butt, along = (anim.tip(figure, pose, b, p) for b, p in (BACK_BUTT, BACK_ALONG))
    tr.move("hnet_slide", t, 0, slide, 0)
    k = (2 + slide) / 14.0                             # where his fist is: that far from the butt along the pole
    grip = butt + (along - butt) * k
    arm = solve(tr, t, [GRIP_R + (grip, 1.0)], {"arm_r": (-165, 0, 25), "fore_r": (-110, 0, 0)}, limits=NET_LIMITS, hand_r=ZERO)
    turn = solve(tr, t, [NET_BUTT + (butt, 1.0), NET_ALONG + (along, 1.0)], {"hnet": (0, 0, 0)}, limits=NET_LIMITS, hand_r=ZERO, **arm)
    return solve(tr, t, [NET_BUTT + (butt, 1.0), NET_ALONG + (along, 1.0)], {**arm, "hand_r": (0, 0, 0), **turn}, limits=NET_LIMITS)


def net_out(tr, t_take, t_back, slide=10.0, pulled=0.5):
    """The net comes off his back at one moment and goes back on at the other; it slides through his fist to its grip
    in `pulled` seconds after he takes it, and back up before he puts it back."""
    swap(tr, "net", "hnet_pole", "hnet_pole", t_take, t_back)
    tr.show("hnet", [(0, None), (t_take, "hnet"), (t_back, None)])
    for t, d in ((0, slide), (t_take, slide), (t_take + pulled, 0), (t_back - pulled, 0), (t_back, slide), (tr.seconds, slide)):
        tr.move("hnet_slide", t, 0, d, 0)


def net_pose(tr, t, ring, along=None, start=None):
    """The net in his hand with its ring at a place and its pole pointing from his hand towards `along` (a place)."""
    marks = [NET_RING + (ring, 1.0)]
    if along is not None:
        marks.append(NET_ALONG + (along, 0.5))
    return solve(tr, t, marks, start or {"arm_r": (-90, 0, 20), "fore_r": (-30, 0, 0), "hand_r": (0, 0, 0), "hnet": (0, 0, 0)},
                 limits={("hnet", "x"): (-90, 90), ("hnet", "y"): (-60, 60), ("hnet", "z"): (-60, 60)})


@once
def net_miss():
    """Something only he can see: he draws his net, stalks it with his eyes, swings, misses, and the swing carries him
    half round. In the net, after all: one snowflake. He turns back with it, studies it, enchanted, and lets it go."""
    tr = begin(12.0)
    put(tr, 0, {"hand_r": ZERO, "hnet": ZERO})
    tr.keys("head", [(0, *HEAD), (0.3, -6, -24, 0), (0.9, -14, -30, 4), (1.6, -18, -14, 0), (2.3, -20, 8, -4), (2.8, -16, 4, 0), (3.3, 6, -10, 0), (3.9, 0, 10, 4),
                     (4.4, 4, 0, -4), (4.9, 10, 20, 0), (5.6, 14, -6, 2), (6.0, 16, -10, 6), (6.8, 14, -8, -4), (7.6, 12, -6, 4), (8.4, -10, -10, 0), (9.0, -16, -16, 0), (9.8, 4, -6, 4),
                     (11.4, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (0.3, -4, 0, 0), (1.6, 4, -6, 0), (2.4, -8, 8, 0), (2.85, -10, 10, 0), (3.1, 16, -14, 0), (3.6, 6, 0, 0), (4.2, -4, 0, 4), (4.6, 2, 0, -3),
                     (5.4, 6, 0, 0), (7.6, 6, 0, 0), (8.4, -4, 0, 0), (9.4, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    # the swing turns him once round on his heels; he wobbles to a stop
    tr.keys("root", [(0, 0, 0, 0), (2.95, 0, 0, 0), (3.2, 0, -60, 0), (3.6, 0, -170, 0), (3.85, 0, -196, 4), (4.1, 0, -176, -3), (4.35, 0, -186, 2),
                     (4.6, 0, -180, 0), (4.9, 0, -150, 0), (5.4, 0, -30, 0), (5.7, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    for bone, base in (("leg_r", STAND["leg_r"]), ("leg_l", STAND["leg_l"]), ("shin_r", STAND["shin_r"]), ("shin_l", STAND["shin_l"])):
        k = 1.8
        tr.keys(bone, [(0, *base), (1.6, *base), (2.4, base[0] * k, base[1], base[2]), (2.95, base[0] * k, base[1], base[2]), (3.3, *base), (tr.seconds, *base)])
    for t, d in ((0, 0), (1.6, 0), (2.4, -0.5), (2.95, -0.5), (3.1, 0.6), (3.4, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, d, 0)
    put(tr, 0, BACK_R)
    put(tr, 0.4, OUT_R)
    grab = draw_net(tr, 1.1)
    put(tr, 0.85, {**grab, "hnet": ZERO})
    put(tr, 1.1, grab)
    net_out(tr, 1.1, 10.7)
    ready = {"arm_r": (-150, 0, 26), "fore_r": (-40, 0, 0), "hand_r": (0, 0, 0), "hnet": (60, 0, 0)}
    wind = {"arm_r": (-175, 0, 20), "fore_r": (-30, 0, 0), "hand_r": (30, 0, 0), "hnet": (90, 0, 0)}
    swing = {"arm_r": (-40, 0, 10), "fore_r": (-10, 0, 0), "hand_r": (-20, 0, 0), "hnet": (-10, 0, 0)}
    after = {"arm_r": (-10, 0, 40), "fore_r": (-20, 0, 0), "hand_r": (-10, 0, 0), "hnet": (-20, 0, 0)}
    put(tr, 1.7, ready)
    put(tr, 2.4, ready)
    put(tr, 2.85, wind)
    put(tr, 3.05, swing)
    put(tr, 3.4, after)
    put(tr, 3.9, {"arm_r": (-60, 0, 30), "fore_r": (-30, 0, 0), "hand_r": (0, 0, 0), "hnet": (20, 0, 0)})
    put(tr, 4.6, {"arm_r": (-60, 0, 30), "fore_r": (-30, 0, 0), "hand_r": (0, 0, 0), "hnet": (20, 0, 0)})
    # the ring up before his face, to look in
    look = lambda t: net_pose(tr, t, ahead(where(tr, t, ("head", (0, 30.5, -14.0))), 0, 0, 0), where(tr, t, ("body", (-8.0, 20.0, -8.0))),
                              {"arm_r": (-70, 0, 30), "fore_r": (-60, 0, 0), "hand_r": (0, 0, 0), "hnet": (-30, 0, 0)})
    for t in (5.4, 5.9, 6.6, 7.6):
        put(tr, t, look(t))
    tr.show("net_in", [(0, None), (4.0, "net_flake"), (8.1, None)])
    for t, d, sz in ((0, 0, 1), (5.7, 0, 1), (6.1, 2.4, 1.5), (7.3, 2.6, 1.55), (7.7, 0, 1), (tr.seconds, 0, 1)):
        lens_to(tr, t, d, sz)
    tr.show("lens_eye", [(0, None), (6.05, "eye_big"), (7.6, None)])
    # he blows, and it goes up off the net and away
    put(tr, 8.4, {"arm_r": (-110, 0, 30), "fore_r": (-40, 0, 0), "hand_r": (0, 0, 0), "hnet": (20, 0, 0)})
    ring = where(tr, 8.1, NET_RING)
    for i in range(10):
        t = 8.1 + i * 0.12
        fly_to(tr, t, ahead(ring, 1.5 * math.sin(i * 0.9) + i * 0.6, i * 2.2, -i * 0.5))
        tr.key("fly", t, 0, i * 30.0, 0)
    tr.show("air_flake", [(0, None), (8.1, "air_flake"), (9.3, None)])
    back = draw_net(tr, 10.7)
    put(tr, 10.2, back)
    put(tr, 10.7, back)
    put(tr, 10.95, {**back, "hnet": ZERO})
    put(tr, 11.4, OUT_R)
    put(tr, 11.8, BACK_R)
    put(tr, tr.seconds, {**BACK_R, "hnet": ZERO})
    tr.show("eyes", [(0, None), (0.3, "eyes_wide"), (0.9, "eyes_left"), (1.6, None), (2.3, "eyes_half"), (2.95, "eyes_shut"), (3.9, "eyes_half"), (4.6, None), (5.4, "eyes_wide"),
                     (7.6, "eyes_happy"), (8.3, None), (8.4, "eyes_wide"), (9.3, "eyes_happy"), (10.0, None)] + blinks([11.0]))
    tr.show("mouth", [(0, None), (0.3, "mouth_o"), (0.9, "mouth_pout"), (2.85, "mouth_wide"), (3.9, "mouth_pout"), (4.6, None), (5.5, "mouth_o"), (6.1, "mouth_grin"),
                      (7.9, "mouth_o"), (8.4, "mouth_smile"), (10.4, None)])
    return tr


@once
def critter_chase():
    """The thing in the jar gets out. It darts about before him; he draws his net, turns this way and that after it,
    swings twice and misses, swings again and has it, and tips it back into its jar, which lights up for joy."""
    tr = begin(14.0)
    put(tr, 0, {"hand_r": ZERO, "hnet": ZERO})
    jar = lambda t: where(tr, t, JAR)
    # the jar rattles, and it is out: round about him, up and down, then caught
    tr.keys("lure", [(0, 0, 0, 0), (0.4, 0, 0, 0), (0.5, 8, 0, -6), (0.6, -6, 0, 8), (0.7, 8, 0, -6), (0.8, -6, 0, 8), (0.9, 6, 0, -4), (1.05, 12, 0, 6), (1.5, -8, 0, -4),
                     (2.0, 4, 0, 2), (2.5, 0, 0, 0), (11.0, 0, 0, 0), (11.15, 10, 0, 6), (11.5, -6, 0, -4), (12.0, 3, 0, 2), (12.5, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    out = jar(1.05)
    # it darts from side to side before him, never quite behind; he turns after it, a little late
    swing_at = lambda t: 95 * math.sin(1.15 * (t - 1.05))
    turns = [(0, 0, 0, 0), (1.3, 0, 0, 0)]
    t = 1.6
    while t < 7.6:
        turns.append((t, 0, 0.62 * swing_at(t - 0.3), 0))
        t += 0.3
    turns += [(7.95, 0, 0.62 * swing_at(7.65), 0), (8.6, 0, 0.62 * swing_at(7.65), 0), (9.4, 0, 0, 0), (tr.seconds, 0, 0, 0)]
    tr.keys("root", turns)
    tr.keys("head", [(0, *HEAD), (0.5, -20, 0, 0), (1.0, -26, 0, 6), (1.3, -10, 20, 0), (2.0, -8, 30, 0), (3.0, -14, 24, 0), (4.0, -6, 30, 0), (5.0, -10, 26, 0),
                     (6.0, -4, 30, 0), (7.0, -12, 20, 0), (8.0, 6, 10, 0), (8.6, 10, 0, 0), (9.4, -20, 0, 0), (10.6, -26, 0, 0), (11.4, -28, 0, 4), (12.2, -6, -6, 4),
                     (13.4, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (0.6, -6, 0, 0), (1.3, 2, 0, 0), (2.0, 4, 8, 0), (8.0, 4, 8, 0), (8.4, 10, 0, 0), (9.2, -6, 0, 0), (11.6, -8, 0, 0), (12.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    # the net: drawn, held ready, three swings, the last one catches; up to the jar and the bug tipped back in
    put(tr, 0, BACK_R)
    put(tr, 1.1, OUT_R)
    grab = draw_net(tr, 1.7)
    put(tr, 1.45, {**grab, "hnet": ZERO})
    put(tr, 1.7, grab)
    net_out(tr, 1.7, 12.9)
    ready = {"arm_r": (-130, 0, 30), "fore_r": (-40, 0, 0), "hand_r": (0, 0, 0), "hnet": (50, 0, 0)}
    wind = {"arm_r": (-170, 0, 30), "fore_r": (-30, 0, 0), "hand_r": (20, 0, 0), "hnet": (80, 0, 0)}
    swing = {"arm_r": (-60, 0, 20), "fore_r": (-10, 0, 0), "hand_r": (-20, 0, 0), "hnet": (-10, 0, 0)}
    put(tr, 2.3, ready)
    for t0 in (3.4, 5.4):
        put(tr, t0, ready)
        put(tr, t0 + 0.35, wind)
        put(tr, t0 + 0.55, swing)
        put(tr, t0 + 0.9, ready)
    put(tr, 7.4, ready)
    put(tr, 7.7, wind)
    put(tr, 7.95, swing)                               # got it
    tr.show("net_in", [(0, None), (8.0, "net_bug"), (11.0, None)])
    ring = where(tr, 7.95, NET_RING)
    path = [(1.05, out)]
    t = 1.25
    while t < 7.6:
        a = math.radians(swing_at(t))
        r = 9 + 2 * math.sin(t * 2.3)
        path.append((t, (math.sin(a) * r, 31 + 4 * math.sin(t * 3.1), -math.cos(a) * r)))
        t += 0.1
    path.append((7.95, tuple(ring)))
    for t, p in path:                                  # placed in the world, whichever way he has turned
        fly_to(tr, t, p)
        tr.key("fly", t, 0, math.degrees(math.atan2(p[0], -p[2])) + 90, 20 * math.sin(t * 9))
    fly_to(tr, 0, out)
    tr.show("bug", [(0, None), (1.05, "bug"), (7.95, None)])
    tr.show("jar", [(0, None), (1.05, "jar_empty"), (11.0, "jar_bright"), (12.2, None)])
    tr.show("jar_glow", [(0, None), (11.0, "jar_glow"), (11.9, None)])
    put(tr, 8.6, {"arm_r": (-70, 0, 20), "fore_r": (-60, 0, 0), "hand_r": (0, 0, 0), "hnet": (-20, 0, 0)})
    up = lambda t: net_pose(tr, t, ahead(jar(t), 0, 3.5, 0), None, {"arm_r": (-170, 0, 20), "fore_r": (-20, 0, 0), "hand_r": (0, 0, 0), "hnet": (60, 0, 0)})
    put(tr, 9.6, up(9.6))
    tip = up(10.6)
    put(tr, 10.6, tip)
    tip2 = dict(tip)
    tip2["hnet"] = (tip["hnet"][0] + 30, tip["hnet"][1], tip["hnet"][2])
    put(tr, 10.95, tip2)
    put(tr, 11.4, tip)
    put(tr, 12.2, {"arm_r": (-60, 0, 30), "fore_r": (-40, 0, 0), "hand_r": (0, 0, 0), "hnet": (0, 0, 0)})
    back = draw_net(tr, 12.9)
    put(tr, 12.6, back)
    put(tr, 12.9, back)
    put(tr, 13.15, {**back, "hnet": ZERO})
    put(tr, 13.5, OUT_R)
    put(tr, 13.85, BACK_R)
    put(tr, tr.seconds, {**BACK_R, "hnet": ZERO})
    hair(tr, 0)
    hair(tr, 1.0)
    hair(tr, 1.1, up=0.5)
    settle(tr, 1.25, 0.5, 0.15, 4)
    tr.show("eyes", [(0, None), (0.45, "eyes_wide"), (1.3, None), (2.0, "eyes_right"), (3.0, "eyes_wide"), (4.2, "eyes_right"), (5.2, "eyes_wide"), (6.2, "eyes_right"),
                     (7.6, "eyes_wide"), (8.2, "eyes_happy"), (9.2, None), (11.0, "eyes_happy"), (12.4, None)] + blinks([13.0]))
    tr.show("mouth", [(0, None), (0.45, "mouth_o"), (1.3, "mouth_wide"), (2.0, "mouth_pout"), (3.7, "mouth_wide"), (4.3, "mouth_pout"), (5.7, "mouth_wide"),
                      (6.3, "mouth_pout"), (7.9, "mouth_wide"), (8.2, "mouth_grin"), (9.2, None), (11.0, "mouth_grin"), (12.6, "mouth_smile"), (13.4, None)])
    return tr


def step_legs(tr, t, lift, side, k=1.0):
    """A step's leg at t: the knee up by `lift` (0: standing)."""
    base_l, base_s = STAND["leg_" + side], STAND["shin_" + side]
    tr.key("leg_" + side, t, base_l[0] - 42 * lift * k, base_l[1], base_l[2])
    tr.key("shin_" + side, t, base_s[0] + 52 * lift * k, base_s[1], base_s[2])


@once
def page_chase():
    """He is writing when the wind takes a page out of his book. He lunges after it, one leg in the air, snatches it,
    nearly goes over, recovers, smooths it back into the book, and wipes his brow."""
    tr = begin(9.0)
    put(tr, 0, {"hand_r": ZERO, "hand_l": ZERO})
    # book and pencil out, a few words
    put(tr, 0, BACK_L)
    put(tr, 0.35, OUT_L)
    pocket = reach(tr, 0.75, GRIP_L, ahead(where(tr, 0.75, ("pocket_book", (2.625, 12.8, -3.1))), 0, 0.6, -0.3), left({"arm_r": (-14, 0, 6), "fore_r": (-24, 0, 0)}))
    put(tr, 0.7, pocket)
    put(tr, 0.8, pocket)
    book = hold_book(tr, 1.3)
    put(tr, 1.3, book)
    put(tr, 2.5, book)
    put(tr, 0, BACK_R)
    put(tr, 0.3, OUT_R)
    put(tr, 0.75, ear_pencil(tr, 0.75))
    put(tr, 0.85, ear_pencil(tr, 0.85))
    take_pencil(tr, 0.8, 7.6)
    a, b = write_at(tr, 1.6, -0.9, -0.5), write_at(tr, 1.6, 0.9, -0.5)
    put(tr, 1.35, write_at(tr, 1.35, -0.9, -0.5, 1.4))
    for i in range(8):
        put(tr, 1.5 + i * 0.1, blend(a, b, i / 7 + (0.05 if i % 2 else -0.05)))
    # the gust: the page goes up and away to his left, turning over
    tr.keys("head", [(0, *HEAD), (0.5, 6, 10, 2), (1.3, 22, 14, 2), (2.5, 22, 14, 2), (2.7, 0, 20, 0), (3.0, -16, 34, -4), (3.4, -22, 40, -8), (3.8, -14, 30, 10),
                     (4.2, -4, 20, -10), (4.6, 2, 12, 6), (5.1, 14, 10, 2), (5.8, 20, 12, 2), (6.4, -2, 0, 4), (7.2, 4, -6, 4), (8.4, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (1.3, 4, 6, 0), (2.5, 4, 6, 0), (2.8, -4, 14, 0), (3.3, -6, 20, -14), (3.65, -4, 22, -22), (3.95, -2, 16, 8), (4.25, 0, 14, -10),
                     (4.6, 2, 8, 4), (5.0, 4, 6, 0), (6.0, 4, 6, 0), (6.5, -6, 0, 0), (7.0, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("root", [(0, 0, 0, 0), (2.6, 0, 0, 0), (3.2, 0, 30, 0), (4.6, 0, 26, 0), (5.4, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    for t, dx, dy in ((0, 0, 0), (3.0, 0, 0), (3.5, 2.2, 0.8), (3.7, 2.6, 0.9), (4.0, 2.0, 0.2), (4.4, 1.0, 0), (5.2, 0, 0), (tr.seconds, 0, 0)):
        tr.move("root", t, dx, dy, 0)
    # on one leg: the right one up behind him
    tr.keys("leg_r", [(0, *STAND["leg_r"]), (3.2, *STAND["leg_r"]), (3.55, 30, 0, 10), (3.95, 34, 0, 14), (4.3, 20, 0, 6), (4.7, *STAND["leg_r"]), (tr.seconds, *STAND["leg_r"])])
    tr.keys("shin_r", [(0, *STAND["shin_r"]), (3.2, *STAND["shin_r"]), (3.55, 50, 0, 0), (3.95, 60, 0, 0), (4.3, 30, 0, 0), (4.7, *STAND["shin_r"]), (tr.seconds, *STAND["shin_r"])])
    tr.keys("leg_l", [(0, *STAND["leg_l"]), (3.2, *STAND["leg_l"]), (3.55, -4, 0, -12), (4.3, -4, 0, -6), (4.7, *STAND["leg_l"]), (tr.seconds, *STAND["leg_l"])])
    snatch = reach(tr, 3.65, TIP_R, where(tr, 3.65, ("body", (4.0, 33.0, -11.0))), {"arm_r": (-130, 0, -20), "fore_r": (-10, 0, 0)}, (0, 0, 0))
    put(tr, 2.6, {"arm_r": (-60, 0, 20), "fore_r": (-80, 0, 0), "hand_r": ZERO})
    put(tr, 3.25, {"arm_r": (-110, 0, 0), "fore_r": (-40, 0, 0), "hand_r": ZERO})
    put(tr, 3.65, snatch)
    put(tr, 3.95, {"arm_r": (-120, 0, 60), "fore_r": (-30, 0, 0), "hand_r": ZERO})          # windmilling
    put(tr, 4.25, {"arm_r": (-160, 0, 30), "fore_r": (-40, 0, 0), "hand_r": ZERO})
    put(tr, 4.6, {"arm_r": (-70, 0, 30), "fore_r": (-70, 0, 0), "hand_r": ZERO})
    put(tr, 2.9, book)
    put(tr, 3.6, left({"arm_r": (-40, 0, 70), "fore_r": (-20, 0, 0), "hand_r": ZERO}))       # the book arm out for balance
    put(tr, 3.95, left({"arm_r": (-90, 0, 50), "fore_r": (-30, 0, 0), "hand_r": ZERO}))
    put(tr, 4.25, left({"arm_r": (-20, 0, 80), "fore_r": (-20, 0, 0), "hand_r": ZERO}))
    book2 = hold_book(tr, 5.0)
    put(tr, 5.0, book2)
    put(tr, 6.6, book2)
    # the page, smoothed back on: pressed flat, twice
    press = lambda t, d: write_at(tr, t, d, 0.0, 0.6)
    put(tr, 5.1, press(5.1, -0.8))
    put(tr, 5.4, press(5.4, 0.8))
    put(tr, 5.7, press(5.7, -0.8))
    put(tr, 5.95, press(5.95, 0.6))
    brow = reach(tr, 6.4, ("hand_r", (-4.6, 14.5, -0.5)), ahead(where(tr, 6.4, ("head", (0, 33.0, -5.6))), -2.5, 0, -0.6), {"arm_r": (-90, 0, 30), "fore_r": (-120, 0, 0)}, (0, 0, -30))
    brow2 = reach(tr, 6.7, ("hand_r", (-4.6, 14.5, -0.5)), ahead(where(tr, 6.7, ("head", (0, 33.0, -5.6))), 2.5, 0, -0.6), brow, (0, 0, -30))
    put(tr, 6.35, brow)
    put(tr, 6.75, brow2)
    put(tr, 7.4, ear_pencil(tr, 7.4))
    put(tr, 7.7, ear_pencil(tr, 7.7))
    put(tr, 8.2, OUT_R)
    put(tr, 8.7, BACK_R)
    put(tr, tr.seconds, BACK_R)
    put(tr, 7.2, pocket)
    put(tr, 7.35, pocket)
    put(tr, 7.9, OUT_L)
    put(tr, 8.5, BACK_L)
    put(tr, tr.seconds, BACK_L)
    size_keys(tr, "pocket_book", [(0, 1), (0.75, 1), (0.77, 0), (7.29, 0), (7.31, 1), (tr.seconds, 1)])
    tr.show("book", [(0, None), (0.76, "book_shut"), (1.25, "book"), (6.8, "book_shut"), (7.3, None)])
    start = where(tr, 2.65, BOOK_PAGE)
    caught = 3.65
    path = [(2.65, start, 0)]
    for i in range(1, 6):
        t = 2.65 + i * (caught - 2.65) / 6
        k = i / 6
        tip = where(tr, caught, TIP_R)
        path.append((t, tuple(start[j] + (tip[j] - start[j]) * k + (0, 6 * math.sin(k * math.pi), 0)[j] + (2 * math.sin(i * 1.7), 0, 0)[j] for j in range(3)), i * 70))
    for t, p, r in path:
        fly_to(tr, t, p)
        tr.key("fly", t, r * 0.5, r, r * 0.3)
    for t in (3.65, 3.95, 4.25, 4.6, 4.9):             # in his fist
        fly_to(tr, t, ahead(where(tr, t, TIP_R), 0, 0.6, 0))
        tr.key("fly", t, 0, 30, 0)
    for t in (5.1, 5.4, 5.7, 5.95):                    # flat on the book under his hand
        fly_to(tr, t, ahead(where(tr, t, BOOK_PAGE), 0, 0.15, 0))
        tr.key("fly", t, 90, 90, 0)
    tr.show("page", [(0, None), (2.65, "page"), (6.0, None)])
    tr.keys("scarf", [(0, 0, 0, 0), (2.5, 0, 0, 0), (2.7, -30, 0, -20), (3.0, -20, 0, -30), (3.4, -10, 0, -10), (3.9, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("scarf_tip", [(0, 0, 0, 0), (2.55, 0, 0, 0), (2.8, -30, 0, -20), (3.1, -40, 0, -10), (3.6, -10, 0, 0), (4.1, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    hair(tr, 0)
    hair(tr, 2.5)
    hair(tr, 2.75, back=-0.2, out=0.5)
    settle(tr, 3.1, 0.3, 0.16, 4)
    hair(tr, tr.seconds)
    tr.show("eyes", blinks([0.4]) + [(2.65, "eyes_wide"), (3.9, "eyes_shut"), (4.3, "eyes_wide"), (4.8, None), (5.4, "eyes_half"), (6.0, "eyes_shut"), (6.9, None)] + blinks([8.0]))
    mouth = [(0, None), (1.5, "mouth_open"), (1.62, None), (1.95, "mouth_open"), (2.07, None), (2.65, "mouth_o"), (3.3, "mouth_wide"), (3.9, "mouth_pout"),
             (4.7, "mouth_o"), (5.0, None), (6.1, "mouth_o"), (6.5, "mouth_smile"), (7.5, None)]
    tr.show("mouth", mouth)
    return tr


@once
def pounce():
    """He has seen something in the snow. Net up, he stalks it on tiptoe, step by step, crouches, and pounces. In the
    net: a snowball. He looks at it for a long moment, shrugs, shakes it out, and tiptoes back."""
    tr = begin(12.0)
    put(tr, 0, {"hand_r": ZERO, "hnet": ZERO})
    tr.keys("head", [(0, *HEAD), (0.3, 18, 12, 0), (0.8, 24, 14, 0), (1.6, 22, 10, 0), (2.4, 24, 4, 0), (4.6, 26, 2, 0), (5.2, 30, 0, 0), (5.6, 34, 0, 0), (6.2, 30, 0, 0),
                     (6.6, 8, 0, 0), (7.2, 10, -6, 8), (8.0, 8, 6, -6), (8.6, 4, 0, 0), (9.0, 6, -10, 4), (10.6, 2, -6, 4), (11.5, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (0.3, 4, 0, 0), (1.6, 6, 0, 0), (2.4, 14, 0, 0), (4.8, 14, 0, 0), (5.05, 18, 0, 0), (5.25, 30, 0, 0), (5.6, 30, 0, 0), (6.4, 6, 0, 0),
                     (8.2, 4, 0, 0), (8.5, 4, 0, 0), (9.0, 2, 0, 0), (10.4, 2, 0, 0), (11.2, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    # three stalking steps forward, a pounce, three steps back
    steps = [(2.5, "r", 1), (3.2, "l", 1), (3.9, "r", 1)]
    back = [(8.7, "r", -1.5), (9.3, "l", -1.5), (9.9, "r", -1.5)]       # longer steps back: he came a pounce further
    z = 0.0
    moves = [(0, 0, 0, 0), (2.5, 0, 0, 0)]
    for t, side, sign in steps + back:
        other = "l" if side == "r" else "r"
        step_legs(tr, t, 0, side)
        step_legs(tr, t + 0.3, 1, side)
        step_legs(tr, t + 0.6, 0, side)
        step_legs(tr, t, 0, other)
        step_legs(tr, t + 0.6, 0, other)
        z -= 2.0 * sign
        moves += [(t + 0.3, 0, 0.6, z + 1.0 * sign), (t + 0.6, 0, 0, z)]
        if t == 3.9:
            moves += [(4.8, 0, -0.6, z), (5.05, 0, -1.2, z), (5.3, 0, 1.4, z - 2.0), (5.5, 0, -1.4, z - 3.0), (6.4, 0, -0.6, z - 3.0), (8.4, 0, 0, z - 3.0)]
            z -= 3.0
    moves += [(10.6, 0, 0, 0), (tr.seconds, 0, 0, 0)]
    for t, dx, dy, dz in sorted(moves):
        tr.move("root", t, dx, dy, dz)
    for side in "rl":
        base_l, base_s = STAND["leg_" + side], STAND["shin_" + side]
        for t, kl, ks in ((4.8, 2.2, 2.0), (5.05, 2.8, 2.6), (5.3, 0.4, 0.4), (5.5, 3.0, 2.8), (6.4, 2.0, 1.8), (8.4, 1.0, 1.0)):
            tr.key("leg_" + side, t, base_l[0] * kl, base_l[1], base_l[2])
            tr.key("shin_" + side, t, base_s[0] * ks, base_s[1], base_s[2])
        tr.key("leg_" + side, tr.seconds, *base_l)
        tr.key("shin_" + side, tr.seconds, *base_s)
    put(tr, 0, BACK_R)
    put(tr, 0.6, OUT_R)
    grab = draw_net(tr, 1.3)
    put(tr, 1.05, {**grab, "hnet": ZERO})
    put(tr, 1.3, grab)
    net_out(tr, 1.3, 10.9)
    high = {"arm_r": (-175, 0, 16), "fore_r": (-40, 0, 0), "hand_r": (20, 0, 0), "hnet": (80, 0, 0)}
    put(tr, 2.0, high)
    put(tr, 4.8, high)
    put(tr, 5.05, {"arm_r": (-185, 0, 16), "fore_r": (-30, 0, 0), "hand_r": (30, 0, 0), "hnet": (95, 0, 0)})
    ground = lambda t: net_pose(tr, t, (where(tr, t, ("root", (0, 0, 0)))[0] - 2.0, 1.0, where(tr, t, ("root", (0, 0, 0)))[2] - 11.0),
                                ahead(where(tr, t, ("body", (-6.0, 20.0, -4.0))), 0, 0, 0), {"arm_r": (-70, 0, 20), "fore_r": (-10, 0, 0), "hand_r": (0, 0, 0), "hnet": (-20, 0, 0)})
    slam = ground(5.5)
    put(tr, 5.4, slam)
    put(tr, 6.2, slam)
    look = lambda t: net_pose(tr, t, ahead(where(tr, t, ("head", (0, 30.0, -13.0))), 0, 0, 0), where(tr, t, ("body", (-8.0, 20.0, -8.0))),
                              {"arm_r": (-70, 0, 30), "fore_r": (-60, 0, 0), "hand_r": (0, 0, 0), "hnet": (-30, 0, 0)})
    put(tr, 6.8, look(6.8))
    put(tr, 8.0, look(8.0))
    shake = look(8.0)
    for i, t in enumerate((8.15, 8.3, 8.45, 8.6)):
        q = dict(shake)
        q["hnet"] = (shake["hnet"][0] + (25 if i % 2 == 0 else -15), shake["hnet"][1], shake["hnet"][2])
        put(tr, t, q)
    carry = lambda t: net_pose(tr, t, where(tr, t, ("body", (-9.0, 38.0, -3.0))), where(tr, t, ("body", (-8.0, 30.0, -3.0))),
                               {"arm_r": (-40, 0, 30), "fore_r": (-60, 0, 0), "hand_r": (0, 0, 0), "hnet": (60, 0, 0)})
    put(tr, 9.0, carry(9.0))                          # carried upright at his side on the way back
    put(tr, 10.4, carry(10.4))
    backp = draw_net(tr, 10.9)
    put(tr, 10.75, backp)
    put(tr, 10.9, backp)
    put(tr, 11.15, {**backp, "hnet": ZERO})
    put(tr, 11.5, {"arm_r": (-60, 0, 20), "fore_r": (-60, 0, 0), "hand_r": ZERO, "hnet": ZERO})
    put(tr, 11.75, OUT_R)
    put(tr, 11.95, BACK_R)
    put(tr, tr.seconds, {**BACK_R, "hnet": ZERO})
    tr.show("net_in", [(0, None), (5.5, "net_ball"), (8.3, None)])
    # the left hand: a finger to his lips, hush; out for balance while he stalks
    hush = reach(tr, 0.6, TIP_L, ahead(where(tr, 0.6, MOUTH), 0.2, 0.3, -0.5), left({"arm_r": (-50, 0, 20), "fore_r": (-125, 0, 0)}), (0, 0, 0))
    put(tr, 0, BACK_L)
    put(tr, 0.35, OUT_L)
    put(tr, 0.6, hush)
    put(tr, 1.4, hush)
    put(tr, 2.2, left({"arm_r": (-30, 0, 40), "fore_r": (-50, 0, 0), "hand_r": (0, 0, 20)}))
    put(tr, 4.8, left({"arm_r": (-30, 0, 40), "fore_r": (-50, 0, 0), "hand_r": (0, 0, 20)}))
    put(tr, 5.4, left({"arm_r": (-60, 0, 50), "fore_r": (-30, 0, 0), "hand_r": (0, 0, 20)}))
    put(tr, 6.4, left({"arm_r": (-20, 0, 20), "fore_r": (-40, 0, 0), "hand_r": ZERO}))
    put(tr, 7.4, left({"arm_r": (-20, 0, 20), "fore_r": (-40, 0, 0), "hand_r": ZERO}))
    put(tr, 7.7, left({"arm_r": (-40, 0, 40), "fore_r": (-70, 0, 0), "hand_r": (0, 0, 30)}))     # a shrug
    put(tr, 8.0, left({"arm_r": (-20, 0, 20), "fore_r": (-40, 0, 0), "hand_r": ZERO}))
    put(tr, 10.3, OUT_L)
    put(tr, 10.9, BACK_L)
    put(tr, tr.seconds, BACK_L)
    tr.show("point_l", [(0, None), (0.45, "point_l"), (1.6, None)])
    for t, d in ((0, 0), (7.45, 0), (7.6, 0.6), (7.9, 0), (tr.seconds, 0)):
        tr.move("body", t, 0, d, 0)
    tr.show("eyes", [(0, None), (0.3, "eyes_wide"), (0.9, "eyes_half"), (5.1, "eyes_shut"), (5.6, "eyes_wide"), (6.9, None), (7.0, "eyes_wide"), (7.4, "eyes_half"),
                     (8.3, None), (8.6, "eyes_happy"), (9.4, "eyes_half"), (10.5, None)] + blinks([11.4]))
    tr.show("mouth", [(0, None), (0.3, "mouth_o"), (0.6, None), (0.9, "mouth_pout"), (5.1, "mouth_wide"), (5.6, "mouth_o"), (7.0, "mouth_o"), (7.4, "mouth_pout"),
                      (8.6, "mouth_smile"), (9.4, "mouth_pout"), (10.6, None)])
    return tr


@once
def spark():
    """He points up at his jar, curious; a spark jumps down to his fingertip. Every hair stands up, singed. He shakes
    his hand, blows on the finger, and, grinning, reaches up again; the jar flickers a warning and he snatches the
    finger back. He pats his hair down."""
    tr = begin(9.2)
    put(tr, 0, {"hand_r": ZERO})
    jar = lambda t: where(tr, t, JAR)
    near = lambda t, d: reach(tr, t, TIP_R, ahead(jar(t), -0.6, -3.0 - d, 0.2), {"arm_r": (-160, 0, 10), "fore_r": (-20, 0, 0)}, (0, 0, 0))
    put(tr, 0, BACK_R)
    put(tr, 0.35, OUT_R)
    put(tr, 1.0, near(1.0, 2.0))
    put(tr, 1.9, near(1.9, 0.6))
    put(tr, 2.15, near(2.15, 0.4))
    put(tr, 2.25, {"arm_r": (-120, 0, 30), "fore_r": (-40, 0, 0), "hand_r": (0, 0, 0)})      # zap
    jolt = {"arm_r": (-90, 0, 40), "fore_r": (-20, 0, 0), "hand_r": (0, 0, 0)}
    put(tr, 2.6, jolt)
    put(tr, 3.2, jolt)
    for i, t in enumerate((3.3, 3.42, 3.54, 3.66, 3.78, 3.9)):    # shaking the hand
        put(tr, t, {"arm_r": (-60, 0, 30), "fore_r": (-70, 0, 0), "hand_r": (0, 0, 40 if i % 2 else -40)})
    blow = reach(tr, 4.3, TIP_R, ahead(where(tr, 4.3, MOUTH), -0.2, 0.3, -1.2), {"arm_r": (-50, 0, 20), "fore_r": (-125, 0, 0)}, (0, 0, 0))
    put(tr, 4.2, blow)
    put(tr, 4.7, blow)
    put(tr, 5.4, near(5.4, 2.5))
    put(tr, 5.9, near(5.9, 1.2))
    put(tr, 6.05, {"arm_r": (-70, 0, 30), "fore_r": (-80, 0, 0), "hand_r": (0, 0, 0)})        # no thank you
    wag = {"arm_r": (-110, 0, 20), "fore_r": (-60, 0, 0), "hand_r": (0, 0, 0)}
    for i, t in enumerate((6.4, 6.55, 6.7, 6.85)):
        put(tr, t, {**wag, "hand_r": (0, 0, 25 if i % 2 else -25)})
    pat = lambda t, k, d: reach(tr, t, ("hand_" + k, ((-5.0 if k == "r" else 5.0), 13.5, -1.0)), where(tr, t, ("head", ((-5.4 if k == "r" else 5.4), 32.0 - d, 0.5))),
                                {"arm_" + k: (-140, 0, 40 if k == "r" else -40), "fore_" + k: (-90, 0, 0)}, (0, 0, 0))
    for i, t in enumerate((7.3, 7.5, 7.7)):
        put(tr, t, pat(t, "r", 0.8 if i % 2 else 0))
    put(tr, 8.2, {"arm_r": (-30, 0, 18), "fore_r": (-40, 0, 0), "hand_r": ZERO})
    put(tr, 8.6, OUT_R)
    put(tr, 9.0, BACK_R)
    put(tr, tr.seconds, BACK_R)
    put(tr, 0, BACK_L)
    put(tr, 6.6, BACK_L)
    put(tr, 6.95, OUT_L)
    for i, t in enumerate((7.3, 7.5, 7.7)):
        put(tr, t, pat(t, "l", 0 if i % 2 else 0.8))
    put(tr, 8.2, left({"arm_r": (-30, 0, 18), "fore_r": (-40, 0, 0), "hand_r": ZERO}))
    put(tr, 8.7, OUT_L)
    put(tr, 9.1, BACK_L)
    put(tr, tr.seconds, BACK_L)
    tr.show("point_r", [(0, None), (0.7, "point_r"), (7.1, None)])
    tr.show("spark", [(0, None), (2.17, "spark"), (2.5, None)])
    tr.show("jar", [(0, None), (2.12, "jar_bright"), (2.6, None), (5.85, "jar_bright"), (5.95, None), (6.05, "jar_bright"), (6.15, None)])
    tr.show("jar_glow", [(0, None), (2.12, "jar_glow"), (2.5, None)])
    frizz(tr, 2.2, 7.6)
    hair(tr, 0)
    hair(tr, 2.15)
    hair(tr, 2.22, up=1.1, out=0.35)
    hair(tr, 2.5, up=0.95, out=0.25)
    hair(tr, 7.3, up=0.95, out=0.25)
    hair(tr, 7.5, up=0.4)
    hair(tr, 7.7, up=0.0, back=0.3)
    settle(tr, 7.85, 0.35, 0.13, 4)
    hair(tr, tr.seconds)
    # the little smoke that rises off his hair afterwards
    top = where(tr, 2.5, ("head", (0, 36.0, -1)))
    for t, dy, sz in ((0, 0, 0.01), (2.4, 0, 0.01), (2.5, 0, 0.35), (3.4, 4.0, 0.5), (4.2, 8.0, 0.25), (4.25, 8.0, 0.01), (tr.seconds, 8.0, 0.01)):
        fly_to(tr, t, ahead(top, 0, dy, 0), "puff")
        size_keys(tr, "puff", [(t, sz)])
    tr.show("puff_c", [(0, None), (2.5, "puff_c"), (4.25, None)])
    shake = [(0, 0, 0, 0), (2.15, 0, 0, 0)]
    for i in range(10):
        shake.append((2.2 + i * 0.04, -4, 0, 5 if i % 2 else -5))
    shake += [(2.65, -6, 0, 0), (3.2, -4, 0, 0), (3.9, 0, 0, 0), (5.3, -4, 0, 0), (5.9, -5, 0, 0), (6.05, 2, 0, 0), (6.5, 0, 0, 0), (tr.seconds, 0, 0, 0)]
    tr.keys("body", shake)
    tr.keys("head", [(0, *HEAD), (0.6, -16, -4, 2), (1.9, -26, -2, 2), (2.15, -28, 0, 0), (2.25, -10, 0, 0), (2.6, -6, 0, 0), (3.2, -6, 0, 0), (3.6, 6, -10, 4),
                     (4.3, 8, -6, 0), (4.8, 2, -4, 0), (5.4, -22, 0, 0), (5.9, -26, 0, 0), (6.1, -8, 8, 4), (6.9, -4, -6, 6), (7.4, 6, 0, 0), (8.6, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("lure", [(0, 0, 0, 0), (2.1, 0, 0, 0), (2.2, 10, 0, -8), (2.6, -6, 0, 5), (3.1, 3, 0, -2), (3.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.show("eyes", blinks([0.3]) + [(1.0, "eyes_wide"), (1.8, None), (2.17, "eyes_wide"), (3.3, "eyes_shut"), (4.0, None), (4.3, "eyes_half"), (4.9, None),
                                     (5.4, "eyes_happy"), (5.95, "eyes_wide"), (6.3, "eyes_happy"), (7.0, None), (7.3, "eyes_shut"), (8.0, None)] + blinks([8.6]))
    tr.show("mouth", [(0, None), (1.0, "mouth_o"), (1.6, "mouth_pout"), (2.17, "mouth_grin"), (3.3, "mouth_wide"), (4.0, None), (4.3, "mouth_o"), (4.8, None),
                      (5.4, "mouth_grin"), (5.95, "mouth_o"), (6.3, "mouth_smile"), (7.3, "mouth_pout"), (8.0, "mouth_smile"), (8.8, None)])
    return tr


@once
def eureka():
    """Deep in thought, rocking on his heels: then up shoots a finger, Eureka, with a hop. He holds it there, beaming.
    His face falls. What was it? The finger sinks, scratches his head; a shrug, and back to thinking."""
    tr = begin(8.4)
    put(tr, 0, {"hand_r": ZERO})
    tr.keys("head", [(0, *HEAD), (0.6, 14, -6, 4), (1.6, 16, -4, 2), (1.75, -12, 0, 0), (2.2, -14, 0, -4), (3.2, -12, 0, 4), (3.6, -16, -10, 8), (4.2, -20, -14, 10),
                     (4.8, -8, -6, 8), (5.6, 2, 0, -6), (6.2, 0, 0, 6), (6.8, 14, -6, 4), (7.8, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (0.5, 3, 0, 0), (1.0, -1, 0, 0), (1.5, 4, 0, 0), (1.7, -14, 0, 0), (2.3, -12, 0, 0), (3.2, -10, 0, 0), (4.4, -6, 0, 3), (5.6, -2, 0, 0),
                     (6.0, 0, 0, 0), (6.8, 2, 0, 0), (7.4, -1, 0, 0), (8.0, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    for t, d in ((0, 0), (0.5, 0), (0.75, 0.3), (1.0, 0), (1.25, 0.3), (1.5, -0.3), (1.65, 1.6), (1.85, 1.2), (2.0, -0.4), (2.2, 0), (5.5, 0), (5.7, 0.5), (5.9, 0), (6.8, 0),
                 (7.05, 0.3), (7.3, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, d, 0)
    for side in "rl":
        base_l, base_s = STAND["leg_" + side], STAND["shin_" + side]
        for t, k in ((0, 1), (1.5, 1.6), (1.65, 0.2), (1.85, 0.4), (2.0, 1.8), (2.3, 1), (tr.seconds, 1)):
            tr.key("leg_" + side, t, base_l[0] * k, base_l[1], base_l[2])
            tr.key("shin_" + side, t, base_s[0] * k, base_s[1], base_s[2])
    up = {"arm_r": (-150, 0, -20), "fore_r": (-20, 0, 0), "hand_r": (0, 0, 0)}         # up and out to his side, where all can see it
    put(tr, 0, BACK_R)
    put(tr, 1.5, BACK_R)
    put(tr, 1.72, up)
    put(tr, 3.2, up)
    put(tr, 3.6, {"arm_r": (-146, 0, -14), "fore_r": (-26, 0, 0), "hand_r": (0, 0, 10)})
    put(tr, 4.2, {"arm_r": (-140, 0, 4), "fore_r": (-50, 0, 0), "hand_r": (0, 0, 20)})
    scratch = lambda t, d: reach(tr, t, ("hand_r", (-5.5, 13.0, -1.0)), ahead(where(tr, t, ("head", (-3.0, 34.6, -0.5))), d, 0.4, 0), {"arm_r": (-150, 0, 30), "fore_r": (-90, 0, 0)}, (0, 0, 0))
    for i, t in enumerate((4.7, 4.85, 5.0, 5.15, 5.3)):
        put(tr, t, scratch(t, 0.6 if i % 2 else -0.6))
    shrug = {"arm_r": (-30, 0, 34), "fore_r": (-70, 0, 0), "hand_r": (0, 0, 20)}
    put(tr, 5.8, shrug)
    put(tr, 6.0, shrug)
    put(tr, 6.6, OUT_R)
    put(tr, 7.1, BACK_R)
    put(tr, tr.seconds, BACK_R)
    put(tr, 0, BACK_L)
    put(tr, 5.3, BACK_L)
    put(tr, 5.55, OUT_L)
    put(tr, 5.8, left(shrug))
    put(tr, 6.0, left(shrug))
    put(tr, 6.6, OUT_L)
    put(tr, 7.2, BACK_L)
    put(tr, tr.seconds, BACK_L)
    for t, d in ((0, 0), (5.6, 0), (5.8, 0.6), (6.1, 0), (tr.seconds, 0)):
        tr.move("body", t, 0, d, 0)
    tr.show("point_r", [(0, None), (1.6, "point_r"), (4.5, None)])
    tr.show("jar", [(0, None), (1.7, "jar_bright"), (2.4, None)])
    tr.show("jar_glow", [(0, None), (1.72, "jar_glow"), (2.2, None)])
    hair(tr, 0)
    hair(tr, 1.6)
    hair(tr, 1.72, up=0.5, out=0.2)
    settle(tr, 1.9, 0.5, 0.15, 4)
    hair(tr, tr.seconds)
    tr.show("eyes", [(0, None), (0.3, "eyes_half"), (1.65, "eyes_wide"), (3.3, None), (3.4, "eyes_half"), (3.8, "eyes_right"), (4.6, "eyes_half"), (5.6, "eyes_shut"),
                     (6.0, "eyes_half"), (7.8, None)])
    tr.show("mouth", [(0, None), (0.3, "mouth_pout"), (1.65, "mouth_wide"), (2.3, "mouth_grin"), (3.3, None), (3.6, "mouth_o"), (4.4, "mouth_pout"), (5.6, "mouth_pout"),
                      (6.4, None), (6.9, "mouth_pout"), (7.9, None)])
    return tr


ROD_DOWN = None


def rod_down():
    """The rod swung down over his left shoulder so the jar hangs at his ear (solved once)."""
    global ROD_DOWN
    if ROD_DOWN is None:
        tr = begin(1.0)
        ear = where(tr, 0.5, ("head", (5.3, 30.4, -1.2)))
        ROD_DOWN = solve(tr, 0.5, [JAR + (ahead(ear, 2.6, -0.5, -0.3), 1.0)], {"rod": (20, 0, 40), "rod_tip": (0, 0, 0)},
                         limits={(b, a): (-90, 90) for b in ("rod", "rod_tip") for a in "xyz"})
    return ROD_DOWN


@once
def jar_dance():
    """He swings his jar down on its rod to his ear and listens. Something in there keeps a beat; he nods along,
    then bobs, then dances a little, eyes shut. Then he sees he is being watched, lets the jar spring back up,
    straightens his coat, and whistles at the sky."""
    tr = begin(12.6)
    put(tr, 0, {"hand_l": ZERO, "hand_r": ZERO})
    down = rod_down()
    rod_pt = ("rod", (0, 33.5, 4.6))
    # the left hand: up over the shoulder to the rod, pulls it down, holds it while he listens and dances
    put(tr, 0, BACK_L)
    put(tr, 0.4, OUT_L)
    for t, k in ((1.1, 0.0), (1.4, 0.35), (1.7, 0.75), (1.9, 1.0)):
        r = {b: tuple(v * k for v in down[b]) for b in down}
        put(tr, t, r)
        put(tr, t, reach(tr, t, PINCH_L, where(tr, t, rod_pt), left({"arm_r": (-160, 0, 10), "fore_r": (-80, 0, 0)}), (0, 0, 0)))
    for t in (2.6, 4.0, 5.5, 7.0, 8.6, 9.3):
        put(tr, t, down)
        put(tr, t, reach(tr, t, PINCH_L, where(tr, t, rod_pt), left({"arm_r": (-160, 0, 10), "fore_r": (-80, 0, 0)}), (0, 0, 0)))
    # let go: it springs up and swings
    for t, k in ((9.45, 1.0), (9.65, -0.25), (9.9, 0.12), (10.2, -0.05), (10.5, 0.0), (tr.seconds, 0.0)):
        put(tr, t, {b: tuple(v * k for v in down[b]) for b in down})
    put(tr, 9.75, left({"arm_r": (-120, 0, 20), "fore_r": (-60, 0, 0), "hand_r": ZERO}))
    put(tr, 10.3, OUT_L)
    put(tr, 10.8, BACK_L)
    put(tr, tr.seconds, BACK_L)
    tr.keys("lure", [(0, 0, 0, 0), (1.0, 0, 0, 0), (1.5, 0, 0, -10), (2.1, 0, 0, 6), (2.6, 0, 0, 0), (9.45, 0, 0, 0), (9.7, 20, 0, -16), (10.1, -12, 0, 10), (10.5, 7, 0, -5),
                     (10.9, -3, 0, 2), (11.4, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    for name, k in (("tuft_l", 1.0), ("tuft_b", 1.0), ("tuft_l2", 0.6)):         # the rod presses the hair on that side flat
        tr.keys(name, [(0, 0, 0, 0), (1.3, 0, 0, 0), (1.9, -30 * k, 0, -40 * k), (9.4, -30 * k, 0, -40 * k), (9.6, 10 * k, 0, 10 * k), (9.9, -4 * k, 0, -4 * k),
                       (10.3, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    # the beat: the jar flickers in it, he nods, then bobs, then dances
    beat = 0.5
    t0 = 3.0
    head = [(0, *HEAD), (0.6, -14, 4, 0), (1.2, -10, 10, 8), (2.0, 4, 14, 16), (2.8, 4, 14, 18)]
    body = [(0, 0, 0, 0), (2.6, 0, 0, 2), (t0, 0, 0, 2)]
    root = [(0, 0, 0, 0), (t0, 0, 0, 0)]
    jar = [(0, None)]
    for i in range(12):
        t = t0 + i * beat
        k = 1 if i % 2 == 0 else -1
        lvl = 0 if i < 4 else 1 if i < 8 else 2
        head.append((t, 4 + 8 * (i % 2 == 0), 14, 16 + (4 * k if lvl > 0 else 0)))
        body.append((t, 2 * lvl if i % 2 == 0 else 0, 4 * k * lvl, 2 + 3 * k * lvl))
        root.append((t, 0, 6 * k * (lvl == 2), 0))
        jar += [(t, "jar_bright"), (t + 0.12, None)]
        if lvl >= 1:
            tr.move("root", t, 0, -0.7 if i % 2 == 0 else 0, 0)
            for side in "rl":
                base_l, base_s = STAND["leg_" + side], STAND["shin_" + side]
                kk = 2.0 if i % 2 == 0 else 1.0
                tr.key("leg_" + side, t, base_l[0] * kk, base_l[1], base_l[2])
                tr.key("shin_" + side, t, base_s[0] * kk, base_s[1], base_s[2])
        if lvl == 2:                                   # the right hand snaps along
            put(tr, t, {"arm_r": (-60, 0, 30 + 10 * k), "fore_r": (-90, 0, 0), "hand_r": (0, 0, 20 * k)})
    end = t0 + 12 * beat
    tr.move("root", 0, 0, 0, 0)
    tr.move("root", t0 + 4 * beat - 0.3, 0, 0, 0)
    tr.move("root", end, 0, 0, 0)
    tr.move("root", tr.seconds, 0, 0, 0)
    for side in "rl":
        tr.key("leg_" + side, end + 0.2, *STAND["leg_" + side])
        tr.key("shin_" + side, end + 0.2, *STAND["shin_" + side])
        tr.key("leg_" + side, tr.seconds, *STAND["leg_" + side])
        tr.key("shin_" + side, tr.seconds, *STAND["shin_" + side])
    put(tr, 0, BACK_R)
    put(tr, t0 + 8 * beat - 0.5, BACK_R)
    put(tr, t0 + 8 * beat - 0.2, OUT_R)
    put(tr, end + 0.15, {"arm_r": (-40, 0, 20), "fore_r": (-60, 0, 0), "hand_r": ZERO})       # caught: frozen mid-move
    put(tr, 9.4, {"arm_r": (-40, 0, 20), "fore_r": (-60, 0, 0), "hand_r": ZERO})
    tug = reach(tr, 10.0, GRIP_R, where(tr, 10.0, ("body", (-1.5, 26.0, -3.2))), {"arm_r": (-40, 0, 10), "fore_r": (-100, 0, 0)}, (0, 0, 0))
    put(tr, 9.9, tug)                                  # straightens his lapel
    put(tr, 10.2, tug)
    put(tr, 10.7, OUT_R)
    put(tr, 11.2, BACK_R)
    put(tr, tr.seconds, BACK_R)
    tr.keys("head", head + [(end + 0.1, 4, 22, 10), (end + 0.6, 0, -24, 0), (9.4, 0, -26, 0), (9.8, -4, 0, 0), (10.6, -22, 10, -6), (11.6, -20, -6, 4), (12.3, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", body + [(end + 0.1, -4, 0, 0), (9.4, -4, 0, 0), (10.0, -6, 0, 0), (11.0, -2, 0, 0), (12.0, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("root", root + [(end + 0.1, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.show("jar", jar + [(end, None)])
    tr.show("eyes", [(0, None), (0.5, "eyes_wide"), (1.0, None), (2.0, "eyes_half"), (2.6, "eyes_shut"), (end, "eyes_wide"), (end + 0.5, "eyes_left"), (9.4, "eyes_wide"),
                     (9.7, None), (10.6, "eyes_half"), (11.9, None)] + blinks([12.2]))
    mouth = [(0, None), (2.2, "mouth_o"), (3.0, "mouth_smile")]
    for i in range(4, 12, 2):
        mouth += [(t0 + i * beat, "mouth_o"), (t0 + i * beat + 0.25, "mouth_grin")]
    mouth += [(end, "mouth_o"), (end + 0.5, "mouth_pout"), (9.8, None), (10.6, "mouth_o"), (11.0, "mouth_pout"), (11.3, "mouth_o"), (11.7, None)]
    tr.show("mouth", mouth)
    return tr


@once
def taste():
    """He uncorks a tube and takes a careful taste. The face he makes. A shudder from his boots to his hair; his
    tongue comes out. He smacks his lips, thinks it over, and takes another taste."""
    tr = begin(8.8)
    put(tr, 0, {"hand_r": ZERO})
    put(tr, 0, BACK_R)
    put(tr, 0.35, OUT_R)
    put(tr, 0.8, take_vial(tr, 0.8, "r", "vial_a"))
    put(tr, 0.95, take_vial(tr, 0.95, "r", "vial_a"))
    look = lambda t: tube_at(tr, t, "r", ahead(where(tr, t, LENS), -0.5, -3.5, -4.5))
    sip = lambda t: tube_at(tr, t, "r", ahead(where(tr, t, MOUTH), -1.4, -1.8, -2.0), (1.0, 1.4, 2.0))
    put(tr, 1.5, look(1.5))
    put(tr, 2.0, look(2.0))
    put(tr, 2.4, sip(2.4))
    put(tr, 2.7, sip(2.7))
    away = {"arm_r": (-40, 0, 40), "fore_r": (-60, 0, 0), "hand_r": (0, 0, 0)}
    put(tr, 3.0, away)
    put(tr, 5.4, away)
    put(tr, 5.9, look(5.9))
    put(tr, 6.3, sip(6.3))
    put(tr, 6.6, sip(6.6))
    put(tr, 7.0, look(7.0))
    put(tr, 7.6, take_vial(tr, 7.6, "r", "vial_a"))
    put(tr, 7.75, take_vial(tr, 7.75, "r", "vial_a"))
    put(tr, 8.2, OUT_R)
    put(tr, 8.6, BACK_R)
    put(tr, tr.seconds, BACK_R)
    swap(tr, "vial_a", "tube_a", "tube_r", 0.88, 7.68)
    tr.keys("head", [(0, *HEAD), (0.6, 14, -4, 2), (1.5, 6, -6, 4), (2.0, 4, -6, -4), (2.4, -10, 0, 0), (2.7, -12, 0, 0), (3.0, 4, 0, 0), (3.3, 6, 14, 0), (3.45, 6, -14, 0),
                     (3.6, 6, 12, 0), (3.75, 6, -10, 0), (3.9, 6, 0, 0), (4.6, -4, -8, 8), (5.2, -6, -10, 10), (5.9, 4, -6, 0), (6.3, -12, 0, 0), (6.6, -12, 0, 0),
                     (7.0, 4, -6, 4), (7.4, 8, 0, 0), (8.4, *HEAD), (tr.seconds, *HEAD)])
    shudder = [(0, 0, 0, 0), (2.7, 0, 0, 0)]
    for i in range(12):
        shudder.append((2.8 + i * 0.05, 3, 0, 5 if i % 2 else -5))
    shudder += [(3.4, 0, 0, 0), (7.2, 0, 0, 0), (7.4, 4, 0, 0), (7.6, 0, 0, 0), (tr.seconds, 0, 0, 0)]
    tr.keys("body", shudder)
    hair(tr, 0)
    hair(tr, 2.75)
    hair(tr, 2.85, up=0.45, out=0.3)
    settle(tr, 3.4, 0.45, 0.13, 4)
    hair(tr, tr.seconds)
    tr.show("xmouth", [(0, None), (3.2, "tongue"), (3.95, None)])
    tr.show("eyes", blinks([0.3]) + [(1.5, "eyes_wide"), (2.4, "eyes_shut"), (2.75, "eyes_wide"), (2.95, "eyes_shut"), (4.0, None), (4.5, "eyes_right"), (5.4, None),
                                     (6.3, "eyes_shut"), (6.8, "eyes_happy"), (7.6, None)] + blinks([8.3]))
    mouth = [(0, None), (1.6, "mouth_o"), (2.2, None), (2.4, "mouth_pout"), (2.75, "mouth_wide"), (3.2, None), (3.95, "mouth_pout")]
    for i, t in enumerate((4.3, 4.5, 4.7, 4.9)):
        mouth.append((t, "mouth_chew" if i % 2 == 0 else "mouth_chew2"))
    mouth += [(5.1, "mouth_pout"), (5.5, None), (6.3, "mouth_pout"), (6.7, "mouth_chew"), (6.9, "mouth_chew2"), (7.1, "mouth_smile"), (8.4, None)]
    tr.show("mouth", mouth)
    return tr


@once
def book_kick():
    """Writing, he fumbles the notebook. Out goes his foot: it lands on his boot. He wobbles on one leg, kicks it up,
    catches it, and looks round to see whether anybody saw that. Somebody did, he hopes."""
    tr = begin(9.0)
    put(tr, 0, {"hand_r": ZERO, "hand_l": ZERO})
    put(tr, 0, BACK_L)
    put(tr, 0.35, OUT_L)
    pocket = reach(tr, 0.75, GRIP_L, ahead(where(tr, 0.75, ("pocket_book", (2.625, 12.8, -3.1))), 0, 0.6, -0.3), left({"arm_r": (-14, 0, 6), "fore_r": (-24, 0, 0)}))
    put(tr, 0.7, pocket)
    put(tr, 0.8, pocket)
    book = hold_book(tr, 1.3)
    put(tr, 1.3, book)
    put(tr, 2.3, book)
    put(tr, 0, BACK_R)
    put(tr, 0.3, OUT_R)
    put(tr, 0.75, ear_pencil(tr, 0.75))
    put(tr, 0.85, ear_pencil(tr, 0.85))
    take_pencil(tr, 0.8, 7.4)
    a, b = write_at(tr, 1.6, -0.9, 0.0), write_at(tr, 1.6, 0.9, 0.0)
    put(tr, 1.35, write_at(tr, 1.35, -0.9, 0.0, 1.4))
    for i in range(7):
        put(tr, 1.5 + i * 0.1, blend(a, b, i / 6 + (0.05 if i % 2 else -0.05)))
    # the fumble: the book jumps out of his hand and falls; the right foot goes out under it
    put(tr, 2.45, {**book, "hand_l": (40, 0, 30)})
    grab_air = left({"arm_r": (-60, 0, 10), "fore_r": (-30, 0, 0), "hand_r": (0, 0, 0)})
    put(tr, 2.75, grab_air)
    balance_l = left({"arm_r": (-20, 0, 70), "fore_r": (-20, 0, 0), "hand_r": ZERO})
    balance_r = {"arm_r": (-20, 0, 70), "fore_r": (-20, 0, 0), "hand_r": ZERO}
    put(tr, 3.1, balance_l)
    put(tr, 3.1, balance_r)
    put(tr, 3.5, {"arm_r": (-40, 0, 60), "fore_r": (-30, 0, 0), "hand_r": ZERO})
    put(tr, 3.5, left({"arm_r": (-10, 0, 80), "fore_r": (-10, 0, 0), "hand_r": ZERO}))
    put(tr, 3.9, balance_r)
    put(tr, 3.9, balance_l)
    tr.keys("leg_r", [(0, *STAND["leg_r"]), (2.5, *STAND["leg_r"]), (2.85, -34, 0, 3), (3.9, -34, 0, 3), (4.05, -30, 0, 3), (4.15, -70, 0, 3), (4.45, -20, 0, 3), (4.9, *STAND["leg_r"]), (tr.seconds, *STAND["leg_r"])])
    tr.keys("shin_r", [(0, *STAND["shin_r"]), (2.5, *STAND["shin_r"]), (2.85, 20, 0, 0), (3.9, 20, 0, 0), (4.05, 30, 0, 0), (4.15, 0, 0, 0), (4.45, 20, 0, 0), (4.9, *STAND["shin_r"]), (tr.seconds, *STAND["shin_r"])])
    tr.keys("leg_l", [(0, *STAND["leg_l"]), (2.5, *STAND["leg_l"]), (2.85, 2, 0, -2), (4.4, 2, 0, -2), (4.9, *STAND["leg_l"]), (tr.seconds, *STAND["leg_l"])])
    tr.keys("shin_l", [(0, *STAND["shin_l"]), (2.5, *STAND["shin_l"]), (2.85, 4, 0, 0), (4.4, 4, 0, 0), (4.9, *STAND["shin_l"]), (tr.seconds, *STAND["shin_l"])])
    wobble = [(0, 0, 0, 0), (2.5, 0, 0, 0), (2.85, -6, 0, -4), (3.2, -4, 0, 6), (3.5, -6, 0, -6), (3.8, -4, 0, 4), (4.05, -2, 0, 0), (4.15, -8, 0, 0), (4.6, 2, 0, 0),
              (5.4, -4, 0, 0), (6.4, 0, 0, 0), (tr.seconds, 0, 0, 0)]
    tr.keys("body", wobble)
    tr.keys("root", [(0, 0, 0, 0), (2.85, 0, 0, 0), (3.2, 0, 0, -3), (3.5, 0, 0, 4), (3.8, 0, 0, -2), (4.1, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    for t, dy in ((0, 0), (2.5, 0), (2.85, 0.5), (4.4, 0.5), (4.9, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, dy, 0)
    tr.keys("head", [(0, *HEAD), (0.5, 6, 10, 2), (1.3, 22, 14, 2), (2.4, 22, 14, 2), (2.6, 18, 10, 0), (2.9, 34, 0, 0), (3.9, 34, 0, 0), (4.2, 0, 0, 0), (4.5, -14, 0, 0),
                     (4.75, 0, 10, 0), (5.1, 2, 30, 0), (5.6, 2, -30, 0), (6.1, 4, 0, 6), (7.0, 18, 10, 2), (8.0, 4, -6, 4), (8.7, *HEAD), (tr.seconds, *HEAD)])
    toe = lambda t: ahead(where(tr, t, ("shin_r", (-1.75, 2.0, -3.0))), 0, 0.9, 0)
    start = where(tr, 2.5, BOOK_PAGE)
    land = toe(2.95)
    for i in range(6):                                 # falling, end over end
        t = 2.5 + i * 0.09
        k = (i / 5) ** 2
        fly_to(tr, t, tuple(start[j] + (land[j] - start[j]) * k for j in range(3)))
        tr.key("fly", t, i * 40.0, 10.0 * i, 0)
    for t in (2.95, 3.2, 3.5, 3.8, 4.05):              # on his boot
        fly_to(tr, t, toe(t))
        tr.key("fly", t, 90, 30, 0)
    catch = 4.65
    hand = where(tr, catch, GRIP_L)
    for i in range(1, 7):                              # up in the air, turning, and into his hand
        t = 4.05 + i * (catch - 4.05) / 6
        k = i / 6
        p0 = toe(4.05)
        fly_to(tr, t, tuple(p0[j] + (hand[j] - p0[j]) * k + (0, 9 * math.sin(k * math.pi), 0)[j] for j in range(3)))
        tr.key("fly", t, 90 + i * 60.0, 30, 0)
    put(tr, 4.3, left({"arm_r": (-70, 0, 30), "fore_r": (-60, 0, 0), "hand_r": ZERO}))
    caught = reach(tr, catch, GRIP_L, ahead(hand, 0, 0.3, 0), left({"arm_r": (-70, 0, 30), "fore_r": (-60, 0, 0)}))
    put(tr, catch, caught)
    proud = left({"arm_r": (-150, 0, 30), "fore_r": (-20, 0, 0), "hand_r": ZERO})
    put(tr, 5.0, proud)
    put(tr, 5.7, proud)
    tr.show("book", [(0, None), (0.76, "book_shut"), (1.25, "book"), (2.5, None), (catch, "book_shut"), (7.1, None)])
    tr.show("book_fly", [(0, None), (2.5, "book_fly"), (catch, None)])
    size_keys(tr, "pocket_book", [(0, 1), (0.75, 1), (0.77, 0), (7.09, 0), (7.11, 1), (tr.seconds, 1)])
    put(tr, 6.9, pocket)
    put(tr, 7.15, pocket)
    put(tr, 7.7, OUT_L)
    put(tr, 8.2, BACK_L)
    put(tr, tr.seconds, BACK_L)
    put(tr, 4.6, {"arm_r": (-30, 0, 30), "fore_r": (-60, 0, 0), "hand_r": ZERO})
    put(tr, 6.6, {"arm_r": (-30, 0, 30), "fore_r": (-60, 0, 0), "hand_r": ZERO})
    put(tr, 7.2, ear_pencil(tr, 7.2))
    put(tr, 7.5, ear_pencil(tr, 7.5))
    put(tr, 8.0, OUT_R)
    put(tr, 8.5, BACK_R)
    put(tr, tr.seconds, BACK_R)
    tr.show("eyes", blinks([0.4]) + [(2.5, "eyes_wide"), (3.1, "eyes_half"), (4.1, "eyes_wide"), (4.8, "eyes_happy"), (5.0, "eyes_left"), (5.5, "eyes_right"), (6.0, "eyes_happy"),
                                     (6.8, None)] + blinks([8.0]))
    tr.show("mouth", [(0, None), (1.5, "mouth_open"), (1.62, None), (2.5, "mouth_wide"), (3.0, "mouth_pout"), (4.1, "mouth_o"), (4.75, "mouth_grin"), (6.8, "mouth_smile"),
                      (7.6, None)])
    return tr


# small moments come every 8 to 20 seconds, so the plain ones weigh most; the big numbers every few minutes, and
# the longest and the coarsest of them (the chase, the taste) least, so they stay a surprise
ACTS = {
    "lens_peek": (lens_peek, "small", 3),
    "jar_whistle": (jar_whistle, "small", 3),
    "scribble": (scribble, "small", 3),
    "sniff_vial": (sniff_vial, "small", 2),
    "ponder": (ponder, "small", 3),
    "cold_hands": (cold_hands, "small", 3),
    "polish_lens": (polish_lens, "small", 2),
    "flake_peer": (flake_peer, "small", 3),
    "wind_test": (wind_test, "small", 2),
    "scarf_toss": (scarf_toss, "small", 2),
    "hum": (hum, "small", 3),
    "lens_lost": (lens_lost, "small", 2),
    "back_crack": (back_crack, "small", 1),
    "tuft_smooth": (tuft_smooth, "small", 2),
    "sniffle": (sniffle, "small", 2),
    "snow_nose": (snow_nose, "small", 2),
    "measure": (measure, "small", 1),
    "pocket_check": (pocket_check, "small", 2),
    "air_math": (air_math, "small", 2),
    "listen": (listen, "small", 2),
    "peer_ground": (peer_ground, "small", 2),
    "boom": (boom, "big", 2),
    "net_miss": (net_miss, "big", 3),
    "critter_chase": (critter_chase, "big", 1),
    "page_chase": (page_chase, "big", 2),
    "pounce": (pounce, "big", 2),
    "spark": (spark, "big", 2),
    "eureka": (eureka, "big", 3),
    "jar_dance": (jar_dance, "big", 2),
    "taste": (taste, "big", 1),
    "book_kick": (book_kick, "big", 2),
}
