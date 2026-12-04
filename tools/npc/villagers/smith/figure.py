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
BR = ramp('#d2a670', '#8f6443', '#6b4731', '#4a3023', '#2f1e16')       # the bear's fur, from the light ends of its locks to their roots
GV = ramp('#9a6a44', '#774e30', '#573822', '#3a2516')       # belt and boots: brown leather
GL = ramp('#8a6656', '#654638', '#472f26', '#2c1d18')       # the gloves: heavy leather, darkened by the fire, so a fist reads apart from the ash haft in it
TR = ramp('#6c6660', '#514c47', '#3b3733', '#282522')       # trousers, a charcoal wool
ST = ramp('#eef1f5', '#b9c0ca', '#848c98', '#565d68')       # steel, bright from the polish
IR = ramp('#7a7c84', '#55585f', '#3b3d43', '#25272b')       # black iron
CU = ramp('#ffd07a', '#e39a3c', '#b4692a', '#7c4419')       # copper rings and rivets
WD = ramp('#b48a5c', '#8c6640', '#66482c', '#43301d')       # the sledge's ash handle
HOT = ramp('#fff8d0', '#ffd659', '#ff8f24', '#d2421a')      # iron that has just left the fire
BE = ramp('#f39a52', '#d26f30', '#a64e1f', '#6f3113')       # the beard's copper
S = ramp('#f6caa4', '#e3a982', '#c58764', '#9c6449')        # skin, weathered and warm from the forge
BN = rgb('#eadfc8')                                         # the bear's claws
STUBBLE = ramp('#cf8a5c', '#b0704a', '#8e5638')             # what is left of his hair, shorn to a copper shadow on the skin
BURN = ramp('#f4cbb0', '#dea183', '#b97a5e')                # an old burn, healed shiny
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


RINGS = ["dlhd", "mxxm", "dmmd"]                            # one row of links: the upper round of each catches the light, its hole is dark


