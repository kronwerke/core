"""The mechanic's gestures around a job: he hands it over, he takes it back done, he turns you away for now.

Built like the other gestures (meet.py): each starts and ends as he stands, still over its first and last
STILL seconds, nothing in his hands then.
"""
import math

import numpy as np

from .idles import breath
from .moves import (BODY, FIST_L, HEAD, JAWS, POCKET, REST_L, REST_RS, STILL, add, aim, at, blinks, crouch, framed, hold_up, left_to, mix, new, pose, puff,
                    shifts, shortest, show, steam_path, wield)

FRONT = (0, 0, -1)                               # towards whoever he talks to
FLAT = (0, 0, 1)                                 # the spanner's flat side to them, the way round it sits in his fist
UP = (0, 1, 0)
DOWN = (0, -1, 0)
STAND_LEGS = {"leg_r": (0, 0, 4), "shin_r": (0, 0, 0), "leg_l": (0, 0, -4), "shin_l": (0, 0, 0)}


def pocket(body=BODY):
    """His left fist in the apron pocket."""
    return left_to(at(pose(body=body), "body", POCKET), {"arm_l": (-10, 0, -10), "fore_l": (-40, 0, 0)}, body=body)


def goggles_down(tr, t, back):
    """The goggles drop from his cap onto his nose at t and go up again at `back` (a hand has to be there then)."""
    tr.move("goggles", 0, 0, 0, 0)
    tr.key("goggles", 0, 0, 0, 0)
    for at_, dy, dz, nod in ((STILL, 0, 0, 0), (t, 0, 0, 0), (t + 0.12, -3.6, 0.3, 4), (t + 0.22, -3.3, 0.3, 2), (t + 0.3, -3.45, 0.3, 3), (back, -3.45, 0.3, 3),
                             (back + 0.13, 0.4, 0, -3), (back + 0.23, 0, 0, 0), (tr.seconds - STILL, 0, 0, 0), (tr.seconds, 0, 0, 0)):
        tr.move("goggles", at_, 0, dy, dz)
        tr.key("goggles", at_, nod, 0, 0)


# ------------------------------------------------------------------------------------------
# give: he hands a job over


def note():
    """The job on a slip from his apron pocket: a last look at it, then held out to you at arm's length; you take it."""
    tr = new(4.0)
    dig = pocket()
    look = left_to((6.5, 23.0, -8.0), {"arm_l": (-80, 0, 10), "fore_l": (-110, 0, 0)}, head=(8, 14, 4), body=(0, 6, 0))
    look = {**look, "hand_l": hold_up(pose(head=(8, 14, 4), body=(0, 6, 0), **look), DOWN, UP, FRONT, (-0.4, 0, -1))}
    body = (7, -4, 0)
    out = left_to((5.0, 18.0, -8.5), {"arm_l": (-70, 0, -10), "fore_l": (-30, 0, 0)}, body=body)      # chest high: the slip held up must not hide his face
    out = {**out, "hand_l": hold_up(pose(body=body, **out), DOWN, UP, FRONT, FRONT, near=look["hand_l"])}
    push = left_to((5.0, 18.3, -9.5), out, body=(9, -4, 0))
    push = {**push, "hand_l": out["hand_l"]}
    flat = {"hand_l": (0, 0, 0)}
    framed(tr, {**REST_L, **flat}, [(0.65, {**dig, **flat}), (0.8, {**dig, **flat}), (1.25, look), (1.6, look), (2.05, out), (2.2, push), (2.85, push),
                                    (3.0, {**push, "arm_l": add(push["arm_l"], (6, 0, 0))}), (3.55, {**REST_L, **flat})])
    show(tr, "note", (0.75, 2.9))
    tr.size("hand_l", 0, 1.3)                    # a slip a size larger than life, to be read from where you stand
    framed(tr, {"body": BODY}, [(0.8, {"body": (2, 0, 0)}), (1.3, {"body": (0, 6, 0)}), (1.6, {"body": (0, 6, 0)}), (2.05, {"body": body}), (2.2, {"body": (8, -4, 0)}),
                                (2.85, {"body": (8, -4, 0)}), (3.55, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.7, {"head": (16, 4, 0)}), (1.25, {"head": (8, 14, 4)}), (1.6, {"head": (10, 12, 2)}), (2.05, {"head": (-2, 0, 4)}),
                                (2.25, {"head": (8, 0, 4)}), (2.5, {"head": (0, 0, 6)}), (2.85, {"head": (0, 0, 6)}), (3.55, {"head": HEAD})])
    tr.show("eyes", [(0, None), (0.6, "eyes_half"), (1.05, None), (1.3, "eyes_right"), (1.75, None), (2.1, "eyes_happy"), (3.0, None)] + blinks([3.35]))
    tr.show("mouth", [(0, None), (1.3, "mouth_pout"), (1.75, None), (2.05, "mouth_smile"), (3.3, None)])
    return shortest(tr)


