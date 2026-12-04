"""What the mechanic's movements are built from: how he stands, where his hands and props are, and
the small tools every movement uses.

Angles are absolute, as in the sorceress's movements: a key gives a bone's whole turn, not a
change from how he stands. Places are model units with him standing at the origin (x to his
left, y up, z to his back), as anim.tip gives them.
"""
import math

import numpy as np

import anim
from anim import Tracks
from .figure import FIGURE as figure, PROPS

# how he stands: feet apart, the belly forward, the spanner up in his right fist, the left fist on his hip
STAND = {
    "body": (-3, 0, 0),
    "head": (-1, -8, 3),
    "arm_r": (-18, 0, 10), "fore_r": (-78, 0, 0),
    "arm_l": (12, 0, -38), "fore_l": (-12, 0, 100),
    "leg_r": (0, 0, 4), "leg_l": (0, 0, -4),
}
BODY, HEAD = STAND["body"], STAND["head"]
REST_R = {"arm_r": STAND["arm_r"], "fore_r": STAND["fore_r"]}
REST_L = {"arm_l": STAND["arm_l"], "fore_l": STAND["fore_l"]}
ARM_R = {"arm_r": "xyz", "fore_r": "x"}
ARM_L = {"arm_l": "xyz", "fore_l": "x"}

# points of him as the model lies at rest, for anim.tip and the arms' reach
FIST_R = figure.PIVOT["spanner"]                 # the middle of the right fist, round the spanner's grip
FIST_L = figure.PIVOT["hand_l"]
JAWS = (FIST_R[0], FIST_R[1] + 14.5, FIST_R[2])  # the spanner's open end
MOUTH = (0, 25.3, -4.4)
NOSE = (0, 27.2, -5.0)
EYE_R, EYE_L = (-2.0, 28.6, -4.3), (2.0, 28.6, -4.3)
BROW = (0, 30.4, -4.3)
GOGGLES = (0, 32.3, -6.0)                        # before the lenses, as they sit pushed up
CAP_TOP = (0, 34.6, 0)
PIPE = (6.25, 37.25, 4.25)                        # the pipe's mouth
GAUGE = (-3.5, 21.75, 4.25)                      # the dial on the boiler's right side
GRATE = (0, 16.5, 6.4)                           # before the fire door
POCKET = (0, 12.0, -4.5)                         # the mouth of the apron's wide pocket
HIP_L = (5.6, 16.6, 0)


def rest():
    """How he stands when nothing happens."""
    tr = Tracks(1.0)
    for bone, (x, y, z) in STAND.items():
        tr.key(bone, 0, x, y, z)
    return tr


def new(seconds):
    return Tracks(seconds)


def pose(**rots):
    """A pose to measure in: how he stands, with the bones given turned as given."""
    p = {"time": 0.0, "rot": {b: list(v) for b, v in STAND.items()}, "move": {}, "size": {}, "shown": set(), "value": {}}
    for b, v in rots.items():
        p["rot"][b] = list(v)
    return p


def reach(bone, point, target, free, start, **rots):
    """Angles for the bones in `free` that bring `point` of `bone` to `target`, beginning from `start`, with the rest of him posed as `rots` says."""
    p = pose(**rots)
    for b, v in start.items():
        p["rot"][b] = list(v)
    return anim.reach(figure, p, bone, point, target, free, start)


def right_to(target, start, point=FIST_R, bone="fore_r", **rots):
    """The right arm's angles that bring a point of the fist (or of the spanner, with bone="spanner") to a place."""
    return {b: tuple(float(x) for x in v) for b, v in reach(bone, point, target, ARM_R, start, **rots).items()}


def left_to(target, start, point=FIST_L, bone="fore_l", **rots):
    return {b: tuple(float(x) for x in v) for b, v in reach(bone, point, target, ARM_L, start, **rots).items()}


def at(p, bone, point):
    """Where a point of a bone is in a pose."""
    return anim.tip(figure, p, bone, point)


def key(tr, t, p):
    """Keys for several bones at once: {bone: (x, y, z)}."""
    for bone, v in p.items():
        tr.key(bone, t, *v)


def keys(tr, rows):
    """Rows of (t, {bone: (x, y, z)})."""
    for t, p in rows:
        key(tr, t, p)


def add(a, b, k=1.0):
    return tuple(x + k * y for x, y in zip(a, b))


def mix(a, b, k):
    """A pose between two: {bone: angles}, k from 0 (a) to 1 (b)."""
    return {n: tuple(x + (y - x) * k for x, y in zip(a[n], b[n])) for n in a}


