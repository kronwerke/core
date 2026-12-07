"""The innkeeper as data: colours, the painted texture, bones and boxes.

A stout woman in her middle years, short and broad, who fills her doorway: a pine green
skirt to the floor under a linen apron with a red border, a dark bodice, a knitted red shawl
over her shoulders, her dark hair braided round her head and pinned up in a bun. On her
raised left hand a tray with two full tankards, in her right a wooden spoon she points with, at her
hip the keys of the house. The bones she adds to the shared ones are the four lengths of her
skirt, the apron, the braid round her head, the ribbon in her bun, the keys, the tray, the
spoon and its bowl.
"""
import math

import kit
from body import Body
from kit import CLEAR, Figure, box, face, grain, grid, knit, lit, metal, parse, ramp, rgb, rnd, strands

# ------------------------------------------------------------------------------------------
# colours

PG = ramp('#5c9a68', '#3f7a50', '#2c5c3c', '#1c3e28')       # the skirt's pine green
CR = ramp('#ea6a5c', '#c8443e', '#9a2e32', '#6a1e24')       # cranberry: shawl, wrist warmers, the apron's border
LN = ramp('#fffaf0', '#efe5d2', '#d4c6aa', '#aa9a7e')       # linen: blouse and apron
BV = ramp('#5e4440', '#46302c', '#33221f', '#221614')       # the bodice, dark
GD = ramp('#fff0b0', '#ecc05a', '#bf8a30', '#7e561c')       # brass and gold
HR = ramp('#6a4536', '#4c2e24', '#341e18', '#22120e')       # hair, a dark chestnut
GR = rgb('#bdb4ae')                                         # the one grey streak in it
HB = ramp('#94624a', '#6e4434', '#4c2e24', '#2c1812')       # the braid, where the light catches it
S = ramp('#ffdcc2', '#f2bf9c', '#dba07c', '#b97e5e')        # skin, warm from the hearth
WD = ramp('#d0a26a', '#ab7c4c', '#845a34', '#5a3a20')       # wood: tray, tankards, spoon
FM = ramp('#ffffff', '#f6eedc', '#ddcca8', '#b8a47e')       # the foam, the beer's head
AL = ramp('#f8c45a', '#d89430', '#a86a1c')                  # the beer
IR = ramp('#8a8e96', '#62666e', '#44474e', '#2a2c31')       # iron: the key ring
KEY = {
    'a': S[0], 'b': S[1], 'c': S[2], 'd': S[3],
    'g': HR[0], 'H': HR[1], 'h': HR[2], 'j': HR[3], 'e': GR,
    'n': rgb('#3a2218'), 'K': rgb('#2a1610'),
    'W': rgb('#ffffff'), 'w': rgb('#e2d8d0'), 'D': rgb('#2e180e'), 'I': rgb('#7a4422'), 'i': rgb('#c88a4c'),
    'r': rgb('#f4a294'), 'm': rgb('#8a5240'),
    'L': rgb('#b8524e'), 'l': rgb('#e08a80'), 'M': rgb('#5a1a1e'), 'T': rgb('#fffaf2'), '.': CLEAR,
}

# ------------------------------------------------------------------------------------------
# painting


