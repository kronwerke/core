"""What the mechanic's movements are built from: how he stands, where his hands and props are, and
the small tools every movement uses.

Angles are absolute, as in the sorceress's movements: a key gives a bone's whole turn, not a
change from how he stands. The spanner is the one bone with a turn of its own at rest (how it
sits in his fist); its keys turn it from there. Places are model units with him standing at
the origin (x to his left, y up, z to his back), as anim.tip gives them.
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
CAP_TOP = (0, 34.6, 0)
POCKET = (1.0, 12.6, -5.4)                       # in the apron's wide pocket, where his fist goes to take something out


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


def puff(tr, bone, t0, t1, path, sizes=(0.3, 1.2, 1.5, 0.2)):
    """A puff of steam or breath: seen from t0 to t1, drifting along `path` (shifts from its joint, in its parent's
    frame, spread evenly over the time), swelling through `sizes` and thinning out to nothing at the end."""
    n = len(path)
    for i, d in enumerate(path):
        tr.move(bone, t0 + (t1 - t0) * i / (n - 1), *d)
        tr.key(bone, t0 + (t1 - t0) * i / (n - 1), 25 * i / (n - 1), 70 * i / (n - 1), 35 * i / (n - 1))       # it tumbles as it goes
    m = len(sizes)
    for i, s in enumerate(sizes):
        tr.size(bone, t0 + (t1 - t0) * (i / (m - 1)) ** 0.8, s)
    show(tr, bone, (t0, t1))


def steam_path(rise, drift=(0, 0, 0), wobble=0.6, n=5):
    """Up from the pipe's mouth, leaning with the wind."""
    return [(drift[0] * k + wobble * math.sin(k * 5) * (k > 0), rise * k ** 0.7, drift[2] * k) for k in (i / (n - 1) for i in range(n))]


def body_at(tr, t, pos):
    """A place in the world as a shift of a puff on his body, so it starts there whatever he does."""
    p = tr.at(t)
    r, o = anim.place(figure, p)["body"]
    return r.T @ (np.asarray(pos, dtype=float) - o) - (np.asarray(figure.PIVOT["steam1"]) - np.asarray(figure.PIVOT["body"]))


def crouch(depth):
    """Knees bent so that his hips sink by `depth` with his feet where they are: angles of the legs and his root's drop."""
    thigh = figure.PIVOT["leg_r"][1] - figure.PIVOT["shin_r"][1]
    shin = figure.PIVOT["shin_r"][1]
    a = math.degrees(math.acos(max(-1.0, min(1.0, (thigh + shin - depth) / (thigh + shin)))))
    return {"leg_r": (-a, 0, 4), "shin_r": (2 * a, 0, 0), "leg_l": (-a, 0, -4), "shin_l": (2 * a, 0, 0)}, (0, -depth, 0)


def turned(a, b):
    """The smallest turn that takes direction a to direction b, as a matrix."""
    a = np.asarray(a, dtype=float) / np.linalg.norm(a)
    b = np.asarray(b, dtype=float) / np.linalg.norm(b)
    v, c = np.cross(a, b), float(a @ b)
    if np.linalg.norm(v) < 1e-9:
        if c > 0:
            return np.eye(3)
        side = np.cross(a, (1.0, 0, 0) if abs(a[0]) < 0.9 else (0, 1.0, 0))        # half a turn about any axis across a
        side /= np.linalg.norm(side)
        return 2 * np.outer(side, side) - np.eye(3)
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


def nearest(angles, near, rest=(0, 0, 0)):
    """The same turn as `angles` (keys of a bone that stands turned by `rest`) written the way nearest to `near`: as it
    is or as its twin, the whole turn (x + 180, y + 180, 180 - z), each angle as many whole turns away as brings it
    closest. The game blends angles, so a turn written far from the one before it would swing the long way round."""
    best = None
    whole = [a + r for a, r in zip(angles, rest)]
    for w in (whole, (whole[0] + 180, whole[1] + 180, 180 - whole[2])):
        a = [v - r for v, r in zip(w, rest)]
        a = tuple(round(v - 360 * round((v - n) / 360), 1) for v, n in zip(a, near))
        d = sum((v - n) ** 2 for v, n in zip(a, near))
        if best is None or d < best[0]:
            best = (d, a)
    return best[1]


def show_spanner(p, toward, facing, near=(0, 0, 0)):
    """The spanner's turn in the fist that points its jaws `toward` a direction with its flat side to `facing`, so that
    whoever looks from there sees the open jaws and not the steel's edge; written nearest to `near` (as he stands: none)."""
    q = dict(p)
    q["rot"] = dict(p["rot"])
    q["rot"]["spanner"] = [0, 0, 0]
    fr = anim.place(figure, q)["fore_r"][0]
    y = np.asarray(toward, dtype=float) / np.linalg.norm(toward)
    z = np.asarray(facing, dtype=float) - (np.asarray(facing, dtype=float) @ y) * y
    z /= np.linalg.norm(z)
    want = np.stack([np.cross(y, z), y, z], axis=1)
    return nearest(tuple(v - r for v, r in zip(euler(fr.T @ want), SPANNER_REST)), near, SPANNER_REST)


def wield(fist, toward, start, roll=0.0, facing=None, near=(0, 0, 0), **rots):
    """The right arm and the spanner's turn in the fist for the fist at a place and the jaws pointing `toward` (and,
    if `facing` is given, its flat side turned that way, written nearest to `near`)."""
    arm = right_to(fist, start, **rots)
    p = pose(**rots)
    for b, v in arm.items():
        p["rot"][b] = list(v)
    return {**arm, "spanner": point_spanner(p, toward, roll) if facing is None else show_spanner(p, toward, facing, near)}


