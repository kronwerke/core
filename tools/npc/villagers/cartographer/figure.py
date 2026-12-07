"""The cartographer as data: colours, the painted texture, bones and boxes.

The tallest of the villagers and the most travelled: a lean woman past fifty, her face dark
and lined by wind, grey eyes narrowed from looking far, salt and pepper hair tied back under
a knitted band. A long slate blue coat split for riding, a fur hood thrown back, and over her
shoulders a cape that is one of her own maps, inked coasts and a red route across it. She
points ahead with the spyglass in her left hand, an open chart hangs from her right, more
are rolled in the satchel at her hip, and she is already half turned to go. The bones she
adds to the shared ones are the coat's front flaps, her quill, the satchel, the hood, the lower
end of her tail, the chart and the spyglass.
"""
import math

import kit
from body import Body
from kit import CLEAR, Figure, box, face, fur, grid, knit, lit, metal, pair, parse, ramp, rgb, rnd, seam, tone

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
    'n': rgb('#4a4440'), 'K': rgb('#1c1512'),
    'W': rgb('#f4f0ea'), 'w': rgb('#d6cec4'), 'D': rgb('#2a3644'), 'I': rgb('#6c8496'), 'i': rgb('#bcd0dc'),
    'r': rgb('#ac6050'), 'L': rgb('#5a2a22'), 'l': rgb('#a2604c'), 'p': rgb('#7a4234'), 'M': rgb('#2a120e'), 'T': rgb('#f2eadc'),
    'f': rgb('#8c5a3c'), '.': CLEAR,
}

# ------------------------------------------------------------------------------------------
# painting


