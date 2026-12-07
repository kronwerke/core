"""The mechanic's gestures while he speaks: short, so that several follow one another through a longer line.

They move his arms, his body and his head but never his eyes or his mouth: those belong to the line
being spoken. Like every gesture they start and end as he stands (moves.STILL).
"""
import numpy as np

from .moves import BODY, HEAD, REST_L, REST_RS, add, aim, framed, left_to, new, pose, shifts, shortest, show, show_spanner, wield

FLAT = (0, 0, 1)                                 # the spanner's flat side to whoever he talks to, the way round it sits in his fist


def point():
    """The spanner pointed at you, and two short jabs of it: you, yes, you."""
    tr = new(2.6)
    body = (4, 0, 0)
    aim_ = wield((-6.0, 21.5, -8.5), (-0.2, 0.6, -1), {"arm_r": (-60, 0, 10), "fore_r": (-60, 0, 0)}, body=body)
    jab = wield((-6.0, 21.0, -9.3), (-0.2, 0.45, -1), aim_, body=body)
    framed(tr, REST_RS, [(0.75, aim_), (0.92, jab), (1.08, aim_), (1.25, jab), (1.42, aim_), (1.9, aim_), (2.3, REST_RS)])
    framed(tr, {"body": BODY}, [(0.75, {"body": body}), (0.92, {"body": (6, 0, 0)}), (1.08, {"body": body}), (1.25, {"body": (6, 0, 0)}), (1.42, {"body": body}),
                                (1.9, {"body": body}), (2.3, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.75, {"head": (-2, -2, 2)}), (0.92, {"head": (5, -2, 2)}), (1.08, {"head": (-2, -2, 2)}), (1.25, {"head": (5, -2, 2)}),
                                (1.42, {"head": (0, -2, 4)}), (1.9, {"head": (-2, -4, 4)}), (2.3, {"head": HEAD})])
    return shortest(tr)


def palm():
    """His left hand off the hip and open to the side, low: you see? A second beat of it, and back."""
    tr = new(2.4)
    a = left_to((12.5, 19.0, -6.5), {"arm_l": (-40, 0, -40), "fore_l": (-40, 0, 0)}, body=(0, 6, 0))
    b = left_to((13.5, 19.8, -6.0), a, body=(0, 6, 0))
    framed(tr, REST_L, [(0.75, a), (1.0, b), (1.25, a), (1.7, a), (2.1, REST_L)])
    framed(tr, {"body": BODY}, [(0.75, {"body": (0, 6, 0)}), (1.7, {"body": (-1, 6, 0)}), (2.1, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.75, {"head": (0, 0, 6)}), (1.0, {"head": (3, 0, 7)}), (1.25, {"head": (0, 0, 6)}), (1.7, {"head": (-2, 0, 4)}),
                                (2.1, {"head": HEAD})])
    return shortest(tr)


def tap():
    """Point after point counted into his palm with the spanner: one, two, three."""
    tr = new(3.2)
    palm_ = (4.0, 18.0, -7.0)
    hand = left_to(palm_, {"arm_l": (-50, 0, 10), "fore_l": (-80, 0, 0)})
    fist = (-4.0, 16.8, -6.0)
    down = wield(fist, np.subtract(palm_, fist) + np.array([0, 0.6, 0]), {"arm_r": (-30, 0, 10), "fore_r": (-80, 0, 0)})
    up = wield(add(fist, (0, 1.2, 0)), np.subtract(palm_, fist) + np.array([0, 3.5, -1.5]), down)      # not so high that it hides his mouth
    rows_r, head, body = [(0.75, up)], [(0.75, {"head": (2, -2, 0)})], [(0.75, {"body": (1, 0, 0)})]       # small nods: the cap must not hide his face
    for i, t in enumerate((1.0, 1.5, 2.0)):
        rows_r += [(t, down), (t + 0.25, up)]
        head += [(t, {"head": (5, -2, (-1) ** i * 4)}), (t + 0.25, {"head": (0, -2, 0)})]
        body += [(t, {"body": (2, 0, 0)}), (t + 0.25, {"body": (0, 0, 0)})]
    framed(tr, REST_RS, rows_r + [(2.85, REST_RS)])
    framed(tr, REST_L, [(0.75, hand), (2.3, hand), (2.85, REST_L)])
    framed(tr, {"head": HEAD}, head + [(2.85, {"head": HEAD})])
    framed(tr, {"body": BODY}, body + [(2.85, {"body": BODY})])
    return shortest(tr)


