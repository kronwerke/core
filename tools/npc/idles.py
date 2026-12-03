"""What the sorceress does when nobody asks her anything: small moments and big numbers.

Every function builds one movement as anim.Tracks. ACTS lists them for export.py and for the
server's choice: name -> (builder, "small" or "big", weight). Angles are absolute, as in
greeting.py; a bone a movement does not touch stays as it stands at rest.
"""
import math

import anim
import figure
from anim import Tracks
from greeting import HOLD, REST_L, rest

CAMERA = (   # a plain view for looking at a movement: time, eye, target (metres: x to the right, y away, z up)
    (0.0, (2.0, -6.4, 1.95), (0.3, 0, 1.8)),
    (60.0, (2.0, -6.4, 1.95), (0.3, 0, 1.8)),
)
HAND_L = (5.5, 12, 0)                          # the end of her left forearm, as the model stands at rest
MOUTH = (0.3, 25.6, -4.6)
ARM_L = {"arm_l": "xyz", "fore_l": "x"}


def blinks(times):
    out = []
    for t in times:
        out += [(t, "eyes_shut"), (t + 0.12, None)]
    return out


def pose_at(tr, t, **rots):
    p = tr.at(t)
    for b, v in rots.items():
        p["rot"][b] = list(v)
    return p


def arm_to(target, start, point=HAND_L, squash=1.0, body=(0, 0, 0)):
    """Angles of the left arm that bring a point of the forearm to a place; `squash` is the forearm's length, `body` how she leans meanwhile."""
    pose = {"time": 0.0, "rot": {b: list(v) for b, v in start.items()}, "move": {}, "size": {"fore_l": (1, squash, 1)}, "shown": set(), "value": {}}
    pose["rot"]["body"] = list(body)
    return anim.reach(figure, pose, "fore_l", point, target, ARM_L, start)


