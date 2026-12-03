"""The sorceress greets a newcomer: twelve seconds to a recorded line.

Times are seconds into the clip; the voice starts LEAD seconds in. WORDS holds when each word
of the line is spoken, as the voice service reported it.
"""
import math

from anim import Tracks

SECONDS = 12.0
LEAD = 0.35
NAME = "Magierin"
TEXT = "Ah, da bist du ja. Willkommen in Kronwerke, Reisender. Der Winter liegt noch tief über dem Land, aber unter dem Eis regt sich etwas. Komm näher, wir haben viel zu tun."
WORDS = [(0.0, 0.56), (0.64, 0.72), (0.76, 0.96), (1.0, 1.04), (1.12, 1.36), (1.76, 2.24), (2.32, 2.4), (2.48, 3.16), (3.2, 3.92), (4.16, 4.24), (4.32, 4.64),
         (4.68, 4.88), (5.0, 5.12), (5.2, 5.44), (5.52, 5.6), (5.68, 5.76), (5.84, 6.48), (6.64, 6.8), (6.96, 7.2), (7.28, 7.36), (7.44, 7.76), (7.84, 8.12),
         (8.16, 8.32), (8.4, 9.2), (9.24, 9.36), (9.44, 10.0), (10.03, 10.08), (10.16, 10.4), (10.44, 10.64), (10.72, 10.8), (10.88, 11.44)]
PAGES = [(0, 9), (9, 24), (24, 31)]            # which words stand in the speech box together
AUDIO = "audio/sorceress-greeting.mp3"
CAMERA = (   # time, where the camera is, what it looks at (metres: x to the right, y away, z up)
    (0.0, (2.9, -9.6, 1.3), (-0.15, 0, 1.0)),
    (4.5, (1.7, -7.6, 1.5), (-0.15, 0, 1.3)),
    (9.0, (0.5, -6.0, 1.75), (-0.15, 0, 1.55)),
    (SECONDS, (-0.4, -5.3, 1.85), (-0.15, 0, 1.65)),
)

# how she holds the staff: upper arm a little forward and out, forearm level, the staff upright in her fist
HOLD = {"arm_r": (-22, 0, 20), "fore_r": (-48, 0, 8)}
REST_L = {"arm_l": (5, 0, -5), "fore_l": (-10, 0, 0)}


def speech(tr, words, lead):
    """The mouth: one small opening on a word, a second on a long one, a wide one now and then; shut between."""
    mouth = [(0, None)]
    for n, (a, e) in enumerate(words):
        long = e - a
        first = "mouth_wide" if long > 0.5 else "mouth_o" if n % 6 == 4 else "mouth_open"
        mouth += [(lead + a, first), (lead + a + min(long, 0.13), None)]
        if long > 0.42:
            mouth += [(lead + a + 0.27, "mouth_open"), (lead + a + 0.27 + 0.11, None)]
    return mouth


