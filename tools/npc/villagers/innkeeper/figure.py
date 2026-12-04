"""The innkeeper as data: colours, the painted texture, bones and boxes.

A stout woman in her middle years, short and broad, who fills her doorway: a pine green
skirt to the floor under a linen apron with a red border, a dark bodice, a knitted red shawl
over her shoulders, her dark hair braided round her head and pinned up in a bun. On her
raised left hand a tray with two full tankards, in her right a wooden spoon she points with, at her
hip the keys of the house. The bones she adds to the shared ones are the apron, the ribbon
in her bun, the keys, the tray and the spoon.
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


def wool(seed, shades=PG):
    """Heavy wool, gathered into folds."""
    def paint(face, w, h):
        px = kit.cloth(face, w, h, shades, seed)
        if face in ('top', 'bottom'):
            return px
        folds = [x for x in range(2, w - 1) if (x * 5 + seed) % 7 in (0, 3)]
        for x in folds:                                # a fold: a deep line with a lit ridge beside it
            for y in range(h):
                px[y][x] = shades[2] if lit(face) else shades[3]
                if lit(face) and x + 1 < w - 1 and (x + 1) not in folds and y > 0:
                    px[y][x + 1] = shades[0]
        return px
    return paint


def skirt(tier):
    def paint(face, w, h):
        px = wool(4 + tier)(face, w, h)
        if face in ('top', 'bottom'):
            return px
        if tier > 0:                                   # the tier above throws a shadow
            for x in range(w):
                px[0][x] = PG[2] if lit(face) else PG[3]
        if tier == 3:                                  # the hem: a band of red braid with cream stitches, a dark edge under it
            for x in range(w):
                px[h - 5][x] = CR[2] if lit(face) else CR[3]
                px[h - 4][x] = (LN[1] if x % 4 in (1, 2) else CR[1]) if lit(face) else (LN[2] if x % 4 in (1, 2) else CR[2])
                px[h - 3][x] = (CR[1] if x % 4 in (1, 2) else LN[1]) if lit(face) else (CR[2] if x % 4 in (1, 2) else LN[2])
                px[h - 2][x] = CR[2] if lit(face) else CR[3]
                px[h - 1][x] = PG[3]
        return px
    return paint


def waist(face, w, h):
    """The skirt gathered at her waist, and the apron's band round it."""
    px = wool(3)(face, w, h)
    if face in ('top', 'bottom'):
        return px
    for x in range(w):
        px[0][x] = LN[1] if lit(face) else LN[2]
        px[1][x] = LN[2] if lit(face) else LN[3]
    if face == 'back':                                 # the apron's strings, tied in a bow
        cx = w // 2
        for dx, dy, c in ((-3, -1, LN[1]), (-2, -1, LN[1]), (-2, 0, LN[0]), (-1, 0, LN[2]), (0, 0, LN[2]), (1, 0, LN[0]), (2, -1, LN[1]), (1, -1, LN[1]),
                          (-3, 2, LN[2]), (-2, 1, LN[1]), (1, 1, LN[1]), (2, 2, LN[2]), (-2, 3, LN[2]), (2, 3, LN[2]), (-1, 2, LN[1]), (1, 2, LN[1])):
            if 0 <= dy + 1 < h:
                px[dy + 1][cx + dx] = c
    return px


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
    """The sleeve, a knitted wrist warmer and a broad hand."""
    px = kit.cloth(face, w, h, LN, 14)
    if face == 'bottom':
        return grid(w, h, S[2])
    if face == 'top':
        return px
    warmer = h - 9
    for y in range(warmer, h - 5):
        for x in range(w):
            c = PG[0] if x % 2 == 0 else PG[1]
            px[y][x] = c if lit(face) else PG[1] if x % 2 == 0 else PG[2]
    for x in range(w):
        px[warmer][x] = PG[2] if lit(face) else PG[3]
    for y in range(h - 5, h):                          # the hand
        for x in range(w):
            px[y][x] = S[1] if lit(face) else S[2]
        if lit(face):
            px[y][0] = S[0]
        px[y][w - 1] = S[2] if lit(face) else S[3]
    for x in range(w):
        px[h - 1][x] = S[2] if lit(face) else S[3]
        if face == 'front' and x % 2 == 1:
            px[h - 2][x] = S[2]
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
    if face in ('left', 'right'):                      # combed back over the ear: the temple, the cheek and the ear show
        sk, deep = (S[1], S[2]) if face == 'right' else (S[2], S[3])
        for y in range(3, h):
            for x in range(w):
                front = x if face == 'left' else w - 1 - x     # how far back from the face
                line = 4 + max(0, y - 6) // 2                   # the hairline runs back and down
                if y > 4 and front < line + (2 if y > 12 else 0) + 3:
                    px[y][x] = sk if front < line + 2 else deep
        ear = 7 if face == 'left' else w - 9
        for y in range(6, 11):
            for dx in range(2):
                px[y][ear + dx] = S[3] if y in (6, 10) or (dx == 0) != (face == 'left') else S[2] if lit(face) else deep
        px[8][ear + (1 if face == 'left' else 0)] = S[3]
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
    """A braid laid round her head: the strands cross in chevrons along it, a grey one among them."""
    if face == 'bottom':
        return grid(w, h, CLEAR)
    if face == 'top':                                  # a ring: the crown inside it is the head's own
        px = grid(w, h, CLEAR)
        for y in range(h):
            for x in range(w):
                if min(x, y, w - 1 - x, h - 1 - y) < 3:
                    px[y][x] = (HB[0], HB[1], HB[1], HB[2])[(x + y) % 4]
        return px
    px = grid(w, h, HR[1])
    shift = 0 if lit(face) else 1
    for y in range(h):
        for x in range(w):
            k = (x + int(abs(y - (h - 1) / 2) + 0.5)) % 4
            px[y][x] = (HB[0], HB[1], HB[2], HB[3], HB[3])[k + shift]
            if k == 0 and x % 12 == 4:
                px[y][x] = GR
    return px


