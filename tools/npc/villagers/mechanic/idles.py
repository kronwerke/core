"""What the mechanic does now and then when nobody asks him anything: the small moments.

Every function builds one movement as anim.Tracks; __init__.py lists them in ACTS with their
class and weight. A bone a movement does not touch stays as he stands (villagers.act).
"""
import math

import numpy as np

from .moves import (ARM_L, ARM_R, BODY, FIST_L, FIST_R, HEAD, JAWS, MOUTH, REST_L, REST_R, STAND, add, at, blinks, body_at, crouch, follow, key, keys,
                    left_to, mix, new, point_spanner, pose, puff, reach, right_to, settle, show, steam_path, wield)


def twirl():
    """He spins the spanner forward in his fist like a gunslinger, back again, and blows the smoke off its jaws."""
    tr = new(5.2)
    cocked = {"arm_r": (-30, 0, 14), "fore_r": (-70, 0, 0)}
    flick = {"arm_r": (-26, 0, 12), "fore_r": (-92, 0, 0)}
    w = at(pose(), "head", MOUTH)
    blow = right_to(add(w, (-1.6, -1.8, -3.0)), {"arm_r": (-30, 0, 30), "fore_r": (-100, 0, 0)}, point=JAWS, bone="spanner")
    keys(tr, [(0, REST_R), (0.35, REST_R), (0.75, cocked),
              (1.0, flick), (1.25, cocked), (1.45, flick), (1.7, REST_R),
              (2.15, cocked), (2.4, flick), (2.65, cocked), (2.95, REST_R),
              (3.35, blow), (3.95, blow), (4.55, REST_R), (tr.seconds, REST_R)])
    spin = [(0, 0), (0.35, 0), (0.75, -30), (1.45, 372), (1.62, 352), (1.8, 360), (2.15, 384), (2.7, -14), (2.85, 4), (3.0, 0), (tr.seconds, 0)]
    for t, a in spin:
        tr.key("spanner", t, a, 0, 0)                     # about the axis across his fist: end over end, forward
    w2 = body_at(tr, 3.6, add(at(tr.at(3.6), "spanner", JAWS), (0, 1.0, 0)))
    puff(tr, "steam1", 3.55, 4.5, [tuple(w2), tuple(add(w2, (0.6, 2.5, 0))), tuple(add(w2, (1.2, 5.0, 0.5)))], sizes=(0.2, 0.7, 0.9, 0.1))
    keys(tr, [(0, {"head": HEAD}), (0.3, {"head": (6, -22, 2)}), (1.0, {"head": (8, -26, 4)}), (1.8, {"head": (4, -18, 0)}), (2.9, {"head": (6, -22, 2)}),
              (3.35, {"head": (4, -10, -4)}), (3.95, {"head": (4, -10, -4)}), (4.4, {"head": (-2, 4, 6)}), (4.9, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, {"body": BODY}), (0.75, {"body": (-1, -6, 0)}), (1.45, {"body": (-4, -4, 0)}), (2.9, {"body": (-3, -4, 0)}), (3.4, {"body": (0, -6, 0)}),
              (4.0, {"body": (0, -6, 0)}), (4.5, {"body": (-5, 2, 0)}), (5.0, {"body": BODY}), (tr.seconds, {"body": BODY})])
    tr.show("eyes2", [(0, None), (4.35, "eyes_wink"), (4.8, None)])
    tr.show("eyes", [(0, None), (0.25, "eyes_left"), (1.0, "eyes_wide"), (1.25, "eyes_left"), (3.1, None)] + blinks([3.15]) + [(3.35, "eyes_half"), (4.0, None), (4.35, None), (4.8, None)])
    tr.show("mouth", [(0, None), (0.6, "mouth_smile"), (1.4, "mouth_grin"), (1.9, "mouth_smile"), (3.45, "mouth_o"), (3.95, None), (4.3, "mouth_smile"), (4.95, None)])
    return tr


