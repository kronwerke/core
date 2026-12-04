"""Her magic, small and big: the crystal off on its own, a snowflake and a flame in her hand, a
ring of runes, a staff that stands by itself. Each function builds one movement; ACTS lists them
as idles.ACTS does.
"""
import math

import numpy as np

import anim
from anim import Tracks
from .figure import FIGURE as figure
from .small import HIP, float_crystal
from .stage import (HEAD, HOLD, REST, appear, arc, along, blend, blinks, body, fist_r, grip, hand, head, held, home, left, pin,
                    settled, where)

PALM_UP = {"arm_l": (-40, 0, -16), "fore_l": (-62, 0, 0)}     # her left hand held out before her, palm up


def palm(tr, t):
    """Where her palm is at a moment: the joint of the bone that holds what lies in it."""
    return np.array(where(tr, t, "palm"))


def crystal_orbit():
    """She beckons the crystal out of its fork; it circles her open hand, and she flicks it home."""
    tr = Tracks(6.4)
    for t, p in ((0, REST), (0.3, REST), (0.8, PALM_UP), (0.95, {"arm_l": (-34, 0, -14), "fore_l": (-92, 0, 0)}), (1.1, PALM_UP), (4.4, PALM_UP),
                 (4.62, {"arm_l": (-40, 0, -6), "fore_l": (-110, 0, 0)}), (4.78, {"arm_l": (-24, 0, -24), "fore_l": (-60, 0, 0)}), (5.6, REST), (tr.seconds, REST)):
        left(tr, t, p)
    start, stop = 1.55, 4.45

    def orbit(t):
        c = palm(tr, t) + (0.4, 2.6, -1.0)
        a = (t - start) * 2 * math.pi / 1.1
        r = 2.8 + 0.3 * math.sin(a * 0.5)
        return tuple(c + (r * math.cos(a), 1.2 * math.sin(a), r * math.sin(a)))   # a tilted ring, so it shows as a ring from the front

    def fork(t):
        return tuple(home(tr, t, "crystal"))

    up = lambda t: tuple(np.array(fork(t)) + (0, 2.0 * min(1.0, (t - 0.9) / 0.25), 0))
    over = blend(up, orbit, 1.15, start)
    back = arc(stop, 5.15, (0, 0, 0), (0, 0, 0), 4.0)

    def path(t):
        if t < 1.15:
            return up(t)
        if t < stop:
            return over(t)
        u = min(1.0, (t - stop) / 0.7)
        a, b = np.array(orbit(stop)), np.array(fork(t))
        return tuple(a + (b - a) * (u * u * (3 - 2 * u)) + (0, 4.0 * 4 * u * (1 - u), 0))

    pin(tr, "crystal", path, 0.9, 5.15)
    tr.move("crystal", 0.85, 0, 0, 0)
    tr.move("crystal", 5.2, 0, 0, 0)
    spin = [(0, 0), (0.9, 0)]
    for i in range(1, 30):
        t = 0.9 + i * 0.15
        if t > 5.2:
            break
        spin.append((round(t, 3), 30.0 * i * (2 if start < t < stop else 1)))
    spin += [(5.3, spin[-1][1] + 20), (tr.seconds, spin[-1][1] + 20)]
    tr.keys("crystal", [(t, 0, y, 0) for t, y in spin])
    for t, s in ((0, 1), (5.15, 1), (5.25, 1.3), (5.4, 1)):      # it clicks home
        tr.size("crystal", t, s)
    tr.value("glow", [(0, 0), (0.9, 0), (1.5, 0.9), (4.4, 0.9), (5.2, 0.5), (5.6, 0), (tr.seconds, 0)])
    head(tr, [(0, *HEAD), (0.3, -14, -12, 0), (0.8, 4, 10, 0), (1.3, 8, 16, 4),
              (2.0, 4, 22, 2), (2.55, 6, 8, -2), (3.1, 4, 22, 2), (3.65, 6, 8, -2), (4.2, 6, 16, 0),   # her eyes go round with it
              (4.7, -12, -6, 0), (5.2, -16, -12, 0), (5.7, *HEAD), (tr.seconds, *HEAD)])
    body(tr, [(0, 0, 0, 0), (0.8, 0, 6, 0), (4.4, 0, 6, 0), (4.8, -1, -2, 0), (5.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    eyes = [(0, None), (0.3, "eyes_left"), (0.8, None), (1.1, "eyes_wide")]
    t = 1.75
    while t < 4.2:
        eyes += [(round(t, 3), "eyes_right"), (round(t + 0.55, 3), "eyes_left")]
        t += 1.1
    eyes += [(4.3, "eyes_happy"), (4.7, "eyes_left"), (5.3, None)] + blinks([5.8])
    tr.show("eyes", eyes)
    tr.show("mouth", [(0, None), (0.8, "mouth_smile"), (1.4, "mouth_o"), (1.8, "mouth_smile"), (4.6, "mouth_grin"), (5.6, None)])
    return tr


def flake_blow():
    """A snowflake grows in her palm; she turns it, admires it, and blows it away over the square."""
    tr = Tracks(6.6)
    lift = {"arm_l": (-46, 0, -6), "fore_l": (-100, 0, 0)}     # brought up towards her mouth
    wave_a, wave_b = WAVE
    for t, p in ((0, REST), (0.3, REST), (0.8, PALM_UP), (2.2, PALM_UP), (2.7, lift), (3.3, lift), (3.6, PALM_UP), (4.3, wave_a), (4.5, wave_b), (4.7, wave_a), (4.9, wave_b),
                 (5.8, REST), (tr.seconds, REST)):
        left(tr, t, p)
    for t, s in ((0, 0.05), (0.9, 0.05), (1.1, 0.3), (1.6, 0.55), (2.1, 0.68), (2.25, 0.75), (3.4, 0.75), (4.8, 0.55), (5.3, 0.15)):
        tr.size("palm", t, s)
    tr.keys("palm", [(0, 0, 0, 0), (0.9, 0, -60, 0), (1.6, 0, 20, 0), (2.2, 0, -25, 0), (2.7, 0, 10, 0), (3.4, 0, 0, 0), (4.0, 0, 90, 10), (4.6, 0, 200, -10), (5.3, 0, 330, 20)])
    tr.move("palm", 0, 0, 0, 0)

    def held_out(t):
        return tuple(palm_home(t))

    def palm_home(t):
        return home(tr, t, "palm")

    away = along([(3.4, (0, 0, 0)), (3.9, (2, 4, -6)), (4.6, (9, 11, -14)), (5.3, (16, 18, -22))])
    pin(tr, "palm", lambda t: tuple(np.array(palm_home(3.4)) + away(t)), 3.4, 5.3)
    tr.move("palm", 3.35, 0, 0, 0)
    tr.move("palm", 5.35, 0, 0, 0)
    appear(tr, ["flake"], [(0.9, True), (5.3, False)])
    head(tr, [(0, *HEAD), (0.6, 14, 14, 0), (1.6, 16, 16, 8), (2.2, 14, 14, -6), (2.7, 6, 10, 0), (3.1, 2, 10, 0), (3.4, 6, 10, 0),
              (4.0, -10, 20, 0), (4.6, -18, 30, -4), (5.4, -16, 32, 0), (6.0, *HEAD), (tr.seconds, *HEAD)])
    body(tr, [(0, 0, 0, 0), (0.8, 2, 6, 0), (2.7, 0, 6, 0), (3.1, -3, 6, 0), (3.4, 4, 6, 0), (3.8, 0, 8, 0), (5.0, 0, 8, 0), (5.8, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.show("eyes", [(0, None), (0.7, "eyes_wide"), (1.3, None), (1.6, "eyes_happy"), (2.2, None), (3.1, "eyes_shut"), (3.6, None), (4.0, "eyes_right"), (5.4, None)]
            + blinks([2.4, 6.0]))
    tr.show("mouth", [(0, None), (0.8, "mouth_o"), (1.3, "mouth_smile"), (2.9, "mouth_wide"), (3.1, "mouth_o"), (3.6, "mouth_smile"), (5.6, None)])
    return tr


def flame():
    """A flame in her palm to warm her face by; it flares up, she blows it out and waves the smoke away."""
    tr = Tracks(6.6)
    near = {"arm_l": (-46, 0, -8), "fore_l": (-80, 0, 0)}
    fan_a, fan_b = {"arm_l": (-50, 0, -20), "fore_l": (-80, 0, 0)}, {"arm_l": (-50, 0, -2), "fore_l": (-100, 0, 0)}
    for t, p in ((0, REST), (0.3, REST), (0.8, PALM_UP), (1.4, near), (2.8, near), (3.05, PALM_UP), (3.5, PALM_UP), (3.75, PALM_UP),
                 (4.1, fan_a), (4.3, fan_b), (4.5, fan_a), (4.7, fan_b), (5.6, REST), (tr.seconds, REST)):
        left(tr, t, p)
    sizes = [(0, 0.05, 0.05), (0.85, 0.05, 0.05), (1.0, 1.25, 1.4), (1.15, 0.9, 0.85), (1.3, 1.0, 1.0)]
    t, k = 1.3, 0
    while t < 2.85:                                           # it never burns still
        sizes.append((round(t, 3), 1.0 + 0.08 * math.sin(k * 2.1), 1.0 + 0.14 * math.sin(k * 1.7 + 1)))
        t += 0.1
        k += 1
    sizes += [(2.95, 1.2, 2.3), (3.2, 1.1, 1.9), (3.5, 1.15, 2.1), (3.65, 1.0, 1.5), (3.85, 0.05, 0.05)]
    for t, sx, sy in sizes:
        tr.size("palm", t, sx, sy, sx)
    appear(tr, ["flame", "flame_heart"], [(0.85, True), (3.85, False)])
    appear(tr, ["puff"], [(3.8, True), (5.0, False)])
    rise = lambda t: tuple(np.array(where(tr, 3.8, "palm")) + (0.3 * math.sin(t * 6) + (t - 3.8) * 4, 1.5 + (t - 3.8) * 5, -0.5 - (t - 3.8) * 3))
    pin(tr, "air_c", rise, 3.8, 5.0)
    for t, s in ((0, 0.4), (3.8, 0.4), (4.3, 0.8), (5.0, 1.1)):
        tr.size("air_c", t, s)
    head(tr, [(0, *HEAD), (0.6, 12, 12, 0), (1.0, 8, 14, 0), (1.4, 6, 12, 4), (2.0, 8, 12, -4), (2.8, 6, 12, 4),
              (2.95, -12, 6, -6), (3.3, -8, 8, -4),                                     # it flares: she pulls back
              (3.55, 6, 12, 0), (3.8, 8, 12, 0), (4.1, -2, 4, 6), (4.6, -4, 2, 8), (5.2, -4, 0, 4), (5.9, *HEAD), (tr.seconds, *HEAD)])
    body(tr, [(0, 0, 0, 0), (0.8, 0, 6, 0), (1.4, 3, 8, 0), (2.8, 3, 8, 0), (2.95, -5, 4, 0), (3.4, -3, 6, 0), (3.6, 2, 8, 0), (3.8, 4, 8, 0),
              (4.2, 0, 0, 0), (4.35, 2, 0, 0), (4.5, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.show("eyes", [(0, None), (0.8, "eyes_wide"), (1.15, None), (1.4, "eyes_happy"), (2.8, None), (2.92, "eyes_wide"), (3.55, None), (3.7, "eyes_shut"), (4.0, None),
                     (4.1, "eyes_shut"), (4.8, "eyes_half"), (5.4, None)] + blinks([1.9, 6.0]))
    tr.show("mouth", [(0, None), (0.9, "mouth_o"), (1.2, "mouth_smile"), (2.92, "mouth_wide"), (3.3, "mouth_pout"), (3.6, "mouth_o"), (3.9, None), (4.1, "mouth_open"),
                      (4.25, None), (4.4, "mouth_open"), (4.55, None), (4.9, "mouth_pout"), (5.6, None)])
    return tr


def runes():
    """She strikes the staff on the ground: a ring of runes runs out round her feet, lifts her hair and cape, and fades."""
    tr = Tracks(6.6)
    fist = np.array(fist_r())
    high = grip(tuple(fist + (0, 2.0, -0.5)))
    low = grip(tuple(fist + (-1.2, -3.2, -0.8)))
    for t, p in ((0, HOLD), (0.3, HOLD), (0.8, high), (1.0, low), (1.15, low), (4.6, low), (5.3, HOLD), (tr.seconds, HOLD)):
        held(tr, t, p)
    out = {"arm_l": (-24, 0, -44), "fore_l": (-14, 0, 0)}
    for t, p in ((0, REST), (0.9, REST), (1.5, out), (4.4, out), (5.3, REST), (tr.seconds, REST)):
        left(tr, t, p)
    for t, s in ((0, 0.05), (1.0, 0.05), (1.4, 1.5), (1.6, 1.36), (1.75, 1.4), (4.2, 1.4), (4.4, 1.55), (4.85, 0.05)):
        tr.size("ring", t, s, s, 1)
    tr.keys("ring", [(0, 0, 0, 0), (1.0, 0, 0, 0), (2.0, 0, 40, 0), (4.2, 0, 110, 0), (4.85, 0, 170, 0)])         # turning about the upright, as it lies
    appear(tr, ["runes"], [(1.0, True), (4.85, False)])
    # the magic lifts her a little and blows up from below
    for t, d in ((0, 0), (1.3, 0), (2.0, 1.2), (3.0, 1.5), (4.0, 1.3), (4.5, 1.4), (4.9, 0), (5.05, -0.2), (5.3, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, d, 0)
        tr.move("ring", t, 0, -d, 0)                         # the ring stays on the snow
    tr.keys("hair", [(0, 0, 0, 0), (1.2, 0, 0, 0), (1.8, 30, 0, 8), (2.6, 26, 0, -6), (3.4, 32, 0, 6), (4.2, 28, 0, -4), (4.7, 0, 0, 0), (5.0, -10, 0, 0), (5.4, 4, 0, 0), (5.8, 0, 0, 0)])
    tr.keys("cape", [(0, 0, 0, 0), (1.2, 0, 0, 0), (1.8, 24, 0, 0), (2.8, 18, 0, 3), (3.6, 26, 0, -3), (4.4, 20, 0, 0), (4.85, 0, 0, 0), (5.1, -6, 0, 0), (5.6, 0, 0, 0)])
    tr.keys("skirt", [(0, 0, 0, 0), (1.2, 0, 0, 0), (1.8, 0, 0, 3), (2.4, 0, 0, -3), (3.0, 0, 0, 3), (3.6, 0, 0, -3), (4.2, 0, 0, 2), (4.85, 0, 0, 0)])
    tr.keys("hat_tip", [(0, 0, 0, 0), (1.2, 0, 0, 0), (1.8, -20, 0, 0), (2.6, -14, 0, 8), (3.4, -22, 0, -6), (4.4, -16, 0, 0), (4.9, 10, 0, 0), (5.3, -4, 0, 0), (5.7, 0, 0, 0)])
    head(tr, [(0, *HEAD), (0.3, -6, -6, 0), (0.8, -4, -10, 0), (1.0, 10, -8, 0), (1.5, 14, 0, 0), (2.2, -10, 0, 0), (3.6, -12, 0, 0), (4.4, -6, 0, 0),
              (4.9, 6, 0, 0), (5.3, -2, 0, 4), (5.8, *HEAD), (tr.seconds, *HEAD)])
    body(tr, [(0, 0, 0, 0), (0.8, -3, 0, 0), (1.0, 4, 0, 0), (1.4, 0, 0, 0), (2.2, -3, 0, 0), (4.4, -3, 0, 0), (4.95, 3, 0, 0), (5.4, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.value("glow", [(0, 0), (0.95, 0), (1.05, 1.0), (1.6, 0.6), (4.2, 0.6), (4.45, 1.0), (4.9, 0), (tr.seconds, 0)])
    tr.show("eyes", [(0, None), (0.3, "eyes_half"), (1.0, "eyes_shut"), (1.5, "eyes_wide"), (2.2, "eyes_shut"), (4.3, "eyes_wide"), (4.95, "eyes_happy"), (5.6, None)])
    tr.show("mouth", [(0, None), (0.8, "mouth_pout"), (1.0, "mouth_grin"), (1.5, "mouth_o"), (2.2, "mouth_smile"), (4.3, "mouth_o"), (4.95, "mouth_grin"), (5.7, None)])
    return tr


WAVE = ({"arm_l": (-30, 0, -130), "fore_l": (-40, 0, 0)}, {"arm_l": (-30, 0, -130), "fore_l": (-5, 0, 0)})     # a hand raised high and waving
FREE_R = {"arm_r": (4, 0, 8), "fore_r": (-12, 0, 0)}           # her right arm hanging, the fist empty
TADA_R = {"arm_r": (-40, 0, 40), "fore_r": (-30, 0, 0)}
TADA_L = {"arm_l": (-40, 0, -40), "fore_l": (-30, 0, 0)}


def staff_stand():
    """She lets go of the staff and it stands by itself. Ta-da. It wobbles, tips, and she grabs it just in time."""
    tr = Tracks(7.0)
    fist = np.array(fist_r())
    low = grip(tuple(fist + (-1.2, -3.2, -0.8)))                # the foot on the snow
    tip_at, catch = 3.55, 3.9
    # the staff on its own: its foot stays where she set it, it leans as the keys say
    lean = [(0, 0), (1.2, 0), (2.2, 0), (2.5, 2.5), (2.75, -2.0), (3.0, 3.5), (3.25, -3.0), (tip_at, 6.0), (catch, 17.0), (4.3, 4.0), (4.6, -1.5), (4.9, 0), (tr.seconds, 0)]
    tr.keys("staff", [(t, 0, 0, -z) for t, z in lean])         # it tips away from her, to her right
    for t, p in ((0, HOLD), (0.3, HOLD), (0.9, low), (1.2, low), (1.6, FREE_R), (2.2, TADA_R), (3.0, TADA_R), (3.3, FREE_R)):
        held(tr, t, p)
    # she lunges and has it: the fist goes to where the staff's grip is as it falls
    settled_tr = settled(tr)
    foot_local = np.array((0, -14.2, 0))
    foot = np.array(where(tr, 1.2, "staff")) + anim.place(figure, settled_tr.at(1.2))["staff"][0] @ foot_local

    def standing(t):
        r = anim.place(figure, settled(tr).at(t))["staff"][0]
        return tuple(foot - r @ foot_local)

    grab = grip(tuple(np.array(standing(catch)) - (-0.4, 0, 0)), {"arm_r": (-30, 0, 40), "fore_r": (-40, 0, 8)}, body=(6, -10, -8))
    for t, p in ((catch, grab), (4.6, grab), (5.4, HOLD), (tr.seconds, HOLD)):
        held(tr, t, p)
    into_hand = blend(standing, lambda t: tuple(home(tr, t, "staff")), catch - 0.2, catch + 0.3)
    pin(tr, "staff", into_hand, 1.2, catch + 0.3)
    tr.move("staff", 1.15, 0, 0, 0)
    tr.move("staff", catch + 0.35, 0, 0, 0)
    for t, d in ((0, 0), (1.2, 0), (1.8, 1.2), (3.3, 1.2), (catch, -0.4), (4.6, -0.4), (5.4, 0), (tr.seconds, 0)):
        tr.move("root", t, d, 0, 0)                              # a step away from it to admire it, and back
    brow = {"arm_l": (-130, 0, -10), "fore_l": (-80, 0, 0)}
    for t, p in ((0, REST), (1.4, REST), (2.2, TADA_L), (3.0, TADA_L), (3.4, REST), (4.2, REST), (4.6, brow), (4.85, brow), (5.5, REST), (tr.seconds, REST)):
        left(tr, t, p)
    body(tr, [(0, 0, 0, 0), (1.2, 2, 0, 0), (1.6, 0, 0, 0), (2.2, -4, 0, 0), (2.4, -2, 0, 0), (3.0, -4, 0, 0), (3.4, 2, -6, -4), (catch, 6, -10, -8),
              (4.3, 2, -4, -2), (4.6, 0, 0, 0), (5.0, -2, 0, 0), (5.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    head(tr, [(0, *HEAD), (0.4, 10, -8, 4), (1.2, 12, -8, 4), (1.7, -4, -6, 4), (2.2, -10, 0, 8), (2.6, -6, 0, 6), (2.9, 4, -22, 0),
              (3.3, 6, -28, 0), (catch, 4, -30, -6), (4.3, 0, -20, 0), (4.7, -8, 0, 6), (5.2, -4, 6, 4), (5.9, *HEAD), (tr.seconds, *HEAD)])
    appear(tr, ["blush"], [(4.5, True), (5.6, False)])
    tr.show("eyes", [(0, None), (0.4, "eyes_left"), (1.3, None), (2.0, "eyes_happy"), (2.75, None), (2.9, "eyes_left"), (3.35, "eyes_wide"), (4.3, None), (4.6, "eyes_shut"),
                     (5.0, "eyes_happy"), (5.7, None)] + blinks([6.3]))
    tr.show("mouth", [(0, None), (1.0, "mouth_pout"), (1.6, None), (2.0, "mouth_grin"), (2.75, "mouth_smile"), (3.0, "mouth_pout"), (3.35, "mouth_wide"), (3.95, "mouth_o"),
                      (4.4, None), (4.6, "mouth_o"), (5.0, "mouth_smile"), (5.8, None)])
    return tr


ACTS = {
    "crystal_orbit": (crystal_orbit, "small", 2),
    "flake_blow": (flake_blow, "small", 2),
    "flame": (flame, "small", 2),
    "runes": (runes, "small", 1),
    "staff_stand": (staff_stand, "small", 2),
}
