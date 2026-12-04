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
from .stage import (HEAD, HOLD, REST, appear, arc, along, arm_to, blend, blinks, body, fist_r, grip, hand, head, held, home, left, pin,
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
    # it spins while it circles, and spins back on the way home, so it arrives at rest: the game eases every angle back at the end
    tr.keys("crystal", [(0, 0, 0, 0), (0.9, 0, 0, 0), (start, 0, 60, 0), (stop, 0, 450, 0), (5.15, 0, 0, 0), (tr.seconds, 0, 0, 0)])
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
    brow = arm_to((2.0, 30.6, -6.8), {"arm_l": (-130, 0, -10), "fore_l": (-80, 0, 0)}, point=(5.5, 12.4, -1.2))     # the back of her wrist across her brow: phew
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


HAT_TIP = np.array(figure.PIVOT["hat_tip"], dtype=float) + (0, 6.2, -0.5)     # the very tip of her hat, as the model stands at rest


def juggle():
    """Three balls of light out of her palm, juggled; a high throw to finish, two caught, the third lands on her hat."""
    tr = Tracks(10.2)
    period, t_in, t_up = 1.0, 1.4, 5.7
    out = {"arm_l": (-46, 40, 0), "fore_l": (-46, 0, 0)}            # the hand out to her left, clear of her face
    lift = {"arm_l": (-50, 40, 0), "fore_l": (-58, 0, 0)}
    keys = [(0, REST), (0.3, REST), (0.8, out)]
    t = t_in
    while t < t_up - 0.1:                                       # the hand gives a little lift as each ball passes
        keys += [(round(t, 3), out), (round(t + period / 6, 3), lift)]
        t += period / 3
    keys += [(t_up, out), (t_up + 0.15, {"arm_l": (-66, 40, 0), "fore_l": (-80, 0, 0)}), (t_up + 0.45, out), (8.9, out), (9.6, REST), (tr.seconds, REST)]
    for t, p in keys:
        left(tr, t, p)
    names = (("air_a", "ball_a"), ("air_b", "ball_b"), ("air_c", "ball_c"))

    def loop(i):
        def at(t):
            c = palm(tr, t) + (0.4, 5.0, -1.6)
            a = 2 * math.pi * (t - t_in) / period + i * 2 * math.pi / 3 - math.pi / 2
            return tuple(c + (3.0 * math.cos(a), 4.0 * math.sin(a), 0.6 * math.sin(a)))
        return at

    catches = (6.75, 6.95)
    for i, (bone, ball) in enumerate(names):
        born = 0.85 + 0.2 * i
        rise = lambda t, born=born: tuple(palm(tr, born) + (0, 1.0 + 6.0 * (t - born), 0))
        into = blend(rise, loop(i), born + 0.05, t_in + 0.1)
        if i < 2:
            top = lambda t, i=i: tuple(np.array(loop(i)(t_up)) + (2.0 - 4.0 * i, 0, 0))
            last = catches[i]

            def throw(t, i=i, last=last):
                u = (t - t_up) / (last - t_up)
                a, b = np.array(loop(i)(t_up)), palm(tr, t) + (0, 1.2, 0)
                return tuple(a + (b - a) * u + (1.5 - 3.0 * i, 12.0 * 4 * u * (1 - u), 0))
            pin(tr, bone, lambda t, into=into, throw=throw: into(t) if t < t_up else throw(t), born, last)
            appear(tr, [ball], [(born, True), (last, False)])
        else:
            land = 7.25

            def throw(t):
                u = (t - t_up) / (land - t_up)
                a, b = np.array(loop(2)(t_up)), np.array(where(tr, t, "hat_tip", HAT_TIP)) + (0, 1.0, 0)
                return tuple(a + (b - a) * u + (0, 14.0 * 4 * u * (1 - u), 0))

            sit = lambda t: tuple(np.array(where(tr, t, "hat_tip", HAT_TIP)) + (0, 1.0, 0))
            pin(tr, bone, lambda t: into(t) if t < t_up else throw(t) if t < land else sit(t), born, 8.7)
            appear(tr, [ball], [(born, True), (8.65, False)])
    for bone, _ in names:
        for t, sz in ((0, 0.1), (0.85, 0.1), (1.2, 1.3), (tr.seconds, 1.3)):
            tr.size(bone, t, sz)
    for t, sz in ((6.6, 1.3), (catches[0], 0.3)):
        tr.size("air_a", t, sz)
    for t, sz in ((6.8, 1.3), (catches[1], 0.3)):
        tr.size("air_b", t, sz)
    appear(tr, ["puff"], [(8.65, True), (9.3, False)])
    pin(tr, "air_c", lambda t: tuple(np.array(where(tr, 8.65, "hat_tip", HAT_TIP)) + (0, 1.0 + (t - 8.65) * 3, 0)), 8.65, 9.3)
    for t, sz in ((8.6, 1.3), (8.65, 0.3), (9.3, 0.8)):
        tr.size("air_c", t, sz)
    # the hat's tip bends under the ball, and springs back when it goes
    tr.keys("hat_tip", [(0, 0, 0, 0), (7.2, 0, 0, 0), (7.35, 34, 0, 8), (7.55, 22, 0, 4), (7.7, 28, 0, 6), (8.6, 28, 0, 6), (8.75, -20, 0, -4), (9.0, 10, 0, 2), (9.3, 0, 0, 0),
                        (tr.seconds, 0, 0, 0)])
    tr.keys("hat_mid", [(0, 0, 0, 0), (7.2, 0, 0, 0), (7.4, 12, 0, 0), (8.6, 10, 0, 0), (8.8, -6, 0, 0), (9.2, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    looks = [(0, *HEAD), (0.6, 10, 12, 0), (1.2, -6, 12, 0)]
    t = t_in
    while t < t_up - 0.2:
        looks.append((round(t + 0.25, 3), -8, 14, 3))
        looks.append((round(t + 0.75, 3), -4, 12, -3))
        t += period
    looks += [(t_up, -6, 12, 0), (6.2, -26, 8, 0), (6.8, -14, 12, 0), (7.25, -24, 0, 0), (7.7, -28, 0, 6), (8.4, -4, 0, 8), (8.7, -2, 0, 6), (9.2, -4, 0, 4), (9.8, *HEAD),
              (tr.seconds, *HEAD)]
    head(tr, looks)
    body(tr, [(0, 0, 0, 0), (0.8, 0, 8, 0), (t_up, 0, 8, 0), (t_up + 0.15, -3, 8, 0), (6.8, 2, 6, 0), (7.3, -2, 0, 0), (8.4, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    appear(tr, ["tongue"], [(2.0, True), (5.5, False)])
    appear(tr, ["blush"], [(8.3, True), (9.4, False)])
    tr.show("eyes", [(0, None), (0.6, "eyes_wide"), (1.3, None), (2.0, "eyes_wide"), (t_up, None), (6.0, "eyes_wide"), (7.0, "eyes_happy"), (7.3, "eyes_wide"), (8.3, "eyes_happy"),
                     (9.2, None)] + blinks([9.7]))
    tr.show("mouth", [(0, None), (0.8, "mouth_o"), (1.3, "mouth_smile"), (2.0, "mouth_wide"), (5.5, "mouth_smile"), (t_up, "mouth_o"), (7.0, "mouth_grin"), (7.3, "mouth_o"),
                      (8.3, "mouth_grin"), (9.4, None)])
    return tr


def snow_spirit():
    """A snow spirit comes down out of the sky and lands on her hand. They have a look at each other; it hops, she giggles; off it goes."""
    tr = Tracks(10.4)
    cheek = arm_to((3.6, 25.6, -6.4), {"arm_l": (-50, 0, 16), "fore_l": (-125, 0, 0)}, point=(5.5, 12.75, -4.0))
    for t, p in ((0, REST), (2.4, REST), (3.2, PALM_UP), (5.2, PALM_UP), (5.7, cheek), (6.3, cheek), (6.6, PALM_UP), (6.9, PALM_UP), (7.3, WAVE[0]), (7.5, WAVE[1]),
                 (7.7, WAVE[0]), (7.9, WAVE[1]), (8.8, REST), (tr.seconds, REST)):
        left(tr, t, p)
    land, leave = 3.75, 6.75

    def down(t):
        u = min(1.0, (t - 0.5) / (land - 0.5))
        a, b = np.array((22.0, 52.0, -16.0)), palm(tr, land) + (0, 1.6, 0)
        return tuple(a + (b - a) * (1 - (1 - u) ** 2) + np.array((2.2 * math.sin(t * 3.1), 1.2 * math.sin(t * 4.3), 1.5 * math.cos(t * 2.3))) * (1 - u))

    def sitting(t):
        hop = sum(1.4 * max(0.0, math.sin(math.pi * (t - h) / 0.3)) for h in (4.55, 4.95) if h <= t <= h + 0.3)
        return tuple(palm(tr, t) + (0, 1.6 + hop, 0))

    def off(t):
        u = (t - leave) / (9.4 - leave)
        a = palm(tr, leave) + (0, 1.6, 0)
        return tuple(a + (6 * u * 3 + 2.0 * math.sin(t * 5), 30 * u + 1.0 * math.cos(t * 5), -14 * u))

    path = lambda t: down(t) if t < land else sitting(t) if t < leave else off(t)
    pin(tr, "air_a", path, 0.5, 9.4)
    pin(tr, "air_b", lambda t: tuple(np.array(path(t)) + (0, 0.4, 0)), 0.5, 9.4)
    appear(tr, ["spirit", "wings"], [(0.5, True), (9.4, False)])
    turn = [(0, 0, 0, 0), (0.5, 0, 0, 0), (land, 0, 0, 0), (4.1, 0, 160, 0), (5.3, 0, 170, 0), (5.6, 0, 140, 0), (6.4, 0, 150, 0), (6.7, 0, 0, 0), (9.4, 0, -20, 0)]
    tr.keys("air_a", turn)
    tr.keys("air_b", turn)
    for t in np.arange(0.5, 9.4, 0.12):                         # wings beat while it flies, rest while it sits
        flying = not (land + 0.2 < t < leave - 0.1)
        tr.size("air_b", round(float(t), 3), (0.45 if int(round(t / 0.12)) % 2 else 1.0) if flying else 0.8, 1, 1)
    for t, sz in ((land - 0.05, 1.0), (land + 0.05, 0.72), (land + 0.25, 1.08), (land + 0.4, 1.0), (4.85, 1.0), (4.9, 0.8), (5.0, 1.0)):
        tr.size("air_a", t, 1.0 + (1.0 - sz) * 0.5, sz, 1.0 + (1.0 - sz) * 0.5)
    head(tr, [(0, *HEAD), (0.6, -2, 14, 0), (1.0, -22, 24, 0), (2.0, -18, 18, 4), (3.0, -6, 14, 0), (land, 10, 14, 0), (4.4, 12, 14, 6), (4.9, 8, 14, -4),
              (5.4, 10, 18, 6), (5.8, 6, 24, 12), (6.3, 6, 24, 12), (6.8, -8, 18, 0), (7.6, -24, 22, 0), (8.6, -26, 26, 4), (9.4, -4, 6, 4), (10.0, *HEAD), (tr.seconds, *HEAD)])
    body(tr, [(0, 0, 0, 0), (1.0, -3, 6, 0), (3.2, 0, 8, 0), (5.8, 2, 10, 0), (6.6, 0, 8, 0), (8.6, -3, 6, 0), (9.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("chest", [(0, 0, 0, 0), (8.6, 0, 0, 0), (9.0, -3, 0, 0), (9.5, 1, 0, 0), (9.9, 0, 0, 0)])
    appear(tr, ["blush"], [(5.6, True), (6.6, False)])
    tr.show("eyes", [(0, None), (0.7, "eyes_wide"), (1.5, "eyes_right"), (3.2, None), (land, "eyes_wide"), (4.3, None), (4.5, "eyes_happy"), (5.4, None), (5.6, "eyes_happy"),
                     (6.7, "eyes_wide"), (7.1, "eyes_right"), (8.8, "eyes_half"), (9.5, None)] + blinks([3.3, 9.9]))
    tr.show("mouth", [(0, None), (0.8, "mouth_o"), (1.6, "mouth_smile"), (land, "mouth_o"), (4.3, "mouth_smile"), (4.55, "mouth_grin"), (5.4, "mouth_smile"), (6.7, "mouth_o"),
                      (7.1, "mouth_grin"), (8.8, "mouth_smile"), (9.8, None)])
    return tr


def hat_flight():
    """Her hat takes off by itself, flies once round her head while she follows it with her eyes, and lands crooked."""
    tr = Tracks(8.8)
    lift, back, down = 0.9, 4.7, 5.45
    head_rows = [(0, *HEAD), (0.3, -6, 0, 0), (0.6, -10, 0, 0), (lift, -18, 0, 0)]
    centre = np.array((0.0, 47.0, 0.0))                         # above the crystal, so it never meets the staff

    def circle(t):
        a = 2 * math.pi * (t - lift - 0.5) / (back - lift - 0.5)   # 0: before her; a quarter: at her left; a half: behind her
        return tuple(centre + (10.0 * math.sin(a), 2.0 * math.sin(2 * a), -10.0 * math.cos(a)))

    for t in np.arange(lift + 0.5, back, 0.35):
        x, _, z = circle(t)
        az = math.degrees(math.atan2(x, -z))                    # where it is round her: 0 before her, 90 at her left
        turn = max(-40.0, min(40.0, az if abs(az) < 120 else (40.0 if az > 0 else -40.0)))
        head_rows.append((round(float(t), 3), -22 if abs(az) > 100 else -16, turn, 0))
    head_rows += [(back, -20, 0, 0), (down - 0.1, -16, 0, 0), (down, 4, 0, 2), (5.7, 2, 0, 5), (6.6, -4, 0, 4), (7.6, *HEAD), (tr.seconds, *HEAD)]
    head(tr, head_rows)

    def rest_place(t):
        return tuple(home(tr, t, "hat"))

    up = lambda t: tuple(np.array(rest_place(t)) + (0, 12.0 * min(1.0, (t - 0.6) / (lift - 0.6 + 0.4)), 0))
    over = blend(up, circle, lift, lift + 0.5)
    home_in = blend(circle, lambda t: tuple(np.array(rest_place(t)) + (0, 5.0, 0)), back - 0.2, back + 0.35)

    def path(t):
        if t < lift + 0.5:
            return over(t)
        if t < back + 0.35:
            return home_in(t) if t > back - 0.2 else circle(t)
        u = min(1.0, (t - back - 0.35) / (down - back - 0.35))
        return tuple(np.array(rest_place(t)) + (0, 5.0 * (1 - u * u), 0))

    pin(tr, "hat", path, 0.6, down)
    tr.move("hat", 0.55, 0, 0, 0)
    tr.move("hat", down + 0.05, 0, 0, 0)
    tr.keys("hat", [(0, 0, 0, 0), (0.2, 0, 0, 0)] + [(round(0.25 + i * 0.06, 3), 3 * (-1) ** i, 0, 2 * (-1) ** i) for i in range(6)] +
            [(0.65, 0, 0, 0), (lift + 0.5, 18, 20, 4), (2.0, 20, 50, 5), (3.0, 22, 90, 5), (4.0, 22, 110, 4), (back, 20, 80, 3), (down - 0.15, 14, 10, 0),   # kept level while her head tips back
             (down, 6, 0, 13), (5.6, 5, 0, 11), (6.3, 5, 0, 11), (6.55, -1, 0, -2), (6.75, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    for t, sz in ((0, 1), (down - 0.02, 1), (down + 0.05, 0.85), (down + 0.2, 1.06), (down + 0.32, 1), (tr.seconds, 1)):
        tr.size("hat", t, 1, sz, 1)
    brim = arm_to((6.0, 31.3, -4.5), {"arm_l": (-120, 0, -20), "fore_l": (-60, 0, 0)})
    high = {"arm_l": (brim["arm_l"][0] - 8, brim["arm_l"][1], brim["arm_l"][2] - 4), "fore_l": (brim["fore_l"][0] + 8, 0, 0)}
    for t, p in ((0, REST), (0.8, REST), (1.2, {"arm_l": (-40, 0, -30), "fore_l": (-60, 0, 0)}), (back, {"arm_l": (-40, 0, -30), "fore_l": (-60, 0, 0)}), (5.3, REST),
                 (5.9, brim), (6.3, high), (6.55, brim), (7.3, REST), (tr.seconds, REST)):
        left(tr, t, p)
    body(tr, [(0, 0, 0, 0), (lift, -3, 0, 0), (2.4, -3, 14, 0), (3.3, -4, 0, 0), (4.1, -3, -12, 0), (back, -3, 0, 0), (down, 3, 0, 0), (5.8, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.show("eyes", [(0, None), (0.25, "eyes_wide"), (lift + 0.4, None), (1.8, "eyes_right"), (3.0, "eyes_wide"), (3.6, "eyes_left"), (back, "eyes_wide"), (down, "eyes_shut"),
                     (5.75, "eyes_half"), (6.6, "eyes_happy"), (7.4, None)])
    tr.show("mouth", [(0, None), (0.25, "mouth_o"), (1.8, "mouth_wide"), (3.0, "mouth_o"), (back, "mouth_o"), (down, "mouth_pout"), (6.6, "mouth_smile"), (7.6, None)])
    return tr


def float_read():
    """A book out of nothing; she rises a little off the snow to read in it, turns a page, giggles, claps it shut and comes down."""
    tr = Tracks(10.0)
    rise, land = 1.2, 8.0
    for t, d in ((0, 0), (rise, 0), (2.0, 3.2), (3.5, 3.6), (5.0, 3.1), (6.5, 3.6), (7.4, 3.3), (land, 0), (land + 0.12, -0.3), (land + 0.3, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, d, 0)
    for t, sz in ((0, 0.05), (0.85, 0.05), (1.1, 1.12), (1.25, 0.96), (1.35, 1.0), (7.15, 1.0), (7.3, 1.1), (7.5, 0.05)):
        tr.size("book", t, sz)
    # shut, it stands on its spine; open, its halves lie out to either side
    tr.keys("book_l", [(0, 0, 0, -76), (1.4, 0, 0, -76), (1.9, 0, 0, 6), (2.05, 0, 0, -2), (2.2, 0, 0, 0), (6.9, 0, 0, 0), (7.05, 0, 0, -76), (tr.seconds, 0, 0, -76)])
    tr.keys("book_r", [(0, 0, 0, 76), (1.4, 0, 0, 76), (1.9, 0, 0, -6), (2.05, 0, 0, 2), (2.2, 0, 0, 0), (6.9, 0, 0, 0), (7.05, 0, 0, 76), (tr.seconds, 0, 0, 76)])
    tr.keys("page", [(0, 0, 0, 76), (1.4, 0, 0, 76), (1.9, 0, 0, 0), (3.9, 0, 0, 0), (4.15, 0, 0, 70), (4.4, 0, 0, 140), (4.5, 0, 0, 152), (6.9, 0, 0, 152), (7.05, 0, 0, 76),
                     (tr.seconds, 0, 0, 76)])
    tr.keys("book", [(0, 0, 0, 0), (2.2, 0, 0, 0), (3.2, 4, 3, 0), (4.4, -3, -3, 0), (5.6, 3, 2, 0), (6.8, 0, 0, 0)])
    for t, d in ((0, 0), (2.2, 0), (2.9, 0.4), (3.6, -0.2), (4.3, 0.3), (5.0, -0.3), (5.7, 0.4), (6.4, 0), (tr.seconds, 0)):
        tr.move("book", t, 0, d, 0)
    appear(tr, ["book_left", "book_right", "book_page"], [(0.85, True), (7.5, False)])
    appear(tr, ["powder"], [(0.8, True), (1.15, False), (7.4, True), (7.8, False)])
    tr.move("air_b", 0, *(np.array(figure.PIVOT["book"]) + (0, 0.5, 0)))
    for t, sz in ((0, 0.3), (0.8, 0.3), (1.15, 0.9), (7.4, 0.3), (7.8, 1.0)):
        tr.size("air_b", t, sz)
    chin = arm_to((1.2, 24.2, -4.8), {"arm_l": (-50, 0, 16), "fore_l": (-125, 0, 0)}, point=(5.5, 12.2, -1.0))
    flick = {"arm_l": (-46, 0, 6), "fore_l": (-70, 0, 0)}
    mouth_hand = arm_to((0.6, 25.4, -5.2), chin, point=(5.5, 12.2, -1.0))
    flick = {"arm_l": (-30, 30, -30), "fore_l": (-30, 0, 0)}      # a wave of the hand that turns the page from afar
    for t, p in ((0, REST), (0.4, REST), (0.85, {"arm_l": (-36, 0, -20), "fore_l": (-50, 0, 0)}), (1.3, {"arm_l": (-20, 0, -14), "fore_l": (-30, 0, 0)}), (2.2, HIP), (3.8, HIP),
                 (4.05, flick), (4.4, HIP), (5.1, HIP), (5.3, {"arm_l": (-40, 0, -24), "fore_l": (-70, 0, 0)}), (5.5, mouth_hand), (6.3, mouth_hand), (6.6, {"arm_l": (-100, 30, -10), "fore_l": (-50, 0, 0)}), (6.95, {"arm_l": (-60, 40, 0), "fore_l": (-30, 0, 0)}),
                 (7.6, {"arm_l": (-20, 0, -30), "fore_l": (-30, 0, 0)}), (land, {"arm_l": (-10, 0, -30), "fore_l": (-20, 0, 0)}), (9.0, REST), (tr.seconds, REST)):
        left(tr, t, p)
    for t, z in ((0, 0), (rise, 0), (2.0, 8), (3.5, -6), (5.0, 7), (6.5, -6), (land, 0), (land + 0.3, -4), (tr.seconds, 0)):
        tr.key("skirt", t, z * 0.5, 0, z * 0.4)
    tr.keys("hair", [(0, 0, 0, 0), (rise, 0, 0, 0), (2.0, 16, 0, 4), (4.0, 12, 0, -4), (6.0, 16, 0, 4), (land - 0.1, 10, 0, 0), (land + 0.2, -8, 0, 0), (land + 0.6, 3, 0, 0),
                     (tr.seconds, 0, 0, 0)])
    tr.keys("cape", [(0, 0, 0, 0), (rise, 0, 0, 0), (2.0, 10, 0, 0), (land - 0.1, 8, 0, 0), (land + 0.2, -6, 0, 0), (land + 0.6, 2, 0, 0), (tr.seconds, 0, 0, 0)])
    head(tr, [(0, *HEAD), (0.6, 6, 0, 0), (1.3, 10, 0, 4), (2.4, 18, 0, 6), (3.2, 18, -6, 4), (3.9, 18, 6, 4), (4.4, 16, 8, 0), (5.2, 18, -4, 6), (5.6, 14, 0, 2),
              (5.9, 16, 0, 8), (6.2, 14, 0, 2), (6.8, 10, 0, 0), (7.2, -4, 0, 0), (land, 6, 0, 0), (land + 0.4, -2, 0, 4), (9.2, *HEAD), (tr.seconds, *HEAD)])
    body(tr, [(0, 0, 0, 0), (rise, 0, 0, 0), (2.4, 4, 0, 0), (5.4, 4, 0, 0), (5.6, 6, 0, 1), (5.9, 3, 0, 3), (6.2, 6, 0, 1), (6.6, 4, 0, 0), (land, 0, 0, 0), (land + 0.15, 4, 0, 0),
              (land + 0.5, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.show("eyes", [(0, None), (0.8, "eyes_wide"), (1.4, None), (2.3, "eyes_half"), (4.0, "eyes_wide"), (4.4, "eyes_half"), (5.4, "eyes_happy"), (6.6, "eyes_half"), (6.9, "eyes_wide"),
                     (7.3, None), (land, "eyes_shut"), (land + 0.2, None)] + blinks([3.4, 9.3]))
    tr.show("mouth", [(0, None), (0.8, "mouth_o"), (1.4, "mouth_smile"), (2.4, "mouth_pout"), (4.0, "mouth_o"), (4.4, "mouth_pout"), (5.4, "mouth_grin"), (6.6, "mouth_smile"),
                      (6.9, "mouth_o"), (7.3, "mouth_smile"), (9.2, None)])
    return tr


ACTS = {
    "crystal_orbit": (crystal_orbit, "small", 2),
    "flake_blow": (flake_blow, "small", 2),
    "flame": (flame, "small", 2),
    "runes": (runes, "small", 1),
    "staff_stand": (staff_stand, "small", 1),
    "juggle": (juggle, "big", 3),
    "snow_spirit": (snow_spirit, "big", 3),
    "hat_flight": (hat_flight, "big", 2),
    "float_read": (float_read, "big", 2),
}
