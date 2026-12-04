"""Her small moments after the first ten: a few seconds each, nothing conjured but a little
light now and then. Each function builds one movement; ACTS lists them as idles.ACTS does.
"""
import anim
from anim import Tracks
from .figure import FIGURE as figure
import math

import numpy as np

from .stage import HEAD, HOLD, REST, appear, arc, along, arm_to, blend, blinks, body, fist_r, grip, hand, head, held, home, left, pin, right, staff_keys, where


def shoulder_snow():
    """A clump of snow drops on her shoulder. She looks at it, offended, shrugs it, it stays; she flicks it off."""
    tr = Tracks(5.4)
    land = (5.7, 25.6, -0.2)                                    # the top of her left shoulder
    front = {"arm_l": (-50, 0, 4), "fore_l": (-116, 0, 0)}     # the hand before the shoulder, fingers on the snow
    flick = {"arm_l": (-44, 0, 30), "fore_l": (-70, 0, 0)}     # and away
    for t, p in ((0, REST), (2.35, REST), (2.85, front), (3.0, front), (3.12, flick), (3.3, flick), (3.95, {"arm_l": (-6, 0, -10), "fore_l": (-30, 0, 0)}),
                 (4.5, REST), (tr.seconds, REST)):
        left(tr, t, p)
    # the shrug that does not help: the shoulder jerks up twice
    for t, d in ((0, 0), (1.45, 0), (1.58, 1.3), (1.72, 0.1), (1.84, 1.3), (2.0, 0), (tr.seconds, 0)):
        tr.move("arm_l", t, 0, d, 0)
    body(tr, [(0, 0, 0, 0), (0.3, 0, 0, 0), (0.42, 4, 0, -4), (0.62, 1, 0, -1), (1.0, 2, 6, 0), (1.45, 2, 6, 0), (1.58, 1, 6, 3), (1.72, 2, 6, 0),
              (1.84, 1, 6, 3), (2.0, 2, 6, 0), (2.8, 3, 10, 0), (3.12, 1, 4, -2), (3.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    head(tr, [(0, *HEAD), (0.3, *HEAD), (0.42, 10, 0, 7), (0.62, 6, 6, 4),
              (0.95, 16, 22, -12), (1.3, 14, 20, -10),                         # what was that? the head pulls away from the cold
              (1.58, 14, 20, -14), (1.72, 14, 20, -10), (1.84, 14, 20, -14), (2.0, 14, 20, -10),
              (2.3, 0, 4, 2),                                                 # a look at whoever watches: really?
              (2.6, 16, 22, -10), (3.1, 16, 24, -10),
              (3.35, -2, 10, 3), (3.6, -6, 4, 5), (4.4, *HEAD), (tr.seconds, *HEAD)])
    # the clump falls from a branch above and lands on her; the flick sends it off in a puff
    pin(tr, "air_a", along([(0, (land[0] + 0.4, 46, land[2] - 0.5)), (0.36, land)]), 0, 0.36)
    appear(tr, ["snow_bits"], [(0, True), (0.36, False)])
    appear(tr, ["shoulder_snow"], [(0.36, True), (3.06, False)])
    path = arc(3.06, 3.9, (7.0, 26.2, -1.6), (14.0, 0.5, -4.0), 3.0)
    pin(tr, "air_b", lambda t: land if t < 3.06 else path(t), 0.3, 3.9)
    appear(tr, ["powder"], [(0.36, True), (0.62, False), (3.06, True), (3.9, False)])
    for t, s in ((0, 0.4), (0.36, 0.4), (0.62, 1.0), (3.06, 0.6), (3.5, 1.0), (3.9, 1.3)):
        tr.size("air_b", t, s)
    tr.show("eyes", [(0, None), (0.36, "eyes_shut"), (0.62, None), (0.85, "eyes_right"), (1.5, "eyes_half"), (2.2, None), (2.3, "eyes_half"), (2.5, "eyes_right"), (3.2, None)]
            + blinks([3.3]) + [(3.5, "eyes_happy"), (4.3, None)])
    tr.show("mouth", [(0, None), (0.38, "mouth_o"), (0.62, None), (1.0, "mouth_pout"), (3.2, None), (3.5, "mouth_smile"), (4.4, None)])
    return tr


def float_crystal(tr, there, t0, t1, t2, t3, bob=0.25):
    """The crystal rises out of its fork (t0), floats to `there` (t1), hovers there with a little bob, and floats back (t2 to t3)."""
    def fork(t):
        return tuple(home(tr, t, "crystal"))

    def hover(t):
        return (there[0], there[1] + bob * math.sin((t - t1) * 4.0), there[2])

    out = blend(fork, hover, t0, t1)
    back = blend(hover, fork, t2, t3)
    pin(tr, "crystal", lambda t: out(t) if t < t2 else back(t), t0, t3)
    tr.move("crystal", t0 - 0.05, 0, 0, 0)
    tr.move("crystal", t3 + 0.05, 0, 0, 0)


def polish():
    """The crystal has gone dull: she calls it down, breathes on it, rubs it bright and sends it home."""
    tr = Tracks(6.4)
    there = (4.8, 26.4, -8.6)                                   # before her, to her left, at the height of her mouth
    for t, y in ((0, 0), (0.7, 0), (1.6, 200), (4.0, 290), (4.9, 0), (tr.seconds, 0)):         # wound back on the way home: the game eases every angle to rest at the end
        tr.key("crystal", t, 0, y, 0)
    point = (5.5, 12.4, -2.0)                                   # the palm, near the fingers
    under = hand((there[0] + 0.6, there[1] - 2.0, there[2] + 0.4), {"arm_l": (-60, 0, -10), "fore_l": (-60, 0, 0)}, point, free={"arm_l": "xz", "fore_l": "x"})
    rubs = []
    for k in range(9):                                          # two rounds and a bit, the palm going round before the crystal
        a = -k * 2 * math.pi / 4
        rubs.append(hand((there[0] + 0.6 + 1.1 * math.cos(a), there[1] + 0.3 + 1.1 * math.sin(a), there[2] - 1.0), under, point, free={"arm_l": "xz", "fore_l": "x"}))
    for t, p in ((0, REST), (1.2, REST), (1.8, under), (2.45, under)):
        left(tr, t, p)
    for k, p in enumerate(rubs):
        left(tr, 2.6 + k * 0.14, p)
    for t, p in ((3.95, under), (4.1, under), (4.9, {"arm_l": (-20, 0, -8), "fore_l": (-50, 0, 0)}), (5.6, REST), (tr.seconds, REST)):
        left(tr, t, p)
    head(tr, [(0, *HEAD), (0.3, -16, -14, 0), (0.7, -16, -14, 0),       # up at the crystal: dull
              (1.6, 8, 24, 0), (1.9, 4, 26, -4), (2.1, 10, 28, 4),         # it comes to her; she leans in to breathe
              (2.5, 8, 26, 0), (3.9, 8, 26, -3),
              (4.15, 4, 10, 6), (4.6, -14, -10, 0), (4.95, -18, -14, 0),   # she sees it home
              (5.4, -2, 0, 4), (6.0, *HEAD), (tr.seconds, *HEAD)])
    body(tr, [(0, 0, 0, 0), (1.6, 0, 0, 0), (2.0, 5, 12, -2), (2.4, 3, 12, -2), (3.9, 3, 12, -2), (4.4, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    float_crystal(tr, there, 0.7, 1.6, 4.0, 4.9)
    appear(tr, ["frost"], [(2.0, True), (3.2, False)])
    appear(tr, ["glint"], [(3.35, True), (3.95, False)])
    tr.value("glow", [(0, 0), (3.3, 0), (3.45, 0.7), (3.95, 0.2), (4.9, 0), (tr.seconds, 0)])
    tr.show("eyes", [(0, None), (0.25, "eyes_half"), (0.9, None)] + blinks([1.3]) + [(1.85, "eyes_shut"), (2.3, None), (2.5, "eyes_half"), (3.3, "eyes_wide"), (3.6, "eyes_happy"),
                     (4.3, None)] + blinks([5.5]))
    tr.show("mouth", [(0, None), (0.3, "mouth_pout"), (0.9, None), (1.85, "mouth_wide"), (2.0, "mouth_o"), (2.3, None), (2.6, "mouth_pout"), (3.3, "mouth_o"), (3.55, "mouth_grin"),
                      (4.4, "mouth_smile"), (5.5, None)])
    return tr


HIP = {"arm_l": (40, -93, -12), "fore_l": (-82, 0, 0)}         # her left fist on her hip, the elbow out


def flutter(t0, t1, a, b, every=0.2):
    """Rows of (t, value) that beat between a and b while the wind blows."""
    out, t, k = [], t0, 0
    while t < t1:
        out.append((round(t, 3), a if k % 2 == 0 else b))
        t += every * (1.0 + 0.25 * ((k * 7) % 3 - 1))          # not quite even, as wind is not
        k += 1
    return out


def gust():
    """A gust of wind: the cape flies, the hat lifts, she claps it down and holds on, then shivers it off."""
    tr = Tracks(5.8)
    hat = arm_to((5.0, 33.0, -2.0), {"arm_l": (-120, 0, -20), "fore_l": (-60, 0, 0)})       # her hand flat on the brim
    press = arm_to((4.8, 32.4, -2.0), hat)
    hug = hand((-3.6, 21.0, -5.4), {"arm_l": (-70, -60, 0), "fore_l": (-90, 0, 0)}, point=(5.5, 12.6, -1.6))       # the hand on her other arm, the forearm before her chest
    for t, p in ((0, REST), (0.45, REST), (0.75, hat), (0.95, press), (2.3, press), (2.55, {"arm_l": (-50, 0, -70), "fore_l": (-30, 0, 0)}), (2.85, hug), (3.9, hug),
                 (4.6, REST), (tr.seconds, REST)):
        left(tr, t, p)
    # the wind comes from her left: what hangs blows to her right, what stands bends with it
    blow, calm = 0.3, 2.4
    tr.keys("cape", [(0, 0, 0, 0), (blow, 0, 0, 0), (blow + 0.25, 38, 0, 16)] + [(t, x, 0, 10 + x / 4) for t, x in flutter(blow + 0.45, calm, 28, 42)]
            + [(calm + 0.35, -4, 0, -3), (calm + 0.8, 3, 0, 1), (calm + 1.2, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("hair", [(0, 0, 0, 0), (blow, 0, 0, 0), (blow + 0.25, 30, 0, 40)] + [(t, 24, 0, z) for t, z in flutter(blow + 0.45, calm, 32, 46)]
            + [(calm + 0.4, -4, 0, -10), (calm + 0.85, 2, 0, 4), (calm + 1.3, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("skirt", [(0, 0, 0, 0), (blow, 0, 0, 0), (blow + 0.3, 0, 0, 5)] + [(t, 0, 0, z) for t, z in flutter(blow + 0.5, calm, 3, 6)] + [(calm + 0.4, 0, 0, -1), (calm + 1.0, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("hat_mid", [(0, 0, 0, 0), (blow, 0, 0, 0), (blow + 0.25, 0, 0, -20)] + [(t, 0, 0, z) for t, z in flutter(blow + 0.45, calm, -14, -24)]
            + [(calm + 0.35, 0, 0, 8), (calm + 0.8, 0, 0, -3), (calm + 1.2, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("hat_tip", [(0, 0, 0, 0), (blow, 0, 0, 0), (blow + 0.25, 0, 0, -44)] + [(t, 0, 0, z) for t, z in flutter(blow + 0.4, calm, -30, -50, 0.16)]
            + [(calm + 0.3, 0, 0, 22), (calm + 0.7, 0, 0, -8), (calm + 1.1, 0, 0, 3), (calm + 1.5, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    # the hat lifts off her head on the windward side until her hand comes down on it
    tr.keys("hat", [(0, 0, 0, 0), (blow, 0, 0, 0), (0.55, -10, 0, -14), (0.75, -14, 0, -18), (0.95, 0, 0, 0), (2.3, 0, 0, 0), (2.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    for t, d in ((0, 0), (blow, 0), (0.55, 1.4), (0.75, 2.0), (0.95, 0), (tr.seconds, 0)):
        tr.move("hat", t, 0, d, 0)
    shiver = [(0, 0, 0, 0), (blow, 0, 0, 0), (blow + 0.3, 4, 0, 6), (calm, 4, 0, 6), (calm + 0.35, 3, 0, 0)]
    for i in range(12):                                         # the cold runs through her
        shiver.append((round(calm + 0.45 + i * 0.05, 3), 3, 0, 1.8 if i % 2 == 0 else -1.8))
    shiver += [(3.4, 2, 0, 0), (3.9, 4, 0, 0), (4.4, -1, 0, 0), (4.9, 0, 0, 0), (tr.seconds, 0, 0, 0)]
    body(tr, shiver)
    head(tr, [(0, *HEAD), (blow, *HEAD), (blow + 0.25, 8, -10, 8), (0.95, 12, -14, 6), (calm, 12, -14, 6),
              (calm + 0.4, 6, 0, 2), (3.4, 6, 0, 2), (3.9, 2, 0, 4), (4.3, -6, 0, 4), (5.0, *HEAD), (tr.seconds, *HEAD)])
    # snow blown past her
    pin(tr, "air_b", along([(blow - 0.05, (34, 31, -9)), (blow + 0.8, (-30, 25, -6))]), blow - 0.05, blow + 0.8)
    pin(tr, "air_a", along([(blow + 0.4, (30, 20, -11)), (blow + 1.3, (-34, 15, -8))]), blow + 0.4, blow + 1.3)
    appear(tr, ["powder"], [(blow - 0.05, True), (blow + 0.8, False)])
    appear(tr, ["snow_bits"], [(blow + 0.4, True), (blow + 1.3, False)])
    tr.size("air_b", 0, 1.2)
    tr.show("eyes", [(0, None), (blow + 0.05, "eyes_wide"), (0.75, "eyes_shut"), (1.5, "eyes_half"), (calm + 0.3, "eyes_shut"), (3.4, None), (3.9, "eyes_half"), (4.4, None)] + blinks([5.1]))
    tr.show("mouth", [(0, None), (blow + 0.05, "mouth_o"), (0.75, "mouth_pout"), (calm + 0.3, "mouth_grin"), (3.4, None), (3.9, "mouth_o"), (4.4, "mouth_smile"), (5.2, None)])
    return tr


def lean_staff():
    """She plants the staff out to her side and leans her weight on it, a hand on her hip, and looks out over the snow."""
    tr = Tracks(6.6)
    out = grip((-11.4, 15.0, -4.2), body=(0, 0, -6))
    planted = grip((-11.6, 14.3, -4.2), out, body=(0, 0, -7))
    for t, p in ((0, HOLD), (0.4, HOLD), (0.95, out), (1.1, planted), (5.0, planted), (5.6, HOLD), (tr.seconds, HOLD)):
        held(tr, t, p)
    hip = HIP
    for t, p in ((0, REST), (1.1, REST), (1.6, hip), (5.0, hip), (5.6, REST), (tr.seconds, REST)):
        left(tr, t, p)
    for t, d in ((0, 0), (0.9, 0), (1.4, -0.7), (5.0, -0.7), (5.6, 0), (tr.seconds, 0)):
        tr.move("root", t, d, 0, 0)
    body(tr, [(0, 0, 0, 0), (0.5, 0, 0, 0), (1.1, 0, -4, -6), (1.3, 1, -4, -7.5), (1.8, 0, -4, -7), (2.6, -2, -4, -6), (3.4, 0, -4, -7), (4.2, -1, -4, -6.5),
              (5.0, 0, -4, -7), (5.3, 2, 0, -2), (5.7, 0, 0, 1), (6.0, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    head(tr, [(0, *HEAD), (0.5, 8, -6, 4), (1.1, 10, -8, 4),                               # down at where the staff goes
              (1.6, -4, 22, -10), (2.6, -8, 28, -12), (3.4, -6, 34, -10), (4.2, -8, 26, -12),   # out over the snow, at ease
              (4.6, -2, 6, -6), (5.2, 2, 0, -4), (5.8, -3, 0, 3), (tr.seconds, *HEAD)])
    tr.keys("chest", [(0, 0, 0, 0), (2.2, 0, 0, 0), (2.7, -4, 0, 0), (3.3, 1, 0, 0), (3.8, 0, 0, 0), (tr.seconds, 0, 0, 0)])   # a long, content breath
    appear(tr, ["powder"], [(1.08, True), (1.4, False)])
    pin(tr, "air_b", lambda t: tuple(where(tr, t, "staff", (-5.5, -1.0, 0)) + (0, 0.5, 0)), 1.05, 1.45)
    for t, sz in ((0, 0.2), (1.08, 0.25), (1.4, 0.8)):
        tr.size("air_b", t, sz, sz * 0.4, sz)
    tr.show("eyes", [(0, None), (0.5, "eyes_left"), (1.15, None), (1.6, "eyes_right"), (2.4, "eyes_half"), (2.65, "eyes_shut"), (3.3, "eyes_half"), (4.3, None)]
            + blinks([4.9]) + [(5.3, "eyes_happy"), (5.9, None)])
    tr.show("mouth", [(0, None), (1.6, "mouth_smile"), (2.6, "mouth_o"), (3.3, "mouth_smile"), (4.6, None), (5.3, "mouth_smile"), (6.0, None)])
    return tr


def regrip():
    """She shifts her weight, the staff slips in her fist, she catches it, hoists it and plants it with a thump."""
    tr = Tracks(5.0)
    fist = np.array(fist_r())
    low = grip(tuple(fist + (-1.2, -3.2, -0.8)))                # the foot of the staff on the snow, a little out
    caught = grip(tuple(fist + (0, -0.8, -0.2)))
    for t, p in ((0, HOLD), (0.55, HOLD), (0.75, caught), (1.0, HOLD), (1.15, HOLD), (1.75, low), (1.82, low), (2.4, HOLD), (tr.seconds, HOLD)):
        held(tr, t, p)
    # the slip: the staff drops through her fist and stops
    slip = [(0, 0), (0.5, 0), (0.66, -2.6), (0.74, -2.2), (0.8, -2.4), (1.05, -2.4), (1.4, 0.4), (1.55, 0), (tr.seconds, 0)]
    pin(tr, "staff", lambda t: tuple(home(tr, t, "staff") + (0, anim.curve(slip, t), 0)), 0.45, 1.6)
    tr.move("staff", 0.4, 0, 0, 0)
    tr.move("staff", 1.65, 0, 0, 0)
    for t, d in ((0, 0), (0.25, 0), (0.6, -0.5), (1.2, -0.5), (2.6, 0.5), (3.4, 0.5), (4.3, 0), (tr.seconds, 0)):
        tr.move("root", t, d, 0, 0)
    body(tr, [(0, 0, 0, 0), (0.25, 0, 0, 0), (0.6, 0, 0, 1), (0.72, 4, 0, 1), (1.0, 1, 0, 1), (1.75, 4, 0, 1), (1.82, 2, 0, 1.5), (2.0, 3, 0, 1),
              (2.6, -1, 2, 2), (3.4, -1, 2, 2), (4.3, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    head(tr, [(0, *HEAD), (0.3, *HEAD), (0.66, 12, -10, 4), (1.1, 10, -10, 5), (1.5, -4, -4, 2), (1.8, 8, -6, 2), (1.9, 4, -6, 2),
              (2.4, 6, 0, 3), (2.65, -4, 0, 6), (2.9, 2, 0, 5), (3.6, -1, 0, 5), (4.4, *HEAD), (tr.seconds, *HEAD)])
    appear(tr, ["powder"], [(1.8, True), (2.15, False)])
    foot = lambda t: tuple(where(tr, t, "staff", (-5.5, -1.0, 0)) + (0, 0.6, 0))
    pin(tr, "air_b", foot, 1.75, 2.2)
    for t, s in ((0, 0.2), (1.8, 0.25), (2.15, 0.9)):
        tr.size("air_b", t, s, s * 0.5, s)
    tr.value("glow", [(0, 0), (1.8, 0), (1.86, 0.6), (2.3, 0), (tr.seconds, 0)])
    tr.show("eyes", [(0, None), (0.62, "eyes_wide"), (0.95, "eyes_left"), (1.45, None), (1.8, "eyes_shut"), (1.95, None), (2.5, "eyes_happy"), (3.5, None)] + blinks([4.4]))
    tr.show("mouth", [(0, None), (0.62, "mouth_o"), (1.0, "mouth_pout"), (1.45, None), (1.78, "mouth_grin"), (2.0, None), (2.5, "mouth_smile"), (3.6, None)])
    return tr


def mirror():
    """Nobody is looking: she calls the crystal down as a mirror, sets her fringe right, and winks at herself."""
    tr = Tracks(6.6)
    there = (-5.2, 28.6, -10.0)                                  # at her right, the height of her eyes
    brow_l = (2.8, 31.0, -6.4)                                   # the fingertips just before her fringe
    brow_r = (0.4, 31.2, -6.6)
    tip = (5.5, 12.4, -1.2)
    a = hand(brow_l, {"arm_l": (-130, 0, -10), "fore_l": (-70, 0, 0)}, point=tip, free={"arm_l": "xz", "fore_l": "x"})
    b = hand(brow_r, a, point=tip, free={"arm_l": "xz", "fore_l": "x"})
    hip = HIP
    for t, p in ((0, REST), (1.4, REST), (1.9, a), (2.15, b), (2.35, a), (2.6, b), (2.85, a), (3.25, hip), (4.6, hip), (5.4, REST), (tr.seconds, REST)):
        left(tr, t, p)
    head(tr, [(0, *HEAD), (0.25, -2, 30, 0), (0.6, -2, 30, 0), (0.75, -2, -24, 0), (1.05, -2, -24, 0),       # nobody about?
              (1.4, 2, -20, 0), (1.9, 4, -22, 6), (2.6, 2, -22, -4), (2.9, 0, -24, 0),
              (3.2, -2, -20, 10), (3.5, -2, -20, 10), (3.7, 0, -26, -8), (4.0, 0, -26, -8),                       # this side, that side
              (4.2, 2, -22, 6), (4.7, 2, -22, 6), (5.1, -10, -12, 0), (5.6, *HEAD), (tr.seconds, *HEAD)])
    body(tr, [(0, 0, 0, 0), (1.2, 0, 0, 0), (1.6, 0, -8, 0), (3.1, 0, -8, 0), (3.3, 0, -10, 3), (4.7, 0, -10, 3), (5.4, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    float_crystal(tr, there, 1.0, 1.7, 4.75, 5.5, bob=0.15)
    for t, y in ((0, 0), (1.0, 0), (1.7, 135), (4.75, 135), (5.5, 0), (tr.seconds, 0)):
        tr.key("crystal", t, 0, y, 0)
    appear(tr, ["wink"], [(4.2, True), (4.6, False)])
    appear(tr, ["blush"], [(4.2, True), (5.3, False)])
    tr.show("eyes", [(0, None), (0.25, "eyes_right"), (0.7, None), (0.8, "eyes_left"), (1.2, None), (1.45, "eyes_left"), (2.9, None), (3.2, "eyes_left"), (4.15, None), (4.6, "eyes_happy"), (5.3, None)]
            + blinks([3.05, 6.0]))
    tr.show("mouth", [(0, None), (1.5, "mouth_pout"), (2.9, None), (3.2, "mouth_grin"), (3.65, "mouth_pout"), (4.15, "mouth_smile"), (5.5, None)])
    return tr


ACTS = {
    "shoulder_snow": (shoulder_snow, "small", 3),
    "polish": (polish, "small", 2),
    "gust": (gust, "small", 2),
    "lean_staff": (lean_staff, "small", 2),
    "regrip": (regrip, "small", 3),
    "mirror": (mirror, "small", 2),
}
