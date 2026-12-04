"""The scientist as data: colours, the painted texture, bones and boxes.

Tall, thin and bent, in a patched plum coat with a mustard lining, a scarf far too long, white
hair that stands away from a bald crown, and one eye behind a lens the size of a saucer. A
rod on his pack carries a jar with something alight in it over his head; a net waits beside
it. The bones he adds to the shared ones are the tufts of his hair, the scarf's end, the rod
in two lengths with the jar that hangs from it, and the net.
"""
import kit
from body import Body
from kit import CLEAR, Figure, box, face, grid, lit, metal, pair, parse, ramp, rgb, rnd, seam, strands, tone

# ------------------------------------------------------------------------------------------
# colours

PL = ramp('#b25a80', '#8e3d62', '#6a2b49', '#481c32')       # the coat's plum
MU = ramp('#f9d86e', '#dfae3a', '#ae7e24', '#775316')       # mustard: its lining, cuffs and patches, the scarf
TE = ramp('#86e2d2', '#45b8aa', '#288881', '#175c59')       # teal: mittens, a patch, a band in the scarf
CM = ramp('#fcf4e2', '#e9dcc0', '#c9b898', '#9d8c72')       # cream
GL = ramp('#f6ffc0', '#c4f45a', '#78c62e', '#3f821c')       # what glows
HW = ramp('#ffffff', '#eef1f6', '#d3dae6', '#b0bacb')       # hair, white
S = ramp('#ffe7d4', '#f4cfb5', '#deb295', '#c09075')        # skin, pale
GT = ramp('#8e909b', '#6e707c', '#535560', '#3a3c45')       # trousers
LB = ramp('#94694a', '#704c34', '#503524', '#332116')       # leather: pack, boots, straps
WD = ramp('#b99266', '#93704a', '#6c4f34', '#463221')       # wood
B = ramp('#fff0b0', '#ecc05a', '#bf8a30', '#7e561c')        # brass
GLASS = ramp('#effff4', '#c8ecd8', '#93c4ae')
KEY = {
    'a': S[0], 'b': S[1], 'c': S[2], 'd': S[3],
    'V': HW[0], 'v': HW[1], 'u': HW[2], 'x': HW[3], 'E': rgb('#a9b2c4'),
    'K': rgb('#3a2630'), 'W': rgb('#ffffff'), 'w': rgb('#d6dae2'),
    'G': rgb('#5fbe3c'), 'D': rgb('#2f7226'), 'P': rgb('#17331b'), 'i': rgb('#eeffc4'),
    'r': rgb('#f2b8a8'), 'L': rgb('#b56c68'), 'M': rgb('#4a1c26'), 'l': rgb('#dc9490'), 'T': rgb('#fff8ee'), '.': CLEAR,
}

# ------------------------------------------------------------------------------------------
# painting


def patch(px, x0, y0, w, h, shades, lit_=True):
    """A patch sewn on with big stitches."""
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            edge = y in (y0, y0 + h - 1) or x in (x0, x0 + w - 1)
            px[y][x] = shades[1 if lit_ else 2] if not edge or (x + y) % 2 else CM[1 if lit_ else 3]


