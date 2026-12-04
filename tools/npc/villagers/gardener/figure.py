"""The gardener as data: colours, the painted texture, bones and boxes.

The youngest of the women and the smallest: straw blonde bunches sticking out under a red
bobble hat, freckles, one eyebrow always up. Sage green dungarees with a patched knee over a
cream jumper, red wellies, a straw bee skep strapped to her back and three of its bees never
far from her. On her left hand she shows off her answer to the winter: a seedling in flower
under a glass bell, warmed by a little flame. A trowel is stuck in at her hip. The bones
she adds to the shared ones are the bunches, the bees, the bell and the trowel.
"""
import math

import kit
from body import Body
from kit import CLEAR, Figure, box, face, grid, knit, lit, metal, pair, parse, ramp, rgb, rnd, seam, strands, tone

# ------------------------------------------------------------------------------------------
# colours

SG = ramp('#a6c886', '#82a864', '#628648', '#445e32')       # the dungarees' sage
CM = ramp('#fffaee', '#f0e6d0', '#d6c8aa', '#ac9c80')       # the jumper's cream
HN = ramp('#ffdc78', '#f2b23a', '#cc8a22', '#8e5c14')       # honey: the jumper's band, her mitts, a patch
TM = ramp('#f47a5e', '#dc4c3a', '#ac332c', '#7a2020')       # tomato red: hat and wellies
HY = ramp('#fff4b8', '#f2d47a', '#d2ac52', '#9e7a32')       # hair, straw blonde
SK = ramp('#f8e2a0', '#e2bc66', '#b88e40', '#7e5e26')       # the skep's straw
S = ramp('#ffe8d6', '#f8d2b8', '#e6b294', '#c69072')        # skin, fair, pink with the cold
CL = ramp('#f2946a', '#d0703e', '#a4522a', '#6e341a')       # terracotta
LF = ramp('#9ee66a', '#5cbc3c', '#3a8a2a', '#245a1c')       # leaves
GLASS = ramp('#ffffff', '#dff6ff', '#a8d8ee')
ST = ramp('#eef2f6', '#b6c0cc', '#828e9c', '#545e6c')       # steel: the trowel's blade
WD = ramp('#c89a64', '#a2774a', '#7c5634', '#523820')       # wood
FLAME = ramp('#fffbe0', '#ffd25a', '#ff8a2a')
BK = rgb('#2a2018')                                         # the bees' black
PL = ramp('#e8c890', '#c8a064', '#a07a44', '#6e522c')      # the glove's pale leather
KEY = {
    'a': S[0], 'b': S[1], 'c': S[2], 'd': S[3],
    'g': HY[0], 'H': HY[1], 'h': HY[2], 'j': HY[3],
    'n': rgb('#b08848'), 'K': rgb('#5a3a22'),
    'W': rgb('#ffffff'), 'w': rgb('#dce4dc'), 'G': rgb('#25602f'), 'e': rgb('#4aa858'), 'i': rgb('#c8f4a8'),    # her eyes are leaf green
    'f': rgb('#dc9a72'), 'r': rgb('#fbaaa2'),
    'L': rgb('#c4605c'), 'l': rgb('#f0a0a0'), 'M': rgb('#6a2026'), 'T': rgb('#fffaf4'), '.': CLEAR,
}

# ------------------------------------------------------------------------------------------
# painting


