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
from .stage import HEAD, REST, appear, arc, along, arm_to, blend, blinks, body, head, home, left, pin, where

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


ACTS = {
    "donut_fish": (donut_fish, "big", 2),
    "donut_boot": (donut_boot, "big", 2),
}