def way():
    """The spanner flung out like a captain's arm, far over the roofs, and he rises on his toes after it: there. Then to you: a nod."""
    tr = new(3.9)
    body = (-3, -14, 0)
    far = wield((-14.0, 26.0, -5.0), (-0.8, 0.35, -0.5), {"arm_r": (-90, 0, 50), "fore_r": (-20, 0, 0)}, body=body)
    far2 = wield((-13.5, 26.5, -5.5), (-0.8, 0.4, -0.55), far, body=body)
    look = (-6, -26, 0)
    framed(tr, REST_RS, [(0.8, far), (0.95, far2), (1.1, far), (2.2, far), (2.75, mix(far, REST_RS, 0.5)), (3.4, REST_RS)])
    framed(tr, {"body": BODY}, [(0.8, {"body": body}), (1.4, {"body": (-5, -16, -3)}), (2.1, {"body": body}), (2.6, {"body": (2, -4, 0)}), (3.4, {"body": BODY})])
    shifts(tr, "root", [(0.9, (0, 0, 0)), (1.3, (-0.3, 0.9, 0)), (1.9, (-0.3, 0.9, 0)), (2.2, (0, 0, 0))])       # up on his toes
    framed(tr, {"head": HEAD}, [(0.8, {"head": (-4, -22, 0)}), (1.0, {"head": look}), (1.6, {"head": (-8, -30, 2)}), (2.1, {"head": (-6, -24, 0)}),
                                (2.45, {"head": (0, -2, 2)}), (2.7, {"head": (12, -2, 2)}), (3.0, {"head": (0, -4, 3)}), (3.4, {"head": HEAD})])
    tr.show("eyes", [(0, None), (0.8, "eyes_left"), (1.3, "eyes_half"), (1.8, "eyes_left"), (2.35, None), (2.6, "eyes_happy"), (3.2, None)])
    tr.show("mouth", [(0, None), (0.85, "mouth_o"), (1.3, "mouth_pout"), (2.3, None), (2.6, "mouth_smile"), (3.25, None)])
    return shortest(tr)


def offer():
    """The spanner laid across both hands and offered to you, the tool for the job; he thinks better of it, hugs it to his
    chest, and grins, caught out."""
    tr = new(4.3)
    body = (5, 0, 0)
    fist = (-5.0, 19.5, -10.0)
    along = np.array([1.0, 0.1, -0.05]) / np.linalg.norm([1.0, 0.1, -0.05])
    lay = wield(fist, along, {"arm_r": (-70, 0, -10), "fore_r": (-40, 0, 0)}, facing=FLAT, body=body)
    under = add(at(pose(body=body, **lay), "spanner", (JAWS[0], JAWS[1] - 5.0, JAWS[2])), (0, -1.6, 0))
    hold_l = left_to(under, {"arm_l": (-70, 0, 10), "fore_l": (-50, 0, 0)}, body=body)
    lift = wield(add(fist, (0, 1.0, -0.6)), along, lay, facing=FLAT, near=lay["spanner"], body=body)
    lift_l = left_to(add(under, (0, 1.0, -0.6)), hold_l, body=body)
    hug = wield((-3.0, 16.0, -6.5), (0.8, 1, 0.5), lay, facing=FLAT, near=lay["spanner"], body=(-4, 0, 0))      # jaws by his shoulder, his face free
    hug_l = left_to((1.5, 21.0, -6.5), {"arm_l": (-60, 0, 30), "fore_l": (-110, 0, 0)}, body=(-4, 0, 0))
    low = wield((-5.0, 15.0, -7.0), (1, -0.1, -0.2), hug, facing=FLAT, near=hug["spanner"], body=(-4, 0, 0))   # down across his belly and
    aside = wield((-10.5, 19.0, -6.0), (-0.6, 1, -0.2), low, facing=FLAT, near=low["spanner"])                  # up at his side: not across his face
    framed(tr, REST_RS, [(0.9, lay), (1.1, lift), (1.7, lift), (1.95, mix(lift, hug, 0.25)), (2.3, hug), (3.05, hug), (3.3, low), (3.55, aside), (3.9, REST_RS)])
    framed(tr, REST_L, [(0.95, hold_l), (1.1, lift_l), (1.7, lift_l), (1.95, mix(lift_l, hug_l, 0.25)), (2.3, hug_l), (3.2, hug_l), (3.85, REST_L)])
    framed(tr, {"body": BODY}, [(0.9, {"body": body}), (1.1, {"body": (7, 0, 0)}), (1.7, {"body": (7, 0, 0)}), (2.3, {"body": (-4, 0, 0)}),
                                (2.5, {"body": (-4, 8, 0)}), (2.7, {"body": (-4, -8, 0)}), (2.9, {"body": (-4, 4, 0)}), (3.2, {"body": (-4, 0, 0)}), (3.8, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.9, {"head": (10, 0, 0)}), (1.3, {"head": (2, 0, 4)}), (1.7, {"head": (2, 0, 4)}), (1.95, {"head": (12, 6, -6)}),
                                (2.3, {"head": (6, 0, 8)}), (2.9, {"head": (4, 0, 10)}), (3.2, {"head": (-2, 0, 6)}), (3.8, {"head": HEAD})])
    tr.show("eyes", [(0, None), (0.85, "eyes_happy"), (1.7, None), (1.95, "eyes_half"), (2.3, "eyes_shut"), (2.95, "eyes_happy"), (3.6, None)])
    tr.show("mouth", [(0, None), (0.85, "mouth_smile"), (1.7, None), (1.95, "mouth_pout"), (2.3, "mouth_smile"), (2.95, "mouth_grin"), (3.65, None)])
    return shortest(tr)