def mail(face, w, h):
    """A hem of mail below the jerkin: rows of links, each row set off from the last by half a link, in the jerkin's
    shadow at the top and lighter lower down, a row of copper at the edge. It is iron, dark under the leather: bright
    steel links read as the brightest stripes on him."""
    if face == 'top':
        return grid(w, h, IR[3])
    if face == 'bottom':
        return [[IR[2] if (x + y) % 2 else CLEAR for x in range(w)] for y in range(h)]
    key = {'h': ST[2], 'l': IR[0], 'm': IR[1], 'd': IR[2], 'x': IR[3]}
    if not lit(face):
        key = {'h': IR[0], 'l': IR[1], 'm': IR[2], 'd': IR[3], 'x': IR[3]}
    px = [[key[RINGS[y % 3][(x + (y // 3) * 2) % 4]] for x in range(w)] for y in range(h)]
    for y in range(h):
        k = 0.7 + 0.3 * min(1.0, y / (h * 0.6))
        px[y] = [tone(c, k) for c in px[y]]
    for x in range(w):
        px[h - 2][x] = CU[2] if x % 2 == 0 and lit(face) else CU[3]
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
    """Bare from the rolled sleeve to the glove: a strong arm, hair on it, an old burn. The fist shows its gloved
    fingers curled, so it reads as a hand round whatever it holds."""
    if face == 'top':
        return grid(w, h, SL[1])
    if face == 'bottom':                                    # the curled fingers seen end on, four side by side, the thumb over the first
        out = []
        for y in range(h):
            row = []
            for x in range(w):
                c = (GL[0] if 0 < x < w - 2 else GL[1]) if y % 2 == 0 else GL[2]     # a finger rounds from its light top to its shadow
                if x in (0, w - 1):
                    c = GL[2] if x == 0 else GL[3]                                   # its tip, tucked in
                if y % 2 == 1 and x == w - 2:
                    c = GL[3]
                row.append(c)
            out.append(row)
        for y in range(2, h):
            out[y][w - 1] = GL[3]
        for x in range(1, min(w - 1, 5)):                   # the thumb, laid across the first finger
            out[0][x] = GL[1]
            out[1][x] = GL[0] if x < 4 else GL[1]
        out[2][1], out[2][2] = GL[3], GL[3]
        return out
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
            px[y][x] = GL[1] if lit(face) else GL[2]
        px[y][0] = GL[0] if lit(face) else GL[1]
        px[y][w - 1] = GL[2] if lit(face) else GL[3]
    for x in range(w):                                      # the knuckles, and the fingers below them
        px[h - 3][x] = (GL[0] if x % 2 == 0 else GL[1]) if lit(face) else GL[2]
        px[h - 2][x] = (GL[1] if lit(face) else GL[2]) if x % 2 == 0 or face in ('left', 'right') else GL[3]
        px[h - 1][x] = GL[2] if lit(face) else GL[3]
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
    px = kit.cloth(face, w, h, GL, 7)
    if face in ('top', 'bottom'):
        return grid(w, h, GL[3])
    for x in range(w):
        px[h - 2][x] = GL[3]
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


def tufts(w, layer, seed):
    """The tufts of one layer of fur along its lower edge, column by column: how far each column hangs below the edge,
    and how far the tuft it belongs to hangs at its middle. Tufts are three to five wide and pointed."""
    out, i = [], 0
    while len(out) < w + 10:
        width, deep = 3 + rnd(i, layer, seed, 3), 1 + rnd(i, layer, seed + 1, 3)
        out += [(max(0, deep - abs(2 * u - (width - 1)) // 2), deep) for u in range(width)]
        i += 1
    s = rnd(layer, 1, seed, 3)
    return out[s:s + w]


def bear(seed, tier=6, hem=True):
    """The bear's fur, in layers: each hangs its pointed tufts over the shadow they cast on the next, and is deep at its
    roots and lighter towards its ends; the middle of a long tuft catches the light, and a lock two pixels wide lies
    deeper here and there. Light and dark scattered pixel by pixel read as noise at any distance; layers and clusters
    read as fur."""
    def paint(face, w, h):
        if face == 'bottom':
            return grid(w, h, BR[4])
        off = 0 if lit(face) else 1
        if face == 'top':                                   # seen from above: the ends of the locks, a deeper lock here and there
            return [[BR[2] if rnd(x // 2, y // 2, seed, 5) == 0 else BR[1] for x in range(w)] for y in range(h)]
        tips = [tufts(w, r, seed) for r in range(h // tier + 1)]
        px = []
        for y in range(h):
            row = []
            for x in range(w):
                r, v = divmod(y, tier)
                k = None
                if r:
                    t, deep = tips[r - 1][x]
                    if v < t:
                        k = 0 if t == deep >= 2 and v == t - 2 else 1      # a tuft of the layer above
                    elif v == t:
                        k = 3                                   # the shadow it casts
                if k is None:
                    k = 2 if v < tier / 2 else 1
                    if v <= tier / 2 and rnd(x // 2, (y + rnd(x // 2, r, seed + 3, 3)) // 3, seed + 2, 6) == 0:
                        k += 1
                row.append(BR[min(4, k + off)])
            px.append(row)
        if hem:                                             # the last layer's tufts hang free
            last = tufts(w, 99, seed)
            for x in range(w):
                for i in range(2 - min(2, last[x][0])):
                    px[h - 1 - i][x] = CLEAR
        return px
    return paint


def pelt(face, w, h):
    """The bear's skin down his back: its fur in layers, the darker stripe of its spine down the middle, the raw side
    of the hide towards him."""
    if face == 'front':
        return kit.cloth(face, w, h, ramp('#b08a6c', '#97735a', '#7a5c47', '#5a4334'), 31)
    if face == 'top':                                       # where it folds over his shoulders, under the mantle
        return grid(w, h, BR[3])
    px = bear(3, tier=7)(face, w, h)
    if face == 'back':
        for y in range(h - 3):
            for x in (w // 2 - 1, w // 2):
                if px[y][x] in BR[:3]:
                    px[y][x] = BR[BR.index(px[y][x]) + 1]
    return px


def ruff(face, w, h):
    """The bear's thick neck fur, standing up behind his head where the skin is tied on."""
    if face == 'top':
        return [[BR[2] if rnd(x, y, 8, 3) == 0 else BR[1] for x in range(w)] for y in range(h)]
    px = bear(8, tier=4, hem=False)(face, w, h)
    if face in ('front', 'back', 'left', 'right'):         # the locks stand up: their ends ragged against the sky
        for x in range(w):
            if rnd(x, 1, 8, 3) == 0:
                px[0][x] = CLEAR
    return px


def hind_paw(face, w, h):
    """One of the bear's hind paws, left on the skin at its lower corners: fur, and claws."""
    px = bear(7, tier=4, hem=False)(face, w, h)
    if face in ('front', 'back', 'left', 'right'):
        for x in range(w):
            px[h - 1][x] = BN if x % 2 == (0 if face in ('back', 'right') else 1) else BR[4]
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
    # the sides and the back are painted round: light where the skull turns up to the crown, deeper where it turns
    # away to the back and under the jaw; what is left of his hair is a ring of copper stubble from ear to ear
    sk = S if lit(face) else [S[1], S[2], S[3], S[3]]
    hair, thin = (STUBBLE[0], STUBBLE[1]) if lit(face) else (STUBBLE[1], STUBBLE[2])
    px = grid(w, h, sk[1])
    if face in ('left', 'right'):
        at = (lambda i: i) if face == 'left' else (lambda i: w - 1 - i)     # columns counted from the face's front edge
        for y in range(h):
            for i in range(w):
                c = sk[0] if y < 2 or (y < 4 and 2 < i < 11) else sk[2] if i > 12 or (y > 11 and i > 5) else sk[1]
                if y == 0 and i > 13:
                    c = sk[1]
                px[y][at(i)] = c
        for y in range(6, 13):                              # stubble behind the ear and over it to the sideburn
            for i in range(6, w):
                if (i < 10 and y > 7) or (i < 8 and y < 7):
                    continue
                edge = y == 6 or i in (6, 7)
                if not edge or rnd(i, y, 4, 2):
                    px[y][at(i)] = thin if edge or rnd(i, y, 9, 6) == 0 else hair
        for y in range(7, 12):                              # the shadow behind the ear
            px[y][at(10)] = tone(px[y][at(10)], 0.78)
    if face == 'back':
        for y in range(h):
            for x in range(w):
                d = min(x, w - 1 - x)                       # the skull's round: light high in the middle, deep at its sides and low down
                px[y][x] = sk[0] if (y < 2 and 1 < d) or (y < 4 and 4 < d) else sk[2] if d < 2 or y > 5 else sk[1]
        for y in range(5, h):                               # the stubble, its upper edge curving down towards the ears
            for x in range(w):
                d = min(x, w - 1 - x)
                top = 5 + (2 if d < 2 else 1 if d < 4 else 0)
                if y > top or (y == top and rnd(x, y, 5, 2)):
                    px[y][x] = thin if y == top or rnd(x // 2, y // 2, 9, 5) == 0 else hair
        for x, y in ((4, 3), (5, 3), (5, 4)):
            px[y][x] = BURN[0] if (x, y) == (4, 3) else BURN[1]     # an old burn from the forge, healed shiny
        for x, y in ((3, 3), (4, 4), (6, 4)):
            px[y][x] = BURN[2]
        for x in range(3, w - 3):                           # the skull turns under towards the nape: a soft shadow above the stubble
            px[4][x] = tone(px[4][x], 0.95)
        for x, y in ((10, 1), (11, 1), (11, 2), (12, 2), (9, 4), (10, 4)):
            px[y][x] = tone(px[y][x], 0.8)                  # soot where he wiped his brow with the back of his glove
    return px


def ear(face, w, h):
    """An ear that stands out from his head, red at its rim from the heat of the forge."""
    sk = S if lit(face) or face == 'top' else [S[1], S[2], S[3], S[3]]
    if face in ('left', 'right'):                           # its outer side: the rim round a deep hollow
        px = grid(w, h, sk[1])
        for y in range(h):
            for x in range(w):
                if 0 < y < h - 1 and 0 < x < w - 1:
                    px[y][x] = sk[3] if y < h - 2 else sk[2]
        px[0][w // 2] = rgb('#e8907a')
        px[1][w // 2] = sk[2]
        return px
    px = grid(w, h, sk[2] if face != 'top' else sk[0])
    if face != 'top':
        px[0] = [sk[1]] * w
    return px


def whiskers(face, w, h):
    """The beard where it grows up his jaw to the ear: high at the ear, falling away to the cheek."""
    if face in ('left', 'right'):
        at = (lambda i: i) if face == 'left' else (lambda i: w - 1 - i)     # from the front edge
        px = [[hair_at(x, y, lit(face)) for x in range(w)] for y in range(h)]
        for i in range(w):
            top = max(0, (w - 1 - i) * 5 // (w - 1) - 1)    # the cheek, bare above a line down to the moustache
            if 0 < top < 3 and rnd(i, 3, 6, 2):
                top += 1                                    # a ragged line, not a ruled one
            for y in range(top):
                px[y][at(i)] = CLEAR
        return px
    if face == 'top':                                       # only where it reaches up to the ear
        return [[BE[1] if y < 3 else CLEAR for x in range(w)] for y in range(h)]
    if face == 'bottom':
        return grid(w, h, BE[3])
    px = [[hair_at(x, y, lit(face)) for x in range(w)] for y in range(h)]
    if face == 'front':
        for y in range(4):
            px[y] = [CLEAR] * w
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
    """The beard's copper in strands that run down and shift a little every few rows, a deep parting between two locks
    here and there."""
    k = (x + y // 4) % 3
    c = (BE[0] if (y + x) % 5 < 2 else BE[1]) if k == 0 else BE[2] if k == 2 else BE[1]
    if k == 2 and (y // 4 + x) % 4 == 0:
        c = BE[3]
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
        for y in range(h - 2, h):
            px[y][0] = HOT[3]                               # the jaws have been in the fire too
    return px


def jaw(face, w, h):
    """A jaw of the tongs, bent round the tang, its inner edge still glowing."""
    px = metal(IR)(face, w, h)
    if face in ('front', 'back'):
        for y in range(h):
            px[y][w // 2] = tone(HOT[3], 0.8)
    return px


def tang(face, w, h):
    """The tang the tongs hold: black from the fire, scale on it."""
    px = metal(IR)(face, w, h)
    for y in range(1, h, 2):
        if face not in ('top', 'bottom'):
            px[y][min(1, w - 1)] = IR[3]
    return px


SCALE = rgb('#5a1a0e')                                      # scale that flakes off the cooling steel


def blade(face, w, h):
    """A sword's blank fresh from the fire: dull red where it left the tongs, orange where it cools, white at its point;
    the bevels catch the light along one edge, the fuller runs dark down its middle."""
    if face == 'top':
        return grid(w, h, IR[2])
    if face == 'bottom':                                    # only the point reaches down
        return [[HOT[0] if x == w // 2 else CLEAR for x in range(w)] for _ in range(h)]

    def heat(k):
        return rgb('#7a2410') if k < 0.14 else HOT[3] if k < 0.36 else HOT[2] if k < 0.6 else HOT[1] if k < 0.84 else HOT[0]
    px = []
    for y in range(h):
        c = heat(y / max(1, h - 1))
        row = [c] * w
        if face in ('front', 'back') and w > 2:
            row[0] = tone(c, 1.18)                          # the bevel
            row[w - 1] = tone(c, 0.78)                      # the other one, turned from the light
            if 1 < y < h - 4:
                row[w // 2] = tone(c, 0.84)                 # the fuller
            if y < h * 0.3 and rnd(y, w, 3, 3) == 0:
                row[1 + rnd(y, 1, 3, w - 2)] = SCALE
        elif face in ('left', 'right'):
            row = [tone(c, 1.1)] * w                        # the edge, thin and hotter
        px.append(row)
    if face in ('front', 'back') and w > 2:
        for y in range(h - 4, h):                           # the point
            for x in range(w):
                if abs(x - (w - 1) / 2) > (h - 1 - y) * 0.6 + 0.3:
                    px[y][x] = CLEAR
    if face in ('left', 'right'):
        for y in range(h - 2, h):
            px[y] = [CLEAR] * w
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
        BODY.over("torso", "mantle", bear(1), out=(1, 1.5), rows=(-0.25, 3.5)),
        box("body", "ruff", (-5, 14.5, 3), (10, 4, 2.25), ruff),                # behind his neck, half a unit above it
        box("cape", "pelt", (-4.5, -9, 0.25), (9, 9.5, 1.25), pelt),
        box("cape", "hind_paw_r", (-5, -11.5, 0.4), (2, 3, 1.25), hind_paw),
        box("cape", "hind_paw_l", (3, -11.5, 0.4), (2, 3, 1.25), hind_paw),
        HEAD,
        box("head", "ear_r", (-4.6, 2.25, -0.75), (0.6, 3, 2), ear),
        box("head", "ear_l", (4, 2.25, -0.75), (0.6, 3, 2), ear),
        box("head", "whiskers_r", (-4.5, -0.25, -4.45), (0.6, 5.25, 3.7), whiskers),
        box("head", "whiskers_l", (3.9, -0.25, -4.45), (0.6, 5.25, 3.7), whiskers),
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
        box("tongs", "tong_a", (-0.8, -5.5, -0.3), (0.6, 7.5, 0.6), tong),
        box("tongs", "tong_b", (0.2, -5.5, -0.3), (0.6, 7.5, 0.6), tong),
        box("tongs", "tong_pin", (-1, -1, -0.45), (2, 0.75, 0.9), metal(CU)),
        box("tongs", "jaw_a", (-1.15, -7, -0.45), (0.75, 1.5, 0.9), jaw),
        box("tongs", "jaw_b", (0.4, -7, -0.45), (0.75, 1.5, 0.9), jaw),
        box("tongs", "tang", (-0.4, -7.75, -0.25), (0.8, 2.5, 0.5), tang),
        box("tongs", "blade", (-1.25, -15, -0.4), (2.5, 7.25, 0.8), blade, glow=1),
        face(HEAD, FACE, KEY, EYES, MOUTHS, eyes_at=(1, 4), mouth_at=(4, 12)),
    ],
    sway={
        "braids": {"x": (0, 2, 1.9, 0.6), "z": (0, 1.5, 1.3, 0)},
        "cape": {"x": (-3, 1.5, 1.9, 0.2)},
        "skirt": {"z": (0, 0.8, 1.9, 0.4)},
    },
    upright={
        "sledge": (-50, 0, -6),                # the sledge lies on his shoulder whatever the arm under it does
        "tongs": (-34.4, -32.2, -18.3),        # the blade points down and forward, away from his leg, its flat turned to show from the front and three-quarter
    },
)