def build():
    tr = Tracks(SECONDS)
    L = LEAD
    # she stands turned a little away, looking at her staff, then notices you
    tr.keys("root", [(t, 0, y, 0) for t, y in ((0, -20), (L + 0.45, -20), (L + 1.25, 5), (L + 1.9, 0), (L + 4.2, 3), (L + 6.8, -4), (L + 9.3, 0), (SECONDS, 0))])
    tr.keys("head", [(0, 8, -22, 0), (L + 0.1, 8, -22, 0),
                     (L + 0.5, -8, 16, 5),             # "Ah" - the head comes up and round, past you and back
                     (L + 1.3, 3, 4, -3),
                     (L + 2.0, -4, 0, 4),              # "Willkommen"
                     (L + 2.85, 7, -4, 0),             # a nod on "Kronwerke"
                     (L + 3.6, -2, 3, 3),
                     (L + 4.6, -10, 14, 4),            # "Der Winter" - she looks up and out, after her hand
                     (L + 6.3, -5, 18, 2),
                     (L + 7.1, 8, -20, -4),            # "unter dem Eis" - to the staff
                     (L + 8.7, -6, -24, -3),
                     (L + 9.4, -5, 0, 7),              # "Komm näher" - back to you, head on one side
                     (L + 10.4, 4, 0, -3),
                     (L + 11.2, -3, 0, 4), (SECONDS, 0, 0, 3)])
    # the left arm speaks along: upper arm and forearm
    ax, _, az = REST_L["arm_l"]
    fx = REST_L["fore_l"][0]
    tr.keys("arm_l", [(0, ax, 0, az), (L + 1.5, ax, 0, az),
                      (L + 2.1, -38, 0, -30), (L + 3.2, -30, 0, -36),            # an open hand: welcome
                      (L + 4.1, 0, 0, -6),
                      (L + 4.9, -70, 0, -50), (L + 6.2, -62, 0, -18),            # a sweep over the land
                      (L + 6.9, 0, 0, -5), (L + 9.2, 0, 0, -5),
                      (L + 9.5, -48, 0, -10), (L + 10.5, -44, 0, -12),           # the arm comes up to beckon
                      (L + 11.3, ax, 0, az), (SECONDS, ax, 0, az)])
    tr.keys("fore_l", [(0, fx, 0, 0), (L + 1.5, fx, 0, 0),
                       (L + 2.1, -48, 0, 0), (L + 3.2, -40, 0, 0),
                       (L + 4.1, -14, 0, 0),
                       (L + 4.9, -12, 0, 0), (L + 6.2, -26, 0, 0),
                       (L + 6.9, -12, 0, 0), (L + 9.2, -12, 0, 0),
                       (L + 9.5, -105, 0, 0), (L + 9.8, -50, 0, 0), (L + 10.1, -105, 0, 0), (L + 10.45, -55, 0, 0),   # the forearm beckons, twice
                       (L + 11.3, fx, 0, 0), (SECONDS, fx, 0, 0)])
    # the right arm holds the staff and lifts it when the ice stirs
    (ux, _, uz), (lx, _, lz) = HOLD["arm_r"], HOLD["fore_r"]
    tr.keys("arm_r", [(0, ux, 0, uz), (L + 6.6, ux, 0, uz), (L + 7.5, ux - 30, 0, uz + 12), (L + 8.9, ux - 26, 0, uz + 10), (L + 9.8, ux, 0, uz), (SECONDS, ux, 0, uz)])
    tr.keys("fore_r", [(0, lx, 0, lz), (L + 6.6, lx, 0, lz), (L + 7.5, lx - 16, 0, lz), (L + 8.9, lx - 12, 0, lz), (L + 9.8, lx, 0, lz), (SECONDS, lx, 0, lz)])
    # the crystal turns in its fork, faster while it is bright, and floats a little
    glow = ((0, 0.0), (L + 6.8, 0.0), (L + 7.7, 1.0), (L + 8.8, 0.85), (L + 9.9, 0.0), (SECONDS, 0.0))
    tr.value("glow", glow)
    spin = 0.0
    for i in range(int(SECONDS * 8) + 1):
        t = i / 8
        lit = max(0.0, min(1.0, (t - L - 6.8) / 0.9)) * max(0.0, min(1.0, (L + 9.9 - t) / 1.0))
        spin += 7 + 30 * lit
        tr.key("crystal", t, 0, spin, 0)
        tr.move("crystal", t, 0, 0.4 * math.sin(t * 2.6) + 1.2 * lit, 0)
    tr.show("mouth", speech(tr, WORDS, L) + [(L + 11.6, "mouth_grin")])
    eyes = [(0, None)]
    for t in (L + 0.42, L + 3.95, L + 6.6, L + 11.45):
        eyes += [(t, "eyes_shut"), (t + 0.12, None)]
    eyes += [(L + 0.56, "eyes_wide"), (L + 1.1, None), (L + 2.0, "eyes_happy"), (L + 2.45, None), (L + 7.2, "eyes_left"), (L + 8.9, None),
             (L + 9.3, "eyes_shut"), (L + 9.42, None), (L + 11.6, "eyes_happy")]
    tr.show("eyes", eyes)
    return tr


def rest():
    """How she stands when nothing happens."""
    tr = Tracks(1.0)
    for bone, (x, y, z) in list(HOLD.items()) + list(REST_L.items()):
        tr.key(bone, 0, x, y, z)
    tr.key("head", 0, -2, 0, 2)
    tr.value("glow", [(0, 0.0)])
    return tr