def crank():
    """He shows you the job: the spanner on a stuck nut up by his head that only he can see. Two pulls, his whole weight on
    it, nothing; the third, and it gives all at once. Like that."""
    tr = new(3.9)
    nut = (-8.5, 34.0, -6.0)                       # where the jaws sit, all the while: above and beside his head, in reach of the spanner
    body = (-2, -8, 0)

    def on(a, near=(0, 0, 0)):
        rad = math.radians(a)
        fist = add(nut, (14.5 * math.cos(rad), 14.5 * math.sin(rad), 0))
        return wield(fist, np.subtract(nut, fist), {"arm_r": (-70, 0, 10), "fore_r": (-60, 0, 0)}, facing=FLAT, near=near, body=body)
    back = on(250)
    strain = on(258, back["spanner"])
    gone = on(298, back["spanner"])
    framed(tr, REST_RS, [(0.8, back), (1.25, strain), (1.35, back), (1.8, strain), (1.9, back), (2.15, strain), (2.3, gone), (2.75, gone), (3.4, REST_RS)])
    framed(tr, {"body": BODY}, [(0.8, {"body": body}), (1.25, {"body": (2, -4, 6)}), (1.35, {"body": body}), (1.8, {"body": (2, -4, 6)}), (1.9, {"body": body}),
                                (2.15, {"body": (2, -4, 6)}), (2.3, {"body": (8, 6, 10)}), (2.5, {"body": (2, 2, 4)}), (2.75, {"body": (-2, 0, 0)}),
                                (3.4, {"body": BODY})])
    shifts(tr, "root", [(2.2, (0, 0, 0)), (2.35, (0.8, 0, -0.8)), (2.55, (0.5, 0, -0.5)), (3.0, (0, 0, 0))])
    framed(tr, {"head": HEAD}, [(0.8, {"head": (-12, -14, 0)}), (1.25, {"head": (-8, -12, 6)}), (1.3, {"head": (-8, -12, 3)}), (1.35, {"head": (-12, -14, 0)}),
                                (1.8, {"head": (-8, -12, 6)}), (1.85, {"head": (-8, -12, 3)}), (1.9, {"head": (-12, -14, 0)}), (2.15, {"head": (-8, -12, 6)}),
                                (2.3, {"head": (10, 4, 8)}), (2.75, {"head": (-4, 0, 6)}), (3.0, {"head": (8, 0, 4)}), (3.4, {"head": HEAD})])
    puff(tr, "steam1", 2.32, 3.2, steam_path(10, (2, 0, 1)), sizes=(0.4, 1.4, 1.7, 0.2))
    tr.show("eyes", [(0, None), (0.75, "eyes_left"), (1.1, "eyes_shut"), (2.3, "eyes_wide"), (2.7, "eyes_happy"), (3.3, None)])
    tr.show("mouth", [(0, None), (0.75, "mouth_pout"), (1.1, "mouth_grin"), (1.35, "mouth_pout"), (1.6, "mouth_grin"), (1.9, "mouth_pout"), (2.05, "mouth_grin"),
                      (2.3, "mouth_o"), (2.7, "mouth_smile"), (3.35, None)])
    return shortest(tr)


def route():
    """The way drawn in the air beside him with the spanner's jaws: along, up the hill, round the bend; and a jab at the end of
    it: there. Drawn out at his side, so his face stays to be seen."""
    tr = new(4.2)
    toward = (-0.35, 1, -0.4)                    # leaning away from his head
    start = {"arm_r": (-70, 0, 30), "fore_r": (-70, 0, 0)}
    path = [(-8.5, 18.0, -6.5), (-12.0, 19.0, -6.0), (-10.0, 23.5, -6.5), (-13.5, 25.0, -5.0), (-10.5, 27.0, -5.5)]
    poses = []
    for f in path:
        poses.append(wield(f, toward, poses[-1] if poses else start, facing=FLAT, near=poses[-1]["spanner"] if poses else (0, 0, 0)))
    jab = wield(add(path[-1], (-1.0, -0.5, -1.0)), (-0.35, 0.8, -0.8), poses[-1], facing=FLAT, near=poses[-1]["spanner"])
    times = (0.85, 1.25, 1.65, 2.05, 2.45)
    framed(tr, REST_RS, [(t, p) for t, p in zip(times, poses)] + [(2.65, jab), (2.8, poses[-1]), (2.95, jab), (3.3, jab), (3.8, REST_RS)])
    framed(tr, {"body": BODY}, [(0.85, {"body": (2, -10, 0)}), (1.65, {"body": (2, -12, 0)}), (2.45, {"body": (0, -14, 0)}), (2.95, {"body": (4, -12, 0)}),
                                (3.3, {"body": (2, -4, 0)}), (3.8, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.85, {"head": (6, -24, 0)}), (1.25, {"head": (4, -28, 0)}), (1.65, {"head": (-2, -24, 0)}), (2.05, {"head": (-6, -28, 0)}),
                                (2.45, {"head": (-8, -24, 0)}), (2.95, {"head": (-4, -20, 0)}), (3.2, {"head": (-2, -2, 6)}), (3.8, {"head": HEAD})])
    tr.show("eyes", [(0, None), (0.8, "eyes_right"), (2.9, None), (3.15, "eyes_happy"), (3.6, None)])
    tr.show("mouth", [(0, None), (0.8, "mouth_pout"), (2.6, "mouth_o"), (2.95, None), (3.1, "mouth_smile"), (3.6, None)])
    return shortest(tr)


# ------------------------------------------------------------------------------------------
# done: a job comes back finished