def blinks(times):
    out = []
    for t in times:
        out += [(t, "eyes_shut"), (t + 0.12, None)]
    return out


def show(tr, name, *spans):
    """A prop (one box, or the boxes PROPS names) to be seen over the spans (from, to) given."""
    for part in PROPS.get(name, (name,)):
        times = [(0, None)]
        for a, b in spans:
            times += [(a, part), (b, None)]
        tr.show(figure.GROUP[part], times)


def euler(m):
    """The angles (x, y, z) that anim.rot turns into the matrix m."""
    c = math.degrees(math.asin(max(-1.0, min(1.0, -m[1][0]))))
    a = math.degrees(math.atan2(m[1][2], m[1][1]))
    b = math.degrees(math.atan2(m[2][0], m[0][0]))
    return a, b, c


def place_at(tr, t, bone, pos, turn=None, p=None):
    """Keys a bone's shift (and turn, a matrix in the world) so that its joint is at `pos` at t, wherever its parent is then.

    Everything the parent hangs on has to be keyed before."""
    p = p or tr.at(t)
    world = anim.place(figure, p)
    parent = dict((b[0], b[1]) for b in figure.BONES)[bone]
    pr, po = world[parent]
    shift = pr.T @ (np.asarray(pos, dtype=float) - po) - (np.asarray(figure.PIVOT[bone], dtype=float) - np.asarray(figure.PIVOT[parent], dtype=float))
    tr.move(bone, t, *[round(float(v), 3) for v in shift])
    if turn is not None:
        angles = list(euler(pr.T @ turn))
        before = [k for k in tr.rots.get(bone, []) if k[0] < t]
        if before:                                    # the same turn, written the way nearest the last one: the game blends angles
            last = max(before, key=lambda k: k[0])[1]
            angles = [a + 360 * round((p_ - a) / 360) for a, p_ in zip(angles, last)]
        tr.key(bone, t, *[round(v, 2) for v in angles])


def follow(tr, bone, src, point, t0, t1, offset=(0, 0, 0), step=0.05, turn=None):
    """Keys a free bone, every `step` from t0 to t1, so that it sits at a point of another bone, `offset` away in the world.
    `turn` (t -> matrix in the world) turns it as it goes."""
    n = max(1, int(round((t1 - t0) / step)))
    for i in range(n + 1):
        t = t0 + (t1 - t0) * i / n
        p = tr.at(t)
        place_at(tr, t, bone, at(p, src, point) + np.asarray(offset, dtype=float), turn(t) if turn else None, p)


def hold(tr, bone, t, pos, turn=None):
    place_at(tr, t, bone, pos, turn)


def puff(tr, bone, t0, t1, path, sizes=(0.3, 1.2, 1.5, 0.2), group=None):
    """A puff of steam or breath: seen from t0 to t1, drifting along `path` (shifts from its joint, in its parent's
    frame, spread evenly over the time), swelling through `sizes` and thinning out to nothing at the end."""
    n = len(path)
    for i, d in enumerate(path):
        tr.move(bone, t0 + (t1 - t0) * i / (n - 1), *d)
        tr.key(bone, t0 + (t1 - t0) * i / (n - 1), 25 * i / (n - 1), 70 * i / (n - 1), 35 * i / (n - 1))       # it tumbles as it goes
    m = len(sizes)
    for i, s in enumerate(sizes):
        tr.size(bone, t0 + (t1 - t0) * (i / (m - 1)) ** 0.8, s)
    show(tr, group or bone, (t0, t1))


def steam_path(rise, drift=(0, 0, 0), wobble=0.6, n=5):
    """Up from the pipe's mouth, leaning with the wind."""
    return [(drift[0] * k + wobble * math.sin(k * 5) * (k > 0), rise * k ** 0.7, drift[2] * k) for k in (i / (n - 1) for i in range(n))]


def body_at(tr, t, pos):
    """A place in the world as a shift of a puff on his body, so it starts there whatever he does."""
    p = tr.at(t)
    r, o = anim.place(figure, p)["body"]
    return r.T @ (np.asarray(pos, dtype=float) - o) - (np.asarray(figure.PIVOT["steam1"]) - np.asarray(figure.PIVOT["body"]))