def mix(a, b):
    """The colour half way between two."""
    return tuple((p + q) // 2 for p, q in zip(a, b))


def canvas(seed):
    """The dungarees' cloth: sage canvas with a faint twill."""
    def paint(face, w, h):
        px = kit.cloth(face, w, h, SG, seed)
        if face in ('top', 'bottom'):
            return px
        for y in range(h):
            for x in range(1, w - 1):
                if (x + y) % 4 == 0:
                    px[y][x] = tone(px[y][x], 0.94)
        return px
    return paint


def jumper(seed, band=None):
    """Cream wool in ribs; `band` rows from the top carry a honey zigzag."""
    def paint(face, w, h):
        px = knit(face, w, h, CM, seed=seed)
        if face in ('top', 'bottom') or band is None:
            return px
        for x in range(w):
            for i in range(3):
                on = (i == 1) or (i == 0 and x % 4 == 0) or (i == 2 and x % 4 == 2)
                if on:
                    px[band + i][x] = HN[1] if lit(face) else HN[2]
        return px
    return paint


def torso(face, w, h):
    """The jumper, and over it the dungarees' bib and straps."""
    px = jumper(1)(face, w, h)
    if face == 'front':
        for y in range(5, h):                          # the bib's top edge
            for x in range(2, w - 2):
                px[y][x] = SG[1] if x not in (2, w - 3) else SG[0] if x == 2 else SG[2]
        for x in range(2, w - 2):
            px[5][x] = SG[0]
        for y in range(0, 5):                          # the straps up over her shoulders
            for x in (2, 3, w - 4, w - 3):
                px[y][x] = SG[1] if x in (2, w - 4) else SG[2]
        for x in (2, w - 4):                           # and their buttons
            px[5][x], px[5][x + 1] = HN[0], HN[2]
    if face == 'back':                                 # crossed on her back
        for y in range(h):
            for x in range(w):
                t = y / max(1, h - 1)
                if abs(x - (2 + t * (w - 6))) < 1 or abs(x - (w - 3 - t * (w - 6))) < 1:
                    px[y][x] = SG[2]
    if face == 'top':
        for y in range(h):
            for x in (2, 3, w - 4, w - 3):
                px[y][x] = SG[1]
    return px


def chest(face, w, h):
    """The bib over her chest, its pocket stuffed with seed packets."""
    if face in ('bottom', 'top'):
        return grid(w, h, SG[2] if face == 'bottom' else SG[0])
    px = canvas(2)(face, w, h)
    if face == 'front':
        seam(px, SG[3], 0, "lr")
        x0, x1 = 3, w - 3
        for y in range(1, h):
            for x in range(x0, x1):
                px[y][x] = SG[0] if y == 1 else SG[1]
            px[y][x0], px[y][x1 - 1] = SG[2], SG[2]
        for x in range(x0, x1):
            px[1][x] = SG[3] if x % 2 else SG[2]       # stitched along its mouth
    return px


def waist(face, w, h):
    px = canvas(3)(face, w, h)
    if face in ('top', 'bottom'):
        return px
    if face in ('left', 'right'):                      # the side buttons
        px[1][w // 2], px[1][w // 2 - 1] = HN[0], HN[2]
    if face == 'back':                                 # a back pocket, a glove hanging out of it
        for y in range(2, h - 1):
            for x in range(1, 6):
                if y == 2 or x in (1, 5):
                    px[y][x] = SG[3]
    if face == 'front':
        for y in range(h):
            px[y][w // 2] = SG[2]                      # the fly's seam
    return px


def glove(face, w, h):
    """Her gardening glove, stuffed half into the back pocket, its fingers hanging out."""
    if face in ('top', 'bottom'):
        return grid(w, h, PL[2])
    px = grid(w, h, PL[1] if lit(face) or face == 'back' else PL[2])
    for x in range(w):
        px[0][x] = PL[0]
        if x % 2 == 1:
            px[h - 1][x] = CLEAR                       # between the fingers
    return px


def thigh(side):
    def paint(face, w, h):
        px = canvas(4 + side)(face, w, h)
        if face == 'front' and side == 1:              # a honey patch on her left knee, sewn on crooked
            for y in range(h - 5, h):
                for x in range(1, w - 1):
                    if (x, y) != (1, h - 5):
                        px[y][x] = HN[1] if (x + y) % 3 else HN[0]
            for x in range(1, w - 1, 2):
                px[h - 5][x] = SG[3]
        if face == 'front' and side == 0:              # earth on her knee
            px[h - 2][2], px[h - 2][3], px[h - 1][3] = rgb('#7a5a3a'), rgb('#8a6a48'), rgb('#7a5a3a')
        if face not in ('top', 'bottom'):
            seams(px, face, side)
        return px
    return paint


def seams(px, face, side):
    """What makes canvas trousers of two boxes of cloth: a stitched seam down the outer side, the crease
    down the front, and the cloth gathered in wrinkles where the knee bends."""
    h, w = len(px), len(px[0])
    outer = 'right' if side == 0 else 'left'
    if face == outer:
        for y in range(h):
            px[y][w // 2] = SG[2] if lit(face) else SG[3]
            if y % 2 == 0:
                px[y][w // 2 + 1] = SG[0] if lit(face) else SG[1]
    if face == 'front':
        x = w // 2 - (1 if side == 0 else 0)
        for y in range(h):
            px[y][x] = tone(px[y][x], 0.92)
    if face == 'back':                                 # behind the knee
        for x in range(1, w - 1):
            px[h - 3][x] = SG[3] if x % 3 else SG[2]
            px[h - 5][x] = SG[3] if x % 3 == 1 else px[h - 5][x]
    return px


def shin(side):
    def paint(face, w, h):
        px = canvas(6 + side)(face, w, h)
        if face == 'bottom':
            return grid(w, h, TM[3])
        if face != 'top':
            seams(px, face, side)
            if face == 'front':                        # bunched where it goes into the boot
                for x in range(1, w - 1):
                    if x % 2:
                        px[1][x] = SG[2]
        return px
    return paint


def welly(face, w, h):
    """A red rubber boot, the dungarees' leg turned up over its top."""
    px = grid(w, h, TM[1] if lit(face) else TM[2])
    if face in ('top', 'bottom'):
        return grid(w, h, SG[1] if face == 'top' else TM[3])
    for y in range(h):
        px[y][0] = TM[0] if lit(face) else TM[1]
        px[y][w - 1] = TM[2] if lit(face) else TM[3]
        if lit(face) and w > 4:
            px[y][2] = TM[0]                           # rubber shines
    for x in range(w):
        px[0][x] = SG[0] if lit(face) else SG[1]       # the turn-up
        px[1][x] = SG[1] if lit(face) else SG[2]
        px[2][x] = SG[2] if lit(face) else SG[3]
        px[h - 1][x] = TM[3]
    return px


def toe(face, w, h):
    px = grid(w, h, TM[1] if lit(face) else TM[2])
    if face == 'bottom':
        return grid(w, h, TM[3])
    if face != 'top':
        for x in range(w):
            px[h - 1][x] = TM[3]
        px[0][1] = TM[0]
    return px


def sleeve(face, w, h):
    return jumper(5, band=3 if face not in ('top', 'bottom') else None)(face, w, h)


def forearm(face, w, h):
    """The jumper's sleeve, its cuff rolled, a honey mitt with the fingers out."""
    px = jumper(6)(face, w, h)
    if face == 'bottom':
        return [[S[2] if x % 2 else S[1] for x in range(w)] for _ in range(h)]
    if face == 'top':
        return px
    for y in range(h - 7, h - 5):                      # the rolled cuff
        for x in range(w):
            px[y][x] = CM[0] if lit(face) and y == h - 7 else CM[2] if lit(face) else CM[3]
    for y in range(h - 5, h - 2):                      # the mitt
        for x in range(w):
            px[y][x] = (HN[0] if x % 2 == 0 else HN[1]) if lit(face) else (HN[1] if x % 2 == 0 else HN[2])
    for y in range(h - 2, h):                          # her fingers
        for x in range(w):
            px[y][x] = S[1] if lit(face) else S[2]
    for x in range(w):
        px[h - 1][x] = S[2] if lit(face) else S[3]
        if face == 'front' and x % 2:
            px[h - 1][x] = S[3]
    return px


def fist(face, w, h):
    """Her right hand, a fist on her hip: the fingers out of the mitt curled under, the thumb over them.
    Of the forearm's faces 'front' is the thumb's side, 'bottom' the end of the hand."""
    if face == 'bottom':                               # the curled fingers end on, one above the other
        px = [[S[0] if y % 2 == 0 else S[2] for x in range(w)] for y in range(h)]
        for y in range(h):
            px[y][0], px[y][w - 1] = S[1], S[3]
        return px
    px = forearm(face, w, h)
    if face == 'front':                                # the thumb laid along the fist
        for x in range(w):
            px[h - 2][x] = S[2]
            px[h - 1][x] = S[2] if x % 2 else S[3]
        for x in range(1, 4):
            px[h - 3][x] = S[0] if x == 1 else S[1]
            px[h - 2][x] = S[1]
        px[h - 2][4] = S[3]
    elif face in ('left', 'right'):                    # the knuckles in a row
        for x in range(w):
            px[h - 2][x] = S[0] if x % 2 == 0 else S[2]
    return px


def packet(colour, accent):
    """A seed packet: a paper top folded over, a picture of what it grows."""
    def paint(face, w, h):
        return [[rgb('#fff4d0') if y == 0 else accent if (x + y) % 3 == 0 else colour for x in range(w)] for y in range(h)]
    return paint


def collar(face, w, h):
    """The jumper's turtleneck, folded over."""
    px = knit(face, w, h, CM, seed=8)
    if face not in ('top', 'bottom'):
        for x in range(w):
            px[h - 1][x] = CM[2] if lit(face) else CM[3]
    return px


# the face, as you look at her; her nose stands before it as a box of its own, her hat hides the upper rows
FACE = [
    "HgHHgHHgHHgHHgHH",
    "gHHgHHgHHgHHgHHg",
    "HHgHHhHgHHhHHgHH",
    "hHgHHbaHbaannbHh",
    "hbnnnbaaaanbbnbh",
    "hbbbbbbaabbbbbbh",
    "bbKKKKbaabKKKKbb",
    "bKWGGWbaabWGGWKb",
    "bbWeiWbaabWeiWbb",
    "bbweewbaabweewbb",
    "bfrfbbfaafbbfrfb",
    "bbfrbbbbbbbbrfbb",
    "bbbbbbbbbbbLcbbb",
    "cbbbbbLLLLLbbbbc",
    "ccbbbbbbllbbbbcc",
    "ddccbbbbbbbbccdd",
]
# what can lie over the eyes (columns 1 to 14, rows 6 to 9) and over the mouth (columns 4 to 11, rows 11 to 14)
EYES = {
    "eyes_shut": ["bbbbbbaabbbbbb", "bbbbbbaabbbbbb", "KKKKKbaabKKKKK", "bbbbbbaabbbbbb"],
    "eyes_happy": ["bbbbbbaabbbbbb", "bbKKbbaabbKKbb", "bKbbKbaabKbbKb", "bbbbbbaabbbbbb"],
    "eyes_half": ["bbbbbbaabbbbbb", "KKKKKbaabKKKKK", "bWeiWbaabWeiWb", "bweewbaabweewb"],
    "eyes_wide": ["KKKKKbaabKKKKK", "WWGGWbaabWGGWW", "bWeiWbaabWeiWb", "bWeeWbaabWeeWb"],
    "eyes_left": ["bKKKKbaabKKKKb", "KGGWWbaabGGWWK", "beiWWbaabeiWWb", "beewwbaabeewwb"],
    "eyes_right": ["bKKKKbaabKKKKb", "KWWGGbaabWWGGK", "bWWeibaabWWeib", "bwweebaabwweeb"],
}
MOUTHS = {
    "mouth_open": ["bbbbbbbb", "bbLLLLbb", "bLMMMMLb", "bbbllbbb"],
    "mouth_wide": ["bLLLLLLb", "LTTMTTTL", "LMMMMMML", "bLllllLb"],          # the gap in her teeth shows when she laughs
    "mouth_o": ["bbbbbbbb", "bbbLLbbb", "bbLMMLbb", "bbbLLbbb"],
    "mouth_grin": ["LbbbbbbL", "LTTMTTTL", "bLMMMMLb", "bbbllbbb"],
    "mouth_pout": ["bbbbbbbb", "bbbbbbbb", "bbbLLLbb", "bbbbllbb"],
    "mouth_chew": ["bbbbbbbr", "bbbbbbrr", "bbLLLLbr", "bbbbllbb"],          # shut, a cheek full, to one side
    "mouth_chew2": ["rbbbbbbb", "rrbbbbbb", "rbLLLLbb", "bbllbbbb"],         # and to the other
    "mouth_smile": ["bbbbbbbb", "LbbbbbbL", "bLLLLLLb", "bbbllbbb"],
}


BLOND = ramp('#fff6c4', '#fae69c', '#f2d47a', '#e4c266', '#d2ac52', '#b8923e', '#9e7a32')    # her hair in finer steps, light to deep


def combed(px, face, bx, by, form, sides=lambda x, y: True):
    """Hair gathered from all round to the place a bunch is tied, (bx, by) on a face: broad locks that run
    to it, a fine dark parting between two, the hair drawn deep and tight close to the band. `form(x, y)`
    adds the head's own shape: steps darker where it turns away from the light, lighter where it shines."""
    base = 2 if lit(face) else 3
    for y in range(len(px)):
        for x in range(len(px[0])):
            if not sides(x, y):
                continue
            r = math.hypot(x - bx, y - by)
            a = math.atan2(y - by, abs(x - bx) + 0.5)
            u = (a / 0.5) % 1                          # across one lock
            k = base + form(x, y) + (1.2 if u < 0.14 else 0)
            if r < 2.2:
                k += 1.5
            elif r < 3.5:
                k += 0.6
            px[y][x] = BLOND[max(0, min(6, round(k)))]
    return px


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
    px = strands(face, w, h, HY)
    if face == 'back':                                 # parted down the middle, combed out to either bunch
        half = w // 2

        def form(x, y):                                # round: a shine on either half, turning away at the sides, the hat's shadow above, the curve under to the nape
            shine = -1.2 if math.hypot(min(x, w - 1 - x) - 4, (y - 6) * 1.4) < 2.6 else 0
            return shine + (1.5 if x in (0, w - 1) else 0.8 if x in (1, w - 2) else 0) + (1 if y < 4 else 0) + (1 if y > 12 else 0)
        combed(px, face, -0.5, 9, form, lambda x, y: x < half)
        combed(px, face, w - 0.5, 9, form, lambda x, y: x >= half)
        for y in range(3, h - 1):                      # the parting, the hair lifting lit on either side of it
            px[y][half - 1], px[y][half] = BLOND[5], BLOND[6]
            if y % 3:
                px[y][half - 2], px[y][half + 1] = BLOND[2], BLOND[3]
        for x in range(w):
            if x % 3:
                px[h - 1][x] = S[2]                    # the nape, a few short hairs over it
    if face in ('left', 'right'):                      # her cheek, her ear half under the hair, and the hair drawn back to the bunch

        def front(x):
            return x if face == 'left' else w - 1 - x

        def bare(f, y):
            return y >= 5 and f < (3 if y < 8 else 8 if y < 14 else 5)
        tie = w - 6 if face == 'left' else 5           # where the bunch is tied
        combed(px, face, tie, 9, lambda x, y: (1 if front(x) > 13 else 0) + (1 if y < 4 else 0))
        cheek(px, face, bare, (5, 7))
    return px


def nose(face, w, h):
    """Small and turned up."""
    if face == 'front':
        return [[S[0], S[0]], [KEY['r'], S[2]]][:h]
    if face == 'bottom':
        return grid(w, h, S[3])
    return grid(w, h, S[1] if lit(face) else S[2])


def tie(face, w, h):
    """The red band a bunch is tied with, wound round it twice."""
    px = grid(w, h, TM[1] if lit(face) else TM[2])
    if face not in ('top', 'bottom'):
        for x in range(w):
            px[h - 1][x] = TM[2] if lit(face) else TM[3]
            px[0][x] = TM[0] if lit(face) else TM[1]
    return px


def tuft(end):
    """A bunch of hair: drawn tight under the band, fuller below it, its strands along it, lit down the edge
    towards the light and deeper on the other; at its `end` it thins out into ragged tips."""
    def paint(face, w, h):
        if face == 'top':
            return grid(w, h, HY[2])
        if face == 'bottom':                           # the tips end on: only the thick of the tuft reaches so far
            if not end:
                return grid(w, h, HY[2])
            return [[CLEAR if x in (0, w - 1) or y in (0, h - 1) else HY[2] if (x * 3 + y) % 4 == 0 else HY[1] if (x + y) % 3 else CLEAR
                     for x in range(w)] for y in range(h)]
        deep = 0 if lit(face) else 1
        px = grid(w, h, HY[1])
        for y in range(h):
            for x in range(w):
                k = 0 if x == 0 else 2 if x == w - 1 else (1, 0, 1, 1)[(x + y // 4) % 4]
                px[y][x] = HY[min(3, k + deep)]
        if not end:
            for x in range(w):
                px[0][x] = HY[min(3, 2 + deep)]        # pressed together under the band
            px[0][0] = px[0][w - 1] = CLEAR            # rounded where it springs from the band
        else:                                          # the tips: each lock its own length, shorter at the edges
            for x in range(w):
                short = (0, 2, 1, 3, 0, 2, 1)[(x * 3 + len(face)) % 7] + (1 if x in (0, w - 1) else 0)
                for y in range(h - short, h):
                    px[y][x] = CLEAR
        return px
    return paint


def hat(level):
    """The bobble hat: red wool, a cream band knitted into its turned-up brim."""
    def paint(face, w, h):
        px = knit(face, w, h, TM, seed=20 + level)
        if face in ('top', 'bottom'):
            return px
        if level == 0:
            for x in range(w):
                px[1][x] = CM[1] if lit(face) else CM[2]
                px[2][x] = (CM[1] if x % 4 in (0, 1) else TM[1]) if lit(face) else (CM[2] if x % 4 in (0, 1) else TM[2])
                px[h - 1][x] = TM[2] if lit(face) else TM[3]
        return px
    return paint


YARN = ramp('#ffffff', '#f6f2e8', '#e4ddcf', '#cfc6b4', '#b2a892', '#948a76')     # the pompom's cream wool, light to deep
# for each face of a box, which way across its painting (-1 left, 1 right; for the top: -1 up the picture) lies towards the light
TOWARDS = {'front': -1, 'back': 1, 'right': 1, 'left': -1, 'top': -1, 'bottom': 1}


def pompom(round_off):
    """A ball of wool, made of a box with round faces about a smaller one that fills its edges: every face
    painted as part of the ball, lit towards the light and darker as it turns away, every loose loop of
    yarn its own tuft. `round_off` cuts each face to a circle."""
    def paint(face, w, h):
        cx, cy = (w - 1) / 2, (h - 1) / 2
        px = grid(w, h, CLEAR)
        for y in range(h):
            for x in range(w):
                u, v = (x - cx) / (w / 2), (cy - y) / (h / 2)
                rim = u * u + v * v
                if round_off and rim > 1.05:
                    continue
                rim = min(rim, 1.0)                    # the inner box's corners only fill out the ball's edge
                if face == 'top':
                    k = 1.4 + 0.9 * rim - 0.5 * (TOWARDS[face] * v + -u)
                elif face == 'bottom':
                    k = 3.6 + 0.6 * rim
                else:
                    k = 1.2 + 1.1 * rim - 0.9 * v - 0.5 * TOWARDS[face] * u + (0 if lit(face) else 0.9)
                t = rnd(x, y, len(face) * 7 + w, 9)
                k += 1 if t == 0 else -1 if t == 1 else 0               # the tufts
                px[y][x] = YARN[max(0, min(5, round(k)))]
        return px
    return paint


# what she carries on her back: a bee skep of coiled straw

def skep(level):
    def paint(face, w, h):
        if face == 'bottom':
            return grid(w, h, SK[3])
        px = grid(w, h, SK[1])
        for y in range(h):
            for x in range(w):
                coil = (y + (x // 3) % 2) % 2                  # the coils of straw, bound every few strands
                px[y][x] = (SK[0] if coil == 0 else SK[1]) if lit(face) else (SK[1] if coil == 0 else SK[2])
                if x % 5 == 2 and face != 'top':
                    px[y][x] = SK[2] if lit(face) else SK[3]
        if face != 'top':
            for x in range(w):
                px[h - 1][x] = SK[2] if lit(face) else SK[3]
        if face == 'back' and level == 0:                      # the bees' door
            cx = w // 2
            for x in range(cx - 2, cx + 2):
                px[h - 1][x] = BK
                px[h - 2][x] = BK if x in (cx - 1, cx) else px[h - 2][x]
        return px
    return paint


def strap(face, w, h):
    px = grid(w, h, WD[2] if lit(face) else WD[3])
    for x in range(w):
        px[0][x] = WD[1]
    return px


# what flies round her

def bee(face, w, h):
    """Honey and black in bands along her, the head black; seen end on, only honey."""
    if face in ('front', 'back'):
        return grid(w, h, HN[0] if face == 'front' else HN[1])
    px = grid(w, h, HN[0] if lit(face) else HN[1])
    for y in range(h):
        for x in range(w):
            if x % 2 == 1:
                px[y][x] = BK
    return px


def wings(face, w, h):
    if face == 'top':
        return [[GLASS[1] if (x + y) % 3 else GLASS[0] for x in range(w)] for y in range(h)]
    return grid(w, h, CLEAR)


# her answer to the winter: a seedling under a glass bell, on a terracotta saucer, a flame beside it

def pane(face, w, h):
    """A side of the bell: clear glass, only its frame and a gleam show."""
    px = grid(w, h, CLEAR)
    if face == 'bottom':
        return px
    if face == 'top':
        for y in range(h):
            for x in range(w):
                if min(x, y, w - 1 - x, h - 1 - y) == 0:
                    px[y][x] = GLASS[2]
        return px
    for y in range(h):
        px[y][0] = GLASS[1] if lit(face) else GLASS[2]
        px[y][w - 1] = GLASS[2]
    for x in range(w):
        px[0][x] = GLASS[1]
    if lit(face):
        for y in range(1, h - 2):
            if y % 4 != 0:
                px[y][1] = GLASS[0]                    # a gleam down its edge
        px[2][w - 3] = GLASS[0]
    return px


def knob(face, w, h):
    return grid(w, h, GLASS[1] if lit(face) else GLASS[2])


def saucer(face, w, h):
    px = kit.cloth(face, w, h, CL, 40)
    return px


def pot(face, w, h):
    px = kit.cloth(face, w, h, CL, 41)
    if face == 'top':
        return [[rgb('#5a3e2a') if 0 < x < w - 1 and 0 < y < h - 1 else CL[0] for x in range(w)] for y in range(h)]
    if face not in ('bottom',):
        for x in range(w):
            px[0][x] = CL[0] if lit(face) else CL[1]
            px[1][x] = CL[2] if lit(face) else CL[3]
    return px


def stem(face, w, h):
    return grid(w, h, LF[2] if lit(face) else LF[3])


def leaf(face, w, h):
    px = grid(w, h, LF[1] if lit(face) else LF[2])
    if face in ('top', 'front'):
        for x in range(w):
            px[0][x] = LF[0]
    return px


def bloom(face, w, h):
    """A flower open in the middle of winter."""
    if face == 'top':
        return [[rgb('#ffe060') if (x, y) in ((w // 2, h // 2), (w // 2 - 1, h // 2)) else rgb('#ff8ab0') for x in range(w)] for y in range(h)]
    px = grid(w, h, rgb('#f06a98') if lit(face) else rgb('#c8507a'))
    return px


def flame(face, w, h):
    if face == 'top':
        return grid(w, h, FLAME[0])
    return [[FLAME[0] if y == 0 else FLAME[1] if y < h - 1 else FLAME[2] for _ in range(w)] for y in range(h)]


def tin(face, w, h):
    """A little brass tin that the flame burns in."""
    return metal(ramp('#fff0b0', '#ecc05a', '#bf8a30', '#7e561c'))(face, w, h)


def blade(face, w, h):
    px = metal(ST)(face, w, h)
    if face in ('front', 'back'):
        for x in range(w):
            if x in (0, w - 1):
                px[h - 1][x] = CLEAR                   # the point
        px[h // 2][w // 2] = rgb('#7a5a3a')            # earth on it
    return px


def handle(face, w, h):
    px = metal(WD)(face, w, h)
    if face not in ('top', 'bottom'):
        for x in range(w):
            px[0][x] = TM[1]                           # painted red at its end, so it is found in the beds
            px[1][x] = TM[2]
    return px


# ------------------------------------------------------------------------------------------
# the figure

BODY = Body("female", "slim", height=-2)
HEAD = BODY.head(head)

FIGURE = Figure(
    "gardener", BODY,
    bones=[     # name, parent, joint from the parent's joint, rotation at rest
        ("hat", "head", (0, 8, 0), (0, 0, -4)),                    # pulled down, a little askew
        ("hat_mid", "hat", (0, 1.75, 0.75), (-14, 0, 6)),             # the bobble flops back
        ("bunch_r", "head", (-4, 3.5, 1.5), (-8, 0, 64)),         # her bunches stick out sideways
        ("bunch_l", "head", (4, 3.5, 1.5), (-8, 0, -64)),
        ("tip_r", "bunch_r", (0, -2.25, 0), (0, 0, -18)),          # spread out from the band and droop towards their ends
        ("tip_l", "bunch_l", (0, -2.25, 0), (0, 0, 18)),
        ("bee_a", "root", (-8.25, 30.5, -2.5), None),              # the bees: each circles a point near her
        ("bee_b", "root", (10.75, 24.5, -7), None),                   # one over the bell, wanting in
        ("bee_c", "root", (2, 23.5, 7), None),
        ("cloche", "fore_l", (0, -6.2, 0), None),
        ("trowel", "body", (-3.6, 1.5, -0.5), (8, 0, 18)),
    ],
    parts=[     # box(bone, name, low corner from the bone's joint, size, painter)
        BODY.legs((thigh(0), thigh(1)), (shin(0), shin(1))),
        BODY.over("shin", "welly", welly, out=0.4, rows=(2, 5.9)),
        pair("shin", "toe", (-2.15, -5.5, -3.25), (4.3, 1.5, 1.5), toe),
        BODY.torso(torso),
        BODY.waist(waist),
        BODY.chest(chest),
        box("chest", "packet_a", (-2.5, -1.4, -1.25), (1.25, 1.75, 0.25), packet(rgb('#e8743a'), rgb('#fffaf0'))),
        box("chest", "packet_b", (-1, -1.1, -1.2), (1.25, 1.5, 0.25), packet(rgb('#6aa0e8'), rgb('#fffaf0'))),
        box("chest", "packet_c", (1.5, -1.6, -1.25), (1, 1.75, 0.25), packet(rgb('#d84a8a'), rgb('#ffe060'))),
        BODY.over("torso", "collar", collar, out=(0.4, 0.5), rows=(-1, 0.5)),
        # the skep on her back
        box("body", "glove", (1.25, -0.5, 1.75), (1.75, 2.75, 0.5), glove),
        box("body", "skep0", (-3.25, 1.5, 2), (6.5, 2.25, 4.5), skep(0)),
        box("body", "skep1", (-3, 3.75, 2.25), (6, 2, 4), skep(1)),
        box("body", "skep2", (-2.5, 5.75, 2.5), (5, 1.75, 3.5), skep(2)),
        box("body", "skep3", (-1.75, 7.5, 2.9), (3.5, 1.25, 2.75), skep(3)),
        box("body", "skep4", (-0.75, 8.75, 3.4), (1.5, 0.75, 1.75), skep(4)),
        box("body", "skep_strap", (-3.4, 4.5, 2.1), (6.8, 0.5, 4.2), strap),
        HEAD,
        box("head", "nose", (-0.5, 2.75, -4.6), (1, 1, 0.6), nose),
        box("hat", "hat_brim", (-4.4, -1.5, -4.4), (8.8, 1.75, 8.8), hat(0)),
        box("hat", "hat_crown", (-4.2, 0.25, -4.2), (8.4, 1, 8.4), hat(1)),
        box("hat", "hat_top", (-3.5, 1.25, -3.5), (7, 0.5, 7), hat(2)),
        box("hat_mid", "pompom", (-2, -0.5, -2), (4, 4, 4), pompom(True)),
        box("hat_mid", "pompom_core", (-1.5, 0, -1.5), (3, 3, 3), pompom(False)),
        [[box("bunch" + side, "tie" + side, (-0.6, -1, -0.6), (1.25, 1, 1.25), tie),
          box("bunch" + side, "bunch" + side, (-0.9, -2.5, -0.9), (1.75, 1.75, 1.75), tuft(False)),
          box("tip" + side, "tip" + side, (-1.4, -2.75, -1.4), (2.75, 3, 2.75), tuft(True))] for side in ("_r", "_l")],
        BODY.arms(sleeve, (fist, forearm)),
        # the bees
        box("bee_a", "bee_a", (2, -0.5, -0.5), (1.5, 1, 1), bee),
        box("bee_a", "wings_a", (2.25, 0.5, -0.5), (1, 0.25, 1), wings),
        box("bee_b", "bee_b", (-3.5, -0.5, -0.5), (1.5, 1, 1), bee),
        box("bee_b", "wings_b", (-3.25, 0.5, -0.5), (1, 0.25, 1), wings),
        box("bee_c", "bee_c", (2.5, -0.5, -0.5), (1.5, 1, 1), bee),
        box("bee_c", "wings_c", (2.75, 0.5, -0.5), (1, 0.25, 1), wings),
        # the bell, what grows under it and what keeps it warm
        box("cloche", "saucer", (-3, 0, -3), (6, 0.5, 6), saucer),
        box("cloche", "pot", (-1.5, 0.5, -1.5), (3, 2, 3), pot),
        box("cloche", "stem", (-0.25, 2.5, -0.25), (0.5, 2.25, 0.5), stem),
        box("cloche", "leaf_r", (-1.75, 3, -0.4), (1.5, 0.5, 0.8), leaf),
        box("cloche", "leaf_l", (0.25, 3.75, -0.4), (1.5, 0.5, 0.8), leaf),
        box("cloche", "bloom", (-0.75, 4.75, -0.75), (1.5, 0.75, 1.5), bloom),
        box("cloche", "tin", (1.5, 0.5, -2.25), (1, 0.5, 1), tin),
        box("cloche", "flame", (1.75, 1, -2), (0.5, 0.75, 0.5), flame, glow=1),
        box("cloche", "bell", (-2.75, 0.5, -2.75), (5.5, 5.75, 5.5), pane),
        box("cloche", "bell_knob", (-0.5, 6.25, -0.5), (1, 0.75, 1), knob),
        # the trowel
        box("trowel", "trowel_handle", (-0.45, -1.25, -0.45), (0.9, 4.5, 0.9), handle),
        box("trowel", "trowel_neck", (-0.25, 3.25, -0.25), (0.5, 1, 0.5), metal(ST)),
        box("trowel", "trowel_blade", (-1, 4.25, -0.2), (2, 4, 0.4), blade),
        face(HEAD, FACE, KEY, EYES, MOUTHS, eyes_at=(1, 6), mouth_at=(4, 11)),
    ],
    sway={
        "hat_mid": {"x": (0, 3, 2.3, 0.5), "z": (0, 3, 1.7, 0)},
        "bunch_r": {"z": (0, 4, 2.1, 0), "x": (0, 2, 1.6, 0.4)},
        "bunch_l": {"z": (0, 4, 2.1, 1.1), "x": (0, 2, 1.6, 1.5)},
        "tip_r": {"z": (0, 5, 2.1, 0.6)},
        "tip_l": {"z": (0, 5, 2.1, 1.7)},
        "bee_a": {"y": (0, 55, 1.3, 0), "x": (0, 12, 3.1, 0), "z": (0, 10, 2.3, 1)},
        "bee_b": {"y": (0, 70, 1.1, 2), "x": (0, 14, 2.7, 1), "z": (0, 12, 2.9, 0)},
        "bee_c": {"y": (0, 60, 0.9, 4), "x": (0, 10, 3.3, 2), "z": (0, 12, 2.1, 0.5)},
    },
    upright={"cloche": (0, 0, 0)},             # the bell stays level on her palm
)