def cheer():
    """Done! The spanner up like a cup won, both fists high, a hop that makes his cap jump, and the boiler cheers in steam."""
    tr = new(3.3)
    body = (-8, 0, 0)
    up = wield((-8.5, 31.5, -2.5), (-0.15, 1, 0.05), {"arm_r": (-165, 0, 20), "fore_r": (-20, 0, 0)}, facing=FLAT, body=body)
    pump = wield((-9.0, 29.5, -4.5), (-0.2, 1, -0.1), up, facing=FLAT, near=up["spanner"], body=body)
    up_l = left_to((8.5, 31.5, -2.5), {"arm_l": (-165, 0, -20), "fore_l": (-20, 0, 0)}, body=body)
    pump_l = left_to((9.0, 29.5, -4.5), up_l, body=body)
    legs, drop = crouch(1.5)
    tuck = {"leg_r": (-20, 0, 8), "shin_r": (30, 0, 0), "leg_l": (-16, 0, -8), "shin_l": (26, 0, 0)}
    framed(tr, REST_RS, [(0.6, mix(REST_RS, up, 0.3)), (0.85, up), (1.25, up), (1.45, pump), (1.65, up), (1.85, pump), (2.05, up), (2.8, REST_RS)])
    framed(tr, REST_L, [(0.6, mix(REST_L, up_l, 0.3)), (0.85, up_l), (1.25, up_l), (1.45, pump_l), (1.65, up_l), (1.85, pump_l), (2.05, up_l), (2.8, REST_L)])
    framed(tr, STAND_LEGS, [(0.55, legs), (0.8, STAND_LEGS), (0.92, tuck), (1.05, STAND_LEGS), (1.15, legs), (1.35, STAND_LEGS)])
    shifts(tr, "root", [(0.55, drop), (0.8, (0, 0.4, 0)), (0.92, (0, 2.4, 0)), (1.05, (0, 0, 0)), (1.15, drop), (1.35, (0, 0, 0))])
    shifts(tr, "hat", [(0.92, (0, 0, 0)), (1.0, (0, 1.6, 0)), (1.12, (0, 0, 0)), (1.2, (0, 0.5, 0)), (1.3, (0, 0, 0))])
    framed(tr, {"body": BODY}, [(0.55, {"body": (6, 0, 0)}), (0.85, {"body": body}), (2.05, {"body": body}), (2.75, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.55, {"head": (6, 0, 0)}), (0.85, {"head": (-14, 0, 0)}), (1.45, {"head": (-10, 0, 6)}), (1.85, {"head": (-10, 0, -6)}),
                                (2.2, {"head": (-6, 0, 0)}), (2.75, {"head": HEAD})])
    for bone, t0, rise, drift in (("steam1", 0.95, 14, (2, 0, 1)), ("steam2", 1.15, 12, (-2, 0, 2)), ("steam3", 1.4, 15, (3, 0, 2))):
        puff(tr, bone, t0, t0 + 1.1, steam_path(rise, drift), sizes=(0.5, 1.8, 2.3, 0.3))
    tr.show("eyes", [(0, None), (0.5, "eyes_shut"), (0.85, "eyes_happy"), (2.4, None)] + blinks([2.6]))
    tr.show("mouth", [(0, None), (0.55, "mouth_pout"), (0.85, "mouth_wide"), (1.4, "mouth_grin"), (2.5, "mouth_smile"), (2.9, None)])
    return shortest(tr)


def clap():
    """He claps, as a man with a spanner in one fist claps: fist on fist, four times, the boiler puffing along with every one."""
    tr = new(3.2)
    meet_ = (0.0, 20.5, -6.5)
    r_in = wield(add(meet_, (-1.6, 0, 0)), (-0.9, 1, 0.2), {"arm_r": (-60, 0, -10), "fore_r": (-80, 0, 0)}, facing=FLAT)     # leaning out, clear of his face
    r_out = wield(add(meet_, (-5.5, 0.5, 0.5)), (-1.0, 1, 0.2), r_in, facing=FLAT, near=r_in["spanner"])
    l_in = left_to(add(meet_, (1.6, 0, 0)), {"arm_l": (-60, 0, 10), "fore_l": (-80, 0, 0)})
    l_out = left_to(add(meet_, (6.0, 0.5, 0.5)), l_in)
    rows_r, rows_l, head, body = [(0.75, r_out)], [(0.75, l_out)], [(0.75, {"head": (-4, -2, 2)})], [(0.75, {"body": (-4, 0, 0)})]
    for i, t in enumerate((0.95, 1.3, 1.65, 2.0)):
        rows_r += [(t, r_in), (round(t + 0.17, 2), r_out)]
        rows_l += [(t, l_in), (round(t + 0.17, 2), l_out)]
        head += [(t, {"head": (4, -2, (-1) ** i * 6)}), (round(t + 0.17, 2), {"head": (-2, -2, (-1) ** i * 6)})]
        body += [(t, {"body": (0, 0, 0)}), (round(t + 0.17, 2), {"body": (-4, 0, 0)})]
        puff(tr, "steam%d" % (i + 1), t + 0.02, t + 0.72, steam_path(6 + 2 * i, ((-1) ** i * 2, 0, 1)), sizes=(0.3, 1.0, 1.3, 0.1))
    framed(tr, REST_RS, rows_r + [(2.85, REST_RS)])
    framed(tr, REST_L, rows_l + [(2.85, REST_L)])
    framed(tr, {"head": HEAD}, head + [(2.85, {"head": HEAD})])
    framed(tr, {"body": BODY}, body + [(2.85, {"body": BODY})])
    tr.show("eyes", [(0, None), (0.7, "eyes_happy"), (2.5, None)])
    tr.show("mouth", [(0, None), (0.7, "mouth_grin"), (2.4, "mouth_smile"), (2.75, None)])
    return shortest(tr)


def surprise():
    """Already?! He starts back, the goggles drop onto his nose; he pushes them up, looks again, and laughs: well I never."""
    tr = new(4.3)
    jolt = (-11, 0, 0)
    r_jolt = {"arm_r": (-40, 0, 26), "fore_r": (-70, 0, 0), "spanner": (0, 0, 0)}
    l_jolt = {"arm_l": (-20, 0, -60), "fore_l": (-40, 0, 40)}
    head = (6, 0, 0)                             # bowed to the hand that pushes the goggles up
    edge = at(pose(head=head, body=(-6, 0, 0)), "goggles", (2.2, 30.2, -6.7))
    push = left_to(edge, {"arm_l": (-150, 0, -10), "fore_l": (-40, 0, 0)}, head=head, body=(-6, 0, 0))
    framed(tr, REST_RS, [(0.5, r_jolt), (1.0, r_jolt), (1.5, REST_RS)])
    framed(tr, REST_L, [(0.5, l_jolt), (1.1, l_jolt), (1.75, push), (1.9, push), (2.05, {**push, "arm_l": add(push["arm_l"], (-10, 0, 0))}), (2.6, REST_L)])
    framed(tr, {"body": BODY}, [(0.5, {"body": jolt}), (1.1, {"body": (-8, 0, 0)}), (1.75, {"body": (-6, 0, 0)}), (2.3, {"body": (4, 0, 0)}),
                                (2.6, {"body": (-4, 0, 0)}), (2.85, {"body": (2, 0, 0)}), (3.1, {"body": (-3, 0, 0)}), (3.8, {"body": BODY})])
    shifts(tr, "root", [(0.4, (0, 0, 0)), (0.5, (0, 0.8, 0.6)), (0.65, (0, 0, 1.2)), (2.2, (0, 0, 1.2)), (2.6, (0, 0, 0))])
    framed(tr, {"head": HEAD}, [(0.5, {"head": (-14, 0, 0)}), (1.1, {"head": (-10, 0, 0)}), (1.6, {"head": head}), (1.95, {"head": head}), (2.3, {"head": (10, 0, 0)}),
                                (2.6, {"head": (-8, 0, 6)}), (2.85, {"head": (-4, 0, -6)}), (3.1, {"head": (-8, 0, 6)}), (3.8, {"head": HEAD})])
    goggles_down(tr, 0.52, 1.95)
    tr.show("eyes", [(0, None), (0.42, "eyes_wide"), (2.2, None), (2.3, "eyes_wide"), (2.55, "eyes_happy"), (3.55, None)])
    tr.show("mouth", [(0, None), (0.42, "mouth_wide"), (1.2, "mouth_o"), (2.3, "mouth_o"), (2.55, "mouth_grin"), (3.6, None)])
    return shortest(tr)


