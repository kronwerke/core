"""The smith as data: colours, the painted texture, bones and boxes.

The biggest man in the village, broad in the shoulders and narrow in the hips. Bald and
sooty, a copper beard in two braids with iron rings, a bear's fur over his shoulders and a
plate of his own steel on the left one. Under it a jerkin of blackened leather and a hem of
mail; the sleeves rolled to the elbow, the forearms bare above heavy gloves. On his right
shoulder a sledge whose faces still glow; in his left hand tongs with a blade fresh from the
fire. The bones he adds to the shared ones are the beard's braids, the sledge and the tongs.
"""
import kit
from body import Body
from kit import CLEAR, Figure, box, face, grid, lit, metal, pair, parse, ramp, rgb, rnd, tone

# ------------------------------------------------------------------------------------------
# colours

LE = ramp('#6a625e', '#4b4542', '#35302e', '#221e1d')       # the jerkin's blackened leather
SL = ramp('#86a0bf', '#62799a', '#485b7a', '#313e56')       # the shirt's slate blue wool
BR = ramp('#a87a52', '#82593a', '#5f3f28', '#3e2819')       # the bear's fur
GV = ramp('#9a6a44', '#774e30', '#573822', '#3a2516')       # gloves, belt and boots: brown leather
TR = ramp('#6c6660', '#514c47', '#3b3733', '#282522')       # trousers, a charcoal wool
ST = ramp('#eef1f5', '#b9c0ca', '#848c98', '#565d68')       # steel, bright from the polish
IR = ramp('#7a7c84', '#55585f', '#3b3d43', '#25272b')       # black iron
CU = ramp('#ffd07a', '#e39a3c', '#b4692a', '#7c4419')       # copper rings and rivets
WD = ramp('#b48a5c', '#8c6640', '#66482c', '#43301d')       # the sledge's ash handle
HOT = ramp('#fff8d0', '#ffd659', '#ff8f24', '#d2421a')      # iron that has just left the fire
BE = ramp('#f39a52', '#d26f30', '#a64e1f', '#6f3113')       # the beard's copper
S = ramp('#f6caa4', '#e3a982', '#c58764', '#9c6449')        # skin, weathered and warm from the forge
KEY = {
    'a': S[0], 'b': S[1], 'c': S[2], 'd': S[3],
    'g': BE[0], 'R': BE[1], 'r': BE[2], 'y': BE[3], 'Q': rgb('#8f4320'),
    'K': rgb('#2b1810'), 'W': rgb('#ffffff'), 'w': rgb('#d9d4cc'),
    'D': rgb('#22384f'), 'E': rgb('#5b8fbf'), 'e': rgb('#c8ecff'),
    'p': rgb('#e8987c'), 'o': rgb('#b08a74'),
    'M': rgb('#3e1612'), 'L': rgb('#b0604c'), 'T': rgb('#fff4e2'), 'l': rgb('#d87a6a'), '.': CLEAR,
}

# ------------------------------------------------------------------------------------------
# painting


def soot(px, seed, n=4, k=0.72):
    """Soot and scorch: a few dark smudges, each a pixel or three."""
    h, w = len(px), len(px[0])
    for i in range(n):
        x, y = rnd(i, seed, 1, max(1, w - 1)), rnd(i, seed, 2, max(1, h - 1))
        for dx, dy in ((0, 0), (1, 0), (0, 1))[:1 + rnd(i, seed, 3, 3)]:
            if px[y + dy][x + dx][3]:
                px[y + dy][x + dx] = tone(px[y + dy][x + dx], k)


def leather(seed):
    def paint(face, w, h):
        px = kit.cloth(face, w, h, LE, seed)
        if face not in ('top', 'bottom'):
            soot(px, seed, 3, 0.8)
        return px
    return paint


