"""The clockmaker as data: colours, the painted texture, bones and boxes.

The smallest man in the village and the oldest, bent and exact. A wine red coat with gold
piping and brass buttons, an ermine collar, a green brocade waistcoat across which his watch
chain runs; a round velvet cap with a gold tassel, half-moon spectacles, a white moustache
that curls up past his cheeks. He leans on a brass winding key as tall as his legs and holds
his watch out to whoever comes, open. The bones he adds to the shared ones are the cap's
tassel, the key and the watch.
"""
import kit
from body import Body
from kit import CLEAR, Figure, box, disc, face, grid, lit, metal, pair, parse, ramp, rgb, rnd, tone

# ------------------------------------------------------------------------------------------
# colours

WN = ramp('#c24a5e', '#982f45', '#702233', '#4a1621')       # the coat's wine red velvet
B = ramp('#fff0b0', '#ecc05a', '#bf8a30', '#7e561c')        # brass and gold
ER = ramp('#ffffff', '#eef0f4', '#d0d5de', '#aab2c0')       # ermine
ET = rgb('#202026')                                         # the ermine's black tail tips
GR = ramp('#5e9a76', '#3f7656', '#2c5640', '#1c3a2b')       # the waistcoat's green brocade
TR = ramp('#5d5e6c', '#464753', '#33343e', '#22232a')       # trousers, a dark grey
SP = ramp('#fbf8f0', '#e6e0d2', '#c6beac', '#9c9584')       # spats
BL = ramp('#55586a', '#33353f', '#22242b', '#141519')       # polished black shoes
WO = ramp('#b6b2ac', '#94908a', '#75716c', '#55524e')       # grey wool gloves
HW = ramp('#ffffff', '#e4e8ee', '#c2c9d4', '#98a1b0')       # hair, silver white
S = ramp('#ffe6d8', '#f6cdb9', '#dfac98', '#bd8a7c')        # skin, pale and thin with age
DIAL = rgb('#fffaf0')
KEY = {
    'a': S[0], 'b': S[1], 'c': S[2], 'd': S[3],
    'V': HW[0], 'v': HW[1], 'u': HW[2], 'x': HW[3],
    'K': rgb('#4a3a3a'), 'W': rgb('#ffffff'), 'w': rgb('#e2dcd6'),
    'D': rgb('#2e1c12'), 'I': rgb('#8a5a30'), 'i': rgb('#fff0c8'),
    'r': rgb('#f4a8a0'), 'n': rgb('#e88c86'),
    'L': rgb('#b8706e'), 'M': rgb('#4e1e24'), 'l': rgb('#dc8c8c'), 'T': rgb('#fffaf0'),
    'G': B[1], 'g': B[2], 'e': rgb('#dcecf4'), '.': CLEAR,
}

# ------------------------------------------------------------------------------------------
# painting


def velvet(seed):
    """The coat's velvet: soft, its nap catching the light in a sheen along the lit edge."""
    def paint(face, w, h):
        px = kit.cloth(face, w, h, WN, seed)
        if face in ('front', 'right') and w > 4:
            for y in range(h):
                px[y][1] = tone(WN[0], 1.04)
        return px
    return paint


def piping(px, colour, sides="lr"):
    h, w = len(px), len(px[0])
    for y in range(h):
        if "l" in sides:
            px[y][0] = colour
        if "r" in sides:
            px[y][w - 1] = colour


def brocade(x, y):
    """The waistcoat's green, a small gold flower woven into it here and there."""
    if (x + 2 * y) % 6 == 0 and y % 2 == 0:
        return B[2]
    return GR[0] if (x + y) % 4 == 1 else GR[1]


# his sign, embroidered in gold between his shoulders: a solid wheel with eight square teeth round a hole for its
# arbor, as big as the coat leaves room for below the collar. Spokes as thin as a thread read as a cross or a crest,
# windows between them as a flower.
GEAR = [
    ".....###.....",
    "..##.###.##..",
    "..#########..",
    "...#######...",
    ".###########.",
    "#####...#####",
    "#####.o.#####",
    "#####...#####",
    ".###########.",
    "...#######...",
    "..#########..",
    "..##.###.##..",
    ".....###.....",
]