def inspect():
    """Goggles down, he bends to what you brought and turns it over with a critical 'hm'; goggles up, and a broad thumb up."""
    tr = new(4.7)
    bend = (7, 0, 0)                             # not so far that the cap hides his face from whoever brought it
    look = (9, 0, 0)
    tip = (12, -4, 3)                            # the head bowed to the hand: his arm is short and the goggles sit high on the cap
    edge = at(pose(head=tip), "goggles", (2.2, 33.6, -6.4))
    pull = left_to(edge, {"arm_l": (-150, 0, -10), "fore_l": (-40, 0, 0)}, head=tip)
    lower = left_to(at(pose(head=tip), "goggles", (2.2, 30.2, -6.7)), pull, head=tip)
    edge2 = at(pose(head=(-6, 0, 0), body=(-2, 0, 0)), "goggles", (2.2, 30.2, -6.7))
    push = left_to(edge2, pull, head=(-6, 0, 0), body=(-2, 0, 0))
    thumb = left_to((10.0, 26.0, -7.0), {"arm_l": (-90, 0, -30), "fore_l": (-60, 0, 0)}, body=(0, -6, 0))
    thumb = {**thumb, "hand_l": aim(pose(body=(0, -6, 0), **thumb), "hand_l", (0, 0, -1), (0, 1, -0.15))}
    flat = {"hand_l": (0, 0, 0)}
    framed(tr, {**REST_L, **flat}, [(0.6, {**pull, **flat}), (0.72, {**pull, **flat}), (0.9, {**lower, **flat}), (1.05, {**lower, **flat}), (1.4, {**REST_L, **flat}),
                                    (2.5, {**REST_L, **flat}), (2.95, {**push, **flat}), (3.05, {**push, **flat}), (3.2, {**push, "arm_l": add(push["arm_l"], (-10, 0, 0)), **flat}),
                                    (3.55, thumb), (3.65, {**thumb, "arm_l": add(thumb["arm_l"], (-6, 0, 0))}), (3.75, thumb), (4.0, thumb), (4.4, {**REST_L, **flat})])
    show(tr, "thumb", (3.35, 4.2))
    tr.size("hand_l", 0, 1.4)
    tr.move("goggles", 0, 0, 0, 0)
    tr.key("goggles", 0, 0, 0, 0)
    for t, dy, dz, nod in ((STILL, 0, 0, 0), (0.72, 0, 0, 0), (0.9, -3.6, 0.3, 4), (1.0, -3.3, 0.3, 2), (1.05, -3.45, 0.3, 3), (3.05, -3.45, 0.3, 3),
                           (3.18, 0.5, 0, -4), (3.3, 0, 0, 0), (tr.seconds - STILL, 0, 0, 0), (tr.seconds, 0, 0, 0)):
        tr.move("goggles", t, 0, dy, dz)
        tr.key("goggles", t, nod, 0, 0)
    framed(tr, {"body": BODY}, [(0.7, {"body": (-2, 0, 0)}), (1.4, {"body": BODY}), (1.75, {"body": bend}), (2.55, {"body": bend}), (2.9, {"body": (-2, 0, 0)}),
                                (3.55, {"body": (0, -6, 0)}), (4.0, {"body": (0, -6, 0)}), (4.4, {"body": BODY})])
    shifts(tr, "root", [(1.4, (0, 0, 0)), (1.75, (0, 0, -1.2)), (2.55, (0, 0, -1.2)), (2.9, (0, 0, 0))])
    framed(tr, {"head": HEAD}, [(0.6, {"head": tip}), (1.05, {"head": tip}), (1.75, {"head": look}), (2.0, {"head": (9, 12, 10)}),
                                (2.25, {"head": (9, -12, -10)}), (2.55, {"head": look}), (2.95, {"head": (-6, 0, 0)}), (3.3, {"head": (-8, 0, 2)}),
                                (3.6, {"head": (-2, 0, 8)}), (4.0, {"head": (0, 0, 6)}), (4.4, {"head": HEAD})])
    tr.show("eyes2", [(0, None), (3.55, "eyes_wink"), (3.95, None)])
    tr.show("eyes", [(0, None), (0.55, "eyes_half"), (0.85, "eyes_shut"), (1.0, None), (3.15, "eyes_shut"), (3.3, "eyes_happy"), (3.55, None), (3.95, "eyes_happy"),
                     (4.25, None)])
    tr.show("mouth", [(0, None), (0.6, "mouth_pout"), (1.05, None), (1.75, "mouth_pout"), (2.55, "mouth_o"), (2.9, None), (3.3, "mouth_grin"), (4.3, None)])
    return shortest(tr)


