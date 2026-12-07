"""The mechanic's gestures when someone comes and goes: he notices them, opens a conversation, sees them off.

Every function builds one gesture as anim.Tracks; __init__.py lists them in GESTURES by moment. A
gesture starts and ends as he stands and is still over its first and last STILL seconds (moves.py),
so the game can ease any of them in after any other; nothing he holds or puffs is seen then.
"""
import numpy as np

import anim

from .figure import FIGURE as figure
from .moves import (BODY, FIST_L, HEAD, JAWS, REST_L, REST_RS, STILL, add, aim, at, blinks, framed, left_to, mix, new, pose, puff, shifts, shortest,
                    show, steam_path, wield)

BRIM = (4.6, 33.4, -3.0)                         # the cap's brim over his left eye, where his fist takes hold of it
FLAT = (0, 0, 1)                                 # the spanner's flat side to whoever he talks to, the way round it sits in his fist


def at_work(body):
    """The spanner held across his chest, its jaws by his left shoulder, to be looked at (and in reach of his left hand):
    his face stays to be seen over it."""
    return wield((-3.5, 17.5, -5.5), (0.92, 0.36, -0.1), {"arm_r": (-30, 0, 20), "fore_r": (-70, 0, 0)}, body=body)


# ------------------------------------------------------------------------------------------
# approach: someone comes near


def look_up():
    """He has his nose to the spanner's jaws; someone comes, and his head comes up out of the work, brows high, then a smile."""
    tr = new(2.6)
    body = (4, 6, 0)
    work = at_work(body)
    aside = wield((-10.5, 19.0, -7.0), (-0.6, 1, -0.2), work, facing=FLAT)    # out of the way of his face as it comes up
    framed(tr, REST_RS, [(0.75, work), (1.0, work), (1.2, aside), (1.8, REST_RS)])
    framed(tr, {"body": BODY}, [(0.75, {"body": body}), (1.05, {"body": body}), (1.2, {"body": (-6, 0, 0)}), (1.6, {"body": (-2, 0, 0)}), (2.0, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.75, {"head": (11, 16, 0)}), (1.05, {"head": (11, 18, 2)}), (1.22, {"head": (-10, 0, 0)}), (1.35, {"head": (-8, 0, 2)}),
                                (1.6, {"head": (4, 0, 6)}), (1.95, {"head": (-2, -4, 4)})])
    tr.show("eyes", [(0, None), (0.6, "eyes_half"), (1.1, "eyes_wide"), (1.45, "eyes_happy"), (2.05, None)])
    tr.show("mouth", [(0, None), (0.6, "mouth_pout"), (1.1, "mouth_o"), (1.4, "mouth_smile"), (2.1, None)])
    return shortest(tr)


def nod():
    """Chin up, brows up, 'well?'; then one slow, deep, friendly nod."""
    tr = new(1.9)
    framed(tr, {"head": HEAD}, [(0.55, {"head": (-12, -2, 0)}), (0.7, {"head": (-12, -2, 0)}), (1.05, {"head": (16, -2, 2)}), (1.3, {"head": (12, -2, 3)}),
                                (1.55, {"head": (0, -6, 3)})])
    framed(tr, {"body": BODY}, [(0.55, {"body": (-6, 0, 0)}), (1.05, {"body": (2, 0, 0)}), (1.5, {"body": BODY})])
    tr.show("eyes", [(0, None), (0.45, "eyes_wide"), (0.8, None), (0.95, "eyes_happy"), (1.5, None)])
    tr.show("mouth", [(0, None), (0.9, "mouth_smile"), (1.55, None)])
    return shortest(tr)


