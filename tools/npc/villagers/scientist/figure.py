"""The scientist as data: colours, the painted texture, bones and boxes.

Tall, thin and bent, in a field coat of plum tweed flecked with mustard and teal, patch pockets
stuffed with a notebook and a rule, leather on the elbows, a scarf far too long, knitted gloves
with the fingers cut off for work in the cold, and a pencil behind his ear. White hair grows in
a wild wreath round a bald crown, two hairs stand up on top, and one eye looks out from behind a
lens the size of a saucer. A rod on his pack carries a jar with something alight in it over his
head; a net waits beside it; test tubes ride on a strap across his chest.

The bones he adds to the shared ones: the tufts of his hair, the lens on its hinge, his hands at
the wrists, the scarf's end in two lengths, the rod in two lengths with the jar that hangs from
it, the net, and what lies about him to be taken up: the tubes on the strap, the notebook in
its pocket, the pencil behind his ear. What he holds, what flies off and what happens to him in
his movements lies hidden until a movement calls for it (the boxes with a group).
"""
import kit
from body import Body
from kit import CLEAR, Figure, box, face, grid, lit, metal, pair, parse, ramp, rgb, rnd, seam, strands, tone

# ------------------------------------------------------------------------------------------
# colours

PL = ramp('#a0627a', '#7f4a5f', '#5f3646', '#41242f')       # the coat's plum, a heathered wool
MU = ramp('#f9d86e', '#dfae3a', '#ae7e24', '#775316')       # mustard: its lining, cuffs and flecks, the scarf
TE = ramp('#86e2d2', '#45b8aa', '#288881', '#175c59')       # teal: gloves, a patch, a band in the scarf
CM = ramp('#fcf4e2', '#e9dcc0', '#c9b898', '#9d8c72')       # cream
GL = ramp('#f6ffc0', '#c4f45a', '#78c62e', '#3f821c')       # what glows
HW = ramp('#ffffff', '#eef1f6', '#d3dae6', '#a9b3c4')       # hair, white
S = ramp('#ffe7d4', '#f4cfb5', '#deb295', '#c09075')        # skin, pale
GT = ramp('#8e909b', '#6e707c', '#535560', '#3a3c45')       # trousers
LB = ramp('#94694a', '#704c34', '#503524', '#332116')       # leather: pack, boots, straps
SU = ramp('#c49a6c', '#a27b52', '#7e5b3a', '#5a3f27')       # suede: elbow patches
WD = ramp('#b99266', '#93704a', '#6c4f34', '#463221')       # wood
B = ramp('#fff0b0', '#ecc05a', '#bf8a30', '#7e561c')        # brass
GLASS = ramp('#effff4', '#c8ecd8', '#93c4ae')
SOOT = ramp('#5a5660', '#3c3940', '#29272c', '#1a191c')
SMOKE = ramp('#f4f2f6', '#d9d6de', '#b8b4bf', '#8f8b97')
KEY = {
    'a': S[0], 'b': S[1], 'c': S[2], 'd': S[3],
    'V': HW[0], 'v': HW[1], 'u': HW[2], 'x': HW[3], 'E': rgb('#a9b2c4'),
    'K': rgb('#3a2630'), 'W': rgb('#ffffff'), 'w': rgb('#d6dae2'),
    'G': rgb('#5fbe3c'), 'D': rgb('#2f7226'), 'P': rgb('#17331b'), 'i': rgb('#eeffc4'),
    'r': rgb('#f2b8a8'), 'L': rgb('#b56c68'), 'M': rgb('#4a1c26'), 'l': rgb('#dc9490'), 'T': rgb('#fff8ee'), '.': CLEAR,
}

# ------------------------------------------------------------------------------------------
# painting


def mix(a, b, k):
    return tuple(int(a[i] + (b[i] - a[i]) * k) for i in range(3)) + (a[3],)


def patch(px, x0, y0, w, h, shades, lit_=True):
    """A patch sewn on with big stitches."""
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            edge = y in (y0, y0 + h - 1) or x in (x0, x0 + w - 1)
            px[y][x] = shades[1 if lit_ else 2] if not edge or (x + y) % 2 else CM[1 if lit_ else 3]


def tweed(face, w, h, seed):
    """The coat's cloth: plum tweed, flecked with mustard and teal, a windowpane check in a paler thread."""
    px = kit.cloth(face, w, h, PL, seed)
    for y in range(h):
        for x in range(w):
            c = px[y][x]
            k = rnd(x, y, seed + 40, 100)
            if k < 5:
                px[y][x] = mix(c, MU[2], 0.4)
            elif k < 8:
                px[y][x] = mix(c, TE[2], 0.35)
            elif k < 10:
                px[y][x] = mix(c, CM[1], 0.25)
            if face not in ('top', 'bottom') and (x % 8 == 5 or y % 8 == 5):
                px[y][x] = mix(px[y][x], MU[0], 0.16)
    return px


def coat(seed):
    def paint(face, w, h):
        return tweed(face, w, h, seed)
    return paint


