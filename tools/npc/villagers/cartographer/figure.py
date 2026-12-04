"""The cartographer as data: colours, the painted texture, bones and boxes.

The tallest of the villagers and the most travelled: a lean woman past fifty, her face dark
and lined by wind, grey eyes narrowed from looking far, salt and pepper hair tied back under
a knitted band. A long slate blue coat split for riding, a fur hood thrown back, and over her
shoulders a cape that is one of her own maps, inked coasts and a red route across it. She
points ahead with the spyglass in her left hand, an open chart hangs from her right, more
are rolled in the satchel at her hip, and she is already half turned to go. The bones she
adds to the shared ones are the coat's front flaps, her quill, the satchel, the chart and the
spyglass.
"""
import math

import kit
from body import Body
from kit import CLEAR, Figure, box, face, fur, grid, knit, lit, metal, pair, parse, ramp, rgb, rnd, seam, strands, tone

# ------------------------------------------------------------------------------------------
# colours

SL = ramp('#6e8098', '#52627c', '#3c4960', '#283144')       # the coat's slate blue, faded by weather
PA = ramp('#fbf0d0', '#ead8aa', '#cdb682', '#a08658')       # parchment
INK = rgb('#34344e')
ROUTE = rgb('#c0322a')
WF = ramp('#9a7a5e', '#785c46', '#583f30', '#3a2a20')       # the hood's fur, beaver brown
LT = ramp('#c8925a', '#a2703e', '#7a522c', '#52361c')       # leather: boots, belt, satchel, gloves
TR = ramp('#6a625c', '#4e4844', '#3a3532', '#282422')       # trousers, a dark wool
RU = ramp('#e07a52', '#bc583e', '#8e402e', '#622a20')       # rust: her head band
GD = ramp('#fff0b0', '#ecc05a', '#bf8a30', '#7e561c')       # brass
HG = ramp('#d6d0c8', '#9a948c', '#5c5650', '#2e2a27')       # hair, salt and pepper
S = ramp('#bd8562', '#9c6846', '#7e5034', '#5e3824')        # skin, dark and weathered
KEY = {
    'a': S[0], 'b': S[1], 'c': S[2], 'd': S[3], 'x': rgb('#c99a7a'),
    'e': HG[0], 'H': HG[2], 'h': HG[1], 'j': HG[3],
    'n': rgb('#2c2622'), 'K': rgb('#1c1512'),
    'W': rgb('#f4f0ea'), 'w': rgb('#d6cec4'), 'D': rgb('#2a3644'), 'I': rgb('#6c8496'), 'i': rgb('#bcd0dc'),
    'r': rgb('#ac6050'), 'L': rgb('#5a2a22'), 'l': rgb('#ac6c56'), 'M': rgb('#2a120e'), 'T': rgb('#f2eadc'), '.': CLEAR,
}

# ------------------------------------------------------------------------------------------
# painting


def coat(seed):
    """Heavy slate blue wool, worn lighter where it rubs."""
    def paint(face, w, h):
        px = kit.cloth(face, w, h, SL, seed)
        if face in ('top', 'bottom'):
            return px
        for y in range(h):
            for x in range(1, w - 1):
                if rnd(x, y, seed + 40, 23) == 0:
                    px[y][x] = tone(px[y][x], 1.12)    # worn
        return px
    return paint


