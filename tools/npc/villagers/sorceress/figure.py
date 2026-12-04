"""The sorceress as data: colours, the painted texture, bones and boxes.

She stands on the slim woman's build and wears a skirt in place of legs. The bones she adds
to the shared ones are her staff with its crystal and what she conjures.
"""
import math

import kit
from body import Body
from kit import CLEAR, Figure, box, face, fur, fur_hem, grain, grid, metal, parse, rgb, rnd, strands

# ------------------------------------------------------------------------------------------
# colours

N = [rgb(c) for c in ('#4a5aa8', '#35428a', '#262f66', '#181d40')]          # the robe's night blue, light to deep
NL = [rgb(c) for c in ('#6070be', '#4a5aa8', '#35428a', '#262f66')]         # the same cloth where it lies on top
I = [rgb(c) for c in ('#e4faff', '#9be6ff', '#43bdf2', '#1f7fd0')]          # ice
G = [rgb(c) for c in ('#fff2b0', '#f5cb52', '#d2942a', '#8e5a16')]          # gold
F = [rgb(c) for c in ('#ffffff', '#e6eef8', '#c2d0e6', '#9db0cf')]          # fur
H = [rgb(c) for c in ('#f5b068', '#d98444', '#b5642e', '#864420')]          # hair, copper against all the blue
S = [rgb(c) for c in ('#ffe3c8', '#f6cfae', '#e3b08c', '#c98f6e')]          # skin
W = [rgb(c) for c in ('#8a6240', '#63432b', '#42291a')]                     # the staff's wood
P = [rgb(c) for c in ('#6d58b8', '#4c3d8c', '#342a66')]                     # the cape's lining
CLEAR = (0, 0, 0, 0)
FACE_KEY = {
    'a': S[0], 'b': S[1], 'c': S[2], 'd': S[3],
    'g': H[0], 'H': H[1], 'h': H[2], 'j': H[3],
    'n': rgb('#9a5226'), 'K': rgb('#3b2228'),
    'W': rgb('#ffffff'), 'w': rgb('#d3dcee'), 'i': rgb('#8fe0ff'), 'I': rgb('#36a9ea'), 'D': rgb('#1a3f8f'),
    'r': rgb('#f7b9a6'), 'L': rgb('#d5687a'), 'l': rgb('#ee9aa2'), 'M': rgb('#5a2233'), '.': CLEAR,
}

# ------------------------------------------------------------------------------------------
# painting


def cloth(face, w, h, shades=None, seed=0):
    """Her cloth is the robe's night blue unless told otherwise."""
    return kit.cloth(face, w, h, shades or N, seed)


def placket(px):
    """Down the middle of a front: a seam of ice between two gold threads."""
    cx = len(px[0]) // 2
    for row in px:
        row[cx - 2], row[cx - 1], row[cx], row[cx + 1] = G[2], I[2], I[1], G[2]


def frog(px, y):
    """A clasp across the placket."""
    cx = len(px[0]) // 2
    for x in (cx - 4, cx - 3, cx + 2, cx + 3):
        px[y][x] = G[1]
    px[y][cx - 5], px[y][cx + 4] = G[0], G[0]


def torso(face, w, h):
    px = cloth(face, w, h, seed=1)
    if face == 'front':
        placket(px)
    return px


def chest(face, w, h):
    if face == 'bottom':
        return grid(w, h, N[2])
    px = cloth(face, w, h, seed=2)
    if face == 'front':
        for x in range(w):
            px[0][x] = N[0]
        placket(px)
        frog(px, 2)
    return px


