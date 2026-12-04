"""What the idles after the first ten share: her poses at rest, the eyes and mouth, props shown
and placed in the world.

A prop on a bone of its own is placed by shifting the bone; a shift is measured in the frame of
the bone it hangs on, which moves with her. `pin` works the shifts out from places in the world,
twenty times a second, so a thing flies its path in the world whatever she does meanwhile; the
game samples the animation at the same moments, so it flies the same path there.
"""
import math

import numpy as np

import anim
from .figure import FIGURE as figure
from .greeting import HOLD, REST_L
from .idles import HAND_L, MOUTH, arm_to, blinks, left

__all__ = ["HAND_L", "MOUTH", "arm_to", "blinks", "left", "HOLD", "REST", "HEAD", "STEP",
           "right", "head", "body", "appear", "pin", "where", "grid", "staff_keys"]

REST = {"arm_l": REST_L["arm_l"], "fore_l": REST_L["fore_l"]}
HEAD = (-2, 0, 2)                              # how she holds her head at rest
STEP = 1 / 20                                  # the game's samples


def right(tr, t, p):
    """The staff arm: p is (upper arm x, z, forearm x), relative to how she holds it."""
    (ux, _, uz), (lx, _, lz) = HOLD["arm_r"], HOLD["fore_r"]
    tr.key("arm_r", t, ux + p[0], 0, uz + p[1])
    tr.key("fore_r", t, lx + p[2], 0, lz)


def head(tr, rows):
    tr.keys("head", rows)


def body(tr, rows):
    tr.keys("body", rows)


def appear(tr, names, times):
    """Several boxes of a prop, each in a group of its own, shown and hidden together: times [(second, bool)]."""
    for n in names:
        tr.show(n, [(0, None)] + [(t, n if on else None) for t, on in times])


def grid(t0, t1, step=STEP):
    n = int(round((t1 - t0) / step))
    return [round(t0 + i * step, 4) for i in range(n + 1)]


def where(tr, t, bone, point=None):
    """Where a bone's joint (or a point given as the model has it at rest) is in the world at a moment."""
    pose = settled(tr).at(t)
    if point is None:
        return anim.place(figure, pose)[bone][1]
    return anim.tip(figure, pose, bone, point)


def settled(tr):
    """The movement as the game will play it: every bone it leaves alone standing at rest, as villagers.act gives them later."""
    from .greeting import rest
    out = anim.Tracks(tr.seconds)
    out.rots, out.moves, out.sizes, out.waves = dict(tr.rots), tr.moves, tr.sizes, tr.waves
    for b, keys in rest().rots.items():
        out.rots.setdefault(b, keys)
    return out


def pin(tr, bone, path, t0, t1, step=STEP):
    """Shifts `bone` so its joint follows `path(t)` (a place in the world, model units) from t0 to t1.

    Its parent's place is taken from the movement as it stands, so key everything the parent
    hangs on first.
    """
    whole = settled(tr)
    parent = dict((b[0], b[1]) for b in figure.BONES)[bone]
    pivot = np.array(figure.PIVOT[bone], dtype=float) - np.array(figure.PIVOT[parent], dtype=float)
    for t in grid(t0, t1, step):
        pr, po = anim.place(figure, whole.at(t))[parent]
        shift = np.linalg.solve(pr, np.array(path(t), dtype=float) - po) - pivot
        tr.move(bone, t, *(round(float(v), 4) for v in shift))


def along(points):
    """A path through [(t, (x, y, z))], eased as keys are."""
    def at(t):
        return tuple(anim.curve([(p[0], p[1][i]) for p in points], t) for i in range(3))
    return at


def arc(t0, t1, a, b, rise):
    """A throw from a to b between t0 and t1, rising `rise` above the straight line at its middle."""
    def at(t):
        u = min(1.0, max(0.0, (t - t0) / (t1 - t0)))
        return tuple(a[i] + (b[i] - a[i]) * u + (4 * rise * u * (1 - u) if i == 1 else 0) for i in range(3))
    return at


def staff_keys(tr, rows):
    """The staff arm by rows of (t, upper arm x, z, forearm x) relative to the hold."""
    for t, ux, uz, lx in rows:
        right(tr, t, (ux, uz, lx))


def wobble(t, amount, speed=1.0):
    """A small irregular sway for hands that hover: two slow sines."""
    return amount * (math.sin(t * 2.3 * speed) * 0.6 + math.sin(t * 3.7 * speed + 1.3) * 0.4)


def hand(target, start, point=HAND_L, body=(0, 0, 0), free=None, squash=1.0):
    """Like idles.arm_to, with the axes that may turn chosen: a reach across her body is found only
    from a start near it and with the upper arm kept from swinging over her head."""
    pose = {"time": 0.0, "rot": {b: list(v) for b, v in start.items()}, "move": {}, "size": {"fore_l": (1, squash, 1)}, "shown": set(), "value": {}}
    pose["rot"]["body"] = list(body)
    return anim.reach(figure, pose, "fore_l", point, target, free or {"arm_l": "xy", "fore_l": "x"}, start)


def home(tr, t, bone):
    """Where a bone's joint is at a moment when it is not shifted: a prop's place at rest, the crystal in its fork."""
    parent = dict((b[0], b[1]) for b in figure.BONES)[bone]
    pr, po = anim.place(figure, settled(tr).at(t))[parent]
    return po + pr @ (np.array(figure.PIVOT[bone], dtype=float) - np.array(figure.PIVOT[parent], dtype=float))


def blend(a, b, t0, t1):
    """A path that goes over from path a to path b between t0 and t1, eased."""
    def at(t):
        u = min(1.0, max(0.0, (t - t0) / (t1 - t0)))
        u = u * u * (3 - 2 * u)
        pa, pb = a(t), b(t)
        return tuple(pa[i] + (pb[i] - pa[i]) * u for i in range(3))
    return at


GRIP = (-5.5, 13.2, 0)                         # where the staff sits in her right fist, as the model stands at rest


def grip(target, start=None, body=(0, 0, 0)):
    """Angles of the staff arm that bring her fist (and with it the staff) to a place in the world."""
    start = start or {"arm_r": HOLD["arm_r"], "fore_r": HOLD["fore_r"]}
    pose = {"time": 0.0, "rot": {b: list(v) for b, v in start.items()}, "move": {}, "size": {}, "shown": set(), "value": {}}
    pose["rot"]["body"] = list(body)
    return anim.reach(figure, pose, "fore_r", GRIP, target, {"arm_r": "xz", "fore_r": "x"}, start)


def held(tr, t, p):
    """The staff arm by absolute angles, as grip gives them."""
    tr.key("arm_r", t, *p["arm_r"])
    tr.key("fore_r", t, *p["fore_r"])


FIST_R = None


def fist_r():
    """Where her right fist is at rest, in the world."""
    from .greeting import rest
    return anim.tip(figure, rest().at(0), "fore_r", GRIP)