def torso(face, w, h):
    px = coat(1)(face, w, h)
    if face == 'front':
        cx = w // 2
        for y in range(0, 9):                          # the lapels show the lining, between them a shirt
            for x in range(cx - 4 + y // 2, cx + 4 - y // 2):
                px[y][x] = MU[1] if abs(x - cx + 0.5) > 1 else CM[1]
            px[y][cx - 4 + y // 2], px[y][cx + 3 - y // 2] = MU[0], MU[2]
        for x, c in ((cx - 2, TE[1]), (cx - 1, TE[2]), (cx, TE[2]), (cx + 1, TE[1])):       # and a bow tie, never straight
            px[4][x] = c
        px[5][cx - 2], px[3][cx + 1] = TE[1], TE[0]
        for y in range(9, h):
            px[y][cx] = PL[3]                          # where the coat closes
        for y, c in ((10, B[1]), (13, TE[1])):         # no two buttons alike
            px[y][cx - 2], px[y][cx - 3] = c, tone(c, 1.2)
        x0 = w - 5                                     # a breast pocket on his left, a thermometer and a pen in it
        for x in range(x0, x0 + 4):
            px[8][x] = PL[3]
            px[11][x] = PL[3]
        for y in range(8, 12):
            px[y][x0], px[y][x0 + 3] = PL[3], PL[3]
        px[6][x0 + 1], px[7][x0 + 1] = CM[0], rgb('#e0493c')
        px[7][x0 + 2] = TE[0]
    if face in ('front', 'back'):                      # a strap across, for what he carries
        for y in range(h):
            x = int((y + 1) * (w - 3) / h) if face == 'front' else w - 3 - int((y + 1) * (w - 3) / h)
            for dx in (0, 1):
                if 0 <= x + dx < w and (face == 'back' or y > 3 or abs(x + dx - w // 2) > 4 - y // 2):
                    px[y][x + dx] = LB[1] if lit(face) else LB[2]
    if face in ('right', 'left'):                      # a seam down the side, the shoulder's seam over it
        for y in range(h):
            if y % 2 == 0:
                px[y][w // 2] = PL[3]
    return px


def waist(face, w, h):
    px = coat(2)(face, w, h)
    if face in ('top', 'bottom'):
        return px
    if face == 'front':
        px[2][w // 2 - 3], px[2][w // 2 - 2] = CM[0], CM[1]
        for y in range(h):
            px[y][w // 2] = PL[3]
    for x in range(w):                                 # a cord for a belt, knotted
        px[h - 4][x] = (CM[1] if x % 2 else CM[2]) if lit(face) else CM[3]
    if face == 'front':
        for y in range(h - 5, h - 1):
            px[y][w // 2 + 2] = CM[0]
        px[h - 1][w // 2 + 2], px[h - 1][w // 2 + 3] = CM[1], CM[1]
    return px


def sleeve(seed, teal=False):
    """The upper sleeve: suede on the elbow where he leans on tables, and on one side a teal patch besides."""
    def paint(face, w, h):
        px = coat(seed)(face, w, h)
        if face == 'back' and h > 10:
            for y in range(h - 6, h - 1):
                for x in range(1, w - 1):
                    if (y, x) not in ((h - 6, 1), (h - 6, w - 2), (h - 2, 1), (h - 2, w - 2)):
                        px[y][x] = SU[1] if (x + y) % 4 else SU[0]
            for x in range(2, w - 2, 2):
                px[h - 6][x] = SU[3]
        if teal and face == 'left' and h > 10:
            patch(px, 2, 2, 4, 4, TE, False)
        return px
    return paint


def forearm(seed):
    """The lower sleeve: the coat down to the cuff, open below where the hand comes out."""
    def paint(face, w, h):
        if face == 'bottom':
            return grid(w, h, CLEAR)
        px = coat(seed)(face, w, h)
        if face == 'top':                              # the elbow, in the sleeve's shadow
            return grid(w, h, PL[2])
        for y in range(9, h):
            px[y] = [CLEAR] * w
        for x in range(w):                             # the lining shows inside the opening
            px[8][x] = MU[2] if lit(face) else MU[3]
        return px
    return paint


def cuff(face, w, h):
    px = kit.cloth(face, w, h, MU, 9)
    if face == 'bottom':                               # open: the hand comes out of it
        return [[MU[3] if x in (0, w - 1) or y in (0, h - 1) else CLEAR for x in range(w)] for y in range(h)]
    if face not in ('top', 'bottom'):
        seam(px, MU[3], 0, "t")
        px[h // 2][w // 2] = PL[1]                     # a button of the coat's cloth
    return px


def hand(outer):
    """A hand in a knitted glove with the fingers cut off; `outer` is the face of the hand's back."""
    def paint(face, w, h):
        if face == 'top':
            return grid(w, h, TE[3])
        if face == 'bottom':                           # the fingertips, curled in
            return [[S[2] if x % 2 == 0 else S[3] for x in range(w)] for _ in range(h)]
        bright = lit(face)
        px = []
        for y in range(h):
            row = []
            for x in range(w):
                if y < 2:                              # the glove's ribbed cuff
                    c = (TE[1] if x % 2 else TE[0]) if bright else (TE[2] if x % 2 else TE[1])
                else:
                    c = (TE[1] if (x + y) % 2 else TE[0]) if bright else (TE[2] if (x + y) % 2 else TE[1])
                row.append(c)
            px.append(row)
        for x in range(w):                             # where the knit ends, the fingers come out
            px[h - 3][x] = TE[2] if bright else TE[3]
            for y in (h - 2, h - 1):
                px[y][x] = S[1] if bright else S[2]
        if face == outer or face == 'front':
            for x in range(1, w, 2):                   # between the fingers
                px[h - 2][x] = S[3]
                px[h - 1][x] = S[3]
        if face == outer:
            for x in range(0, w, 2):                   # the knuckles
                px[h - 3][x] = TE[1] if bright else TE[2]
        return px
    return paint


def thumb(face, w, h):
    px = grid(w, h, S[1] if lit(face) else S[2])
    if face in ('top',):
        return grid(w, h, TE[2])
    for x in range(w):
        px[0][x] = TE[1] if lit(face) else TE[2]
    return px


def finger(face, w, h):
    if face == 'bottom':
        return grid(w, h, S[0])
    if face == 'top':
        return grid(w, h, S[2])
    px = grid(w, h, S[1] if lit(face) else S[2])
    px[h - 1][0] = S[0] if lit(face) else S[1]
    return px


def panel(seed, inner, vent=False):
    """A length of the coat's skirt: tweed outside, the lining on the face named `inner`, a stitched hem."""
    def paint(face, w, h):
        if face == inner:
            px = kit.cloth('front', w, h, [MU[1], MU[2], MU[3], MU[3]], seed)
        else:
            px = coat(seed)(face, w, h)
        if face in ('top', 'bottom'):
            return px
        for x in range(w):                             # the hem, turned and stitched
            px[h - 1][x] = PL[3] if face != inner else MU[3]
            if x % 2 == 0 and face != inner:
                px[h - 3][x] = mix(PL[2], MU[1], 0.5)
        if face == 'back' and vent:                    # the vent at the back
            for y in range(h - 9, h - 1):
                px[y][w // 2] = PL[3]
        return px
    return paint


def pocket(face, w, h):
    """A patch pocket, full: a flap with a button, and the dark of its mouth on top where things stick out."""
    px = coat(25)(face, w, h)
    if face == 'top':
        return grid(w, h, PL[3])
    if face == 'bottom':
        return px
    for y in range(h):
        px[y][0], px[y][w - 1] = PL[3] if not lit(face) or y % 2 else PL[2], PL[3]
    if face == 'front':
        for x in range(w):
            px[0][x] = PL[0]
            px[1][x] = PL[1] if 0 < x < w - 1 else PL[3]
            px[2][x] = PL[3]
            px[h - 1][x] = PL[3]
        px[1][w // 2] = B[1]
    return px


def trousers(seed, knee=None):
    def paint(face, w, h):
        px = kit.cloth(face, w, h, GT, seed)
        if face in ('top', 'bottom'):
            return px
        for y in range(h):                             # pinstripes
            for x in range(1, w - 1, 3):
                px[y][x] = tone(px[y][x], 0.8)
        if knee and face == 'front':
            patch(px, 1, h - 7, w - 2, 4, knee)
        return px
    return paint


def boot(tall):
    """A boot painted on the shin: to below the knee on one leg, to the ankle with a striped sock over it on the other."""
    def paint(face, w, h):
        px = trousers(12 if tall else 13)(face, w, h)
        if face == 'bottom':
            return grid(w, h, LB[3])
        if face == 'top':
            return px
        top = 4 if tall else h - 5
        for y in range(top, h):
            for x in range(w):
                px[y][x] = LB[1] if lit(face) else LB[2]
            px[y][0] = LB[0] if lit(face) else LB[1]
            px[y][w - 1] = LB[2] if lit(face) else LB[3]
        for x in range(w):
            px[top][x] = LB[0] if lit(face) else LB[1]
            px[h - 1][x] = LB[3]
        if tall and face == 'front':
            for y in range(top + 2, h - 2, 2):
                px[y][w // 2 - 1], px[y][w // 2] = CM[1], CM[1]
        if tall and face == 'right':
            px[top + 2][w // 2], px[top + 2][w // 2 + 1] = B[1], B[2]
        if not tall:
            for i, y in enumerate(range(top - 4, top)):
                for x in range(w):
                    px[y][x] = (MU[1], PL[1], MU[1], PL[1])[i] if lit(face) else (MU[2], PL[2], MU[2], PL[2])[i]
        return px
    return paint


def toe(face, w, h):
    px = kit.cloth(face, w, h, LB, 14)
    if face == 'bottom':
        return grid(w, h, LB[3])
    if face != 'top':
        for x in range(w):
            px[h - 1][x] = LB[3]
    return px


BANDS = (MU, MU, MU, CM, TE, TE, CM, MU, MU, PL, CM, PL)        # the scarf's stripes, two rows each, over and over


def scarf(seed, fringe=False):
    def paint(face, w, h):
        px = []
        for y in range(h):
            s = BANDS[((y + seed) // 2) % len(BANDS)]
            px.append([(s[0] if x % 2 == 0 else s[1]) if lit(face) else (s[1] if x % 2 == 0 else s[2]) for x in range(w)])
        if face == 'bottom':
            return grid(w, h, MU[3])
        if fringe and face not in ('top', 'bottom'):
            for x in range(w):
                if x % 2 == 1:
                    px[h - 1][x] = CLEAR
        return px
    return paint


# the face, as you look at him; the nose, the beard and the lens stand before it as boxes of their own
FACE = [
    "uvaaaaaaaaaaaavu",
    "vvaaaaaaaaaaaavv",
    "vbaaaaaaaaaaaabv",
    "vbbaaaaaabEEEEbv",
    "ubEEEEbaabbbbbbu",
    "bKKKKKbaabKKKKbb",
    "bWiGGWbaabWDDWbb",
    "bWGPGWbaabWGiWbb",
    "bWGGGwbaabwGGwbb",
    "bbcccbbaabbbbbbb",
    "bbbbbbbaacbbbrbb",
    "cbbbLbbbbbbLbbbc",
    "cbbbbLLLLLLbbbbc",
    "ccbbbbbccbbbbbcc",
    "dccbbbvvvvbbbccd",
    "ddccbbvuuvbbccdd",
]
# what can lie over the eyes (columns 1 to 14, rows 4 to 9) and over the mouth (columns 4 to 11, rows 11 to 14)
EYES = {
    "eyes_shut": ["bEEEEbaabbbbbb", "bbbbbbaabbbbbb", "bbbbbbaabbbbbb", "KKKKKbaabKKKKb", "bbbbbbaabbbbbb", "bcccbbaabbbbbb"],
    "eyes_happy": ["bEEEEbaabbbbbb", "bbbbbbaabbbbbb", "bKKKbbaabbKKbb", "KbbbKbaabKbbKb", "bbbbbbaabbbbbb", "bcccbbaabbbbbb"],
    "eyes_half": ["bEEEEbaabbbbbb", "bbbbbbaabbbbbb", "KKKKKbaabKKKKb", "WGPGWbaabWGiWb", "WGGGwbaabwGGwb", "bcccbbaabbbbbb"],
    "eyes_wide": ["KKKKKbaabKKKKb", "WWWWWbaabWWWWb", "WiGGWbaabWDDWb", "WGPGWbaabWGiWb", "WGGGWbaabWWWWb", "WWWWWbaabbbbbb"],
    "eyes_left": ["bEEEEbaabbbbbb", "KKKKKbaabKKKKb", "iGGWWbaabDDWWb", "GPGWWbaabGiWWb", "GGGwwbaabGGwwb", "bcccbbaabbbbbb"],
    "eyes_right": ["bEEEEbaabbbbbb", "KKKKKbaabKKKKb", "WWiGGbaabWWDDb", "WWGPGbaabWWGib", "wwGGGbaabwwGGb", "bcccbbaabbbbbb"],
}
MOUTHS = {
    "mouth_open": ["bbbbbbbb", "bbLLLLbb", "bbbMMbbb", "bbvvvvbb"],
    "mouth_wide": ["bbbbbbbb", "bbLLLLbb", "bbMMMMbb", "bbvllvbb"],
    "mouth_o": ["bbbbbbbb", "bbbLLbbb", "bbbMMbbb", "bbvvvvbb"],
    "mouth_grin": ["LbbbbbbL", "bLTTTTLb", "bbLLLLbb", "bbvvvvbb"],
    "mouth_pout": ["bbbbbbbb", "bbbLLbbb", "bbbccbbb", "bbvvvvbb"],
    "mouth_chew": ["bbbbbbbb", "bbLLLbrb", "bbbbbcbb", "bbvvvvbb"],        # shut, a cheek full, to one side
    "mouth_chew2": ["bbbbbbbb", "brbLLLbb", "bbcbbbbb", "bbvvvvbb"],       # and to the other
    "mouth_smile": ["LbbbbbbL", "bLLLLLLb", "bbbbbbbb", "bbvvvvbb"],
}
# his own looks, over the standard ones when a movement wants them: both eyes on the end of his nose, and his tongue out
CROSS = ["bEEEEbaabEEEEb", "KKKKKbaabKKKKb", "WWWiGbaabGiWWb", "WWGPGbaabGPGWb", "wwwGGbaabGGwwb", "bcccbbaabbbbbb"]
TONGUE = ["bbbbbbbb", "bbLLLLbb", "bbblllbb", "bbvllvbb"]
WINK = ["bEEEEbaabbbbbb", "KKKKKbaabEEEEb", "WiGGWbaabbbbbb", "WGPGWbaabKKKKb", "WGGGwbaabbbbbb", "bcccbbaabbbbbb"]
BEARD = [
    "vVVv",
    "vVVu",
    ".Vu.",
    ".vu.",
]
RIM = [
    ".AAAAB.",
    "A.gg..B",
    "Ag....B",
    "A.....C",
    "B.....C",
    "B....gC",
    ".BCCCC.",
]
# the eye as the lens shows it when it is held out before it
BIG_EYE = [
    "KKKKKK",
    "WWiGGW",
    "WGGPPG",
    "WGGPPG",
    "WWGGGw",
    "bwwwwb",
]
FOG = [
    ".VuVV.",
    "VVuVuV",
    "uVVuVV",
    "VuVVuV",
    "VVuVVu",
    ".VVuV.",
]


def head(face, w, h):
    if face == 'front':
        return parse(FACE, KEY)
    if face == 'bottom':
        return grid(w, h, S[3])
    if face == 'top':                                  # bald, a wreath of hair round the back
        px = grid(w, h, S[0])
        for y in range(h):
            for x in range(w):
                if y < 4 or x < 2 or x >= w - 2:
                    px[y][x] = HW[0] if (x * 7 + y * 3) % 5 else HW[2]
                elif (x + y) % 7 == 0:
                    px[y][x] = S[1]
        px[h - 5][w // 2 - 2] = rgb('#ffffff')         # the crown shines
        return px
    px = strands(face, w, h, HW)
    for y in range(h):                                 # bald above the wreath, which starts ragged
        for x in range(w):
            if y < 3 or y == 3 and rnd(x, 3, 8, 2) == 0:
                px[y][x] = S[1] if lit(face) else S[2]
    if face in ('left', 'right'):                      # the temple and the cheek before the hair
        near = [0, 1, 2] if face == 'left' else [w - 1, w - 2, w - 3]
        for y in range(0, h):
            for i, x in enumerate(near):
                if y > 9 or i < 2 and y > 2 or i == 2 and y < 5:
                    px[y][x] = S[1] if face == 'right' else S[2]
    return px


def nose(face, w, h):
    """Long and sharp, red at its tip from the cold."""
    if face == 'front':
        return [[S[0], S[1]], [KEY['r'], KEY['r']], [S[1], S[2]]][:h]
    if face == 'bottom':
        return grid(w, h, S[3])
    px = grid(w, h, S[1] if lit(face) else S[2])
    for x in range(w):
        px[h - 1][x] = S[2] if lit(face) else S[3]
    return px


def beard(face, w, h):
    if face == 'front':
        return parse(BEARD, KEY)
    if face == 'back':
        return grid(w, h, CLEAR)
    px = grid(w, h, HW[1] if lit(face) else HW[2])
    if face in ('left', 'right'):
        for y in range(h // 2, h):
            px[y] = [CLEAR] * w
    if face == 'bottom':
        px = grid(w, h, CLEAR)
    return px


def rim(face, w, h):
    """The great lens: a brass ring, and glass that shows only where the light catches it."""
    if face == 'front':
        return parse(RIM, {'A': B[0], 'B': B[1], 'C': B[2], 'g': GLASS[0], '.': CLEAR})
    if face == 'back':
        return grid(w, h, CLEAR)
    return ring_side(face, w, h)


def ring_side(face, w, h):
    """The edge of a ring whose corners are cut away."""
    px = grid(w, h, B[1] if lit(face) else B[2])
    if face in ('top', 'bottom'):
        return [[CLEAR if x in (0, w - 1) else c for x, c in enumerate(row)] for row in px]
    return [[CLEAR] * w if y in (0, h - 1) else row for y, row in enumerate(px)]


def band(face, w, h):
    if face in ('top', 'bottom'):
        return grid(w, h, CLEAR)
    return [[(LB[1] if y == 0 else LB[2]) if lit(face) else LB[3] for _ in range(w)] for y in range(h)]


def loupe(face, w, h):
    if face in ('front', 'back'):
        return parse([".AB.", "AgGB", "BGGC", ".BC."], {'A': B[0], 'B': B[1], 'C': B[2], 'g': rgb('#d8fff4'), 'G': rgb('#7fd6c4') if face == 'front' else TE[2], '.': CLEAR})
    return ring_side(face, w, h)


def flat(rows, key, faces=('front',)):
    """Something thin that shows a picture on the faces named and nothing elsewhere."""
    def paint(face, w, h):
        return parse(rows, key) if face in faces else grid(w, h, CLEAR)
    return paint


def hair(tips=0, seed=0):
    """A mass of hair: ragged where it ends below, and where it starts above."""
    def paint(face, w, h):
        px = strands(face, w, h, HW, tips if face not in ('top', 'bottom') else 0)
        if face == 'top':
            return [[CLEAR if rnd(x, y, seed, 3) == 0 else c for x, c in enumerate(row)] for y, row in enumerate(px)]
        if face != 'bottom':
            for x in range(w):
                if rnd(x, seed, 1, 3) == 0:
                    px[0][x] = CLEAR
                    if rnd(x, seed, 2, 2) == 0:
                        px[1][x] = CLEAR
        return px
    return paint


def lock(seed, singed=False):
    """A lock of white hair that tapers to its end: grey at the root, the strands showing, ragged at the tip.
    Singed, its end is burnt grey (after a spark)."""
    def paint(face, w, h):
        if face == 'bottom':
            return grid(w, h, HW[3])
        px = strands(face, w, h, HW)
        if face == 'top':                              # the tip: hardly anything left of the box
            return [[px[y][x] if abs(x - (w - 1) / 2) < 0.6 and abs(y - (h - 1) / 2) < 0.6 else CLEAR for x in range(w)] for y in range(h)]
        for y in range(h):
            half = (w / 2) * (0.3 + 0.7 * y / max(1, h - 1))
            for x in range(w):
                if abs(x + 0.5 - w / 2) > half + (0.5 if rnd(x, y, seed, 4) == 0 else 0):
                    px[y][x] = CLEAR
            if y >= h - 2:
                for x in range(w):
                    if px[y][x][3]:
                        px[y][x] = HW[2] if lit(face) else HW[3]
        if singed:
            for y in range(min(3, h)):
                for x in range(w):
                    if px[y][x][3]:
                        px[y][x] = SOOT[0] if y == 0 else SMOKE[2]
        return px
    return paint


def wisp(face, w, h):
    return grid(w, h, HW[0] if lit(face) else HW[2])


def pencil(face, w, h):
    """A pencil lying along its box's depth: the eraser at the front, the point at the back."""
    if face == 'front':
        return grid(w, h, rgb('#e88a8a'))
    if face == 'back':
        return grid(w, h, rgb('#3a3a40'))
    if face in ('top', 'bottom'):                      # rows run from the back to the front
        return [[rgb('#3a3a40') if y == 0 else WD[0] if y == 1 else B[2] if y == h - 2 else rgb('#e88a8a') if y == h - 1 else MU[0 if lit(face) else 1] for _ in range(w)] for y in range(h)]
    cols = range(w) if face == 'left' else range(w - 1, -1, -1)       # columns from the front to the back
    order = list(cols)
    out = grid(w, h, MU[0])
    for i, x in enumerate(order):
        c = rgb('#e88a8a') if i == 0 else B[2] if i == 1 else rgb('#3a3a40') if i == w - 1 else WD[0] if i == w - 2 else MU[0 if lit(face) else 1]
        for y in range(h):
            out[y][x] = c
    return out


def rule(face, w, h):
    """A folding rule of boxwood, black marks along it."""
    px = grid(w, h, CM[0] if lit(face) else CM[2])
    if face in ('front', 'back'):
        for y in range(0, h, 2):
            px[y][0] = rgb('#2e2a2a')
    return px


def stub(face, w, h):
    px = grid(w, h, rgb('#d8473c') if lit(face) else rgb('#a8332c'))
    if face not in ('top', 'bottom'):
        px[0] = [WD[0]] * w
    if face == 'top':
        px = grid(w, h, rgb('#3a3a40'))
    return px


def notebook(face, w, h):
    """The field book, shut in its pocket: a green cloth cover, cream page edges, a band round it."""
    if face in ('front', 'back'):
        px = grid(w, h, rgb('#3f6b48') if face == 'front' else rgb('#2f5236'))
        for y in range(h):
            px[y][w - 2] = rgb('#1f2a22')
        px[1][1] = CM[0]
        return px
    if face == 'top':
        return [[CM[0] if 0 < y < h - 1 else rgb('#3f6b48') for _ in range(w)] for y in range(h)]
    return [[CM[1] if 0 < x < w - 1 else rgb('#2f5236') for x in range(w)] for _ in range(h)]


def open_book(face, w, h):
    """The field book held open: two pages of notes and sketches, the cover underneath."""
    if face == 'front':
        px = grid(w, h, CM[0])
        for y in range(h):
            px[y][w // 2 - 1], px[y][w // 2] = CM[2], CM[3]
            px[y][0], px[y][w - 1] = rgb('#3f6b48'), rgb('#3f6b48')
        for y in range(1, h - 1, 2):                   # lines of writing on the left page, a sketch on the right
            for x in range(1, w // 2 - 1):
                if rnd(x, y, 5, 4):
                    px[y][x] = rgb('#58606e')
        px[2][w - 3], px[2][w - 4], px[3][w - 4], px[3][w - 3] = TE[2], TE[1], TE[1], TE[2]
        px[h - 2][w - 3] = rgb('#58606e')
        return px
    if face == 'back':
        return grid(w, h, rgb('#2f5236'))
    return grid(w, h, CM[1] if lit(face) else CM[2])


def page(face, w, h):
    if face in ('front', 'back'):
        px = grid(w, h, CM[0] if face == 'front' else CM[1])
        for y in range(1, h - 1, 2):
            for x in range(1, w - 1):
                if rnd(x, y, 9, 5):
                    px[y][x] = rgb('#7a8090') if face == 'front' else CM[2]
        return px
    return grid(w, h, CM[2])


def pack(face, w, h):
    px = kit.cloth(face, w, h, LB, 30)
    if face in ('top', 'bottom'):
        return px
    if face == 'back':
        for x in range(w):                             # the flap, two straps with buckles
            px[5][x] = LB[3]
        for x in (2, w - 3):
            for y in range(1, 9):
                px[y][x] = LB[0]
            px[8][x] = B[1]
        patch(px, w // 2 - 2, 8, 5, 4, MU, False)      # a label nobody can read
        px[9][w // 2 - 1], px[9][w // 2 + 1], px[10][w // 2] = GT[3], GT[3], GT[3]
    else:
        for y in range(6, h - 1):                      # a pocket on either side
            for x in range(1, w - 1):
                px[y][x] = LB[0] if y == 6 else px[y][x]
    return px


def pouch(face, w, h):
    px = kit.cloth(face, w, h, LB, 32)
    if face in ('left', 'right'):
        for x in range(w):
            px[2][x] = LB[3]                           # the flap's edge
        px[3][w // 2] = B[1]
    return px


def wood(face, w, h):
    px = grid(w, h, WD[1] if lit(face) else WD[2])
    for y in range(h):
        if w > 1:
            px[y][0] = WD[0] if lit(face) else WD[1]
        if (y * 3) % 11 == 4:
            px[y][w - 1] = WD[3]
    return px


def jar(look):
    """A jar under a cork, and in it something that gives light: as it always is, lit up bright, or gone out (it has left)."""
    def paint(face, w, h):
        if face == 'top':
            return grid(w, h, WD[1])
        if face == 'bottom':
            return grid(w, h, GL[2] if look != 'empty' else GLASS[2])
        px = grid(w, h, GL[1])
        for y in range(h):
            for x in range(w):
                d = abs(x - (w - 1) / 2) + abs(y - h / 2 - 0.5) * 0.9
                if look == 'empty':
                    px[y][x] = rgb('#3c5a52') if d > 1.2 else rgb('#4c6e62')
                elif look == 'bright':
                    px[y][x] = rgb('#ffffff') if d < 2.2 else GL[0] if d < 3.6 else GL[1]
                else:
                    px[y][x] = GL[0] if d < 1.6 else GL[1] if d < 3.2 else GL[2]
            px[y][0], px[y][w - 1] = GLASS[1], GLASS[2]
        for x in range(w):
            px[0][x] = WD[0] if x % 2 else WD[1]       # the cork
            px[1][x] = GLASS[0]
            px[h - 1][x] = GLASS[2]
        if face in ('front', 'left') and look != 'empty':             # what lives in there
            cx, cy = w // 2, h // 2 + 1
            px[cy][cx], px[cy][cx - 1] = rgb('#ffffff'), rgb('#fffbd0')
            px[cy - 1][cx - 1] = GL[3] if look == 'still' else rgb('#fffbd0')
        px[2][1] = rgb('#ffffff')
        return px
    return paint


def sparkle(face, w, h):
    """Light round the jar when it flares: a scatter of bright points in the air about it."""
    px = grid(w, h, CLEAR)
    for y in range(h):
        for x in range(w):
            k = rnd(x, y, 13 + len(face), 9)
            if k == 0:
                px[y][x] = rgb('#ffffff')
            elif k == 1 and (x + y) % 2:
                px[y][x] = GL[0]
    return px


def critter(face, w, h):
    """What lives in the jar, out of it: a beetle with a glowing belly, a dark shell split down the middle, two eyes."""
    px = grid(w, h, GL[0])
    if face == 'top':
        px = grid(w, h, GL[3])
        for y in range(h):
            px[y][w // 2 - 1] = GL[2]
        return px
    if face == 'bottom':
        return grid(w, h, rgb('#ffffff'))
    for x in range(w):                                 # the shell comes down over its sides
        px[0][x] = GL[3]
    if face == 'front':
        px[h - 2][0], px[h - 2][w - 1] = rgb('#17331b'), rgb('#17331b')
    return px


def wing(face, w, h):
    """A beetle's wing, open: clear with a bright vein."""
    px = grid(w, h, CLEAR)
    if face in ('top', 'bottom'):
        for y in range(h):
            for x in range(w):
                if (x + y) % 2 == 0 or y == h // 2:
                    px[y][x] = rgb('#eaffd8') if y == h // 2 else rgb('#c8f0e0')
    return px


def chain(face, w, h):
    return [[B[1] if y % 2 == 0 else B[3] for _ in range(w)] for y in range(h)]


def vial(colour, upright=True):
    """A test tube under a cork: standing up in its box, or lying along its depth with the cork at the front."""
    def paint(face, w, h):
        glass = tone(colour, 1.3)
        if upright:
            px = grid(w, h, colour)
            if face not in ('top', 'bottom'):
                for x in range(w):
                    px[0][x] = WD[1]
                px[1][0] = glass
            elif face == 'top':
                px = grid(w, h, WD[1])
            return px
        if face == 'front':
            return grid(w, h, WD[1])
        if face == 'back':
            return grid(w, h, tone(colour, 0.85))
        if face in ('top', 'bottom'):                  # rows from the back to the front
            return [[WD[1] if y == h - 1 else glass if y == h - 2 else colour for _ in range(w)] for y in range(h)]
        out = grid(w, h, colour)
        front = w - 1 if face == 'right' else 0
        for y in range(h):
            out[y][front] = WD[1]
            out[y][front + (-1 if front else 1)] = glass
        return out
    return paint


def net(face, w, h, flip=False):
    """The net seen flat: its ring, and the bag that hangs from it."""
    if face not in ('front', 'back'):
        return grid(w, h, CLEAR)
    rows = NET[::-1] if flip else NET
    return parse(rows, {'W': WD[1] if face == 'front' else WD[2], 'n': CM[1] if face == 'front' else CM[3], '.': CLEAR})


def net_down(face, w, h):
    return net(face, w, h, True)


NET = [
    "...WWWWW...",
    ".WWn.n.nWW.",
    "Wn.n.n.n.nW",
    "W.n.n.n.n.W",
    ".WWn.n.nWW.",
    ".n.WWWWW.n.",
    "..n.n.n.n..",
    ".n.n.n.n.n.",
    "..n.n.n.n..",
    "...n.n.n...",
    "..n.n.n.n..",
    "...n.n.n...",
    "....n.n....",
    "...n.n.n...",
    "....n.n....",
    ".....n.....",
]


def flake(face, w, h):
    """A snowflake, big enough to be seen: a little cross of ice."""
    px = grid(w, h, CLEAR)
    c = rgb('#e8f6ff') if lit(face) else rgb('#bcd8f0')
    for i in range(w):
        px[h // 2][i] = c
    for i in range(h):
        px[i][w // 2] = c
    px[h // 2][w // 2] = rgb('#ffffff')
    return px


def snowball(face, w, h):
    px = grid(w, h, rgb('#f2f7ff') if lit(face) else rgb('#d2deef'))
    for y in range(h):
        for x in range(w):
            if rnd(x, y, 21, 5) == 0:
                px[y][x] = rgb('#c4d2e6')
    return px


def smoke(seed):
    def paint(face, w, h):
        px = grid(w, h, SMOKE[0] if lit(face) else SMOKE[1])
        for y in range(h):
            for x in range(w):
                k = rnd(x, y, seed, 7)
                if k == 0:
                    px[y][x] = SMOKE[2]
                elif k == 1 and face != 'top':
                    px[y][x] = SMOKE[3]
        if face != 'top':
            for x in range(w):
                if rnd(x, seed, 2, 3) == 0:
                    px[0][x] = CLEAR
        return px
    return paint


# soot over the face where the eyes and the mouth do not lie: they look out of it
SOOT_FACE = [
    "..sSs.ss.sSs.s..",
    ".sSSsSSssSSsSSs.",
    "sSSsSSssSSsSSsSs",
    "SsSSsSSsSSsSSssS",
    "s..............s",
    "S..............S",
    "s..............s",
    "s..............s",
    "S..............S",
    "s..............s",
    "SsS..........sSs",
    "sS............Ss",
    ".s............s.",
    "..s..........s..",
    "................",
    "................",
]


def soot(face, w, h):
    if face != 'front':
        return grid(w, h, CLEAR)
    return parse(SOOT_FACE, {'S': SOOT[1], 's': SOOT[2], '.': CLEAR})


def soot_nose(face, w, h):
    if face == 'back':
        return grid(w, h, CLEAR)
    return [[SOOT[1] if (x + y) % 3 else SOOT[0] for x in range(w)] for y in range(h)]


def spark(face, w, h):
    return [[rgb('#ffffff') if (x + y) % 2 == 0 else rgb('#fff27a') for x in range(w)] for y in range(h)]


# ------------------------------------------------------------------------------------------
# the figure

BODY = Body("male", "slim", height=3, posture="aged")
HEAD = BODY.head(head)
# a hand on its wrist: the box and the thumb, given for the right hand (the left mirrors them)
PALM = ((-1, -3.5, -1.25), (2, 3.5, 2.5))
THUMB = ((0.6, -2.5, -1.75), (0.75, 1.5, 0.75))


def hands():
    out = []
    for side, k, outer in (("_r", 1, 'right'), ("_l", -1, 'left')):
        (x, y, z), (w, h, d) = PALM
        out.append(box("hand" + side, "hand" + side, (x if k > 0 else -(x + w), y, z), (w, h, d), hand(outer)))
        (x, y, z), (w, h, d) = THUMB
        out.append(box("hand" + side, "thumb" + side, (x if k > 0 else -(x + w), y, z), (w, h, d), thumb))
        out.append(box("hand" + side, "point" + side, (-0.25, -5.5, -1.25), (0.5, 2.25, 0.5), finger, group="point" + side))
    return out


TUFTS = (   # name, joint on the head, rest, low corner and size of the lock: they grow up and back, the right side wilder than the left
    ("tuft_r", (-4.25, 5.25, 0.75), (-28, 0, -40), (-1.25, -0.75, -1.25), (2.5, 4.5, 2.5)),
    ("tuft_r2", (-4.75, 2.75, 2.25), (-64, 0, -46), (-1, -0.75, -1), (2, 3.25, 2)),
    ("tuft_rb", (-2.5, 5, 3.5), (-62, 0, -22), (-1.25, -0.75, -1), (2.5, 3.75, 2)),
    ("tuft_l", (4.25, 5.25, 0.25), (-16, 0, 44), (-1.25, -0.75, -1.25), (2.5, 4, 2.5)),
    ("tuft_l2", (4.75, 2.5, 2.25), (-66, 0, 50), (-1, -0.75, -1), (2, 2.75, 2)),
    ("tuft_b", (1.5, 4.75, 3.75), (-72, 0, 22), (-1.25, -0.75, -1), (2.5, 3.5, 2)),
    ("tuft_b2", (-0.75, 2.25, 4), (-102, 0, -8), (-1, -0.75, -1), (2, 3, 2)),
)


def tufts():
    out = []
    for i, (name, _, _, corner, size) in enumerate(TUFTS):
        out.append(box(name, name, corner, size, lock(i)))
        out.append(box(name, name + "_frizz", (corner[0] - 0.25, corner[1], corner[2] - 0.25), (size[0] + 0.5, size[1] + 1, size[2] + 0.5), lock(i + 20, True), group=name + "_frizz"))
    return out


FIGURE = Figure(
    "scientist", BODY,
    bones=[     # name, parent, joint from the parent's joint, rotation at rest
        *[(name, "head", at, rest) for name, at, rest, _, _ in TUFTS],         # his hair stands away from his head, each tuft its own way
        ("wisp", "head", (0.75, 7.75, -0.75), (14, 0, -10)),                   # and two hairs stand up on the crown
        ("wisp2", "head", (-0.75, 7.75, 0.75), (-12, 0, 18)),
        ("lens", "head", (-2.25, 6.75, -4.45), None),                          # the lens hangs from the band on a hinge
        ("ear_pencil", "head", (-5.4, 4.9, 0), (-24, 0, 0)),
        ("hand_r", "fore_r", (0, -3.5, 0), None),                              # the wrists
        ("hand_l", "fore_l", (0, -3.5, 0), None),
        ("hnet", "hand_r", (0, -2.25, 0), (-60, 0, 0)),                        # the net when it is in his hand
        ("hnet_slide", "hnet", (0, 0, 0), None),                                # its pole slides through his fist
        ("palm_l", "hand_l", (0, -2.0, -2.15), None),                          # where a snowflake lies when he holds one
        ("scarf", "body", (2.4, 11.5, -4.2), (-8, 0, -3)),                     # hangs straight from a bent back
        ("scarf_tip", "scarf", (0, -5.5, 0), None),
        ("vial_a", "body", (-2.375, 7.75, -2.3), None),                         # the tubes on the strap, each to be taken
        ("vial_b", "body", (-1.125, 6.5, -2.3), None),
        ("vial_c", "body", (0.125, 5.25, -2.3), None),
        ("pocket_book", "skirt", (2.625, -2.5, -3.1), None),
        ("rod", "body", (0, 12.5, 4.6), (-14, 0, 0)),
        ("rod_tip", "rod", (0, 13, 0), (80, 0, 0)),
        ("lure", "rod_tip", (0, 10, 0), None),
        ("net", "body", (-3.4, 6, 3.6), (-12, 0, -24)),
        ("fly", "root", (0, 0, 0), None),                                      # what comes loose and flies about him
        ("puff", "root", (0, 0, 0), None),
    ],
    parts=[     # box(bone, name, low corner from the bone's joint, size, painter)
        box("skirt", "tail_back", (-4.5, -8, 2.25), (9, 8, 0.5), panel(20, 'front', True)),
        box("skirt", "tail_r", (-4.5, -8, -2.75), (0.5, 8, 5), panel(21, 'left')),
        box("skirt", "tail_l", (4, -8, -2.75), (0.5, 8, 5), panel(22, 'right')),
        box("skirt", "tail_front_r", (-4, -8, -2.75), (2.75, 8, 0.5), panel(23, 'back')),
        box("skirt", "tail_front_l", (1.25, -8, -2.75), (2.75, 8, 0.5), panel(24, 'back')),
        box("skirt", "pocket_r", (-3.875, -5.5, -3.5), (2.5, 3.5, 0.75), pocket),        # in the right pocket a rule and a red pencil
        box("skirt", "rule", (-3.4, -3.5, -3.2), (0.5, 2.75, 0.25), rule),
        box("skirt", "stub", (-2.4, -3.25, -3.2), (0.5, 2, 0.25), stub),
        box("skirt", "pocket_l", (1.375, -5.5, -3.5), (2.5, 3.5, 0.75), pocket),          # in the left one his notebook
        box("pocket_book", "pocket_book", (-0.875, -1.5, -0.25), (1.75, 3, 0.5), notebook),
        BODY.legs((trousers(10), trousers(11, MU)), (boot(True), boot(False))),
        pair("shin", "toe", (-1.75, -6.5, -3.25), (3.5, 1.5, 1.25), toe),
        BODY.torso(torso),
        BODY.waist(waist),
        box("body", "scarf_wrap", (-4.25, 11.25, -4.2), (8.5, 2, 6.9), scarf(0)),
        box("scarf", "scarf_end", (-1.25, -6, -0.4), (2.5, 6.5, 0.75), scarf(3)),
        box("scarf_tip", "scarf_end2", (-1.25, -4.5, -0.4), (2.5, 4.75, 0.75), scarf(16, True)),
        box("vial_a", "vial_a", (-0.375, -0.75, -0.3), (0.75, 1.5, 0.6), vial(GL[1]), glow=1),
        box("vial_b", "vial_b", (-0.375, -0.75, -0.3), (0.75, 1.5, 0.6), vial(rgb('#6fd8ff')), glow=1),
        box("vial_c", "vial_c", (-0.375, -0.75, -0.3), (0.75, 1.5, 0.6), vial(rgb('#ff9a4a')), glow=1),
        # what he carries on his back
        box("body", "pack", (-3, 5.5, 2), (6, 7, 3), pack),
        box("body", "pouch_r", (-4.25, 6.5, 2.25), (1.25, 3.5, 2.5), pouch),
        box("body", "pouch_l", (3, 6.5, 2.25), (1.25, 3.5, 2.5), pouch),
        box("rod", "rod", (-0.25, 0, -0.25), (0.5, 13.25, 0.5), wood),
        box("rod_tip", "rod_tip", (-0.25, 0, -0.25), (0.5, 10.25, 0.5), wood),
        box("lure", "chain", (-0.25, -1.5, -0.25), (0.5, 1.5, 0.5), chain),
        box("lure", "jar", (-1.25, -5, -1.25), (2.5, 3.5, 2.5), jar('still'), glow=1),
        box("net", "net_pole", (-0.25, -2, -0.25), (0.5, 16, 0.5), wood),
        box("net", "net", (-2.75, 8.5, -0.25), (5.5, 8, 0.5), net),
        HEAD,
        box("head", "nose", (-0.5, 2.5, -5.75), (1, 1.5, 1.75), nose),
        box("head", "beard", (-1, -1, -4.6), (2, 2, 0.6), beard),
        box("head", "band", (-4.15, 6.75, -4.15), (8.3, 0.75, 8.3), band),
        box("head", "loupe_arm", (2.5, 7, -4.9), (0.5, 2.5, 0.5), metal(B)),
        box("head", "loupe", (1.75, 9, -5.15), (2, 2, 0.5), loupe),
        box("lens", "lens", (-1.75, -4.25, -0.45), (3.5, 3.5, 0.9), rim),
        box("lens", "lens_hinge", (-0.25, -0.75, -0.25), (0.5, 0.75, 0.5), metal(B)),
        box("head", "hair_back", (-4.5, 0.5, 3.5), (9, 5.5, 1.5), hair(3, 1)),
        box("head", "puff_r", (-5.5, 1.25, -1.25), (1.75, 4.75, 5.5), hair(2, 2)),
        box("head", "puff_l", (3.75, 1.5, -1), (1.5, 4.25, 5.25), hair(2, 3)),
        box("ear_pencil", "ear_pencil", (-0.25, -0.25, -2.25), (0.5, 0.5, 4.5), pencil),
        tufts(),
        box("wisp", "wisp", (-0.25, -0.25, -0.25), (0.5, 2.75, 0.5), wisp),
        box("wisp", "wisp_curl", (-0.25, 2.25, -1.5), (0.5, 0.5, 1.5), wisp),
        box("wisp2", "wisp2", (-0.25, -0.25, -0.25), (0.5, 2.25, 0.5), wisp),
        BODY.arms((sleeve(5), sleeve(6, True)), (forearm(7), forearm(8))),
        BODY.over("fore", "cuff", cuff, out=0.4, rows=(2.5, 4.25)),
        hands(),
        face(HEAD, FACE, KEY, EYES, MOUTHS, eyes_at=(1, 4), mouth_at=(4, 11)),
        # what a movement calls for: his own looks over the face, and what he holds, catches, loses and causes
        box("head", "eyes_cross", (-3.5, 3.0, -4.1), (7, 3, 0.05), flat(CROSS, KEY), group="xeyes"),
        box("head", "eyes_wink", (-3.5, 3.0, -4.1), (7, 3, 0.05), flat(WINK, KEY), group="xeyes"),
        box("head", "tongue", (-2, 0.5, -4.1), (4, 2, 0.05), flat(TONGUE, KEY), group="xmouth"),
        box("head", "soot", (-4, 0, -4.15), (8, 8, 0.05), soot, group="soot"),
        box("head", "soot_nose", (-0.6, 2.4, -5.85), (1.2, 1.7, 1.9), soot_nose, group="soot_nose"),
        box("lens", "eye_big", (-1.5, -4.0, 0.2), (3, 3, 0.05), flat(BIG_EYE, KEY), group="lens_eye"),
        box("lens", "fog", (-1.5, -4.0, -0.1), (3, 3, 0.05), flat(FOG, KEY), group="lens_fog"),
        box("lure", "jar_bright", (-1.3, -5.05, -1.3), (2.6, 3.6, 2.6), jar('bright'), glow=1, group="jar"),
        box("lure", "jar_empty", (-1.3, -5.05, -1.3), (2.6, 3.6, 2.6), jar('empty'), group="jar"),
        box("lure", "jar_glow", (-2.75, -6.5, -2.75), (5.5, 6.5, 5.5), sparkle, glow=1, group="jar_glow"),
        box("hand_r", "pencil", (-0.25, -2.5, -1.75), (0.5, 0.5, 4.5), pencil, group="pencil"),
        box("hand_r", "tube_a", (-0.375, -2.6, -3.5), (0.75, 0.75, 2.75), vial(GL[1], False), glow=1, group="tube_r"),
        box("hand_r", "tube_c", (-0.375, -2.6, -3.5), (0.75, 0.75, 2.75), vial(rgb('#ff9a4a'), False), glow=1, group="tube_r"),
        box("hand_l", "tube_b", (-0.375, -2.6, -3.5), (0.75, 0.75, 2.75), vial(rgb('#6fd8ff'), False), glow=1, group="tube_l"),
        box("hand_l", "book", (-2, -3.75, -1.75), (4, 3.5, 0.5), open_book, group="book"),
        box("hand_l", "book_shut", (-0.875, -5.25, -0.25), (1.75, 3, 0.5), notebook, group="book"),
        box("palm_l", "flake", (-0.75, 0, -0.75), (1.5, 0.05, 1.5), flake, glow=1, group="flake"),
        box("hand_r", "spark", (-0.5, -6.25, -1.5), (1, 1, 1), spark, glow=1, group="spark"),
        box("hnet_slide", "hnet_pole", (-0.25, -14, -0.25), (0.5, 16, 0.5), wood, group="hnet_pole"),       # the same net as on his back, turned end for end
        box("hnet_slide", "hnet", (-2.75, -16.5, -0.25), (5.5, 8, 0.5), net_down, group="hnet"),
        box("hnet_slide", "net_flake", (-0.75, -12.5, -0.4), (1.5, 1.5, 0.05), flake, glow=1, group="net_in"),
        box("hnet_slide", "net_ball", (-1.25, -16.25, -1.25), (2.5, 2.5, 2.5), snowball, group="net_in"),
        box("hnet_slide", "net_bug", (-1, -12.5, -1.25), (2, 1.5, 2.5), critter, glow=1, group="net_in"),
        box("fly", "bug", (-1, -0.75, -1.25), (2, 1.5, 2.5), critter, glow=1, group="bug"),
        box("fly", "bug_wing_r", (-2.75, 0.75, -0.75), (2, 0.05, 1.5), wing, glow=1, group="bug"),
        box("fly", "bug_wing_l", (0.75, 0.75, -0.75), (2, 0.05, 1.5), wing, glow=1, group="bug"),
        box("fly", "page", (-1, -1.25, -0.05), (2, 2.5, 0.1), page, group="page"),
        box("fly", "book_fly", (-0.875, -1.5, -0.25), (1.75, 3, 0.5), notebook, group="book_fly"),
        box("fly", "air_flake", (-0.75, -0.75, -0.05), (1.5, 1.5, 0.05), flake, glow=1, group="air_flake"),
        box("puff", "puff_a", (-2, -2, -2), (4, 4, 4), smoke(1), group="puff_a"),
        box("puff", "puff_b", (-3.5, 0.5, -1), (2.5, 2.5, 2.5), smoke(2), group="puff_b"),
        box("puff", "puff_c", (1, 1, -1.5), (3, 3, 3), smoke(3), group="puff_c"),
    ],
    sway={
        "skirt": {"z": (0, 1.2, 1.7, 0.4), "x": (0, 1, 1.3, 0)},
        "scarf": {"x": (0, 3, 1.9, 0.6), "z": (0, 2, 1.3, 0)},
        "scarf_tip": {"x": (0, 3, 1.9, 1.4)},
        "tuft_r": {"z": (0, 3, 2.3, 0)},
        "tuft_r2": {"z": (0, 3, 2.0, 0.9)},
        "tuft_rb": {"x": (0, 3, 2.1, 2.6)},
        "tuft_l": {"z": (0, 3, 2.3, 1.4)},
        "tuft_l2": {"z": (0, 3, 2.0, 2.2)},
        "tuft_b": {"x": (0, 3, 2.2, 0.5)},
        "wisp": {"z": (0, 6, 2.6, 0.3)},
        "wisp2": {"z": (0, 5, 2.9, 1.7)},
        "rod_tip": {"x": (0, 2.5, 2.1, 0)},            # the rod's end bobs under the jar's weight
        "lure": {"x": (0, 7, 2.1, 1.2), "z": (0, 5, 1.6, 0)},
        "net": {"z": (0, 1.5, 1.6, 0.8)},
    },
    upright={"lure": (0, 0, 0)},               # the jar hangs straight down, whatever the rod does
)