def mix(a, b):
    """The colour half way between two."""
    return tuple((p + q) // 2 for p, q in zip(a, b))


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
        cx, cy = w // 2, h - 4                          # low in the middle, below the hood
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


def flap(seed, edge):
    """A front half of the coat's skirt: slate wool falling in two folds that open towards the hem, its
    front edge (the side named `edge`, where the two halves meet) faced with the dark lining and piped,
    the hem stitched, the lining behind."""
    under = panel(seed, 'back')

    def paint(face, w, h):
        px = under(face, w, h)
        if face != 'front':
            return px
        for c in (w // 3, 2 * w // 3):                 # the folds, from below the belt to the hem
            for y in range(3, h - 1):
                x = c + (y - 3) // 7 * (1 if c > w // 2 else -1)
                if 0 < x < w - 1:
                    px[y][x] = SL[2] if y < h // 2 else SL[3]
                    if y >= h // 2:
                        px[y][x + 1] = SL[0]           # deeper and lit beside as it opens
        e, step = (w - 1, -1) if edge == 'left' else (0, 1)
        for y in range(h):
            px[y][e] = TR[1] if y < h - 1 else TR[2]   # the facing, turned out at the front edge
            px[y][e + step] = SL[3]                    # the piping beside it
        return px
    return paint


def sleeve(face, w, h):
    return coat(5)(face, w, h)


def forearm(face, w, h):
    """The sleeve, its cuff turned back, and a riding glove closed round what she holds.

    As the arm hangs, 'front' is the thumb's side, 'bottom' the end of the fist, the outer side the back of
    the hand and the inner side the palm. The fist shows its curled fingers end on, the thumb laid over
    the first of them, the knuckles standing in a row; the glove's back is stitched in three lines."""
    if face == 'bottom':                               # the curled fingers, one above the other, creased between
        px = [[LT[0] if y % 2 == 0 else LT[3] for x in range(w)] for y in range(h)]
        for y in range(h):
            px[y][0], px[y][w - 1] = LT[1], LT[3]
        for x in range(1, w - 1):
            px[0][x] = LT[1]                           # the thumb's tip over the first finger
        return px
    px = coat(6)(face, w, h)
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
        px[h - 6][x] = LT[0] if lit(face) else LT[1]   # the glove's cuff
    if face in ('right', 'left'):                      # the back of the hand and the palm
        for x in range(w):
            px[h - 2][x] = (LT[0] if x % 2 == 0 else LT[3]) if lit(face) else (LT[1] if x % 2 == 0 else LT[3])
            px[h - 1][x] = LT[2] if lit(face) else LT[3]
        for x in (1, 3, 5):
            if x < w - 1:
                for y in range(h - 5, h - 3):
                    px[y][x] = LT[2] if lit(face) else LT[3]          # stitched lines down the back
    elif face == 'front':                              # the thumb along the side of the fist
        for y in range(h - 4, h):
            for x in range(1, 4):
                px[y][x] = LT[0] if x == 1 else LT[1]
            px[y][4] = LT[3]
        px[h - 1][2] = LT[2]
    else:
        for x in range(w):
            px[h - 1][x] = LT[3]
            px[h - 2][x] = LT[2] if x % 3 else LT[3]
    return px


def trousers(face, w, h):
    return kit.cloth(face, w, h, TR, 20)


DUST = rgb('#8a7a66')                          # the road's dust on her boots


def boot(face, w, h):
    """A tall riding boot, buckled at the top: the leather polished to a shine down its round towards the
    light, creased at the ankle, a seam up its back, dusty and scuffed at the foot."""
    px = kit.cloth(face, w, h, LT, 21)
    if face in ('top', 'bottom'):
        return grid(w, h, LT[3] if face == 'bottom' else TR[2])
    for x in range(w):
        px[0][x] = LT[0] if lit(face) else LT[1]
        px[1][x] = LT[2] if lit(face) else LT[3]
        px[h - 1][x] = LT[3]
        if x % 3 == 1:
            px[h - 4][x] = LT[2]                       # creases
            px[h - 5][x + 1 if x + 1 < w else x] = LT[2]
        if (x * 5) % 7 < 3:
            px[h - 2][x] = DUST if lit(face) else tone(DUST, 0.8)
    if lit(face):                                      # the shine, broken where it creases
        for y in range(4, h - 5):
            px[y][1] = LT[0]
            if y % 4 == 0:
                px[y][2] = LT[0]
    if face == 'back':
        for y in range(2, h - 1):
            px[y][w // 2] = LT[3]
    if face in ('left', 'right'):                      # a strap and buckle
        for x in range(w):
            px[3][x] = LT[3]
        px[3][w // 2], px[3][w // 2 + 1] = GD[1], GD[2]
    return px


def toe(face, w, h):
    px = kit.cloth(face, w, h, LT, 22)
    if face == 'bottom':
        return grid(w, h, LT[3])
    if face == 'top':                                  # the toe cap's shine
        for x in range(1, w - 1):
            px[0][x] = LT[0]
        return px
    for x in range(w):
        px[h - 1][x] = LT[3]
        if (x * 5) % 7 < 3:
            px[h - 2][x] = DUST if lit(face) else tone(DUST, 0.8)
    return px


def hood(face, w, h):
    """The hood thrown back, lying on her shoulders: slate wool, a seam down its middle, two folds running
    from where it hangs off her neck down to its point, the fur of its lining towards her."""
    if face == 'front':
        return fur(WF)(face, w, h)
    px = coat(30)(face, w, h)
    if face in ('top', 'bottom'):
        return px
    for x in range(w):                                 # in the shadow of the rolled rim above it
        px[0][x] = SL[3]
        px[1][x] = SL[2] if lit(face) else SL[3]
    if face == 'back':
        cx = w // 2
        for y in range(2, h):
            px[y][cx] = SL[3]                          # the seam
            if y % 2 == 0:
                px[y][cx - 1] = SL[2]
            for x in (2 + y // 3, w - 3 - y // 3):     # the folds draw together towards the point
                if 0 < x < w - 1 and x != cx:
                    px[y][x] = SL[3]
                    if x + 1 < w and x + 1 != cx:
                        px[y][x + 1] = SL[0]
    return px


def hood_point(face, w, h):
    px = coat(31)(face, w, h)
    if face in ('front', 'back', 'left', 'right'):
        for x in range(w):
            px[h - 1][x] = SL[3]
        px[h - 1][0] = px[h - 1][w - 1] = CLEAR
        if face == 'back':
            for y in range(h):
                px[y][w // 2] = SL[3]
    return px


def rim(face, w, h):
    """The hood's opening, rolled over at the back of her neck: the fur of its lining all round, and from
    above the dark inside of the hood."""
    px = fur(WF)(face, w, h)
    if face == 'top':
        for y in range(2, h - 1):
            for x in range(2, w - 2):
                px[y][x] = WF[3] if (x + y) % 5 else WF[2]
    if face == 'back':                                 # the slate edge of the hood under the fur rolled over it
        for y in range(h - 2, h):
            for x in range(w):
                px[y][x] = SL[2] if y == h - 2 else SL[3]
    return px


# the face, as you look at her; her nose stands before it as a box of its own, her head band hides rows 1 to 3.
# Her hair shows at the temples, the brows are thin, the lids end in a flick of lash, fine lines run
# out from the corners of her eyes and from her nose to her mouth, the lips are full and dark.
FACE = [
    "ehehHeheehHehehe",
    "heHeeheHeeheHeeh",
    "hHheHehHeHheHehh",
    "hehbbbbbbbbbbheh",
    "hhbaaaaccaaaabhh",
    "hbnnnnbaabnnnnbh",
    "hKbbbbbaabbbbbKh",
    "hKKKKcbaabcKKKKh",
    "hcWDIwbaabWDIwcc",
    "hfccccbaabccccfb",
    "hcaaabbaabbaaacb",
    "bbbbcbbbbbbcbbbb",
    "bbbbcpLLLLpcbbbb",
    "cbbbbbllllbbbbbc",
    "ccbbbbbccbbbbbcc",
    "ddccbbbbbbbbccdd",
]
# her eyes are narrowed from looking far; what can lie over them (columns 1 to 14, rows 6 to 9) and over the mouth (columns 4 to 11, rows 11 to 14)
EYES = {
    "eyes_shut": ["bbbbbbaabbbbbb", "bbbbbbaabbbbbb", "KKKKKbaabKKKKK", "bccccbaabccccb"],
    "eyes_happy": ["bbbbbbaabbbbbb", "bbKKbbaabbKKbb", "bKbbKbaabKbbKb", "bccccbaabccccb"],
    "eyes_half": ["bbbbbbaabbbbbb", "bbbbbbaabbbbbb", "KKKKKbaabKKKKK", "bwDIwbaabwDIwb"],
    "eyes_wide": ["bKKKKbaabKKKKb", "KWDDWbaabWDDWK", "bWIiWbaabWIiWb", "bccccbaabccccb"],
    "eyes_left": ["KbbbbbaabbbbbK", "KKKKKbaabKKKKK", "KDIWwbaabDIWwK", "bccccbaabccccb"],
    "eyes_right": ["KbbbbbaabbbbbK", "KKKKKbaabKKKKK", "KWwIDbaabWwIDK", "bccccbaabccccb"],
}
MOUTHS = {
    "mouth_open": ["cbbbbbbc", "cpLLLLpc", "blLMMLlb", "bbllllbb"],
    "mouth_wide": ["cLLLLLLc", "LMTTTTML", "bLMMMMLb", "bbllllbb"],
    "mouth_o": ["cbbbbbbc", "bbpLLpbb", "bblMMlbb", "bbbllbbb"],
    "mouth_grin": ["cbbbbbbc", "LTTTTTTL", "blLLLLlb", "bbbccbbb"],
    "mouth_pout": ["cbbbbbbc", "bbbbbbbb", "bbpLLpbb", "bbbllbbb"],
    "mouth_chew": ["cbbbbbbc", "cbbbbbbr", "bbpLLLpr", "bbbllbbb"],          # shut, a cheek full, to one side
    "mouth_chew2": ["cbbbbbbc", "rbbbbbbc", "rpLLLpbb", "bbbllbbb"],         # and to the other
    "mouth_smile": ["cbbbbbbc", "LbbbbbbL", "bLllllLb", "bbbccbbb"],
}


GREY = ramp('#e2dcd4', '#c2bcb4', '#a29c94', '#848079', '#67625c', '#47433f', '#2c2926')     # her hair, light to deep, in finer steps


def pulled(px, face, strand, shade, inside=lambda x, y: True):
    """Hair drawn back tight, salt and pepper. `shade(x, y)` gives the hair's form (steps darker than its
    middle grey: the crown that catches the light, the sides that turn away, the shadow at the nape);
    `strand(x, y)` says which strand a pixel lies on and how far along it: every few a faint parting runs
    along them, and here and there a short strand of the light or the dark she had shows. `inside(x, y)` says which pixels are hair."""
    base = 2 if lit(face) else 3
    for y in range(len(px)):
        for x in range(len(px[0])):
            if not inside(x, y):
                continue
            across, along = strand(x, y)
            k = base + shade(x, y)
            r = rnd(int(across + 50), int(along + 50) // 3, 7, 11)
            if r == 0:
                k += 2                                 # a dark one
            elif r in (1, 2):
                k -= 1                                 # a light one
            elif round(across) % 4 == 0 and int(along) % 5:
                k += 1                                 # the parting between two locks, drawn along them
            px[y][x] = GREY[max(0, min(6, round(k)))]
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
    px = grid(w, h, HG[1])
    if face == 'top':                                  # combed straight back from the brow
        return pulled(px, face, lambda x, y: (x, y), lambda x, y: -1 if 4 < x < w - 5 and y < h // 2 else 0)
    if face == 'back':                                 # every strand runs down to the tail, tied low at the back
        cx, low = (w - 1) / 2, h + 2

        def form(x, y):                                # lit across the crown, turning away at either side, deep at the nape
            return (-1 if 2 < y < 7 and abs(x - cx) < 5 else 0) + (1 if abs(x - cx) > 6 else 0) + (1 if y > 12 else 0)
        return pulled(px, face, lambda x, y: ((x - cx) * low / (low - y), y), form)

    # the sides: the hair is pulled back over the ear, so the temple, the cheek, the ear and the jaw are bare
    def front(x):
        return x if face == 'left' else w - 1 - x      # how far back from the face

    def line(y):                                       # the hairline runs back and down to the nape, a little uneven
        return 2 + max(0, y - 4) * 0.75 + (0.6 if y % 3 == 1 else 0)

    def form(x, y):                                    # lit high at the front, turning away at the back, deep at the nape
        f = front(x)
        return (-1 if y < 6 and f < 9 else 0) + (1 if f > 12 else 0) + (1 if y > 12 else 0)
    pulled(px, face, lambda x, y: (y - 0.45 * front(x), front(x)), form, lambda x, y: front(x) >= line(y))
    cheek(px, face, lambda f, y: f < line(y), (5, 7))
    for y in (4, 6):                                   # loose hairs at the temple
        px[y][1 if face == 'left' else w - 2] = GREY[2]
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


def hoop(face, w, h):
    """A small brass ring in her ear."""
    if face in ('left', 'right'):
        return [[CLEAR if 0 < x < w - 1 and 0 < y < h - 1 else GD[1] if y < h - 1 else GD[2] for x in range(w)] for y in range(h)]
    return grid(w, h, GD[1] if lit(face) else GD[2])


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
    """Her hair where it is tied back at the nape, wrapped in leather."""
    px = pulled(grid(w, h, HG[1]), face, lambda x, y: (x, y), lambda x, y: 1 if x in (0, w - 1) else 0)
    if face not in ('top', 'bottom'):
        for y in range(1, 3):
            px[y] = [LT[1] if lit(face) else LT[2]] * w
            px[y][0 if lit(face) else w - 1] = LT[0] if lit(face) else LT[3]
    return px


def tail_end(face, w, h):
    """The rest of her tail, lying over the hood and thinning to its ragged end."""
    px = pulled(grid(w, h, HG[1]), face, lambda x, y: (x, y), lambda x, y: 1 if x in (0, w - 1) else 0)
    if face in ('top', 'bottom'):
        return px
    for i, y in enumerate(range(h - 3, h)):
        for x in range(w):
            if (x * 5 + i * 3) % 7 < 1 + 2 * i:
                px[y][x] = CLEAR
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
    """A chart held open by the middle of its edge: the map on the side that faces out, creased where it was
    folded; on the other side the parchment's back, the ink showing through faintly."""
    if face in ('right', 'left'):
        px = chart(face, w, h, 13, rose=False)
        if face == 'left':                             # the same map seen through the parchment, the wrong way round
            px = [[tuple(int(a * 0.35 + b * 0.65) for a, b in zip(c[:3], PA[2][:3])) + (255,) for c in reversed(row)] for row in px]
        for y in range(h):
            px[y][w // 2] = tone(px[y][w // 2], 0.86)      # where it was folded
        for x in range(w):
            px[h // 2][x] = tone(px[h // 2][x], 0.86)
        return px
    return grid(w, h, PA[1] if face == 'top' else PA[2])


def curl(face, w, h):
    """The chart's lower edge, curled up on itself: the parchment's spiral at either end."""
    if face in ('front', 'back'):
        return [[PA[3] if (x, y) == (1, 1) else PA[0] if y == 0 else PA[2] if x == w - 1 or y == h - 1 else PA[1] for x in range(w)] for y in range(h)]
    px = grid(w, h, PA[1] if lit(face) else PA[2])
    for x in range(w):
        if x % 5 == 2:
            px[h // 2][x] = INK                        # a line of the map rolled in
        if face == 'bottom':
            px[h - 1][x] = PA[3]
    return px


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
        # the coat's front halves, hung from where they meet under the belt: closed there, they part as they fall
        # and stand off her stride
        ("flap_r", "skirt", (-0.1, 0, -2.4), (-10, 0, 7)),
        ("flap_l", "skirt", (0.1, 0, -2.3), (-19, 0, -7)),
        ("quill", "head", (-4.35, 6.5, 1.25), (-28, 0, 22)),        # her pen, tucked behind the band over her right ear
        ("satchel", "body", (-5.25, 1.5, 0), (0, 0, 6)),
        ("hood", "cape", (0, 1.25, 0.4), None),                    # thrown back, it lies over the map on her shoulders
        ("hair", "head", (0, 1, 4.4), None),                       # her tail, tied at the nape
        ("tail_low", "hair", (0, -1.5, 1.6), (4, 0, 0)),           # and laid over the hood
        ("chart", "fore_r", (-0.5, -6, -0.5), (0, 40, 0)),          # turned so its map faces out
        ("spyglass", "fore_l", (0, -5.5, 0), None),
    ],
    parts=[     # box(bone, name, low corner from the bone's joint, size, painter)
        box("skirt", "tail_back", (-4.5, -10, 2), (9, 10, 0.5), panel(20, 'front')),
        box("skirt", "tail_r", (-4.5, -10, -2.25), (0.5, 10, 4.25), panel(21, 'left')),
        box("skirt", "tail_l", (4, -10, -2.25), (0.5, 10, 4.25), panel(22, 'right')),
        box("flap_r", "flap_r", (-4.4, -10, -0.5), (4.65, 10, 0.5), flap(23, 'left')),
        box("flap_l", "flap_l", (-0.25, -10, -0.5), (4.65, 10, 0.5), flap(24, 'right')),
        BODY.legs(trousers, trousers),
        BODY.over("shin", "boot", boot, out=0.35, rows=(-1, 7.5)),
        pair("shin", "toe", (-2.1, -7, -3.4), (4.2, 1.5, 1.6), toe),
        BODY.torso(torso),
        BODY.waist(waist),
        BODY.chest(chest),
        BODY.over("torso", "cape", cape, out=(0.7, 0.85), rows=(-0.5, 4)),
        box("cape", "cape_back", (-4.75, -8.5, 0.25), (9.5, 7.5, 0.4), cape_back),
        box("hood", "hood_rim", (-5.25, -1.5, -1.9), (10.5, 2.5, 4.4), rim),
        # its sides come forward over her shoulders, so the fur shows either side of her neck from the front
        box("hood", "hood_side_r", (-5.25, -1.5, -5.8), (1.25, 2.5, 3.9), rim),
        box("hood", "hood_side_l", (4, -1.5, -5.8), (1.25, 2.5, 3.9), rim),
        box("hood", "hood", (-3.25, -5.75, 0.3), (6.5, 4.5, 2.25), hood),
        box("hood", "hood_point", (-1.25, -7, 0.6), (2.5, 1.25, 1.75), hood_point),
        box("chest", "compass", (-0.75, -3, -1.3), (1.5, 1.5, 0.3), compass),
        box("chest", "compass_chain", (-0.25, -1.5, -1.2), (0.5, 1.5, 0.2), chain),
        HEAD,
        box("head", "nose", (-0.5, 2.5, -5.25), (1, 2, 1.25), nose),
        box("head", "hoop_r", (-4.3, 0.75, -1.75), (0.3, 1.25, 1.25), hoop),
        box("head", "hoop_l", (4, 0.75, -1.75), (0.3, 1.25, 1.25), hoop),
        box("head", "band", (-4.3, 6.25, -4.3), (8.6, 1.5, 8.6), band),
        box("hair", "tail", (-1.1, -1.75, -0.4), (2.2, 2.75, 1.6), tail),
        box("tail_low", "tail_low", (-1, -4.5, -0.6), (2, 4.75, 1.5), tail_end),
        box("quill", "quill", (-1.25, -1, -0.15), (2.5, 7, 0.3), quill),
        BODY.arms(sleeve, forearm),
        BODY.over("arm", "cape_arm", cape_arm, out=((0.55, 0.1), 0.6), rows=(-0.4, 2.25)),
        # the satchel at her right hip, charts sticking out of it
        box("satchel", "satchel", (-1, -5, -1), (2, 4.5, 5), satchel),
        box("satchel", "roll_a", (-0.6, -2.5, -0.3), (1.2, 6, 1.2), roll(1)),
        box("satchel", "roll_b", (-0.5, -2.5, 1.7), (1, 5, 1), roll(2)),
        # the chart in her right hand, open
        box("chart", "chart", (-0.6, -6, -3.5), (0.25, 6.5, 7), sheet),
        box("chart", "chart_curl", (-1.2, -6.9, -3.5), (1.25, 1.25, 7), curl),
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