def jig():
    """A little dance of joy: knee up, knee up, his boots stamping the snow, the spanner waved high and the cap bobbing."""
    tr = new(3.5)
    # knees up and out to the side, where the apron does not hide them
    knee_r = {"leg_r": (-45, 0, 30), "shin_r": (70, 0, 0), "leg_l": (0, 0, -4), "shin_l": (0, 0, 0)}
    knee_l = {"leg_r": (0, 0, 4), "shin_r": (0, 0, 0), "leg_l": (-45, 0, -30), "shin_l": (70, 0, 0)}
    high = wield((-10.0, 30.0, -4.0), (-0.35, 1, 0.0), {"arm_r": (-150, 0, 30), "fore_r": (-40, 0, 0)}, facing=FLAT)
    wave_r = wield((-12.0, 29.5, -3.5), (-0.6, 1, 0.0), high, facing=FLAT, near=high["spanner"])
    elbow_l = {"arm_l": (-30, 0, -50), "fore_l": (-90, 0, 40)}
    elbow_l2 = {"arm_l": (-45, 0, -40), "fore_l": (-100, 0, 40)}
    legs, rows_r, rows_l, body, head, root, hat = [(0.65, STAND_LEGS)], [(0.65, high)], [(0.65, elbow_l)], [], [], [], []
    for i, t in enumerate((0.8, 1.15, 1.5, 1.85, 2.2)):
        legs += [(t, knee_r if i % 2 == 0 else knee_l), (round(t + 0.17, 2), STAND_LEGS)]
        rows_r.append((t, wave_r if i % 2 == 0 else high))
        rows_l.append((t, elbow_l2 if i % 2 == 0 else elbow_l))
        side = 1 if i % 2 == 0 else -1
        body += [(t, {"body": (-4, 8 * side, -7 * side)})]
        head += [(t, {"head": (-6, -4 * side, 8 * side)})]
        root += [(t, (0.6 * side, 0.6, 0)), (round(t + 0.17, 2), (0.3 * side, -0.3, 0))]
        hat += [(round(t + 0.17, 2), (0, 0.8, 0)), (round(t + 0.27, 2), (0, 0, 0))]
    framed(tr, STAND_LEGS, legs + [(2.6, STAND_LEGS)])
    framed(tr, REST_RS, rows_r + [(2.45, high), (3.1, REST_RS)])
    framed(tr, REST_L, rows_l + [(2.45, elbow_l), (3.1, REST_L)])
    framed(tr, {"body": BODY}, [(0.65, {"body": (-4, 0, 0)})] + body + [(2.6, {"body": (-4, 0, 0)}), (3.1, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.65, {"head": (-6, 0, 0)})] + head + [(2.6, {"head": (-4, 0, 4)}), (3.1, {"head": HEAD})])
    shifts(tr, "root", [(0.65, (0, 0, 0))] + root + [(2.65, (0, 0, 0))])
    shifts(tr, "hat", [(0.8, (0, 0, 0))] + hat + [(2.6, (0, 0, 0))])
    tr.show("eyes", [(0, None), (0.6, "eyes_happy"), (2.9, None)])
    tr.show("mouth", [(0, None), (0.6, "mouth_grin"), (1.5, "mouth_wide"), (1.85, "mouth_grin"), (2.75, "mouth_smile"), (3.0, None)])
    return shortest(tr)


def moved():
    """It touches him: a sniff, a sleeve to the corner of his eye, a big man pretending it was the steam; then chest out, proud of you."""
    tr = new(4.2)
    head = (6, 10, 6)
    eye = at(pose(head=head), "head", (2.0, 28.5, -5.0))
    wipe_a = left_to(add(eye, (2.2, -1.2, -1.6)), {"arm_l": (-100, 0, 10), "fore_l": (-120, 0, 0)}, head=head)
    wipe_b = left_to(add(eye, (3.4, -0.4, -1.4)), wipe_a, head=head)
    framed(tr, REST_L, [(1.05, REST_L), (1.45, wipe_a), (1.65, wipe_b), (1.85, wipe_a), (2.05, wipe_b), (2.5, REST_L)])
    framed(tr, {"head": HEAD}, [(0.6, {"head": (-6, -4, 3)}), (0.7, {"head": (-2, -4, 3)}), (0.8, {"head": (-7, -4, 3)}), (1.1, {"head": (4, 6, 4)}),
                                (1.45, {"head": head}), (2.05, {"head": head}), (2.45, {"head": (-6, 0, 0)}), (2.75, {"head": (8, 0, 0)}), (3.05, {"head": (-4, 0, 4)}),
                                (3.7, {"head": HEAD})])
    framed(tr, {"body": BODY}, [(0.6, {"body": (-5, 0, 0)}), (0.8, {"body": (-6, 0, 0)}), (1.45, {"body": (2, 6, 0)}), (2.05, {"body": (2, 6, 0)}),
                                (2.45, {"body": (-9, 0, 0)}), (3.2, {"body": (-8, 0, 0)}), (3.7, {"body": BODY})])
    for bone in ("arm_r", "arm_l"):
        shifts(tr, bone, [(0.55, (0, 0, 0)), (0.7, (0, 0.6, 0)), (0.85, (0, 0, 0)), (2.3, (0, 0, 0)), (2.5, (0, 0.6, 0)), (3.2, (0, 0.6, 0)), (3.6, (0, 0, 0))])
    breath(tr, "breath1", 0.62, 1.3, out=2.5, rise=0.5, sizes=(0.2, 0.7, 0.9, 0.1))
    puff(tr, "steam1", 2.45, 3.4, steam_path(9, (1, 0, 1)), sizes=(0.4, 1.3, 1.7, 0.2))
    tr.show("eyes", [(0, None), (0.5, "eyes_half"), (1.1, "eyes_shut"), (2.3, "eyes_half"), (2.5, "eyes_happy"), (3.4, None)])
    tr.show("mouth", [(0, None), (0.5, "mouth_pout"), (2.3, None), (2.5, "mouth_grin"), (3.4, "mouth_smile"), (3.75, None)])
    return shortest(tr)