def salute():
    """The spanner up to his cap like a salute, flicked out smartly, and a wink."""
    tr = new(2.3)
    up = wield((-6.0, 30.5, -5.0), (-0.15, 1, 0.15), {"arm_r": (-150, 0, 20), "fore_r": (-90, 0, 0)}, facing=FLAT, head=(-4, -4, -4))
    out = wield((-10.5, 29.5, -5.5), (-0.45, 1, -0.15), up, facing=FLAT, head=(-4, -4, -4))
    framed(tr, REST_RS, [(0.75, up), (0.95, up), (1.15, out), (1.5, out), (1.95, REST_RS)])
    framed(tr, {"head": HEAD}, [(0.75, {"head": (-4, -4, -4)}), (1.15, {"head": (-6, 0, 4)}), (1.5, {"head": (-4, 0, 6)}), (1.95, {"head": HEAD})])
    framed(tr, {"body": BODY}, [(0.75, {"body": (-6, 0, 0)}), (1.15, {"body": (-5, -6, 0)}), (1.5, {"body": (-5, -6, 0)}), (1.95, {"body": BODY})])
    tr.show("eyes2", [(0, None), (1.15, "eyes_wink"), (1.6, None)])
    tr.show("eyes", [(0, None), (0.7, "eyes_half"), (1.1, None), (1.6, "eyes_happy"), (1.9, None)])
    tr.show("mouth", [(0, None), (0.75, "mouth_smile"), (1.1, "mouth_grin"), (1.85, None)])
    return shortest(tr)


def wave():
    """His left fist off the hip and up beside his head, a short wave, back on the hip."""
    tr = new(2.4)
    a = left_to((11.5, 29.0, -3.5), {"arm_l": (-130, 0, 30), "fore_l": (-50, 0, 0)}, body=(-3, 6, 0))
    b = left_to((8.5, 30.0, -5.0), a, body=(-3, 6, 0))
    framed(tr, REST_L, [(0.7, a), (0.88, b), (1.06, a), (1.24, b), (1.42, a), (2.05, REST_L)])
    framed(tr, {"body": BODY}, [(0.7, {"body": (-3, 6, 0)}), (1.42, {"body": (-3, 6, 0)}), (2.0, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.6, {"head": (-6, 0, 4)}), (1.0, {"head": (-6, 0, -2)}), (1.4, {"head": (-6, 0, 4)}), (2.0, {"head": HEAD})])
    tr.show("eyes", [(0, None), (0.55, "eyes_happy"), (1.7, None)] + blinks([1.85]))
    tr.show("mouth", [(0, None), (0.5, "mouth_grin"), (1.6, "mouth_smile"), (2.0, None)])
    return shortest(tr)


def toot():
    """The boiler toots hello before he does: two quick puffs, his cap hops, he lifts his brows and grins."""
    tr = new(2.1)
    puff(tr, "steam1", 0.4, 1.3, steam_path(10, (1, 0, -1), wobble=0.3), sizes=(0.4, 1.4, 1.7, 0.2))
    puff(tr, "steam2", 0.62, 1.55, steam_path(12, (2, 0, -0.5), wobble=0.3), sizes=(0.4, 1.5, 1.8, 0.2))
    shifts(tr, "hat", [(0.4, (0, 0, 0)), (0.47, (0, 1.2, 0)), (0.58, (0, 0, 0)), (0.64, (0, 1.0, 0)), (0.75, (0, 0, 0))])
    for bone in ("arm_r", "arm_l"):
        shifts(tr, bone, [(0.4, (0, 0, 0)), (0.5, (0, 0.8, 0)), (0.62, (0, 0.2, 0)), (0.7, (0, 0.8, 0)), (0.95, (0, 0, 0))])
    framed(tr, {"head": HEAD}, [(0.45, {"head": (-8, -4, 0)}), (0.75, {"head": (-10, -4, 0)}), (1.1, {"head": (-2, 0, 8)}), (1.5, {"head": (-2, -2, 6)}),
                                (1.8, {"head": HEAD})])
    framed(tr, {"body": BODY}, [(0.45, {"body": (-6, 0, 0)}), (1.1, {"body": (-4, 0, 2)}), (1.75, {"body": BODY})])
    tr.show("eyes", [(0, None), (0.45, "eyes_wide"), (0.85, "eyes_happy"), (1.6, None)])
    tr.show("mouth", [(0, None), (0.45, "mouth_o"), (0.85, "mouth_grin"), (1.65, None)])
    return shortest(tr)