def bun(face, w, h):
    """Coiled round itself, its corners rounded off."""
    if face == 'bottom':
        return grid(w, h, HR[3])
    px = grid(w, h, HR[1])
    cx, cy = (w - 1) / 2, (h - 1) / 2
    shift = 0 if lit(face) else 1
    for y in range(h):
        for x in range(w):
            if face == 'top':                          # the coil, seen from above
                d = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
                k = int(d + (math.atan2(y - cy, x - cx) + math.pi) / (2 * math.pi) * 3) % 3
            else:                                      # the coil's turns, seen from the side
                k = (x // 2 + y) % 3 if y < h - 2 else 2
            px[y][x] = (HB[0], HB[1], HB[2], HB[3])[k + shift]
    for x, y in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
        px[y][x] = CLEAR
    if face != 'top':
        px[0][1] = px[0][w - 2] = CLEAR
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
    px = metal(WD)(face, w, h)
    if face not in ('top', 'bottom'):
        for x in range(w):
            px[h - 1][x] = WD[3]
            px[h - 4][x] = WD[3]                       # a groove worn by her grip
    return px


SPOON = [
    "..abba..",
    ".abbbbc.",
    "abbccbbc",
    "abcddcbc",
    "abcddcbc",
    "abbccbbc",
    ".abbbbc.",
    "..bbbc..",
    "...bc...",
]


def spoon(face, w, h):
    """The bowl of a big wooden spoon: flat and oval, hollowed on its front, stained with what it stirred."""
    if face in ('front', 'back'):
        key = {'a': WD[0], 'b': WD[1], 'c': WD[2], 'd': rgb('#7a3c22') if face == 'front' else WD[2], '.': CLEAR}
        if face == 'back':
            key['c'] = WD[1]
        return parse(SPOON, key)
    px = grid(w, h, WD[1] if lit(face) else WD[2])
    if face in ('left', 'right'):
        for y in (0, 1, h - 1):
            px[y] = [CLEAR] * w
    else:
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
        ("apron", "skirt", (0, 4.5, -3.2), (-8, 0, 0)),             # hangs from her waist band and stands off the skirt's bell
        ("ribbon", "head", (0, 9.5, 5), (14, 0, 0)),
        ("keys", "body", (-4.75, 4, -1), (0, 0, -6)),
        ("tray", "fore_l", (0, -6.3, 0), None),
        ("spoon", "fore_r", (0, -5, 0), None),
    ],
    parts=[     # box(bone, name, low corner from the bone's joint, size, painter)
        box("root", "shoe_r", (-3.75, 0, -5.25), (2.75, 1.25, 3.5), shoe),
        box("root", "shoe_l", (1, 0, -5.25), (2.75, 1.25, 3.5), shoe),
        box("skirt", "skirt0", (-5.25, -3, -3.5), (10.5, 3, 6.5), skirt(0)),
        box("skirt", "skirt1", (-5.75, -6, -4), (11.5, 3, 7.5), skirt(1)),
        box("skirt", "skirt2", (-6.25, -8.5, -4.5), (12.5, 2.5, 8.5), skirt(2)),
        box("skirt", "skirt3", (-6.75, -11, -5), (13.5, 2.5, 9.5), skirt(3)),
        box("apron", "apron", (-4, -14, -0.3), (8, 14, 0.3), apron),
        BODY.torso(bodice),
        BODY.waist(waist),
        BODY.chest(chest),
        BODY.over("torso", "shawl", shawl, out=(0.6, 0.8), rows=(-0.4, 3.5)),
        box("cape", "shawl_back", (-5, -7, 0.2), (10, 7, 0.4), shawl_back),
        HEAD,
        box("head", "nose", (-0.75, 2.5, -4.9), (1.5, 1.5, 0.9), nose),
        box("head", "braid", (-4.3, 7, -3.8), (8.6, 2, 8.1), crown_braid),
        box("head", "bun", (-2.25, 7.5, 0.75), (4.5, 3.5, 4.25), bun),
        box("head", "bun_tie", (-2.4, 9, 0.6), (4.8, 0.75, 4.55), ribbon),
        box("head", "pin", (-3, 10, 2.75), (6, 0.5, 0.5), pin),
        box("head", "earring_r", (-4.4, 1.5, -0.5), (0.4, 1, 0.5), earring),
        box("head", "earring_l", (4, 1.5, -0.5), (0.4, 1, 0.5), earring),
        box("ribbon", "ribbon_a", (-1.5, -4, 0), (1, 4, 0.4), ribbon),
        box("ribbon", "ribbon_b", (0.5, -3.25, 0), (1, 3.25, 0.4), ribbon),
        BODY.arms(sleeve, forearm),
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
        box("spoon", "spoon_handle", (-0.4, -1.5, -0.35), (0.8, 10, 0.7), spoon_handle),
        box("spoon", "spoon", (-2, 8.25, -0.4), (4, 4.5, 0.8), spoon),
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
