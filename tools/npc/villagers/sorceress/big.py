"""Her big numbers after the donut: a few of them only when somebody is near, long enough to
watch. Each function builds one movement; ACTS lists them as idles.ACTS does.
"""
import math

import numpy as np

import anim
from anim import Tracks
from .figure import FIGURE as figure
from .greeting import HOLD
from .idles import MOUTH
from .small import HIP
from .stage import HEAD, REST, appear, arc, along, arm_to, blend, blinks, body, fist_r, grip, hand, head, held, home, left, pin, where

PALM_UP = {"arm_l": (-40, 0, -16), "fore_l": (-62, 0, 0)}

PORTAL = np.array(figure.PIVOT["portal"], dtype=float)
TURN = math.radians(dict((b[0], b[3]) for b in figure.BONES)["portal"][1])


def before(d, dx=0.0, dy=0.0):
    """A place on her side of the hole, d before it (as in the donut)."""
    x, y, z = PORTAL
    return (x - d * math.sin(TURN) + dx * math.cos(TURN), y + dy, z + d * math.cos(TURN) + dx * math.sin(TURN))


def chewing(t0, t1, out):
    """The mouth chewing from t0 to t1, cheek to cheek, as in the donut."""
    t, k = t0, 0
    while t < t1:
        out.append((round(t, 3), "mouth_chew" if k % 2 == 0 else "mouth_chew2"))
        t += 0.28
        k += 1


