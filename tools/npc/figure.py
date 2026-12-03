"""The sorceress as data: colours, the painted texture, bones and boxes.

Nothing here draws or animates. `fast.py` draws the figure the way the game does, `greeting.py`
and its like move it, `blender_view.py` builds it in Blender for a closer look. The texture
has two pixels to the model's unit, so a face is 16 by 16.

Model units are Minecraft pixels (16 to a block): x to her left, y up, z to her back.
"""
import math

from PIL import Image

T = 2                                          # texture pixels to the model's unit

# ------------------------------------------------------------------------------------------
# colours


def rgb(h):
    h = h.lstrip('#')
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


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
# painting: every painter gets a face's name and its size in texture pixels and returns the
# pixels, row by row from the top. 'front' is painted as you see her from the front.


def grid(w, h, fill):
    return [[fill] * w for _ in range(h)]


def parse(rows, key=None):
    key = key or FACE_KEY
    return [[key[ch] for ch in row] for row in rows]


def rnd(x, y, seed, m):
    """A number below m for a place, the same one every time."""
    return (((x * 73856093) ^ (y * 19349663) ^ (seed * 83492791)) >> 3) % m


def tone(c, k):
    return (min(255, int(c[0] * k)), min(255, int(c[1] * k)), min(255, int(c[2] * k)), c[3])


def grain(px, seed=0):
    """The weave: a pixel here and there a shade darker or lighter."""
    for y, row in enumerate(px):
        for x, c in enumerate(row):
            if c[3] == 0:
                continue
            k = rnd(x, y, seed, 100)
            if k < 9:
                row[x] = tone(c, 0.93)
            elif k >= 93:
                row[x] = tone(c, 1.06)
    return px


def cloth(face, w, h, ramp=None, seed=0):
    """A box of cloth: light from her upper right, the far sides a shade deeper."""
    ramp = ramp or N
    if face == 'top':
        return grain(grid(w, h, ramp[0]), seed)
    if face == 'bottom':
        return grid(w, h, ramp[3])
    lit = face in ('front', 'right')
    px = grid(w, h, ramp[1] if lit else ramp[2])
    for y in range(h):
        if w > 3:
            px[y][0] = ramp[0] if lit else ramp[1]
            px[y][w - 1] = ramp[2] if lit else ramp[3]
    if h > 5:
        for x in range(w):
            px[h - 1][x] = ramp[2] if lit else ramp[3]
    return grain(px, seed)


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


def fur_hem(px, rows=2, lit=True):
    h, w = len(px), len(px[0])
    for x in range(w):
        k = (x * 5 + 2) % 7
        if k % 3 != 1:
            px[h - rows - 1][x] = F[1] if lit else F[2]            # tufts standing up into the cloth
        for y in range(h - rows, h):
            px[y][x] = (F[0] if k < 4 else F[1]) if lit else (F[1] if k < 4 else F[2])
        if k in (2, 5):
            px[h - 1][x] = F[2] if lit else F[3]


def mantle(face, w, h):
    px = cloth(face, w, h, NL, seed=9)
    if face in ('top', 'bottom'):
        return px
    fur_hem(px, 2, face in ('front', 'right'))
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
    fur_hem(px, 2, face in ('front', 'right'))
    return px


def fur(face, w, h):
    if face == 'bottom':
        return grid(w, h, F[3])
    px = grid(w, h, F[0])
    for y in range(h):
        for x in range(w):
            k = (x * 3 + y * 5) % 7
            px[y][x] = F[1] if k < 2 else F[0]
            if y == h - 1 and face != 'top':
                px[y][x] = F[2] if k % 2 == 0 else F[1]
    if face in ('back', 'left'):
        px = [[F[1] if c == F[0] else F[2] if c == F[1] else F[3] for c in row] for row in px]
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