def wipe():
    """He wipes the work off his left hand on the bib of his apron, twice, looks up and nods: ready."""
    tr = new(2.7)
    lean = (6, 4, 0)
    hi = left_to(at(pose(body=lean), "body", (5.0, 20.5, -5.6)), {"arm_l": (-40, 0, 20), "fore_l": (-100, 0, 0)}, body=lean)
    lo = left_to(at(pose(body=lean), "body", (0.0, 19.0, -5.8)), hi, body=lean)
    framed(tr, REST_L, [(0.6, hi), (0.8, lo), (0.98, hi), (1.16, lo), (1.5, REST_L)])
    framed(tr, {"body": BODY}, [(0.6, {"body": lean}), (1.16, {"body": lean}), (1.5, {"body": (-4, 0, 0)}), (1.95, {"body": (1, 0, 0)}), (2.3, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.6, {"head": (10, 8, 0)}), (1.16, {"head": (10, 4, 0)}), (1.45, {"head": (-8, 0, 2)}), (1.8, {"head": (12, -2, 3)}),
                                (2.2, {"head": (0, -4, 3)})])
    tr.show("eyes", [(0, None), (0.55, "eyes_half"), (1.3, None), (1.45, "eyes_wide"), (1.65, "eyes_happy"), (2.2, None)])
    tr.show("mouth", [(0, None), (0.55, "mouth_pout"), (1.3, None), (1.6, "mouth_smile"), (2.3, None)])
    return shortest(tr)


# ------------------------------------------------------------------------------------------
# greet: a conversation opens


def open_arms():
    """'Well, look who it is!': both arms flung wide, the spanner up, chest out, and the boiler cheers."""
    tr = new(3.0)
    body = (-8, 0, 0)
    wide_r = wield((-15.0, 26.0, -3.5), (-0.35, 1, -0.1), {"arm_r": (-80, 0, 60), "fore_r": (-40, 0, 0)}, facing=FLAT, body=body)
    wide_l = left_to((15.0, 26.0, -3.5), {"arm_l": (-80, 0, -60), "fore_l": (-40, 0, 0)}, body=body)
    bob_l = left_to((14.5, 24.5, -4.0), wide_l, body=body)
    framed(tr, REST_RS, [(0.8, wide_r), (1.0, mix(wide_r, REST_RS, 0.08)), (1.2, wide_r), (1.95, wide_r), (2.6, REST_RS)])
    framed(tr, REST_L, [(0.8, wide_l), (1.0, bob_l), (1.2, wide_l), (1.95, wide_l), (2.6, REST_L)])
    framed(tr, {"body": BODY}, [(0.8, {"body": body}), (1.0, {"body": (-6, 0, 0)}), (1.95, {"body": (-7, 0, 2)}), (2.55, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.8, {"head": (-8, 0, 0)}), (1.4, {"head": (-6, 0, 6)}), (1.95, {"head": (-4, 0, 4)}), (2.55, {"head": HEAD})])
    puff(tr, "steam1", 0.85, 1.9, steam_path(12, (2, 0, 1)), sizes=(0.5, 1.6, 2.0, 0.2))
    puff(tr, "steam2", 1.0, 2.1, steam_path(10, (-1, 0, 2)), sizes=(0.4, 1.4, 1.8, 0.2))
    tr.show("eyes", [(0, None), (0.5, "eyes_wide"), (0.85, "eyes_happy"), (2.2, None)] + blinks([2.4]))
    tr.show("mouth", [(0, None), (0.5, "mouth_o"), (0.85, "mouth_grin"), (2.3, "mouth_smile"), (2.6, None)])
    return shortest(tr)