# ------------------------------------------------------------------------------------------
# refuse: not yet


def shake():
    """A slow shake of the head, lips pushed out; the boiler goes 'pfft' with him."""
    tr = new(2.7)
    framed(tr, {"head": HEAD}, [(0.6, {"head": (2, -26, 3)}), (0.95, {"head": (2, 16, 3)}), (1.3, {"head": (2, -22, 3)}), (1.65, {"head": (2, 12, 3)}),
                                (1.95, {"head": (4, -6, 3)})])
    framed(tr, {"body": BODY}, [(0.6, {"body": (-3, -5, 0)}), (0.95, {"body": (-3, 4, 0)}), (1.3, {"body": (-3, -4, 0)}), (1.65, {"body": (-3, 3, 0)}),
                                (2.0, {"body": BODY})])
    puff(tr, "steam1", 1.0, 1.8, steam_path(4, (2, 0, 1)), sizes=(0.3, 0.8, 0.9, 0.1))
    breath(tr, "breath1", 1.0, 1.6, out=2.5, rise=0.3, sizes=(0.2, 0.6, 0.7, 0.1))
    tr.show("eyes", [(0, None), (0.5, "eyes_half"), (2.1, None)] + blinks([2.2]))
    tr.show("mouth", [(0, None), (0.5, "mouth_pout"), (2.15, None)])
    return shortest(tr)


def wag():
    """The spanner held up beside his face and wagged like a finger: no, no, no."""
    tr = new(2.5)
    a = wield((-8.5, 21.0, -7.0), (0.05, 1, 0.0), {"arm_r": (-60, 0, 20), "fore_r": (-90, 0, 0)}, facing=FLAT)        # upright, and no further in:
    b = wield((-9.0, 21.0, -7.0), (-0.75, 1, 0.0), a, facing=FLAT, near=a["spanner"])                                # it must not hide his face
    framed(tr, REST_RS, [(0.7, a), (0.88, b), (1.06, a), (1.24, b), (1.42, a), (1.6, b), (2.15, REST_RS)])
    framed(tr, {"head": HEAD}, [(0.7, {"head": (-4, 0, -6)}), (1.06, {"head": (-4, 0, 6)}), (1.42, {"head": (-4, 0, -6)}), (1.75, {"head": (-2, 0, 4)}),
                                (2.15, {"head": HEAD})])
    framed(tr, {"body": BODY}, [(0.7, {"body": (-5, 0, 0)}), (1.6, {"body": (-5, 0, 0)}), (2.15, {"body": BODY})])
    tr.show("eyes", [(0, None), (0.6, "eyes_half"), (1.9, None)])
    tr.show("mouth", [(0, None), (0.6, "mouth_pout"), (1.95, None)])
    return shortest(tr)


def huff():
    """Hmph: he turns his back on you, nose in the air, and the boiler too; peeks round with one eye to see if you are
    still there; and turns back, not one bit softer."""
    tr = new(3.7)
    away = -70                                     # turned to his right: you see his side, the boiler on his back, the pipe
    framed(tr, {"root": (0, 0, 0)}, [(0.55, {"root": (0, 8, 0)}), (1.0, {"root": (0, away, 0)}), (2.55, {"root": (0, away, 0)}), (3.1, {"root": (0, -4, 0)})])
    shifts(tr, "root", [(0.6, (0, 0, 0)), (0.75, (0, 0.8, 0)), (0.95, (0, 0, 0)), (2.65, (0, 0, 0)), (2.8, (0, 0.6, 0)), (2.95, (0, 0, 0))])
    framed(tr, {"head": HEAD}, [(0.6, {"head": (-4, 0, 0)}), (1.05, {"head": (-14, -6, 6)}), (1.6, {"head": (-14, -6, 6)}), (1.85, {"head": (-6, 46, 2)}),
                                (2.25, {"head": (-6, 48, 4)}), (2.4, {"head": (-14, -6, 6)}), (2.6, {"head": (-14, -6, 6)}), (3.15, {"head": (-8, -2, 3)})])
    framed(tr, {"body": BODY}, [(0.6, {"body": (-4, 0, 0)}), (1.05, {"body": (-6, 0, 0)}), (2.6, {"body": (-6, 0, 0)}), (3.15, {"body": BODY})])
    for bone in ("arm_r", "arm_l"):
        shifts(tr, bone, [(0.95, (0, 0, 0)), (1.1, (0, 1.0, 0)), (2.5, (0, 1.0, 0)), (2.75, (0, 0, 0))])
    puff(tr, "steam1", 1.1, 1.9, steam_path(5, (2, 0, 1)), sizes=(0.3, 0.9, 1.1, 0.1))
    tr.show("eyes2", [(0, None), (1.9, "eyes_wink"), (2.35, None)])
    tr.show("eyes", [(0, None), (0.6, "eyes_half"), (1.0, "eyes_shut"), (1.9, None), (2.35, "eyes_shut"), (2.9, "eyes_half"), (3.2, None)])
    tr.show("mouth", [(0, None), (0.6, "mouth_pout"), (3.25, None)])
    return shortest(tr)