def portal_catch(first):
    """The donut, but the first thing out of the hole is not a donut: `first` is "fish" or "boot"."""
    tr = Tracks(15.2)
    near = {"arm_l": (-55, 0, -30), "fore_l": (-70, 0, 0)}
    lean = (4, 8, -3)
    touch = arm_to(before(1.6), near)
    deep = arm_to(before(0.5), touch, squash=0.5, body=lean)
    dig1 = arm_to(before(0.5, 0.7, -1.5), deep, squash=0.42, body=lean)
    dig2 = arm_to(before(0.5, -0.5, 1.4), deep, squash=0.55, body=lean)
    out = arm_to(before(5.5, -1.0, -1.0), touch)
    far = (5.5, 8.6, -0.6)
    show = {"arm_l": (-35, 0, -14), "fore_l": (-138, 0, 0)}
    bite = arm_to(MOUTH, {"arm_l": (-50, 0, 16), "fore_l": (-125, 0, 0)}, point=far)
    bite2 = arm_to(MOUTH, bite, point=(5.5, 9.6, -0.6))
    bite3 = arm_to(MOUTH, bite, point=(5.5, 10.6, -0.6))
    chew = {"arm_l": (-40, 0, 4), "fore_l": (-100, 0, 0)}
    away = {"arm_l": (-95, 37, 0), "fore_l": (-1, 0, 0)}              # held out at arm's length, as far from her as it goes
    sniff = {"arm_l": (-86, 18, 0), "fore_l": (-12, 0, 0)}
    wind = {"arm_l": (-90, 46, 0), "fore_l": (-8, 0, 0)}
    throw = arm_to(before(3.5), {"arm_l": (-60, 0, -40), "fore_l": (-30, 0, 0)})
    wipe_a, wipe_b = {"arm_l": (12, 0, -14), "fore_l": (-24, 0, 0)}, {"arm_l": (4, 0, -6), "fore_l": (-8, 0, 0)}
    keys = [(0, REST), (0.9, REST), (1.25, {"arm_l": (-30, 0, -34), "fore_l": (-70, 0, 0)}), (1.5, {"arm_l": (-52, 0, -30), "fore_l": (-40, 0, 0)}),
            (1.75, {"arm_l": (-34, 0, -16), "fore_l": (-58, 0, 0)}), (2.0, near), (2.35, touch), (2.7, deep), (3.0, dig1), (3.3, dig2), (3.6, dig1), (3.9, dig2),
            (4.3, deep), (4.7, out), (4.95, out)]
    if first == "fish":
        keys += [(5.3, away), (6.1, away)]
    else:
        keys += [(5.3, away), (5.6, sniff), (5.9, sniff), (6.1, away)]
    keys += [(6.3, wind), (6.5, throw), (6.75, throw), (7.0, wipe_a), (7.15, wipe_b), (7.3, wipe_a), (7.45, wipe_b), (7.7, near), (7.95, touch), (8.2, deep), (8.4, dig1),
             (8.6, dig2), (9.0, deep), (9.4, out), (9.6, out), (10.0, show), (10.5, show), (10.75, bite), (10.9, bite), (11.15, chew), (11.9, chew), (12.05, bite2),
             (12.2, bite2), (12.45, chew), (12.9, chew), (13.05, bite3), (13.2, bite3), (13.6, {"arm_l": (-20, 0, -4), "fore_l": (-60, 0, 0)}), (14.5, REST), (tr.seconds, REST)]
    for t, p in keys:
        left(tr, t, p)
    for t, s in ((0, 1), (2.35, 1), (2.7, 0.5), (3.0, 0.42), (3.3, 0.55), (3.6, 0.42), (3.9, 0.55), (4.3, 0.5), (4.55, 1), (7.95, 1), (8.2, 0.5), (8.4, 0.42), (8.6, 0.55),
                 (9.0, 0.5), (9.25, 1), (tr.seconds, 1)):
        tr.size("fore_l", t, 1, s, 1)
    # the hole: open from the circle she draws until she has the donut
    tr.show("portal", [(0, None), (1.7, "portal"), (10.05, None)])
    tr.show("portal_in", [(0, None), (1.7, "portal_in"), (10.05, None)])
    for t, s in ((1.7, 0.05), (1.95, 1.18), (2.1, 0.95), (2.25, 1.0), (6.7, 1.0), (6.82, 1.1), (6.95, 1.0), (9.6, 1.0), (9.75, 1.15), (10.0, 0.05)):
        tr.size("portal", t, s)
    for i in range(0, 85):
        t = 1.7 + i * 0.1
        tr.key("portal", t, 0, 0, i * 9.0)
        tr.key("portal_in", t, 0, 0, -i * 27.0)
    (ux, _, uz), (lx, _, lz) = HOLD["arm_r"], HOLD["fore_r"]
    tr.keys("arm_r", [(0, ux, 0, uz), (0.9, ux, 0, uz), (1.5, ux - 16, 0, uz + 6), (9.6, ux - 14, 0, uz + 6), (10.3, ux, 0, uz), (tr.seconds, ux, 0, uz)])
    tr.keys("fore_r", [(0, lx, 0, lz), (0.9, lx, 0, lz), (1.5, lx - 10, 0, lz), (9.6, lx - 8, 0, lz), (10.3, lx, 0, lz), (tr.seconds, lx, 0, lz)])
    tr.value("glow", [(0, 0), (1.1, 0), (1.7, 1.0), (9.6, 0.8), (10.2, 0), (tr.seconds, 0)])
    # what comes out first, held by the tail or the rim; flung back in
    thing = ["fish"] if first == "fish" else ["boot_shaft", "boot_foot"]
    if first == "fish":
        flop = [(0, 0, 0, 0), (4.6, 0, 0, 0), (5.0, 0, 0, 0)]
        for i, t in enumerate((5.15, 5.3, 5.42, 5.6, 5.95, 6.05, 6.15, 6.25)):
            flop.append((t, 0, 30 * (1 if i % 2 else -1), 28 * (1 if i % 2 == 0 else -1)))
        flop += [(6.35, 0, 0, 0), (tr.seconds, 0, 0, 0)]
    else:
        flop = [(0, 0, 0, 0), (5.0, 0, 0, 0), (5.3, 0, 0, -10), (5.6, 0, 0, 6), (5.9, 0, 0, -4), (6.2, 0, 0, 0), (tr.seconds, 0, 0, 0)]
    tr.keys("fist", flop)
    seen = 4.3
    while seen < 4.9 and (np.array(where(tr, seen, "fist")) - PORTAL) @ np.array((-math.sin(TURN), 0, math.cos(TURN))) < 1.0:
        seen += 0.02
    gone = 6.85

    def flung(t):
        u = min(1.0, max(0.0, (t - 6.55) / (gone - 6.55)))
        a, b = np.array(where(tr, 6.55, "fist")), PORTAL + (0, 3.0, 0)          # in by the hole's middle, tail last
        return tuple(a + (b - a) * u + (0, 1.5 * 4 * u * (1 - u), 0))

    pin(tr, "fist", flung, 6.55, gone)
    tr.move("fist", 6.5, 0, 0, 0)
    tr.move("fist", gone + 0.05, 0, 0, 0)
    tr.keys("fist", [(6.55, 0, 0, 0), (gone, 0, 0, -70)])
    appear(tr, thing, [(round(seen, 2), True), (gone, False)])
    seen2 = 9.0
    while seen2 < 9.6 and (anim.tip(figure, tr.at(seen2), "fore_l", far) - PORTAL) @ np.array((-math.sin(TURN), 0, math.cos(TURN))) < 0.5:
        seen2 += 0.02
    tr.show("donut", [(0, None), (round(seen2, 2), "donut_full"), (10.82, "donut_bite1"), (12.12, "donut_bite2"), (13.12, None)])

    looks = [(0, -2, 0, 2), (0.3, 0, 30, 0), (0.6, 0, 30, 0), (0.85, 0, -26, 0), (1.05, 0, -26, 0), (1.5, 2, 22, 0), (2.4, 4, 26, -3), (3.0, -10, -8, 8), (3.9, -12, -12, 9),
             (4.3, 0, 22, 0), (4.85, 4, 22, 0)]
    if first == "fish":
        looks += [(5.3, -6, 26, 12), (5.6, -8, 30, 14), (6.1, -6, 28, 12)]          # she leans away from the wriggling thing
    else:
        looks += [(5.3, -2, 26, 8), (5.6, 4, 36, -6), (5.85, 4, 36, -6), (6.0, -14, 10, 14), (6.2, -10, 14, 12)]     # a sniff, and back from it
    looks += [(6.45, 0, 24, 0), (6.8, 2, 28, -4), (7.1, 10, 10, 0), (7.5, 10, 6, 0), (7.8, 4, 26, -3), (8.4, -10, -8, 8), (8.8, -12, -12, 9), (9.0, 0, 22, 0), (9.5, 4, 20, 0),
              (10.0, 6, 12, -6), (10.5, 7, 12, -7), (10.8, 9, 4, 0), (10.9, 9, 4, 0), (11.3, -4, 0, 5), (11.7, -2, 0, -5), (12.05, 9, 4, 0), (12.2, 9, 4, 0),
              (12.5, -4, 0, -5), (12.9, -3, 0, 5), (13.1, 9, 4, 0), (13.2, 9, 4, 0), (13.6, -6, 0, 3), (14.1, -3, -16, 0), (14.5, -3, 12, 0), (14.9, -2, 0, 2), (tr.seconds, -2, 0, 2)]
    head(tr, looks)
    body(tr, [(0, 0, 0, 0), (2.0, 0, 0, 0), (2.7, *lean), (4.3, *lean), (4.9, 0, 0, 0), (5.3, -3, 0, 5), (6.1, -3, 0, 5), (6.35, -2, 0, 0), (6.55, 4, 6, -3), (6.9, 2, 0, 0),
              (7.5, 2, 0, 0), (8.2, *lean), (9.0, *lean), (9.6, 0, 0, 0), (11.3, -2, 0, 1.5), (11.7, -2, 0, -1.5), (12.5, -2, 0, -1.5), (12.9, -2, 0, 1.5), (13.6, -3, 0, 0),
              (14.2, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    eyes = blinks([1.2, 14.8]) + [(0.3, "eyes_left"), (0.72, None), (0.85, "eyes_right"), (1.12, None), (2.9, "eyes_right"), (4.25, "eyes_wide")]
    if first == "fish":
        eyes += [(5.0, "eyes_wide"), (5.9, "eyes_half"), (6.4, "eyes_shut"), (6.9, "eyes_half"), (7.6, "eyes_right")]
    else:
        eyes += [(5.0, "eyes_half"), (5.55, "eyes_shut"), (6.0, "eyes_wide"), (6.4, "eyes_shut"), (6.9, "eyes_half"), (7.6, "eyes_right")]
    eyes += [(9.0, "eyes_wide"), (9.6, None), (10.0, "eyes_happy"), (10.6, None), (10.8, "eyes_shut"), (11.95, None), (12.1, "eyes_shut"), (13.0, None), (13.3, "eyes_happy"),
             (14.0, None), (14.1, "eyes_right"), (14.45, "eyes_left"), (14.75, None)]
    tr.show("eyes", eyes)
    mouth = [(0, None), (2.9, "mouth_pout"), (4.25, "mouth_o")]
    if first == "fish":
        mouth += [(4.7, "mouth_o"), (5.3, "mouth_wide"), (5.7, "mouth_pout"), (6.45, "mouth_grin")]
    else:
        mouth += [(4.7, "mouth_pout"), (5.6, "mouth_o"), (5.95, "mouth_wide"), (6.45, "mouth_grin")]
    mouth += [(6.9, "mouth_pout"), (9.0, "mouth_o"), (9.4, "mouth_grin"), (10.6, "mouth_wide"), (10.85, "mouth_chew")]
    chewing(10.85, 11.95, mouth)
    mouth.append((11.95, "mouth_wide"))
    chewing(12.2, 13.0, mouth)
    mouth.append((13.0, "mouth_wide"))
    chewing(13.25, 13.9, mouth)
    mouth += [(13.9, "mouth_smile"), (14.8, None)]
    tr.show("mouth", mouth)
    tongue = [(5.95, True), (6.35, False)] if first == "boot" else []
    appear(tr, ["tongue"], tongue)
    return tr


def donut_fish():
    """The donut, but first a fish comes out of the hole, wriggling. She holds it at arm's length and flings it back."""
    return portal_catch("fish")


def donut_boot():
    """The donut, but first an old boot comes out of the hole. One sniff, and back it goes."""
    return portal_catch("boot")


def fizzle():
    """A grand spell: staff up, hand out, eyes shut. The crystal sputters, smoke, and her hat drops over her eyes."""
    tr = Tracks(8.6)
    fist = np.array(fist_r())
    up = grip(tuple(fist + (0.5, 5.5, -1.5)))
    wide = grip(tuple(fist + (-2.0, -0.5, -0.8)))                # held a little out while the hat is down, clear of its brim
    for t, p in ((0, HOLD), (0.3, HOLD), (0.9, up), (1.6, up), (1.72, grip(tuple(fist + (0.5, 4.2, -1.5)))), (2.1, wide), (4.6, wide), (5.4, HOLD), (tr.seconds, HOLD)):
        held(tr, t, p)
    thrust = {"arm_l": (-84, 0, -22), "fore_l": (-8, 0, 0)}
    grope_a, grope_b = {"arm_l": (-70, 10, -10), "fore_l": (-20, 0, 0)}, {"arm_l": (-74, -14, -2), "fore_l": (-34, 0, 0)}
    brim = arm_to((2.2, 28.4, -9.2), {"arm_l": (-100, 0, -10), "fore_l": (-50, 0, 0)})
    push = arm_to((2.0, 32.6, -8.0), brim)
    for t, p in ((0, REST), (0.4, REST), (0.95, thrust), (1.6, thrust), (1.8, {"arm_l": (-50, 0, -30), "fore_l": (-30, 0, 0)}), (2.6, {"arm_l": (-10, 0, -10), "fore_l": (-20, 0, 0)}),
                 (3.0, {"arm_l": (-10, 0, -10), "fore_l": (-20, 0, 0)}), (3.35, grope_a), (3.65, grope_b), (3.95, grope_a), (4.25, brim), (4.45, brim), (4.75, push),
                 (5.1, {"arm_l": (-30, 0, -10), "fore_l": (-40, 0, 0)}), (5.8, REST), (tr.seconds, REST)):
        left(tr, t, p)
    # the crystal: it gathers light, shakes, sputters
    tr.value("glow", [(0, 0), (0.9, 0), (1.5, 1.0), (1.62, 0.2), (1.7, 0.7), (1.8, 0), (tr.seconds, 0)])
    tr.keys("crystal", [(0, 0, 0, 0), (1.1, 0, 0, 0)] + [(round(1.15 + i * 0.05, 3), 4 * (-1) ** i, 0, 5 * (-1) ** (i // 2)) for i in range(10)] + [(1.7, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    for t, sz in ((0, 1), (1.6, 1), (1.66, 1.35), (1.74, 0.8), (1.85, 1), (tr.seconds, 1)):
        tr.size("crystal", t, sz)
    appear(tr, ["puff"], [(1.66, True), (3.4, False)])
    pin(tr, "air_c", lambda t: tuple(np.array(where(tr, 1.66, "crystal")) + (0.8 * math.sin(t * 3), (t - 1.66) * 3.5, -(t - 1.66) * 1.2)), 1.66, 3.4)
    for t, sz in ((0, 0.3), (1.66, 0.3), (1.9, 1.0), (3.4, 1.6)):
        tr.size("air_c", t, sz)
    # the hat jumps with the bang and comes down over her eyes, a size too big for a moment
    for t, d, z in ((0, 0, 0), (1.66, 0, 0), (1.8, 2.2, 0), (2.05, -4.6, -0.3), (2.2, -4.0, -0.3), (2.35, -4.4, -0.3), (4.45, -4.4, -0.3), (4.8, 0.6, 0), (5.0, -0.2, 0),
                    (5.2, 0, 0), (tr.seconds, 0, 0)):
        tr.move("hat", t, 0, d, z)
    for t, sz in ((0, 1), (1.8, 1), (2.05, 1.2), (4.45, 1.2), (4.8, 1), (tr.seconds, 1)):
        tr.size("hat", t, sz)
    tr.keys("hat", [(0, 0, 0, 0), (1.66, 0, 0, 0), (1.8, -8, 0, 6), (2.05, 4, 0, -3), (2.3, 3, 0, -2), (4.45, 3, 0, -2), (4.8, -6, 0, 4), (5.1, 2, 0, -1), (5.4, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("hat_tip", [(0, 0, 0, 0), (1.66, 0, 0, 0), (2.1, 50, 0, 10), (2.4, 30, 0, 0), (2.7, 44, 0, 6), (4.45, 40, 0, 4), (4.85, -20, 0, 0), (5.2, 8, 0, 0), (5.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    head(tr, [(0, *HEAD), (0.3, -10, -4, 0), (0.9, -14, -6, 0), (1.6, -16, -6, 0), (1.7, -4, -6, 4), (2.05, 6, 6, 2), (2.4, 4, 8, 0),
              (3.3, 2, 18, 0), (3.6, 2, 0, 0), (3.95, 2, 12, 0), (4.45, 4, 6, 0), (4.8, -10, 0, 0), (5.2, -14, 0, 0), (5.5, -6, 0, 4),
              (6.0, 2, -20, 0), (6.8, 4, -22, 0), (7.4, *HEAD), (tr.seconds, *HEAD)])
    body(tr, [(0, 0, 0, 0), (0.3, -2, 0, 0), (0.9, -5, 0, 0), (1.6, -5, 0, 0), (1.7, 4, 0, 0), (2.05, 2, 0, 0), (3.35, 4, 6, 0), (3.95, 4, -6, 0), (4.45, 2, 0, 0),
              (5.2, -2, 0, 0), (5.8, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    appear(tr, ["dizzy"], [(4.8, True), (5.4, False)])
    tr.show("eyes", [(0, None), (0.3, "eyes_half"), (0.9, "eyes_shut"), (1.66, "eyes_wide"), (2.05, "eyes_shut"), (4.8, None), (5.4, None), (5.5, "eyes_shut"), (5.62, None),
                     (6.0, "eyes_left"), (7.0, None)] + blinks([7.6]))
    appear(tr, ["blush"], [(5.4, True), (6.1, False)])
    tr.show("mouth", [(0, None), (0.3, "mouth_pout"), (0.9, "mouth_grin"), (1.66, "mouth_o"), (2.3, "mouth_wide"), (2.6, "mouth_pout"), (4.8, "mouth_o"), (5.4, "mouth_smile"),
                      (6.0, "mouth_pout"), (7.1, None)])
    return tr


def tea():
    """A cup of tea out of nothing. Far too hot: tongue out, fanning, blowing; the second sip is just right."""
    tr = Tracks(10.4)
    sip = arm_to((0.4, 26.2, -6.4), {"arm_l": (-50, 0, 16), "fore_l": (-125, 0, 0)}, point=(5.5, 12.75, -4.4))
    sip2 = arm_to((0.4, 26.0, -6.2), sip, point=(5.5, 12.75, -4.4))
    blow = arm_to((0.8, 24.6, -9.2), sip, point=(5.5, 12.75, -4.4))
    yank = {"arm_l": (-44, 0, -40), "fore_l": (-50, 0, 0)}
    for t, p in ((0, REST), (0.3, REST), (0.9, PALM_UP), (1.8, PALM_UP), (2.3, blow), (2.6, sip), (2.85, sip), (3.0, yank), (4.2, yank), (4.7, blow), (5.9, blow), (6.3, sip2),
                 (6.9, sip2), (7.3, PALM_UP), (8.1, PALM_UP), (8.8, REST), (tr.seconds, REST)):
        left(tr, t, p)
    for t, sz in ((0, 0.05), (0.95, 0.05), (1.15, 1.15), (1.3, 0.95), (1.4, 1.0), (7.9, 1.0), (8.0, 1.12), (8.2, 0.05)):
        tr.size("palm", t, sz)
    tr.keys("palm", [(0, 0, 0, 0), (2.55, 0, 0, 0), (2.7, 24, 0, 0), (2.85, 24, 0, 0), (3.0, 0, 0, 0), (6.4, 0, 0, 0), (6.55, 20, 0, 0), (6.9, 20, 0, 0), (7.2, 0, 0, 0)])
    appear(tr, ["saucer", "cup", "cup_handle"], [(0.95, True), (8.2, False)])
    appear(tr, ["steam"], [(1.3, True), (2.6, False), (3.0, True), (4.9, False), (5.6, True), (6.4, False)])
    tr.keys("steam", [(0, 0, 0, 0), (1.3, 0, 0, -6), (1.8, 0, 0, 6), (2.3, 0, 0, -4), (3.0, 0, 0, 8), (3.6, 0, 0, -6), (4.2, 0, 0, 6), (4.6, 0, 0, 30), (4.9, 0, 0, 40),
                      (5.6, 0, 0, -4), (6.0, 0, 0, 6), (tr.seconds, 0, 0, 0)])
    for t, sx, sy in ((0, 1, 0.2), (1.3, 1, 0.2), (1.7, 1, 1.0), (2.6, 1, 1.0), (3.0, 1.2, 1.5), (4.5, 1, 1.0), (4.9, 1, 0.3), (5.6, 1, 0.3), (6.0, 1, 0.8)):
        tr.size("steam", t, sx, sy, 1)
    head(tr, [(0, *HEAD), (0.3, -4, 20, 0), (0.6, -4, -14, 0), (0.95, 10, 12, 0), (1.4, 8, 12, 6), (2.0, 6, 10, -4),
              (2.6, 10, 4, 0), (2.85, 12, 4, 0), (3.0, -14, 0, 0),                                       # hot!
              (3.15, -10, 18, 0), (3.3, -10, -18, 0), (3.45, -10, 16, 0), (3.6, -10, -14, 0), (3.8, -6, 0, 0), (4.2, 4, 8, 4),
              (4.7, 8, 8, 0), (5.9, 8, 8, 0), (6.3, 10, 4, 0), (6.9, 10, 4, 0), (7.3, -6, 0, 6), (7.9, -4, 0, 8), (8.5, 0, 0, 2), (9.2, *HEAD), (tr.seconds, *HEAD)])
    body(tr, [(0, 0, 0, 0), (0.95, 0, 6, 0), (2.85, 2, 6, 0), (3.0, -6, 6, 0), (3.6, -3, 0, 0), (4.7, 3, 6, 0), (5.9, 3, 6, 0), (7.3, -2, 6, 0), (7.9, -3, 4, 0), (8.6, 0, 0, 0),
              (tr.seconds, 0, 0, 0)])
    for t, d in ((0, 0), (2.95, 0), (3.08, 1.2), (3.2, 0), (3.3, 0.8), (3.42, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, d, 0)                              # she hops
    tr.keys("hat_tip", [(0, 0, 0, 0), (2.95, 0, 0, 0), (3.1, 30, 0, 10), (3.25, -16, 0, -10), (3.4, 20, 0, 8), (3.6, -8, 0, -4), (3.9, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    appear(tr, ["tongue"], [(3.0, True), (4.1, False)])
    appear(tr, ["blush"], [(7.3, True), (8.4, False)])
    tr.show("eyes", [(0, None), (0.3, "eyes_right"), (0.55, "eyes_left"), (0.85, None), (0.95, "eyes_wide"), (1.4, "eyes_happy"), (2.2, None), (2.55, "eyes_shut"), (2.95, "eyes_wide"),
                     (3.2, "eyes_shut"), (3.8, "eyes_wide"), (4.2, None), (4.7, "eyes_half"), (5.9, None), (6.3, "eyes_shut"), (7.3, "eyes_happy"), (8.4, None)] + blinks([9.4]))
    tr.show("mouth", [(0, None), (0.95, "mouth_o"), (1.4, "mouth_smile"), (2.4, "mouth_pout"), (2.95, "mouth_wide"), (4.1, "mouth_pout"), (4.7, "mouth_o"), (5.9, "mouth_pout"),
                      (6.9, None), (7.3, "mouth_smile"), (8.8, None)])
    return tr


def snowman():
    """She conjures a little snowman with her own hat on, is delighted with him, and has to watch him melt."""
    tr = Tracks(10.6)
    spot = np.array(figure.PIVOT["snowman"], dtype=float)
    over = {"arm_l": (-62, 0, 6), "fore_l": (-10, 0, 0)}           # the hand out over the spot, palm down
    swirl_a, swirl_b = {"arm_l": (-56, 0, 14), "fore_l": (-24, 0, 0)}, {"arm_l": (-66, 0, -2), "fore_l": (-4, 0, 0)}
    fan_a, fan_b = {"arm_l": (-50, 0, 0), "fore_l": (-30, 0, 0)}, {"arm_l": (-50, 0, 0), "fore_l": (0, 0, 0)}
    keys = [(0, REST), (0.4, REST), (0.9, over), (1.1, swirl_a), (1.3, swirl_b), (1.5, swirl_a), (1.7, swirl_b), (2.0, over), (2.5, {"arm_l": (-20, 0, -24), "fore_l": (-60, 0, 0)}),
            (4.0, {"arm_l": (-20, 0, -24), "fore_l": (-60, 0, 0)}), (4.6, REST), (5.0, fan_a)]
    t = 5.0
    for i in range(6):
        t += 0.17
        keys.append((round(t, 2), fan_b if i % 2 == 0 else fan_a))
    keys += [(6.4, REST), (tr.seconds, REST)]
    for t, p in keys:
        left(tr, t, p)
    # snow gathers, and there he is
    appear(tr, ["powder"], [(0.9, True), (2.1, False)])
    pin(tr, "air_b", lambda t: tuple(spot + (0.8 * math.cos(t * 9), 2.0 + 0.5 * math.sin(t * 7), 0.8 * math.sin(t * 9))), 0.9, 2.1)
    tr.keys("air_b", [(0.9, 0, 0, 0), (2.1, 0, 720, 0)])
    for t, sz in ((0, 0.4), (0.9, 0.4), (1.5, 1.2), (2.1, 1.6)):
        tr.size("air_b", t, sz)
    parts = ["snow_base", "snow_belly", "snow_head", "snow_nose", "snow_hat"]
    appear(tr, parts, [(1.9, True), (7.0, False)])
    for t, sx, sy in ((0, 0.3, 0.05), (1.9, 0.3, 0.05), (2.15, 1.05, 1.2), (2.3, 1.0, 0.9), (2.45, 1.0, 1.0), (4.4, 1.0, 1.0), (5.0, 1.04, 0.92), (5.8, 1.15, 0.7), (6.5, 1.35, 0.35),
                      (7.0, 1.5, 0.12)):
        tr.size("snowman", t, sx, sy, sx)
    tr.keys("snowman", [(0, 0, 0, 0), (2.45, 0, 0, 0), (2.9, 0, 24, 0), (3.6, 0, 24, 0), (3.8, 0, 16, 6), (4.0, 0, 24, -6), (4.2, 0, 24, 0), (5.0, 0, 20, 0), (6.5, 0, 10, 8), (7.0, 0, 10, 0)])
    appear(tr, ["puddle"], [(6.9, True), (tr.seconds - 0.4, False)])
    tr.move("air_c", 0, *spot)
    for t, sz in ((0, 0.6), (6.9, 0.6), (7.3, 1.0), (9.6, 1.0), (tr.seconds - 0.4, 0.4)):
        tr.size("air_c", t, sz, 1, sz)
    for t, d in ((0, 0), (2.5, 0), (2.68, 1.4), (2.85, 0), (3.05, 1.1), (3.2, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, d, 0)                              # two little hops for joy
        tr.move("snowman", t, 0, -d, 0)                          # he stays where he stands
    head(tr, [(0, *HEAD), (0.4, 12, 12, 0), (2.0, 14, 14, 0), (2.5, 8, 12, 6), (3.2, 6, 14, -4), (4.0, 10, 14, 6), (4.6, 14, 14, 0),
              (5.2, 14, 16, -4), (6.0, 14, 14, 4), (7.0, 16, 12, 0), (7.6, 18, 10, -6), (8.6, 16, 10, -8), (9.2, 4, 0, 4), (9.9, *HEAD), (tr.seconds, *HEAD)])
    body(tr, [(0, 0, 0, 0), (0.9, 4, 6, 0), (2.0, 4, 6, 0), (2.5, 0, 6, 0), (4.6, 2, 6, 0), (5.0, 5, 8, 0), (6.4, 4, 8, 0), (7.2, 4, 6, 0), (8.6, 4, 4, 0), (9.4, 0, 0, 0),
              (tr.seconds, 0, 0, 0)])
    tr.keys("chest", [(0, 0, 0, 0), (7.6, 0, 0, 0), (8.0, 3, 0, 0), (8.5, -2, 0, 0), (9.0, 0, 0, 0)])      # a sigh
    tr.show("eyes", [(0, None), (0.4, "eyes_half"), (1.9, "eyes_wide"), (2.4, "eyes_happy"), (4.2, None), (4.6, "eyes_wide"), (5.0, None), (5.4, "eyes_wide"), (6.4, None),
                     (7.0, "eyes_half"), (8.0, "eyes_shut"), (8.6, "eyes_half"), (9.2, "eyes_happy"), (9.8, None)])
    tr.show("mouth", [(0, None), (0.4, "mouth_pout"), (1.9, "mouth_o"), (2.3, "mouth_grin"), (4.2, "mouth_smile"), (4.6, "mouth_o"), (5.0, "mouth_o"), (5.2, None), (5.5, "mouth_o"),
                      (6.4, "mouth_wide"), (7.0, "mouth_pout"), (9.1, "mouth_smile"), (9.9, None)])
    return tr


def disco():
    """The crystal floats up and turns into a mirror ball, the snow fills with dots of light, and she dances three bars."""
    tr = Tracks(10.8)
    beat, one = 0.5, 1.6
    up = lambda t: tuple(np.array(home(tr, t, "crystal")) + (0, 3.5 * min(1.0, max(0.0, (t - 0.6) / 0.6)), 0))
    down = lambda t: tuple(np.array(home(tr, t, "crystal")) + (0, 3.5 * max(0.0, 1 - (t - 7.9) / 0.6), 0))
    pin(tr, "crystal", lambda t: up(t) if t < 7.9 else down(t), 0.6, 8.5)
    tr.move("crystal", 0.55, 0, 0, 0)
    tr.move("crystal", 8.55, 0, 0, 0)
    tr.keys("crystal", [(0, 0, 0, 0), (1.0, 0, 0, 0), (7.9, 0, 360, 0), (8.5, 0, 0, 0), (tr.seconds, 0, 0, 0)])        # a mirror ball turns slowly
    for t, sz in ((0, 1), (0.95, 1), (1.05, 0.4), (1.2, 1.2), (1.35, 1.0), (8.3, 1.0), (8.45, 0.5), (8.55, 1.0), (tr.seconds, 1)):
        tr.size("crystal", t, sz)
    appear(tr, ["mirrorball"], [(1.05, True), (8.45, False)])
    appear(tr, ["flecks"], [(1.2, True), (8.6, False)])
    for t, sz in ((0, 0.05), (1.2, 0.05), (1.5, 1.35), (8.2, 1.35), (8.6, 0.05)):
        tr.size("ring", t, sz, sz, 1)
    tr.keys("ring", [(0, 0, 0, 0), (1.2, 0, 0, 0), (8.6, 0, -300, 0)])
    tr.value("glow", [(0, 0), (1.0, 0), (1.2, 1.0), (8.2, 0.8), (8.6, 0), (tr.seconds, 0)])
    arm, bod, hd, rt, rtrot, tip, staff = [(0, REST), (0.4, REST), (1.2, {"arm_l": (-20, 0, -20), "fore_l": (-60, 0, 0)})], [(0, 0, 0, 0), (1.2, 0, 0, 0)], \
        [(0, *HEAD), (0.3, -2, 20, 0), (0.6, -2, -20, 0), (1.0, -8, -10, 0), (1.4, -14, 0, 0)], [(0, 0), (one, 0)], [(0, 0), (one, 0)], [(0, 0, 0, 0), (one, 0, 0, 0)], [(0, (0, 0, 0)), (one, (0, 0, 0))]
    point_up, point_down = {"arm_l": (-24, 0, -150), "fore_l": (-4, 0, 0)}, {"arm_l": (-36, -50, 0), "fore_l": (-20, 0, 0)}
    for k in range(12):
        t = one + k * beat
        side = 1 if k % 2 == 0 else -1
        tip.append((t, 12 * side, 0, 6 * side))
        staff.append((t, (-5, 0, 0)))
        staff.append((t + beat / 2, (0, 0, 0)))
        if k < 4:                                               # the first bar: the hips
            arm.append((t, {"arm_l": (-24, 0, -26 if side > 0 else -6), "fore_l": (-64, 0, 0)}))
            bod.append((t, 0, 4 * side, 5 * side))
            hd.append((t, -4, -4 * side, -7 * side))
            rt.append((t, 0.5 * side))
        elif k < 8:                                             # the second: up there, down there
            arm.append((t, point_up if side > 0 else point_down))
            bod.append((t, -3, 12 * side, 3 * side))
            hd.append((t, -10 if side > 0 else 6, 14 * side, 0))
            rt.append((t, 0.3 * side))
        else:                                                   # the third: round, a wiggle, round again, and the pose
            if k == 8:
                rtrot += [(t, 0), (t + 2 * beat, 180)]
                arm.append((t, {"arm_l": (-40, 0, -50), "fore_l": (-30, 0, 0)}))
            elif k == 10:
                rtrot += [(t, 180), (t + 0.5 * beat, 180)]
                bod += [(t, 0, 0, 6), (t + 0.25 * beat, 0, 0, -6), (t + 0.5 * beat, 0, 0, 6), (t + 0.75 * beat, 0, 0, -6)]
            elif k == 11:
                rtrot += [(t, 180), (t + beat, 0)]
            bod.append((t, -2, 0, 0))
            hd.append((t, -6, 0, 6 * side))
            rt.append((t, 0))
    end = one + 12 * beat
    arm += [(end, point_up), (end + 0.6, point_up), (8.6, {"arm_l": (-20, 0, -20), "fore_l": (-60, 0, 0)}), (9.4, REST), (tr.seconds, REST)]
    bod += [(end, -4, 6, 4), (end + 0.6, -4, 6, 4), (8.6, 2, 0, 0), (9.0, -2, 0, 0), (9.4, 2, 0, 0), (9.8, 0, 0, 0), (tr.seconds, 0, 0, 0)]
    hd += [(end, -12, 10, 8), (end + 0.6, -12, 10, 8), (8.4, -14, -6, 0), (9.0, 2, 0, 4), (10.0, *HEAD), (tr.seconds, *HEAD)]
    rt += [(end, 0), (tr.seconds, 0)]
    rtrot += [(tr.seconds, 0)]
    tip += [(end + 0.3, -8, 0, 0), (end + 0.7, 0, 0, 0), (tr.seconds, 0, 0, 0)]
    for t, p in arm:
        left(tr, t, p)
    body(tr, bod)
    head(tr, hd)
    for t, d in rt:
        tr.move("root", t, d, 0, 0)
        tr.move("ring", t, -d, 0, 0)                             # the dots of light stay on the snow
    tr.keys("root", [(t, 0, y, 0) for t, y in rtrot])
    tr.keys("hat_tip", tip)
    (ux, _, uz), (lx, _, lz) = HOLD["arm_r"], HOLD["fore_r"]
    staff.append((tr.seconds, (0, 0, 0)))
    tr.keys("arm_r", [(t, ux + d[0], 0, uz) for t, d in staff])
    tr.keys("fore_r", [(0, lx, 0, lz), (tr.seconds, lx, 0, lz)])
    tr.keys("cape", [(0, 0, 0, 0), (one + 8 * beat, 0, 0, 0), (one + 9 * beat, 20, 0, -8), (one + 10 * beat, 14, 0, 8), (one + 11 * beat, 22, 0, -6), (end, 6, 0, 0), (end + 0.5, 0, 0, 0)])
    appear(tr, ["wink"], [(end, True), (end + 0.5, False)])
    tr.show("eyes", [(0, None), (0.3, "eyes_right"), (0.6, "eyes_left"), (0.9, None), (1.2, "eyes_wide"), (one, "eyes_happy"), (end, None), (end + 0.5, "eyes_happy"), (8.4, None),
                     (8.6, "eyes_half"), (9.6, None)] + blinks([10.2]))
    tr.show("mouth", [(0, None), (0.6, "mouth_smile"), (1.2, "mouth_o"), (one, "mouth_grin"), (one + 4 * beat, "mouth_o"), (one + 6 * beat, "mouth_grin"), (end, "mouth_grin"),
                      (8.4, "mouth_open"), (8.7, None), (9.0, "mouth_open"), (9.3, "mouth_smile"), (10.2, None)])
    return tr


def doze():
    """She nods off standing up: the head sinks, sinks further, a Z or two drift up. A jolt, she is awake, and she was not asleep."""
    tr = Tracks(10.4)
    head(tr, [(0, *HEAD), (0.8, 2, 0, 2), (1.8, 10, 0, 4), (2.2, 4, 0, 2), (3.4, 18, 0, 6), (4.6, 22, 0, 8), (5.6, 24, 0, 6), (6.15, 25, 0, 7),
              (6.3, -14, 0, -2), (6.6, -6, 26, 0), (6.9, -6, -24, 0), (7.2, -4, 0, 0), (8.2, -6, 0, 4), (9.2, *HEAD), (tr.seconds, *HEAD)])
    body(tr, [(0, 0, 0, 0), (1.8, 3, 0, 1), (2.2, 1, 0, 0), (3.4, 5, 0, 2), (4.6, 6, 0, 4), (5.6, 7, 0, 3), (6.15, 7, 0, 4), (6.3, -4, 0, 0), (6.6, 0, 0, 0),
              (tr.seconds, 0, 0, 0)])
    breath = [(0, 0, 0, 0)]
    for i in range(5):                                          # slow, deep sleeping breaths
        t = 2.4 + i * 0.75
        breath += [(t, -3, 0, 0), (t + 0.4, 1, 0, 0)]
    breath += [(6.2, 0, 0, 0), (tr.seconds, 0, 0, 0)]
    tr.keys("chest", breath)
    tr.keys("hat", [(0, 0, 0, 0), (3.4, 0, 0, 0), (5.6, 8, 0, 4), (6.15, 9, 0, 4), (6.3, -6, 0, -2), (6.5, 6, 0, 3), (7.6, 6, 0, 3), (7.9, -1, 0, 0), (8.1, 0, 0, 0),
                    (tr.seconds, 0, 0, 0)])
    (ux, _, uz), (lx, _, lz) = HOLD["arm_r"], HOLD["fore_r"]
    tr.keys("arm_r", [(0, ux, 0, uz), (2.0, ux, 0, uz), (4.6, ux + 6, 0, uz - 4), (6.15, ux + 8, 0, uz - 5), (6.3, ux - 8, 0, uz + 2), (6.7, ux, 0, uz), (tr.seconds, ux, 0, uz)])
    brim = arm_to((6.0, 31.3, -4.5), {"arm_l": (-120, 0, -20), "fore_l": (-60, 0, 0)})
    for t, p in ((0, REST), (2.0, REST), (4.6, {"arm_l": (8, 0, -2), "fore_l": (-4, 0, 0)}), (6.15, {"arm_l": (8, 0, -2), "fore_l": (-4, 0, 0)}),
                 (6.3, {"arm_l": (-30, 0, -40), "fore_l": (-40, 0, 0)}), (6.9, {"arm_l": (-10, 0, -20), "fore_l": (-30, 0, 0)}), (7.4, brim), (7.7, brim), (8.3, REST), (tr.seconds, REST)):
        left(tr, t, p)
    # the Zs drift up from beside her hat, growing, swaying
    for bone, name, t0, t1 in (("air_a", "zed_a", 3.4, 5.6), ("air_b", "zed_b", 4.6, 6.25)):
        start = np.array((8.0, 36.0, -4.5))                     # beside her hat, towards whoever watches
        pin(tr, bone, lambda t, t0=t0: tuple(start + (1.2 * math.sin((t - t0) * 3) + (t - t0) * 2.5, (t - t0) * 4.0, 0)), t0, t1)
        appear(tr, [name], [(t0, True), (t1, False)])
        for t, sz in ((t0, 0.5), (t0 + 0.6, 1.5), (t1 - 0.2, 2.1), (t1, 2.3)):
            tr.size(bone, t, sz)
        tr.keys(bone, [(t0, 0, 0, -10), (t0 + 0.8, 0, 0, 10), (t0 + 1.6, 0, 0, -10), (t1, 0, 0, 6)])
    tr.show("eyes", [(0, None), (0.6, "eyes_half"), (1.3, "eyes_shut"), (1.6, "eyes_half"), (1.9, "eyes_shut"), (2.2, "eyes_half"), (2.6, "eyes_shut"), (6.25, "eyes_wide"),
                     (6.6, "eyes_left"), (6.85, "eyes_right"), (7.2, None), (7.4, "eyes_half"), (8.2, None)] + blinks([9.0]))
    mouth = [(0, None), (2.8, "mouth_o")]
    t = 2.8
    while t < 6.0:                                              # a small snore with every breath
        mouth += [(round(t, 2), "mouth_o"), (round(t + 0.35, 2), None)]
        t += 0.75
    mouth += [(6.25, "mouth_wide"), (6.6, "mouth_pout"), (7.4, None), (7.6, "mouth_pout"), (8.6, "mouth_smile"), (9.4, None)]
    tr.show("mouth", mouth)
    appear(tr, ["blush"], [(6.6, True), (8.0, False)])
    return tr


def snowball_self():
    """A snowball for somebody. She winds up, throws it straight up by mistake, watches it go, and it comes down on her hat."""
    tr = Tracks(9.4)
    windup = {"arm_l": (-20, 0, -120), "fore_l": (-90, 0, 0)}     # the hand back beside her head, the elbow out
    release = {"arm_l": (-150, 34, 0), "fore_l": (-8, 0, 0)}
    brim = arm_to((6.0, 31.3, -4.5), {"arm_l": (-120, 0, -20), "fore_l": (-60, 0, 0)})
    keys = [(0, REST), (0.4, REST), (0.9, PALM_UP), (1.05, {"arm_l": (-44, 0, -16), "fore_l": (-74, 0, 0)}), (1.2, PALM_UP), (1.35, {"arm_l": (-44, 0, -16), "fore_l": (-74, 0, 0)}),
            (1.5, PALM_UP), (1.95, windup), (2.15, release), (2.5, {"arm_l": (-120, 0, -30), "fore_l": (-30, 0, 0)}), (3.2, {"arm_l": (-60, 0, -40), "fore_l": (-40, 0, 0)}),
            (3.7, {"arm_l": (-20, 0, -30), "fore_l": (-20, 0, 0)}), (5.4, {"arm_l": (-20, 0, -30), "fore_l": (-20, 0, 0)}), (6.6, REST), (7.0, brim), (7.25, brim), (7.5, brim),
            (8.3, REST), (tr.seconds, REST)]
    for t, p in keys:
        left(tr, t, p)
    for t, sz in ((0, 0.05), (0.85, 0.05), (1.0, 1.15), (1.1, 1.0), (tr.seconds, 1.0)):
        tr.size("palm", t, sz)
    appear(tr, ["snowball"], [(0.85, True), (2.12, False)])
    hit = 3.7
    top = lambda t: tuple(np.array(where(tr, t, "hat_mid", np.array(figure.PIVOT["hat_mid"]) + (0, 4.6, 0))))

    start = np.array(where(tr, 2.12, "palm")) + (0, 1, 0)
    apex = start + (0, 15.0, -2.0)

    def flight(t):
        if t < 2.95:                                            # straight up, slowing
            u = (t - 2.12) / (2.95 - 2.12)
            return tuple(start + (apex - start) * (1 - (1 - u) ** 2))
        u = (t - 2.95) / (hit - 2.95)                           # and down, faster and faster, onto her hat
        return tuple(apex + (np.array(top(hit)) - apex) * (u * u))

    pin(tr, "air_a", flight, 2.12, hit)
    appear(tr, ["flying_snowball"], [(2.12, True), (hit, False)])
    tr.keys("air_a", [(2.12, 0, 0, 0), (hit, 0, 0, 300)])
    appear(tr, ["splat"], [(hit, True), (5.75, False)])
    # the burst when it lands, and what she shakes off later
    shaken = lambda t: tuple(np.array(top(5.75)) + (14 * (t - 5.75), 6 * (t - 5.75) - 40 * (t - 5.75) ** 2, -6 * (t - 5.75)))   # flung off to her left
    pin(tr, "air_b", lambda t: tuple(np.array(top(hit)) + (0, 1.0 + (t - hit) * 2, 0)) if t < 4.3 else shaken(t), hit, 6.4)
    appear(tr, ["powder"], [(hit, True), (4.3, False), (5.75, True), (6.4, False)])
    for t, sz in ((hit, 0.5), (4.3, 1.4), (5.75, 1.0), (6.4, 1.3)):
        tr.size("air_b", t, sz)
    for t, sz in ((0, 1), (hit - 0.02, 1), (hit + 0.06, 0.72), (hit + 0.25, 1.1), (hit + 0.4, 0.95), (hit + 0.55, 1), (tr.seconds, 1)):
        tr.size("hat", t, 1, sz, 1)
    tr.keys("hat_tip", [(0, 0, 0, 0), (hit, 0, 0, 0), (hit + 0.1, 40, 0, 10), (hit + 0.4, 20, 0, 4), (5.75, 24, 0, 6), (6.0, -10, 0, 0), (6.4, 4, 0, 0), (6.8, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    head(tr, [(0, *HEAD), (0.3, -2, 24, 0), (0.6, 4, 16, 0), (1.5, 6, 14, 0), (1.95, -4, 8, 0), (2.2, -16, 4, 0), (2.6, -28, 4, 0), (2.95, -32, 0, 0), (3.4, -24, 0, 0),
              (hit, 14, 4, 2), (hit + 0.3, 6, 4, 3), (4.2, 8, 4, 5), (4.7, 6, 4, 2), (5.2, 8, 4, 5),                        # dazed
              (5.45, 4, 20, 4), (5.6, 4, -6, 4), (5.75, 4, 20, 4), (5.9, 4, -6, 4), (6.1, 2, 4, 3),                          # shake it off
              (7.0, -6, 0, 6), (7.6, -2, 0, 4), (8.4, *HEAD), (tr.seconds, *HEAD)])
    body(tr, [(0, 0, 0, 0), (1.5, 0, 8, 0), (1.95, -6, 14, 0), (2.15, 4, -4, 0), (2.6, -4, 0, 0), (hit, 6, 0, 0), (4.2, 2, 0, 3), (4.7, 2, 0, -0.5), (5.2, 2, 0, 3),
              (5.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    appear(tr, ["dizzy"], [(hit + 0.05, True), (5.3, False)])
    appear(tr, ["blush"], [(6.8, True), (8.0, False)])
    tr.show("eyes", [(0, None), (0.3, "eyes_right"), (0.6, None), (0.9, "eyes_happy"), (1.5, None), (2.6, "eyes_wide"), (hit + 0.05, None), (5.3, "eyes_shut"), (6.1, None),
                     (6.6, "eyes_happy"), (7.9, None)] + blinks([8.8]))
    tr.show("mouth", [(0, None), (0.3, "mouth_grin"), (1.95, "mouth_pout"), (2.6, "mouth_o"), (3.2, "mouth_wide"), (hit + 0.05, "mouth_o"), (4.4, "mouth_pout"), (6.1, None),
                      (6.6, "mouth_grin"), (8.0, None)])
    return tr


def wizard_pose():
    """She practises a grand wizard's pose, goes for an even grander one, loses her balance, and settles for a small one with a wink."""
    tr = Tracks(8.6)
    fist = np.array(fist_r())
    high = grip(tuple(fist + (1.0, 6.0, -1.0)))
    low = grip(tuple(fist + (-1.2, -3.2, -0.8)))
    for t, p in ((0, HOLD), (0.5, HOLD), (1.1, high), (2.6, high), (2.9, HOLD), (3.3, low), (3.45, low), (4.2, HOLD), (tr.seconds, HOLD)):
        held(tr, t, p)
    fling = {"arm_l": (-10, 0, -92), "fore_l": (-6, 0, 0)}
    mill = [{"arm_l": (-60, 0, -130), "fore_l": (-10, 0, 0)}, {"arm_l": (-20, 0, -80), "fore_l": (-20, 0, 0)}, {"arm_l": (-90, 0, -110), "fore_l": (-10, 0, 0)},
            {"arm_l": (-30, 0, -60), "fore_l": (-30, 0, 0)}]                                  # the free arm windmills out to her side
    brim = arm_to((6.0, 31.3, -4.5), {"arm_l": (-120, 0, -20), "fore_l": (-60, 0, 0)})
    keys = [(0, REST), (0.6, REST), (1.1, fling), (1.9, fling), (2.1, {"arm_l": (-40, 0, -110), "fore_l": (-10, 0, 0)})]
    for i in range(6):
        keys.append((round(2.3 + i * 0.12, 2), mill[i % 4]))
    keys += [(3.3, {"arm_l": (-20, 0, -40), "fore_l": (-20, 0, 0)}), (4.0, {"arm_l": (-20, 0, -20), "fore_l": (-30, 0, 0)}), (4.4, brim), (4.7, brim),
             (5.1, HIP), (6.4, HIP), (7.2, REST), (tr.seconds, REST)]
    for t, p in keys:
        left(tr, t, p)
    # the balance goes: the whole of her tips over her feet, she hops, and the staff stops her
    tr.keys("root", [(0, 0, 0, 0), (1.9, 0, 0, 0), (2.2, 0, 0, 7), (2.45, 0, 0, 4), (2.7, 0, 0, 10), (3.0, 0, 0, 3), (3.3, 0, 0, -3), (3.6, 0, 0, 1), (3.9, 0, 0, 0),
                     (tr.seconds, 0, 0, 0)])
    for t, d, h in ((0, 0, 0), (2.6, 0, 0), (2.8, 1.2, 1.0), (3.0, 2.0, 0), (3.15, 2.4, 0.6), (3.3, 2.6, 0), (4.6, 2.6, 0), (5.6, 0, 0), (tr.seconds, 0, 0)):
        tr.move("root", t, d, h, 0)
    body(tr, [(0, 0, 0, 0), (0.5, 0, 0, 0), (1.1, -6, -6, 4), (1.9, -6, -6, 4), (2.1, -8, 10, 10), (2.6, -4, 6, 8), (3.3, 4, 0, -2), (3.7, 0, 0, 0), (5.1, 0, 0, 0),
              (5.4, -2, 8, 3), (6.4, -2, 8, 3), (7.0, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    head(tr, [(0, *HEAD), (0.2, 0, 24, 0), (0.45, 0, -20, 0), (0.6, -4, 0, 0), (1.1, -16, -18, -4), (1.9, -18, -18, -4), (2.1, -12, 10, 10), (2.5, 4, 6, -8),
              (3.0, 6, -2, 6), (3.4, 10, -2, 4), (3.8, 0, 22, 0), (4.1, 0, 8, 4), (4.4, 2, 6, 4), (5.1, -4, 0, 0), (5.4, -6, 10, 10), (6.4, -6, 10, 10), (7.2, *HEAD),
              (tr.seconds, *HEAD)])
    tr.keys("hat_tip", [(0, 0, 0, 0), (2.0, 0, 0, 0), (2.3, 30, 0, -20), (2.6, -10, 0, 20), (2.9, 24, 0, -16), (3.3, -10, 0, 10), (3.6, 6, 0, -4), (3.9, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    appear(tr, ["glint"], [(1.15, True), (1.6, False)])
    tr.value("glow", [(0, 0), (1.1, 0), (1.2, 0.9), (1.7, 0), (tr.seconds, 0)])
    appear(tr, ["powder"], [(3.32, True), (3.7, False)])
    pin(tr, "air_b", lambda t: tuple(where(tr, t, "staff", (-5.5, -1.0, 0)) + (0, 0.5, 0)), 3.3, 3.7)
    for t, sz in ((0, 0.2), (3.32, 0.25), (3.7, 0.9)):
        tr.size("air_b", t, sz, sz * 0.4, sz)
    appear(tr, ["blush"], [(3.7, True), (4.9, False)])
    appear(tr, ["wink"], [(5.45, True), (6.2, False)])
    tr.show("eyes", [(0, None), (0.2, "eyes_right"), (0.45, "eyes_left"), (0.6, None), (1.1, "eyes_half"), (2.1, "eyes_wide"), (3.6, None), (3.8, "eyes_right"), (4.1, "eyes_left"),
                     (4.4, None), (5.45, None), (6.2, "eyes_happy"), (6.8, None)] + blinks([7.8]))
    tr.show("mouth", [(0, None), (0.6, "mouth_o"), (0.8, None), (1.1, "mouth_grin"), (2.1, "mouth_o"), (2.5, "mouth_wide"), (3.4, "mouth_o"), (3.7, "mouth_pout"), (4.9, None),
                      (5.45, "mouth_grin"), (6.8, "mouth_smile"), (7.4, None)])
    return tr


ACTS = {
    "donut_fish": (donut_fish, "big", 1),
    "donut_boot": (donut_boot, "big", 1),
    "fizzle": (fizzle, "big", 3),
    "tea": (tea, "big", 3),
    "snowman": (snowman, "big", 3),
    "disco": (disco, "big", 1),
    "doze": (doze, "big", 2),
    "snowball_self": (snowball_self, "big", 3),
    "wizard_pose": (wizard_pose, "big", 2),
}