def torso(face, w, h):
    """The jerkin: blackened leather, laced up the front over the shirt, two rows of copper rivets."""
    px = leather(1)(face, w, h)
    if face == 'front':
        cx = w // 2
        for y in range(h):
            for x in (cx - 1, cx):
                px[y][x] = SL[2] if y < h - 2 else LE[3]            # the shirt shows where the lacing leaves a gap
            if y % 3 == 1 and y < h - 2:
                px[y][cx - 2], px[y][cx - 1], px[y][cx], px[y][cx + 1] = GV[0], GV[1], GV[0], GV[2]      # the thong crosses
        for x in range(cx - 3, cx + 3):                     # the shirt's neck
            px[0][x] = SL[1]
        for y in range(4, h - 1, 3):
            px[y][2], px[y][w - 3] = CU[1], CU[2]
            px[y - 1][2] = CU[0]
    if face == 'back':                                      # a seam down the back
        for y in range(h):
            if y % 2 == 0:
                px[y][w // 2] = LE[3]
    if face in ('left', 'right'):                           # laced at the sides too
        for y in range(2, h - 1, 3):
            px[y][w // 2] = GV[1]
    return px


def waist(face, w, h):
    px = leather(2)(face, w, h)
    if face == 'front':
        for y in range(h):
            px[y][w // 2] = LE[3]
    return px


def mail(face, w, h):
    """A hem of mail below the jerkin: rows of rings, each row set off from the last, a row of copper at the edge."""
    if face == 'top':
        return grid(w, h, IR[3])
    if face == 'bottom':
        return [[IR[2] if (x + y) % 2 else CLEAR for x in range(w)] for y in range(h)]
    hi, mid, lo = (ST[1], ST[2], IR[2]) if lit(face) else (ST[2], IR[1], IR[3])
    px = []
    for y in range(h):
        row = []
        for x in range(w):
            k = (x + (y // 2) % 2) % 2
            row.append(hi if k == 0 and y % 2 == 0 else mid if k == 0 or y % 2 == 0 else lo)
        px.append(row)
    for x in range(w):
        px[h - 2][x] = CU[1] if x % 2 == 0 and lit(face) else CU[2]
        if x % 2 == 1:
            px[h - 1][x] = CLEAR
        else:
            px[h - 1][x] = IR[2]
    return px


def belt(face, w, h):
    if face in ('top', 'bottom'):
        return grid(w, h, GV[2])
    px = grid(w, h, GV[1] if lit(face) else GV[2])
    for x in range(w):
        px[0][x] = GV[0] if lit(face) else GV[1]
        px[h - 1][x] = GV[3]
        if x % 3 == 1:
            px[h // 2][x] = CU[1] if lit(face) else CU[2]       # rivets
    return px


ANVIL = [
    "#######.",
    ".######o",
    "...##...",
    "..####..",
    ".######.",
]


def buckle(face, w, h):
    """The buckle, an anvil he cast himself."""
    if face != 'front':
        return metal(IR)(face, w, h)
    px = grid(w, h, CLEAR)
    for y, row in enumerate(ANVIL):
        for x, ch in enumerate(row):
            if ch != '.':
                px[y][x] = IR[0] if y == 0 or x == 0 else IR[1] if x < 5 else IR[2]
    px[0][1], px[0][2] = ST[1], ST[0]
    return px


def pouch(face, w, h):
    px = kit.cloth(face, w, h, GV, 22)
    if face == 'front':
        for x in range(w):
            px[1][x] = GV[3]
        px[2][w // 2] = CU[1]
    return px


def sleeve(face, w, h):
    """The shirt's sleeve: slate wool, darned at the elbow."""
    px = kit.cloth(face, w, h, SL, 5)
    if face == 'back':
        for y in range(h - 5, h - 1):
            for x in range(2, w - 2):
                if (x + y) % 3 == 0:
                    px[y][x] = SL[3]
    return px


def forearm(face, w, h):
    """Bare from the rolled sleeve to the glove: a strong arm, hair on it, an old burn."""
    if face == 'top':
        return grid(w, h, SL[1])
    if face == 'bottom':                                    # the fist
        return [[GV[2] if y in (0, h - 1) or x % 2 == 0 else GV[1] for x in range(w)] for y in range(h)]
    px = grid(w, h, S[1] if lit(face) else S[2])
    for y in range(h):
        px[y][0] = S[0] if lit(face) else S[1]
        px[y][w - 1] = S[2] if lit(face) else S[3]
        for x in range(w):
            if rnd(x, y, 7, 6) == 0 and y < h - 7:
                px[y][x] = tone(px[y][x], 0.86)            # hair
    if face == 'front':
        px[6][2], px[6][3], px[7][3] = rgb('#d79a84'), rgb('#e6ac96'), rgb('#d79a84')
    for y in range(h - 7, h):                               # the glove
        for x in range(w):
            px[y][x] = GV[1] if lit(face) else GV[2]
        px[y][0] = GV[0] if lit(face) else GV[1]
        px[y][w - 1] = GV[2] if lit(face) else GV[3]
    for x in range(w):
        px[h - 1][x] = GV[2] if lit(face) else GV[3]
        if face == 'front' and x % 2 == 1:
            px[h - 2][x] = GV[3]                            # fingers
    return px


def roll(face, w, h):
    """The sleeve rolled up thick above the elbow."""
    px = kit.cloth(face, w, h, SL, 6)
    if face not in ('top', 'bottom'):
        for x in range(w):
            px[h // 2][x] = SL[2] if lit(face) else SL[3]
    return px


def cuff(face, w, h):
    """The glove's cuff, flared, with a strap."""
    px = kit.cloth(face, w, h, GV, 7)
    if face in ('top', 'bottom'):
        return grid(w, h, GV[3])
    for x in range(w):
        px[h - 2][x] = GV[3]
    if face in ('front', 'right'):
        px[h - 2][w // 2], px[h - 2][w // 2 + 1] = IR[0], IR[1]
    soot(px, 9, 2)
    return px


def thigh(face, w, h):
    px = kit.cloth(face, w, h, TR, 8)
    if face == 'front':
        soot(px, 4, 3)
    return px


def shin(face, w, h):
    """Wool wound with leather straps that cross."""
    px = kit.cloth(face, w, h, TR, 9)
    if face in ('top', 'bottom'):
        return px
    for y in range(h):
        for x in range(w):
            if (x + y) % 6 == 0 or (x - y) % 6 == 0:
                px[y][x] = GV[1] if lit(face) else GV[2]
    return px


def boot(face, w, h):
    px = kit.cloth(face, w, h, GV, 10)
    if face in ('top', 'bottom'):
        return grid(w, h, GV[3] if face == 'bottom' else GV[2])
    for x in range(w):
        px[0][x] = GV[0] if lit(face) else GV[1]           # the turned-down top
        px[1][x] = GV[2] if lit(face) else GV[3]
        px[h - 1][x] = IR[3]
    if face in ('front', 'right', 'left'):
        px[3][w // 2], px[3][w // 2 - 1] = IR[0], IR[1]    # a buckle
    return px


def toe(face, w, h):
    px = kit.cloth(face, w, h, GV, 11)
    if face == 'bottom':
        return grid(w, h, IR[3])
    if face == 'top':
        for y in range(h):
            for x in range(w):
                if y >= h - 2:
                    px[y][x] = IR[1]                       # the iron cap
        return px
    for x in range(w):
        px[h - 1][x] = IR[3]
        if face == 'front':
            px[0][x] = IR[0] if x % 3 else ST[1]
            if h > 2:
                px[1][x] = IR[1]
    return px


def bear(seed=0):
    """The bear's fur: long locks that run down, each its own shade, lighter at the tips where the light catches them."""
    def paint(face, w, h):
        if face == 'bottom':
            return grid(w, h, BR[3])
        shades = BR if lit(face) else [BR[1], BR[2], BR[3], BR[3]]
        px = []
        for y in range(h):
            row = []
            for x in range(w):
                lock = rnd(x // 2, 0, seed, 3)
                k = (lock + (1 if x % 2 else 0) + ((y + lock * 2) // 4) % 2) % 3
                c = (shades[0], shades[1], shades[2])[k] if face != 'top' else (shades[0], shades[1], shades[1])[k]
                if face != 'top' and (y + rnd(x, 1, seed, 5)) % 6 == 0:
                    c = shades[2]
                row.append(c)
            px.append(row)
        if face != 'top':
            for x in range(w):                              # tips hang ragged over the edge below
                k = (x * 5 + seed) % 7
                px[h - 1][x] = shades[0] if k < 2 else shades[2] if k < 5 else shades[3]
                if k in (1, 4) and h > 4:
                    px[h - 1][x] = CLEAR
        return px
    return paint


def pelt(face, w, h):
    """The bear's skin down his back, ragged at its end, the dark stripe of its spine down the middle."""
    px = bear(3)(face, w, h)
    if face not in ('top', 'bottom'):
        for x in range(w):
            k = (x * 5 + 3) % 7
            for y in range(h - 1 - k % 3, h):
                px[y][x] = CLEAR
    if face == 'back':
        for y in range(h - 3):
            px[y][w // 2 - 1], px[y][w // 2] = BR[2], BR[3] if y % 3 else BR[2]
    return px


def plate(face, w, h):
    """The shoulder plate: polished steel with a rolled edge and copper rivets."""
    if face == 'bottom':
        return grid(w, h, IR[3])
    if face == 'top':
        px = grid(w, h, ST[1])
        for y in range(h):
            for x in range(w):
                if x < 2:
                    px[y][x] = ST[0]
                elif x > w - 3:
                    px[y][x] = ST[2]
        px[h // 2][w // 2] = CU[1]
        return px
    px = grid(w, h, ST[1] if lit(face) else ST[2])
    for y in range(h):
        px[y][0] = ST[0] if lit(face) else ST[1]
        px[y][w - 1] = ST[2] if lit(face) else ST[3]
    for x in range(w):
        px[h - 1][x] = ST[3]
        px[h - 2][x] = ST[0] if lit(face) else ST[2]       # the rolled edge
        if x % 4 == 2:
            px[1][x] = CU[1] if lit(face) else CU[2]
    if face == 'left':                                      # a dent from a blow he took in a test
        px[2][w // 2], px[3][w // 2 + 1] = ST[3], ST[0]
    return px


# the face, as you look at him; the nose, the moustache and the beard stand before it as boxes of their own
FACE = [
    "cbaaaaaaaaaaaabc",
    "cbaaaaaaaaoaaabc",
    "cbaabbbbbbbbaabc",
    "cbaaaaaaaaaaaabc",
    "cQQQQbbaabbQQQQc",
    "cbbQQQQbbQQQQbbc",
    "cbKKKKbaabKKKKbc",
    "cbWDDWbaabWDDWbc",
    "cbwEewbaabwEewbc",
    "cbbccbbaabbccbbc",
    "cppbbbbaabbbbppc",
    "crbbgRRRRRRgbbrc",
    "crRRRrRRRRrRRRrc",
    "cRRRrMMMMMMrRRRc",
    "yRRRRRLLLLRRRRRy",
    "yRRrRRRRRRRRrRRy",
]
# what can lie over the eyes and brows (columns 1 to 14, rows 4 to 9) and over the mouth (columns 4 to 11, rows 12 to 14)
EYES = {
    "eyes_shut": ["QQQQbbaabbQQQQ", "bbQQQQbbQQQQbb", "bbbbbbaabbbbbb", "bccccbaabccccb", "bKKKKbaabKKKKb", "bbccbbaabbccbb"],
    "eyes_happy": ["bQQQQQaaQQQQQb", "bbbbbbbbbbbbbb", "bbKKbbaabbKKbb", "bKbbKbaabKbbKb", "bbbbbbaabbbbbb", "bpbbbbaabbbbpb"],
    "eyes_half": ["QQQQbbaabbQQQQ", "bbQQQQbbQQQQbb", "bbbbbbaabbbbbb", "bKKKKbaabKKKKb", "bwEewbaabwEewb", "bbccbbaabbccbb"],
    "eyes_wide": ["QQQQQbaabQQQQQ", "bbbbbbaabbbbbb", "bKKKKbaabKKKKb", "bWDDWbaabWDDWb", "bWEeWbaabWEeWb", "bwWWwbaabwWWwb"],
    "eyes_left": ["QQQQbbaabbQQQQ", "bbQQQQbbQQQQbb", "bKKKKbaabKKKKb", "bDDWWbaabDDWWb", "bEeWwbaabEeWwb", "bbccbbaabbccbb"],
    "eyes_right": ["QQQQbbaabbQQQQ", "bbQQQQbbQQQQbb", "bKKKKbaabKKKKb", "bWWDDbaabWWDDb", "bwWEebaabwWEeb", "bbccbbaabbccbb"],
}
MOUTHS = {
    "mouth_open": ["RRRRRRRR", "rMMMMMMr", "RLMllMLR"],
    "mouth_wide": ["RMTTTTMR", "rMMMMMMr", "RLMllMLR"],
    "mouth_o": ["RRRRRRRR", "RRrMMrRR", "RRLMMLRR"],
    "mouth_grin": ["MRRRRRRM", "LTTTTTTL", "RLLLLLLR"],
    "mouth_pout": ["RRRRRRRR", "RRrMMrRR", "RRRLLRRR"],
    "mouth_chew": ["RRRRRRRg", "RRrMMMMR", "RRRLLLRR"],         # shut, a cheek full, to one side
    "mouth_chew2": ["gRRRRRRR", "RMMMMrRR", "RRLLLRRR"],        # and to the other
    "mouth_smile": ["MRRRRRRM", "RMMMMMMR", "RRLLLLRR"],
}
MOUSTACHE = [
    "..gRRRRRRg..",
    "grRRRRRRRRrg",
]
NOSE = [
    "abbc",
    "abbc",
    "bppc",
    "dccd",
]


def head(face, w, h):
    if face == 'front':
        return parse(FACE, KEY)
    if face == 'bottom':
        return grid(w, h, BE[2])
    if face == 'top':                                       # bald, a shine on the crown and the forge's soot
        px = grid(w, h, S[0])
        for y in range(h):
            for x in range(w):
                if x == 0 or y == 0 or x == w - 1 or y == h - 1:
                    px[y][x] = S[1]
        px[h // 2 - 3][w // 2 + 2], px[h // 2 - 3][w // 2 + 3], px[h // 2 - 2][w // 2 + 2] = rgb('#fff1e0'), rgb('#fff1e0'), rgb('#fde0c6')
        soot(px, 12, 3, 0.85)
        return px
    shade = S[1] if lit(face) else S[2]
    px = grid(w, h, shade)
    for x in range(w):
        px[0][x] = S[0] if lit(face) else S[1]
    if face in ('left', 'right'):
        front = (lambda i: i) if face == 'left' else (lambda i: w - 1 - i)
        ex = w // 2                                         # the ear
        for y in range(7, 11):
            px[y][front(ex)] = S[2] if lit(face) else S[3]
            px[y][front(ex + 1)] = S[3] if 7 < y < 10 else S[2]
        px[7][front(ex)] = S[0] if lit(face) else S[1]
        for y in range(9, h):                               # the beard grows up the jaw to the ear
            for i in range(0, 5 if y < 12 else 9 if y < 14 else w):
                px[y][front(i)] = hair_at(i, y, lit(face))
    if face in ('left', 'right', 'back'):                  # what is left of his hair: a ring of copper stubble round the back of the head
        for y in range(6, 12):
            for x in range(w):
                i = x if face == 'left' else w - 1 - x
                if face != 'back' and (i < 11 or i < 13 and y < 8):
                    continue
                if y == 6 and (x * 3) % 4 == 0:
                    continue                                # a ragged upper edge
                px[y][x] = tone(BE[2], (0.95 if (x + y) % 2 else 0.85) * (1 if lit(face) else 0.85))
    if face == 'back':                                      # the folds of a thick neck
        for x in range(2, w - 2):
            px[h - 2][x] = S[2] if x % 5 else shade
            px[h - 4][x] = S[2] if x % 4 else shade
    return px


def nose(face, w, h):
    if face == 'front':
        return parse(NOSE, KEY)
    if face == 'bottom':
        return [[S[3] if x in (0, w - 1) else S[2] for x in range(w)] for _ in range(h)]
    px = grid(w, h, S[1] if lit(face) else S[2])
    for x in range(w):
        px[h - 1][x] = S[2] if lit(face) else S[3]
    return px


def moustache(face, w, h):
    if face == 'front':
        return parse(MOUSTACHE, KEY)
    if face == 'back':
        return grid(w, h, CLEAR)
    if face == 'bottom':
        return [[BE[3] if x < 2 or x >= w - 2 else CLEAR for x in range(w)] for _ in range(h)]
    return grid(w, h, BE[1] if lit(face) else BE[2])


def hair_at(x, y, lit_=True):
    """The beard's copper in strands that run down and shift a little every few rows."""
    k = (x + y // 4) % 3
    c = (BE[0] if y % 4 < 2 else BE[1]) if k == 0 else BE[2] if k == 2 else BE[1]
    if not lit_:
        c = BE[1] if c == BE[0] else BE[2] if c == BE[1] else BE[3]
    return c


def beard(face, w, h):
    """The beard below the chin: thick, in strands that run down, darker in the middle where the braids begin."""
    if face == 'top':
        return grid(w, h, BE[2])
    px = []
    for y in range(h):
        row = []
        for x in range(w):
            row.append(hair_at(x, y, lit(face)))
        px.append(row)
    if face == 'front':
        for y in range(h - 2, h):
            for x in range(w):
                if x < 2 + (y - h + 2) or x >= w - 2 - (y - h + 2):
                    px[y][x] = CLEAR                        # its lower corners rounded off
        px[0][w // 2 - 1], px[0][w // 2] = BE[2], BE[2]
    if face == 'bottom':
        return grid(w, h, BE[3])
    return px


def braid(face, w, h):
    """One of two braids, an iron ring near its end."""
    if face in ('top', 'bottom'):
        return grid(w, h, BE[2])
    px = []
    for y in range(h):
        row = []
        for x in range(w):
            k = (abs(x - (w - 1) / 2) + y) % 3
            c = BE[0] if k < 1 else BE[1] if k < 2 else BE[2]
            if not lit(face):
                c = BE[1] if c == BE[0] else BE[2] if c == BE[1] else BE[3]
            row.append(c)
        px.append(row)
    for x in range(w):
        px[h - 4][x] = IR[0] if lit(face) else IR[1]
        px[h - 3][x] = IR[1] if lit(face) else IR[2]
    for x in range(w):
        if x % 2 == 1:
            px[h - 1][x] = CLEAR
    return px


def handle(face, w, h):
    """Ash, darkened where his hands have held it, bound in leather at the grip."""
    if face in ('top', 'bottom'):
        return grid(w, h, WD[2])
    px = grid(w, h, WD[1] if lit(face) else WD[2])
    for y in range(h):
        px[y][0] = WD[0] if lit(face) else WD[1]
        px[y][w - 1] = WD[2] if lit(face) else WD[3]
        if (y * 5) % 13 == 3:
            px[y][w // 2] = WD[3]
    for y in range(2, 11):                                  # the grip
        for x in range(w):
            px[y][x] = GV[1] if y % 2 else GV[2]
    return px


def sledge(face, w, h):
    """The sledge's head: black iron, forged square with chamfered corners."""
    px = grid(w, h, IR[1] if lit(face) else IR[2])
    for y in range(h):
        px[y][0] = IR[0] if lit(face) else IR[1]
        px[y][w - 1] = IR[2] if lit(face) else IR[3]
    for x in range(w):
        px[0][x] = IR[0] if lit(face) else IR[1]
        px[h - 1][x] = IR[3]
    soot(px, 30 + len(face), 3, 0.82)
    if face in ('left', 'right'):                           # where it has been struck it shows bright, and heat runs back from the faces
        for y in range(1, h - 1):
            for x in (1, w - 2):
                px[y][x] = HOT[3] if y % 2 else tone(HOT[3], 0.8)
    return px


def hot_face(face, w, h):
    """A striking face, still glowing from the last blow."""
    def at(x, y):
        d = max(abs(x - (w - 1) / 2), abs(y - (h - 1) / 2)) / (w / 2)
        return HOT[1] if d < 0.35 else HOT[2] if d < 0.75 else HOT[3]
    return [[at(x, y) for x in range(w)] for y in range(h)]


def collar(face, w, h):
    return metal(IR)(face, w, h)


def tong(face, w, h):
    px = metal(IR)(face, w, h)
    if face not in ('top', 'bottom'):
        for y in range(h):
            if y > h - 4:
                px[y][0] = HOT[3]                           # the jaws have been in the fire too
    return px


def blade(face, w, h):
    """A sword's blank fresh from the fire: dark at the tang in the tongs, orange where it cools, white towards its point."""
    if face == 'top':
        return grid(w, h, IR[2])
    if face == 'bottom':
        return grid(w, h, HOT[0])
    px = []
    for y in range(h):
        k = y / max(1, h - 1)
        c = IR[2] if k < 0.12 else HOT[3] if k < 0.3 else HOT[2] if k < 0.6 else HOT[1] if k < 0.85 else HOT[0]
        row = [c] * w
        if w > 2 and k >= 0.12:
            row[0] = tone(c, 0.88)
            row[w // 2] = tone(c, 1.1)
        px.append(row)
    if w > 2:
        for y in range(h - 3, h):                           # the point
            for x in range(w):
                if abs(x - (w - 1) / 2) > (h - 1 - y) * 0.75 + 0.3:
                    px[y][x] = CLEAR
    return px


def hammer_small(face, w, h):
    return metal(IR)(face, w, h)


# ------------------------------------------------------------------------------------------
# the figure

BODY = Body("male", "broad", height=4)
HEAD = BODY.head(head)

FIGURE = Figure(
    "smith", BODY,
    bones=[     # name, parent, joint from the parent's joint, rotation at rest
        ("braids", "head", (0, -2.5, -3.6), (6, 0, 0)),
        ("sledge", "fore_r", (0, -6.25, 0), None),
        ("tongs", "fore_l", (0, -6.25, -0.5), None),
    ],
    parts=[     # box(bone, name, low corner from the bone's joint, size, painter)
        BODY.legs(thigh, shin),
        BODY.over("shin", "boot", boot, out=0.45, rows=(3, 7.5)),
        pair("shin", "toe", (-2.7, -7, -3.75), (5.4, 1.75, 1.75), toe),
        box("skirt", "mail", (-5, -4.5, -3), (10, 5.5, 6), mail),
        BODY.torso(torso),
        BODY.waist(waist),
        BODY.over("waist", "belt", belt, out=(0.4, 0.6), rows=(0, 2.25)),
        box("body", "buckle", (-2, 2.75, -3.4), (4, 2.5, 0.3), buckle),
        box("body", "pouch", (-4.5, 0.25, -3.6), (2.5, 2.75, 1.25), pouch),
        box("body", "hammer_haft", (4.65, -3.5, -1.5), (0.75, 6, 0.75), handle),
        box("body", "hammer_head", (4.4, -4.25, -2.75), (1.25, 1.25, 3.25), hammer_small),
        BODY.over("torso", "mantle", bear(1), out=(1, 1.25), rows=(-1.5, 3)),
        box("cape", "pelt", (-4.5, -9, 0.25), (9, 9.5, 1.25), pelt),
        HEAD,
        box("head", "nose", (-1, 2.5, -5.1), (2, 2, 1.1), nose),
        box("head", "moustache", (-3, 2, -4.7), (6, 1, 0.7), moustache),
        box("head", "beard", (-4.25, -2.75, -4.8), (8.5, 3.25, 2.5), beard),
        box("braids", "braid_r", (-2.75, -5.5, -0.8), (1.75, 5.5, 1.5), braid),
        box("braids", "braid_l", (1, -5.5, -0.8), (1.75, 5.5, 1.5), braid),
        BODY.arms(sleeve, forearm),
        BODY.over("arm", "shoulder", bear(2), out=((0.75, 0), 0.6), rows=(-0.5, 2.5)),
        BODY.over("fore", "roll", roll, out=0.45, rows=(0, 1.5)),
        BODY.over("fore", "cuff", cuff, out=0.45, rows=(3.5, 5)),
        box("arm_l", "plate", (-1.75, -1.75, -2.85), (5, 3.5, 5.7), plate),
        box("arm_l", "plate_low", (-0.5, -3.25, -2.6), (4.25, 1.75, 5.2), plate),
        # the sledge on his shoulder
        box("sledge", "sledge_haft", (-0.6, -4, -0.6), (1.2, 16, 1.2), handle),
        box("sledge", "sledge_collar", (-0.85, 9.75, -0.85), (1.7, 1, 1.7), collar),
        box("sledge", "sledge_head", (-1.9, 10.75, -4), (3.8, 3.8, 8), sledge),
        box("sledge", "sledge_face_a", (-1.6, 11.05, -4.2), (3.2, 3.2, 0.2), hot_face, glow=1),
        box("sledge", "sledge_face_b", (-1.6, 11.05, 4), (3.2, 3.2, 0.2), hot_face, glow=1),
        # the tongs in his left hand and what they hold
        box("tongs", "tong_a", (-0.75, -6, -0.25), (0.5, 8, 0.5), tong),
        box("tongs", "tong_b", (0.25, -6, -0.25), (0.5, 8, 0.5), tong),
        box("tongs", "tong_pin", (-1, -1, -0.4), (2, 0.75, 0.8), metal(CU)),
        box("tongs", "blade", (-1, -12.5, -0.2), (2, 7.5, 0.4), blade, glow=1),
        face(HEAD, FACE, KEY, EYES, MOUTHS, eyes_at=(1, 4), mouth_at=(4, 12)),
    ],
    sway={
        "braids": {"x": (0, 2, 1.9, 0.6), "z": (0, 1.5, 1.3, 0)},
        "cape": {"x": (-3, 1.5, 1.9, 0.2)},
        "skirt": {"z": (0, 0.8, 1.9, 0.4)},
    },
    upright={
        "sledge": (-50, 0, -6),                # the sledge lies on his shoulder whatever the arm under it does
        "tongs": (-38, 0, 6),                  # the blade points down and forward, away from his leg
    },
)