def waist(face, w, h):
    px = cloth(face, w, h, seed=3)
    if face in ('top', 'bottom'):
        return px
    lit = face in ('front', 'right')
    if face == 'front':
        placket(px)
        frog(px, 1)
    for x in range(w):                             # the belt
        for i, y in enumerate(range(h - 4, h)):
            px[y][x] = (G[0], G[1], G[1], G[2])[i] if lit else (G[1], G[2], G[2], G[3])[i]
    if face == 'front':                            # the buckle: an ice stone in a gold frame
        cx = w // 2
        for y in range(h - 5, h):
            for x in range(cx - 3, cx + 3):
                edge = y in (h - 5, h - 1) or x in (cx - 3, cx + 2)
                px[y][x] = (G[0] if y == h - 5 or x == cx - 3 else G[3]) if edge else I[1]
        px[h - 4][cx - 2], px[h - 2][cx + 1] = I[0], I[2]
    return px


def skirt(tier):
    def paint(face, w, h):
        px = cloth(face, w, h, seed=4 + tier)
        if face in ('top', 'bottom'):
            return px
        lit = face in ('front', 'right')
        for x in range(1, w - 1):                  # folds
            if x % 4 == 3:
                for y in range(h):
                    px[y][x] = N[2] if lit else N[3]
            elif x % 8 == 1 and lit:
                for y in range(h // 2, h):
                    px[y][x] = N[0]
        if tier > 0:
            for x in range(w):                     # the step above catches the light
                if x % 4 != 3:
                    px[0][x] = N[0] if lit else N[1]
            for x in range(1, w - 1):              # stars stitched in gold thread
                for y in range(1, h - (4 if tier == 3 else 0)):
                    if rnd(x, y, 60 + tier + len(face), 37) == 0 and x % 4 != 3:
                        px[y][x] = G[1] if lit else G[2]
        if face == 'front':
            placket(px)
        if tier == 3:                              # the hem: gold thread over a band of ice
            for x in range(w):
                px[h - 4][x] = G[1] if lit else G[2]
                px[h - 3][x] = I[0] if x % 4 == 0 else I[2]
                px[h - 2][x] = I[1] if (x // 2) % 2 == 0 else I[2]
                px[h - 1][x] = I[3]
        return px
    return paint


def mantle(face, w, h):
    px = cloth(face, w, h, NL, seed=9)
    if face in ('top', 'bottom'):
        return px
    fur_hem(px, F, 2, face in ('front', 'right'))
    if face == 'front':                            # the clasp
        cx = w // 2
        for dx, dy, c in ((-2, 0, G[1]), (-1, 0, G[0]), (0, 0, G[0]), (1, 0, G[2]), (-2, 1, G[1]), (-1, 1, I[0]), (0, 1, I[1]), (1, 1, G[2]),
                          (-2, 2, G[2]), (-1, 2, I[1]), (0, 2, I[2]), (1, 2, G[3]), (-1, 3, G[2]), (0, 3, G[3])):
            px[dy][cx + dx] = c
    return px


def shoulder(face, w, h):
    px = cloth(face, w, h, NL, seed=10)
    if face in ('top', 'bottom'):
        return px
    fur_hem(px, F, 2, face in ('front', 'right'))
    return px


def sleeve(face, w, h):
    return cloth(face, w, h, seed=13)


def arm(face, w, h):
    px = cloth(face, w, h, seed=11)
    if face == 'bottom':
        return grid(w, h, S[2])
    if face == 'top':
        return px
    lit = face in ('front', 'right')
    for y in range(h - 5, h):                      # the hand
        for x in range(w):
            px[y][x] = S[1] if lit else S[2]
        if lit:
            px[y][0] = S[0]
        px[y][w - 1] = S[2] if lit else S[3]
    for x in range(w):
        px[h - 1][x] = S[2] if lit else S[3]
        if x % 2 == 1 and face == 'front':
            px[h - 2][x] = S[2]                    # fingers
    return px


def cuff(face, w, h):
    px = cloth(face, w, h, NL, seed=12)
    if face == 'bottom':
        return grid(w, h, N[3])
    if face == 'top':
        return px
    lit = face in ('front', 'right')
    for x in range(w):
        px[h - 4][x] = G[1] if lit else G[2]
        px[h - 3][x] = I[0] if x % 4 == 1 else I[2]
        px[h - 2][x] = I[1] if (x // 2) % 2 == 0 else I[2]
        px[h - 1][x] = I[3]
    return px


# the face, as you look at her; her fringe hangs before it on a layer of its own
FACE = [
    "hHHHHHHHHHHHHHHh",
    "HHHHHHHHHHHHHHHH",
    "HHbbbbbbbbbbbbHH",
    "hbbaaaaaaaaaabbh",
    "hbbnnnaaaannnbbh",
    "hbnbbbbaabbbbnbh",
    "hbKKKKbbbbKKKKbh",
    "hKWDDWbbbbWDDWKh",
    "hbWIiWbabbWIiWbh",
    "hbwIIwbcbbwIIwbh",
    "bbrrbbbbbbbbrrbb",
    "bbbbbcbbbbcbbbbb",
    "bbbbbbLLLLbbbbbb",
    "cbbbbbbccbbbbbbc",
    "cbbbbbbbbbbbbbbc",
    "dccbbbbbbbbbbccd",
]
# what can lie over the eyes (columns 1 to 14, rows 6 to 9) and over the mouth (columns 5 to 10, rows 11 to 14)
EYES = {
    "eyes_shut": ["bbbbbbbbbbbbbb", "bbbbbbbbbbbbbb", "KKKKKbabbKKKKK", "bbbbbbcbbbbbbb"],
    "eyes_happy": ["bbbbbbbbbbbbbb", "bbKKKbbbbKKKbb", "bKbbbKabKbbbKb", "bbbbbbcbbbbbbb"],
    "eyes_half": ["bbbbbbbbbbbbbb", "KKKKKbbbbKKKKK", "bWIiWbabbWIiWb", "bwIIwbcbbwIIwb"],
    "eyes_wide": ["KKKKKKbbKKKKKK", "KWDDWbbbbWDDWK", "bWIiWbabbWIiWb", "bWIIWbcbbWIIWb"],
    "eyes_left": ["bKKKKbbbbKKKKb", "KDDWWbbbbDDWWK", "bIiWWbabbIiWWb", "bIIwwbcbbIIwwb"],
    "eyes_right": ["bKKKKbbbbKKKKb", "KWWDDbbbbWWDDK", "bWWIibabbWWIib", "bwwIIbcbbwwIIb"],
}
MOUTHS = {
    "mouth_open": ["cbbbbc", "bLLLLb", "bbMMbb", "bbbbbb"],
    "mouth_wide": ["cbbbbc", "bLLLLb", "bbMMbb", "bbllbb"],
    "mouth_o": ["bbbbbb", "bbLLbb", "bbMMbb", "bbccbb"],
    "mouth_grin": ["LbbbbL", "bLWWLb", "bbLLbb", "bbbbbb"],
    "mouth_pout": ["bbbbbb", "bbLLbb", "bbccbb", "bbbbbb"],
    "mouth_chew": ["bbbbbr", "bLLLbr", "bbbbcb", "bbbbbb"],          # shut, a cheek full, to one side
    "mouth_chew2": ["rbbbbb", "rbLLLb", "bcbbbb", "bbbbbb"],         # and to the other
    "mouth_smile": ["bbbbbb", "LbbbbL", "bLLLLb", "bbbbbb"],
}
FRINGE = [
    "gHHHgHHHHHHHgHHHHh",
    "HHgHHHhHHgHHHHhHHh",
    "HHhHgHHhHHHgHHhHHH",
    "HhhHHgHHh.hHgHhhHH",
    "Hh.hHHHh...hHHh.hH",
    "h...hHh.....hh...h",
]


def head(face, w, h):
    if face == 'front':
        return parse(FACE, FACE_KEY)
    if face == 'bottom':
        return grid(w, h, S[3])
    px = strands(face, w, h, H)
    if face in ('left', 'right'):                  # a strip of cheek shows before the hair
        first, second = (0, 1) if face == 'left' else (w - 1, w - 2)
        for y in range(5, h):
            px[y][first] = S[1] if y < h - 2 else S[2]
        for y in range(8, h - 1):
            px[y][second] = S[2]
    return px


def lock(face, w, h):
    return strands(face, w, h, H, tips=2 if face not in ('top', 'bottom') else 0)


def fringe(face, w, h):
    if face == 'front':
        return parse(FRINGE, FACE_KEY)
    return strands(face, w, h, H)


def nape(face, w, h):
    return strands(face, w, h, H, tips=2 if face == 'back' else 0)


def braid(face, w, h):
    """One thick braid down her back, held by a gold ring near its end."""
    if face in ('top', 'bottom'):
        return grid(w, h, H[2])
    lit = face in ('right', 'front')
    px = grid(w, h, H[1])
    for y in range(h):
        for x in range(w):
            k = (int(abs(x - (w - 1) / 2)) + y) % 4          # the strands cross in chevrons
            c = H[0] if k == 0 else H[3] if k == 3 else H[1] if k == 1 else H[2]
            if not lit and face != 'back':
                c = H[2] if c in (H[0], H[1]) else H[3]
            px[y][x] = c
    for x in range(w):
        px[h - 7][x], px[h - 6][x] = G[0] if x < w - 1 else G[2], G[2]
    for i, y in enumerate(range(h - 3, h)):                   # the tuft below the ring thins out
        for x in range(w):
            if x < i or x >= w - i:
                px[y][x] = CLEAR
    return px


def stars(px, seed, lit=True, big=()):
    h, w = len(px), len(px[0])
    for y in range(1, h - 1):
        for x in range(1, w - 1):
            if rnd(x, y, seed, 43) == 0:
                px[y][x] = G[1] if lit else G[2]
    for x, y in big:                               # a few larger ones: a spark of five
        for dx, dy in ((0, 0), (1, 1), (-1, -1), (-1, 1), (1, -1)):
            if 0 <= x + dx < w and 0 <= y + dy < h:
                px[y + dy][x + dx] = G[0] if (dx, dy) == (0, 0) else G[1]


def brim(face, w, h):
    if face == 'top':
        px = grain(grid(w, h, N[1]), 20)
        for y in range(h):
            for x in range(w):
                d = max(abs(x - (w - 1) / 2), abs(y - (h - 1) / 2))
                if d > w / 2 - 1:
                    px[y][x] = G[2]                # a gold thread round the edge
                elif d > w / 2 - 2.5:
                    px[y][x] = N[2]
        stars(px, 3, True, ((5, 6), (26, 5), (25, 26), (6, 25), (15, 3)))
        return px
    if face == 'bottom':
        return grid(w, h, N[3])
    return grid(w, h, N[3] if face in ('back', 'left') else N[2])


def cone(level):
    def paint(face, w, h):
        px = cloth(face, w, h, seed=30 + level)
        if face in ('top', 'bottom'):
            return px
        lit = face in ('front', 'right')
        stars(px, 40 + level * 3 + len(face), lit, ((w // 4, h // 3),) if level in (0, 2) and face in ('front', 'left') else ())
        if level == 0:                             # the band and its stone
            for x in range(w):
                px[h - 3][x] = G[0] if lit else G[1]
                px[h - 2][x] = G[1] if lit else G[2]
                px[h - 1][x] = G[2] if lit else G[3]
            if face == 'front':
                cx = w // 2
                for dx, dy, c in ((-1, -5, I[0]), (0, -5, I[1]), (-2, -4, I[0]), (-1, -4, I[0]), (0, -4, I[1]), (1, -4, I[2]),
                                  (-2, -3, I[1]), (-1, -3, I[1]), (0, -3, I[2]), (1, -3, I[3]), (-1, -2, I[2]), (0, -2, I[3])):
                    px[h + dy][cx + dx] = c
        if level == 1 and face == 'right':         # a patch, sewn on with care and no skill
            for y in range(2, 6):
                for x in range(3, 8):
                    if (x, y) not in ((3, 2), (7, 5)):
                        px[y][x] = P[0]
            for x, y in ((3, 3), (5, 2), (7, 3), (4, 5), (6, 5)):
                px[y][x] = G[1]
        return px
    return paint


SNOWFLAKE = [
    "......I......",
    "....I.I.I....",
    ".....iIi.....",
    ".I....I....I.",
    "..I.i.I.i.I..",
    "...Ii.i.iI...",
    "IIiIIiWiIIiII",
    "...Ii.i.iI...",
    "..I.i.I.i.I..",
    ".I....I....I.",
    ".....iIi.....",
    "....I.I.I....",
    "......I......",
]


def cape(face, w, h):
    if face == 'front':                            # the lining, towards her back
        return cloth('front', w, h, [P[0], P[1], P[2], P[2]], seed=50)
    px = cloth('back', w, h, [N[0], N[1], N[2], N[3]], seed=52)
    if face == 'back':
        for y in range(h):
            px[y][0], px[y][1] = G[1], G[2]
            px[y][w - 1], px[y][w - 2] = G[3], G[2]
        stars(px, 9, False)
        for x in range(w):
            px[h - 4][x] = G[2]
            px[h - 3][x] = I[2] if x % 2 == 0 else N[2]
            if x % 4 == 3:                         # the edge is cut in points
                px[h - 2][x] = CLEAR
            if x % 4 in (2, 3, 0):
                px[h - 1][x] = CLEAR
        key = {'I': I[1], 'i': I[2], 'W': I[0]}
        ox, oy = (w - 13) // 2, h // 2 - 9
        for y, row in enumerate(SNOWFLAKE):
            for x, ch in enumerate(row):
                if ch != '.':
                    px[oy + y][ox + x] = key[ch]
    return px


def shaft(face, w, h):
    if face in ('top', 'bottom'):
        return grid(w, h, G[2])
    px = grid(w, h, W[1])
    lit = face in ('front', 'right')
    for y in range(h):
        px[y][0] = W[0] if lit else W[1]
        px[y][w - 1] = W[1] if lit else W[2]
        if (y + (0 if lit else 2)) % 14 == 5:
            px[y][0], px[y][w - 1] = W[2], W[2]    # knots in the grain
    for y in range(0, 5):
        px[y][0], px[y][w - 1] = (G[0], G[1]) if lit else (G[2], G[3])
    for y in range(h - 5, h):
        px[y][0], px[y][w - 1] = (G[1], G[2]) if lit else (G[2], G[3])
    grip = h - 36                                  # leather where her hand lies
    for y in range(grip, grip + 12):
        px[y][0], px[y][w - 1] = (W[2], rgb('#2c1a10')) if y % 3 else (rgb('#7a5236'), W[2])
    return px


def crystal(face, w, h):
    if face == 'top':
        return grid(w, h, I[0])
    if face == 'bottom':
        return grid(w, h, I[3])
    px = grid(w, h, I[1])
    for y in range(h):
        for x in range(w):
            k = x + y
            px[y][x] = I[0] if k < 2 else I[1] if k < 5 else I[2] if k < 8 else I[3]
    px[1][w - 2] = I[0]
    if face in ('back', 'left'):
        px = [[I[1] if c == I[0] else I[2] if c == I[1] else I[3] for c in row] for row in px]
    return px


# what she conjures: a hole in the air and what comes out of it
V = [rgb(c) for c in ('#f3deff', '#c690ff', '#8d52e4', '#4b2599', '#1d0d47')]     # the portal's violet, light to deep
DOUGH = [rgb(c) for c in ('#f0c078', '#d99c52', '#b47636')]
ICING = [rgb(c) for c in ('#ffc4dd', '#ff8fc0', '#e0629c')]


def swirl(arms, twist, hole, edge):
    """A round face of spiral arms; `hole` leaves the space between the arms open, `edge` rings it with sparks."""
    def paint(face, w, h):
        px = grid(w, h, CLEAR)
        if face not in ('front', 'back'):
            return px
        c = (w - 1) / 2
        for y in range(h):
            for x in range(w):
                dx, dy = x - c, y - c
                r = math.hypot(dx, dy) / (w / 2)
                if r > 1.0:
                    continue
                a = math.atan2(dy, dx if face == 'front' else -dx)
                k = (a * arms / (2 * math.pi) + r * twist) % 1.0
                if edge and r > 0.86:
                    px[y][x] = V[0] if rnd(x, y, 5, 3) == 0 else V[1]
                elif r < 0.2 and not hole:
                    px[y][x] = V[4]
                elif k < 0.3:
                    px[y][x] = V[1] if r > 0.55 else V[2]
                elif k < 0.5:
                    px[y][x] = V[2] if r > 0.55 else V[3]
                elif not hole:
                    px[y][x] = V[3] if r > 0.6 else V[4]
        if not hole:
            px[int(c)][int(c)] = V[0]                  # a star far inside
        return px
    return paint


def donut(rows):
    """A ring of dough under pink icing, seen on its flat sides; `rows` of it are left (the far end is bitten off)."""
    def paint(face, w, h):
        if face in ('front', 'back'):
            px = grid(w, h, CLEAR)
            for y in range(h):
                for x in range(w):
                    dx, dy = x - (w - 1) / 2, y - 3.5      # the whole ring is eight pixels high
                    r = math.hypot(dx, dy)
                    if r > 4.2 or r < 1.0:
                        continue
                    if face == 'front':                    # the underside; the icing looks at whoever she holds it up to
                        px[y][x] = DOUGH[1] if r < 3.4 else DOUGH[2]
                    elif r > 3.5:
                        px[y][x] = DOUGH[0]
                    else:
                        k = rnd(x, y, 9, 9)
                        px[y][x] = I[1] if k == 0 else G[0] if k == 1 else F[0] if k == 2 else ICING[0] if dy < -1 else ICING[1]
            if rows < 8:                                   # teeth marks along the far end
                for x in range(w):
                    if x % 3 == 1:
                        px[h - 1][x] = CLEAR
            return px
        px = grid(w, h, DOUGH[1])
        if face in ('left', 'right'):
            for y in range(h):
                px[y][w - 1 if face == 'right' else 0] = ICING[2]
            px[0] = [CLEAR] * w
            if rows == 8:
                px[h - 1] = [CLEAR] * w
        else:
            for x in range(w):
                px[0][x] = ICING[2]
            px = [[CLEAR if x in (0, w - 1) else c for x, c in enumerate(row)] for row in px]
            if face == 'bottom' and rows < 8:
                px = grid(w, h, DOUGH[0])
        return px
    return paint

# ------------------------------------------------------------------------------------------
# the figure

BODY = Body("female", "slim")
HEAD = BODY.head(head)

from . import props        # noqa: E402  what she conjures in her idles, painted with the colours above

FIGURE = Figure(
    "sorceress", BODY,
    bones=[     # name, parent, joint from the parent's joint, rotation at rest
        ("hat", "head", (0, 8, 0), (-7, 0, 3)),            # on the crown, askew
        ("hat_mid", "hat", (0, 5, 0), (-9, 0, 0)),
        ("hat_tip", "hat_mid", (0, 4, 0.5), (-24, 0, 6)),
        ("staff", "fore_r", (0, -4.8, 0), None),
        ("crystal", "staff", (0, 24.4, 0), (0, 45, 0)),
        # what she conjures: the hole in the air to her left faces her, what she takes from it lies in her left hand
        ("portal", "root", (10.5, 22.5, -6), (0, 40, 0)),
        ("portal_in", "portal", (0, 0, 0), None),
        ("donut", "fore_l", (0, -6, -0.6), None),
    ] + props.BONES,
    parts=[     # box(bone, name, low corner from the bone's joint, size, painter)
        box("skirt", "skirt0", (-4, -3, -2), (8, 3, 4), skirt(0)),
        box("skirt", "skirt1", (-4.5, -6, -2.5), (9, 3, 5), skirt(1)),
        box("skirt", "skirt2", (-5, -9, -3), (10, 3, 6), skirt(2)),
        box("skirt", "skirt3", (-5.5, -12, -3.5), (11, 3, 7), skirt(3)),
        BODY.torso(torso),
        BODY.waist(waist),
        BODY.over("torso", "mantle", mantle, out=(0.5, 0.75), rows=(0, 3)),
        BODY.over("torso", "collar", fur(F), out=(0.25, 0.6), rows=(-0.8, 0.4)),
        BODY.chest(chest),
        box("cape", "cape", (-4, -18, 0), (8, 18, 1), cape),
        HEAD,
        box("head", "fringe", (-4.5, 5.5, -4.7), (9, 3, 0.5), fringe),
        box("head", "lock_r", (-5, -0.5, -3.6), (1, 8.5, 4), lock),
        box("head", "lock_l", (4, -0.5, -3.6), (1, 8.5, 4), lock),
        box("head", "nape", (-4.5, -1.5, 3.5), (9, 9.5, 1), nape),
        box("hair", "braid", (-1.5, -11.5, -0.7), (3, 12, 1.5), braid),
        box("hat", "brim", (-8, 0, -8), (16, 1, 16), brim),
        box("hat", "cone0", (-4, 1, -4), (8, 4, 8), cone(0)),
        box("hat_mid", "cone1", (-3, 0, -3), (6, 4, 6), cone(1)),
        box("hat_tip", "cone2", (-2, 0, -2.5), (4, 3, 4), cone(2)),
        box("hat_tip", "cone3", (-1, 3, -1.5), (2, 3, 2), cone(3)),
        BODY.arms(sleeve, arm, joined=False),
        BODY.over("arm", "shoulder", shoulder, out=((0.6, 0), 0.6), rows=(-0.4, 3.2)),
        BODY.over("fore", "cuff", cuff, out=0.5, rows=(1, 5)),
        box("staff", "shaft", (-0.5, -14.2, -0.5), (1, 35, 1), shaft),
        box("staff", "fork", (-2, 20.8, -0.5), (4, 1, 1), metal(G)),
        box("staff", "prong_r", (-2, 21.8, -0.5), (1, 3, 1), metal(G)),
        box("staff", "prong_l", (1, 21.8, -0.5), (1, 3, 1), metal(G)),
        box("crystal", "crystal", (-1, -2, -1), (2, 4, 2), crystal, glow=1),
        face(HEAD, FACE, FACE_KEY, EYES, MOUTHS),
        # what she conjures: shown only while an animation says so
        box("portal", "portal", (-4.5, -4.5, -0.2), (9, 9, 0.4), swirl(3, 1.6, False, True), glow=1, group="portal"),
        box("portal_in", "portal_in", (-3, -3, -0.45), (6, 6, 0.9), swirl(4, -2.2, True, False), glow=1, group="portal_in"),
        box("donut", "donut_full", (-2, -3.7, -0.75), (4, 4, 1.5), donut(8), group="donut"),
        box("donut", "donut_bite1", (-2, -2.7, -0.75), (4, 3, 1.5), donut(6), group="donut"),
        box("donut", "donut_bite2", (-2, -1.7, -0.75), (4, 2, 1.5), donut(4), group="donut"),
        props.parts(HEAD),
    ],
    # cloth, hair and the hat never hang still
    sway={
        "cape": {"x": (-5, 3, 1.9, 0)},
        "hair": {"x": (-4, 3, 1.9, 0.8), "z": (0, 2, 1.3, 0)},
        "skirt": {"z": (0, 1.2, 1.9, 0.4)},
        "hat_mid": {"x": (0, 2.5, 2.3, 1.0), "z": (0, 2, 1.7, 0)},
        "hat_tip": {"x": (0, 6, 2.3, 0), "z": (0, 7, 1.7, 0.6)},
    },
    upright={"staff": (3, 0, 0), **props.UPRIGHT},     # the staff stands in the world, whatever the arm that holds it does
    light="crystal",
    atlas=512,                                 # her props no longer fit on 256
)