def shrug():
    """Shoulders up, both fists out and open to the sides, his head on one side: what can you do."""
    tr = new(2.2)
    body = (-4, 0, 0)
    out_l = left_to((12.0, 18.0, -6.0), {"arm_l": (-40, 0, -40), "fore_l": (-50, 0, 0)}, body=body)
    out_r = wield((-12.0, 18.0, -6.0), (-0.45, 1, -0.1), {"arm_r": (-40, 0, 40), "fore_r": (-50, 0, 0)}, facing=FLAT, body=body)
    framed(tr, REST_L, [(0.75, out_l), (1.45, out_l), (1.9, REST_L)])
    framed(tr, REST_RS, [(0.75, out_r), (1.45, out_r), (1.9, REST_RS)])
    for bone in ("arm_r", "arm_l"):
        shifts(tr, bone, [(0.65, (0, 0, 0)), (0.8, (0, 1.6, 0)), (1.4, (0, 1.6, 0)), (1.65, (0, 0, 0))])
    framed(tr, {"body": BODY}, [(0.75, {"body": body}), (1.45, {"body": body}), (1.9, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.75, {"head": (-4, 0, 12)}), (1.1, {"head": (-2, 0, 14)}), (1.45, {"head": (-4, 0, 10)}), (1.9, {"head": HEAD})])
    return shortest(tr)


def lean():
    """Between you and him: he leans right in, the spanner drawn up close by his cheek; then up straight with a nod."""
    tr = new(2.8)
    body = (11, 0, 0)
    close = wield((-7.5, 21.0, -7.0), (-0.3, 1, 0.15), {"arm_r": (-60, 0, 10), "fore_r": (-110, 0, 0)}, facing=FLAT, body=body)
    framed(tr, REST_RS, [(0.8, close), (1.6, close), (2.4, REST_RS)])
    framed(tr, {"body": BODY}, [(0.8, {"body": body}), (1.6, {"body": body}), (1.9, {"body": (-3, 0, 0)}), (2.4, {"body": BODY})])
    shifts(tr, "root", [(0.8, (0, 0, -1.0)), (1.6, (0, 0, -1.0)), (1.95, (0, 0, 0))])
    framed(tr, {"head": HEAD}, [(0.8, {"head": (-8, 0, -8)}), (1.2, {"head": (-6, 0, -10)}), (1.6, {"head": (-8, 0, -8)}), (1.95, {"head": (10, -2, 2)}),
                                (2.4, {"head": HEAD})])
    return shortest(tr)


def thumb():
    """His thumb jerked over his left shoulder, twice: back there, behind me. A look that way, and back to you."""
    tr = new(2.6)
    body = (-2, -8, 0)
    there = left_to((12.0, 24.0, -6.0), {"arm_l": (-90, 0, -40), "fore_l": (-90, 0, 0)}, body=body)
    out = {**there, "hand_l": aim(pose(body=body, **there), "hand_l", (0, 0, -1), (0.55, 0.8, 0.3))}
    jerk = {**out, "arm_l": add(out["arm_l"], (-8, 0, -4))}
    rest_hand = {**REST_L, "hand_l": (0, 0, 0)}
    framed(tr, rest_hand, [(0.75, out), (0.87, jerk), (0.99, out), (1.11, jerk), (1.23, out), (1.7, out), (2.2, rest_hand)])
    show(tr, "thumb", (0.6, 1.95))
    tr.size("hand_l", 0, 1.4)
    framed(tr, {"body": BODY}, [(0.75, {"body": body}), (1.7, {"body": body}), (2.2, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.75, {"head": (-2, 24, 6)}), (1.2, {"head": (-2, 28, 8)}), (1.5, {"head": (-2, 0, 4)}), (1.75, {"head": (2, -2, 2)}),
                                (2.2, {"head": HEAD})])
    return shortest(tr)


def beat():
    """Two hard beats of the spanner fist on the air, as on an anvil: so it is, and so it stays."""
    tr = new(2.3)
    body = (2, 0, 0)
    high = wield((-7.0, 23.5, -8.5), (-0.25, 1, 0.2), {"arm_r": (-60, 0, 10), "fore_r": (-90, 0, 0)}, facing=FLAT, body=body)
    low = wield((-7.0, 18.0, -9.0), (-0.25, 1, 0.0), high, facing=FLAT, near=high["spanner"], body=(6, 0, 0))
    framed(tr, REST_RS, [(0.65, high), (0.8, low), (1.0, high), (1.15, low), (1.6, low), (2.0, REST_RS)])
    framed(tr, {"body": BODY}, [(0.65, {"body": body}), (0.8, {"body": (6, 0, 0)}), (1.0, {"body": body}), (1.15, {"body": (6, 0, 0)}), (1.6, {"body": (4, 0, 0)}),
                                (2.0, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.65, {"head": (-6, -2, 2)}), (0.8, {"head": (4, -2, 2)}), (1.0, {"head": (-4, -2, 2)}), (1.15, {"head": (5, -2, 2)}),
                                (1.6, {"head": (4, -4, 3)}), (2.0, {"head": HEAD})])
    shifts(tr, "root", [(0.7, (0, 0, 0)), (0.8, (0, -0.4, 0)), (0.95, (0, 0, 0)), (1.15, (0, -0.4, 0)), (1.35, (0, 0, 0))])
    return shortest(tr)