def hat_lift():
    """He takes his cap off by the brim, goggles and all, and holds it before him with a bow; then back on with it."""
    tr = new(3.0)
    dip, bow_ = (18, -4, 3), (16, 0, 0)          # his head comes down to his hand: the arm is short and the cap sits high
    body = (10, 0, 0)
    grab = left_to(at(pose(head=dip), "hat", BRIM), {"arm_l": (-150, 0, -20), "fore_l": (-60, 0, 0)}, head=dip)
    chest_ = left_to(at(pose(body=body), "body", (3.0, 17.5, -6.0)), {"arm_l": (-40, 0, 10), "fore_l": (-90, 0, 0)}, body=body)
    framed(tr, REST_L, [(0.7, grab), (0.85, grab), (1.4, chest_), (1.75, chest_), (2.25, grab), (2.35, grab), (2.7, REST_L)])
    framed(tr, {"head": HEAD}, [(0.7, {"head": dip}), (0.85, {"head": dip}), (1.4, {"head": bow_}), (1.75, {"head": bow_}), (2.25, {"head": dip}),
                                (2.35, {"head": dip}), (2.7, {"head": HEAD})])
    framed(tr, {"body": BODY}, [(0.85, {"body": BODY}), (1.4, {"body": body}), (1.75, {"body": body}), (2.25, {"body": BODY})])
    framed(tr, {"hat": (0, 0, 0)}, [(0.85, {"hat": (0, 0, 0)}), (1.4, {"hat": (25, 0, 0)}), (1.75, {"hat": (25, 0, 0)}), (2.25, {"hat": (0, 0, 0)})])
    carry(tr, 0.85, 2.25, BRIM)
    tr.show("eyes", [(0, None), (0.7, "eyes_happy"), (1.2, "eyes_shut"), (1.95, "eyes_happy"), (2.5, None)])
    tr.show("mouth", [(0, None), (0.7, "mouth_smile"), (2.55, None)])
    return shortest(tr)


def carry(tr, t0, t1, point):
    """The cap goes where his left fist takes it from t0 to t1: held by `point` of it, as the fist held it at t0."""
    rows, grip = [], None
    for k in range(int(round((t1 - t0) / 0.05)) + 1):
        t = round(t0 + 0.05 * k, 3)
        p = tr.at(t)
        p["move"] = {**p["move"], "hat": [0, 0, 0]}
        world = anim.place(figure, p)
        fist, held = at(p, "fore_l", FIST_L), at(p, "hat", point)
        if grip is None:
            grip = world["fore_l"][0].T @ (held - fist)
        rows.append((t, tuple(float(v) for v in world["head"][0].T @ (fist + world["fore_l"][0] @ grip - held))))
    shifts(tr, "hat", rows)


def chest():
    """Two thumps of his fist on his chest, proud as a boiler, the pipe puffs along; then the hand opens out to you."""
    tr = new(3.2)
    body = (-6, 0, 0)
    off = left_to(at(pose(body=body), "body", (2.0, 21.0, -6.6)), {"arm_l": (-40, 0, 20), "fore_l": (-110, 0, 0)}, body=body)
    thump = left_to(at(pose(body=body), "body", (2.0, 21.0, -5.2)), off, body=body)
    offer = left_to((12.5, 19.0, -6.5), {"arm_l": (-50, 0, -40), "fore_l": (-40, 0, 0)}, body=(2, -6, 0))
    framed(tr, REST_L, [(0.7, off), (0.85, thump), (1.02, off), (1.17, thump), (1.35, off), (1.85, offer), (2.4, offer), (2.9, REST_L)])
    framed(tr, {"body": BODY}, [(0.7, {"body": body}), (0.85, {"body": (-4, 0, 0)}), (1.02, {"body": body}), (1.17, {"body": (-4, 0, 0)}), (1.35, {"body": body}),
                                (1.85, {"body": (2, -6, 0)}), (2.4, {"body": (2, -6, 0)}), (2.85, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.7, {"head": (-12, 0, 0)}), (1.35, {"head": (-12, 0, 0)}), (1.85, {"head": (4, 4, 8)}), (2.4, {"head": (2, 4, 6)}),
                                (2.85, {"head": HEAD})])
    puff(tr, "steam1", 0.87, 1.6, steam_path(6, (1, 0, 1)), sizes=(0.3, 1.0, 1.2, 0.1))
    puff(tr, "steam2", 1.19, 2.0, steam_path(8, (2, 0, 1)), sizes=(0.3, 1.2, 1.5, 0.1))
    tr.show("eyes", [(0, None), (0.65, "eyes_half"), (1.45, None), (1.75, "eyes_happy"), (2.5, None)])
    tr.show("mouth", [(0, None), (0.65, "mouth_grin"), (1.45, None), (1.75, "mouth_smile"), (2.6, None)])
    return shortest(tr)