def chart(face, w, h, seed, rose=False, route=True):
    """A piece of a map: parchment, coasts drawn in ink, the land a shade darker with a hill or two, a red route across."""
    def height(x, y):
        return (math.sin(x * 0.19 + seed) + math.sin(y * 0.23 + seed * 1.7) + 0.6 * math.sin((x + y) * 0.13 + seed * 0.6))
    px = grid(w, h, PA[0])
    for y in range(h):
        for x in range(w):
            land = height(x, y) > 0.2
            edge = any((height(x + dx, y + dy) > 0.2) != land for dx, dy in ((1, 0), (0, 1)))
            if edge:
                px[y][x] = INK
            elif land:
                px[y][x] = PA[1] if (x + y) % 5 else PA[2]
                if height(x, y) > 1.6 and (x + 2 * y) % 7 == 0:
                    px[y][x] = PA[3]                   # hills
            elif rnd(x, y, seed, 13) == 0:
                px[y][x] = PA[1]
    if route:                                          # her way across it, dashed
        for x in range(w):
            y = int(h * 0.55 + math.sin(x * 0.21 + seed) * h / 5)
            if x % 4 != 3 and 0 <= y < h:
                px[y][x] = ROUTE
    if rose:
        cx, cy = w // 4 + 1, h // 2 - 1                 # off to one side, clear of her hair
        for d in range(-3, 4):
            px[cy + d][cx] = INK
            px[cy][cx + d] = INK
        for d in (-1, 1):
            px[cy + d][cx + d] = INK
            px[cy + d][cx - d] = INK
        px[cy - 3][cx], px[cy - 4][cx] = ROUTE, ROUTE  # north
        px[cy][cx] = GD[1]
        for d in (-2, 2):
            px[cy + d][cx + d] = PA[0]
    if not lit(face):
        px = [[tone(c, 0.86) if c[3] else c for c in row] for row in px]
    return px