def torso(face, w, h):
    px = velvet(1)(face, w, h)
    if face == 'front':
        cx = w // 2
        for y in range(h):                                  # the coat stands open on the waistcoat
            half = 3 if y < h - 3 else 2
            for x in range(cx - half, cx + half):
                px[y][x] = brocade(x, y)
            px[y][cx - half - 1], px[y][cx + half] = B[1], B[2]       # gold piping along the edge
        for y in range(1, h, 3):
            px[y][cx], px[y][cx - 1] = B[0], B[2]           # the waistcoat's buttons
        for x, y in ((cx - 2, h - 3), (cx - 3, h - 4), (cx - 4, h - 5), (cx - 5, h - 5)):      # the watch chain, across to the hand
            px[y][x] = B[0]
        for y in (2, 5, 8):                                 # brass buttons on the coat
            if y < h:
                px[y][1], px[y][w - 2] = B[1], B[2]
    return px


def waist(face, w, h):
    px = velvet(2)(face, w, h)
    if face == 'front':
        cx = w // 2
        for y in range(h):
            for x in range(cx - 2, cx + 2):
                px[y][x] = brocade(x, y + 2)
            px[y][cx - 3], px[y][cx + 2] = B[1], B[2]
        for x in range(cx - 2, cx + 2):                     # the waistcoat's points
            px[h - 1][x] = GR[3] if x in (cx - 1, cx) else GR[2]
        px[1][cx - 1], px[1][cx] = B[0], B[2]
        px[2][cx - 4], px[2][cx - 5] = B[0], B[1]           # the watch pocket and the chain's end
    if face == 'back':                                      # where the tails part, two buttons over the parting
        for y in range(h):
            px[y][w // 2] = WN[3]
        px[h - 2][w // 2 - 2], px[h - 2][w // 2 + 1] = B[1], B[2]
    return px


def gear(face, w, h):
    """The gear in gold thread on his back: each stitch lit along its upper edge and shaded along its lower one,
    a stitch of shadow where the thread lies on the velvet."""
    if face != 'back':
        return grid(w, h, CLEAR)
    n = len(GEAR)
    on = lambda x, y: 0 <= x < n and 0 <= y < n and GEAR[y][x] != '.'
    px = grid(w, h, CLEAR)
    for y in range(n):
        for x in range(n):
            ch = GEAR[y][x]
            if ch == 'o':
                px[y][x] = WN[3]
            elif ch == '.':
                if on(x + 1, y) or on(x, y - 1):
                    px[y][x] = tone(WN[2], 0.9)             # the thread's shadow on the velvet, below it and away from the light
            elif not on(x, y - 1) or not on(x + 1, y):     # seen from behind, the light comes from the upper right
                px[y][x] = B[0]
            elif not on(x, y + 1) or not on(x - 1, y):
                px[y][x] = B[2]
            else:
                px[y][x] = B[1]
    for x, y in ((5, 4), (6, 4), (7, 4), (4, 5), (4, 6), (4, 7), (8, 5), (8, 6), (8, 7), (5, 8), (6, 8), (7, 8)):
        if GEAR[y][x] == '#':
            px[y][x] = B[2]                                 # a ring of darker thread round the hole
    for x, y in ((4, 0), (8, 0), (4, 12), (8, 12), (0, 4), (0, 8), (12, 4), (12, 8), (4, 1), (8, 1), (4, 11), (8, 11),
                 (1, 4), (1, 8), (11, 4), (11, 8)):
        px[y][x] = WN[3]                                    # the notches between the teeth, stitched dark so each tooth stands apart
    return px


def collar(face, w, h):
    """Ermine: white in soft locks, the black tips of the tails set in a pattern."""
    if face == 'bottom':
        return grid(w, h, ER[3])
    shades = ER if lit(face) or face == 'top' else ER[1:] + [ER[3]]
    px = [[shades[1] if (y + (x // 3) % 2) % 3 == 2 else shades[0] for x in range(w)] for y in range(h)]     # soft locks, not speckle
    for y in range(h):
        for x in range(w):
            if face != 'top' and y == h - 1:
                px[y][x] = shades[2]
            if (x + 2 * y) % 7 == 3 and (y % 3 == 1):
                px[y][x] = ET
                if y + 1 < h and face != 'top':
                    px[y + 1][x] = shades[2]
    return px


def sleeve(face, w, h):
    px = velvet(3)(face, w, h)
    return px


def forearm(face, w, h):
    """The sleeve, its gold-trimmed cuff, and a hand in a grey glove with the fingertips cut off for fine work. Seen
    end on, the fist shows the glove over the knuckles and the bare fingers curled under it, so it reads as a hand."""
    px = velvet(4)(face, w, h)
    if face == 'top':
        return grid(w, h, WN[2])
    if face == 'bottom':
        out = []
        for y in range(h):
            row = []
            for x in range(w):
                if y < 2:
                    c = WO[1] if y == 0 else WO[2]          # the glove over the knuckles
                else:
                    c = S[3] if x % 2 == 1 and x < w - 1 else S[1] if y < h - 1 else S[2]     # a finger each, a crease between
                row.append(c)
            out.append(row)
        return out
    for y in range(h - 4, h):
        for x in range(w):
            px[y][x] = WO[1] if lit(face) else WO[2]
        px[y][0] = WO[0] if lit(face) else WO[1]
        px[y][w - 1] = WO[2] if lit(face) else WO[3]
    for x in range(w):
        px[h - 4][x] = WO[2] if lit(face) else WO[3]        # the glove's ribbed edge
        if face == 'front':
            px[h - 3][x] = WO[2] if x % 2 else WO[1]        # its seams run down to the fingers
        px[h - 2][x] = (WO[0] if x % 2 == 0 else WO[1]) if lit(face) else WO[2]       # the knuckles
        px[h - 1][x] = (S[1] if x % 2 == 0 or face in ('left', 'right') else S[3]) if lit(face) else (S[2] if x % 2 == 0 else S[3])     # the bare fingers
    return px


def cuff(face, w, h):
    """A turned-back cuff, gold at both edges, with two small buttons."""
    px = velvet(5)(face, w, h)
    if face in ('top', 'bottom'):
        return px
    for x in range(w):
        px[0][x] = B[1] if lit(face) else B[2]
        px[h - 1][x] = B[2] if lit(face) else B[3]
    if face in ('front', 'right', 'left'):
        px[h // 2][w // 2 - 1], px[h // 2][w // 2 + 1] = B[0], B[1]
    return px


def tail(seed, side):
    """A tail of the coat, cut to a point: velvet, gold piping along its outer edge, a button at the top, dark lining inside."""
    def paint(face, w, h):
        px = velvet(seed)(face, w, h)
        if face in ('top', 'bottom'):
            return px
        if face == 'front':
            px = [[WN[3] for _ in range(w)] for _ in range(h)]
        outer = (w - 1) if (side == 'r') == (face == 'back') else 0
        if face in ('back', 'front'):
            for y in range(h):
                px[y][0 if outer == 0 else w - 1] = B[2] if face == 'back' else WN[3]
            px[1][w // 2] = B[1]
            for y in range(h - 2 * (w - 1), h):             # cut away from the inner side to a point at the outer
                cut = (y - (h - 2 * (w - 1)) + 2) // 2
                for i in range(min(cut, w - 1)):
                    px[y][w - 1 - i if outer == 0 else i] = CLEAR
        else:
            for x in range(w):
                px[h - 1][x] = CLEAR
        return px
    return paint


def thigh(face, w, h):
    px = kit.cloth(face, w, h, TR, 8)
    if face not in ('top', 'bottom'):
        for y in range(h):
            px[y][w // 2] = TR[2] if lit(face) else TR[3]   # a crease, pressed sharp
    return px


def shin(face, w, h):
    px = kit.cloth(face, w, h, TR, 9)
    if face in ('top', 'bottom'):
        return px
    for y in range(h):
        px[y][w // 2] = TR[2] if lit(face) else TR[3]
    top = h - 6                                             # the spats, buttoned at the side
    for y in range(top, h):
        for x in range(w):
            px[y][x] = SP[1] if lit(face) else SP[2]
        px[y][0] = SP[0] if lit(face) else SP[1]
        px[y][w - 1] = SP[2] if lit(face) else SP[3]
    for x in range(w):
        px[top][x] = SP[0] if lit(face) else SP[1]
        px[h - 1][x] = BL[2]
    if face in ('left', 'right'):
        for y in range(top + 1, h - 1, 2):
            px[y][w // 2] = BL[1]
    return px


def shoe(face, w, h):
    px = kit.cloth(face, w, h, BL, 11)
    if face == 'bottom':
        return grid(w, h, BL[3])
    if face == 'top':
        px[h - 1][1] = BL[0]
        for x in range(w // 2 - 1, w // 2 + 1):
            px[0][x] = B[1]                                 # the buckle
        return px
    for x in range(w):
        px[h - 1][x] = BL[3]
    if face == 'front':
        px[0][1], px[0][2] = BL[0], tone(BL[0], 1.3)        # the shine
    return px


def cap(face, w, h):
    """The round velvet cap, a band of gold embroidery round it."""
    px = velvet(40)(face, w, h)
    if face == 'top':
        cx, cy = (w - 1) / 2, (h - 1) / 2
        for y in range(h):
            for x in range(w):
                if abs(x - cx) + abs(y - cy) < 2:
                    px[y][x] = B[1]                         # the button the tassel hangs from
                elif (x == round(cx) or y == round(cy)) and rnd(x, y, 1, 2):
                    px[y][x] = WN[2]
        return px
    if face == 'bottom':
        return grid(w, h, WN[3])
    for x in range(w):
        for y in (h - 3, h - 2):
            px[y][x] = (B[1] if (x + y) % 3 else B[0]) if lit(face) else B[2]
        px[h - 1][x] = WN[3]
        if x % 4 == 1:
            px[h - 3][x] = WN[2]                            # a small pattern in the band
    return px


def cap_top(face, w, h):
    px = velvet(41)(face, w, h)
    if face == 'top':
        cx = (w - 1) / 2
        for y in range(h):
            for x in range(w):
                if abs(x - cx) + abs(y - (h - 1) / 2) < 1.6:
                    px[y][x] = B[0] if x < cx else B[1]
    return px


def cord(face, w, h):
    return [[B[1] if y % 2 == 0 else B[2] for _ in range(w)] for y in range(h)]


def tassel(face, w, h):
    if face == 'top':
        return grid(w, h, B[2])
    px = [[B[0] if x % 2 == 0 and lit(face) else B[1] if lit(face) else B[2] for x in range(w)] for _ in range(h)]
    for x in range(w):
        px[0][x] = B[2]
        if x % 2 and face != 'bottom':
            px[h - 1][x] = CLEAR
    return px


# the face, as you look at him; the nose, the moustache and the spectacles stand before it as boxes of their own
FACE = [
    "uvbaaaaaaaaaabvu",
    "vvbaaaaaaaaaabvv",
    "vbbaabbbbbbaabbv",
    "vbaaaaaaaaaaaabv",
    "uVVVVVbaabVVVVVu",
    "uVbbbbbaabbbbbVu",
    "bcKKKKbaabKKKKcb",
    "bcWDiWbaabWDiWcb",
    "bcwIIwbaabwIIwcb",
    "brcccbbaabbcccrb",
    "bbrcbbbaabbbcrbb",
    "bbbbbbbbbbbbbbbb",
    "cbbbbbbbbbbbbbbc",
    "cbbbbLbbbbLbbbbc",
    "ccbbbbLLLLbbbbcc",
    "dccbbbbbbbbbbccd",
]
# what can lie over the eyes and brows (columns 1 to 14, rows 4 to 9) and over the mouth (columns 4 to 11, rows 12 to 14);
# the mouth's upper row lies behind the moustache
EYES = {
    "eyes_shut": ["VVVVVbaabVVVVV", "VbbbbbaabbbbbV", "cbbbbbaabbbbbc", "cbbbbbaabbbbbc", "cKKKKbaabKKKKc", "rcccbbaabbcccr"],
    "eyes_happy": ["bVVVVbaabVVVVb", "VbbbbVaaVbbbbV", "cbKKbbaabbKKbc", "cKbbKbaabKbbKc", "cbbbbbaabbbbbc", "rrccbbaabbccrr"],
    "eyes_half": ["VVVVVbaabVVVVV", "VbbbbbaabbbbbV", "cbbbbbaabbbbbc", "cKKKKbaabKKKKc", "cwIIwbaabwIIwc", "rcccbbaabbcccr"],
    "eyes_wide": ["bVVVVbaabVVVVb", "VbbbbVaaVbbbbV", "cKKKKbaabKKKKc", "cWDiWbaabWDiWc", "cWIIWbaabWIIWc", "rwWWwbaabwWWwr"],
    "eyes_left": ["VVVVVbaabVVVVV", "VbbbbbaabbbbbV", "cKKKKbaabKKKKc", "cDiWWbaabDiWWc", "cIIwwbaabIIwwc", "rcccbbaabbcccr"],
    "eyes_right": ["VVVVVbaabVVVVV", "VbbbbbaabbbbbV", "cKKKKbaabKKKKc", "cWWDibaabWWDic", "cwwIIbaabwwIIc", "rcccbbaabbcccr"],
}
MOUTHS = {
    "mouth_open": ["bbbbbbbb", "bcMMMMcb", "bbcLLcbb"],
    "mouth_wide": ["bbbbbbbb", "bMTTTTMb", "bbMllMbb"],
    "mouth_o": ["bbbbbbbb", "bbcMMcbb", "bbbLLbbb"],
    "mouth_grin": ["bbbbbbbb", "LTTTTTTL", "bLLLLLLb"],
    "mouth_pout": ["bbbbbbbb", "bbbLLbbb", "bbbccbbb"],
    "mouth_chew": ["bbbbbbbb", "bbcLLLbr", "bbbbccbb"],         # shut, a cheek full, to one side
    "mouth_chew2": ["bbbbbbbb", "rbLLLcbb", "bbccbbbb"],        # and to the other
    "mouth_smile": ["bbbbbbbb", "LbbbbbbL", "bLLLLLLb"],
}
MOUSTACHE = [
    "VVv...vVVVVVVv...vVV",
    "uVVVVVVVVvvVVVVVVVVu",
    ".uuVVVVVuu.uuVVVVVu.",
]
CURL = [
    "vV",
    "Vu",
    "Vv",
]
SPECTACLES = [
    "G....GGGG....G",
    ".gGGg....gGGg.",
]


def head(face, w, h):
    if face == 'front':
        return parse(FACE, KEY)
    if face == 'bottom':
        return grid(w, h, S[3])
    if face == 'top':                                       # bald under the cap
        return grid(w, h, S[1])
    # the sides and the back: bald and pale up to the cap, his white hair in a ring from ear to ear below it (most of
    # it boxes of its own), the skin turning deeper where the head turns away from the light
    sk = S if lit(face) else [S[1], S[2], S[3], S[3]]
    px = grid(w, h, sk[1])
    if face in ('left', 'right'):
        at = (lambda i: i) if face == 'left' else (lambda i: w - 1 - i)     # columns counted from the face's front edge
        for y in range(h):
            for i in range(w):
                px[y][at(i)] = sk[0] if 2 <= y < 5 and 0 < i < 9 else sk[2] if i > 11 or (y > 12 and i > 4) else sk[1]
        px[8][at(1)], px[9][at(2)] = sk[2], sk[2]           # the lines at the corner of the eye
        for y in range(2, 7):                               # the hair at his temple: thin at the front, combed back over the ear
            for i in range(0, 10):
                top, low = (2, 5) if i < 2 else (4, 5) if i < 5 else (3, 6)
                if top <= y <= low and not (y == low and rnd(i, y, 3, 2)) and not (y == top and i > 1 and rnd(i, y, 5, 2)):
                    px[y][at(i)] = fluff_at(i, y, 3, lit(face))
        for y in range(12, h):                              # behind the ear the hair is a box of its own; below it, a fringe at the nape
            for i in range(11, w):
                if y > 12 or rnd(i, y, 3, 2):
                    px[y][at(i)] = fluff_at(i, y, 3, lit(face))
        for y in range(6, 12):                              # the shadow the ear casts
            px[y][at(8)] = tone(px[y][at(8)], 0.82)
    if face == 'back':
        for y in range(h):
            for x in range(w):
                d = min(x, w - 1 - x)
                px[y][x] = sk[0] if y < 4 and d > 3 else sk[2] if d < 2 or y > 12 else sk[1]
        for y in range(4, h):                               # down to the nape, thinning out at its end
            for x in range(w):
                if (y > 4 or rnd(x, y, 3, 2)) and (y < h - 2 or rnd(x, y, 7, 3)):
                    px[y][x] = fluff_at(x, y, 4, False, down=True)
    return px


def ear(face, w, h):
    """An old man's ear: large, its rim pink, a shadow in its hollow."""
    sk = S if lit(face) or face == 'top' else [S[1], S[2], S[3], S[3]]
    if face in ('left', 'right'):
        px = grid(w, h, sk[1])
        for y in range(1, h - 1):
            for x in range(1, w - 1):
                px[y][x] = sk[3] if y < h - 2 else sk[2]
        px[0][w // 2] = KEY['n']
        px[h - 1][w // 2] = KEY['r']                        # the lobe
        return px
    px = grid(w, h, sk[2] if face != 'top' else sk[1])
    if face != 'top':
        px[0] = [sk[1]] * w
    return px


def fluff_at(x, y, seed, lit_=True, down=False):
    """His hair, fine and white: on the sides combed back in soft waves, each lighter where it rises and with a parting
    under it; at the back combed down in strands. Kept to near whites, so it reads as hair, not as stone."""
    sh = HW if lit_ else [HW[1], HW[2], HW[3], HW[3]]
    if down:
        u = (x + (0, 0, 1, 1)[(y // 2) % 4]) % 3
        return sh[2] if u == 2 and rnd(x // 3, y // 3, seed, 3) else sh[0] if u == 0 else sh[1]
    v = (y + x // 3 + (0, 1)[rnd(x // 3, 0, seed, 2)]) % 4            # locks combed back and a little down
    return sh[0] if v == 0 else sh[2] if v == 3 and rnd(x, y, seed, 3) else sh[1]


def hair(seed):
    """The white hair round the back of his head, one mass from behind one ear to behind the other, close to the head
    so that from the front it hides behind his ears and never reads as a block beside his face. Its outline is broken
    by wisps; its front edge is rounded off where it meets the temple."""
    def paint(face, w, h):
        if face == 'bottom':
            return [[HW[3] if rnd(x, y, seed, 3) else CLEAR for x in range(w)] for y in range(h)]
        if face == 'top':                                   # ragged like its upper edge, so no crisp line runs along it
            return [[HW[1] if rnd(x, y, seed, 2) else CLEAR for x in range(w)] for y in range(h)]
        if face == 'front':                                 # it starts behind the ear: from the front only the side shows
            return grid(w, h, CLEAR)
        if face in ('left', 'right'):                       # kept white on the side away from the light too: grey reads as stone
            at = (lambda i: i) if face == 'left' else (lambda i: w - 1 - i)     # from the front edge
            px = [[None] * w for _ in range(h)]
            for y in range(h):
                for i in range(w):                          # strands combed back and down, a parting every third pixel
                    u = (y - i // 2 + rnd(i // 4, 0, seed, 2)) % 3
                    px[y][at(i)] = HW[3] if u == 2 else HW[0] if u == 0 else HW[1]
            for i in range(w):
                n = 1 + (i * 2) // w + rnd(i, 1, seed, 2)  # their ends hang from the lower edge, longer to the back
                for y in range(h - n, h):
                    if (i + y) % 2 or y == h - 1:
                        px[y][at(i)] = CLEAR
                if rnd(i, 2, seed, 2):                      # the upper edge ragged
                    px[0][at(i)] = CLEAR
            for i in range(min(5, w)):                      # the front edge a curve, so from the side it reads as a crescent round the ear
                for y in range(h):
                    if y < 5 - i or y >= h - 5 + i or (i == 0 and y % 2):
                        px[y][at(i)] = CLEAR
            return px
        px = [[fluff_at(x, y, seed, lit(face), face == 'back') for x in range(w)] for y in range(h)]
        for x in range(w):
            if rnd(x, 4, seed, 2) == 0:
                px[h - 1][x] = CLEAR
            if rnd(x, 6, seed, 4) == 0:
                px[h - 2][x] = CLEAR
        if face == 'back':                                  # shorter towards the ears: the mass reads round
            for x in range(w):
                d = min(x, w - 1 - x)
                for y in range(h - max(0, 4 - d), h):
                    px[y][x] = CLEAR
        return px
    return paint


def wisp(seed):
    """A wisp of his hair standing off behind the ear: a few locks, most of its outline open."""
    def paint(face, w, h):
        if face in ('top', 'bottom', 'front', 'back'):     # seen only edge on: what shows is its side
            return grid(w, h, CLEAR)
        px = [[HW[2] if (y - x // 2) % 3 == 2 else HW[0] if (y - x // 2) % 3 == 0 else HW[1] for x in range(w)] for y in range(h)]
        for x, y in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
            px[y][x] = CLEAR
        for x in range(1, w - 1):                           # its ends curl: open along the edges
            if rnd(x, 0, seed, 2):
                px[0][x] = CLEAR
            if rnd(x, 1, seed, 3) == 0:
                px[h - 1][x] = CLEAR
        return px
    return paint


def nose(face, w, h):
    """Round, and red at its tip from the cold of the tower."""
    if face == 'front':
        return parse(["abbc", "bnnc", "cnnd"][:h], KEY)
    if face == 'bottom':
        return grid(w, h, S[3])
    px = grid(w, h, S[1] if lit(face) else S[2])
    px[h - 1] = [KEY['n']] * w
    return px


def moustache(face, w, h):
    if face == 'front':
        return parse(MOUSTACHE, KEY)
    if face == 'back':
        return [[HW[2] if x < 4 or x >= w - 4 else CLEAR for x in range(w)] for _ in range(h)]
    if face == 'bottom':
        return [[HW[3] if x < 9 or x >= w - 9 else CLEAR for x in range(w)] for _ in range(h)]
    return grid(w, h, HW[1] if lit(face) else HW[2])


def curl(face, w, h):
    if face == 'front':
        return parse(CURL, KEY)
    return grid(w, h, HW[1] if lit(face) else HW[2])


def spectacles(face, w, h):
    if face == 'front':
        return parse(SPECTACLES, KEY)
    if face in ('left', 'right'):
        return grid(w, h, B[2])
    return grid(w, h, CLEAR)


def temple(face, w, h):
    """The spectacles' arms, back to his ears."""
    if face in ('top', 'bottom'):
        return grid(w, h, B[2])
    return grid(w, h, B[1] if lit(face) else B[2])


def key_shaft(face, w, h):
    px = metal(B)(face, w, h)
    if face not in ('top', 'bottom'):
        for y in range(h):
            if y % 9 == 4:
                for x in range(w):
                    px[y][x] = B[3]                         # rings turned into it
    return px


BOW = [
    "...####...",
    "..#....#..",
    ".#.####.#.",
    "#.#....#.#",
    "#.#.##.#.#",
    "#.#.##.#.#",
    "#.#....#.#",
    ".#.####.#.",
    "..#....#..",
    "...####...",
]


def bow(face, w, h):
    """The key's bow: a ring of brass with a ring inside it and a boss at the middle, open between them."""
    if face not in ('front', 'back'):
        return grid(w, h, B[2] if lit(face) else B[3])
    return [[CLEAR if ch == '.' else B[0] if x + y < 7 else B[1] if x + y < 12 else B[2] for x, ch in enumerate(row)] for y, row in enumerate(BOW)]


BIT = [
    "######",
    "######",
    "##.#.#",
    "##.#..",
    "####..",
]


def bit(face, w, h):
    """The key's bit, its wards cut square."""
    if face not in ('front', 'back'):
        return grid(w, h, B[2] if lit(face) else B[3])
    rows = BIT if face == 'front' else [r[::-1] for r in BIT]
    return [[CLEAR if ch == '.' else B[1] if y < 2 else B[2] for ch in row] for y, row in enumerate(rows)]


def watch(face, w, h):
    """His watch, open: a white dial in a gold case, its hands at ten to two."""
    if face != 'front':
        return metal(B)(face, w, h)
    def at(r, a):
        if r > 1.12:
            return CLEAR
        if r > 0.72:
            return B[0] if a < -1.0 else B[1] if a < 1.4 else B[2]
        return DIAL

    px = disc(w, h, at)
    cx, cy = w // 2, h // 2
    for x, y in ((cx, 1), (cx, h - 2), (1, cy), (w - 2, cy)):  # the hours at the quarters
        px[y][x] = B[2]
    for dx, dy in ((0, 0), (0, -1), (-1, 1)):                   # the minute hand at twelve, the hour hand at seven
        px[cy + dy][cx + dx] = rgb('#2a2228')
    return px


def lid(face, w, h):
    """The lid, open behind the dial, engraved inside."""
    if face != 'front':
        return metal(B)(face, w, h)

    def at(r, a):
        if r > 1.12:
            return CLEAR
        return B[2] if r > 0.72 else B[1] if (int(r * 5) + int(a * 2)) % 2 else B[0]
    return disc(w, h, at)


def chain(face, w, h):
    return [[B[0] if y % 2 == 0 else B[2] for _ in range(w)] for y in range(h)]


# ------------------------------------------------------------------------------------------
# the figure

BODY = Body("male", "slim", height=-4, posture="aged")
HEAD = BODY.head(head)

FIGURE = Figure(
    "clockmaker", BODY,
    bones=[     # name, parent, joint from the parent's joint, rotation at rest
        ("hat", "head", (0, 8, 0), (-4, 0, 0)),
        ("hat_mid", "hat", (0, 2.25, 4.1), None),          # the tassel hangs over the cap's back edge
        ("key", "fore_r", (0, -4.25, -1.4), None),
        ("watch", "fore_l", (0, -5.5, -0.25), None),
    ],
    parts=[     # box(bone, name, low corner from the bone's joint, size, painter)
        box("skirt", "tail_r", (-3.6, -7.5, 1.6), (3.2, 7.5, 0.5), tail(20, 'r')),
        box("skirt", "tail_l", (0.4, -7.5, 1.6), (3.2, 7.5, 0.5), tail(21, 'l')),
        BODY.legs(thigh, shin),
        pair("shin", "shoe", (-1.95, -5, -3.4), (3.9, 1.5, 1.5), shoe),
        BODY.torso(torso),
        BODY.waist(waist),
        box("body", "gear", (-3.25, 2, 2), (6.5, 6.5, 0.1), gear),             # on his back, below the collar
        BODY.over("torso", "collar", collar, out=(0.75, 1), rows=(-1.25, 1.5)),
        HEAD,
        box("head", "nose", (-1, 3, -5.1), (2, 1.5, 1.1), nose),
        box("head", "moustache", (-5, 1.5, -4.65), (10, 1.5, 0.65), moustache),
        box("head", "curl_r", (-5, 3, -4.65), (1, 1.5, 0.65), curl),
        box("head", "curl_l", (4, 3, -4.65), (1, 1.5, 0.65), curl),
        box("head", "spectacles", (-3.5, 3, -4.35), (7, 1, 0.3), spectacles),
        box("head", "temple_r", (-4.2, 3.5, -4.3), (0.2, 0.5, 3.3), temple),
        box("head", "temple_l", (4, 3.5, -4.3), (0.2, 0.5, 3.3), temple),
        box("head", "ear_r", (-4.6, 2.75, -1), (0.6, 3, 1.25), ear),
        box("head", "ear_l", (4, 2.75, -1), (0.6, 3, 1.25), ear),
        # his hair: painted thin at the temples, one mass round the back of his head from ear to ear, and a wisp
        # standing off behind each ear
        box("head", "hair", (-4.35, 1.5, 1), (8.7, 5, 3.75), hair(11)),
        box("head", "wisp_r", (-4.85, 3.75, 1.5), (0.5, 1.5, 2.5), wisp(12)),
        box("head", "wisp_l", (4.35, 3.75, 1.5), (0.5, 1.5, 2.5), wisp(13)),
        box("head", "wisp_low_r", (-4.8, 1.75, 2.5), (0.5, 1.5, 2), wisp(14)),
        box("head", "wisp_low_l", (4.3, 1.75, 2.5), (0.5, 1.5, 2), wisp(15)),
        box("hat", "cap", (-4.4, -0.75, -4.4), (8.8, 2.75, 8.8), cap),
        box("hat", "cap_top", (-3.75, 2, -3.75), (7.5, 0.5, 7.5), cap_top),
        box("hat_mid", "cord", (-0.25, -2.75, 0.4), (0.5, 3, 0.5), cord),
        box("hat_mid", "tassel", (-0.6, -4.5, 0.25), (1.2, 1.75, 0.8), tassel),
        BODY.arms(sleeve, forearm),
        BODY.over("fore", "cuff", cuff, out=0.4, rows=(1.5, 2.75)),
        # the winding key he leans on
        box("key", "key_shaft", (-0.45, -11, -0.45), (0.9, 14.25, 0.9), key_shaft),
        box("key", "key_collar", (-0.75, 3, -0.6), (1.5, 0.5, 1.2), metal(B)),
        box("key", "key_bow", (-2.5, 3.5, -0.3), (5, 5, 0.6), bow),
        box("key", "key_bit", (0.45, -11, -0.3), (3, 2.5, 0.6), bit),
        # the watch in his left hand
        box("watch", "watch", (-1.75, -0.5, -1.1), (3.5, 3.5, 0.6), watch),
        box("watch", "watch_lid", (-1.5, 2.6, -0.6), (3, 3, 0.2), lid),
        box("watch", "watch_crown", (-0.4, 2.9, -1.05), (0.8, 0.6, 0.5), metal(B)),
        box("watch", "watch_chain", (-0.2, -2.75, -0.95), (0.4, 2.5, 0.4), chain),
        face(HEAD, FACE, KEY, EYES, MOUTHS, eyes_at=(1, 4), mouth_at=(4, 12)),
    ],
    sway={
        "hat_mid": {"x": (0, 3, 2.1, 0), "z": (0, 5, 1.6, 0.7)},
        "skirt": {"x": (2, 1.2, 1.9, 0.4)},
    },
    upright={
        "key": (0, 0, 4),                      # the key stands on the floor beside him, whatever his arm does
        "watch": (-8, 0, 0),                   # the dial turned to whoever he shows it to
    },
)