def crouch(depth, lean=0.0):
    """Knees bent so that his hips sink by `depth` with his feet where they are: angles of the legs and his root's drop."""
    thigh = figure.PIVOT["leg_r"][1] - figure.PIVOT["shin_r"][1]
    shin = figure.PIVOT["shin_r"][1]
    a = math.degrees(math.acos(max(-1.0, min(1.0, (thigh + shin - depth) / (thigh + shin)))))
    return {"leg_r": (-a, 0, 4), "shin_r": (2 * a, 0, 0), "leg_l": (-a, 0, -4), "shin_l": (2 * a, 0, 0)}, (0, -depth, 0)


def settle(tr, bones, t0, t1, at_rest):
    """Ends a movement: from t0 the bones go back to how he stands, reached at t1 and held to the end."""
    for b in bones:
        v = at_rest.get(b, STAND.get(b, (0, 0, 0)))
        tr.key(b, t1, *v)
        tr.key(b, tr.seconds, *v)


def aim(goals, free, start, keep=0.002, **rots):
    """Like anim.reach, for several points at once: goals are (bone, point, target) or (bone, point, target, weight).
    Two points of one bone (a fist and the spanner's jaws) fix where it is and which way it points."""
    from scipy.optimize import minimize
    p = pose(**rots)
    for b, v in start.items():
        p["rot"][b] = list(v)
    names = [(b, "xyz".index(ax)) for b, axes in free.items() for ax in axes]
    base = {b: list(p["rot"].get(b, (0, 0, 0))) for b in free}
    x0 = np.array([base[b][i] for b, i in names], dtype=float)

    def posed(x):
        q = dict(p)
        q["rot"] = dict(p["rot"])
        for b in free:
            q["rot"][b] = list(base[b])
        for (b, i), v in zip(names, x):
            q["rot"][b][i] = v
        return q

    def cost(x):
        q = posed(x)
        world = anim.place(figure, q)
        c = 0.0
        for g in goals:
            bone, point, target = g[:3]
            r, o = world[bone]
            d = o + r @ (np.asarray(point, dtype=float) - np.asarray(figure.PIVOT[bone], dtype=float)) - np.asarray(target, dtype=float)
            c += (g[3] if len(g) > 3 else 1.0) * float(d @ d)
        return c + keep * float((x - x0) @ (x - x0)) / len(x)

    # an elbow bends one way; the spanner turns in the fist as far as a wrist does
    bounds = [(-160, 0) if b.startswith("fore") and i == 0 else (-60, 60) if b == "spanner" else (-200, 200) for b, i in names]
    x0 = np.clip(x0, [lo for lo, _ in bounds], [hi for _, hi in bounds])
    best = minimize(cost, x0, method="Powell", bounds=bounds, options={"xtol": 0.01, "ftol": 1e-7})
    q = posed(best.x)
    return {b: tuple(round(float(v), 1) for v in q["rot"][b]) for b in free}



def turned(a, b):
    """The smallest turn that takes direction a to direction b, as a matrix."""
    a = np.asarray(a, dtype=float) / np.linalg.norm(a)
    b = np.asarray(b, dtype=float) / np.linalg.norm(b)
    v, c = np.cross(a, b), float(a @ b)
    if np.linalg.norm(v) < 1e-9:
        return np.eye(3) if c > 0 else -np.eye(3)
    k = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
    return np.eye(3) + k + k @ k / (1 + c)


SPANNER_REST = dict((b[0], b[3]) for b in figure.BONES)["spanner"]


def point_spanner(p, toward, roll=0.0):
    """The spanner's turn in the fist (keys of its bone) that points its jaws `toward` a direction in the world, the
    fist where it is in pose p; turned the shortest way from how it sits, and `roll` degrees more about its length."""
    q = dict(p)
    q["rot"] = dict(p["rot"])
    q["rot"]["spanner"] = [0, 0, 0]
    world = anim.place(figure, q)
    fr = world["fore_r"][0]
    now = world["spanner"][0]
    want = turned(now[:, 1], toward) @ now
    if roll:
        want = want @ anim.rot(0, roll, 0)
    x, y, z = euler(fr.T @ want)
    return tuple(round((v - r + 180) % 360 - 180, 1) for v, r in zip((x, y, z), SPANNER_REST))


def wield(fist, toward, start, roll=0.0, **rots):
    """The right arm and the spanner's turn in the fist for the fist at a place and the jaws pointing `toward`."""
    arm = right_to(fist, start, **rots)
    p = pose(**rots)
    for b, v in arm.items():
        p["rot"][b] = list(v)
    return {**arm, "spanner": point_spanner(p, toward, roll)}