def knock():
    """He knocks on his boiler's pipe; it answers with a cheerful double puff; his thumb over his shoulder: she says hello too."""
    tr = new(3.4)
    near = {"arm_l": (-120, 0, -40), "fore_l": (-80, 0, 0)}
    hit = left_to((6.3, 30.5, 1.0), {"arm_l": (-60, 0, -60), "fore_l": (-100, 0, 0)})
    off = left_to((6.6, 30.5, -1.2), hit)
    there = left_to((12.0, 24.0, -6.0), {"arm_l": (-90, 0, -40), "fore_l": (-90, 0, 0)}, body=(-2, -6, 0))
    p = pose(body=(-2, -6, 0), **there)
    thumb = aim(p, "hand_l", (0, 0, -1), (0.55, 0.8, 0.25))
    with_thumb = {**there, "hand_l": thumb}
    rest_hand = {**REST_L, "hand_l": (0, 0, 0)}
    framed(tr, rest_hand, [(0.65, {**near, "hand_l": (0, 0, 0)}), (0.82, {**off, "hand_l": (0, 0, 0)}), (0.92, {**hit, "hand_l": (0, 0, 0)}),
                           (1.04, {**off, "hand_l": (0, 0, 0)}), (1.14, {**hit, "hand_l": (0, 0, 0)}), (1.3, {**off, "hand_l": (0, 0, 0)}),
                           (1.75, with_thumb), (1.85, {**with_thumb, "arm_l": add(there["arm_l"], (-6, 0, 0))}), (1.95, with_thumb),
                           (2.05, {**with_thumb, "arm_l": add(there["arm_l"], (-6, 0, 0))}), (2.4, with_thumb), (3.0, rest_hand)])
    show(tr, "thumb", (1.6, 2.55))
    tr.size("hand_l", 0, 1.4)
    puff(tr, "steam1", 0.95, 1.9, steam_path(9, (2, 0, 1)), sizes=(0.4, 1.3, 1.6, 0.2))
    puff(tr, "steam2", 1.17, 2.2, steam_path(12, (3, 0, 2)), sizes=(0.4, 1.5, 1.9, 0.2))
    framed(tr, {"head": HEAD}, [(0.65, {"head": (2, 26, 14)}), (1.3, {"head": (0, 30, 18)}), (1.5, {"head": (-10, 20, 6)}), (1.75, {"head": (-2, -4, 6)}),
                                (2.4, {"head": (-2, -2, 8)}), (2.95, {"head": HEAD})])
    framed(tr, {"body": BODY}, [(0.65, {"body": (-2, 10, 4)}), (1.3, {"body": (-2, 10, 4)}), (1.75, {"body": (-2, -6, 0)}), (2.4, {"body": (-2, -6, 0)}),
                                (2.95, {"body": BODY})])
    tr.show("eyes", [(0, None), (0.6, "eyes_right"), (1.25, "eyes_wide"), (1.6, "eyes_happy"), (2.6, None)])
    tr.show("mouth", [(0, None), (0.6, "mouth_pout"), (1.2, "mouth_o"), (1.55, "mouth_grin"), (2.65, None)])
    return shortest(tr)