# ------------------------------------------------------------------------------------------
# for the gestures of a conversation, which must start and end as he stands: the game eases into
# a movement and out of it over its first and last STILL seconds, and a gesture can follow any other

STILL = 0.3
REST_RS = {**REST_R, "spanner": (0, 0, 0)}


def framed(tr, rest, rows):
    """Keys for bones that stand as `rest` says ({bone: angles}) through the first and the last STILL seconds and move
    as `rows` ((t, {bone: angles}), all of them between) says in the middle."""
    keys(tr, [(0, rest), (STILL, rest)] + rows + [(tr.seconds - STILL, rest), (tr.seconds, rest)])


def shifts(tr, bone, rows):
    """A bone's shifts, rows of (t, (dx, dy, dz)), none through the first and the last STILL seconds."""
    for t, d in [(0, (0, 0, 0)), (STILL, (0, 0, 0))] + list(rows) + [(tr.seconds - STILL, (0, 0, 0)), (tr.seconds, (0, 0, 0))]:
        tr.move(bone, t, *d)


def aim(p, bone, along, toward, roll=0.0):
    """A turn of a bone with no rest turn of its own (keys of it) that points its own direction `along` `toward` a
    direction in the world, the shortest way from how it sits in pose p, and `roll` degrees more about that direction."""
    q = dict(p)
    q["rot"] = dict(p["rot"])
    q["rot"][bone] = [0, 0, 0]
    world = anim.place(figure, q)
    parent = dict((b[0], b[1]) for b in figure.BONES)[bone]
    now = world[bone][0]
    want = turned(now @ np.asarray(along, dtype=float), toward) @ now
    if roll:
        a = np.asarray(toward, dtype=float) / np.linalg.norm(toward)
        k = np.array([[0, -a[2], a[1]], [a[2], 0, -a[0]], [-a[1], a[0], 0]])
        r = math.radians(roll)
        want = (np.eye(3) + math.sin(r) * k + (1 - math.cos(r)) * k @ k) @ want
    return tuple(round(v, 1) for v in euler(world[parent][0].T @ want))


def hold_up(p, along, toward, normal, facing, near=(0, 0, 0)):
    """A turn of his left hand (keys of "hand_l") that points its own direction `along` `toward` a direction in the
    world and turns its own `normal` as near to `facing` as that allows: a slip or a watch held so it is seen."""
    q = dict(p)
    q["rot"] = dict(p["rot"])
    q["rot"]["hand_l"] = [0, 0, 0]
    parent = anim.place(figure, q)["fore_l"][0]

    def frame(a, n):
        a = np.asarray(a, dtype=float) / np.linalg.norm(a)
        n = np.asarray(n, dtype=float) - (np.asarray(n, dtype=float) @ a) * a
        n /= np.linalg.norm(n)
        return np.stack([a, n, np.cross(a, n)], axis=1)
    want = frame(toward, facing) @ frame(along, normal).T
    return nearest(euler(parent.T @ want), near)


def shortest(tr, bones=("spanner", "hand_l"), step=0.05):
    """Rewrites the keys of bones that are turned far in his fist (the spanner, what his left hand holds) so that between
    two keys each turns the shortest way round, easing out of one key and into the next. The game blends angle by angle,
    and two turns written far apart in angles would pass through poses nobody meant: the spanner flat, or flipped over.
    Returns the movement."""
    rests = {b[0]: np.asarray(b[3] or (0, 0, 0), dtype=float) for b in figure.BONES}
    for bone in bones:
        old = sorted(tr.rots.get(bone, []), key=lambda k: k[0])
        if len(old) < 2:
            continue
        rest = rests[bone]
        new_ = [(old[0][0], tuple(old[0][1]))]
        for (t0, _), (t1, a1) in zip(old, old[1:]):
            a0 = new_[-1][1]
            r0, r1 = anim.rot(*(rest + a0)), anim.rot(*(rest + np.asarray(a1)))
            turn = r0.T @ r1
            angle = math.acos(max(-1.0, min(1.0, (np.trace(turn) - 1) / 2)))
            if angle < 1e-4:
                new_.append((t1, nearest(tuple(a1), a0, rest)))
                continue
            axis = np.array([turn[2][1] - turn[1][2], turn[0][2] - turn[2][0], turn[1][0] - turn[0][1]])
            if np.linalg.norm(axis) < 1e-6:                     # half a turn: the axis is the one the turn leaves where it is
                w, v = np.linalg.eigh((turn + turn.T) / 2)
                axis = v[:, int(np.argmax(w))]
            axis /= np.linalg.norm(axis)
            k = np.array([[0, -axis[2], axis[1]], [axis[2], 0, -axis[0]], [-axis[1], axis[0], 0]])
            n = max(1, int(round((t1 - t0) / step)))
            for i in range(1, n + 1):
                s = i / n
                u = s * s * (3 - 2 * s)
                r = r0 @ (np.eye(3) + math.sin(angle * u) * k + (1 - math.cos(angle * u)) * k @ k)
                new_.append((t0 + (t1 - t0) * s, nearest(tuple(np.asarray(euler(r)) - rest), new_[-1][1], rest)))
        tr.rots[bone] = [(t, tuple(float(v) for v in a)) for t, a in new_]
    return tr