def coat(seed):
    """The coat's cloth: plum, checked in a lighter thread."""
    def paint(face, w, h):
        px = kit.cloth(face, w, h, PL, seed)
        if face in ('top', 'bottom'):
            return px
        for y in range(h):
            for x in range(w):
                if (x % 6 == 3) != (y % 6 == 3):
                    px[y][x] = tone(px[y][x], 1.17)
        return px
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
    if face in ('front', 'back'):                      # a strap across, for what he carries
        for y in range(h):
            x = int((y + 1) * (w - 3) / h) if face == 'front' else w - 3 - int((y + 1) * (w - 3) / h)
            for dx in (0, 1):
                if 0 <= x + dx < w and (face == 'back' or y > 3 or abs(x + dx - w // 2) > 4 - y // 2):
                    px[y][x + dx] = LB[1] if lit(face) else LB[2]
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


def mantle(face, w, h):
    """The coat's short cape over the shoulders."""
    px = coat(3)(face, w, h)
    if face in ('top', 'bottom'):
        return px
    for x in range(w):
        px[h - 1][x] = MU[1] if lit(face) else MU[2]
    if face == 'front':
        cx = w // 2
        for y in range(h - 1):
            for x in range(cx - 4 + y // 2, cx + 4 - y // 2):
                px[y][x] = CLEAR
    return px


def sleeve_r(face, w, h):
    return coat(5)(face, w, h)


def sleeve_l(face, w, h):
    px = coat(6)(face, w, h)
    if face == 'left' and h > 10:                      # a patch on the elbow, the other sleeve has none
        patch(px, 2, h - 7, 4, 5, TE, False)
    return px


def forearm(seed):
    def paint(face, w, h):
        px = coat(seed)(face, w, h)
        if face == 'bottom':
            return [[TE[1] if x % 2 else TE[2] for x in range(w)] for _ in range(h)]
        if face == 'top':                              # the elbow, in the sleeve's shadow
            return grid(w, h, PL[2])
        for y in range(h - 5, h):                      # a knitted mitten
            for x in range(w):
                c = TE[1] if x % 2 else TE[0]
                px[y][x] = c if lit(face) else TE[2] if x % 2 else TE[1]
        for x in range(w):
            px[h - 1][x] = TE[2] if lit(face) else TE[3]
        return px
    return paint


def cuff(face, w, h):
    px = kit.cloth(face, w, h, MU, 9)
    if face not in ('top', 'bottom'):
        seam(px, MU[3], 0, "t")
        px[h // 2][w // 2] = PL[1]                     # a button of the coat's cloth
    return px


def panel(seed, inner, patched=None):
    """A length of the coat's skirt: plum outside, the lining on the face named `inner`, the hem worn to rags."""
    def paint(face, w, h):
        if face == inner:
            px = kit.cloth('front', w, h, [MU[1], MU[2], MU[3], MU[3]], seed)
        else:
            px = coat(seed)(face, w, h)
        if face in ('top', 'bottom'):
            return px
        if face != inner and patched == face:
            patch(px, w // 2 - 2, h - 9, 5, 5, patched_with, lit(face))
        for x in range(w):
            if rnd(x, seed, 3, 5) < 2:
                px[h - 1][x] = CLEAR
                if rnd(x, seed, 4, 3) == 0:
                    px[h - 2][x] = CLEAR
        return px
    patched_with = TE if seed % 2 else MU
    return paint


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


def head(face, w, h):
    if face == 'front':
        return parse(FACE, KEY)
    if face == 'bottom':
        return grid(w, h, S[3])
    if face == 'top':                                  # bald, a wreath of hair round the back
        px = grid(w, h, S[0])
        for y in range(h):
            for x in range(w):
                if y < 5 or x < 2 or x >= w - 2:
                    px[y][x] = HW[0] if (x * 7 + y * 3) % 5 else HW[1]
                elif (x + y) % 7 == 0:
                    px[y][x] = S[1]
        px[h - 5][w // 2 - 2] = rgb('#ffffff')         # the crown shines
        return px
    px = strands(face, w, h, HW)
    if face in ('left', 'right'):                      # the temple and the cheek before the hair
        near = [0, 1] if face == 'left' else [w - 1, w - 2]
        for y in range(0, h):
            for i, x in enumerate(near):
                if y > 7 or i == 0 and y > 2:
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


def hair(tips=0):
    def paint(face, w, h):
        return strands(face, w, h, HW, tips if face not in ('top', 'bottom') else 0)
    return paint


def spike(face, w, h):
    """A tuft that stands away from the head, ragged at its end."""
    px = strands(face, w, h, HW)
    if face == 'top':
        return [[CLEAR if (x + y) % 2 else c for x, c in enumerate(row)] for y, row in enumerate(px)]
    if face == 'bottom':                               # lies on the tuft it grows from
        return grid(w, h, CLEAR)
    for x in range(w):
        if x % 2 == 0:
            px[0][x] = CLEAR
    return px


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


def jar(face, w, h):
    """A jar under a cork, and in it something that gives light."""
    if face == 'top':
        return grid(w, h, WD[1])
    if face == 'bottom':
        return grid(w, h, GL[2])
    px = grid(w, h, GL[1])
    for y in range(h):
        for x in range(w):
            d = abs(x - (w - 1) / 2) + abs(y - h / 2 - 0.5) * 0.9
            px[y][x] = GL[0] if d < 1.6 else GL[1] if d < 3.2 else GL[2]
        px[y][0], px[y][w - 1] = GLASS[1], GLASS[2]
    for x in range(w):
        px[0][x] = WD[0] if x % 2 else WD[1]           # the cork
        px[1][x] = GLASS[0]
        px[h - 1][x] = GLASS[2]
    if face in ('front', 'left'):                      # what lives in there
        cx, cy = w // 2, h // 2 + 1
        px[cy][cx], px[cy][cx - 1] = rgb('#ffffff'), rgb('#fffbd0')
        px[cy - 1][cx - 1] = GL[3]
    px[2][1] = rgb('#ffffff')
    return px


def chain(face, w, h):
    return [[B[1] if y % 2 == 0 else B[3] for _ in range(w)] for y in range(h)]


def vial(colour):
    def paint(face, w, h):
        px = grid(w, h, colour)
        if face not in ('top', 'bottom'):
            for x in range(w):
                px[0][x] = WD[1]
            px[1][0] = tone(colour, 1.3)
        return px
    return paint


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


def net(face, w, h):
    """The net seen flat: its ring, and the bag that hangs from it."""
    if face not in ('front', 'back'):
        return grid(w, h, CLEAR)
    return parse(NET, {'W': WD[1] if face == 'front' else WD[2], 'n': CM[1] if face == 'front' else CM[3], '.': CLEAR})


# ------------------------------------------------------------------------------------------
# the figure

BODY = Body("male", "slim", height=3, posture="aged")
HEAD = BODY.head(head)

FIGURE = Figure(
    "scientist", BODY,
    bones=[     # name, parent, joint from the parent's joint, rotation at rest
        ("tuft_r", "head", (-4.5, 5.5, 1), (-10, 0, -40)),          # his hair stands away from his head, each tuft its own way
        ("tuft_r2", "head", (-4.75, 3, 1.5), (-25, 0, -78)),
        ("tuft_l", "head", (4.5, 5.75, 0.5), (-18, 0, 32)),
        ("tuft_l2", "head", (4.75, 3.25, 1.5), (-10, 0, 82)),
        ("tuft_b", "head", (0.5, 6.5, 4), (-62, 0, 8)),
        ("scarf", "body", (2.4, 11.5, -4.2), (-8, 0, -3)),           # hangs straight from a bent back
        ("rod", "body", (0, 12.5, 4.6), (-14, 0, 0)),
        ("rod_tip", "rod", (0, 13, 0), (80, 0, 0)),
        ("lure", "rod_tip", (0, 10, 0), None),
        ("net", "body", (-3.4, 6, 3.6), (-12, 0, -24)),
    ],
    parts=[     # box(bone, name, low corner from the bone's joint, size, painter)
        box("skirt", "tail_back", (-4.5, -8, 2.25), (9, 8, 0.5), panel(20, 'front', 'back')),
        box("skirt", "tail_r", (-4.5, -8, -2.75), (0.5, 8, 5), panel(21, 'left')),
        box("skirt", "tail_l", (4, -8, -2.75), (0.5, 8, 5), panel(22, 'right', 'left')),
        box("skirt", "tail_front_r", (-4, -8, -2.75), (2.75, 8, 0.5), panel(23, 'back', 'front')),
        box("skirt", "tail_front_l", (1.25, -8, -2.75), (2.75, 8, 0.5), panel(24, 'back')),
        BODY.legs((trousers(10), trousers(11, MU)), (boot(True), boot(False))),
        pair("shin", "toe", (-1.75, -6.5, -3.25), (3.5, 1.5, 1.25), toe),
        BODY.torso(torso),
        BODY.waist(waist),
        BODY.over("torso", "mantle", mantle, out=(0.5, 0.75), rows=(0, 3.5)),
        box("body", "scarf_wrap", (-4.25, 11.25, -4.2), (8.5, 2, 6.9), scarf(0)),
        box("scarf", "scarf_end", (-1.25, -10, -0.4), (2.5, 10, 0.75), scarf(3, True)),
        box("body", "vial_a", (-2.75, 7, -2.6), (0.75, 1.5, 0.6), vial(GL[1]), glow=1),
        box("body", "vial_b", (-1.5, 5.75, -2.6), (0.75, 1.5, 0.6), vial(rgb('#6fd8ff')), glow=1),
        box("body", "vial_c", (-0.25, 4.5, -2.6), (0.75, 1.5, 0.6), vial(rgb('#ff9a4a')), glow=1),
        # what he carries on his back
        box("body", "pack", (-3, 5.5, 2), (6, 7, 3), pack),
        box("body", "pouch_r", (-4.25, 6.5, 2.25), (1.25, 3.5, 2.5), pouch),
        box("body", "pouch_l", (3, 6.5, 2.25), (1.25, 3.5, 2.5), pouch),
        box("rod", "rod", (-0.25, 0, -0.25), (0.5, 13.25, 0.5), wood),
        box("rod_tip", "rod_tip", (-0.25, 0, -0.25), (0.5, 10.25, 0.5), wood),
        box("lure", "chain", (-0.25, -1.5, -0.25), (0.5, 1.5, 0.5), chain),
        box("lure", "jar", (-1.25, -5, -1.25), (2.5, 3.5, 2.5), jar, glow=1),
        box("net", "net_pole", (-0.25, -2, -0.25), (0.5, 16, 0.5), wood),
        box("net", "net", (-2.75, 8.5, -0.25), (5.5, 8, 0.5), net),
        HEAD,
        box("head", "nose", (-0.5, 2.5, -5.75), (1, 1.5, 1.75), nose),
        box("head", "beard", (-1, -1, -4.6), (2, 2, 0.6), beard),
        box("head", "lens", (-4, 2.5, -4.9), (3.5, 3.5, 0.9), rim),
        box("head", "band", (-4.15, 6.75, -4.15), (8.3, 0.75, 8.3), band),
        box("head", "loupe_arm", (2.5, 7, -4.9), (0.5, 2.5, 0.5), metal(B)),
        box("head", "loupe", (1.75, 9, -5.15), (2, 2, 0.5), loupe),
        box("head", "hair_back", (-4.5, 1, 3.5), (9, 6.5, 1), hair(3)),
        box("tuft_b", "tuft_b", (-1.25, -0.5, -1), (2.5, 3, 2), hair()),
        box("tuft_b", "spike_b", (-0.75, 2.5, -0.75), (1.5, 2, 1.5), spike),
        box("head", "puff_r", (-5.25, 1.5, -1.5), (1.25, 5, 5.5), hair(2)),
        box("head", "puff_l", (4, 1.5, -1.5), (1.25, 5, 5.5), hair(2)),
        box("tuft_r", "tuft_r", (-1, -0.5, -1.75), (2, 3, 3.5), hair()),
        box("tuft_r", "spike_r", (-0.75, 2.5, -1.25), (1.5, 2, 2.5), spike),
        box("tuft_r2", "tuft_r2", (-0.75, -0.5, -1.5), (1.5, 2.5, 3), hair()),
        box("tuft_r2", "spike_r2", (-0.5, 2, -1), (1, 1.5, 2), spike),
        box("tuft_l", "tuft_l", (-1, -0.5, -1.75), (2, 3, 3.5), hair()),
        box("tuft_l", "spike_l", (-0.75, 2.5, -1.25), (1.5, 2.5, 2.5), spike),
        box("tuft_l2", "tuft_l2", (-0.75, -0.5, -1.5), (1.5, 2.5, 3), hair()),
        box("tuft_l2", "spike_l2", (-0.5, 2, -1), (1, 1.5, 2), spike),
        BODY.arms((sleeve_r, sleeve_l), (forearm(7), forearm(8))),
        BODY.over("fore", "cuff", cuff, out=0.4, rows=(2.5, 4.25)),
        face(HEAD, FACE, KEY, EYES, MOUTHS, eyes_at=(1, 4), mouth_at=(4, 11)),
    ],
    sway={
        "skirt": {"z": (0, 1.2, 1.7, 0.4), "x": (0, 1, 1.3, 0)},
        "scarf": {"x": (0, 3, 1.9, 0.6), "z": (0, 2, 1.3, 0)},
        "tuft_r": {"z": (0, 3, 2.3, 0)},
        "tuft_r2": {"z": (0, 3, 2.0, 0.9)},
        "tuft_l": {"z": (0, 3, 2.3, 1.4)},
        "tuft_l2": {"z": (0, 3, 2.0, 2.2)},
        "tuft_b": {"x": (0, 3, 2.2, 0.5)},
        "rod_tip": {"x": (0, 2.5, 2.1, 0)},            # the rod's end bobs under the jar's weight
        "lure": {"x": (0, 7, 2.1, 1.2), "z": (0, 5, 1.6, 0)},
        "net": {"z": (0, 1.5, 1.6, 0.8)},
    },
    upright={"lure": (0, 0, 0)},               # the jar hangs straight down, whatever the rod does
)