def shoulder():
    """The spanner swung onto his shoulder, he leans in to you, a wink: what can I do for you?"""
    tr = new(3.0)
    lean = (6, 0, 0)
    swing = wield((-12.0, 24.0, -8.0), (-0.4, 1, -0.3), {"arm_r": (-60, 0, 30), "fore_r": (-60, 0, 0)}, facing=FLAT)
    on = wield((-6.5, 23.0, -5.0), (-0.55, 0.75, 0.55), {"arm_r": (-60, 0, 10), "fore_r": (-110, 0, 0)}, facing=FLAT, near=swing["spanner"], body=lean)
    settle = {**on, "spanner": add(on["spanner"], (-10, 0, 0))}
    framed(tr, REST_RS, [(0.6, swing), (0.85, on), (0.95, settle), (1.08, on), (2.2, on), (2.7, REST_RS)])
    framed(tr, {"body": BODY}, [(0.6, {"body": (-4, 0, 0)}), (0.85, {"body": (0, 0, 0)}), (1.3, {"body": lean}), (2.2, {"body": lean}), (2.65, {"body": BODY})])
    shifts(tr, "root", [(0.9, (0, 0, 0)), (1.3, (0, 0, -0.8)), (2.2, (0, 0, -0.8)), (2.6, (0, 0, 0))])
    framed(tr, {"head": HEAD}, [(0.6, {"head": (-2, -14, 0)}), (0.95, {"head": (-4, -4, 0)}), (1.35, {"head": (-8, 0, 8)}), (2.2, {"head": (-6, 0, 6)}),
                                (2.65, {"head": HEAD})])
    tr.show("eyes2", [(0, None), (1.45, "eyes_wink"), (1.85, None)])
    tr.show("eyes", [(0, None), (0.55, "eyes_left"), (0.95, None), (1.85, "eyes_happy"), (2.3, None)])
    tr.show("mouth", [(0, None), (0.95, "mouth_grin"), (2.4, None)])
    return shortest(tr)


def bow():
    """A big man's courtly bow: his fist on his belly, the spanner swept out to the side, deep from the waist; up with a grin."""
    tr = new(3.1)
    down = (26, 0, 0)
    belly = left_to(at(pose(body=down), "body", (3.0, 16.0, -5.4)), {"arm_l": (-30, 0, 10), "fore_l": (-80, 0, 30)}, body=down)
    belly0 = left_to(at(pose(), "body", (3.0, 16.0, -5.4)), belly)
    out = wield(at(pose(body=down), "body", (-15.0, 18.0, -3.0)), (-0.6, 1, 0.4), {"arm_r": (-40, 0, 70), "fore_r": (-30, 0, 0)}, facing=FLAT, body=down)
    out0 = wield((-14.0, 20.0, -4.5), (-0.5, 1, 0.1), out, facing=FLAT)
    framed(tr, REST_L, [(0.75, belly0), (1.25, belly), (1.7, belly), (2.15, belly0), (2.75, REST_L)])
    framed(tr, REST_RS, [(0.75, out0), (1.25, out), (1.7, out), (2.15, out0), (2.75, REST_RS)])
    framed(tr, {"body": BODY}, [(0.75, {"body": (-2, 0, 0)}), (1.25, {"body": down}), (1.7, {"body": down}), (2.15, {"body": (-6, 0, 0)}), (2.7, {"body": BODY})])
    legs = {"leg_r": (8, 0, 4), "shin_r": (10, 0, 0), "leg_l": (-6, 0, -4), "shin_l": (8, 0, 0)}
    framed(tr, {"leg_r": (0, 0, 4), "shin_r": (0, 0, 0), "leg_l": (0, 0, -4), "shin_l": (0, 0, 0)},
           [(0.75, {"leg_r": (0, 0, 4), "shin_r": (0, 0, 0), "leg_l": (0, 0, -4), "shin_l": (0, 0, 0)}), (1.25, legs), (1.7, legs),
            (2.15, {"leg_r": (0, 0, 4), "shin_r": (0, 0, 0), "leg_l": (0, 0, -4), "shin_l": (0, 0, 0)})])
    shifts(tr, "root", [(0.75, (0, 0, 0)), (1.25, (0, -0.4, 0)), (1.7, (0, -0.4, 0)), (2.15, (0, 0, 0))])
    framed(tr, {"head": HEAD}, [(0.75, {"head": (-6, 0, 4)}), (1.25, {"head": (6, 0, 0)}), (1.7, {"head": (4, 0, 0)}), (2.15, {"head": (-10, 0, 6)}),
                                (2.7, {"head": HEAD})])
    tr.show("eyes", [(0, None), (0.7, "eyes_happy"), (1.15, "eyes_shut"), (1.95, "eyes_happy"), (2.5, None)])
    tr.show("mouth", [(0, None), (0.7, "mouth_smile"), (1.95, "mouth_grin"), (2.6, None)])
    return shortest(tr)