def polish():
    """He breathes on the spanner's jaws, rubs them with the rag from his pocket and holds it up: it gleams."""
    tr = new(6.6)
    body = (2, 8, 0)
    hold = wield((-3.5, 17.5, -5.5), (0.92, 0.36, -0.1), {"arm_r": (-30, 0, 20), "fore_r": (-70, 0, 0)}, body=body)
    jaws = at(pose(body=body, **hold), "spanner", JAWS)
    pocket = at(pose(body=(0, -4, 0)), "body", (1.0, 12.6, -5.4))
    dig = left_to(pocket, {"arm_l": (-10, 0, -10), "fore_l": (-40, 0, 0)}, body=(0, -4, 0))
    rub = [left_to(add(jaws, (0.4 + 1.1 * math.cos(a), 1.2 + 1.1 * math.sin(a), -1.6)), {"arm_l": (-70, 0, 10), "fore_l": (-60, 0, 0)}, body=body, **hold)
           for a in (0, 1.6, 3.2, 4.8)]
    up = wield((-9, 30, -3), (-0.15, 1, 0.05), {"arm_r": (-110, 0, 10), "fore_r": (-60, 0, 0)}, body=(-7, 4, 0))
    rest_r = {**REST_R, "spanner": (0, 0, 0)}
    keys(tr, [(0, rest_r), (0.5, rest_r), (1.25, hold), (3.45, hold), (3.75, mix(hold, up, 0.4)), (4.1, up), (4.9, up),
              (5.6, rest_r), (tr.seconds, rest_r)])
    rows_l = [(0, REST_L), (0.3, REST_L), (0.75, dig), (0.95, dig), (1.35, {"arm_l": (-45, 0, 0), "fore_l": (-60, 0, 0)}), (1.95, rub[0])]
    t = 1.95
    for i in range(7):                                                   # round and round
        t += 0.19
        rows_l.append((round(t, 2), rub[(i + 1) % 4]))
    rows_l += [(3.6, {"arm_l": (-30, 0, -6), "fore_l": (-50, 0, 0)}), (5.0, {"arm_l": (-20, 0, -6), "fore_l": (-40, 0, 0)}), (5.3, dig), (5.45, dig),
               (6.0, REST_L), (tr.seconds, REST_L)]
    keys(tr, rows_l)
    show(tr, "rag", (0.9, 5.4))
    keys(tr, [(0, {"body": BODY}), (0.75, {"body": (0, -4, 0)}), (1.3, {"body": body}), (3.45, {"body": body}), (4.1, {"body": (-7, 4, 0)}),
              (4.9, {"body": (-7, 4, 0)}), (5.7, {"body": BODY}), (tr.seconds, {"body": BODY})])
    look = (14, 24, 4)
    keys(tr, [(0, {"head": HEAD}), (0.6, {"head": (18, 6, 0)}), (1.1, {"head": (14, 4, 0)}), (1.45, look), (1.6, {"head": (16, 32, 4)}),
              (3.4, {"head": (12, 30, 4)}), (4.15, {"head": (-24, -10, -6)}), (4.9, {"head": (-22, -12, -8)}), (5.5, {"head": (0, 0, 4)}),
              (6.0, {"head": HEAD}), (tr.seconds, {"head": HEAD})] if False else
         [(0, {"head": HEAD}), (0.6, {"head": (18, 6, 0)}), (1.1, {"head": (14, 4, 0)}), (1.45, {"head": look}), (1.6, {"head": (16, 32, 4)}),
          (3.4, {"head": look}), (4.15, {"head": (-24, -10, -6)}), (4.9, {"head": (-22, -12, -8)}), (5.5, {"head": (0, 0, 4)}),
          (6.0, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    m0 = body_at(tr, 1.55, at(tr.at(1.55), "head", MOUTH))
    toward = body_at(tr, 1.55, jaws) - m0
    puff(tr, "steam1", 1.5, 2.1, [tuple(m0), tuple(m0 + toward * 0.5), tuple(m0 + toward * 0.8 + np.array([0, 1.0, 0]))], sizes=(0.15, 0.55, 0.7, 0.1))
    tr.key("glint", 0, 0, 0, 0)
    for t_, s_, a_ in ((4.2, 0.0, 0), (4.34, 2.4, 30), (4.5, 1.2, 50), (4.62, 1.9, 70), (4.85, 0.0, 90)):
        tr.size("glint", t_, s_)
        tr.key("glint", t_, 0, a_, a_ * 0.5)
    tr.size("glint", tr.seconds, 0.0)
    show(tr, "glint", (4.2, 4.85))
    tr.show("eyes", [(0, None), (0.55, "eyes_half"), (1.1, None), (1.5, "eyes_half"), (2.0, None), (2.2, "eyes_right"), (3.4, None)] + blinks([3.55]) +
            [(4.1, "eyes_wide"), (4.4, "eyes_happy"), (5.4, None)] + blinks([6.0]))
    tr.show("mouth", [(0, None), (1.45, "mouth_wide"), (1.9, "mouth_pout"), (3.4, None), (4.15, "mouth_o"), (4.4, "mouth_grin"), (5.4, "mouth_smile"), (6.0, None)])
    return tr


def knock_pipe():
    """He knocks on the boiler's pipe like a doctor on a chest and listens; a feeble puff; a proper knock; a proper puff."""
    tr = new(5.8)
    near = {"arm_l": (-120, 0, -40), "fore_l": (-80, 0, 0)}
    knock = left_to((6.3, 30.5, 1.0), {"arm_l": (-60, 0, -60), "fore_l": (-100, 0, 0)})
    off = left_to((6.6, 30.5, -1.2), knock)
    wind = left_to((7.4, 31.5, -3.5), knock)
    keys(tr, [(0, REST_L), (0.3, REST_L), (0.75, near), (0.95, off), (1.08, knock), (1.22, off), (1.35, knock), (1.5, off), (2.5, off),
              (2.85, wind), (3.0, knock), (3.25, off), (3.55, knock), (3.75, off), (3.95, knock), (4.15, off),
              (4.8, {"arm_l": (-20, 0, -50), "fore_l": (-40, 0, 60)}), (5.3, REST_L), (tr.seconds, REST_L)])
    keys(tr, [(0, {"head": HEAD}), (0.6, {"head": (2, 20, 0)}), (1.0, {"head": (4, 30, 18)}), (1.6, {"head": (6, 34, 22)}), (2.3, {"head": (6, 30, 20)}),
              (2.5, {"head": (2, 16, 4)}), (2.95, {"head": (-2, 10, -4)}), (3.05, {"head": (-8, 0, -10)}), (3.5, {"head": (-4, 14, 0)}),
              (4.3, {"head": (-6, 8, 4)}), (5.2, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, {"body": BODY}), (0.8, {"body": (-2, 10, 4)}), (1.6, {"body": (-2, 10, 6)}), (2.6, {"body": (-2, 10, 4)}), (2.9, {"body": (-1, 14, 2)}),
              (3.05, {"body": (-6, 4, -2)}), (3.4, {"body": (-4, 8, 2)}), (4.3, {"body": (-4, 6, 2)}), (5.2, {"body": BODY}), (tr.seconds, {"body": BODY})])
    tr.move("hat", 0, 0, 0, 0)
    for t_, y_ in ((3.0, 0), (3.12, 1.6), (3.3, 0.9), (3.45, 0), (3.55, 0.3), (3.65, 0)):
        tr.move("hat", t_, 0, y_, 0)
    tr.move("hat", tr.seconds, 0, 0, 0)
    puff(tr, "steam1", 1.7, 2.6, steam_path(3.5, (0.5, 0, 0.5)), sizes=(0.15, 0.6, 0.7, 0.05))
    for bone, t0, rise, drift in (("steam2", 3.02, 13, (3, 0, 2)), ("steam3", 3.1, 10, (1, 0, 4)), ("steam4", 3.25, 7, (4, 0, 3))):
        puff(tr, bone, t0, t0 + 1.4, steam_path(rise, drift), sizes=(0.5, 1.8, 2.3, 0.3))
    tr.show("eyes", [(0, None), (0.5, "eyes_right"), (1.0, "eyes_half"), (1.75, "eyes_right"), (2.4, "eyes_half"), (2.85, None), (3.02, "eyes_shut"),
                     (3.3, "eyes_wide"), (3.6, "eyes_happy"), (4.6, None)] + blinks([5.2]))
    tr.show("mouth", [(0, None), (0.9, "mouth_pout"), (1.75, "mouth_o"), (2.2, "mouth_pout"), (2.85, None), (3.02, "mouth_o"), (3.5, "mouth_grin"), (4.7, "mouth_smile"), (5.3, None)])
    return tr


def neck_crack():
    """His neck to one side, crack, to the other, crack; the shoulders rolled; ah."""
    tr = new(4.8)
    keys(tr, [(0, {"head": HEAD}), (0.3, {"head": HEAD}), (0.9, {"head": (2, -6, -24)}), (1.0, {"head": (2, -6, -27)}), (1.06, {"head": (0, -8, -32)}),
              (1.3, {"head": (0, -8, -30)}), (1.75, {"head": (2, -4, 22)}), (1.85, {"head": (2, -4, 25)}), (1.91, {"head": (0, -6, 31)}), (2.15, {"head": (0, -6, 29)}),
              (2.6, {"head": (8, -4, 0)}), (3.4, {"head": (-8, 0, 0)}), (3.8, {"head": (-4, 0, 4)}), (4.3, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, {"body": BODY}), (1.06, {"body": (-3, 0, -2)}), (1.12, {"body": (-3, 0, 0)}), (1.91, {"body": (-3, 0, 2)}), (1.97, {"body": (-3, 0, 0)}),
              (2.6, {"body": (2, 0, 0)}), (3.0, {"body": (-6, 0, 0)}), (3.4, {"body": (-8, 0, 0)}), (4.0, {"body": BODY}), (tr.seconds, {"body": BODY})])
    up_r = {"arm_r": (-10, 0, 16), "fore_r": (-80, 0, 0)}
    up_l = {"arm_l": (20, 0, -46), "fore_l": (-16, 0, 104)}
    keys(tr, [(0, REST_R), (2.3, REST_R), (2.7, {"arm_r": (-26, 0, 6), "fore_r": (-72, 0, 0)}), (3.0, up_r), (3.3, {"arm_r": (-12, 0, 8), "fore_r": (-78, 0, 0)}),
              (3.7, REST_R), (tr.seconds, REST_R)])
    keys(tr, [(0, REST_L), (2.4, REST_L), (2.8, {"arm_l": (2, 0, -30), "fore_l": (-8, 0, 96)}), (3.1, up_l), (3.4, {"arm_l": (16, 0, -40), "fore_l": (-12, 0, 100)}),
              (3.8, REST_L), (tr.seconds, REST_L)])
    for bone in ("arm_r", "arm_l"):                                   # the shoulders come up and roll back down
        for t_, y_, z_ in ((0, 0, 0), (2.4, 0, 0), (2.8, 1.3, -0.4), (3.1, 1.5, 0.3), (3.45, 0.4, 0.5), (3.8, 0, 0), (tr.seconds, 0, 0)):
            tr.move(bone, t_, 0, y_, z_)
    puff(tr, "steam1", 1.06, 1.7, steam_path(4, (1, 0, 1)), sizes=(0.3, 0.8, 0.9, 0.1))
    puff(tr, "steam2", 1.91, 2.55, steam_path(4, (-1, 0, 1)), sizes=(0.3, 0.8, 0.9, 0.1))
    tr.show("eyes", [(0, None), (0.75, "eyes_half"), (1.0, "eyes_shut"), (1.35, "eyes_half"), (1.85, "eyes_shut"), (2.2, None), (2.7, "eyes_shut"),
                     (3.6, "eyes_happy"), (4.3, None)])
    tr.show("mouth", [(0, None), (0.75, "mouth_pout"), (1.06, "mouth_o"), (1.3, "mouth_pout"), (1.91, "mouth_o"), (2.2, None), (3.0, "mouth_o"),
                      (3.6, "mouth_smile"), (4.4, None)])
    return tr


def goggles():
    """Goggles down: he leans in and peers at whoever is there like an owl, and snaps them back up."""
    tr = new(6.2)
    tilt = (-6, -8, 3)
    edge = at(pose(head=tilt), "goggles", (2.2, 33.6, -6.4))
    pull = left_to(edge, {"arm_l": (-150, 0, -10), "fore_l": (-40, 0, 0)}, head=tilt)
    lower = left_to(add(edge, (0, -3.4, -0.3)), pull, head=tilt)
    lean = (14, 0, 0)
    peer = (10, 0, 0)
    edge2 = at(pose(head=(4, 0, 0), body=(4, 0, 0)), "goggles", (2.2, 30.2, -6.7))
    grab = left_to(edge2, pull, head=(4, 0, 0), body=(4, 0, 0))
    keys(tr, [(0, REST_L), (0.3, REST_L), (0.8, {"arm_l": (-120, 0, -30), "fore_l": (-50, 0, 0)}), (1.05, pull), (1.25, pull), (1.45, lower), (1.65, lower),
              (2.15, {"arm_l": (-20, 0, -20), "fore_l": (-40, 0, 40)}), (2.6, REST_L), (4.0, REST_L), (4.35, {"arm_l": (-110, 0, -30), "fore_l": (-60, 0, 0)}),
              (4.55, grab), (4.68, mix(grab, pull, 0.8)), (5.1, {"arm_l": (-40, 0, -24), "fore_l": (-40, 0, 40)}), (5.7, REST_L), (tr.seconds, REST_L)])
    tr.move("goggles", 0, 0, 0, 0)
    for t, dy, dz, nod in ((1.25, 0, 0, 0), (1.45, -3.6, 0.3, 4), (1.55, -3.3, 0.3, 2), (1.65, -3.45, 0.3, 3), (4.55, -3.45, 0.3, 3), (4.68, 0.5, 0, -4),
                           (4.8, -0.2, 0, 1), (4.92, 0, 0, 0)):
        tr.move("goggles", t, 0, dy, dz)
        tr.key("goggles", t, nod, 0, 0)
    tr.key("goggles", tr.seconds, 0, 0, 0)
    tr.move("goggles", tr.seconds, 0, 0, 0)
    tr.move("hat", 0, 0, 0, 0)
    for t, dy in ((4.66, 0), (4.74, 0.9), (4.86, 0.2), (4.95, 0.4), (5.05, 0)):         # the strap snaps against the cap
        tr.move("hat", t, 0, dy, 0)
    tr.move("hat", tr.seconds, 0, 0, 0)
    keys(tr, [(0, {"head": HEAD}), (0.8, {"head": tilt}), (1.7, {"head": tilt}), (2.3, {"head": peer}), (2.65, {"head": (10, 6, 16)}), (2.95, {"head": (10, 6, 16)}),
              (3.25, {"head": (10, -6, -16)}), (3.55, {"head": (10, -6, -16)}), (3.75, {"head": (12, 0, 0)}), (3.9, {"head": (14, 0, 0)}),
              (4.4, {"head": (4, 0, 0)}), (4.68, {"head": (-8, 0, 0)}), (5.0, {"head": (-4, 0, 4)}), (5.7, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, {"body": BODY}), (1.8, {"body": BODY}), (2.35, {"body": lean}), (3.75, {"body": lean}), (3.9, {"body": (16, 0, 0)}), (4.4, {"body": (4, 0, 0)}),
              (4.7, {"body": (-6, 0, 0)}), (5.3, {"body": BODY}), (tr.seconds, {"body": BODY})])
    for t, d in ((0, 0), (1.8, 0), (2.35, -1.6), (3.75, -1.6), (3.9, -2.0), (4.4, -0.4), (4.7, 0.3), (5.3, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, 0, d)
    tr.show("eyes", [(0, None), (0.7, "eyes_half"), (1.3, "eyes_shut"), (1.5, None), (4.62, "eyes_shut"), (4.75, "eyes_wide"), (5.1, None)] + blinks([5.35]))
    tr.show("mouth", [(0, None), (1.0, "mouth_pout"), (1.7, None), (2.3, "mouth_pout"), (3.75, "mouth_o"), (4.2, None), (4.75, "mouth_o"), (4.95, "mouth_grin"), (5.6, None)])
    return tr


def stamp():
    """Snow in his boots: he stamps it off, one heavy foot and then the other."""
    tr = new(5.0)
    shift = 1.2
    lift = {"leg_r": (-48, 0, 6), "shin_r": (62, 0, 0)}
    lift_l = {"leg_l": (-48, 0, -6), "shin_l": (62, 0, 0)}
    down_r = {"leg_r": (0, 0, 4), "shin_r": (0, 0, 0)}
    down_l = {"leg_l": (0, 0, -4), "shin_l": (0, 0, 0)}
    keys(tr, [(0, down_r), (0.45, down_r), (0.9, lift), (1.15, lift), (1.32, down_r), (1.6, down_r), (1.8, {"leg_r": (-26, 0, 5), "shin_r": (34, 0, 0)}),
              (1.95, down_r), (tr.seconds, down_r)])
    keys(tr, [(0, down_l), (2.4, down_l), (2.85, lift_l), (3.1, lift_l), (3.27, down_l), (tr.seconds, down_l)])
    for t, x, y in ((0, 0, 0), (0.45, 0, 0), (0.9, shift, 0.2), (1.32, shift * 0.5, -0.6), (1.45, shift * 0.4, 0), (2.0, 0, 0), (2.4, -shift, 0.2),
                    (2.85, -shift, 0.2), (3.27, -shift * 0.5, -0.6), (3.4, -shift * 0.4, 0), (4.0, 0, 0), (tr.seconds, 0, 0)):
        tr.move("root", t, x, y, 0)
    keys(tr, [(0, {"body": BODY}), (0.9, {"body": (-1, 0, 5)}), (1.32, {"body": (4, 0, 1)}), (1.5, {"body": (-4, 0, 2)}), (1.7, {"body": (-2, 0, 2)}),
              (2.4, {"body": (-1, 0, -5)}), (2.85, {"body": (-1, 0, -6)}), (3.27, {"body": (4, 0, -1)}), (3.45, {"body": (-4, 0, -1)}), (3.7, {"body": (-2, 0, 0)}),
              (4.3, {"body": BODY}), (tr.seconds, {"body": BODY})])
    keys(tr, [(0, {"head": HEAD}), (0.6, {"head": (22, -10, 0)}), (1.32, {"head": (26, -8, 0)}), (1.45, {"head": (18, -8, 0)}), (2.2, {"head": (22, 6, 0)}),
              (3.27, {"head": (26, 8, 0)}), (3.4, {"head": (18, 8, 0)}), (4.0, {"head": (0, 0, 4)}), (4.6, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, REST_R), (0.9, {"arm_r": (-24, 0, 22), "fore_r": (-74, 0, 0)}), (1.32, {"arm_r": (-14, 0, 14), "fore_r": (-82, 0, 0)}), (1.6, REST_R),
              (2.85, {"arm_r": (-20, 0, 4), "fore_r": (-76, 0, 0)}), (3.27, REST_R), (tr.seconds, REST_R)])
    keys(tr, [(0, REST_L), (2.6, {"arm_l": (6, 0, -48), "fore_l": (-10, 0, 100)}), (3.27, {"arm_l": (14, 0, -34), "fore_l": (-14, 0, 100)}), (3.6, REST_L),
              (tr.seconds, REST_L)])
    # the snow off the boots: what each stamp throws, flying out low and dropping
    for bone, t0, foot, out in (("chunk1", 1.32, (-2.3, 2.5, -3.0), (-6.5, 0, -3.0)), ("chunk2", 1.34, (-2.3, 2.5, -2.5), (-1.5, 0, -7.0)),
                                ("chunk3", 3.29, (2.3, 2.5, -3.0), (6.0, 0, -5.0))):
        for k in range(9):
            t = t0 + k * 0.06
            g = k / 8
            tr.move(bone, t, foot[0] + out[0] * g, foot[1] + 5.0 * g - 7.5 * g * g, foot[2] + out[2] * g)
            tr.key(bone, t, 0, 0, k * 40)
        tr.size(bone, t0, 2.2)
        show(tr, bone, (t0, t0 + 0.48))
    tr.show("eyes", [(0, None), (0.5, "eyes_half"), (1.32, "eyes_shut"), (1.45, "eyes_half"), (2.0, None)] + blinks([2.2]) +
            [(2.45, "eyes_half"), (3.27, "eyes_shut"), (3.4, "eyes_half"), (3.9, "eyes_happy"), (4.5, None)])
    tr.show("mouth", [(0, None), (0.8, "mouth_pout"), (1.32, "mouth_o"), (1.6, None), (2.7, "mouth_pout"), (3.27, "mouth_o"), (3.6, None), (3.9, "mouth_smile"), (4.6, None)])
    return tr


def back_scratch():
    """An itch on his back where no hand gets past the boiler; the spanner does, and one leg goes with it."""
    tr = new(6.6)
    rest_r = {**REST_R, "spanner": (0, 0, 0)}
    high = {"arm_r": (-165, 0, 20), "fore_r": (-130, 0, 0)}
    low = {"arm_r": (-150, 0, 26), "fore_r": (-140, 0, 0)}
    high["spanner"] = point_spanner(pose(**high), (0.1, -1, 0.35))
    low["spanner"] = point_spanner(pose(**low), (0.15, -1, 0.3))
    swing = {"arm_r": (-110, 0, 30), "fore_r": (-100, 0, 0), "spanner": (-30, 0, 0)}
    try_l = left_to((4.0, 17.5, 4.0), {"arm_l": (40, 0, -30), "fore_l": (-60, 0, 60)})
    bump = left_to((3.4, 18.5, 3.6), try_l)
    keys(tr, [(0, REST_L), (0.7, REST_L), (1.05, try_l), (1.15, bump), (1.3, try_l), (1.4, bump), (1.8, REST_L), (tr.seconds, REST_L)])
    rows = [(0, rest_r), (2.0, rest_r), (2.35, swing), (2.7, high)]
    t = 2.7
    for i in range(10):
        t += 0.18
        rows.append((round(t, 2), low if i % 2 == 0 else high))
    rows += [(4.75, high), (5.15, swing), (5.75, rest_r), (tr.seconds, rest_r)]
    keys(tr, rows)
    body = [(0, {"body": BODY}), (0.25, {"body": (0, 8, 4)}), (0.4, {"body": (0, -8, -4)}), (0.55, {"body": (0, 6, 3)}), (0.7, {"body": BODY}),
            (1.15, {"body": (2, 12, 0)}), (1.4, {"body": (2, 14, 0)}), (1.9, {"body": BODY}), (2.7, {"body": (-6, -4, 5)})]
    body += [(round(2.7 + 0.18 * (i + 1), 2), {"body": (-6 + (1.5 if i % 2 else -1.5), -4, 5 + (2.5 if i % 2 else -2.5))}) for i in range(10)]
    body += [(4.75, {"body": (-6, -4, 5)}), (5.3, {"body": (-2, 0, 0)}), (5.9, {"body": BODY}), (tr.seconds, {"body": BODY})]
    keys(tr, body)
    keys(tr, [(0, {"head": HEAD}), (0.25, {"head": (0, 10, -6)}), (0.45, {"head": (0, -10, 6)}), (0.8, {"head": (6, 34, 0)}), (1.4, {"head": (8, 44, -4)}),
              (1.9, {"head": (4, -16, 0)}), (2.2, {"head": (2, -22, 4)}), (2.8, {"head": (-16, 0, 14)}), (3.7, {"head": (-22, 0, 20)}), (4.6, {"head": (-18, 0, 14)}),
              (5.2, {"head": (0, -4, 2)}), (5.9, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    stand_l = {"leg_l": (0, 0, -4), "shin_l": (0, 0, 0)}
    shake = [(0, stand_l), (2.9, stand_l), (3.2, {"leg_l": (-16, 0, -26), "shin_l": (24, 0, 0)})]
    t = 3.2
    for i in range(10):
        t += 0.1
        shake.append((round(t, 2), {"leg_l": (-16 + (4 if i % 2 else -4), 0, -26 + (5 if i % 2 else -5)), "shin_l": (24, 0, 0)}))
    shake += [(4.7, {"leg_l": (-6, 0, -10), "shin_l": (8, 0, 0)}), (4.95, stand_l), (tr.seconds, stand_l)]
    keys(tr, shake)
    for t_, x in ((0, 0), (2.9, 0), (3.2, -1.0), (4.7, -1.0), (4.95, 0), (tr.seconds, 0)):
        tr.move("root", t_, x, 0, 0)
    tr.show("eyes", [(0, None), (0.2, "eyes_wide"), (0.8, "eyes_right"), (1.5, "eyes_half"), (1.9, "eyes_left"), (2.4, None), (2.7, "eyes_shut"), (4.8, "eyes_half"),
                     (5.2, "eyes_happy"), (5.9, None)] + blinks([6.2]))
    tr.show("mouth", [(0, None), (0.2, "mouth_o"), (0.8, "mouth_pout"), (1.9, "mouth_grin"), (2.4, None), (2.8, "mouth_o"), (3.4, "mouth_wide"), (4.6, "mouth_o"),
                      (5.2, "mouth_smile"), (5.9, None)])
    return tr


def breath(tr, bone, t0, t1, out=3.5, rise=1.5, sizes=(0.2, 0.7, 0.9, 0.1)):
    """A cloud of breath from his mouth into the cold: out, up, and off to one side, so his face stays to be seen."""
    puff(tr, bone, t0, t1, [(0, 0, 0), (0.9, rise * 0.4 + 0.6, -out * 0.55), (1.8, rise + 1.4, -out)], sizes)


def warm_back():
    """Cold: a shiver, his hand behind him to the fire door, bliss on his heels, and then it is too hot."""
    tr = new(6.0)
    door = left_to((3.5, 17.5, 6.8), {"arm_l": (40, 0, -30), "fore_l": (-60, 0, 60)})
    door2 = left_to((3.0, 17.0, 6.9), door)
    out = {"arm_l": (-30, 0, -40), "fore_l": (-60, 0, 30)}
    blow = left_to(add(at(pose(head=(10, 10, 0)), "head", MOUTH), (1.0, -1.0, -3.0)), {"arm_l": (-60, 0, 10), "fore_l": (-110, 0, 0)}, head=(10, 10, 0))
    shakes = [(3.55, {"arm_l": (-24, 0, -46), "fore_l": (-40, 0, 20)}), (3.68, {"arm_l": (-30, 0, -34), "fore_l": (-75, 0, 40)}),
              (3.81, {"arm_l": (-24, 0, -46), "fore_l": (-40, 0, 20)}), (3.94, {"arm_l": (-30, 0, -34), "fore_l": (-75, 0, 40)})]
    keys(tr, [(0, REST_L), (0.9, REST_L), (1.4, door), (2.2, door2), (3.0, door), (3.25, door), (3.4, out)] + shakes +
              [(4.2, blow), (4.7, blow), (5.4, REST_L), (tr.seconds, REST_L)])
    shiver = [(0, {"body": BODY}), (0.1, {"body": (0, 0, 0)})]
    for i in range(8):
        shiver.append((round(0.14 + i * 0.05, 2), {"body": (0, 0, 2 if i % 2 == 0 else -2)}))
    shiver += [(0.6, {"body": (1, 0, 0)}), (1.4, {"body": (-6, 0, 0)}), (3.2, {"body": (-7, 0, 0)}), (3.33, {"body": (4, 0, 0)}), (3.6, {"body": (2, 0, 0)}),
               (4.3, {"body": (4, 6, 0)}), (4.8, {"body": (2, 4, 0)}), (5.5, {"body": BODY}), (tr.seconds, {"body": BODY})]
    keys(tr, shiver)
    for t, a in ((0, 0), (1.6, 0), (1.9, -3), (2.3, 2), (2.7, -3), (3.1, 1.5), (3.33, 0), (tr.seconds, 0)):
        tr.key("root", t, a, 0, 0)                                   # on his heels and his toes
    for t, y in ((0, 0), (3.25, 0), (3.33, 0.8), (3.5, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, y, 0)
    keys(tr, [(0, {"head": HEAD}), (0.1, {"head": (8, -6, 0)}), (0.6, {"head": (4, -6, 0)}), (1.5, {"head": (-14, 0, 6)}), (2.3, {"head": (-16, 0, -4)}),
              (3.1, {"head": (-14, 0, 6)}), (3.33, {"head": (-4, 0, 0)}), (3.6, {"head": (14, 24, 0)}), (4.2, {"head": (10, 10, 0)}),
              (4.8, {"head": (6, 6, 4)}), (5.5, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    breath(tr, "breath1", 0.55, 1.4, out=4.5, sizes=(0.3, 1.3, 1.6, 0.2))
    breath(tr, "breath2", 2.3, 3.1, out=3, rise=3.5, sizes=(0.3, 1.2, 1.5, 0.2))
    breath(tr, "breath1", 4.3, 4.9, out=3, rise=0.5, sizes=(0.2, 0.9, 1.1, 0.1))
    tr.show("eyes", [(0, None), (0.1, "eyes_shut"), (0.6, None), (1.4, "eyes_happy"), (2.4, "eyes_shut"), (3.1, "eyes_happy"), (3.3, "eyes_wide"), (4.1, "eyes_half"),
                     (4.9, "eyes_happy"), (5.5, None)])
    tr.show("mouth", [(0, None), (0.1, "mouth_pout"), (0.6, "mouth_o"), (1.1, None), (1.5, "mouth_smile"), (2.3, "mouth_o"), (2.9, "mouth_smile"), (3.3, "mouth_wide"),
                      (3.9, "mouth_o"), (4.9, "mouth_grin"), (5.5, None)])
    return tr


def nose_streak():
    """He wipes his nose on his sleeve, finds an oil streak on his cheek in the spanner's shine and gets rid of it."""
    tr = new(7.6)
    rest_r = {**REST_R, "spanner": (0, 0, 0)}
    look_r = (12, -16, 0)
    mirror = wield((-5, 18.5, -7.5), (0.15, 0.7, -0.7), {"arm_r": (-40, 0, 10), "fore_r": (-90, 0, 0)}, roll=-60)
    mouth_at = at(pose(head=(4, 10, 0)), "head", (0, 26.0, -4.6))
    wipe_a = left_to(add(mouth_at, (-3.0, -0.5, -2.2)), {"arm_l": (-70, 0, 10), "fore_l": (-120, 0, 0)}, head=(4, 10, 0))
    wipe_b = left_to(add(mouth_at, (4.5, 0.6, -1.8)), wipe_a, head=(4, 10, 0))
    cheek = at(pose(head=(0, 20, 6)), "head", (2.5, 26.8, -4.4))
    rub_a = left_to(add(cheek, (0, 0.6, -2.0)), {"arm_l": (-70, 0, 10), "fore_l": (-120, 0, 0)}, head=(0, 20, 6))
    rub_b = left_to(add(cheek, (1.0, -0.6, -1.8)), rub_a, head=(0, 20, 6))
    pocket = at(pose(), "body", (1.0, 12.6, -5.4))
    dig = left_to(pocket, {"arm_l": (-10, 0, -10), "fore_l": (-40, 0, 0)})
    keys(tr, [(0, REST_L), (0.5, REST_L), (0.8, wipe_a), (1.1, wipe_b), (1.5, {"arm_l": (-10, 0, -30), "fore_l": (-40, 0, 60)}), (1.9, REST_L),
              (3.05, REST_L), (3.35, rub_a), (3.5, rub_b), (3.65, rub_a), (3.8, rub_b), (4.15, {"arm_l": (-20, 0, -20), "fore_l": (-40, 0, 30)}),
              (4.45, dig), (4.6, dig), (4.95, rub_a), (5.1, rub_b), (5.25, rub_a), (5.4, rub_b), (5.55, rub_a), (5.9, dig), (6.05, dig),
              (6.6, REST_L), (tr.seconds, REST_L)])
    show(tr, "rag", (4.55, 6.0))
    show(tr, "smear", (1.0, 5.45))
    keys(tr, [(0, rest_r), (1.7, rest_r), (2.3, mirror), (2.9, mirror), (3.2, mix(rest_r, mirror, 0.5)), (3.85, mix(rest_r, mirror, 0.5)), (4.2, mirror), (4.5, mirror),
              (4.8, mix(rest_r, mirror, 0.6)), (5.6, mix(rest_r, mirror, 0.6)), (5.95, mirror), (6.6, mirror), (7.2, rest_r), (tr.seconds, rest_r)])
    keys(tr, [(0, {"head": HEAD}), (0.15, {"head": (-6, -8, 3)}), (0.3, {"head": (-1, -8, 3)}), (0.45, {"head": (-6, -8, 3)}), (0.8, {"head": (4, 10, 0)}),
              (1.2, {"head": (2, 14, -4)}), (1.6, {"head": (-4, 0, 4)}), (2.3, {"head": look_r}), (2.6, {"head": (6, -18, -3)}), (2.75, {"head": (2, -18, 0)}),
              (3.2, {"head": (0, 20, 6)}), (3.9, {"head": (0, 20, 6)}), (4.25, {"head": look_r}), (4.5, {"head": look_r}), (4.9, {"head": (0, 20, 6)}),
              (5.6, {"head": (0, 20, 6)}), (5.95, {"head": look_r}), (6.3, {"head": (8, -14, 8)}), (6.6, {"head": (8, -12, -4)}), (7.2, {"head": HEAD}),
              (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, {"body": BODY}), (0.8, {"body": (0, 6, 0)}), (1.3, {"body": (-4, 0, 0)}), (2.3, {"body": (0, -4, 0)}), (2.75, {"body": (-4, -6, 0)}),
              (3.3, {"body": (0, 8, 0)}), (4.3, {"body": (0, -4, 0)}), (4.9, {"body": (0, 8, 0)}), (5.95, {"body": (0, -4, 0)}), (7.2, {"body": BODY}),
              (tr.seconds, {"body": BODY})])
    tr.show("eyes2", [(0, None), (6.4, "eyes_wink"), (6.8, None)])
    tr.show("eyes", [(0, None), (0.1, "eyes_half"), (0.5, None), (0.85, "eyes_shut"), (1.2, "eyes_happy"), (1.7, None), (2.2, "eyes_left"), (2.65, "eyes_wide"),
                     (3.1, "eyes_shut"), (3.9, None), (4.2, "eyes_left"), (4.4, "eyes_half"), (4.6, "eyes_shut"), (5.6, None), (5.95, "eyes_left"),
                     (6.35, None), (6.8, "eyes_happy"), (7.2, None)])
    tr.show("mouth", [(0, None), (0.1, "mouth_pout"), (0.5, None), (1.2, "mouth_smile"), (1.7, None), (2.65, "mouth_o"), (3.1, "mouth_pout"), (3.9, None),
                      (4.35, "mouth_pout"), (4.6, None), (6.1, "mouth_smile"), (6.4, "mouth_grin"), (7.2, None)])
    return tr


def little_gear():
    """A little gear from his pocket: breathed on, rubbed on the bib, held up to the light with one eye shut, and found perfect."""
    tr = new(6.0)
    pocket = at(pose(), "body", (1.0, 12.6, -5.4))
    dig = left_to(pocket, {"arm_l": (-10, 0, -10), "fore_l": (-40, 0, 0)})
    front = left_to((3.0, 22.0, -6.5), {"arm_l": (-60, 0, 0), "fore_l": (-90, 0, 0)})
    bib = at(pose(), "body", (0.5, 19.5, -4.2))
    rub_a = left_to(add(bib, (-1.0, 0, -1.6)), {"arm_l": (-40, 0, 20), "fore_l": (-110, 0, 0)})
    rub_b = left_to(add(bib, (1.6, 0.4, -1.6)), rub_a)
    sky = left_to((8.0, 30.3, -4.5), {"arm_l": (-150, 0, -30), "fore_l": (-20, 0, 0)}, head=(-20, 26, 0))
    keys(tr, [(0, REST_L), (0.3, REST_L), (0.7, dig), (0.9, dig), (1.3, front), (2.0, front), (2.15, rub_a), (2.3, rub_b), (2.45, rub_a), (2.6, rub_b), (2.75, rub_a),
              (3.1, sky), (4.2, sky), (4.4, add_l(sky, -8)), (4.6, sky), (5.0, dig), (5.15, dig), (5.7, REST_L), (tr.seconds, REST_L)])
    tr.key("hand_l", 0, 0, 0, 0)
    for t_, a in ((1.3, 0), (1.6, 0, ), (1.9, 30), (2.0, 30), (2.1, 90), (2.8, 90), (3.1, 0), (tr.seconds, 0)):
        tr.key("hand_l", t_, 0, a, 0)
    show(tr, "cog_small", (0.9, 5.05))
    keys(tr, [(0, {"head": HEAD}), (0.6, {"head": (14, 4, 0)}), (1.3, {"head": (12, 14, 0)}), (1.6, {"head": (14, 14, 6)}), (1.95, {"head": (14, 16, 0)}),
              (2.2, {"head": (16, 6, 0)}), (2.8, {"head": (14, 6, 0)}), (3.2, {"head": (-20, 26, 0)}), (3.8, {"head": (-22, 28, -6)}), (4.2, {"head": (-20, 26, 0)}),
              (4.6, {"head": (-4, 6, 6)}), (5.0, {"head": (10, 4, 0)}), (5.6, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, {"body": BODY}), (0.7, {"body": (2, 0, 0)}), (1.3, {"body": (2, 6, 0)}), (2.15, {"body": (4, 0, 0)}), (3.2, {"body": (-8, 6, 0)}), (4.2, {"body": (-8, 6, 0)}),
              (4.6, {"body": (-4, 0, 0)}), (5.6, {"body": BODY}), (tr.seconds, {"body": BODY})])
    breath(tr, "breath1", 1.6, 2.2, out=2.5, rise=0.5, sizes=(0.2, 0.6, 0.8, 0.1))
    tr.show("eyes2", [(0, None), (3.3, "eyes_wink"), (4.2, None)])
    tr.show("eyes", [(0, None), (0.5, "eyes_half"), (1.0, None), (1.35, "eyes_wide"), (1.6, None), (2.15, "eyes_half"), (2.8, None), (3.3, None), (4.3, "eyes_happy"),
                     (5.0, None)] + blinks([5.5]))
    tr.show("mouth", [(0, None), (1.35, "mouth_o"), (1.6, "mouth_wide"), (2.0, "mouth_pout"), (2.8, None), (3.3, "mouth_pout"), (4.2, "mouth_o"), (4.4, "mouth_grin"),
                      (5.2, "mouth_smile"), (5.7, None)])
    return tr


def add_l(p, dx):
    """A left arm pose nudged: the upper arm raised by dx degrees."""
    return {**p, "arm_l": (p["arm_l"][0] + dx, p["arm_l"][1], p["arm_l"][2])}


def stretch_back():
    """A heavy man's back after a day at the anvil: hand to the small of it, a long groan backwards, a crack, relief."""
    tr = new(5.6)
    small = left_to((5.0, 15.5, 3.6), {"arm_l": (40, 0, -30), "fore_l": (-60, 0, 60)})
    small2 = left_to((4.6, 16.5, 3.8), small)
    up = wield((-11, 30, -1), (-0.45, 1, 0.25), {"arm_r": (-120, 0, -20), "fore_r": (-40, 0, 0)}, body=(-17, 0, 4))
    rest_r = {**REST_R, "spanner": (0, 0, 0)}
    keys(tr, [(0, REST_L), (0.3, REST_L), (0.8, small), (2.6, small), (2.8, small2), (3.0, small), (3.2, small2), (3.4, small), (4.3, REST_L), (tr.seconds, REST_L)])
    keys(tr, [(0, rest_r), (0.8, rest_r), (1.8, up), (2.25, up), (2.4, mix(up, rest_r, 0.15)), (3.4, rest_r),
              (tr.seconds, rest_r)])
    keys(tr, [(0, {"body": BODY}), (0.4, {"body": (2, 0, 0)}), (1.0, {"body": (-8, 0, 2)}), (2.2, {"body": (-17, 0, 4)}), (2.3, {"body": (-14, 0, 4)}),
              (2.38, {"body": (-16, 0, 4)}), (3.0, {"body": (-2, 0, 0)}), (3.4, {"body": (2, 0, 0)}), (4.0, {"body": BODY}), (tr.seconds, {"body": BODY})])
    for t, z in ((0, 0), (1.0, 0), (2.2, -1.2), (3.0, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, 0, z)
    keys(tr, [(0, {"head": HEAD}), (0.4, {"head": (6, 0, 0)}), (1.0, {"head": (-10, 0, 4)}), (2.2, {"head": (-22, 0, 8)}), (2.3, {"head": (-16, 0, 4)}),
              (3.0, {"head": (4, 0, 0)}), (3.5, {"head": (2, 10, 4)}), (4.3, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    breath(tr, "breath1", 1.2, 2.2, out=2.5, rise=3.5, sizes=(0.2, 0.8, 1.1, 0.1))
    breath(tr, "breath2", 3.0, 3.8, out=3.5, rise=0.8)
    tr.show("eyes", [(0, None), (0.9, "eyes_half"), (1.3, "eyes_shut"), (2.3, "eyes_wide"), (2.6, "eyes_shut"), (3.0, "eyes_happy"), (4.0, None)] + blinks([4.6]))
    tr.show("mouth", [(0, None), (1.0, "mouth_o"), (1.4, "mouth_wide"), (2.3, "mouth_o"), (2.6, None), (3.0, "mouth_o"), (3.5, "mouth_smile"), (4.3, None)])
    return tr


def hum():
    """A tune in his head: he beats time with the spanner in his palm, his head and one boot going along."""
    tr = new(6.6)
    palm = (4.0, 18.0, -7.0)
    hand = left_to(palm, {"arm_l": (-50, 0, 10), "fore_l": (-80, 0, 0)})
    rest_r = {**REST_R, "spanner": (0, 0, 0)}
    fist = (-4.0, 16.8, -6.0)
    down = wield(fist, np.subtract(palm, fist) + np.array([0, 0.6, 0]), {"arm_r": (-30, 0, 10), "fore_r": (-80, 0, 0)})
    up = wield(add(fist, (0, 1.6, 0)), np.subtract(palm, fist) + np.array([0, 7.0, 0]), down)
    keys(tr, [(0, REST_L), (0.4, REST_L), (0.9, hand), (4.9, hand), (5.5, REST_L), (tr.seconds, REST_L)])
    beat = 0.42
    rows = [(0, rest_r), (0.4, rest_r), (0.9, up)]
    head = [(0, {"head": HEAD}), (0.4, {"head": HEAD})]
    body = [(0, {"body": BODY}), (0.4, {"body": BODY})]
    foot = [(0, {"shin_r": (0, 0, 0), "leg_r": (0, 0, 4)}), (0.9, {"shin_r": (0, 0, 0), "leg_r": (0, 0, 4)})]
    for i in range(9):
        t = 1.0 + i * beat
        side = 1 if i % 2 == 0 else -1
        rows += [(round(t + 0.1, 2), down), (round(t + beat * 0.75, 2), up)]
        head.append((round(t + 0.1, 2), {"head": (4, 6 * side, 10 * side)}))
        body.append((round(t + 0.1, 2), {"body": (-2, 3 * side, 2.5 * side)}))
        foot += [(round(t, 2), {"shin_r": (12, 0, 0), "leg_r": (-8, 0, 4)}), (round(t + 0.12, 2), {"shin_r": (0, 0, 0), "leg_r": (0, 0, 4)})]
    end = 1.0 + 9 * beat
    rows += [(end + 0.3, up), (end + 0.55, {**up, "arm_r": (up["arm_r"][0] - 30, up["arm_r"][1], up["arm_r"][2])}), (end + 1.2, rest_r), (tr.seconds, rest_r)]
    keys(tr, rows)
    keys(tr, head + [(end + 0.3, {"head": (-8, 0, 0)}), (end + 0.8, {"head": (-4, 0, 6)}), (tr.seconds - 0.3, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    keys(tr, body + [(end + 0.3, {"body": (-6, 0, 0)}), (end + 0.9, {"body": BODY}), (tr.seconds, {"body": BODY})])
    keys(tr, foot + [(tr.seconds, {"shin_r": (0, 0, 0), "leg_r": (0, 0, 4)})])
    mouth = [(0, None), (0.8, "mouth_pout")]
    for i in range(9):
        t = 1.0 + i * beat
        mouth.append((round(t + 0.05, 2), "mouth_o" if i % 3 != 2 else "mouth_pout"))
    mouth += [(end + 0.3, "mouth_wide"), (end + 0.7, "mouth_grin"), (end + 1.2, None)]
    tr.show("mouth", mouth)
    tr.show("eyes", [(0, None), (0.8, "eyes_happy"), (end + 0.25, "eyes_shut"), (end + 0.6, "eyes_happy"), (end + 1.2, None)])
    return tr


def hiccup():
    """Hic: the boiler puffs with him. He holds his breath; the boiler hiccups alone; he looks at it; his last one comes without a puff."""
    tr = new(6.4)
    hics = (0.5, 1.6, 4.8)
    head, body, mouth, eyes = [(0, {"head": HEAD})], [(0, {"body": BODY})], [(0, None)], [(0, None)]
    for t in hics:
        head += [(t - 0.05, {"head": HEAD}), (t + 0.06, {"head": (-10, -8, 3)}), (t + 0.35, {"head": (-2, -8, 3)})]
        body += [(t - 0.05, {"body": BODY}), (t + 0.06, {"body": (-7, 0, 0)}), (t + 0.35, {"body": (-3, 0, 0)})]
        mouth += [(t, "mouth_o"), (t + 0.25, None)]
        eyes += [(t, "eyes_wide"), (t + 0.3, None)]
        for bone in ("arm_r", "arm_l"):
            tr.move(bone, t - 0.05, 0, 0, 0)
            tr.move(bone, t + 0.06, 0, 1.6, 0)
            tr.move(bone, t + 0.4, 0, 0, 0)
        tr.move("root", t - 0.05, 0, 0, 0)
        tr.move("root", t + 0.06, 0, 1.0, 0)
        tr.move("root", t + 0.3, 0, 0, 0)
    for bone in ("arm_r", "arm_l", "root"):
        tr.move(bone, 0, 0, 0, 0)
        tr.move(bone, tr.seconds, 0, 0, 0)
    puff(tr, "steam1", 0.52, 1.4, steam_path(6, (1, 0, 1)), sizes=(0.4, 1.2, 1.5, 0.2))
    puff(tr, "steam2", 1.62, 2.6, steam_path(8, (1.5, 0, 1)), sizes=(0.5, 1.5, 1.9, 0.2))
    puff(tr, "steam3", 3.5, 4.5, steam_path(8, (-1, 0, 1)), sizes=(0.5, 1.6, 2.0, 0.2))       # the boiler, by itself
    tr.move("hat", 0, 0, 0, 0)
    for t, y in ((1.6, 0), (1.68, 1.0), (1.85, 0), (tr.seconds, 0)):
        tr.move("hat", t, 0, y, 0)
    # he holds his breath, puffed up; the boiler goes on its own; he looks round at it
    head += [(2.3, {"head": (-4, -8, 3)}), (3.4, {"head": (-4, -8, 3)}), (3.6, {"head": (-2, 30, 10)}), (4.4, {"head": (-6, 38, 14)}), (4.75, {"head": (0, 10, 4)}),
             (5.5, {"head": (2, 0, 6)}), (6.1, {"head": HEAD}), (tr.seconds, {"head": HEAD})]
    body += [(2.3, {"body": (-6, 0, 0)}), (3.4, {"body": (-6, 0, 0)}), (3.6, {"body": (-3, 8, 0)}), (4.4, {"body": (-3, 10, 0)}), (4.75, {"body": BODY}),
             (5.5, {"body": BODY}), (tr.seconds, {"body": BODY})]
    mouth += [(2.3, "mouth_pout"), (3.55, None), (3.6, "mouth_o"), (4.4, "mouth_pout"), (5.5, "mouth_smile"), (6.0, None)]
    eyes += [(2.3, "eyes_wide"), (3.5, None), (3.6, "eyes_right"), (4.5, "eyes_half"), (5.4, None), (5.5, "eyes_happy"), (6.0, None)]
    keys(tr, head)
    keys(tr, body)
    tr.show("mouth", mouth)
    tr.show("eyes", eyes)
    for bone in ("arm_r", "arm_l"):                      # the shoulders stay up while he holds his breath
        tr.move(bone, 2.3, 0, 0.7, 0)
        tr.move(bone, 3.4, 0, 0.7, 0)
        tr.move(bone, 3.6, 0, 0, 0)
    keys(tr, [(0, REST_L), (5.0, REST_L), (5.3, {"arm_l": (6, 0, -48), "fore_l": (-20, 0, 90)}), (5.8, REST_L), (tr.seconds, REST_L)])
    return tr


def hiss():
    """The boiler hisses out of nowhere and he jumps; he lands heavily, glares round at it and pats it: easy, old girl."""
    tr = new(5.2)
    rest_r = {**REST_R, "spanner": (0, 0, 0)}
    pat = left_to((5.0, 25.5, 3.0), {"arm_l": (-160, 0, -20), "fore_l": (-90, 0, 0)}, body=(-2, 20, 0))
    pat2 = left_to((5.0, 24.5, 3.2), pat, body=(-2, 20, 0))
    jump_l = {"arm_l": (-40, 0, -70), "fore_l": (-40, 0, 0)}
    jump_r = {"arm_r": (-130, 0, 30), "fore_r": (-60, 0, 0), "spanner": (0, 0, 0)}
    keys(tr, [(0, REST_L), (0.55, REST_L), (0.75, jump_l), (1.15, jump_l), (1.5, REST_L), (2.4, REST_L), (2.8, pat), (3.05, pat2), (3.3, pat), (3.55, pat2),
              (4.1, REST_L), (tr.seconds, REST_L)])
    keys(tr, [(0, rest_r), (0.55, rest_r), (0.75, jump_r), (1.15, jump_r), (1.55, rest_r), (tr.seconds, rest_r)])
    for t, y in ((0, 0), (0.55, 0), (0.62, -0.4), (0.8, 3.0), (0.95, 3.3), (1.15, 0), (1.25, -1.2), (1.5, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, y, 0)
    tuck = {"leg_r": (-30, 0, 8), "shin_r": (50, 0, 0), "leg_l": (-24, 0, -8), "shin_l": (40, 0, 0)}
    flat = {"leg_r": (0, 0, 4), "shin_r": (0, 0, 0), "leg_l": (0, 0, -4), "shin_l": (0, 0, 0)}
    land = {"leg_r": (-18, 0, 4), "shin_r": (36, 0, 0), "leg_l": (-18, 0, -4), "shin_l": (36, 0, 0)}
    keys(tr, [(0, flat), (0.62, flat), (0.85, tuck), (1.0, tuck), (1.15, flat), (1.25, land), (1.5, flat), (tr.seconds, flat)])
    keys(tr, [(0, {"body": BODY}), (0.62, {"body": (4, 0, 0)}), (0.8, {"body": (-10, 0, 0)}), (1.25, {"body": (10, 0, 0)}), (1.55, {"body": (-3, 0, 0)}),
              (2.0, {"body": (-2, 16, 0)}), (2.6, {"body": (-2, 20, 0)}), (3.7, {"body": (-2, 20, 0)}), (4.4, {"body": BODY}), (tr.seconds, {"body": BODY})])
    keys(tr, [(0, {"head": HEAD}), (0.6, {"head": HEAD}), (0.8, {"head": (-14, 0, 0)}), (1.25, {"head": (12, 0, 0)}), (1.6, {"head": (0, 0, 0)}),
              (2.0, {"head": (6, 44, 0)}), (2.5, {"head": (8, 50, 6)}), (3.0, {"head": (4, 40, -6)}), (3.6, {"head": (2, 36, 8)}), (4.3, {"head": (0, 6, 4)}),
              (4.9, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    # the jet: from the boiler's foot, out to his right, fast
    for i, bone in enumerate(("steam1", "steam2", "steam3", "steam4")):
        t0 = 0.3 + i * 0.12
        base = (-9.5, -19.0, -1.5)
        puff(tr, bone, t0, t0 + 0.75, [base, add(base, (-7, 1.0, -2.0)), add(base, (-13, 3, -3.5))], sizes=(0.5, 1.5, 2.0, 0.3))
    tr.show("eyes", [(0, None), (0.6, "eyes_wide"), (1.3, "eyes_shut"), (1.5, "eyes_wide"), (2.0, "eyes_right"), (2.5, "eyes_half"), (3.3, "eyes_happy"),
                     (4.3, None)] + blinks([4.7]))
    tr.show("mouth", [(0, None), (0.6, "mouth_wide"), (1.25, "mouth_o"), (1.6, None), (2.0, "mouth_pout"), (2.8, "mouth_smile"), (4.4, None)])
    return tr


def cap_steam():
    """A puff from the pipe lifts his cap off his head; it hangs there a moment, comes down crooked, and he sets it straight."""
    tr = new(5.0)
    for bone, t0, rise, drift in (("steam1", 0.4, 8, (-4, 0, -1)), ("steam2", 0.5, 10, (-5, 0, -2)), ("steam3", 0.7, 7, (-3, 0, 0))):
        puff(tr, bone, t0, t0 + 1.2, steam_path(rise, drift), sizes=(0.4, 1.5, 1.9, 0.2))
    tr.move("hat", 0, 0, 0, 0)
    tr.key("hat", 0, 0, 0, 0)
    for t, y, z, rx, rz in ((0.5, 0, 0, 0, 0), (0.75, 4.0, 0.5, -6, 8), (1.1, 4.6, 0.6, -4, 12), (1.5, 4.4, 0.6, -8, 10), (1.75, 0.3, 0, 4, 14), (1.85, 0, 0, 4, 16),
                            (1.95, 0.25, 0, 3, 15), (2.05, 0, 0, 4, 16), (3.0, 0, 0, 4, 16), (3.2, 0.3, 0, 0, 8), (3.4, 0.1, 0, -2, -2), (3.55, 0, 0, 0, 0)):
        tr.move("hat", t, 0, y, z)
        tr.key("hat", t, rx, 0, rz)
    tr.move("hat", tr.seconds, 0, 0, 0)
    tr.key("hat", tr.seconds, 0, 0, 0)
    brim = at(pose(head=(-2, -8, 8)), "hat", (4.6, 33.4, -3.0))
    grab = left_to(brim, {"arm_l": (-150, 0, -20), "fore_l": (-60, 0, 0)}, head=(-2, -8, 8))
    keys(tr, [(0, REST_L), (2.4, REST_L), (2.9, grab), (3.0, grab), (3.2, add_l(grab, -6)), (3.45, add_l(grab, 4)), (3.6, grab), (4.2, REST_L), (tr.seconds, REST_L)])
    keys(tr, [(0, {"head": HEAD}), (0.6, {"head": (-8, -8, 3)}), (0.9, {"head": (-24, -4, 0)}), (1.5, {"head": (-26, 0, 0)}), (1.8, {"head": (4, -8, 6)}),
              (2.3, {"head": (-2, -8, 8)}), (3.0, {"head": (-2, -8, 8)}), (3.5, {"head": (-4, -8, 0)}), (4.2, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, {"body": BODY}), (0.7, {"body": (-6, 0, 0)}), (1.5, {"body": (-7, 0, 0)}), (1.8, {"body": (0, 0, 0)}), (2.3, {"body": BODY}), (tr.seconds, {"body": BODY})])
    tr.show("eyes2", [(0, None), (0.75, "eyes_up"), (1.75, None)])
    tr.show("eyes", [(0, None), (0.5, "eyes_wide"), (0.75, None), (1.75, None), (1.8, "eyes_shut"), (1.95, "eyes_half"), (2.6, None)] + blinks([3.1]) +
            [(3.6, "eyes_happy"), (4.3, None)])
    tr.show("mouth", [(0, None), (0.75, "mouth_o"), (1.8, "mouth_pout"), (2.6, None), (3.6, "mouth_smile"), (4.3, None)])
    return tr


def oil_neck():
    """His neck creaks like a rusty hinge; a drop from the oil can, and his head turns round as smooth as new."""
    tr = new(6.4)
    rest_r = {**REST_R, "spanner": (0, 0, 0)}
    pocket = at(pose(), "body", (1.0, 12.6, -5.4))
    dig = left_to(pocket, {"arm_l": (-10, 0, -10), "fore_l": (-40, 0, 0)})
    neck = left_to((5.0, 25.0, -3.0), {"arm_l": (-90, 0, -20), "fore_l": (-100, 0, 0)})
    head = [(0, {"head": HEAD}), (0.3, {"head": HEAD})]
    for i, y in enumerate((-8, 0, 8, 14, 18)):                   # in jerks, a notch at a time
        t = 0.4 + i * 0.22
        head += [(round(t, 2), {"head": (-1, y, 3)}), (round(t + 0.12, 2), {"head": (-1, y + 6, 3)})]
    head += [(1.6, {"head": (-1, 24, 3)}), (1.8, {"head": (-2, 20, 6)}), (2.2, {"head": (0, -20, -14)}), (3.3, {"head": (0, -22, -16)}), (3.6, {"head": (-1, -8, 3)}),
             (4.0, {"head": (-2, 34, 4)}), (4.4, {"head": (-2, -34, 4)}), (4.8, {"head": (-4, 30, 6)}), (5.2, {"head": (-2, -10, 0)}), (5.7, {"head": HEAD}),
             (tr.seconds, {"head": HEAD})]
    keys(tr, head)
    keys(tr, [(0, REST_L), (1.6, REST_L), (1.9, dig), (2.05, dig), (2.5, neck), (2.75, add_l(neck, 6)), (2.9, neck), (3.05, add_l(neck, 6)), (3.25, neck),
              (3.6, dig), (3.75, dig), (4.2, REST_L), (tr.seconds, REST_L)])
    tr.key("hand_l", 0, 0, 0, 0)
    for t, a in ((2.3, 0), (2.5, -50), (3.25, -50), (3.45, 0), (tr.seconds, 0)):
        tr.key("hand_l", t, a, 0, 0)
    show(tr, "can", (2.0, 3.7))
    keys(tr, [(0, {"body": BODY}), (0.4, {"body": (-2, 0, 0)}), (1.6, {"body": (-2, 4, 0)}), (2.2, {"body": (0, -6, 0)}), (3.3, {"body": (0, -6, 0)}),
              (4.0, {"body": (-3, 8, 0)}), (4.4, {"body": (-3, -8, 0)}), (4.8, {"body": (-4, 6, 0)}), (5.4, {"body": BODY}), (tr.seconds, {"body": BODY})])
    keys(tr, [(0, rest_r), (tr.seconds, rest_r)])
    tr.show("eyes", [(0, None), (0.4, "eyes_half"), (1.6, "eyes_wide"), (2.0, "eyes_left"), (2.4, "eyes_shut"), (3.3, None), (3.9, "eyes_happy"), (5.4, None)] + blinks([5.9]))
    tr.show("mouth", [(0, None), (0.4, "mouth_pout"), (1.6, "mouth_o"), (2.0, None), (2.6, "mouth_o"), (3.3, None), (3.9, "mouth_grin"), (5.5, None)])
    return tr


def measure():
    """He sizes up whoever is there: thumb at arm's length, one eye shut, up and down; then a knowing nod."""
    tr = new(5.0)
    out = left_to((5.0, 23.0, -8.5), {"arm_l": (-80, 0, -10), "fore_l": (-20, 0, 0)}, head=(0, 6, 0))
    low = left_to((5.0, 18.5, -8.5), out, head=(6, 6, 0))
    high = left_to((5.0, 26.5, -7.8), out, head=(-6, 6, 0))
    keys(tr, [(0, REST_L), (0.3, REST_L), (0.85, out), (1.4, out), (1.8, low), (2.0, low), (2.5, high), (2.8, high), (3.2, out), (3.5, out),
              (4.2, REST_L), (tr.seconds, REST_L)])
    show(tr, "thumb", (0.7, 3.8))
    keys(tr, [(0, {"head": HEAD}), (0.5, {"head": (0, 6, 0)}), (1.0, {"head": (0, 8, -8)}), (1.4, {"head": (0, 8, -10)}), (1.85, {"head": (6, 8, -10)}),
              (2.5, {"head": (-6, 8, -10)}), (2.9, {"head": (-6, 8, -10)}), (3.3, {"head": (0, 2, 0)}), (3.5, {"head": (6, 2, 4)}), (3.65, {"head": (-2, 2, 4)}),
              (3.8, {"head": (5, 2, 4)}), (4.4, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, {"body": BODY}), (0.8, {"body": (-4, 6, -3)}), (2.9, {"body": (-4, 6, -3)}), (3.4, {"body": (-1, 0, 0)}), (4.3, {"body": BODY}), (tr.seconds, {"body": BODY})])
    tr.show("eyes2", [(0, None), (0.95, "eyes_wink"), (3.0, None)])
    tr.show("eyes", [(0, None), (0.4, "eyes_half"), (0.95, None), (3.0, None), (3.1, "eyes_wide"), (3.4, "eyes_happy"), (4.2, None)] + blinks([4.6]))
    tr.show("mouth", [(0, None), (0.95, "mouth_pout"), (3.0, "mouth_o"), (3.4, "mouth_smile"), (4.3, None)])
    return tr


def proud():
    """The spanner shouldered like a rifle, chest out, he looks over the village he keeps running; a sniff, a nod."""
    tr = new(5.8)
    rest_r = {**REST_R, "spanner": (0, 0, 0)}
    shoulder = wield((-6.5, 23.5, -4.0), (0.15, 0.55, 1.0), {"arm_r": (-60, 0, 10), "fore_r": (-110, 0, 0)}, body=(-8, 0, 0))
    keys(tr, [(0, rest_r), (0.4, rest_r), (0.8, mix(rest_r, shoulder, 0.6)), (1.1, shoulder), (4.4, shoulder), (5.2, rest_r), (tr.seconds, rest_r)])
    keys(tr, [(0, {"body": BODY}), (0.9, {"body": (-8, 0, 0)}), (2.0, {"body": (-9, 10, 0)}), (3.2, {"body": (-9, -10, 0)}), (4.2, {"body": (-8, 0, 0)}),
              (5.0, {"body": BODY}), (tr.seconds, {"body": BODY})])
    for bone in ("arm_r", "arm_l"):
        for t, y in ((0, 0), (0.9, 0.6), (4.2, 0.6), (5.0, 0), (tr.seconds, 0)):
            tr.move(bone, t, 0, y, 0)
    keys(tr, [(0, {"head": HEAD}), (0.9, {"head": (-8, 0, 0)}), (2.0, {"head": (-10, 26, 0)}), (2.4, {"head": (-10, 28, 0)}), (3.2, {"head": (-10, -24, 0)}),
              (3.6, {"head": (-12, -26, 0)}), (3.75, {"head": (-16, -26, 0)}), (3.9, {"head": (-10, -24, 0)}), (4.2, {"head": (4, 0, 0)}), (4.4, {"head": (-4, 0, 0)}),
              (4.6, {"head": (3, 0, 0)}), (5.2, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    tr.show("eyes", [(0, None), (0.9, "eyes_half"), (1.9, "eyes_right"), (2.6, "eyes_half"), (3.1, "eyes_left"), (3.7, "eyes_shut"), (3.9, "eyes_half"),
                     (4.2, "eyes_happy"), (5.0, None)])
    tr.show("mouth", [(0, None), (0.9, "mouth_smile"), (3.7, "mouth_pout"), (3.95, "mouth_smile"), (5.1, None)])
    return tr


def survey():
    """A hand over his eyes against the snow's glare, a slow look round the square, someone he knows: a big wave."""
    tr = new(6.0)

    def shade(head):
        return left_to(at(pose(head=head), "head", (2.0, 31.0, -6.5)), {"arm_l": (-120, 0, -20), "fore_l": (-110, 0, 0)}, head=head)
    looks = [(0.8, (-4, -10, 0)), (1.7, (-4, -32, 0)), (2.5, (-4, 24, 0)), (2.85, (-4, 30, 0))]
    wave_a = left_to((13, 34, -2), {"arm_l": (-150, 0, 40), "fore_l": (-40, 0, 0)}, body=(-4, 12, 0))     # a big wave, high and out to his left
    wave_b = left_to((9.5, 33, -3), wave_a, body=(-4, 12, 0))
    keys(tr, [(0, REST_L), (0.3, REST_L)] + [(t, shade(h)) for t, h in looks] + [(3.05, shade((2, 30, 0))), (3.4, wave_a), (3.65, wave_b), (3.9, wave_a),
                                                                               (4.15, wave_b), (4.4, wave_a), (4.65, wave_b), (5.3, REST_L), (tr.seconds, REST_L)])
    keys(tr, [(0, {"head": HEAD})] + [(t, {"head": h}) for t, h in looks] + [(3.05, {"head": (2, 30, 0)}), (3.4, {"head": (-4, 24, -6)}), (4.8, {"head": (-4, 22, -8)}),
                                                                             (5.4, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, {"body": BODY}), (0.8, {"body": (-2, -4, 0)}), (1.7, {"body": (-2, -14, 0)}), (2.5, {"body": (-2, 12, 0)}), (2.9, {"body": (4, 16, 0)}),
              (3.4, {"body": (-4, 12, 0)}), (4.8, {"body": (-4, 12, 0)}), (5.5, {"body": BODY}), (tr.seconds, {"body": BODY})])
    tr.show("eyes", [(0, None), (0.6, "eyes_half"), (1.4, "eyes_left"), (2.0, "eyes_half"), (2.3, "eyes_right"), (2.85, "eyes_wide"), (3.3, "eyes_happy"),
                     (5.0, None)] + blinks([5.5]))
    tr.show("mouth", [(0, None), (0.8, "mouth_pout"), (2.85, "mouth_o"), (3.3, "mouth_grin"), (5.0, "mouth_smile"), (5.6, None)])
    return tr


def sneeze():
    """Ah, ah, atchoo: the boiler sneezes with him, the cap jumps and the goggles drop onto his nose."""
    tr = new(5.4)
    keys(tr, [(0, {"head": HEAD}), (0.3, {"head": (-8, -8, 3)}), (0.55, {"head": (-4, -8, 3)}), (0.85, {"head": (-16, -8, 3)}), (1.1, {"head": (-12, -8, 3)}),
              (1.45, {"head": (-26, -8, 3)}), (1.57, {"head": (22, -8, 3)}), (1.85, {"head": (10, -8, 3)}), (2.3, {"head": (2, -8, 3)}), (2.8, {"head": (0, -8, 3)}),
              (3.6, {"head": (-4, -8, 6)}), (4.2, {"head": (4, -6, 0)}), (4.8, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, {"body": BODY}), (0.3, {"body": (-5, 0, 0)}), (0.85, {"body": (-8, 0, 0)}), (1.45, {"body": (-12, 0, 0)}), (1.57, {"body": (12, 0, 0)}),
              (1.9, {"body": (4, 0, 0)}), (2.5, {"body": BODY}), (tr.seconds, {"body": BODY})])
    for t, z in ((0, 0), (1.45, 0.6), (1.57, -0.8), (2.0, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, 0, z)
    puff(tr, "steam1", 1.57, 2.6, steam_path(13, (2, 0, 3)), sizes=(0.5, 1.9, 2.4, 0.3))
    puff(tr, "steam2", 1.62, 2.7, steam_path(9, (-2, 0, 4)), sizes=(0.5, 1.6, 2.0, 0.3))
    breath(tr, "breath1", 1.57, 2.2, out=5, rise=-1.5, sizes=(0.4, 1.4, 1.6, 0.2))
    tr.move("hat", 0, 0, 0, 0)
    for t, y in ((1.57, 0), (1.65, 1.6), (1.85, 0), (1.95, 0.4), (2.05, 0), (tr.seconds, 0)):
        tr.move("hat", t, 0, y, 0)
    tr.move("goggles", 0, 0, 0, 0)
    tr.key("goggles", 0, 0, 0, 0)
    for t, dy, dz, nod in ((1.6, 0, 0, 0), (1.72, -3.6, 0.3, 4), (1.82, -3.3, 0.3, 2), (1.9, -3.45, 0.3, 3), (3.9, -3.45, 0.3, 3), (4.05, 0.4, 0, -3), (4.15, 0, 0, 0)):
        tr.move("goggles", t, 0, dy, dz)
        tr.key("goggles", t, nod, 0, 0)
    tr.move("goggles", tr.seconds, 0, 0, 0)
    tr.key("goggles", tr.seconds, 0, 0, 0)
    edge = at(pose(head=(-4, -8, 6)), "goggles", (2.2, 30.2, -6.7))
    push = left_to(edge, {"arm_l": (-150, 0, -10), "fore_l": (-40, 0, 0)}, head=(-4, -8, 6))
    keys(tr, [(0, REST_L), (0.85, REST_L), (1.3, {"arm_l": (-40, 0, -10), "fore_l": (-90, 0, 40)}), (1.6, {"arm_l": (-20, 0, -40), "fore_l": (-40, 0, 40)}),
              (2.2, REST_L), (3.3, REST_L), (3.75, push), (3.9, push), (4.05, add_l(push, -10)), (4.6, REST_L), (tr.seconds, REST_L)])
    tr.show("eyes", [(0, None), (0.3, "eyes_half"), (0.85, "eyes_wide"), (1.4, "eyes_shut"), (2.0, None), (4.05, "eyes_shut"), (4.25, "eyes_wide"), (4.6, None)] + blinks([5.0]))
    tr.show("mouth", [(0, None), (0.3, "mouth_open"), (0.55, None), (0.85, "mouth_o"), (1.1, None), (1.3, "mouth_wide"), (1.57, "mouth_pout"), (2.1, "mouth_o"),
                      (2.6, None), (4.25, "mouth_grin"), (4.9, None)])
    return tr


def watch():
    """His pocket watch has stopped: a shake, an ear to it, a tap with the spanner, and it ticks again."""
    tr = new(6.6)
    rest_r = {**REST_R, "spanner": (0, 0, 0)}
    pocket = at(pose(), "body", (1.0, 12.6, -5.4))
    dig = left_to(pocket, {"arm_l": (-10, 0, -10), "fore_l": (-40, 0, 0)})
    look = left_to((2.5, 21.5, -7.0), {"arm_l": (-60, 0, 0), "fore_l": (-90, 0, 0)})
    ear = left_to((6.0, 28.0, -1.2), {"arm_l": (-130, 0, -30), "fore_l": (-110, 0, 0)}, head=(0, 0, 16))
    shake_a = left_to((3.0, 23.0, -7.0), look)
    shake_b = left_to((2.0, 20.0, -6.5), look)
    held = at(pose(**look), "hand_l", (FIST_L[0], FIST_L[1] - 2.2, FIST_L[2]))
    tap = reach("spanner", JAWS, add(held, (-0.8, 1.2, -0.8)), {"arm_r": "xyz", "fore_r": "x", "spanner": "x"}, {"arm_r": (-50, 0, -10), "fore_r": (-90, 0, 0), "spanner": (20, 0, 0)})
    tap_up = {**tap, "spanner": (tap["spanner"][0] - 14, tap["spanner"][1], tap["spanner"][2])}
    keys(tr, [(0, REST_L), (0.3, REST_L), (0.7, dig), (0.85, dig), (1.3, look), (1.8, look), (1.95, shake_a), (2.08, shake_b), (2.21, shake_a), (2.34, shake_b),
              (2.7, ear), (3.4, ear), (3.8, look), (5.0, look), (5.4, dig), (5.55, dig), (6.0, REST_L), (tr.seconds, REST_L)])
    keys(tr, [(0, rest_r), (3.5, rest_r), (3.9, tap_up), (4.05, tap), (4.2, tap_up), (4.35, tap), (4.7, rest_r), (tr.seconds, rest_r)])
    show(tr, "watch", (0.8, 5.5))
    tr.key("hand_l", 0, 0, 0, 0)
    for t, a in ((1.0, 0), (1.3, 70), (1.8, 70), (2.6, 0), (3.6, 0), (3.8, 70), (5.0, 70), (5.3, 0), (tr.seconds, 0)):
        tr.key("hand_l", t, 0, a, 0)
    keys(tr, [(0, {"head": HEAD}), (0.6, {"head": (14, 4, 0)}), (1.3, {"head": (14, 10, 0)}), (1.8, {"head": (16, 12, 6)}), (2.6, {"head": (0, 6, 18)}),
              (3.4, {"head": (2, 8, 20)}), (3.8, {"head": (14, 10, 0)}), (4.5, {"head": (14, 10, 0)}), (4.75, {"head": (4, 8, 18)}), (5.0, {"head": (4, 8, 18)}),
              (5.4, {"head": (10, 4, 0)}), (6.0, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, {"body": BODY}), (1.3, {"body": (2, 6, 0)}), (3.8, {"body": (2, 4, 0)}), (5.2, {"body": BODY}), (tr.seconds, {"body": BODY})])
    tr.show("eyes", [(0, None), (1.3, "eyes_half"), (1.9, "eyes_wide"), (2.6, "eyes_right"), (3.4, "eyes_half"), (4.05, "eyes_shut"), (4.15, None), (4.35, "eyes_shut"),
                     (4.45, None), (4.75, "eyes_right"), (5.0, "eyes_happy"), (5.6, None)])
    tr.show("mouth", [(0, None), (1.3, "mouth_pout"), (1.9, "mouth_o"), (2.6, "mouth_pout"), (3.5, None), (4.75, "mouth_o"), (5.0, "mouth_grin"), (5.8, None)])
    return tr


def drop_bolt():
    """A bolt drops out of his apron. Down he goes for it, all of him, and up again with a groan: and the next one drops.
    That one gets a kick."""
    from .moves import place_at
    import anim
    tr = new(7.4)
    pocket_w = lambda t: at(tr.at(t), "body", (1.0, 12.4, -5.4))
    legs, drop = crouch(5.5)
    down_body = (50, 6, 0)
    reach_down = left_to(np.subtract((4.0, 2.0, -9.5), drop), {"arm_l": (-60, 0, -10), "fore_l": (-10, 0, 0)}, body=down_body)
    low = at(pose(body=down_body, **legs, **reach_down), "hand_l", (FIST_L[0], FIST_L[1] - 1.4, FIST_L[2])) + np.asarray(drop)
    floor1 = (round(float(low[0]), 2), 0.7, round(float(low[2]), 2))        # where his fist gets to: that is where it fell
    hold = left_to((4.0, 18.5, -6.0), {"arm_l": (-40, 0, 0), "fore_l": (-80, 0, 0)})
    pocket = at(pose(), "body", (1.0, 12.6, -5.4))
    dig = left_to(pocket, {"arm_l": (-10, 0, -10), "fore_l": (-40, 0, 0)})
    stand = {"leg_r": (0, 0, 4), "shin_r": (0, 0, 0), "leg_l": (0, 0, -4), "shin_l": (0, 0, 0)}
    kick = {"leg_r": (-36, 0, 2), "shin_r": (10, 0, 0), "leg_l": (0, 0, -4), "shin_l": (0, 0, 0)}
    back = {"leg_r": (14, 0, 4), "shin_r": (24, 0, 0), "leg_l": (0, 0, -4), "shin_l": (0, 0, 0)}
    keys(tr, [(0, stand), (1.2, stand), (1.9, legs), (2.5, legs), (3.4, stand), (5.3, stand), (5.55, back), (5.75, kick), (6.1, stand), (tr.seconds, stand)])
    for t, y in ((0, 0), (1.2, 0), (1.9, drop[1]), (2.5, drop[1]), (3.4, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, y, 0)
    keys(tr, [(0, {"body": BODY}), (0.5, {"body": (6, 0, 0)}), (1.2, {"body": (4, 0, 0)}), (1.9, {"body": down_body}), (2.5, {"body": down_body}),
              (3.4, {"body": (-8, 0, 0)}), (3.8, {"body": (-4, 0, 0)}), (4.5, {"body": (4, 0, 0)}), (5.3, {"body": (-2, 0, 0)}), (5.75, {"body": (-6, 0, 2)}),
              (6.3, {"body": BODY}), (tr.seconds, {"body": BODY})])
    keys(tr, [(0, REST_L), (1.3, REST_L), (1.9, reach_down), (2.5, reach_down), (3.4, hold), (4.6, hold), (4.85, dig), (5.0, dig), (5.4, REST_L), (6.3, REST_L),
              (tr.seconds, REST_L)])
    keys(tr, [(0, {"head": HEAD}), (0.45, {"head": (14, 8, 0)}), (0.9, {"head": (22, 10, 0)}), (1.9, {"head": (-10, 4, 0)}), (2.5, {"head": (-8, 4, 0)}),
              (3.4, {"head": (-12, 0, 6)}), (3.9, {"head": (-6, 0, 0)}), (4.1, {"head": (20, 8, 0)}), (4.6, {"head": (6, 0, -8)}), (5.3, {"head": (22, -6, 0)}),
              (5.9, {"head": (10, 30, 0)}), (6.5, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    # the first bolt: out of the pocket, onto the snow, into his fist, into the pocket again
    p0 = pocket_w(0.3)
    for k in range(7):
        u = k / 6
        place_at(tr, round(0.3 + 0.05 * k, 2), "bolt1", tuple(np.array(p0) * (1 - u) + np.array(floor1) * u + np.array([0, 3 * u * (1 - u), 0])), anim.rot(90 * u, 0, 0))
    for t, y in ((0.65, 0.9), (0.75, 0)):
        place_at(tr, t, "bolt1", add(floor1, (0, y, 0)), anim.rot(90, 0, 0))
    place_at(tr, 2.2, "bolt1", floor1, anim.rot(90, 0, 0))
    for t in (2.25, 2.3, 2.35, 2.4):                                   # picked up
        u = (t - 2.2) / 0.25
        place_at(tr, t, "bolt1", tuple(np.array(floor1) * (1 - u) + at(tr.at(t), "hand_l", (FIST_L[0], FIST_L[1] - 1.4, FIST_L[2])) * u), anim.rot(90, 0, 0))
    for t in np.arange(2.45, 4.95, 0.05):
        t = round(t, 2)
        place_at(tr, t, "bolt1", at(tr.at(t), "hand_l", (FIST_L[0], FIST_L[1] - 1.4, FIST_L[2])), anim.rot(90, 0, 0))
    show(tr, "bolt1", (0.3, 4.95))
    # the second: out of the pocket as he stands up, and off with the boot
    floor2 = (-1.0, 0.7, -7.5)
    p1 = pocket_w(3.55)
    for k in range(7):
        u = k / 6
        place_at(tr, round(3.55 + 0.05 * k, 2), "bolt2", tuple(np.array(p1) * (1 - u) + np.array(floor2) * u + np.array([0, 3 * u * (1 - u), 0])), anim.rot(90 * u, 0, 0))
    for t, y in ((3.9, 0.9), (4.0, 0)):
        place_at(tr, t, "bolt2", add(floor2, (0, y, 0)), anim.rot(90, 0, 0))
    place_at(tr, 5.72, "bolt2", floor2, anim.rot(90, 0, 0))
    for k in range(1, 9):
        u = k / 8
        place_at(tr, round(5.72 + 0.05 * k, 2), "bolt2", add(floor2, (-40 * u, 14 * u - 6 * u * u, -60 * u)), anim.rot(90 + 400 * u, 0, 0))
    show(tr, "bolt2", (3.55, 6.12))
    for b in ("bolt1", "bolt2"):
        tr.size(b, 0, 1.6)
    breath(tr, "breath1", 2.0, 2.8, out=3, rise=1.0, sizes=(0.3, 1.0, 1.2, 0.1))
    breath(tr, "breath2", 4.6, 5.4, out=3.5, rise=-0.5, sizes=(0.3, 1.2, 1.4, 0.1))
    tr.show("eyes", [(0, None), (0.35, "eyes_wide"), (0.8, "eyes_half"), (1.9, "eyes_shut"), (2.4, "eyes_half"), (3.4, "eyes_shut"), (3.7, "eyes_wide"),
                     (4.6, "eyes_half"), (5.3, None), (5.75, "eyes_happy"), (6.6, None)])
    tr.show("mouth", [(0, None), (0.35, "mouth_o"), (0.8, "mouth_pout"), (1.9, "mouth_wide"), (2.5, "mouth_o"), (3.4, None), (3.7, "mouth_o"), (4.6, "mouth_pout"),
                      (5.3, None), (5.75, "mouth_grin"), (6.7, None)])
    return tr