def hair(face, w, h, tips=0):
    if face == 'bottom':
        return grid(w, h, H[3])
    px = grid(w, h, H[1])
    lit = face in ('front', 'right', 'top')
    for y in range(h):
        for x in range(w):
            k = (x * 7 + (y // 5) * 3) % 5         # strands, shifting every few rows
            c = H[0] if k == 0 else H[2] if k in (2, 3) and (x + y // 3) % 2 == 0 else H[1]
            if not lit:
                c = H[1] if c == H[0] else H[2] if c == H[1] else H[3]
            px[y][x] = c
    if face != 'top' and h > 8 and lit:            # a band of shine below the crown
        for x in range(w):
            if (x * 7) % 5 in (1, 4):
                px[2][x] = H[0]
                px[3][x] = H[0]
    for i in range(tips):                          # ragged ends
        for x in range(w):
            if ((x * 5 + i * 3) % 7) < 2 + i:
                px[h - 1 - i][x] = CLEAR
    return px


def head(face, w, h):
    if face == 'front':
        return parse(FACE)
    if face == 'bottom':
        return grid(w, h, S[3])
    px = hair(face, w, h)
    if face in ('left', 'right'):                  # a strip of cheek shows before the hair
        first, second = (0, 1) if face == 'left' else (w - 1, w - 2)
        for y in range(5, h):
            px[y][first] = S[1] if y < h - 2 else S[2]
        for y in range(8, h - 1):
            px[y][second] = S[2]
    return px


def lock(face, w, h):
    return hair(face, w, h, tips=2 if face not in ('top', 'bottom') else 0)


def fringe(face, w, h):
    if face == 'front':
        return parse(FRINGE)
    return hair(face, w, h)


def nape(face, w, h):
    return hair(face, w, h, tips=2 if face == 'back' else 0)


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


def strip(mapping, name):
    def paint(face, w, h):
        return parse(mapping[name]) if face == 'front' else grid(w, h, CLEAR)
    return paint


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


def gold(face, w, h):
    lit = face in ('front', 'right', 'top')
    px = grid(w, h, G[1] if lit else G[2])
    for y in range(h):
        px[y][0] = G[0] if lit else G[1]
        if w > 1:
            px[y][w - 1] = G[2] if lit else G[3]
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
# the figure: bones (name, parent, pivot, rotation at rest) and boxes (bone, name, corner, size, painter, glow)

BONES = [
    ("root", None, (0, 0, 0), None),
    ("skirt", "root", (0, 12, 0), None),
    ("body", "root", (0, 12, 0), None),
    ("chest", "body", (0, 20.6, -2), (-18, 0, 0)),
    ("cape", "body", (0, 23, 2.5), None),
    ("head", "body", (0, 24, 0), None),
    ("hair", "head", (0, 24, 5), None),
    ("hat", "head", (0, 31, 0), (-7, 0, 3)),
    ("hat_mid", "hat", (0, 36, 0), (-9, 0, 0)),
    ("hat_tip", "hat_mid", (0, 40, 0.5), (-24, 0, 6)),
    ("arm_r", "body", (-5.5, 22.5, 0), None),
    ("fore_r", "arm_r", (-5.5, 18, 0), None),
    ("arm_l", "body", (5.5, 22.5, 0), None),
    ("fore_l", "arm_l", (5.5, 18, 0), None),
    ("staff", "fore_r", (-5.5, 13.2, 0), None),
    ("crystal", "staff", (-5.5, 37.6, 0), (0, 45, 0)),
    # what she conjures: the hole in the air to her left faces her, what she takes from it lies in her left hand
    ("portal", "root", (10.5, 22.5, -6), (0, 40, 0)),
    ("portal_in", "portal", (10.5, 22.5, -6), None),
    ("donut", "fore_l", (5.5, 12, -0.6), None),
]
HAT_UP = 1                                     # the hat sits a little above the head, so its tilt never cuts into it
BONES = [(n, p, (v[0], v[1] + HAT_UP, v[2]) if n.startswith("hat") else v, r) for n, p, v, r in BONES]
PIVOT = {b[0]: b[2] for b in BONES}

BOXES = [
    ("skirt", "skirt0", (-4, 9, -2), (8, 3, 4), skirt(0), 0),
    ("skirt", "skirt1", (-4.5, 6, -2.5), (9, 3, 5), skirt(1), 0),
    ("skirt", "skirt2", (-5, 3, -3), (10, 3, 6), skirt(2), 0),
    ("skirt", "skirt3", (-5.5, 0, -3.5), (11, 3, 7), skirt(3), 0),
    ("body", "torso", (-4, 17, -2), (8, 7, 4), torso, 0),
    ("body", "waist", (-3.5, 12, -1.75), (7, 5, 3.5), waist, 0),
    ("body", "mantle", (-4.5, 21, -2.75), (9, 3, 5.5), mantle, 0),
    ("body", "collar", (-4.25, 23.6, -2.6), (8.5, 1.2, 5.2), fur, 0),
    ("chest", "chest", (-3.5, 17.6, -3), (7, 3, 1), chest, 0),
    ("cape", "cape", (-4, 5, 2.5), (8, 18, 1), cape, 0),
    ("head", "head", (-4, 24, -4), (8, 8, 8), head, 0),
    ("head", "fringe", (-4.5, 29.5, -4.7), (9, 3, 0.5), fringe, 0),
    ("head", "lock_r", (-5, 23.5, -3.6), (1, 8.5, 4), lock, 0),
    ("head", "lock_l", (4, 23.5, -3.6), (1, 8.5, 4), lock, 0),
    ("head", "nape", (-4.5, 22.5, 3.5), (9, 9.5, 1), nape, 0),
    ("hair", "braid", (-1.5, 12.5, 4.3), (3, 12, 1.5), braid, 0),
    ("hat", "brim", (-8, 31, -8), (16, 1, 16), brim, 0),
    ("hat", "cone0", (-4, 32, -4), (8, 4, 8), cone(0), 0),
    ("hat_mid", "cone1", (-3, 36, -3), (6, 4, 6), cone(1), 0),
    ("hat_tip", "cone2", (-2, 40, -2), (4, 3, 4), cone(2), 0),
    ("hat_tip", "cone3", (-1, 43, -1), (2, 3, 2), cone(3), 0),
    ("arm_r", "arm_r", (-7, 17.5, -2), (3, 6.5, 4), sleeve, 0),
    ("arm_r", "shoulder_r", (-7.6, 20.8, -2.6), (3.6, 3.6, 5.2), shoulder, 0),
    ("fore_r", "fore_r", (-7, 12, -2), (3, 6.5, 4), arm, 0),
    ("fore_r", "cuff_r", (-7.5, 13.5, -2.5), (4, 4, 5), cuff, 0),
    ("arm_l", "arm_l", (4, 17.5, -2), (3, 6.5, 4), sleeve, 0),
    ("arm_l", "shoulder_l", (4, 20.8, -2.6), (3.6, 3.6, 5.2), shoulder, 0),
    ("fore_l", "fore_l", (4, 12, -2), (3, 6.5, 4), arm, 0),
    ("fore_l", "cuff_l", (3.5, 13.5, -2.5), (4, 4, 5), cuff, 0),
    ("staff", "shaft", (-6, -1, -0.5), (1, 35, 1), shaft, 0),
    ("staff", "fork", (-7.5, 34, -0.5), (4, 1, 1), gold, 0),
    ("staff", "prong_r", (-7.5, 35, -0.5), (1, 3, 1), gold, 0),
    ("staff", "prong_l", (-4.5, 35, -0.5), (1, 3, 1), gold, 0),
    ("crystal", "crystal", (-6.5, 35.6, -1), (2, 4, 2), crystal, 1),
]
# what lies over the face: shown one at a time, a bone each in the game
for _name in EYES:
    BOXES.append(("head", _name, (-3.5, 27, -4.05), (7, 2, 0.05), strip(EYES, _name), 0))
for _name in MOUTHS:
    BOXES.append(("head", _name, (-1.5, 24.5, -4.05), (3, 2, 0.05), strip(MOUTHS, _name), 0))

# what she conjures: shown only while an animation says so
BOXES += [
    ("portal", "portal", (6, 18, -6.2), (9, 9, 0.4), swirl(3, 1.6, False, True), 1),
    ("portal_in", "portal_in", (7.5, 19.5, -6.45), (6, 6, 0.9), swirl(4, -2.2, True, False), 1),
    ("donut", "donut_full", (3.5, 8.3, -1.35), (4, 4, 1.5), donut(8), 0),
    ("donut", "donut_bite1", (3.5, 9.3, -1.35), (4, 3, 1.5), donut(6), 0),
    ("donut", "donut_bite2", (3.5, 10.3, -1.35), (4, 2, 1.5), donut(4), 0),
]
# which boxes are one of several that take turns (eyes, mouths) or lie hidden until called: box -> its group
GROUP = {n: "eyes" for n in EYES}
GROUP.update({n: "mouth" for n in MOUTHS})
GROUP.update({"portal": "portal", "portal_in": "portal_in", "donut_full": "donut", "donut_bite1": "donut", "donut_bite2": "donut"})

BOXES = [(b, n, (c[0], c[1] + HAT_UP, c[2]) if b.startswith("hat") else c, sz, pt, g) for b, n, c, sz, pt, g in BOXES]
ATLAS = 256
# what never stops: per bone and axis (offset, swing, speed, phase), angle = offset + swing * sin(t * speed + phase).
# Cloth, hair and the hat sway, she breathes. The game adds the same on top of whatever animation plays.
SWAY = {
    "cape": {"x": (-5, 3, 1.9, 0)},
    "hair": {"x": (-4, 3, 1.9, 0.8), "z": (0, 2, 1.3, 0)},
    "skirt": {"z": (0, 1.2, 1.9, 0.4)},
    "hat_mid": {"x": (0, 2.5, 2.3, 1.0), "z": (0, 2, 1.7, 0)},
    "hat_tip": {"x": (0, 6, 2.3, 0), "z": (0, 7, 1.7, 0.6)},
    "body": {"x": (0, 1.5, 1.9, 0), "z": (0, 0.9, 0.95, 0)},
    "chest": {"x": (0, 0.8, 1.9, 0.5)},
}
UPRIGHT = {"staff": (3, 0, 0)}                 # bones that keep their place in the world whatever their parents do, and how they lean there


def texels(size):
    return tuple(max(1, math.ceil(v * T - 1e-6)) for v in size)


def layout():
    """Gives every box its corner on the atlas: boxes side by side on shelves, tallest first."""
    order = sorted(range(len(BOXES)), key=lambda i: -(texels(BOXES[i][3])[1] + texels(BOXES[i][3])[2]))
    x = y = shelf = 0
    uv = {}
    for i in order:
        w, h, d = texels(BOXES[i][3])
        bw, bh = 2 * (w + d), d + h
        if x + bw > ATLAS:
            x, y, shelf = 0, y + shelf + 1, 0
        uv[i] = (x, y)
        x += bw + 1
        shelf = max(shelf, bh)
    assert y + shelf <= ATLAS, "the atlas is full"
    return uv


def rects(u, v, w, h, d):
    return {'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d), 'right': (u, v + d, d, h), 'front': (u + d, v + d, w, h),
            'left': (u + d + w, v + d, d, h), 'back': (u + d + w + d, v + d, w, h)}


def paint_atlas(uv, path):
    im = Image.new("RGBA", (ATLAS, ATLAS), CLEAR)
    for i, (_, name, _, size, painter, _) in enumerate(BOXES):
        w, h, d = texels(size)
        for face, (x, y, fw, fh) in rects(*uv[i], w, h, d).items():
            px = painter(face, fw, fh)
            assert len(px) == fh and all(len(r) == fw for r in px), (name, face, fw, fh, len(px), len(px[0]))
            for yy in range(fh):
                for xx in range(fw):
                    im.putpixel((x + xx, y + yy), px[yy][xx])
    im.save(path)
    return im


def face_sheet(path, k=20):
    """The face with every pair of eyes and every mouth, enlarged: for looking at, not for the game."""
    looks = [(None, None)] + [(e, None) for e in EYES] + [(None, m) for m in MOUTHS] + [("eyes_happy", "mouth_grin"), ("eyes_wide", "mouth_o"), ("eyes_half", "mouth_pout")]
    per = 8
    sheet = Image.new("RGBA", (per * 19 * k, ((len(looks) + per - 1) // per) * 18 * k), rgb('#1f2753'))
    for n, (eyes, mouth) in enumerate(looks):
        px = parse(FACE)
        if eyes:
            for y, row in enumerate(parse(EYES[eyes])):
                px[6 + y][1:15] = row
        if mouth:
            for y, row in enumerate(parse(MOUTHS[mouth])):
                px[11 + y][5:11] = row
        over = parse(FRINGE)
        im = Image.new("RGBA", (18, 17), CLEAR)
        for y in range(16):
            for x in range(16):
                im.putpixel((x + 1, y + 1), px[y][x])
        for y in range(6):
            for x in range(18):
                if over[y][x][3]:
                    im.putpixel((x, y), over[y][x])
        big = im.resize((18 * k, 17 * k), Image.NEAREST)
        sheet.paste(big, ((n % per) * 19 * k + k // 2, (n // per) * 18 * k + k // 2), big)
    sheet.save(path)