def mix(a, b):
    """The colour half way between two."""
    return tuple((p + q) // 2 for p, q in zip(a, b))


OPPOSITE = {'front': 'back', 'back': 'front', 'right': 'left', 'left': 'right'}
FOLD = 4.25                                    # texture pixels from one fold of the skirt to the next
SEED = {'front': 1, 'back': 2, 'right': 3, 'left': 4}         # each side of the skirt has its own folds, from the band to the hem


def fold(u):
    """The shade of a fold at a place across it (0 to 1): deep, turning, the lit ridge, turning."""
    return 3 if u < 0.16 else 2 if u < 0.36 else 1 if u < 0.6 else 0 if u < 0.8 else 1


def across(x, w, spread, seed):
    """Where a pixel lies across the folds, measured from the middle of the face so that faces of
    different widths over each other (the waist, the lengths below it) carry the same folds."""
    return (((x - (w - 1) / 2) * spread + seed * 1.7) / FOLD) % 1


def folds(px, face, seed, top, bottom, rows=None):
    """Folds down a face of the skirt, `top` and `bottom` how close they lie at its upper and lower end."""
    h, w = len(px), len(px[0])
    for y in range(*(rows or (0, h))):
        spread = top + (bottom - top) * y / max(1, h - 1)
        for x in range(w):
            px[y][x] = PG[min(3, fold(across(x, w, spread, seed)) + (0 if lit(face) else 1))]
    return px


def hem(px, x, bottom, lit_):
    """The red braid with cream stitches along the hem, its lowest row at `bottom`."""
    for i, (a, b) in enumerate(((CR[3], CR[3]), (CR[1], LN[1]), (LN[1], CR[1]), (CR[2], CR[2]))):
        y = bottom - 3 + i
        if 0 <= y < len(px):
            c = a if x % 4 in (1, 2) else b
            px[y][x] = c if lit_ else kit.tone(c, 0.8)


def drape(outer):
    """A length of the skirt from under the waist band to the floor, heavy wool that falls in folds.

    `outer` is the face that is outside. The folds run its whole length and spread as they fall, a deep
    line in each and a lit ridge beside it towards the light; where a ridge comes forward the hem hangs
    a row lower, so the braid along it waves. The faces at its edges lie in the deep folds between two
    lengths and are painted as the shadow inside a fold.
    """
    seed = SEED[outer]

    def paint(face, w, h):
        if face == 'top':
            return grid(w, h, PG[2])
        if face == 'bottom':
            return grid(w, h, PG[3])
        if face == OPPOSITE[outer]:                    # its inside, seen only past the hem
            return grid(w, h, PG[3])
        lit_ = lit(face)
        px = grid(w, h, PG[2])
        if face != outer:                              # the side of a length, deep inside a fold
            for y in range(h):
                for x in range(w):
                    px[y][x] = PG[3] if (x + y // 7) % 4 == 0 else PG[2]
            for x in range(w):
                hem(px, x, h - 1, False)
            return grain(px, seed + 50)
        folds(px, face, seed, 1.35, 1.0)               # gathered close under the band, open below
        for x in range(w):
            low = h - 1 if fold(across(x, w, 1.0, seed)) in (0, 1) else h - 2
            hem(px, x, low, lit_)
            for y in range(low + 1, h):
                px[y][x] = CLEAR                       # the hem is higher where the cloth folds back
        return px
    return paint


def waist(face, w, h):
    """The skirt gathered at her waist, the same folds as fall from it, and the apron's band round it."""
    if face in ('top', 'bottom'):
        return grid(w, h, PG[2] if face == 'top' else PG[3])
    px = folds(grid(w, h, PG[2]), face, SEED[face], 1.6, 1.35)
    for x in range(w):
        px[0][x] = LN[1] if lit(face) else LN[2]
        px[1][x] = LN[2] if lit(face) else LN[3]
    return px


BOW = [
    ".ab.ba.",
    "abbKbba",
    ".ab.bc.",
]
TAILS = [
    ".ab.",
    ".ab.",
    "ab.b",
    "ab.b",
    "b..c",
]


def bow(rows):
    """The apron's strings tied in a bow at the small of her back, and their ends hanging from it."""
    def paint(face, w, h):
        if face == 'back':
            return parse(rows, {'a': LN[0], 'b': LN[1], 'c': LN[2], 'K': LN[3], '.': CLEAR})
        return grid(w, h, CLEAR if face in ('front', 'top', 'bottom') else LN[2])
    return paint


def bodice(face, w, h):
    """Dark cloth, laced up the front over the blouse, a red piping at its edges."""
    px = kit.cloth(face, w, h, BV, 1)
    if face in ('top', 'bottom'):
        return px
    if face == 'front':
        cx = w // 2
        for y in range(h):
            px[y][cx - 1], px[y][cx] = LN[2], LN[1]    # the blouse shows between the edges
            px[y][cx - 2], px[y][cx + 1] = CR[1], CR[2]
            if y % 3 == 1:                             # and the lacing crosses it
                px[y][cx - 1], px[y][cx] = GD[1], GD[2]
            if y % 3 == 1:
                px[y][cx - 3], px[y][cx + 2] = GD[0], GD[1]
    for x in range(w):
        px[h - 1][x] = CR[2] if lit(face) else CR[3]
    return px


def chest(face, w, h):
    """The bodice over her bosom, the blouse's gathered neckline above it, the shawl's ends crossing it."""
    if face == 'bottom':
        return grid(w, h, BV[2])
    px = kit.cloth(face, w, h, BV, 2)
    if face == 'top':
        return grid(w, h, LN[1])
    cx = w // 2
    if face == 'front':
        for x in range(w):
            px[0][x] = LN[0] if x % 2 else LN[1]       # the neckline's ruffle
            px[1][x] = LN[1] if x % 3 else LN[2]
        for y in range(2, h):
            px[y][cx - 1], px[y][cx] = LN[2], LN[1]
            px[y][cx - 2], px[y][cx + 1] = CR[1], CR[2]
            if y % 3 == 0:
                px[y][cx - 1], px[y][cx] = GD[1], GD[2]
        for y in range(h):                             # the shawl's ends, crossing down over her bosom
            for x in range(w):
                if x < 3 - y // 3 or x > w - 4 + y // 3:
                    px[y][x] = (CR[1] if (x + y) % 2 else CR[0]) if x < cx else (CR[1] if (x + y) % 2 else CR[2])
    else:
        for x in range(w):
            px[0][x] = LN[1] if lit(face) else LN[2]
    return px


def shawl(face, w, h):
    """Knitted wool over her shoulders, cut open in front, a fringe of cream along its edge."""
    px = knit(face, w, h, CR, seed=10)
    if face in ('top', 'bottom'):
        return px
    for x in range(w):                                 # a cream band above the fringe
        px[h - 3][x] = LN[1] if lit(face) else LN[2]
        px[h - 1][x] = (LN[1] if x % 2 else CLEAR) if face != 'back' else LN[2] if x % 2 else CLEAR
    if face == 'front':                                # it opens over the bodice
        cx = w // 2
        for y in range(h):
            for x in range(cx - 4 + y // 2, cx + 4 - y // 2):
                if 0 <= x < w:
                    px[y][x] = CLEAR
    return px


def shawl_arm(face, w, h):
    px = knit(face, w, h, CR, seed=11)
    if face in ('top', 'bottom'):
        return px
    for x in range(w):
        px[h - 2][x] = CR[2] if lit(face) else CR[3]
        if x % 2 == 0:
            px[h - 1][x] = CLEAR
        else:
            px[h - 1][x] = LN[1] if lit(face) else LN[3]
    return px


def shawl_back(face, w, h):
    """The shawl's point down her back, fringed along both edges."""
    px = grid(w, h, CLEAR)
    if face not in ('back', 'front'):
        return px
    cx = (w - 1) / 2
    for y in range(h):
        half = cx * (1 - y / h) + 0.5
        for x in range(w):
            d = abs(x - cx)
            if d < half - 1.5:
                if face == 'back':                     # knitted in ribs, a cream stripe through it
                    px[y][x] = LN[2] if y % 6 == 3 else CR[0] if x % 2 == 0 else CR[1]
                    if rnd(x, y, 12, 7) == 0:
                        px[y][x] = CR[2]
                else:
                    px[y][x] = CR[2]
            elif d < half and (x + y) % 2 == 0:
                px[y][x] = LN[1] if face == 'back' else LN[3]
    return px


def sleeve(face, w, h):
    """The blouse's sleeve, linen gathered at the shoulder."""
    px = kit.cloth(face, w, h, LN, 13)
    if face in ('top', 'bottom'):
        return px
    for x in range(1, w - 1, 3):                       # gathers that run down the arm
        for y in range(h):
            if rnd(x, y, 13, 5):
                px[y][x] = LN[2] if lit(face) else LN[3]
    return px


def forearm(face, w, h):
    """The sleeve and a knitted wrist warmer; the hand below it is painted by `fist` or `palm`."""
    px = kit.cloth(face, w, h, LN, 14)
    if face in ('top', 'bottom'):
        return px
    warmer = h - 9
    for y in range(warmer, h - 5):
        for x in range(w):
            c = PG[0] if x % 2 == 0 else PG[1]
            px[y][x] = c if lit(face) else PG[1] if x % 2 == 0 else PG[2]
    for x in range(w):
        px[warmer][x] = PG[2] if lit(face) else PG[3]
    return px


# Her hands as they hang: the palm towards her, the thumb forward. Of a forearm's faces 'front' is
# then the thumb's side, 'back' the little finger's, the outer side the back of the hand, the inner
# side the palm, and 'bottom' the end of the hand.
CREASE = rgb('#c98a6a')


def fist(face, w, h):
    """Her right hand closed round the spoon's handle: the curled fingers stacked at its end, the
    knuckles along the back of the hand, the thumb laid over the first finger."""
    if face == 'bottom':                               # the curled fingers end on, the first one at the front
        px = [[S[0] if y % 2 == 0 else S[2] for x in range(w)] for y in range(h)]
        for y in range(h):
            px[y][0], px[y][w - 1] = S[1], S[3]
            if y % 2 == 1:
                px[y][w - 2] = S[3]                    # the creases between them, deepest where they turn away
        for x in range(1, w - 1):
            px[0][x] = S[2]                            # the thumb's tip over the first finger
        return px
    px = forearm(face, w, h)
    if face == 'top':
        return px
    for y in range(h - 5, h):
        for x in range(w):
            px[y][x] = S[1] if lit(face) else S[2]
    if face == 'right':                                # the back of the hand: the knuckles stand out in a row
        for x in range(w):
            px[h - 2][x] = S[0] if x % 2 == 0 else S[2]
            px[h - 1][x] = S[2] if x % 2 == 0 else S[3]
        px[h - 4][2], px[h - 4][4] = S[2], S[2]        # the tendons
    elif face == 'left':                               # the palm, the fingertips curled into it
        for x in range(w):
            px[h - 3][x] = S[3]
            px[h - 2][x] = S[2] if x % 2 == 0 else CREASE
            px[h - 1][x] = S[2]
    elif face == 'front':                              # the thumb along the side of the fist
        for y in range(h - 4, h):
            for x in range(1, 4):
                px[y][x] = S[0] if x == 1 else S[1]
            px[y][4] = S[3]
        px[h - 1][2] = rgb('#f4cdb8')                  # its nail
    else:                                              # the little finger's side
        for x in range(w):
            px[h - 1][x] = S[3]
            px[h - 2][x] = S[2] if x % 3 else S[3]
    for x in range(w):
        px[h - 5][x] = S[2] if lit(face) else S[3]     # the wrist under the warmer's edge
    return px


def palm(face, w, h):
    """Her left hand open and flat under the tray, the fingers straight and together, the thumb apart."""
    if face == 'bottom':                               # the fingertips, side by side
        px = [[S[1] if y % 2 == 0 else S[2] for x in range(w)] for y in range(h)]
        for y in range(h):
            px[y][w - 1] = S[3]
        return px
    px = forearm(face, w, h)
    if face == 'top':
        return px
    for y in range(h - 5, h):
        for x in range(w):
            px[y][x] = S[1] if lit(face) else S[2]
    if face in ('left', 'right'):                      # back of the hand and palm: four fingers, a line between each
        for y in range(h - 3, h):
            for x in range(1, w - 1, 2):
                px[y][x] = S[3] if face == 'left' else CREASE
        if face == 'left':
            for x in range(0, w, 2):
                px[h - 4][x] = S[2]                    # the knuckles
    elif face == 'front':                              # the thumb, held off the hand
        for y in range(h - 4, h - 1):
            px[y][3], px[y][4] = S[0], S[2]
        px[h - 1][3] = S[3]
    else:                                              # the little finger's side, ahead under the tray: the heel of the hand, the finger above
        for x in range(w):
            px[h - 4][x] = CREASE if 0 < x < w - 1 else S[3]
            px[h - 3][x] = S[1] if x < w - 2 else S[2]
            px[h - 2][x] = S[1] if x < w - 3 else S[2]
        px[h - 3][0] = px[h - 2][0] = S[0]
    for x in range(w):
        px[h - 5][x] = S[2] if lit(face) else S[3]
        px[h - 1][x] = S[2] if lit(face) else S[3]
    return px


def apron(face, w, h):
    """Linen with a red border and a pocket, a dish cloth's corner out of it, and the day's spills."""
    if face != 'front':
        return grid(w, h, LN[2] if face in ('left', 'right', 'top') else LN[3])
    px = grain(grid(w, h, LN[1]), 30)
    for y in range(h):
        for x in range(w):
            if x % 5 == 2 and y > 2:
                px[y][x] = LN[2]                       # the linen falls in soft folds
        px[y][0], px[y][w - 1] = LN[0], LN[2]
    for x in range(w):                                 # the border: red, a row of cream stitches, red
        px[h - 5][x] = CR[2]
        px[h - 4][x] = CR[1]
        px[h - 3][x] = LN[0] if x % 3 == 1 else CR[1]
        px[h - 2][x] = CR[1]
        px[h - 1][x] = CR[3]
    for i, x in enumerate(range(1, w - 1, 4)):         # little red hearts above it
        px[h - 8][x], px[h - 8][x + 1], px[h - 7][x], px[h - 7][x + 1] = CR[1], CR[1], CR[1], CR[2]
        if x + 2 < w:
            px[h - 8][x + 2] = LN[1]
    top, low, x0, x1 = 6, 13, w - 10, w - 3           # the pocket, on her left
    for y in range(top, low):
        for x in range(x0, x1):
            px[y][x] = LN[0] if y == top else LN[1]
        px[y][x0], px[y][x1 - 1] = LN[2], LN[2]
    for x in range(x0, x1):
        px[low][x] = LN[3]
        px[top - 1][x] = LN[3]
    for dy, xs in ((-3, (x0 + 2,)), (-2, (x0 + 1, x0 + 2, x0 + 3)), (-1, (x0 + 1, x0 + 2, x0 + 3, x0 + 4))):      # the dish cloth: blue checks
        for x in xs:
            px[top + dy][x] = rgb('#7aa6d8') if (x + dy) % 2 else LN[0]
    for x, y, c in ((5, 9, rgb('#d6b890')), (6, 9, rgb('#d6b890')), (4, 15, rgb('#c8a2a0')), (9, 3, rgb('#dcc49a'))):      # gravy, a wine drop, flour
        px[y][x] = c
    return px


def shoe(face, w, h):
    px = kit.cloth(face, w, h, BV, 16)
    if face == 'bottom':
        return grid(w, h, BV[3])
    if face == 'top':
        for x in range(w):
            px[h - 1][x] = BV[0]
        return px
    for x in range(w):
        px[h - 1][x] = BV[3]
    if face == 'front':
        px[0][w // 2 - 1], px[0][w // 2] = GD[1], GD[2]    # a buckle
    return px


# the face, as you look at her; her nose stands before it as a box of its own
FACE = [
    "hHHgHHHjjHHHgeHh",
    "HHgHHhjaajhHHeHH",
    "HhHbaaaaaaaabHhH",
    "hbbnnnaaaannnbbh",
    "hbnbbbbaabbbbnbh",
    "hbbbbbbaabbbbbbh",
    "cbKKKKbaabKKKKbc",
    "bKWDDWbaabWDDWKb",
    "bbWIiWbaabWIiWbb",
    "bbwIIwbaabwIIwbb",
    "brrccrbccbrccrrb",
    "brrrbbbbbbbbrrmb",
    "cbbcLbbbbbbLcbbc",
    "cbbbbLLLLLLbbbbc",
    "dcbbbbbllbbbbbcd",
    "ddcccbbbbbbcccdd",
]
# what can lie over the eyes (columns 1 to 14, rows 6 to 9) and over the mouth (columns 4 to 11, rows 11 to 14)
EYES = {
    "eyes_shut": ["bbbbbbaabbbbbb", "bbbbbbaabbbbbb", "KKKKKbaabKKKKK", "bbccbbaabbccbb"],
    "eyes_happy": ["bbbbbbaabbbbbb", "bbKKbbaabbKKbb", "bKbbKbaabKbbKb", "cbbbbbaabbbbbc"],
    "eyes_half": ["bbbbbbaabbbbbb", "KKKKKbaabKKKKK", "bWIiWbaabWIiWb", "bwIIwbaabwIIwb"],
    "eyes_wide": ["KKKKKbaabKKKKK", "WWDDWbaabWDDWW", "bWIiWbaabWIiWb", "bWIIWbaabWIIWb"],
    "eyes_left": ["bKKKKbaabKKKKb", "KDDWWbaabDDWWK", "bIiWWbaabIiWWb", "bIIwwbaabIIwwb"],
    "eyes_right": ["bKKKKbaabKKKKb", "KWWDDbaabWWDDK", "bWWIibaabWWIib", "bwwIIbaabwwIIb"],
}
MOUTHS = {
    "mouth_open": ["bbbbbbbb", "bLLLLLLb", "bLMMMMLb", "bbbllbbb"],
    "mouth_wide": ["bLLLLLLb", "LMTTTTML", "LMMMMMML", "bLllllLb"],          # she laughs with all of her
    "mouth_o": ["bbbbbbbb", "bbbLLbbb", "bbLMMLbb", "bbbLLbbb"],
    "mouth_grin": ["LbbbbbbL", "LTTTTTTL", "bLMMMMLb", "bbbllbbb"],
    "mouth_pout": ["bbbbbbbb", "bbbbbbbb", "bbLLLLbb", "bbbllbbb"],
    "mouth_chew": ["bbbbbbrr", "bbbbbbbr", "bbLLLLbr", "bbbbllbb"],          # shut, a cheek full, to one side
    "mouth_chew2": ["rrbbbbbb", "rbbbbbbb", "rbLLLLbb", "bbllbbbb"],         # and to the other
    "mouth_smile": ["bbbbbbbb", "LbbbbbbL", "bLTTTTLb", "bbLLLLbb"],
}


# an ear on the side of a head, front to back, the rows from its top: the tragus, the rim lit along its
# top and back, the hollow inside, the lobe, and the shadow it throws behind it
EAR = ("1002", "1303", "1313", "1212", ".12.")


def cheek(px, face, bare, ear):
    """The side of her face given form: the temple, the cheekbone catching the light, the hollow under it,
    the jaw's edge and the shadow beneath it, the skin darker where the hair meets it; and her ear, its
    rim, the hollow inside and the shadow behind it. `bare(f, y)` says which pixels are skin, f counted
    back from the face; `ear` is the column (counted back) and the row where the ear begins."""
    h, w = len(px), len(px[0])
    tones = (S[0], S[1], S[2], S[3]) if lit(face) else (S[1], S[2], mix(S[2], S[3]), S[3])

    def at(f, y):
        return (f, y) if face == 'left' else (w - 1 - f, y)
    for y in range(h):
        for f in range(w):
            if not bare(f, y):
                continue
            jaw = h - 1 - f * 0.45
            k = 1
            if y > jaw + 0.5:
                k = 3 if f > 4 and y > h - 3 else 2    # under the jaw
            elif 9 <= y <= 10 and f <= 3:
                k = 0                                  # the cheekbone
            elif y in (11, 12) and 2 <= f <= 4:
                k = 2 if (f, y) == (3, 12) else 1      # the hollow below it
            if k < 2 and any(not bare(f + df, y + dy) for df, dy in ((1, 0), (0, -1)) if 0 <= f + df < w and 0 <= y + dy < h):
                k += 1                                 # in the hair's shadow
            x, _ = at(f, y)
            px[y][x] = tones[k]
    e, t = ear
    for dy, row in enumerate(EAR):
        for df, ch in enumerate(row):
            if ch != '.':
                x, y = at(e + df, t + dy)
                px[y][x] = tones[int(ch)]
    return px


def head(face, w, h):
    if face == 'front':
        return parse(FACE, KEY)
    if face == 'bottom':
        return grid(w, h, S[3])
    px = strands(face, w, h, HR)
    if face == 'top':                                  # parted in the middle, combed back
        for y in range(h):
            px[y][w // 2 - 1] = HR[3]
            px[y][w // 2] = HR[2]
        for y in range(4, 7):
            px[y][w // 2 + 3] = GR
        return px
    if face in ('left', 'right'):                      # combed back over the ear: the temple, the cheek, the jaw and the ear show
        cheek(px, face, lambda f, y: y > 4 and f < 8 + max(0, y - 6) // 2 + (2 if y > 12 else 0), (6, 6))
    if face == 'back':                                 # combed up from the nape into the braid, the nape bare below
        for y in range(h):
            for x in range(w):
                lean = (x - (w - 1) / 2) * (h - y) / (3 * h)          # the strands draw together towards the bun
                k = int(x - lean + 0.5) % 3
                px[y][x] = HR[1] if k == 0 else HR[2] if k == 1 else HR[1] if y % 4 else HR[0]
        for x in range(w):
            px[h - 1][x] = S[2]
            px[h - 2][x] = S[2] if x % 3 else HR[2]                    # loose hairs at the nape
            px[h - 3][x] = HR[2] if x % 3 else HR[3]
    return px


def nose(face, w, h):
    """Round, and red at its tip from the kitchen's heat."""
    if face == 'front':
        return [[S[0], S[0], S[1]], [S[1], KEY['r'], S[1]], [S[2], S[2], S[2]]][:h]
    if face == 'bottom':
        return grid(w, h, S[3])
    px = grid(w, h, S[1] if lit(face) else S[2])
    for x in range(w):
        px[h - 1][x] = S[2] if lit(face) else S[3]
    return px


def crown_braid(face, w, h):
    """A braid laid round her head: each plait a lobe lit along its upper edge, a dark parting between
    two, the lobes slanting one way above and the other below so they cross in chevrons; a grey strand
    among them."""
    if face == 'bottom':
        return grid(w, h, CLEAR)
    if face == 'top':                                  # a ring: the crown inside it is the head's own
        px = grid(w, h, CLEAR)
        for y in range(h):
            for x in range(w):
                if min(x, y, w - 1 - x, h - 1 - y) < 3:
                    px[y][x] = (HB[0], HB[1], HB[1], HB[2])[(x + y) % 4]
        return px
    shades = (HB[0], HB[1], HB[2], HR[3]) if lit(face) else (HB[1], HB[1], HB[2], HR[3])
    px = grid(w, h, HB[1])
    for y in range(h):
        for x in range(w):
            k = (x + int(abs(y - (h - 1) / 2) + 0.5)) % 4
            px[y][x] = shades[k]
            if k == 1 and x % 12 == 5:
                px[y][x] = GR
    return px


def bun(face, w, h):
    """Coiled round itself, its corners rounded off; the coil faces back."""
    if face == 'bottom':
        return grid(w, h, HR[3])
    px = grid(w, h, HR[1])
    cx, cy = (w - 1) / 2, (h - 1) / 2
    shift = 0 if lit(face) else 1
    for y in range(h):
        for x in range(w):
            if face == 'back':                         # the coil, seen from behind
                d = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
                k = int(d + (math.atan2(y - cy, x - cx) + math.pi) / (2 * math.pi) * 3) % 3
            else:                                      # the coil's turns, seen from the side and from above
                k = (x // 2 + y) % 3
            px[y][x] = (HB[0], HB[1], HB[2], HB[3])[k + shift]
    for x, y in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
        px[y][x] = CLEAR
    if face == 'back':
        px[0][1] = px[0][w - 2] = px[h - 1][1] = px[h - 1][w - 2] = CLEAR
    return px


def pin(face, w, h):
    return metal(GD)(face, w, h)


def ribbon(face, w, h):
    px = grid(w, h, CR[1] if lit(face) else CR[2])
    if face in ('front', 'back', 'left', 'right'):
        for y in range(h):
            px[y][0] = CR[0] if lit(face) else CR[1]
        px[h - 1] = [CR[3] if x % 2 else CLEAR for x in range(w)]
    return px


def earring(face, w, h):
    return grid(w, h, GD[1] if lit(face) else GD[2])


# ------------------------------------------------------------------------------------------
# what she carries


def tray(face, w, h):
    """A round tray of turned wood, its rim raised; seen from above it is round."""
    if face == 'top':
        px = grid(w, h, CLEAR)
        cx, cy = (w - 1) / 2, (h - 1) / 2
        for y in range(h):
            for x in range(w):
                r = (((x - cx) / (w / 2)) ** 2 + ((y - cy) / (h / 2)) ** 2) ** 0.5
                if r <= 1.0:
                    px[y][x] = WD[0] if r > 0.82 and (x - cx) < 0 else WD[2] if r > 0.82 else WD[1] if (x + y * 2) % 7 else WD[2]
        return px
    if face == 'bottom':
        return grid(w, h, WD[3])
    px = grid(w, h, WD[1] if lit(face) else WD[2])
    for x in range(w):
        px[h - 1][x] = WD[3]
        if x < 2 or x >= w - 2:                        # round: the side's ends fall away
            px[0][x] = CLEAR
    return px


def tankard(face, w, h):
    """Staves of wood held by two iron hoops."""
    if face == 'top':
        return grid(w, h, AL[1])
    if face == 'bottom':
        return grid(w, h, WD[3])
    px = grid(w, h, WD[1] if lit(face) else WD[2])
    for y in range(h):
        for x in range(w):
            if x % 2 == 1:
                px[y][x] = WD[0] if lit(face) else WD[1]       # the staves
        px[y][w - 1] = WD[2] if lit(face) else WD[3]
    for y in (1, h - 2):
        for x in range(w):
            px[y][x] = IR[1] if lit(face) else IR[2]
    if lit(face):
        px[1][1] = IR[0]
    return px


def foam(face, w, h):
    """The head of the beer, spilling over the rim."""
    if face == 'top':
        return [[FM[0] if rnd(x, y, 3, 4) else FM[1] for x in range(w)] for y in range(h)]
    if face == 'bottom':
        return grid(w, h, FM[2])
    px = grid(w, h, FM[1] if lit(face) else FM[2])
    for x in range(w):
        px[0][x] = FM[0] if lit(face) else FM[1]
        if x % 3 == 1:
            px[h - 1][x] = CLEAR
    return px


def drip(face, w, h):
    return grid(w, h, FM[1] if lit(face) else FM[2])


def handle(face, w, h):
    return metal(WD)(face, w, h)


def loaf(face, w, h):
    """A round loaf, scored across the top."""
    crust = ramp('#e8b060', '#c88838', '#9a6224', '#6a4016')
    if face == 'bottom':
        return grid(w, h, crust[3])
    px = grid(w, h, crust[1] if lit(face) else crust[2])
    if face == 'top':
        for y in range(h):
            for x in range(w):
                if (x - y) % 3 == 0 and 0 < x < w - 1 and 0 < y < h - 1:
                    px[y][x] = rgb('#f8dca0')
        for x, y in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
            px[y][x] = CLEAR
        return px
    for x in range(w):
        px[0][x] = crust[0] if lit(face) else crust[1]
    px[0][0] = px[0][w - 1] = CLEAR
    return px


def spoon_handle(face, w, h):
    """The spoon's handle: turned wood, its grain running along it."""
    px = metal(WD)(face, w, h)
    if face in ('top', 'bottom'):
        return grid(w, h, WD[2])
    for y in range(h):
        if w > 1 and (y * 3) % 7 == 2:
            px[y][w // 2] = WD[2] if lit(face) else WD[3]          # the grain
    return px


BOWL = [                                        # the hollow: lit inside on its lower left, in shadow under the upper right rim
    "..RRR.",
    ".RmddR",
    "RLmddr",
    "rLLmdr",
    "rLLssr",
    "rLLsso",
    ".rLso.",
    "..ro..",
]
BACK = [                                        # the round back, seen from behind
    ".rrr..",
    "orRRr.",
    "orrRRr",
    "oorRrr",
    "oorrrr",
    "ooorrr",
    ".ooor.",
    "..oo..",
]


def bowl(face, w, h):
    """The bowl of a big wooden spoon, hollowed on its front and stained by what it stirred."""
    key = {'R': WD[0], 'r': WD[1], 'o': WD[2], 'd': WD[3], 'L': rgb('#e8c08c'), 'm': rgb('#9a6a3e'), 's': rgb('#7a4a2c'), '.': CLEAR}
    if face == 'front':
        return parse(BOWL, key)
    if face == 'back':
        return parse(BACK, key)
    px = grid(w, h, WD[1] if lit(face) else WD[2])
    if face in ('left', 'right'):                      # its rim curves round at both ends
        for y in (0, 1, h - 2, h - 1):
            px[y][0 if face == 'right' else w - 1] = CLEAR
        px[h - 1] = [CLEAR] * w
    else:                                              # it narrows to the handle
        px = [[c if 1 < x < w - 2 else CLEAR for x, c in enumerate(row)] for row in px]
    return px


def ring(face, w, h):
    return metal(IR)(face, w, h)


def keys(face, w, h):
    """Three keys on the ring, seen flat: iron, brass, iron, each its own length."""
    if face not in ('front', 'back'):
        return grid(w, h, CLEAR)
    rows = [
        "I.B.I.",
        "I.B.I.",
        "I.B.I.",
        "I.B.II",
        "II.B..",
        "I..BB.",
        "...B..",
        "...BB.",
    ]
    k = {'I': IR[1] if face == 'front' else IR[2], 'B': GD[1] if face == 'front' else GD[2], '.': CLEAR}
    return parse(rows, k)


# ------------------------------------------------------------------------------------------
# the figure

BODY = Body("female", "stout", height=-1)
HEAD = BODY.head(head)

FIGURE = Figure(
    "innkeeper", BODY,
    bones=[     # name, parent, joint from the parent's joint, rotation at rest
        # the skirt in four lengths, each hung from under the waist band and standing out as it falls
        ("skirt_f", "skirt", (0, 1.25, -2.8), (-10, 0, 0)),
        ("skirt_b", "skirt", (0, 1.25, 2.3), (10, 0, 0)),
        ("skirt_r", "skirt", (-4.25, 1.25, 0), (0, 0, 10)),
        ("skirt_l", "skirt", (4.25, 1.25, 0), (0, 0, -10)),
        ("apron", "skirt", (0, 4.5, -3.2), (-8, 0, 0)),             # hangs from her waist band and stands off the skirt's bell
        ("braid", "head", (0, 7, -4.25), (-14, 0, 0)),             # round her head, high over the brow and low at the back
        ("ribbon", "head", (0, 5.9, 5.9), (14, 0, 0)),             # tied under the bun, the ends down over her nape
        ("keys", "body", (-4.75, 4, -1), (0, 0, -6)),
        ("tray", "fore_l", (0, -5.9, 0), None),
        ("spoon", "fore_r", (0, -5, 0), None),
        ("bowl", "spoon", (0, 8, 0), (-12, 0, 0)),                  # a spoon's bowl dips away from its handle
    ],
    parts=[     # box(bone, name, low corner from the bone's joint, size, painter)
        box("root", "shoe_r", (-3.75, 0, -5.25), (2.75, 1.25, 3.5), shoe),
        box("root", "shoe_l", (1, 0, -5.25), (2.75, 1.25, 3.5), shoe),
        # thick enough that where two lengths part at a corner, their edges close it as a deep fold
        box("skirt_f", "skirt_f", (-4.25, -12.5, 0), (8.5, 12.5, 2.5), drape('front')),
        box("skirt_b", "skirt_b", (-4.25, -12.5, -2.5), (8.5, 12.5, 2.5), drape('back')),
        box("skirt_r", "skirt_r", (0, -12.5, -2.7), (2.5, 12.5, 5), drape('right')),
        box("skirt_l", "skirt_l", (-2.5, -12.5, -2.7), (2.5, 12.5, 5), drape('left')),
        box("apron", "apron", (-4, -14, -0.3), (8, 14, 0.3), apron),
        BODY.torso(bodice),
        BODY.waist(waist),
        box("body", "bow", (-1.75, 3.6, 2.55), (3.5, 1.5, 0.3), bow(BOW)),
        box("body", "bow_ends", (-1, 1.3, 2.6), (2, 2.5, 0.1), bow(TAILS)),
        BODY.chest(chest),
        BODY.over("torso", "shawl", shawl, out=(0.6, 0.8), rows=(-0.4, 3.5)),
        box("cape", "shawl_back", (-5, -7, 0.2), (10, 7, 0.4), shawl_back),
        HEAD,
        box("head", "nose", (-0.75, 2.5, -4.9), (1.5, 1.5, 0.9), nose),
        box("braid", "braid", (-4.25, -1, 0), (8.5, 2, 9), crown_braid),
        box("head", "bun", (-2.25, 5.5, 2.25), (4.5, 3.5, 3.5), bun),
        box("head", "bun_tie", (-2.4, 5.4, 2.1), (4.8, 0.75, 3.8), ribbon),
        box("head", "pin", (-3, 7.75, 3.75), (6, 0.5, 0.5), pin),
        box("head", "earring_r", (-4.4, 1.5, -0.5), (0.4, 1, 0.5), earring),
        box("head", "earring_l", (4, 1.5, -0.5), (0.4, 1, 0.5), earring),
        box("ribbon", "ribbon_a", (-1.5, -4, 0), (1, 4, 0.4), ribbon),
        box("ribbon", "ribbon_b", (0.5, -3.25, 0), (1, 3.25, 0.4), ribbon),
        BODY.arms(sleeve, (fist, palm)),
        BODY.over("arm", "puff", sleeve, out=((0.5, 0.2), 0.5), rows=(-0.3, 3)),
        BODY.over("arm", "shawl_arm", shawl_arm, out=((0.8, 0.2), 0.75), rows=(-0.5, 2.5)),
        # the keys of the house
        box("keys", "key_ring", (-1, -1.5, -0.25), (2, 1.5, 0.5), ring),
        box("keys", "keys", (-1.5, -5.5, -0.15), (3, 4, 0.3), keys),
        # the tray, and what is on it
        box("tray", "tray", (-4.5, 0, -3.5), (9, 0.75, 7), tray),
        box("tray", "tankard_a", (-3.5, 0.75, -2.5), (2.5, 3.5, 2.5), tankard),
        box("tray", "foam_a", (-3.65, 4.25, -2.65), (2.8, 0.75, 2.8), foam),
        box("tray", "drip_a", (-3.65, 3.25, -2.7), (0.5, 1, 0.3), drip),
        box("tray", "handle_a", (-4.5, 1.5, -1.75), (1, 2.25, 1), handle),
        box("tray", "tankard_b", (0, 0.75, -0.75), (2.5, 3.5, 2.5), tankard),
        box("tray", "foam_b", (-0.15, 4.25, -0.9), (2.8, 0.75, 2.8), foam),
        box("tray", "handle_b", (2.5, 1.5, 0), (1, 2.25, 1), handle),
        box("tray", "loaf", (-2.5, 0.75, 1.25), (3, 1.5, 2.25), loaf),
        # the spoon
        box("spoon", "spoon_handle", (-0.45, -2, -0.4), (0.9, 7.5, 0.8), spoon_handle),
        box("spoon", "spoon_neck", (-0.35, 5.5, -0.3), (0.7, 2.75, 0.6), spoon_handle),
        box("bowl", "spoon_bowl", (-1.5, 0, -0.4), (3, 4, 0.75), bowl),
        face(HEAD, FACE, KEY, EYES, MOUTHS, eyes_at=(1, 6), mouth_at=(4, 11)),
    ],
    sway={
        "skirt": {"z": (0, 1, 1.9, 0.4)},
        "apron": {"x": (0, 1.2, 1.9, 0.9)},
        "cape": {"x": (-2, 1.5, 1.9, 0.2)},
        "ribbon": {"x": (0, 5, 2.1, 0), "z": (0, 4, 1.5, 0.7)},
        "keys": {"z": (0, 5, 1.9, 0.3), "x": (0, 3, 1.4, 0)},
    },
    upright={"tray": (0, 0, 0), "spoon": (22, 0, -22)},       # the tray stays level and the spoon points ahead, whatever her arms do
)