def donut():
    """She looks whether anyone watches, opens a hole in the air, rummages in it and eats what she finds."""
    tr = Tracks(11.4)
    x, y, z = figure.PIVOT["portal"]
    turn = math.radians(figure.BONES[[b[0] for b in figure.BONES].index("portal")][3][1])

    def before(d, dx=0.0, dy=0.0):
        """A place on her side of the hole, d before it: her hand ends there, the rest of the arm is "inside"."""
        return (x - d * math.sin(turn) + dx * math.cos(turn), y + dy, z + d * math.cos(turn) + dx * math.sin(turn))

    near = {"arm_l": (-55, 0, -30), "fore_l": (-70, 0, 0)}
    lean = (4, 8, -3)                                                            # she leans into it
    touch = arm_to(before(1.6), near)
    deep = arm_to(before(0.5), touch, squash=0.5, body=lean)
    dig1 = arm_to(before(0.5, 0.7, -1.5), deep, squash=0.42, body=lean)
    dig2 = arm_to(before(0.5, -0.5, 1.4), deep, squash=0.55, body=lean)
    out = arm_to(before(5.5, -1.0, -1.0), touch)                                 # the hand back out, far enough for what it holds
    far = (5.5, 8.6, -0.6)                                                       # the donut's far end
    show = {"arm_l": (-35, 0, -14), "fore_l": (-138, 0, 0)}                      # held up beside her face, the icing to whoever watches
    bite = arm_to(MOUTH, {"arm_l": (-50, 0, 16), "fore_l": (-125, 0, 0)}, point=far)
    bite2 = arm_to(MOUTH, bite, point=(5.5, 9.6, -0.6))
    bite3 = arm_to(MOUTH, bite, point=(5.5, 10.6, -0.6))
    chew = {"arm_l": (-40, 0, 4), "fore_l": (-100, 0, 0)}                        # the hand a little off the mouth while she chews
    rest = REST_L

    def arm(t, p):
        tr.key("arm_l", t, *p["arm_l"])
        tr.key("fore_l", t, *p["fore_l"])

    arm(0, rest)
    arm(0.9, rest)
    arm(1.25, {"arm_l": (-30, 0, -34), "fore_l": (-70, 0, 0)})                   # a circle drawn in the air where the hole will be
    arm(1.5, {"arm_l": (-52, 0, -30), "fore_l": (-40, 0, 0)})
    arm(1.75, {"arm_l": (-34, 0, -16), "fore_l": (-58, 0, 0)})
    arm(2.0, near)
    arm(2.35, touch)
    arm(2.7, deep)
    arm(3.0, dig1)
    arm(3.3, dig2)
    arm(3.6, dig1)
    arm(3.9, dig2)
    arm(4.3, deep)                                                               # she has it
    arm(4.7, out)
    arm(4.95, out)
    arm(5.4, show)
    arm(6.0, show)
    arm(6.3, bite)
    arm(6.5, bite)
    arm(6.8, chew)
    arm(7.6, chew)
    arm(7.8, bite2)
    arm(8.0, bite2)
    arm(8.25, chew)
    arm(8.9, chew)
    arm(9.1, bite3)
    arm(9.3, bite3)
    arm(9.7, {"arm_l": (-20, 0, -4), "fore_l": (-60, 0, 0)})
    arm(10.6, rest)
    arm(tr.seconds, rest)
    for t, s in ((0, 1), (2.35, 1), (2.7, 0.5), (3.0, 0.42), (3.3, 0.55), (3.6, 0.42), (3.9, 0.55), (4.3, 0.5), (4.55, 1), (tr.seconds, 1)):
        tr.size("fore_l", t, 1, s, 1)

    # the hole: it pops open, turns while it is there, and shuts with a snap
    tr.show("portal", [(0, None), (1.7, "portal"), (5.35, None)])
    tr.show("portal_in", [(0, None), (1.7, "portal_in"), (5.35, None)])
    for t, s in ((1.7, 0.05), (1.95, 1.18), (2.1, 0.95), (2.25, 1.0), (4.9, 1.0), (5.05, 1.15), (5.3, 0.05)):
        tr.size("portal", t, s)
    for i in range(0, 39):
        t = 1.7 + i * 0.1
        tr.key("portal", t, 0, 0, i * 9.0)
        tr.key("portal_in", t, 0, 0, -i * 27.0)

    # the staff lends its light while the hole is open
    (ux, _, uz), (lx, _, lz) = HOLD["arm_r"], HOLD["fore_r"]
    tr.keys("arm_r", [(0, ux, 0, uz), (0.9, ux, 0, uz), (1.5, ux - 16, 0, uz + 6), (4.9, ux - 14, 0, uz + 6), (5.6, ux, 0, uz), (tr.seconds, ux, 0, uz)])
    tr.keys("fore_r", [(0, lx, 0, lz), (0.9, lx, 0, lz), (1.5, lx - 10, 0, lz), (4.9, lx - 8, 0, lz), (5.6, lx, 0, lz), (tr.seconds, lx, 0, lz)])
    tr.value("glow", [(0, 0), (1.1, 0), (1.7, 1.0), (4.9, 0.8), (5.5, 0), (tr.seconds, 0)])

    tr.keys("head", [(0, -2, 0, 2),
                     (0.3, 0, 30, 0), (0.6, 0, 30, 0), (0.85, 0, -26, 0), (1.05, 0, -26, 0),      # is anyone looking?
                     (1.5, 2, 22, 0), (2.4, 4, 26, -3),                                           # to the hole
                     (3.0, -10, -8, 8), (3.9, -12, -12, 9),                                       # rummaging, she looks away and up
                     (4.3, 0, 22, 0), (4.85, 4, 20, 0),                                           # there it is
                     (5.4, 6, 12, -6), (6.0, 7, 12, -7),                                          # head on one side over her prize
                     (6.35, 9, 4, 0), (6.5, 9, 4, 0),
                     (6.9, -4, 0, 5), (7.3, -2, 0, -5), (7.6, -3, 0, 4),                          # chewing, eyes shut, swaying
                     (7.85, 9, 4, 0), (8.0, 9, 4, 0),
                     (8.3, -4, 0, -5), (8.7, -3, 0, 5),
                     (9.15, 9, 4, 0), (9.3, 9, 4, 0),
                     (9.7, -6, 0, 3), (10.3, -3, -20, 0), (10.6, -3, 16, 0),                      # a last look round
                     (11.0, -2, 0, 2), (tr.seconds, -2, 0, 2)])
    tr.keys("body", [(0, 0, 0, 0), (2.0, 0, 0, 0), (2.7, *lean), (4.3, *lean), (4.9, 0, 0, 0),
                     (6.9, -2, 0, 1.5), (7.3, -2, 0, -1.5), (7.6, -1, 0, 1), (8.3, -2, 0, -1.5), (8.7, -2, 0, 1.5), (9.7, -3, 0, 0), (10.4, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    # what she pulls out is there from the moment all of it is on her side of the hole
    seen = 4.3
    while seen < 4.9 and (anim.tip(figure, tr.at(seen), "fore_l", far)[0] - x) * -math.sin(turn) + (anim.tip(figure, tr.at(seen), "fore_l", far)[2] - z) * math.cos(turn) < 0.5:
        seen += 0.02
    tr.show("donut", [(0, None), (round(seen, 2), "donut_full"), (6.42, "donut_bite1"), (7.92, "donut_bite2"), (9.22, None)])
    tr.show("eyes", blinks([1.2, 5.0, 10.9]) + [(0.3, "eyes_left"), (0.72, None), (0.85, "eyes_right"), (1.12, None),
                                                (2.9, "eyes_right"), (4.25, "eyes_wide"), (4.9, None), (5.4, "eyes_happy"), (6.1, None),
                                                (6.6, "eyes_shut"), (7.7, None), (8.1, "eyes_shut"), (9.0, None), (9.4, "eyes_happy"), (10.2, None),
                                                (10.3, "eyes_right"), (10.55, "eyes_left"), (10.85, None)])
    mouth = [(0, None), (2.9, "mouth_pout"), (4.25, "mouth_o"), (4.7, "mouth_grin"), (6.1, "mouth_wide"), (6.45, "mouth_chew")]
    t = 6.45
    for end, nxt in ((7.7, "mouth_wide"), (9.05, "mouth_wide")):
        k = 0
        while t < end:
            mouth.append((t, "mouth_chew" if k % 2 == 0 else "mouth_chew2"))
            t += 0.28
            k += 1
        mouth.append((end, nxt))
        t = end + 0.25
    k = 0
    while t < 10.0:
        mouth.append((t, "mouth_chew" if k % 2 == 0 else "mouth_chew2"))
        t += 0.28
        k += 1
    mouth += [(10.0, "mouth_smile"), (10.9, None)]
    tr.show("mouth", mouth)
    return tr


HEAD = (-2, 0, 2)                              # how she holds her head at rest
REST = {"arm_l": REST_L["arm_l"], "fore_l": REST_L["fore_l"]}


def left(tr, t, p):
    tr.key("arm_l", t, *p["arm_l"])
    tr.key("fore_l", t, *p["fore_l"])


def look_around():
    """She looks over the square: left, right, and up into the snow."""
    tr = Tracks(4.6)
    tr.keys("head", [(0, *HEAD), (0.5, 0, 34, 0), (1.3, 2, 38, -3), (2.0, 0, -30, 0), (2.7, 2, -34, 3), (3.3, -18, -6, 0), (3.9, -20, 4, 2), (4.4, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (0.6, 0, 8, 0), (1.3, 0, 9, 0), (2.1, 0, -8, 0), (2.7, 0, -9, 0), (3.4, -2, 0, 0), (4.4, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.show("eyes", [(0, None), (0.35, "eyes_right"), (1.5, None)] + blinks([1.6]) + [(1.85, "eyes_left"), (2.9, None)] + blinks([3.0]) + [(3.5, "eyes_wide"), (4.0, "eyes_happy"), (4.4, None)])
    tr.show("mouth", [(0, None), (3.6, "mouth_smile"), (4.4, None)])
    return tr


def hat_fix():
    """The hat has slipped: she pushes it straight with her free hand."""
    tr = Tracks(4.0)
    brim = arm_to((6.0, 31.3, -4.5), {"arm_l": (-120, 0, -20), "fore_l": (-60, 0, 0)})
    high = {"arm_l": (brim["arm_l"][0] - 8, brim["arm_l"][1], brim["arm_l"][2] - 4), "fore_l": (brim["fore_l"][0] + 8, 0, 0)}
    for t, p in ((0, REST), (0.9, REST), (1.5, brim), (1.75, high), (2.0, brim), (2.25, high), (2.5, brim), (3.3, REST), (tr.seconds, REST)):
        left(tr, t, p)
    # the hat sinks over one ear, is nudged twice and sits again
    tr.keys("hat", [(0, 0, 0, 0), (0.25, 0, 0, 0), (0.6, 6, 0, 13), (1.5, 6, 0, 13), (1.75, 2, 0, 5), (2.0, 3, 0, 7), (2.25, -1, 0, -2), (2.5, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("head", [(0, *HEAD), (0.6, 0, 0, 6), (0.9, -6, 8, 6), (1.6, -8, 10, 4), (2.5, -4, 6, 0), (3.2, *HEAD), (tr.seconds, *HEAD)])
    tr.show("eyes", [(0, None), (0.6, "eyes_wide"), (0.95, "eyes_right"), (2.5, None)] + blinks([2.6]) + [(2.9, "eyes_happy"), (3.5, None)])
    tr.show("mouth", [(0, None), (0.65, "mouth_pout"), (2.5, "mouth_smile"), (3.5, None)])
    return tr


def warm_hands():
    """Cold fingers: she breathes into her hand and shakes the cold off."""
    tr = Tracks(4.4)
    cup = arm_to((0.8, 24.6, -6.2), {"arm_l": (-50, 0, 16), "fore_l": (-125, 0, 0)})
    for t, p in ((0, REST), (0.5, REST), (1.1, cup), (2.6, cup), (3.1, {"arm_l": (-10, 0, -12), "fore_l": (-50, 0, 0)}), (3.25, {"arm_l": (-14, 0, -4), "fore_l": (-70, 0, 0)}),
                 (3.4, {"arm_l": (-10, 0, -12), "fore_l": (-50, 0, 0)}), (3.55, {"arm_l": (-14, 0, -4), "fore_l": (-70, 0, 0)}), (4.1, REST), (tr.seconds, REST)):
        left(tr, t, p)
    tr.keys("head", [(0, *HEAD), (0.5, *HEAD), (1.1, 10, 4, 0), (1.5, 12, 4, 0), (1.9, 9, 4, 0), (2.3, 12, 4, 0), (2.6, 10, 4, 0), (3.2, *HEAD), (tr.seconds, *HEAD)])
    shiver = [(0, 0, 0, 0), (0.1, 3, 0, 0)]
    for i in range(8):                                 # a shudder runs through her first
        shiver.append((0.14 + i * 0.045, 3, 0, 1.6 if i % 2 == 0 else -1.6))
    shiver += [(0.55, 2, 0, 0), (1.1, 5, 0, 0), (2.6, 5, 0, 0), (3.2, 0, 0, 0), (tr.seconds, 0, 0, 0)]
    tr.keys("body", shiver)
    tr.show("eyes", [(0, None), (0.08, "eyes_shut"), (0.55, None), (1.2, "eyes_half"), (2.7, None)] + blinks([3.0]) + [(3.7, "eyes_happy"), (4.2, None)])
    tr.show("mouth", [(0, None), (0.1, "mouth_pout"), (0.55, None), (1.3, "mouth_o"), (1.75, None), (2.05, "mouth_o"), (2.55, None), (3.7, "mouth_smile"), (4.2, None)])
    return tr


def yawn():
    """A long yawn behind her hand, and a shake of the head to wake up."""
    tr = Tracks(4.8)
    cover = arm_to((0.6, 25.2, -6.4), {"arm_l": (-50, 0, 16), "fore_l": (-125, 0, 0)})
    for t, p in ((0, REST), (0.4, REST), (1.2, cover), (2.6, cover), (3.3, REST), (tr.seconds, REST)):
        left(tr, t, p)
    tr.keys("head", [(0, *HEAD), (0.5, 2, 0, 3), (1.3, -16, 0, 5), (2.4, -18, 0, 5), (2.9, 4, 0, 0), (3.3, 2, 16, 0), (3.5, 2, -16, 0), (3.7, 2, 14, 0), (3.9, 2, -10, 0), (4.3, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (0.5, 2, 0, 0), (1.3, -5, 0, 0), (2.4, -6, 0, 0), (3.0, 2, 0, 0), (4.2, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("chest", [(0, 0, 0, 0), (0.5, 0, 0, 0), (1.3, -5, 0, 0), (2.4, -6, 0, 0), (3.0, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.show("eyes", [(0, None), (0.3, "eyes_half"), (0.9, "eyes_shut"), (2.8, "eyes_half"), (3.25, "eyes_shut"), (3.95, None)] + blinks([4.3]))
    tr.show("mouth", [(0, None), (0.7, "mouth_o"), (1.1, "mouth_wide"), (2.5, "mouth_o"), (2.8, None), (4.1, "mouth_smile"), (4.6, None)])
    return tr


def snowflake():
    """She catches a snowflake on her tongue."""
    tr = Tracks(5.0)
    tr.keys("head", [(0, *HEAD), (0.5, -14, 10, 0), (1.0, -24, 14, 0), (1.6, -26, -4, 4), (2.2, -28, -12, 0), (2.7, -30, -2, -4), (3.0, -22, -2, 0), (3.2, -26, -2, 0), (3.8, 0, 0, 5), (4.6, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (1.0, -4, 4, 2), (1.6, -5, -2, -2), (2.2, -5, -6, -3), (2.7, -6, -1, 2), (3.8, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("root", [(0, 0, 0, 0), (1.0, 0, 5, 0), (2.2, 0, -8, 0), (2.7, 0, -2, 0), (3.8, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    for t, d in ((0, 0), (1.0, 0.8), (1.6, -0.3), (2.2, -1.2), (2.7, -0.2), (3.8, 0), (tr.seconds, 0)):
        tr.move("root", t, d, 0, 0)
    out = {"arm_l": (-10, 0, -34), "fore_l": (-30, 0, 0)}                        # the free arm out for balance
    for t, p in ((0, REST), (0.6, REST), (1.2, out), (2.7, {"arm_l": (-16, 0, -42), "fore_l": (-22, 0, 0)}), (3.6, REST), (tr.seconds, REST)):
        left(tr, t, p)
    tr.show("eyes", [(0, None), (0.4, "eyes_wide"), (1.0, None), (1.3, "eyes_right"), (1.9, "eyes_left"), (2.5, None), (2.75, "eyes_shut"), (3.2, "eyes_happy"), (4.4, None)])
    tr.show("mouth", [(0, None), (0.9, "mouth_wide"), (2.8, "mouth_pout"), (3.3, "mouth_grin"), (4.4, None)])
    return tr


def stretch():
    """Standing all day: she stretches until it cracks."""
    tr = Tracks(4.6)
    up = {"arm_l": (-168, 0, -14), "fore_l": (-8, 0, 0)}
    higher = {"arm_l": (-176, 0, -6), "fore_l": (-4, 0, 0)}
    for t, p in ((0, REST), (0.3, REST), (1.2, up), (2.0, higher), (2.6, up), (3.5, REST), (tr.seconds, REST)):
        left(tr, t, p)
    tr.keys("body", [(0, 0, 0, 0), (0.4, 2, 0, 0), (1.2, -5, 0, -5), (2.0, -7, 0, -8), (2.6, -5, 0, -5), (3.3, 2, 0, 0), (3.8, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("head", [(0, *HEAD), (1.2, -10, 0, -6), (2.0, -14, 0, -9), (2.6, -8, 0, -5), (3.3, 6, 0, 0), (3.6, 2, 12, 0), (3.8, 2, -10, 0), (4.2, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("chest", [(0, 0, 0, 0), (1.2, -4, 0, 0), (2.0, -6, 0, 0), (3.0, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.show("eyes", [(0, None), (0.9, "eyes_shut"), (2.9, "eyes_half"), (3.4, None)] + blinks([3.9]))
    tr.show("mouth", [(0, None), (1.0, "mouth_pout"), (2.0, "mouth_o"), (2.7, None), (3.3, "mouth_smile"), (4.2, None)])
    return tr


def hum():
    """A tune in her head: she sways to it and conducts with one finger."""
    tr = Tracks(5.4)
    beat = 0.45
    a, b = {"arm_l": (-30, 0, -20), "fore_l": (-95, 0, 0)}, {"arm_l": (-30, 0, -6), "fore_l": (-80, 0, 0)}
    left(tr, 0, REST)
    left(tr, 0.4, REST)
    head, body = [(0, *HEAD), (0.4, *HEAD)], [(0, 0, 0, 0), (0.4, 0, 0, 0)]
    for i in range(9):
        t = 0.9 + i * beat
        side = 1 if i % 2 == 0 else -1
        left(tr, t, a if side > 0 else b)
        head.append((t, 3 if side > 0 else -2, 0, 9 * side))
        body.append((t, 0, 3 * side, 2.5 * side))
    end = 0.9 + 9 * beat
    left(tr, end + 0.6, REST)
    left(tr, tr.seconds, REST)
    tr.keys("head", head + [(end + 0.5, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", body + [(end + 0.4, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.show("eyes", [(0, None), (0.8, "eyes_happy"), (end, None)] + blinks([end + 0.3]))
    tr.show("mouth", [(0, None), (0.8, "mouth_pout"), (2.2, "mouth_smile"), (3.1, "mouth_pout"), (end, "mouth_smile"), (end + 0.6, None)])
    return tr


def sneeze():
    """Ah, ah, a sneeze, and the crystal goes off with it."""
    tr = Tracks(4.6)
    tr.keys("head", [(0, *HEAD), (0.4, -10, 0, 0), (0.7, -6, 0, 0), (1.0, -18, 0, 0), (1.3, -14, 0, 0), (1.6, -26, 0, 0), (1.72, 24, 0, 0), (2.0, 12, 0, 0), (2.5, 0, 0, 0),
                     (2.9, -6, -30, 0), (3.6, -6, -32, 0), (4.2, *HEAD), (tr.seconds, *HEAD)])
    tr.keys("body", [(0, 0, 0, 0), (0.4, -3, 0, 0), (1.0, -6, 0, 0), (1.6, -9, 0, 0), (1.72, 14, 0, 0), (2.1, 6, 0, 0), (2.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("hat_tip", [(0, 0, 0, 0), (1.6, -14, 0, 0), (1.75, 60, 0, 0), (2.0, 30, 0, 0), (2.2, 44, 0, 0), (2.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("hat_mid", [(0, 0, 0, 0), (1.6, -8, 0, 0), (1.75, 26, 0, 0), (2.1, 12, 0, 0), (2.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    (ux, _, uz), (lx, _, lz) = HOLD["arm_r"], HOLD["fore_r"]
    tr.keys("arm_r", [(0, ux, 0, uz), (1.6, ux, 0, uz), (1.74, ux - 22, 0, uz + 4), (2.2, ux - 6, 0, uz), (2.7, ux, 0, uz), (tr.seconds, ux, 0, uz)])
    tr.value("glow", [(0, 0), (1.66, 0), (1.74, 1.0), (1.95, 0.9), (2.5, 0.2), (3.4, 0), (tr.seconds, 0)])
    up = {"arm_l": (-40, 0, 10), "fore_l": (-110, 0, 0)}
    for t, p in ((0, REST), (0.4, REST), (1.0, {"arm_l": (-20, 0, -4), "fore_l": (-70, 0, 0)}), (1.6, up), (1.74, {"arm_l": (-10, 0, -30), "fore_l": (-40, 0, 0)}), (2.6, REST), (tr.seconds, REST)):
        left(tr, t, p)
    tr.show("eyes", [(0, None), (0.35, "eyes_half"), (0.95, "eyes_wide"), (1.55, "eyes_shut"), (2.3, "eyes_wide"), (2.9, "eyes_left"), (3.9, None)] + blinks([4.2]))
    tr.show("mouth", [(0, None), (0.4, "mouth_open"), (0.7, None), (1.0, "mouth_o"), (1.3, None), (1.45, "mouth_wide"), (1.72, "mouth_pout"), (2.3, "mouth_o"), (3.0, "mouth_grin"), (4.0, None)])
    return tr


def hat_blow():
    """The tip of her hat falls before her face; she blows it back up."""
    tr = Tracks(4.2)
    tr.keys("hat_tip", [(0, 0, 0, 0), (0.3, 0, 0, 0), (0.6, 80, 0, -6), (0.8, 62, 0, -6), (1.0, 72, 0, -6), (1.9, 72, 0, -6), (2.05, 20, 0, 0), (2.3, 66, 0, -4), (2.9, 70, 0, -4),
                        (3.1, -12, 0, 0), (3.35, 6, 0, 0), (3.6, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("hat_mid", [(0, 0, 0, 0), (0.3, 0, 0, 0), (0.6, 64, 0, 0), (1.9, 64, 0, 0), (2.05, 30, 0, 0), (2.3, 60, 0, 0), (2.9, 62, 0, 0), (3.1, -6, 0, 0), (3.5, 0, 0, 0), (tr.seconds, 0, 0, 0)])
    tr.keys("head", [(0, *HEAD), (0.6, 2, 0, 0), (1.2, -6, 0, 0), (1.85, -10, 0, 0), (2.0, -14, 0, 0), (2.4, -8, 0, 0), (2.85, -12, 0, 0), (3.05, -18, 0, 0), (3.5, -4, 0, 3), (4.0, *HEAD), (tr.seconds, *HEAD)])
    tr.show("eyes", [(0, None), (0.6, "eyes_wide"), (1.1, "eyes_half"), (3.1, "eyes_wide"), (3.5, "eyes_happy"), (4.0, None)])
    tr.show("mouth", [(0, None), (0.7, "mouth_pout"), (1.8, "mouth_o"), (2.1, "mouth_pout"), (2.85, "mouth_o"), (3.15, None), (3.5, "mouth_grin"), (4.0, None)])
    return tr


ACTS = {
    "donut": (donut, "big", 3),
    "look_around": (look_around, "small", 3),
    "hat_fix": (hat_fix, "small", 2),
    "warm_hands": (warm_hands, "small", 3),
    "yawn": (yawn, "small", 2),
    "snowflake": (snowflake, "small", 2),
    "stretch": (stretch, "small", 2),
    "hum": (hum, "small", 2),
    "sneeze": (sneeze, "small", 1),
    "hat_blow": (hat_blow, "small", 2),
}


def build(name):
    """One of the movements, with every bone it leaves alone standing as it does at rest (the game does the same)."""
    tr = ACTS[name][0]()
    for bone, keys in rest().rots.items():
        if bone not in tr.rots:
            tr.key(bone, 0, *keys[0][1])
    return tr