def finger():
    """His forefinger raised beside his head, a little shake of it: mark my words."""
    tr = new(2.3)
    up = left_to((10.5, 27.5, -5.5), {"arm_l": (-110, 0, -30), "fore_l": (-70, 0, 0)}, body=(-3, 0, 0))
    up = {**up, "hand_l": aim(pose(body=(-3, 0, 0), **up), "hand_l", (0, -1, 0), (0, 1, -0.2))}
    shake = {**up, "arm_l": add(up["arm_l"], (0, 0, 7))}
    rest_hand = {**REST_L, "hand_l": (0, 0, 0)}
    framed(tr, rest_hand, [(0.75, up), (0.95, shake), (1.1, up), (1.25, shake), (1.4, up), (1.6, up), (2.0, rest_hand)])
    show(tr, "finger", (0.55, 1.8))
    tr.size("hand_l", 0, 1.3)
    framed(tr, {"head": HEAD}, [(0.75, {"head": (-6, 0, 2)}), (1.1, {"head": (2, 0, 4)}), (1.4, {"head": (-4, 0, 2)}), (1.6, {"head": (-4, 0, -4)}), (2.0, {"head": HEAD})])
    framed(tr, {"body": BODY}, [(0.75, {"body": (-3, 0, 0)}), (1.6, {"body": (-4, 0, 0)}), (2.0, {"body": BODY})])
    return shortest(tr)


def hips():
    """Both fists on his hips, the spanner hanging from one, chin up and leaning back a little: so that's how it is."""
    tr = new(2.8)
    body = (-6, 0, 0)
    hip_r = {"arm_r": (12, 0, 38), "fore_r": (-12, 0, -100)}       # the left arm as he stands, mirrored
    hip_r = {**hip_r, "spanner": show_spanner(pose(body=body, **hip_r), (-0.3, -1, 0.3), FLAT)}
    framed(tr, REST_RS, [(0.75, hip_r), (2.0, hip_r), (2.45, REST_RS)])
    framed(tr, {"body": BODY}, [(0.75, {"body": body}), (1.3, {"body": (-7, 0, 2)}), (2.0, {"body": (-6, 0, -1)}), (2.45, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.75, {"head": (-8, 0, 0)}), (1.05, {"head": (2, 0, 0)}), (1.3, {"head": (-6, 0, 4)}), (1.6, {"head": (2, 0, 4)}),
                                (2.0, {"head": (-4, 0, 2)}), (2.45, {"head": HEAD})])
    for bone in ("arm_r", "arm_l"):
        shifts(tr, bone, [(0.7, (0, 0, 0)), (0.85, (0, 0.6, 0)), (2.0, (0, 0.6, 0)), (2.3, (0, 0, 0))])
    return shortest(tr)


def size():
    """'This big': his fists held apart in front of him, and then wider still."""
    tr = new(2.7)
    body = (3, 0, 0)
    l1 = left_to((6.0, 19.5, -8.0), {"arm_l": (-60, 0, -10), "fore_l": (-60, 0, 0)}, body=body)
    l2 = left_to((12.0, 20.0, -6.0), l1, body=body)
    r1 = wield((-6.0, 19.5, -8.0), (-0.05, 1, 0.1), {"arm_r": (-60, 0, 10), "fore_r": (-60, 0, 0)}, facing=FLAT, body=body)
    r2 = wield((-12.0, 20.0, -6.0), (-0.2, 1, 0.1), r1, facing=FLAT, near=r1["spanner"], body=body)
    framed(tr, REST_L, [(0.75, l1), (1.1, l1), (1.45, l2), (1.95, l2), (2.35, REST_L)])
    framed(tr, REST_RS, [(0.75, r1), (1.1, r1), (1.45, r2), (1.95, r2), (2.35, REST_RS)])
    framed(tr, {"body": BODY}, [(0.75, {"body": body}), (1.45, {"body": (-3, 0, 0)}), (1.95, {"body": (-3, 0, 0)}), (2.35, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.75, {"head": (3, -2, 0)}), (1.1, {"head": (2, -2, 0)}), (1.45, {"head": (-6, 0, 4)}), (1.95, {"head": (-4, 0, -4)}),
                                (2.35, {"head": HEAD})])
    return shortest(tr)