def watch():
    """His pocket watch held out at his side, its face to you, and tapped twice with the spanner: not yet, it is not time yet."""
    tr = new(3.9)
    body = (2, 6, 0)
    dig = pocket()
    out = left_to((9.5, 22.0, -6.5), {"arm_l": (-70, 0, -30), "fore_l": (-60, 0, 0)}, body=body)          # at his side, clear of his face
    out = {**out, "hand_l": hold_up(pose(body=body, **out), DOWN, DOWN, FRONT, FRONT)}
    dial = at(pose(body=body, **out), "hand_l", (FIST_L[0], FIST_L[1] - 2.2 * 1.8, FIST_L[2] - 0.6 * 1.8))
    fist = (-5.0, 16.5, -9.0)                    # low before his belly: the spanner reaches across, under his chin
    tap = wield(fist, np.subtract(add(dial, (0, 0, -0.9)), fist), {"arm_r": (-50, 0, -10), "fore_r": (-70, 0, 0)}, facing=UP, body=body)
    tap_up = wield(fist, np.subtract(add(dial, (0, 4.0, -1.5)), fist), tap, facing=UP, near=tap["spanner"], body=body)
    down = wield((-8.0, 15.5, -6.5), (-0.4, -1, -0.5), {"arm_r": (-20, 0, 10), "fore_r": (-40, 0, 0)}, facing=FRONT, body=body)   # down past his side, not across his face
    flat = {"hand_l": (0, 0, 0)}
    framed(tr, {**REST_L, **flat}, [(0.65, {**dig, **flat}), (0.8, {**dig, **flat}), (1.3, out), (2.75, out), (3.05, {**dig, **flat}), (3.15, {**dig, **flat}),
                                    (3.55, {**REST_L, **flat})])
    show(tr, "watch", (0.75, 3.1))
    tr.size("hand_l", 0, 1.8)                    # a watch a size larger than life, to be read from where you stand
    framed(tr, REST_RS, [(0.95, REST_RS), (1.3, down), (1.62, tap_up), (1.72, tap), (1.9, tap_up), (2.02, tap), (2.15, tap_up), (2.45, down), (2.8, REST_RS)])
    framed(tr, {"body": BODY}, [(1.3, {"body": body}), (2.75, {"body": body}), (3.3, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.7, {"head": (14, 4, 0)}), (1.3, {"head": (10, 20, 0)}), (1.72, {"head": (12, 20, 0)}), (2.2, {"head": (-2, 0, 4)}),
                                (2.45, {"head": (-2, -14, 4)}), (2.65, {"head": (-2, 10, 4)}), (2.85, {"head": (-2, -4, 4)}), (3.4, {"head": HEAD})])
    tr.show("eyes", [(0, None), (0.6, "eyes_half"), (1.1, None), (1.3, "eyes_right"), (2.15, "eyes_half"), (3.2, None)])
    tr.show("mouth", [(0, None), (1.6, "mouth_pout"), (2.15, "mouth_o"), (2.45, "mouth_pout"), (3.2, None)])
    return shortest(tr)


def palm():
    """His left hand held out to you, waiting for the parts; he looks at it, empty, and back at you, brows up: well?"""
    tr = new(3.3)
    out = left_to((7.0, 20.0, -9.0), {"arm_l": (-70, 0, -10), "fore_l": (-30, 0, 0)}, body=(4, -6, 0))
    bob = left_to((7.0, 21.0, -9.5), out, body=(4, -6, 0))
    framed(tr, REST_L, [(0.75, out), (0.9, bob), (1.05, out), (1.2, bob), (1.35, out), (2.4, out), (2.95, REST_L)])
    framed(tr, {"body": BODY}, [(0.75, {"body": (4, -6, 0)}), (2.4, {"body": (4, -6, 0)}), (2.9, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.75, {"head": (-6, 0, 6)}), (1.35, {"head": (-6, 0, 6)}), (1.65, {"head": (13, 8, 0)}), (1.95, {"head": (13, 8, 0)}),
                                (2.2, {"head": (-8, 0, -6)}), (2.6, {"head": (-6, 0, -8)}), (2.95, {"head": HEAD})])
    for bone in ("arm_r", "arm_l"):
        shifts(tr, bone, [(2.15, (0, 0, 0)), (2.3, (0, 1.2, 0)), (2.6, (0, 1.2, 0)), (2.8, (0, 0, 0))])
    tr.show("eyes", [(0, None), (0.7, "eyes_wide"), (1.4, None), (1.65, "eyes_half"), (2.05, None), (2.2, "eyes_wide"), (2.75, None)])
    tr.show("mouth", [(0, None), (0.7, "mouth_smile"), (1.4, None), (1.65, "mouth_pout"), (2.8, None)])
    return shortest(tr)


def cross():
    """The spanner and his left forearm crossed before his chest, an X like on a closed gate: shut, nothing doing."""
    tr = new(3.1)
    body = (2, 0, 0)
    x_r = wield((-4.5, 17.5, -7.5), (1, 0.5, -0.1), {"arm_r": (-60, 0, -10), "fore_r": (-80, 0, 0)}, facing=FLAT, body=body)     # under his chin
    x_l = {"arm_l": (-55, 0, 25), "fore_l": (-95, 0, 0)}
    framed(tr, REST_RS, [(0.75, x_r), (0.9, wield((-4.5, 18.0, -8.2), (1, 0.5, -0.1), x_r, facing=FLAT, near=x_r["spanner"], body=(5, 0, 0))), (1.05, x_r),
                         (2.2, x_r), (2.75, REST_RS)])
    framed(tr, REST_L, [(0.75, x_l), (2.2, x_l), (2.75, REST_L)])
    framed(tr, {"body": BODY}, [(0.75, {"body": body}), (0.9, {"body": (5, 0, 0)}), (1.05, {"body": body}), (2.2, {"body": body}), (2.7, {"body": BODY})])
    framed(tr, {"head": HEAD}, [(0.75, {"head": (-4, 0, 0)}), (0.9, {"head": (6, 0, 0)}), (1.2, {"head": (0, -18, 2)}), (1.55, {"head": (0, 16, 2)}),
                                (1.9, {"head": (0, -10, 2)}), (2.2, {"head": (-2, 0, 2)}), (2.7, {"head": HEAD})])
    tr.show("eyes", [(0, None), (0.7, "eyes_half"), (2.3, None)])
    tr.show("mouth", [(0, None), (0.7, "mouth_pout"), (2.35, None)])
    return shortest(tr)
