"""The mechanic's big numbers: longer pieces, shown now and then when someone is close enough to enjoy them.

Built like the small moments in idles.py, from the same helpers (moves.py).
"""
import math

import numpy as np

import anim
from .figure import FIGURE as figure
from .idles import add_l, breath
from .moves import (BODY, CAP_TOP, FIST_L, FIST_R, HEAD, JAWS, MOUTH, NOSE, REST_L, REST_R, add, at, blinks, body_at, crouch, follow, keys, left_to, mix, new,
                    place_at, point_spanner, pose, puff, reach, right_to, show, steam_path, wield)

REST_RS = {**REST_R, "spanner": (0, 0, 0)}


def heading(d):
    """The turn about y that faces a bird (or anything that looks along -z) along a direction."""
    return math.degrees(math.atan2(d[0], -d[2]))


def bird():
    """A clockwork bird from his pocket, wound with the giant spanner: it flies a round about his head and lands on his cap."""
    tr = new(13.0)
    pocket = at(pose(), "body", (1.0, 12.6, -5.4))
    dig = left_to(pocket, {"arm_l": (-10, 0, -10), "fore_l": (-40, 0, 0)})
    perch = left_to((3.5, 21.0, -7.0), {"arm_l": (-60, 0, 0), "fore_l": (-90, 0, 0)})
    lift = left_to((5.5, 27.0, -6.0), perch)
    up = left_to((5.0, 30.0, -2.5), {"arm_l": (-160, 0, -20), "fore_l": (-60, 0, 0)}, head=(-14, 6, 0))
    on_fist = add(at(pose(**perch), "hand_l", FIST_L), (0, 2.2, -0.4))
    key_at = add(on_fist, (0, 1.4, 0.7))
    wind = reach("spanner", JAWS, add(key_at, (0, 0.6, 0)), {"arm_r": "xyz", "fore_r": "x", "spanner": "xz"},
                 {"arm_r": (-60, 0, -20), "fore_r": (-80, 0, 0), "spanner": (30, 0, 0)})
    turn = lambda k: {**wind, "spanner": (wind["spanner"][0], wind["spanner"][1] + k, wind["spanner"][2])}

    keys(tr, [(0, REST_L), (0.5, REST_L), (0.9, dig), (1.1, dig), (1.6, perch), (3.9, perch), (4.3, lift), (4.6, add_l(lift, -12)), (4.9, lift),
              (5.6, REST_L), (9.5, REST_L), (10.0, up), (10.4, up), (11.0, perch), (11.3, dig), (11.5, dig), (12.2, REST_L), (tr.seconds, REST_L)])
    keys(tr, [(0, REST_RS), (1.9, REST_RS), (2.4, turn(0)), (2.7, turn(50)), (2.85, turn(0)), (3.15, turn(50)), (3.3, turn(0)), (3.6, turn(50)), (4.0, REST_RS),
              (tr.seconds, REST_RS)])
    keys(tr, [(0, {"body": BODY}), (0.4, {"body": (0, 8, 0)}), (0.6, {"body": (0, -8, 0)}), (0.9, {"body": (2, 0, 0)}), (1.6, {"body": (2, 4, 0)}),
              (4.6, {"body": (-3, 6, 0)}), (6.0, {"body": (-6, 14, 0)}), (7.0, {"body": (-6, -14, 0)}), (8.0, {"body": (-8, 6, 0)}), (8.6, {"body": (-4, 0, 0)}),
              (10.0, {"body": (-6, 4, 0)}), (11.0, {"body": (2, 4, 0)}), (12.2, {"body": BODY}), (tr.seconds, {"body": BODY})])

    # where the bird is: in the pocket, on his fist, flying round his head, on his cap, back in his fist
    hold = lambda t: add(at(tr.at(t), "hand_l", FIST_L), (0, 2.2, -0.4))
    for t in np.arange(1.1, 5.0, 0.05):
        place_at(tr, round(t, 2), "bird", hold(t), anim.rot(0, 30 if t < 3.9 else 20, 0))
    start = hold(4.95)
    cap = lambda t: add(at(tr.at(t), "hat", CAP_TOP), (0, 1.0, 0))
    path = []
    t0, t1 = 4.95, 8.2
    for t in np.arange(t0, t1 + 1e-6, 0.05):
        k = (t - t0) / (t1 - t0)
        a = math.radians(40) + k * math.radians(400)                # once and a bit round his head, anticlockwise from above
        r = 11 * math.sin(math.pi * min(1.0, k * 1.15)) ** 0.6 + 0.5
        centre = (0, 33 + 5 * math.sin(k * math.pi * 2.5), 0)
        p = (centre[0] + r * math.cos(a), centre[1], centre[2] - r * math.sin(a))
        e = min(1.0, k * 6) * (1 - max(0.0, (k - 0.85) / 0.15))      # from the fist and onto the cap
        p = tuple(np.array(start) * (1 - e) + np.array(p) * e) if k < 0.5 else tuple(np.array(cap(t)) * (1 - e) + np.array(p) * e)
        path.append((round(t, 2), p))
    yaws = [20.0]
    for i, (t, p) in enumerate(path):
        d = np.subtract(path[min(len(path) - 1, i + 1)][1], path[max(0, i - 1)][1])
        yaw = heading(d) if np.linalg.norm(d[[0, 2]]) > 0.2 else yaws[-1]
        yaws.append(yaw + 360 * round((yaws[-1] - yaw) / 360))
    yaws = yaws[1:]
    for i, (t, p) in enumerate(path):
        w = min(1.0, i / 8)                                           # it turns into its flight, not in one jump
        yaw = 20 + (yaws[i] - 20) * w * w * (3 - 2 * w)
        bank = max(-30, min(30, -15 * math.sin(i * 0.3))) * w
        place_at(tr, t, "bird", p, anim.rot(-8 * w, yaw, bank))
    perch = yaws[-1]
    for t in np.arange(8.25, 10.35, 0.05):                            # on the cap: looks round, pecks
        t = round(t, 2)
        peck = 25 if (8.9 < t < 9.05 or 9.4 < t < 9.55) else 0
        place_at(tr, t, "bird", cap(t), anim.rot(peck, perch + 50 * math.sin((t - 8.25) * 1.5), 0))
    last = perch + 50 * math.sin((10.3 - 8.25) * 1.5)
    home = 20 + 360 * round((last - 20) / 360)
    for t in np.arange(10.4, 11.55, 0.05):
        w = min(1.0, (t - 10.4) / 0.5)
        place_at(tr, round(t, 2), "bird", hold(round(t, 2)), anim.rot(0, last + (home - last) * w * w * (3 - 2 * w), 0))
    show(tr, "bird", (1.05, 11.4))
    tr.size("bird", 0, 1.35)                                          # small, but it has to read across the square
    # wings: still while held, a blur of beats in flight, folded on the cap, a flutter as it lands
    for bone, sign in (("bird_wing_r", 1), ("bird_wing_l", -1)):
        tr.key(bone, 0, 0, 0, 0)
        tr.key(bone, 4.6, 0, 0, 0)
        t = 4.7
        while t < 8.3:
            tr.key(bone, round(t, 2), 0, 0, 55 * sign)
            tr.key(bone, round(t + 0.1, 2), 0, 0, -35 * sign)
            t += 0.2
        tr.key(bone, 8.45, 0, 0, 0)
        for t in (9.2, 9.3, 9.4, 9.5):
            tr.key(bone, t, 0, 0, (40 if t in (9.3, 9.5) else 0) * sign)
        tr.key(bone, tr.seconds, 0, 0, 0)
    tr.key("bird_key", 0, 0, 0, 0)
    for t, a in ((2.4, 0), (2.7, 0), (2.85, 120), (3.15, 120), (3.3, 240), (3.6, 240), (3.75, 360), (4.7, 360), (8.3, 1440), (tr.seconds, 1440)):
        tr.key("bird_key", t, 0, 0, a)

    look = []
    for t in np.arange(4.9, 8.3, 0.25):
        p = dict(path)[round(min(t, 8.2), 2)] if round(min(t, 8.2), 2) in dict(path) else path[-1][1]
        d = np.subtract(p, (0, 28, 0))
        look.append((round(t, 2), {"head": (max(-28, min(16, -math.degrees(math.atan2(d[1], math.hypot(d[0], d[2]))))), max(-60, min(60, heading(d))), 0)}))
    keys(tr, [(0, {"head": HEAD}), (0.25, {"head": (0, 28, 0)}), (0.5, {"head": (0, -24, 0)}), (0.8, {"head": (14, 4, 0)}), (1.6, {"head": (16, 12, 0)}),
              (2.4, {"head": (18, 6, 0)}), (3.8, {"head": (18, 8, 6)}), (4.6, {"head": (-4, 14, 0)})] + look +
         [(8.5, {"head": (-16, 0, 0)}), (9.0, {"head": (-18, 0, 8)}), (9.4, {"head": (-16, 0, -6)}), (10.0, {"head": (-14, 6, 0)}), (11.0, {"head": (14, 8, 0)}),
          (12.2, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    tr.show("eyes2", [(0, None), (8.4, "eyes_up"), (9.8, None)])
    tr.show("eyes", [(0, None), (0.2, "eyes_right"), (0.45, "eyes_left"), (0.7, None), (1.6, "eyes_happy"), (2.3, None), (4.3, "eyes_wide"), (5.0, None),
                     (8.4, None), (9.8, "eyes_happy"), (10.6, None)] + blinks([6.4, 7.6, 11.6]))
    tr.show("mouth", [(0, None), (0.2, "mouth_pout"), (0.7, None), (1.6, "mouth_smile"), (2.4, "mouth_pout"), (3.7, None), (4.3, "mouth_o"), (5.2, "mouth_grin"),
                      (8.4, "mouth_o"), (9.0, "mouth_grin"), (10.6, "mouth_smile"), (12.3, None)])
    return tr


def let_go(tr, t, back):
    """He lets go of the spanner at t (it stays where it is, as the prop "stuck") and takes it again at `back`."""
    p = tr.at(t)
    r, o = anim.place(figure, p)["spanner"]
    for at_ in (t, back):
        place_at(tr, at_, "stuck", o, r)
    for at_, s in ((0, 1), (t, 1), (t + 0.05, 0), (back, 0), (back + 0.05, 1), (tr.seconds, 1)):
        tr.size("spanner", at_, s)
    show(tr, "stuck", (t, back + 0.05))


def juggle():
    """He plants the spanner in the snow and juggles three bolts; one goes too high, bounces off his cap and drops into his
    apron pocket, and he takes the bow as if he had meant it."""
    tr = new(12.6)
    lean = (4, 0, -8)
    plant = wield((-10.0, 14.2, -2.5), (0, -1, -0.05), {"arm_r": (-10, 0, 30), "fore_r": (-30, 0, 0)}, body=lean)
    pocket = at(pose(), "body", (1.0, 12.6, -5.4))
    dig = left_to(pocket, {"arm_l": (-10, 0, -10), "fore_l": (-40, 0, 0)})
    dig_r = right_to(add(pocket, (-1.5, 0, 0)), {"arm_r": (-20, 0, -10), "fore_r": (-50, 0, 0)})
    z = -6.5
    spots = {"r_catch": (-6.0, 19.5, z), "r_throw": (-2.5, 18.3, z), "l_catch": (6.0, 19.5, z), "l_throw": (2.5, 18.3, z)}
    arm = {}
    for name, target in spots.items():
        if name.startswith("r"):
            arm[name] = right_to(target, {"arm_r": (-40, 0, -10), "fore_r": (-70, 0, 0)})
        else:
            arm[name] = left_to(target, {"arm_l": (-40, 0, 10), "fore_l": (-70, 0, 0)})
    rr = lambda n: {**arm[n], "spanner": (0, 0, 0)}
    t0, b = 2.6, 0.34
    n = 11                                                            # throws k = 0..10 are good ones, k = 11 goes wild
    # the hands: each catches outside, carries in, throws from inside, every two beats
    right = [(0, REST_RS), (0.6, REST_RS), (1.2, plant), (1.45, plant), (1.9, dig_r), (2.15, rr("r_catch")), (t0 - 0.12, rr("r_catch"))]
    left = [(0, REST_L), (1.3, REST_L), (1.7, dig), (1.85, dig), (2.2, arm["l_catch"]), (t0 - 0.12, arm["l_catch"])]
    for k in range(n + 1):
        t = t0 + k * b
        if k % 2 == 0:
            right += [(round(t - 0.12, 2), rr("r_throw")), (round(t + 0.05, 2), rr("r_throw")), (round(t + 0.5 * b + 0.15, 2), rr("r_catch"))]
        else:
            left += [(round(t - 0.12, 2), arm["l_throw"]), (round(t + 0.05, 2), arm["l_throw"]), (round(t + 0.5 * b + 0.15, 2), arm["l_catch"])]
    end = t0 + (n + 1.5) * b                                          # the last two good balls are in his hands
    spread_r = {"arm_r": (-60, 0, 50), "fore_r": (-40, 0, 0), "spanner": (0, 0, 0)}
    spread_l = {"arm_l": (-60, 0, -50), "fore_l": (-40, 0, 0)}
    right += [(end + 0.2, rr("r_catch")), (8.3, rr("r_catch")), (8.7, spread_r), (9.4, spread_r), (9.8, dig_r), (10.0, dig_r), (10.5, plant), (10.85, plant),
              (11.6, REST_RS), (tr.seconds, REST_RS)]
    left += [(end + 0.2, arm["l_catch"]), (8.3, arm["l_catch"]), (8.7, spread_l), (9.4, spread_l), (9.8, dig), (10.0, dig), (10.6, REST_L), (tr.seconds, REST_L)]
    keys(tr, right)
    keys(tr, left)
    keys(tr, [(0, {"body": BODY}), (0.7, {"body": (2, 0, -4)}), (1.2, lean), (1.45, lean), (1.9, {"body": (4, 0, 0)}), (2.4, {"body": (0, 0, 0)}),
              (6.4, {"body": (0, 0, 0)}), (7.0, {"body": (-8, 0, 0)}), (7.4, {"body": (-6, 0, 0)}), (7.55, {"body": (6, 0, 0)}), (8.1, {"body": (6, 0, 0)}),
              (8.7, {"body": (-6, 0, 0)}), (9.4, {"body": (-6, 0, 0)}), (9.9, {"body": (6, 0, 0)}), (10.5, lean), (10.85, lean), (11.6, {"body": BODY}),
              (tr.seconds, {"body": BODY})] if False else
         [(0, {"body": BODY}), (0.7, {"body": (2, 0, -4)}), (1.2, {"body": lean}), (1.45, {"body": lean}), (1.9, {"body": (4, 0, 0)}), (2.4, {"body": (0, 0, 0)}),
          (6.4, {"body": (0, 0, 0)}), (7.0, {"body": (-8, 0, 0)}), (7.4, {"body": (-6, 0, 0)}), (7.55, {"body": (6, 0, 0)}), (8.1, {"body": (6, 0, 0)}),
          (8.7, {"body": (-6, 0, 0)}), (9.4, {"body": (-6, 0, 0)}), (9.9, {"body": (6, 0, 0)}), (10.5, {"body": lean}), (10.85, {"body": lean}),
          (11.6, {"body": BODY}), (tr.seconds, {"body": BODY})])
    let_go(tr, 1.45, 10.85)

    # the bolts: in his hands, in the air, in his hands again
    held = lambda side, t, dx=0.0: add(at(tr.at(t), "fore_" + side, FIST_R if side == "r" else FIST_L), (dx, 1.5, 0))
    where = {i: [] for i in range(3)}                                 # (from, to, how) per bolt
    owner = {0: "r", 1: "l", 2: "r"}
    since = {0: 2.1, 1: 2.2, 2: 2.1}
    for k in range(n + 1):
        ball = k % 3
        side = "r" if k % 2 == 0 else "l"
        t = t0 + k * b
        where[ball].append((since[ball], t, ("hand", side, 0.0 if ball != 2 or k > 2 else 0.9)))
        if k < n:
            other = "l" if side == "r" else "r"
            where[ball].append((t, t + 2.5 * b, ("fly", side, other)))
            since[ball] = t + 2.5 * b
            owner[ball] = other
        else:
            where[ball].append((t, 8.0, ("wild",)))
    for ball in range(3):
        if where[ball][-1][2][0] != "wild":
            where[ball].append((since[ball], 9.95, ("hand", owner[ball], 0.0)))
    bonk = 7.35
    for ball, spans in where.items():
        bone = "bolt%d" % (ball + 1)
        for a, e, how in spans:
            steps = max(2, int(round((e - a) / 0.05)))
            for i in range(steps + 1):
                t = round(a + (e - a) * i / steps, 3)
                if how[0] == "hand":
                    pos = held(how[1], t, how[2])
                    spin = 0
                elif how[0] == "fly":
                    p0, p1 = held(how[1], a), held(how[2], e)
                    u = (t - a) / (e - a)
                    pos = tuple(np.array(p0) * (1 - u) + np.array(p1) * u + np.array([0, 15.0 * 4 * u * (1 - u), 0]))
                    spin = 360 * u
                else:                                                 # up, up, onto the cap, off it into the pocket
                    p0 = held(how[1] if len(how) > 1 else "l", a) if False else held("l", a)
                    if t <= bonk:
                        u = (t - a) / (bonk - a)
                        top = add(at(tr.at(bonk), "hat", CAP_TOP), (0, 0.8, 0))
                        pos = tuple(np.array(p0) * (1 - u) + np.array(top) * u + np.array([0, 26.0 * 4 * u * (1 - u) * (1 - 0.35 * u), 0]))
                    else:
                        u = (t - bonk) / (e - bonk)
                        top = add(at(tr.at(bonk), "hat", CAP_TOP), (0, 0.8, 0))
                        dest = add(at(tr.at(e), "body", (0.5, 12.8, -5.0)), (0, 0, 0))
                        pos = tuple(np.array(top) * (1 - u) + np.array(dest) * u + np.array([0, 5.0 * 4 * u * (1 - u), 0]))
                    spin = 720 * (t - a)
                place_at(tr, t, bone, pos, anim.rot(spin, 30 * ball, 0))
        tr.size(bone, 0, 1.6)
        last = 8.0 if spans[-1][2][0] == "wild" else 9.95
        show(tr, bone, (1.85 if ball != 1 else 1.9, last))
    # the cap takes the bolt
    tr.move("hat", 0, 0, 0, 0)
    for t, y in ((bonk - 0.02, 0), (bonk + 0.05, -0.8), (bonk + 0.2, 0.3), (bonk + 0.32, 0), (tr.seconds, 0)):
        tr.move("hat", round(t, 2), 0, y, 0)
    keys(tr, [(0, {"head": HEAD}), (0.3, {"head": (0, 6, 6)}), (0.7, {"head": (12, -24, 0)}), (1.45, {"head": (14, -28, 0)}), (1.9, {"head": (16, 6, 0)}),
              (2.5, {"head": (-4, 0, 0)}), (4.0, {"head": (-6, 4, 2)}), (5.5, {"head": (-6, -4, -2)}), (6.3, {"head": (-8, 0, 0)}), (6.7, {"head": (-28, 4, 0)}),
              (7.2, {"head": (-24, 2, 0)}), (bonk + 0.05, {"head": (10, 0, 0)}), (7.7, {"head": (22, 0, 6)}), (8.1, {"head": (20, 0, -4)}), (8.6, {"head": (-4, 0, 0)}),
              (9.4, {"head": (-6, 0, 6)}), (9.9, {"head": (14, 4, 0)}), (10.6, {"head": (12, -22, 0)}), (11.6, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    tr.show("eyes2", [(0, None), (0.35, "eyes_wink"), (0.8, None), (3.0, "eyes_up"), (4.4, None), (4.52, "eyes_up"), (5.9, None), (6.02, "eyes_up"), (6.3, None),
                      (bonk + 0.05, "eyes_cross"), (7.75, None)])                # his eyes on the bolts, blinking now and then
    tr.show("eyes", [(0, None), (0.35, None), (0.8, "eyes_left"), (1.5, None), (2.5, "eyes_wide"), (3.0, None), (6.3, "eyes_wide"), (bonk + 0.05, None), (7.75, "eyes_wide"),
                     (8.3, "eyes_happy"), (9.5, None)] + blinks([4.4, 5.9, 11.9]))
    tr.show("mouth", [(0, None), (0.35, "mouth_grin"), (0.9, None), (2.5, "mouth_pout"), (6.3, "mouth_o"), (bonk + 0.05, "mouth_wide"), (7.75, "mouth_o"),
                      (8.3, "mouth_grin"), (9.6, "mouth_smile"), (12.0, None)])
    return tr


def chew(mouth, t, end, step=0.26):
    k = 0
    while t < end - 0.05:
        mouth.append((round(t, 2), "mouth_chew" if k % 2 == 0 else "mouth_chew2"))
        t += step
        k += 1


def sandwich():
    """Lunch from the apron pocket. His black thumbs are all over the bread; he looks, shrugs, and eats it with relish."""
    tr = new(12.0)
    pocket = at(pose(), "body", (1.0, 12.6, -5.4))
    dig = left_to(pocket, {"arm_l": (-10, 0, -10), "fore_l": (-40, 0, 0)})
    belly = left_to(at(pose(), "body", (2.0, 7.0, -6.2)), {"arm_l": (-10, 0, -10), "fore_l": (-60, 0, 30)})
    belly2 = left_to(at(pose(), "body", (2.4, 8.5, -6.4)), belly)
    look = left_to((3.0, 22.0, -6.5), {"arm_l": (-60, 0, 0), "fore_l": (-90, 0, 0)})
    turned = {**look, "fore_l": (look["fore_l"][0], 0, 0)}
    mouth_w = at(pose(head=(6, 8, 0)), "head", MOUTH)
    bite = left_to(add(mouth_w, (1.0, -1.8, -3.0)), {"arm_l": (-60, 0, 20), "fore_l": (-120, 0, 0)}, head=(6, 8, 0))
    chew_p = left_to((3.5, 20.5, -6.0), look)
    keys(tr, [(0, REST_L), (0.3, REST_L), (0.6, belly), (0.75, belly2), (0.9, belly), (1.05, belly2), (1.4, REST_L), (1.8, dig), (2.0, dig), (2.6, look),
              (3.4, look), (3.7, turned), (4.2, look), (4.9, bite), (5.1, bite), (5.5, chew_p), (6.6, chew_p), (7.0, bite), (7.2, bite), (7.6, chew_p),
              (8.2, bite), (8.45, bite), (8.9, belly), (9.05, belly2), (9.2, belly), (9.35, belly2), (10.2, REST_L), (tr.seconds, REST_L)])
    tr.key("hand_l", 0, 0, 0, 0)
    tr.key("sandwich", 0, 0, 0, 0)
    for t, a in ((2.0, 0), (2.6, 80), (3.4, 80), (3.7, 80), (4.2, 80), (4.9, 70), (8.45, 70), (8.9, 0), (tr.seconds, 0)):
        tr.key("hand_l", t, 0, a, 0)
    tr.show("sandwich", [(0, None), (1.95, "sandwich_full"), (5.0, "sandwich_bite1"), (7.1, "sandwich_bite2"), (8.4, None)])
    keys(tr, [(0, {"head": HEAD}), (0.4, {"head": (16, 4, 0)}), (1.2, {"head": (10, 4, 0)}), (1.6, {"head": (-2, 30, 0)}), (1.9, {"head": (-2, -26, 0)}),
              (2.3, {"head": (14, 8, 0)}), (2.9, {"head": (12, 12, 8)}), (3.4, {"head": (16, 14, -6)}), (3.75, {"head": (16, 20, 6)}), (4.2, {"head": (4, 4, 0)}),
              (4.5, {"head": (2, 0, 8)}), (4.9, {"head": (6, 8, 0)}), (5.5, {"head": (-4, 2, 4)}), (6.0, {"head": (-2, 2, -4)}), (6.6, {"head": (-4, 2, 4)}),
              (7.0, {"head": (6, 8, 0)}), (7.6, {"head": (-6, 2, -4)}), (8.2, {"head": (6, 8, 0)}), (8.9, {"head": (-6, 0, 6)}), (9.5, {"head": (-10, 0, -6)}),
              (10.3, {"head": (-4, -4, 4)}), (11.2, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, {"body": BODY}), (0.6, {"body": (2, 0, 0)}), (1.4, {"body": BODY}), (4.2, {"body": BODY}), (4.4, {"body": (-3, 0, 0)}), (4.9, {"body": (2, 6, 0)}),
              (5.5, {"body": (-4, 0, 0)}), (8.9, {"body": (-5, 0, 0)}), (9.5, {"body": (-8, 0, 0)}), (9.6, {"body": (-6, 0, 0)}), (10.4, {"body": BODY}),
              (tr.seconds, {"body": BODY})])
    for bone in ("arm_r", "arm_l"):                                   # the shrug: so what, it's only oil
        for t, y in ((0, 0), (4.2, 0), (4.4, 1.6), (4.65, 1.6), (4.85, 0), (tr.seconds, 0)):
            tr.move(bone, t, 0, y, 0)
    keys(tr, [(0, REST_RS), (4.2, REST_RS), (4.45, {"arm_r": (-30, 0, 30), "fore_r": (-60, 0, 0), "spanner": (0, 0, 0)}), (4.85, REST_RS), (tr.seconds, REST_RS)])
    puff(tr, "steam1", 9.55, 10.5, steam_path(9, (2, 0, 2)), sizes=(0.4, 1.5, 1.8, 0.2))           # and the boiler belches
    mouth = [(0, None), (0.5, "mouth_pout"), (1.4, None), (2.6, "mouth_smile"), (3.3, "mouth_o"), (3.9, "mouth_pout"), (4.4, "mouth_pout"), (4.85, "mouth_wide"),
             (5.08, "mouth_chew")]
    chew(mouth, 5.08, 6.9)
    mouth += [(6.9, "mouth_wide"), (7.18, "mouth_chew")]
    chew(mouth, 7.18, 8.15)
    mouth += [(8.15, "mouth_wide"), (8.48, "mouth_chew")]
    chew(mouth, 8.48, 9.45)
    mouth += [(9.45, "mouth_o"), (9.8, "mouth_grin"), (11.0, "mouth_smile"), (11.6, None)]
    tr.show("mouth", mouth)
    tr.show("eyes", [(0, None), (0.4, "eyes_half"), (1.3, None), (1.6, "eyes_right"), (1.85, "eyes_left"), (2.1, None), (2.6, "eyes_happy"), (3.2, "eyes_wide"),
                     (3.7, "eyes_half"), (4.2, None), (4.4, "eyes_shut"), (4.85, None), (5.2, "eyes_shut"), (6.8, None), (7.2, "eyes_happy"), (8.0, None),
                     (8.5, "eyes_shut"), (9.45, "eyes_wide"), (9.8, "eyes_happy"), (11.0, None)])
    return tr


def jammed():
    """Clunk: the wheel on his boiler sticks. He shrugs the boiler, knocks on it, and then gives it one with the spanner over
    his shoulder: it spins like new and the pipe cheers in steam."""
    tr = new(11.0)
    jam, whack = 0.6, 5.6
    # the wheel: it stops dead (its twin that does not rock takes its place), and after the blow it spins down into its rocking again
    tr.size("gear", 0, 1)
    tr.size("gear", jam, 1)
    tr.size("gear", jam + 0.05, 0)
    tr.size("gear", whack, 0)
    tr.size("gear", whack + 0.05, 1)
    tr.size("gear", tr.seconds, 1)
    tr.key("gear_fix", 0, 0, 0, 12)
    show(tr, "gear_fix", (jam, whack + 0.05))
    tr.key("gear", 0, 0, 0, 0)
    tr.key("gear", jam + 0.06, 0, 0, 0)                              # wound back while it is not seen, to spin down to where it rocks
    tr.key("gear", whack - 0.1, 0, 0, -1440)
    for t, a in ((whack + 0.05, -1300), (whack + 0.6, -620), (whack + 1.3, -180), (whack + 2.0, -20), (whack + 2.4, 0), (tr.seconds, 0)):
        tr.key("gear", round(t, 2), 0, 0, a)
    # he
    lean = (-4, -6, 0)
    wind = wield((-8, 31, -1), (-0.1, 0.9, 0.5), {"arm_r": (-150, 0, 20), "fore_r": (-60, 0, 0)}, body=lean)
    hit = wield((-7.5, 30, 1.0), (0.05, -0.45, 1.0), {"arm_r": (-170, 0, 10), "fore_r": (-40, 0, 0)}, body=lean)
    over = wield((-8, 30.5, 0), (-0.1, 0.3, 1.0), {"arm_r": (-165, 0, 10), "fore_r": (-50, 0, 0)}, body=lean)
    knock = left_to((5.5, 25.5, 2.6), {"arm_l": (-160, 0, -20), "fore_l": (-90, 0, 0)}, body=(-2, 16, 0))
    knock2 = left_to((5.4, 24.3, 3.0), knock, body=(-2, 16, 0))
    keys(tr, [(0, REST_RS), (4.3, REST_RS), (4.9, wind), (5.3, wind), (whack - 0.05, over), (whack + 0.08, hit), (whack + 0.4, over), (6.6, over), (7.4, REST_RS),
              (tr.seconds, REST_RS)])
    keys(tr, [(0, REST_L), (3.0, REST_L), (3.4, knock), (3.55, knock2), (3.7, knock), (3.85, knock2), (4.0, knock), (4.4, REST_L), (8.0, REST_L), (8.4, knock),
              (8.6, knock2), (8.8, knock), (9.0, knock2), (9.5, REST_L), (tr.seconds, REST_L)])
    for t, y in ((0, 0), (1.9, 0), (2.05, 1.2), (2.2, -0.4), (2.4, 1.0), (2.55, -0.4), (2.75, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, y, 0)
    keys(tr, [(0, {"body": BODY}), (jam, {"body": BODY}), (jam + 0.08, {"body": (4, 0, 0)}), (1.0, {"body": (-2, 0, 0)}), (1.2, {"body": (-2, -20, 0)}),
              (1.5, {"body": (-2, 20, 0)}), (1.8, {"body": BODY}), (2.05, {"body": (-6, 0, 4)}), (2.4, {"body": (-6, 0, -4)}), (2.75, {"body": BODY}),
              (3.0, {"body": (-2, 16, 0)}), (4.0, {"body": (-2, 16, 0)}), (4.3, {"body": (0, -6, 0)}), (5.3, {"body": (-8, -10, 0)}), (whack, {"body": (2, -6, 0)}),
              (whack + 0.4, {"body": (2, -4, 0)}), (6.6, {"body": (-4, 0, 0)}), (8.0, {"body": (-2, 16, 0)}), (9.0, {"body": (-2, 16, 0)}), (9.8, {"body": BODY}),
              (tr.seconds, {"body": BODY})])
    keys(tr, [(0, {"head": HEAD}), (jam, {"head": HEAD}), (jam + 0.08, {"head": (6, -8, 3)}), (1.2, {"head": (0, -60, 0)}), (1.5, {"head": (0, 60, 0)}),
              (1.8, {"head": (-4, 0, 6)}), (2.75, {"head": (-4, 0, -6)}), (3.0, {"head": (4, 40, 10)}), (4.0, {"head": (6, 44, 14)}), (4.3, {"head": (0, -10, 0)}),
              (4.9, {"head": (-10, -30, 0)}), (5.3, {"head": (-12, -34, 0)}), (whack, {"head": (10, -20, 6)}), (whack + 0.4, {"head": (4, -30, 10)}),
              (6.4, {"head": (2, -40, 14)}), (7.0, {"head": (-8, 0, 4)}), (8.0, {"head": (2, 40, 8)}), (9.0, {"head": (2, 40, 8)}), (9.8, {"head": (-4, 0, 4)}),
              (10.5, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    tr.move("hat", 0, 0, 0, 0)
    for t, y in ((whack, 0), (whack + 0.08, 1.4), (whack + 0.25, 0), (whack + 0.35, 0.3), (whack + 0.45, 0), (tr.seconds, 0)):
        tr.move("hat", round(t, 2), 0, y, 0)
    puff(tr, "steam1", jam + 0.1, jam + 0.9, steam_path(3, (0.5, 0, 0.5)), sizes=(0.2, 0.5, 0.6, 0.05))       # a sad little sigh
    for bone, t0, rise, drift in (("steam2", whack + 0.05, 14, (3, 0, 2)), ("steam3", whack + 0.25, 11, (-2, 0, 3)), ("steam4", whack + 0.5, 12, (4, 0, 4)),
                                  ("steam1", whack + 0.8, 9, (1, 0, 3))):
        puff(tr, bone, t0, t0 + 1.4, steam_path(rise, drift), sizes=(0.5, 1.8, 2.3, 0.3))
    tr.show("eyes", [(0, None), (jam + 0.05, "eyes_wide"), (1.1, "eyes_left"), (1.4, "eyes_right"), (1.8, "eyes_half"), (2.05, "eyes_shut"), (2.75, "eyes_half"),
                     (3.0, "eyes_right"), (4.0, "eyes_half"), (4.9, "eyes_left"), (whack - 0.05, "eyes_shut"), (whack + 0.5, "eyes_wide"), (6.4, "eyes_happy"),
                     (7.6, None), (8.2, "eyes_happy"), (9.5, None)] + blinks([10.3]))
    tr.show("mouth", [(0, None), (jam + 0.05, "mouth_o"), (1.1, "mouth_pout"), (2.05, "mouth_wide"), (2.75, "mouth_pout"), (4.6, "mouth_grin"),
                      (whack, "mouth_wide"), (whack + 0.5, "mouth_o"), (6.4, "mouth_grin"), (8.0, "mouth_smile"), (10.0, None)])
    return tr


def spring():
    """A spring from his pocket, pressed down with the spanner to see how stiff it is; the spanner slips and the spring
    jumps him on the nose. It wobbles there; he plucks it off, blinks, and laughs."""
    tr = new(9.4)
    pocket = at(pose(), "body", (1.0, 12.6, -5.4))
    dig = left_to(pocket, {"arm_l": (-10, 0, -10), "fore_l": (-40, 0, 0)})
    hold = left_to((3.0, 20.0, -7.0), {"arm_l": (-60, 0, 0), "fore_l": (-90, 0, 0)})
    top = add(at(pose(**hold), "fore_l", FIST_L), (0, 1.4, -0.2))
    press = reach("spanner", JAWS, add(top, (0, 3.8, 0)), {"arm_r": "xyz", "fore_r": "x", "spanner": "xz"},
                  {"arm_r": (-60, 0, -20), "fore_r": (-80, 0, 0), "spanner": (30, 0, 0)})
    squash = reach("spanner", JAWS, add(top, (0, 1.6, 0)), {"arm_r": "xyz", "fore_r": "x", "spanner": "xz"}, press)
    slip = {**squash, "arm_r": (squash["arm_r"][0] + 10, squash["arm_r"][1], squash["arm_r"][2] + 25)}
    nose_w = lambda t: add(at(tr.at(t), "head", NOSE), (0, 0, 0))
    pluck = left_to(add(at(pose(head=(-10, 0, 0), body=(-6, 0, 0)), "head", NOSE), (0, -0.5, -4.5)), {"arm_l": (-90, 0, 10), "fore_l": (-100, 0, 0)},
                    head=(-10, 0, 0), body=(-6, 0, 0))
    keys(tr, [(0, REST_L), (0.3, REST_L), (0.7, dig), (0.85, dig), (1.3, hold), (4.2, hold), (4.5, add_l(hold, 10)), (5.4, add_l(hold, 10)), (5.8, pluck),
              (6.1, pluck), (6.5, hold), (7.6, hold), (8.0, dig), (8.15, dig), (8.8, REST_L), (tr.seconds, REST_L)])
    keys(tr, [(0, REST_RS), (1.6, REST_RS), (2.1, press), (2.4, press), (3.1, squash), (3.75, squash), (3.85, slip), (4.4, REST_RS), (tr.seconds, REST_RS)])
    keys(tr, [(0, {"head": HEAD}), (0.6, {"head": (12, 4, 0)}), (1.3, {"head": (8, 10, 0)}), (2.1, {"head": (9, 6, 0)}), (3.1, {"head": (10, 6, 4)}),
              (3.75, {"head": (13, 8, 0)}), (3.85, {"head": (-16, 0, 0)}), (4.1, {"head": (-10, 0, 0)}), (4.5, {"head": (-10, 0, 8)}), (4.9, {"head": (-10, 0, -8)}),
              (5.4, {"head": (-10, 0, 0)}), (6.1, {"head": (-10, 0, 0)}), (6.5, {"head": (4, 6, 0)}), (6.9, {"head": (-16, 0, 6)}), (7.2, {"head": (-12, 0, -6)}),
              (7.5, {"head": (-16, 0, 6)}), (8.1, {"head": (10, 4, 0)}), (8.9, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, {"body": BODY}), (2.1, {"body": (4, 4, 0)}), (3.75, {"body": (6, 4, 0)}), (3.85, {"body": (-10, 0, 0)}), (4.3, {"body": (-6, 0, 0)}),
              (6.1, {"body": (-6, 0, 0)}), (6.5, {"body": BODY}), (6.9, {"body": (-8, 0, 2)}), (7.2, {"body": (-6, 0, -2)}), (7.5, {"body": (-8, 0, 2)}),
              (8.2, {"body": BODY}), (tr.seconds, {"body": BODY})])
    for t, z in ((0, 0), (3.85, 0), (4.1, 1.2), (4.3, 1.0), (6.4, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, 0, z)
    # the spring: in his fist, pressed flat, at his nose, in his fist, in the pocket
    on_fist = lambda t: add(at(tr.at(t), "fore_l", FIST_L), (0, 1.0, -0.2))
    for t in np.arange(0.85, 3.85, 0.05):
        place_at(tr, round(t, 2), "spring", on_fist(round(t, 2)), np.eye(3))
    up_turn = lambda t: anim.place(figure, tr.at(t))["head"][0] @ anim.rot(90, 0, 0)
    for t in np.arange(3.9, 5.85, 0.05):
        t = round(t, 2)
        place_at(tr, t, "spring", nose_w(t), up_turn(t))
    for t in np.arange(5.9, 8.2, 0.05):
        place_at(tr, round(t, 2), "spring", on_fist(round(t, 2)), np.eye(3))
    tr.size("spring", 0, 1.4, 1.4, 1.4)
    for t, k in ((2.4, 1.0), (3.1, 0.4), (3.75, 0.38), (3.85, 1.0), (tr.seconds, 1.0)):
        tr.size("spring", t, 1.4, 1.4 * k, 1.4)
    for t, k in ((0, 1.0), (3.85, 1.5), (3.92, 0.7), (4.05, 1.3), (4.2, 0.8), (4.35, 1.2), (4.5, 0.85), (4.65, 1.12), (4.8, 0.92), (5.0, 1.06), (5.2, 0.97),
                 (5.4, 1.0), (tr.seconds, 1.0)):                       # on his nose it boings out and settles
        tr.size("spring_nose", t, 1.4, 1.4 * k, 1.4)
    show(tr, "spring", (0.8, 3.85), (5.85, 8.1))
    show(tr, "spring_nose", (3.85, 5.85))
    tr.show("eyes2", [(0, None), (3.9, "eyes_cross"), (6.1, None)])
    tr.show("eyes", [(0, None), (1.3, "eyes_half"), (2.1, None), (3.1, "eyes_half"), (3.85, "eyes_wide"), (3.9, None), (6.1, None), (6.15, "eyes_shut"),
                     (6.3, "eyes_wide"), (6.6, "eyes_happy"), (8.2, None)] + blinks([8.9]))
    tr.show("mouth", [(0, None), (1.3, "mouth_pout"), (3.1, "mouth_smile"), (3.85, "mouth_o"), (4.4, "mouth_pout"), (6.1, None), (6.5, "mouth_wide"), (7.7, "mouth_grin"),
                      (8.6, None)])
    return tr


WELD = (FIST_R[0] - 1.75, FIST_R[1] + 13.25, FIST_R[2] - 0.6)       # where the spanner's head meets a jaw, before its face
FLAME = (FIST_L[0], FIST_L[1] - 3.1, FIST_L[2] - 3.4)               # the tip of the torch's flame, held in the left fist


def sparks(tr, t0, t1, at_point, seed=1, life=0.35):
    """Sparks off a weld: each of five flies out from where it is struck and drops, again and again."""
    rng = np.random.default_rng(seed)
    spans = {}
    for i in range(5):
        bone = "spark%d" % (i + 1)
        spans[bone] = []
        t = t0 + i * life / 5
        while t + life <= t1:
            w = at_point(t)
            v = np.array([rng.uniform(-14, 14), rng.uniform(4, 16), rng.uniform(-14, 2)])
            for k in range(8):
                s = life * k / 7
                place_at(tr, round(t + s, 3), bone, w + v * s + np.array([0, -55 * s * s, 0]))
            spans[bone].append((round(t, 3), round(t + life, 3)))
            t += life
        tr.size(bone, 0, 1.7)
        show(tr, bone, *spans[bone])


def weld():
    """A crack in his spanner's jaw: goggles down, the torch from his pocket, a shower of sparks; he blows the weld cool
    and looks it over, very pleased."""
    tr = new(11.4)
    body = (2, 8, 0)
    hold = wield((-3.5, 17.5, -5.5), (0.92, 0.36, -0.1), {"arm_r": (-30, 0, 20), "fore_r": (-70, 0, 0)}, body=body)
    look = wield((-4.0, 19.5, -6.0), (0.75, 0.6, -0.2), {"arm_r": (-30, 0, 20), "fore_r": (-70, 0, 0)}, body=body)
    weld_w = at(pose(body=body, **hold), "spanner", WELD)
    torch = reach("hand_l", FLAME, add(weld_w, (0.4, 0.3, -0.5)), {"arm_l": "xyz", "fore_l": "x"}, {"arm_l": (-70, 0, 0), "fore_l": (-80, 0, 0)},
                  body=body, **hold)
    torch2 = reach("hand_l", FLAME, add(weld_w, (-0.3, 0.6, -0.4)), {"arm_l": "xyz", "fore_l": "x"}, torch, body=body, **hold)
    pocket = at(pose(body=body), "body", (1.0, 12.6, -5.4))
    dig = left_to(pocket, {"arm_l": (-10, 0, -10), "fore_l": (-40, 0, 0)}, body=body)
    tilt = (8, 22, 0)
    edge = at(pose(head=tilt, body=body), "goggles", (2.2, 33.6, -6.4))
    pull = left_to(edge, {"arm_l": (-150, 0, -10), "fore_l": (-40, 0, 0)}, head=tilt, body=body)
    lower = left_to(add(edge, (0, -3.4, -0.3)), pull, head=tilt, body=body)
    edge2 = at(pose(head=tilt, body=body), "goggles", (2.2, 30.2, -6.7))
    push = left_to(edge2, pull, head=tilt, body=body)
    keys(tr, [(0, REST_RS), (0.3, REST_RS), (1.0, look), (1.6, look), (2.3, hold), (8.0, hold), (8.5, look), (8.8, {**look, "spanner": add(look["spanner"], (0, 30, 0))}),
              (9.1, {**look, "spanner": add(look["spanner"], (0, -20, 0))}), (9.4, look), (10.4, REST_RS), (tr.seconds, REST_RS)])
    rows = [(0, REST_L), (1.1, REST_L), (1.45, pull), (1.6, pull), (1.8, lower), (2.0, lower), (2.3, dig), (2.45, dig), (2.9, torch)]
    t = 2.9
    while t < 5.8:
        rows.append((round(t, 2), torch if int(t * 5) % 2 == 0 else torch2))
        t += 0.2
    rows += [(6.0, torch), (6.4, dig), (6.55, dig), (6.95, push), (7.05, push), (7.2, add_l(push, -8)), (7.6, REST_L), (tr.seconds, REST_L)]
    keys(tr, rows)
    show(tr, "torch", (2.4, 6.5))
    tr.show("flame", [(0, None), (2.85, "flame"), (5.95, None)])
    tr.size("hand_l", 0, 1)
    tr.move("goggles", 0, 0, 0, 0)
    tr.key("goggles", 0, 0, 0, 0)
    for t_, dy, dz, nod in ((1.6, 0, 0, 0), (1.8, -3.6, 0.3, 4), (1.9, -3.3, 0.3, 2), (2.0, -3.45, 0.3, 3), (7.05, -3.45, 0.3, 3), (7.2, 0.4, 0, -3), (7.3, 0, 0, 0)):
        tr.move("goggles", t_, 0, dy, dz)
        tr.key("goggles", t_, nod, 0, 0)
    tr.move("goggles", tr.seconds, 0, 0, 0)
    tr.key("goggles", tr.seconds, 0, 0, 0)
    tr.show("hot", [(0, None), (3.2, "hot"), (8.05, "warm"), (8.9, None)])
    sparks(tr, 3.0, 5.9, lambda t: at(tr.at(t), "spanner", WELD))
    breath(tr, "breath1", 7.55, 8.3, out=4, rise=-1.0, sizes=(0.3, 1.0, 1.2, 0.1))
    keys(tr, [(0, {"head": HEAD}), (0.9, {"head": (10, 20, 0)}), (1.3, {"head": (12, 24, 8)}), (1.6, {"head": tilt}), (2.9, {"head": (12, 26, 0)}),
              (4.0, {"head": (14, 26, 4)}), (5.0, {"head": (13, 24, -3)}), (5.9, {"head": (12, 26, 0)}), (7.0, tilt), (7.5, {"head": (6, 24, 0)}),
              (8.3, {"head": (6, 24, 0)}), (8.8, {"head": (4, 20, 8)}), (9.1, {"head": (4, 20, -6)}), (9.5, {"head": (-4, 0, 4)}), (10.5, {"head": HEAD}),
              (tr.seconds, {"head": HEAD})] if False else
         [(0, {"head": HEAD}), (0.9, {"head": (10, 20, 0)}), (1.3, {"head": (12, 24, 8)}), (1.6, {"head": tilt}), (2.9, {"head": (12, 26, 0)}),
          (4.0, {"head": (14, 26, 4)}), (5.0, {"head": (13, 24, -3)}), (5.9, {"head": (12, 26, 0)}), (7.0, {"head": tilt}), (7.5, {"head": (6, 24, 0)}),
          (8.3, {"head": (6, 24, 0)}), (8.8, {"head": (4, 20, 8)}), (9.1, {"head": (4, 20, -6)}), (9.5, {"head": (-4, 0, 4)}), (10.5, {"head": HEAD}),
          (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, {"body": BODY}), (1.0, {"body": body}), (7.9, {"body": body}), (8.8, {"body": (-4, 6, 0)}), (10.0, {"body": BODY}), (tr.seconds, {"body": BODY})])
    tr.show("eyes", [(0, None), (0.9, "eyes_half"), (1.6, None), (7.2, "eyes_shut"), (7.35, "eyes_half"), (8.3, None), (8.6, "eyes_happy"), (9.6, None)] + blinks([10.6]))
    tr.show("mouth", [(0, None), (1.0, "mouth_pout"), (1.6, None), (2.9, "mouth_pout"), (6.0, None), (7.55, "mouth_o"), (8.2, None), (8.6, "mouth_grin"), (10.2, None)])
    return tr


def nod_off():
    """He dozes off standing; the boiler snores with him, until its pipe whistles him awake. Nobody saw, surely."""
    tr = new(12.4)
    sag = {"arm_r": (-4, 0, 6), "fore_r": (-58, 0, 0), "spanner": (20, 0, 0)}
    jerk = {"arm_r": (-30, 0, 16), "fore_r": (-90, 0, 0), "spanner": (0, 0, 0)}
    keys(tr, [(0, REST_RS), (2.0, REST_RS), (3.2, mix(REST_RS, sag, 0.5)), (7.9, sag), (8.25, sag), (8.4, jerk), (8.8, REST_RS), (tr.seconds, REST_RS)])
    head = [(0, {"head": HEAD}), (0.6, {"head": (6, -6, 3)}), (1.2, {"head": (12, -4, 4)}), (1.35, {"head": (20, -4, 4)}), (1.5, {"head": (-6, -8, 2)}),
            (2.0, {"head": (0, -8, 3)}), (3.0, {"head": (16, -4, 6)}), (3.4, {"head": (24, 0, 10)})]
    body = [(0, {"body": BODY}), (2.0, {"body": BODY}), (3.2, {"body": (4, 0, 2)})]
    for i, t in enumerate((3.6, 5.2, 6.8)):                          # deep breaths: in, and out with a snore
        head += [(t - 0.6, {"head": (20, 0, 10)}), (t, {"head": (26, 0, 10)})]
        body += [(t - 0.6, {"body": (1, 0, 2)}), (t, {"body": (6, 0, 2)})]
        puff(tr, "steam%d" % (i + 1), t, t + 1.1, steam_path(6 + i * 2, (1, 0, 1)), sizes=(0.3, 1.0 + 0.3 * i, 1.3 + 0.3 * i, 0.1))
    head += [(7.9, {"head": (24, 0, 10)}), (8.25, {"head": (22, 0, 10)}), (8.4, {"head": (-14, 0, 0)}), (8.8, {"head": (-4, -40, 0)}), (9.2, {"head": (-4, 40, 0)}),
             (9.5, {"head": (-4, -10, 0)}), (9.8, {"head": (-14, 10, 6)}), (10.6, {"head": (-12, 14, -4)}), (11.6, {"head": HEAD}), (tr.seconds, {"head": HEAD})]
    body += [(7.9, {"body": (4, 0, 2)}), (8.4, {"body": (-8, 0, 0)}), (8.8, {"body": (-2, 0, 0)}), (9.8, {"body": (-4, 6, 0)}), (10.6, {"body": (-4, -4, 0)}),
             (11.6, {"body": BODY}), (tr.seconds, {"body": BODY})]
    keys(tr, head)
    keys(tr, body)
    for t, y in ((0, 0), (2.0, 0), (3.4, -0.5), (8.25, -0.5), (8.4, 1.4), (8.6, -0.3), (8.8, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, y, 0)
    for bone, t0, rise, drift in (("steam4", 8.25, 16, (1, 0, 2)),):
        puff(tr, bone, t0, t0 + 1.0, steam_path(rise, drift, wobble=0.2), sizes=(0.6, 1.8, 2.2, 0.3))
    puff(tr, "steam1", 8.3, 9.4, steam_path(13, (-1, 0, 3), wobble=0.2), sizes=(0.5, 1.6, 2.0, 0.3))
    keys(tr, [(0, REST_L), (8.3, REST_L), (8.45, {"arm_l": (-40, 0, -60), "fore_l": (-40, 0, 20)}), (8.9, REST_L), (tr.seconds, REST_L)])
    tr.show("eyes2", [(0, None), (9.8, "eyes_up"), (10.9, None)])
    tr.show("eyes", [(0, None), (0.5, "eyes_half"), (1.25, "eyes_shut"), (1.45, "eyes_wide"), (1.9, None), (2.3, "eyes_half"), (3.0, "eyes_shut"), (8.4, "eyes_wide"),
                     (8.8, "eyes_left"), (9.2, "eyes_right"), (9.5, None), (9.8, None), (10.9, "eyes_half"), (11.4, None)])
    mouth = [(0, None), (3.4, "mouth_open")]
    for t in (3.6, 5.2, 6.8):
        mouth += [(t - 0.6, "mouth_pout"), (t, "mouth_o"), (t + 0.6, "mouth_open")]
    mouth += [(8.4, "mouth_wide"), (8.8, None), (9.8, "mouth_o"), (10.9, "mouth_smile"), (11.6, None)]
    tr.show("mouth", mouth)
    return tr


def snowball():
    """A snowball out of nowhere, splat on his cap. Outrage, a shaken spanner, then he laughs, brushes the cap off,
    scoops up snow of his own and sends one back."""
    tr = new(10.6)
    hit = 1.25
    src = np.array([46.0, 44.0, -70.0])
    cap_front = lambda t: add(at(tr.at(t), "hat", (0, 34.0, -4.0)), (0, 0, 0))
    for t in np.arange(hit - 0.35, hit + 0.001, 0.05):
        t = round(t, 2)
        u = (t - (hit - 0.35)) / 0.35
        place_at(tr, t, "snowball", tuple(src * (1 - u) + np.array(cap_front(hit)) * u + np.array([0, 3 * 4 * u * (1 - u), 0])))
    tr.show("splat", [(0, None), (hit, "splat"), (5.0, None)])
    tr.show("splat_crumb", [(0, None), (hit, "splat_crumb"), (5.4, None)])
    tr.key("hat", 0, 0, 0, 0)
    for t, x, z in ((hit, 0, 0), (hit + 0.08, -12, -10), (hit + 0.3, -8, -7), (5.7, -8, -7), (6.0, 2, 1), (6.15, 0, 0), (tr.seconds, 0, 0)):
        tr.key("hat", round(t, 2), x, 0, z)
    # his answer: the same ball, made and thrown back
    throw_t = 8.45
    for t in np.arange(throw_t, throw_t + 0.6, 0.05):
        t = round(t, 2)
        u = (t - throw_t) / 0.6
        start = at(tr.at(throw_t), "hand_l", (FIST_L[0], FIST_L[1] - 1.8, FIST_L[2])) if t > throw_t else None
        if start is None:
            continue
    lean = {"body": (4, 22, 0)}
    point = wield((-8.5, 30.0, -4.0), (0.1, 1, -0.3), {"arm_r": (-110, 0, 10), "fore_r": (-60, 0, 0)}, body=(4, 22, 0))
    shake = {**point, "arm_r": add(point["arm_r"], (-12, 0, 6)), "spanner": add(point["spanner"], (25, 0, 0))}
    brush = left_to(at(pose(head=(6, 10, 0)), "hat", (1.5, 35.5, -2.0)), {"arm_l": (-160, 0, -20), "fore_l": (-80, 0, 0)}, head=(6, 10, 0))
    brush2 = left_to(at(pose(head=(6, 10, 0)), "hat", (2.5, 35.5, 2.0)), brush, head=(6, 10, 0))
    legs, drop = crouch(3.5)
    down_body = (34, 10, 0)
    ground = left_to(np.subtract((6.0, 1.5, -8.0), drop), {"arm_l": (-60, 0, -10), "fore_l": (-30, 0, 0)}, body=down_body)
    pack = left_to((3.0, 20.0, -6.5), {"arm_l": (-60, 0, 0), "fore_l": (-90, 0, 0)})
    wind = {"arm_l": (-170, 0, -30), "fore_l": (-90, 0, 0)}
    throw = {"arm_l": (-100, 0, -20), "fore_l": (-10, 0, 0)}
    keys(tr, [(0, REST_RS), (2.5, REST_RS), (2.9, point), (3.05, shake), (3.2, point), (3.35, shake), (3.5, point), (3.9, REST_RS), (tr.seconds, REST_RS)])
    keys(tr, [(0, REST_L), (4.5, REST_L), (4.85, brush), (5.0, brush2), (5.15, brush), (5.3, brush2), (5.6, REST_L), (6.3, REST_L), (6.9, ground), (7.15, ground),
              (7.6, pack), (7.9, pack), (8.2, wind), (throw_t, throw), (8.8, {"arm_l": (-60, 0, -20), "fore_l": (-20, 0, 0)}), (9.6, REST_L), (tr.seconds, REST_L)])
    stand = {"leg_r": (0, 0, 4), "shin_r": (0, 0, 0), "leg_l": (0, 0, -4), "shin_l": (0, 0, 0)}
    keys(tr, [(0, stand), (6.3, stand), (6.9, legs), (7.15, legs), (7.6, stand), (tr.seconds, stand)])
    for t, y in ((0, 0), (6.3, 0), (6.9, drop[1]), (7.15, drop[1]), (7.6, 0), (tr.seconds, 0)):
        tr.move("root", t, 0, y, 0)
    keys(tr, [(0, {"body": BODY}), (hit, {"body": BODY}), (hit + 0.08, {"body": (-8, -6, 0)}), (hit + 0.4, {"body": (-4, -4, 0)}), (2.4, {"body": (2, 18, 0)}),
              (2.9, lean), (3.5, lean), (3.8, {"body": (-8, 4, 0)}), (4.0, {"body": (-6, 4, 0)}), (4.2, {"body": (-9, 4, 0)}), (4.4, {"body": (-6, 4, 0)}),
              (4.7, {"body": (0, 6, 0)}), (5.6, {"body": BODY}), (6.3, {"body": BODY}), (6.9, {"body": down_body}), (7.15, {"body": down_body}),
              (7.6, {"body": (0, 10, 0)}), (8.2, {"body": (-6, 24, 0)}), (throw_t, {"body": (8, 28, 0)}), (9.0, {"body": (0, 16, 0)}), (9.8, {"body": BODY}),
              (tr.seconds, {"body": BODY})])
    keys(tr, [(0, {"head": HEAD}), (0.5, {"head": (-2, -4, 6)}), (hit, {"head": (-2, -4, 6)}), (hit + 0.08, {"head": (-14, -14, -8)}), (hit + 0.5, {"head": (-8, -8, -4)}),
              (2.4, {"head": (4, 24, 0)}), (2.9, {"head": (6, 22, -4)}), (3.5, {"head": (6, 20, 4)}), (3.8, {"head": (-18, 10, 0)}), (4.0, {"head": (-12, 10, 4)}),
              (4.2, {"head": (-18, 10, -4)}), (4.5, {"head": (-8, 8, 0)}), (4.8, {"head": (6, 10, 0)}), (5.6, {"head": (2, 6, 0)}), (6.3, {"head": (10, 10, 0)}),
              (6.9, {"head": (-20, 0, 0)}), (7.6, {"head": (12, 10, 0)}), (8.2, {"head": (0, 20, 0)}), (throw_t, {"head": (0, 16, 0)}), (9.0, {"head": (-4, 20, 4)}),
              (9.9, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    for bone in ("arm_r", "arm_l"):                                   # the laugh shakes his shoulders
        for t, y in ((0, 0), (3.7, 0), (3.85, 0.9), (4.0, 0.1), (4.15, 0.9), (4.3, 0.1), (4.45, 0.7), (4.6, 0), (tr.seconds, 0)):
            tr.move(bone, t, 0, y, 0)
    # the snowball, first his own target, then what he made, in his fist, thrown back the way the first came
    for t in np.arange(7.15, throw_t + 0.001, 0.05):
        t = round(t, 2)
        place_at(tr, t, "snowball", at(tr.at(t), "hand_l", (FIST_L[0], FIST_L[1] - 1.6, FIST_L[2])))
    s0 = at(tr.at(throw_t), "hand_l", (FIST_L[0], FIST_L[1] - 1.6, FIST_L[2]))
    for k in range(1, 13):
        u = k / 12
        place_at(tr, round(throw_t + 0.05 * k, 2), "snowball", tuple(np.array(s0) * (1 - u) + src * u + np.array([0, 6 * 4 * u * (1 - u), 0])))
    tr.show("snowball", [(0, None), (hit - 0.35, "snowball"), (hit, None), (7.15, "snowball"), (throw_t + 0.6, None)])
    for bone, x in (("chunk1", -1.5), ("chunk2", 1.0), ("chunk3", 2.5)):
        t0 = 4.95 + 0.1 * x
        start = cap_front(t0)
        for k in range(9):
            g = k / 8
            place_at(tr, round(t0 + k * 0.08, 2), bone, add(start, (x * 1.5 * g, 1.5 * g - 30 * g * g, -2 * g)))
        show(tr, bone, (round(t0, 2), round(t0 + 0.64, 2)))
        tr.size(bone, 0, 1.4)
    tr.show("eyes", [(0, None), (0.4, "eyes_happy"), (hit, "eyes_shut"), (hit + 0.35, "eyes_wide"), (2.3, "eyes_half"), (2.9, "eyes_wide"), (3.6, "eyes_shut"),
                     (4.6, "eyes_happy"), (5.6, None), (6.4, "eyes_half"), (7.6, None), (8.2, "eyes_half"), (throw_t + 0.1, "eyes_happy"), (9.8, None)])
    tr.show("mouth", [(0, None), (0.4, "mouth_smile"), (hit, "mouth_o"), (2.3, "mouth_pout"), (2.9, "mouth_wide"), (3.6, "mouth_wide"), (4.6, "mouth_grin"),
                      (5.6, None), (6.4, "mouth_pout"), (8.0, "mouth_grin"), (throw_t, "mouth_o"), (8.8, "mouth_grin"), (9.9, None)])
    return tr


def lost_spanner():
    """Where is his spanner? Apron, boots, behind him, under his cap; he scratches his head over it, with the spanner."""
    tr = new(11.4)
    pocket = at(pose(), "body", (1.0, 12.6, -5.4))
    pat = left_to(pocket, {"arm_l": (-10, 0, -10), "fore_l": (-40, 0, 0)})
    pat2 = left_to(add(pocket, (-1.5, 1.0, 0)), pat)
    thigh = left_to(at(pose(), "leg_l", (4.6, 9.0, -2.2)), {"arm_l": (0, 0, -20), "fore_l": (-20, 0, 0)})
    lift = left_to(at(pose(head=(-6, -8, 3)), "hat", (4.6, 33.4, -3.0)), {"arm_l": (-150, 0, -20), "fore_l": (-60, 0, 0)}, head=(-6, -8, 3))
    raised = left_to(add(at(pose(head=(-6, -8, 3)), "hat", (4.6, 33.4, -3.0)), (1.0, 4.0, -1.5)), lift, head=(-6, -8, 3))
    scratch = reach("spanner", JAWS, add(at(pose(head=(-8, -10, -6)), "hat", (-2.0, 35.0, 0.5)), (0, 0.5, 0)), {"arm_r": "xyz", "fore_r": "x", "spanner": "x"},
                    {"arm_r": (-150, 0, 20), "fore_r": (-70, 0, 0), "spanner": (20, 0, 0)}, head=(-8, -10, -6))
    scratch2 = {**scratch, "spanner": add(scratch["spanner"], (14, 0, 0))}
    stare = wield((-4.5, 22.0, -7.5), (0.1, 1, -0.15), {"arm_r": (-60, 0, 10), "fore_r": (-80, 0, 0)})
    palm = left_to(at(pose(head=(18, 0, 0)), "head", (1.5, 30.5, -5.5)), {"arm_l": (-120, 0, 10), "fore_l": (-120, 0, 0)}, head=(18, 0, 0))
    keys(tr, [(0, REST_L), (0.6, REST_L), (0.9, pat), (1.05, pat2), (1.2, pat), (1.35, pat2), (1.7, thigh), (1.85, add_l(thigh, 6)), (2.0, thigh),
              (2.4, REST_L), (3.3, REST_L), (3.7, lift), (3.95, raised), (4.4, raised), (4.65, lift), (4.9, REST_L), (7.7, REST_L), (8.05, palm),
              (8.7, palm), (9.2, REST_L), (tr.seconds, REST_L)])
    tr.move("hat", 0, 0, 0, 0)
    tr.key("hat", 0, 0, 0, 0)
    for t, y, z, rx in ((3.7, 0, 0, 0), (3.95, 3.6, -1.0, -20), (4.4, 3.6, -1.0, -20), (4.65, 0, 0, 0)):
        tr.move("hat", t, 0, y, z)
        tr.key("hat", t, rx, 0, 0)
    tr.move("hat", tr.seconds, 0, 0, 0)
    tr.key("hat", tr.seconds, 0, 0, 0)
    keys(tr, [(0, REST_RS), (5.0, REST_RS), (5.4, scratch), (5.55, scratch2), (5.7, scratch), (5.85, scratch2), (6.0, scratch), (6.15, scratch2), (6.3, scratch),
              (6.9, scratch), (7.3, stare), (7.8, stare), (8.3, mix(stare, REST_RS, 0.5)), (10.0, REST_RS), (tr.seconds, REST_RS)])
    keys(tr, [(0, {"head": HEAD}), (0.3, {"head": (0, 26, 0)}), (0.6, {"head": (0, -24, 0)}), (0.9, {"head": (20, 6, 0)}), (1.7, {"head": (24, 14, 0)}),
              (2.1, {"head": (22, -16, 0)}), (2.6, {"head": (4, 50, 0)}), (3.1, {"head": (4, -50, 0)}), (3.5, {"head": (-6, -8, 3)}), (4.4, {"head": (-14, -8, 3)}),
              (4.9, {"head": (-6, -8, 3)}), (5.4, {"head": (-8, -10, -6)}), (6.3, {"head": (-8, -10, -6)}), (6.7, {"head": (-12, -24, -6)}), (6.9, {"head": (-14, -28, -6)}),
              (7.3, {"head": (4, -10, 0)}), (7.8, {"head": (6, -12, 4)}), (8.1, {"head": (18, 0, 0)}), (8.7, {"head": (20, 0, 4)}), (9.1, {"head": (0, 4, 8)}),
              (10.1, {"head": HEAD}), (tr.seconds, {"head": HEAD})])
    keys(tr, [(0, {"body": BODY}), (0.9, {"body": (4, 0, 0)}), (1.7, {"body": (8, 6, 0)}), (2.4, {"body": BODY}), (2.6, {"body": (-2, 30, 0)}), (3.1, {"body": (-2, -30, 0)}),
              (3.5, {"body": BODY}), (5.4, {"body": (-2, -4, 0)}), (6.9, {"body": (-2, -8, 0)}), (7.3, {"body": (-4, -6, 0)}), (8.1, {"body": (6, 0, 0)}),
              (8.7, {"body": (8, 0, 0)}), (9.1, {"body": (-2, 0, 0)}), (10.1, {"body": BODY}), (tr.seconds, {"body": BODY})])
    for bone in ("arm_r", "arm_l"):                                   # a sheepish shrug
        for t, y in ((0, 0), (9.1, 0), (9.3, 1.5), (9.65, 1.5), (9.9, 0), (tr.seconds, 0)):
            tr.move(bone, t, 0, y, 0)
    tr.show("eyes2", [(0, None), (4.0, "eyes_up"), (4.4, None), (5.4, "eyes_up"), (6.4, None)])
    tr.show("eyes", [(0, None), (0.2, "eyes_right"), (0.5, "eyes_left"), (0.8, None), (1.6, "eyes_half"), (2.4, None), (2.6, "eyes_right"), (3.0, "eyes_left"),
                     (3.4, None), (4.0, None), (4.4, None), (5.4, None), (6.4, "eyes_left"), (6.9, "eyes_wide"), (8.1, "eyes_shut"), (9.0, "eyes_happy"), (10.1, None)])
    tr.show("mouth", [(0, None), (0.2, "mouth_pout"), (2.4, "mouth_o"), (3.4, "mouth_pout"), (6.4, None), (6.9, "mouth_o"), (8.1, "mouth_pout"), (9.0, "mouth_grin"),
                      (10.1, None)])
    return tr