# ------------------------------------------------------------------------------------------
# farewell: the conversation ends, or the player walks off


def wave_off():
    """A big wave, the whole arm swung wide out at his side, and a grin to go with it."""
    tr = new(2.6)
    body = (-4, 10, 0)
    a = {"arm_l": (-20, 0, -118), "fore_l": (-14, 0, 0)}         # the whole arm out to the side and swung wide from the shoulder:
    b = {"arm_l": (-20, 0, -158), "fore_l": (-34, 0, 0)}         # his arm is too short to wave over his cap
    framed(tr, REST_L, [(0.65, a), (0.87, b), (1.09, a), (1.31, b), (1.53, a), (1.75, b), (2.25, REST_L)])
    framed(tr, {"body": BODY}, [(0.65, {"body": body}), (1.75, {"body": body}), (2.2, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.65, {"head": (-8, 0, -4)}), (1.2, {"head": (-8, 0, 4)}), (1.75, {"head": (-8, 0, -2)}), (2.2, {"head": HEAD})])
    tr.show("eyes", [(0, None), (0.55, "eyes_happy"), (2.0, None)])
    tr.show("mouth", [(0, None), (0.5, "mouth_grin"), (1.8, "mouth_smile"), (2.2, None)])
    return shortest(tr)


def cap_tip():
    """Two knuckles to the brim of his cap and a short nod: off you go."""
    tr = new(1.9)
    head = (16, -4, 3)                           # the head comes down to meet the hand: his arm is short and the cap sits high
    touch = left_to(at(pose(head=head), "hat", (4.0, 32.6, -4.6)), {"arm_l": (-150, 0, -20), "fore_l": (-60, 0, 0)}, head=head)
    flick = left_to(add(at(pose(head=head), "hat", (4.0, 32.6, -4.6)), (2.5, -0.5, -2.0)), touch, head=head)
    framed(tr, REST_L, [(0.6, touch), (0.75, touch), (0.95, flick), (1.55, REST_L)])
    framed(tr, {"head": HEAD}, [(0.6, {"head": head}), (0.75, {"head": head}), (0.95, {"head": (-4, -4, 3)}), (1.25, {"head": (2, -6, 3)}), (1.55, {"head": HEAD})])
    shifts(tr, "hat", [(0.6, (0, 0, 0)), (0.68, (0, -0.4, 0.2)), (0.8, (0, 0, 0))])
    tr.show("eyes", [(0, None), (0.55, "eyes_happy"), (1.4, None)])
    tr.show("mouth", [(0, None), (0.55, "mouth_smile"), (1.5, None)])
    return shortest(tr)


def horn():
    """Like a ship leaving harbour: the spanner raised high, and the boiler blows two long farewells."""
    tr = new(2.7)
    body = (-6, -6, 0)
    high = wield((-9.0, 31.5, -3.0), (-0.2, 1, 0.05), {"arm_r": (-160, 0, 20), "fore_r": (-30, 0, 0)}, body=body)
    framed(tr, REST_RS, [(0.75, high), (1.0, {**high, "spanner": add(high["spanner"], (0, 0, -12))}), (1.25, high), (1.5, {**high, "spanner": add(high["spanner"], (0, 0, -12))}),
                         (1.75, high), (2.35, REST_RS)])
    framed(tr, {"body": BODY}, [(0.75, {"body": body}), (1.75, {"body": body}), (2.3, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.75, {"head": (-10, -4, 0)}), (1.75, {"head": (-8, 0, 6)}), (2.3, {"head": HEAD})])
    puff(tr, "steam1", 0.8, 1.75, steam_path(14, (2, 0, 1), wobble=0.2), sizes=(0.5, 1.8, 2.2, 0.3))
    puff(tr, "steam2", 1.25, 2.3, steam_path(16, (3, 0, 2), wobble=0.2), sizes=(0.5, 1.8, 2.4, 0.3))
    tr.show("eyes", [(0, None), (0.7, "eyes_happy"), (2.2, None)])
    tr.show("mouth", [(0, None), (0.7, "mouth_o"), (1.2, "mouth_grin"), (2.25, None)])
    return shortest(tr)