def cape(face, w, h):
    """The map she wears over her shoulders, cut open in front, its lower edge frayed."""
    if face in ('top', 'bottom'):
        return chart(face, w, h, 3, route=False) if face == 'top' else grid(w, h, PA[3])
    px = chart(face, w, h, {'front': 1, 'back': 2, 'left': 4, 'right': 5}[face])
    for x in range(w):
        px[h - 1][x] = PA[3] if x % 3 else CLEAR
    if face == 'front':
        cx = w // 2
        for y in range(h):
            for x in range(cx - 4 + y // 2, cx + 4 - y // 2):
                if 0 <= x < w:
                    px[y][x] = CLEAR
            for x in (cx - 5 + y // 2, cx + 4 - y // 2):
                if 0 <= x < w and px[y][x][3]:
                    px[y][x] = PA[3]                   # its cut edge
    return px


def cape_arm(face, w, h):
    if face in ('top', 'bottom'):
        return chart(face, w, h, 6, route=False) if face == 'top' else grid(w, h, PA[3])
    px = chart(face, w, h, 7 + len(face))
    for x in range(w):
        px[h - 1][x] = PA[3] if x % 3 else CLEAR
    return px


def cape_back(face, w, h):
    """The map's lower part down her back, a compass rose on it."""
    if face == 'back':
        px = chart(face, w, h, 11, rose=True)
    elif face == 'front':
        px = grid(w, h, PA[3])
    else:
        px = grid(w, h, PA[2] if lit(face) else PA[3])
    for x in range(w):
        if (x * 7) % 5 < 2:
            px[h - 1][x] = CLEAR
    return px


def torso(face, w, h):
    """The coat, buttoned double over her chest; the satchel's strap across it."""
    px = coat(1)(face, w, h)
    if face == 'front':
        for y in range(h):
            for x in (w // 2 - 3, w // 2 + 2):
                if y % 4 == 2:
                    px[y][x] = GD[1]
            px[y][w // 2] = SL[3]
    if face in ('front', 'back'):                      # the strap, from her left shoulder to her right hip
        for y in range(h):
            x = w - 3 - int(y * (w - 3) / max(1, h - 1)) if face == 'front' else int(y * (w - 3) / max(1, h - 1))
            for dx in (0, 1):
                px[y][x + dx] = LT[1] if lit(face) else LT[2]
    return px


def chest(face, w, h):
    if face == 'bottom':
        return grid(w, h, SL[3])
    px = coat(2)(face, w, h)
    if face == 'front':
        for x in range(w):
            px[0][x] = SL[0]
        for y in range(h):
            px[y][w // 2] = SL[3]
        for x in (w // 2 - 3, w // 2 + 2):
            px[2][x], px[3][x] = GD[0], GD[2]
        for y in range(h):                             # the strap goes on across her chest
            x = w - 3 - int((y + 7) * (w - 3) / 15)
            if 0 <= x < w - 1:
                px[y][x], px[y][x + 1] = LT[1], LT[2]
    return px


def waist(face, w, h):
    px = coat(3)(face, w, h)
    if face in ('top', 'bottom'):
        return px
    for x in range(w):                                 # the belt
        px[h - 4][x] = LT[0] if lit(face) else LT[1]
        px[h - 3][x] = LT[1] if lit(face) else LT[2]
        px[h - 2][x] = LT[2] if lit(face) else LT[3]
    if face == 'front':
        cx = w // 2
        for y in (h - 4, h - 3, h - 2):
            px[y][cx - 1], px[y][cx + 1] = GD[1], GD[2]
        px[h - 3][cx] = LT[3]
        for y in range(h - 4):
            px[y][cx] = SL[3]
    return px


def panel(seed, inner):
    """A length of the coat's skirt: slate blue outside, a dark lining on the face named `inner`, its hem stitched."""
    def paint(face, w, h):
        if face == inner:
            return kit.cloth('front', w, h, [TR[1], TR[2], TR[3], TR[3]], seed)
        px = coat(seed)(face, w, h)
        if face in ('top', 'bottom'):
            return px
        for x in range(w):
            px[h - 1][x] = SL[3]
            if x % 2 == 0:
                px[h - 2][x] = SL[0] if lit(face) else SL[1]
        return px
    return paint


def sleeve(face, w, h):
    return coat(5)(face, w, h)


def forearm(face, w, h):
    """The sleeve, its cuff turned back, and a leather glove."""
    px = coat(6)(face, w, h)
    if face == 'bottom':
        return [[LT[2] if x % 2 else LT[1] for x in range(w)] for _ in range(h)]
    if face == 'top':
        return px
    for y in range(h - 9, h - 6):
        for x in range(w):
            px[y][x] = (SL[0] if y == h - 9 else SL[1]) if lit(face) else SL[2]
        if y == h - 7:
            px[y] = [SL[3]] * w
    for y in range(h - 6, h):
        for x in range(w):
            px[y][x] = LT[1] if lit(face) else LT[2]
        px[y][0] = LT[0] if lit(face) else LT[1]
        px[y][w - 1] = LT[2] if lit(face) else LT[3]
    for x in range(w):
        px[h - 1][x] = LT[2] if lit(face) else LT[3]
        if face == 'front' and x % 2:
            px[h - 2][x] = LT[2]
    return px


def trousers(face, w, h):
    return kit.cloth(face, w, h, TR, 20)


def boot(face, w, h):
    """A tall riding boot, buckled at the top, the leather creased at the ankle."""
    px = kit.cloth(face, w, h, LT, 21)
    if face in ('top', 'bottom'):
        return grid(w, h, LT[3] if face == 'bottom' else TR[2])
    for x in range(w):
        px[0][x] = LT[0] if lit(face) else LT[1]
        px[1][x] = LT[2] if lit(face) else LT[3]
        px[h - 1][x] = LT[3]
        if x % 3 == 1:
            px[h - 4][x] = LT[2]                       # creases
    if face in ('left', 'right'):                      # a strap and buckle
        for x in range(w):
            px[3][x] = LT[3]
        px[3][w // 2], px[3][w // 2 + 1] = GD[1], GD[2]
    return px


def toe(face, w, h):
    px = kit.cloth(face, w, h, LT, 22)
    if face == 'bottom':
        return grid(w, h, LT[3])
    if face != 'top':
        for x in range(w):
            px[h - 1][x] = LT[3]
    return px


def hood(face, w, h):
    """The hood, thrown back: slate blue outside, its fur showing round the opening."""
    if face in ('front', 'top'):
        return fur(WF)(face, w, h)
    px = coat(30)(face, w, h)
    if face != 'bottom':
        for y in range(h):
            px[y][0 if face != 'left' else w - 1] = WF[1]
    return px


# the face, as you look at her; her nose stands before it as a box of its own, her head band hides rows 1 to 3
FACE = [
    "ehehHeheehHehehe",
    "heHeeheHeeheHeeh",
    "hbbbbbbbbbbbbbbh",
    "hbaaaaaaaaaaaabh",
    "hbaaccaaaannxnbh",
    "hnnnnbbaabcbbbbh",
    "cbbbbbbaabbbbbbc",
    "cKKKKKbaabKKKKKc",
    "cbWDIwbaabWDIwbc",
    "bbccccbaabccccbb",
    "baaabcbaabcaaabb",
    "bbbbcbbbbbLcbbbb",
    "bbbbcLLLLLbbbbbb",
    "cbbbbbbllbbbbbbc",
    "ccbbbbbccbbbbbcc",
    "ddccbbbbbbbbccdd",
]
# her eyes are narrowed from looking far; what can lie over them (columns 1 to 14, rows 6 to 9) and over the mouth (columns 4 to 11, rows 11 to 14)
EYES = {
    "eyes_shut": ["bbbbbbaabbbbbb", "bbbbbbaabbbbbb", "KKKKKbaabKKKKK", "bccccbaabccccb"],
    "eyes_happy": ["bbbbbbaabbbbbb", "bbKKbbaabbKKbb", "bKbbKbaabKbbKb", "bccccbaabccccb"],
    "eyes_half": ["bbbbbbaabbbbbb", "bbbbbbaabbbbbb", "KKKKKbaabKKKKK", "bwDIwbaabwDIwb"],
    "eyes_wide": ["bKKKKbaabKKKKb", "KWDDWbaabWDDWK", "bWIiWbaabWIiWb", "bccccbaabccccb"],
    "eyes_left": ["bbbbbbaabbbbbb", "KKKKKbaabKKKKK", "bDIWwbaabDIWwb", "bccccbaabccccb"],
    "eyes_right": ["bbbbbbaabbbbbb", "KKKKKbaabKKKKK", "bWwIDbaabWwIDb", "bccccbaabccccb"],
}
MOUTHS = {
    "mouth_open": ["cbbbbbbc", "cbLLLLbc", "bbLMMLbb", "bbbllbbb"],
    "mouth_wide": ["cLLLLLLc", "LMTTTTML", "bLMMMMLb", "bbbllbbb"],
    "mouth_o": ["cbbbbbbc", "bbbLLbbb", "bbLMMLbb", "bbbLLbbb"],
    "mouth_grin": ["cbbbbbbc", "LTTTTTTL", "bLLLLLLb", "bbbccbbb"],
    "mouth_pout": ["cbbbbbbc", "bbbbbbbb", "bbbLLLbb", "bbbllbbb"],
    "mouth_chew": ["cbbbbbbc", "cbbbbbbr", "bbLLLLbr", "bbbccbbb"],          # shut, a cheek full, to one side
    "mouth_chew2": ["cbbbbbbc", "rbbbbbbc", "rbLLLLbb", "bbbccbbb"],         # and to the other
    "mouth_smile": ["cbbbbbbc", "LbbbbbbL", "bLLLLLLb", "bbbccbbb"],
}


def head(face, w, h):
    if face == 'front':
        return parse(FACE, KEY)
    if face == 'bottom':
        return grid(w, h, S[3])
    px = strands(face, w, h, HG)
    for y in range(h):                                 # the dark she had runs through the grey
        for x in range(w):
            if (x * 5 + y // 3) % 7 == 0:
                px[y][x] = HG[2] if lit(face) else HG[3]
    if face in ('left', 'right'):                      # pulled back tight: temple, cheek and ear show
        sk, deep = (S[1], S[2]) if face == 'right' else (S[2], S[3])
        for y in range(4, h):
            for x in range(w):
                front = x if face == 'left' else w - 1 - x
                if front < 5 + max(0, y - 9) // 2:
                    px[y][x] = sk
        ear = 6 if face == 'left' else w - 8
        for y in range(6, 11):
            for dx in range(2):
                px[y][ear + dx] = S[3] if y in (6, 10) or (dx == 0) != (face == 'left') else deep
    if face == 'back':
        for y in range(h):
            px[y][w // 2 - 1], px[y][w // 2] = HG[1], HG[2]
    return px


def nose(face, w, h):
    """Long and strong, the bridge catching the light."""
    if face == 'front':
        return [[S[0], S[1]], [KEY['x'], S[1]], [S[0], S[2]], [S[2], S[3]]][:h]
    if face == 'bottom':
        return grid(w, h, S[3])
    px = grid(w, h, S[1] if lit(face) else S[2])
    for x in range(w):
        px[h - 1][x] = S[2] if lit(face) else S[3]
    return px


def band(face, w, h):
    if face in ('top', 'bottom'):
        return grid(w, h, CLEAR)
    px = knit(face, w, h, RU, seed=50)
    for x in range(w):
        if x % 6 in (1, 2):
            px[1][x] = PA[1] if lit(face) else PA[2]
    return px


QUILL = [
    "..w..",
    ".wWw.",
    ".wWW.",
    "wwWWg",
    "wgWWw",
    "wwWWg",
    "gwWWw",
    "wwWWg",
    "gwWww",
    "wwWwg",
    ".wWw.",
    ".gWg.",
    "..W..",
    "..k..",
]


def quill(face, w, h):
    """The pen she writes her maps with, stuck in her head band: a goose feather, its nib black with ink."""
    if face in ('front', 'back'):
        k = {'W': rgb('#f4f0e8'), 'w': rgb('#dcd6cc') if face == 'front' else rgb('#c4bdb2'), 'g': rgb('#a8a298'), 'k': INK, '.': CLEAR}
        return parse(QUILL, k)
    return [[rgb('#e8e2d8') if 1 < y < h - 1 else CLEAR for _ in range(w)] for y in range(h)]


def tail(face, w, h):
    """Her hair, tied back into a thick tail, wrapped in leather where it is tied."""
    px = strands(face, w, h, HG, tips=2 if face not in ('top', 'bottom') else 0)
    if face not in ('top', 'bottom'):
        for y in range(h):
            for x in range(w):
                if (x * 3 + y) % 7 == 0 and px[y][x][3]:
                    px[y][x] = HG[2]
        for y in range(1, 3):
            px[y] = [LT[1] if lit(face) else LT[2]] * w
    return px


# ------------------------------------------------------------------------------------------
# what she carries


def brass(face, w, h):
    return metal(GD)(face, w, h)


def tube(shades, bands=()):
    def paint(face, w, h):
        px = metal(shades)(face, w, h)
        if face not in ('top', 'bottom'):
            for y in bands:
                px[y % h] = [GD[2] if lit(face) else GD[3]] * w
        return px
    return paint


def lens(face, w, h):
    if face == 'top':
        return [[rgb('#cfefff') if 0 < x < w - 1 and 0 < y < h - 1 else GD[2] for x in range(w)] for y in range(h)]
    return metal(GD)(face, w, h)


def grip(face, w, h):
    px = grid(w, h, LT[2] if lit(face) else LT[3])
    for y in range(h):
        if y % 2 == 0:
            px[y] = [LT[1] if lit(face) else LT[2]] * w
    return px


def roll(seed):
    """A rolled chart: the parchment's spiral at its ends, a red ribbon round it."""
    def paint(face, w, h):
        if face in ('top', 'bottom'):
            px = grid(w, h, PA[1])
            cx, cy = (w - 1) / 2, (h - 1) / 2
            for y in range(h):
                for x in range(w):
                    if int(math.hypot(x - cx, y - cy) * 1.4) % 2:
                        px[y][x] = PA[3]
            return px
        px = grid(w, h, PA[1] if lit(face) else PA[2])
        for y in range(h):
            px[y][0] = PA[0] if lit(face) else PA[1]
            px[y][w - 1] = PA[2] if lit(face) else PA[3]
            if rnd(seed, y, 3, 6) == 0:
                px[y][w // 2] = INK                    # a line of the map shows through
        r = h // 2 + seed % 3
        px[r] = [ROUTE] * w
        return px
    return paint


def sheet(face, w, h):
    """A chart held open by its corner: the map on the side that faces out, the parchment's back on the other."""
    if face == 'right':
        px = chart(face, w, h, 13, rose=False)
        for y in range(h):
            px[y][w // 2] = tone(px[y][w // 2], 0.88)      # where it was folded
        for x in range(w):
            px[h // 2][x] = tone(px[h // 2][x], 0.88)
        px[h - 1][0] = px[h - 1][w - 1] = CLEAR
        return px
    if face == 'left':
        return [[PA[2] if (x + y) % 9 else PA[3] for x in range(w)] for y in range(h)]
    return grid(w, h, PA[1])


def satchel(face, w, h):
    px = kit.cloth(face, w, h, LT, 60)
    if face in ('top', 'bottom'):
        return px
    if face in ('front', 'left'):
        for x in range(w):                             # the flap
            px[3][x] = LT[3]
        for y in range(3):
            for x in range(w):
                px[y][x] = LT[0] if lit(face) else LT[1]
        px[3][w // 2], px[4][w // 2] = GD[1], GD[2]
    seam(px, LT[3], 1, "lrb")
    return px


def compass(face, w, h):
    if face != 'front':
        return metal(GD)(face, w, h)
    return [[GD[2] if x in (0, w - 1) or y in (0, h - 1) else ROUTE if (x, y) == (w // 2, 1) else rgb('#f4f0e4') for x in range(w)] for y in range(h)]


def chain(face, w, h):
    return [[GD[1] if y % 2 == 0 else GD[3] for _ in range(w)] for y in range(h)]


# ------------------------------------------------------------------------------------------
# the figure

BODY = Body("female", "slim", height=3)
HEAD = BODY.head(head)

FIGURE = Figure(
    "cartographer", BODY,
    bones=[     # name, parent, joint from the parent's joint, rotation at rest
        ("flap_r", "skirt", (-2.6, 0, -2.25), (-10, 0, 4)),        # the coat's front halves stand off her stride
        ("flap_l", "skirt", (2.6, 0, -2.25), (-14, 0, -4)),
        ("quill", "head", (-4.35, 6.5, 1.25), (-28, 0, 22)),        # her pen, tucked behind the band over her right ear
        ("satchel", "body", (-5.25, 1.5, 0), (0, 0, 6)),
        ("chart", "fore_r", (-0.5, -6, -0.5), None),
        ("spyglass", "fore_l", (0, -5.5, 0), None),
    ],
    parts=[     # box(bone, name, low corner from the bone's joint, size, painter)
        box("skirt", "tail_back", (-4.5, -10, 2), (9, 10, 0.5), panel(20, 'front')),
        box("skirt", "tail_r", (-4.5, -10, -2.25), (0.5, 10, 4.25), panel(21, 'left')),
        box("skirt", "tail_l", (4, -10, -2.25), (0.5, 10, 4.25), panel(22, 'right')),
        box("flap_r", "flap_r", (-1.9, -10, -0.5), (3.5, 10, 0.5), panel(23, 'back')),
        box("flap_l", "flap_l", (-1.6, -10, -0.5), (3.5, 10, 0.5), panel(24, 'back')),
        BODY.legs(trousers, trousers),
        BODY.over("shin", "boot", boot, out=0.35, rows=(-1, 7.5)),
        pair("shin", "toe", (-2.1, -7, -3.4), (4.2, 1.5, 1.6), toe),
        BODY.torso(torso),
        BODY.waist(waist),
        BODY.chest(chest),
        BODY.over("torso", "cape", cape, out=(0.7, 0.85), rows=(-0.5, 4)),
        box("cape", "cape_back", (-4.75, -8.5, 0.25), (9.5, 7.5, 0.4), cape_back),
        BODY.over("torso", "ruff", fur(WF), out=(0.2, 0.55), rows=(-1.5, 0.25)),
        box("body", "hood", (-3.25, 10.75, 2.4), (6.5, 2.75, 2.5), hood),
        box("chest", "compass", (-0.75, -3, -1.3), (1.5, 1.5, 0.3), compass),
        box("chest", "compass_chain", (-0.25, -1.5, -1.2), (0.5, 1.5, 0.2), chain),
        HEAD,
        box("head", "nose", (-0.5, 2.5, -5.25), (1, 2, 1.25), nose),
        box("head", "band", (-4.3, 6.25, -4.3), (8.6, 1.5, 8.6), band),
        box("hair", "tail", (-1.1, -5, -0.4), (2.2, 6.5, 1.6), tail),
        box("quill", "quill", (-1.25, -1, -0.15), (2.5, 7, 0.3), quill),
        BODY.arms(sleeve, forearm),
        BODY.over("arm", "cape_arm", cape_arm, out=((0.55, 0.1), 0.6), rows=(-0.4, 2.25)),
        # the satchel at her right hip, charts sticking out of it
        box("satchel", "satchel", (-1, -5, -1), (2, 4.5, 5), satchel),
        box("satchel", "roll_a", (-0.6, -2.5, -0.3), (1.2, 6, 1.2), roll(1)),
        box("satchel", "roll_b", (-0.5, -2.5, 1.7), (1, 5, 1), roll(2)),
        # the chart in her right hand, open
        box("chart", "chart", (-0.6, -6, -3.5), (0.25, 6.5, 7), sheet),
        # the spyglass, drawn out, pointing the way
        box("spyglass", "glass_grip", (-0.9, -2, -0.9), (1.8, 3.5, 1.8), grip),
        box("spyglass", "glass_a", (-0.75, -5.5, -0.75), (1.5, 3.5, 1.5), tube(GD, (0,))),
        box("spyglass", "glass_b", (-0.6, -8.25, -0.6), (1.2, 2.75, 1.2), tube(GD, (0,))),
        box("spyglass", "glass_c", (-1, -9.25, -1), (2, 1, 2), lens),
        box("spyglass", "glass_eye", (-0.65, 1.5, -0.65), (1.3, 1, 1.3), brass),
        face(HEAD, FACE, KEY, EYES, MOUTHS, eyes_at=(1, 6), mouth_at=(4, 11)),
    ],
    sway={
        "skirt": {"x": (2, 1.2, 1.6, 0), "z": (0, 1, 1.9, 0.4)},
        "flap_r": {"x": (0, 2, 1.6, 0.5), "z": (0, 1.5, 1.3, 0)},
        "flap_l": {"x": (0, 2, 1.6, 1.2), "z": (0, 1.5, 1.3, 0.8)},
        "cape": {"x": (-2, 1.5, 1.6, 0.3)},
        "hair": {"x": (-6, 3, 1.6, 0.6), "z": (0, 3, 1.2, 0)},
        "quill": {"x": (0, 1.5, 2.2, 0.3)},
        "satchel": {"z": (0, 2, 1.6, 0.9)},
        "chart": {"z": (0, 2, 1.4, 0.2)},
    },
    upright={"chart": (0, 0, 0)},              # the open chart hangs from her fist
)