def back_to_work():
    """A nod, and he is back at his spanner before you have turned round: a rub of the jaws with his knuckles, and they gleam."""
    tr = new(2.9)
    body = (3, 8, 0)
    work = at_work(body)
    jaws = at(pose(body=body, **work), "spanner", JAWS)
    rub = [left_to(add(jaws, (0.6 + 1.0 * np.cos(a), -0.6 + 1.0 * np.sin(a), -1.6)), {"arm_l": (-70, 0, 10), "fore_l": (-60, 0, 0)}, body=body, **work)
           for a in (0, 2.1, 4.2)]
    framed(tr, REST_RS, [(0.75, REST_RS), (1.15, work), (2.1, work), (2.55, REST_RS)])
    framed(tr, REST_L, [(0.95, REST_L), (1.3, rub[0]), (1.45, rub[1]), (1.6, rub[2]), (1.75, rub[0]), (1.9, rub[1]), (2.4, REST_L)])
    framed(tr, {"body": BODY}, [(0.75, {"body": (1, 0, 0)}), (1.15, {"body": body}), (2.1, {"body": body}), (2.55, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.5, {"head": (12, -4, 3)}), (0.75, {"head": (0, -4, 3)}), (1.15, {"head": (14, 16, 0)}), (1.9, {"head": (14, 18, 2)}),
                                (2.15, {"head": (-2, 12, 4)}), (2.55, {"head": HEAD})])
    tr.key("glint", 0, 0, 0, 0)
    for t, k, a in ((STILL, 0.0, 0), (1.95, 0.0, 0), (2.05, 2.2, 30), (2.15, 1.1, 50), (2.25, 1.7, 70), (2.4, 0.0, 90), (tr.seconds - STILL, 0.0, 90)):
        tr.size("glint", t, k)
        tr.key("glint", t, 0, a, a * 0.5)
    tr.size("glint", 0, 0.0)
    tr.size("glint", tr.seconds, 0.0)
    show(tr, "glint", (1.95, 2.4))
    tr.show("eyes", [(0, None), (0.45, "eyes_happy"), (0.85, None), (1.15, "eyes_half"), (1.95, "eyes_happy"), (2.45, None)])
    tr.show("mouth", [(0, None), (0.45, "mouth_smile"), (0.9, None), (1.2, "mouth_pout"), (1.95, "mouth_smile"), (2.5, None)])
    return shortest(tr)


def thumbs_up():
    """His left thumb up, a wink and a click of the tongue: you'll be fine."""
    tr = new(2.1)
    up = left_to((10.0, 26.0, -7.0), {"arm_l": (-90, 0, -30), "fore_l": (-60, 0, 0)}, body=(0, -6, 0))
    p = pose(body=(0, -6, 0), **up)
    thumb = {**up, "hand_l": aim(p, "hand_l", (0, 0, -1), (0, 1, -0.15))}
    tr.size("hand_l", 0, 1.4)
    push = {**thumb, "arm_l": add(thumb["arm_l"], (-6, 0, 0))}
    framed(tr, {**REST_L, "hand_l": (0, 0, 0)}, [(0.6, thumb), (0.72, push), (0.84, thumb), (1.4, thumb), (1.8, {**REST_L, "hand_l": (0, 0, 0)})])
    show(tr, "thumb", (0.5, 1.6))
    framed(tr, {"body": BODY}, [(0.6, {"body": (0, -6, 0)}), (1.4, {"body": (0, -6, 0)}), (1.8, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.6, {"head": (-4, 0, 8)}), (0.85, {"head": (2, 0, 8)}), (1.4, {"head": (-2, 0, 6)}), (1.8, {"head": HEAD})])
    tr.show("eyes2", [(0, None), (0.7, "eyes_wink"), (1.15, None)])
    tr.show("eyes", [(0, None), (1.15, "eyes_happy"), (1.6, None)])
    tr.show("mouth", [(0, None), (0.6, "mouth_grin"), (1.65, None)])
    return shortest(tr)
