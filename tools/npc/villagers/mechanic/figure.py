"""The mechanic as data: colours, the painted texture, bones and boxes.

A stout man in a quilted work jacket under a leather apron, a fur cap with its goggles pushed
up, a small boiler on his back whose pipe stands up behind his left shoulder, and in his
right fist a spanner longer than his arm, its jaws beside his head. The bones he adds to
the shared ones are the cap's ear flaps, the scarf's end, the boiler's wheel and the spanner,
the goggles, and those of the props his movements show: what he holds in his left fist, what
the boiler puffs out, and what flies free of him.
"""
import kit
from body import Body
from kit import CLEAR, Figure, box, disc, face, fur, fur_hem, grain, grid, knit, lit, metal, pair, parse, quilt, ramp, rgb, rnd, seam, tone

# ------------------------------------------------------------------------------------------
# colours

J = ramp('#5b9a92', '#417a75', '#2f5c5a', '#1f4040')        # the jacket's petrol
A = ramp('#c08a54', '#9f6a3b', '#7c4d2a', '#55321b')        # the apron's leather
D = ramp('#7a5640', '#5d3f2d', '#422b1e', '#2a1a12')        # dark leather: cap, boots, belt, gloves
TR = ramp('#7a7166', '#5f574d', '#47413a', '#302c28')       # trousers
B = ramp('#fff0b0', '#ecc05a', '#bf8a30', '#7e561c')        # brass
C = ramp('#eda070', '#c8743f', '#9a5229', '#683317')        # copper
ST = ramp('#eef2f6', '#b6c0cc', '#828e9c', '#545e6c')       # steel
IR = ramp('#6a6e78', '#4c5058', '#34373e', '#202228')       # black iron
F = ramp('#f8f1e4', '#e2d5be', '#c0ae92', '#96836c')        # fur, a warm white
R = ramp('#ee8256', '#cd5a3c', '#a03e2b', '#72291e')        # the scarf's rust red
CR = ramp('#faf0da', '#e6d6b8', '#c6b290', '#9c886c')       # its cream bands
H = ramp('#6e4c3a', '#523828', '#3a261b', '#261811')        # hair, near black
S = ramp('#ffdcc0', '#f4c3a0', '#dea480', '#bf8262')        # skin, ruddy with the cold
EMBER = ramp('#fff4b0', '#ffc64c', '#f6842c', '#b43e18')    # what burns in the boiler
KEY = {
    'a': S[0], 'b': S[1], 'c': S[2], 'd': S[3],
    'g': H[0], 'H': H[1], 'h': H[2], 'j': H[3],
    'B': H[2], 'K': rgb('#2e1c14'),
    'W': rgb('#ffffff'), 'w': rgb('#dcd6cc'), 'D': rgb('#4f2c12'), 'I': rgb('#a8682a'), 'i': rgb('#f2c476'),
    'r': rgb('#f3a48c'), 's': rgb('#d3a686'), 'o': rgb('#a8876f'),
    'L': rgb('#b4634f'), 'M': rgb('#4a1c1c'), 'l': rgb('#dc8c7c'), 'T': rgb('#fff8ee'), '.': CLEAR,
}

# ------------------------------------------------------------------------------------------
# painting


def stains(px, seed, n=3):
    """Oil: a few dark blots, each a pixel or three."""
    h, w = len(px), len(px[0])
    for i in range(n):
        x, y = 1 + rnd(i, seed, 1, max(1, w - 3)), 1 + rnd(i, seed, 2, max(1, h - 3))
        for dx, dy in ((0, 0), (1, 0), (0, 1))[:1 + rnd(i, seed, 3, 3)]:
            if px[y + dy][x + dx][3]:
                px[y + dy][x + dx] = tone(px[y + dy][x + dx], 0.62)


def jacket(seed):
    def paint(face, w, h):
        px = kit.cloth(face, w, h, J, seed)
        if face in ('top', 'bottom'):
            return px
        return quilt(px, 6, 0.86)
    return paint


def torso(face, w, h):
    px = jacket(1)(face, w, h)
    if face in ('front', 'back', 'top'):               # the apron's straps: up over the shoulders, crossed on the back
        for y in range(h):
            for x in range(w):
                on = x in (3, 4, w - 5, w - 4) if face != 'back' else abs((x - 3) - y * (w - 8) / max(1, h - 1)) < 1.2 or abs((w - 4 - x) - y * (w - 8) / max(1, h - 1)) < 1.2
                if on:
                    px[y][x] = A[1] if lit(face) else A[2]
    return px


def waist(face, w, h):
    px = jacket(2)(face, w, h)
    if face not in ('top', 'bottom'):                  # the jacket's hem
        for x in range(w):
            px[h - 1][x] = J[3]
            px[h - 2][x] = J[2] if lit(face) else J[3]
    return px


def sleeve(face, w, h):
    px = jacket(3)(face, w, h)
    if face == 'back':                                 # a patch on the elbow
        for y in range(h - 6, h - 1):
            for x in range(2, w - 2):
                px[y][x] = D[1] if (x + y) % 5 else D[0]
        seam(px, D[0], 1, "t")
    return px


def forearm(face, w, h):
    """The sleeve's end and a glove without fingers: the fist shows four curled fingers, so it reads as a hand
    whatever it holds or does."""
    px = jacket(4)(face, w, h)
    if face == 'bottom':                               # the curled fingers seen end on, one above the other
        out = []
        for y in range(h):
            row = []
            for x in range(w):
                c = S[1] if y % 2 == 0 else S[2]
                if y % 2 == 1 and y < h - 1:
                    c = KEY['s']                       # the crease between two fingers
                if x in (0, w - 1) or y == h - 1:
                    c = S[2] if x != w - 1 else S[3]
                row.append(c)
            out.append(row)
        out[0][1], out[2][1] = S[0], S[0]
        return out
    if face == 'top':
        return px
    for y in range(h - 6, h - 3):                      # the glove's back
        for x in range(w):
            px[y][x] = D[1] if lit(face) else D[2]
        px[y][0] = D[0] if lit(face) else D[1]
        px[y][w - 1] = D[2] if lit(face) else D[3]
    for x in range(w):                                 # its rolled edge over the knuckles, and the fingers below
        px[h - 3][x] = (D[0] if x % 2 == 0 else D[1]) if lit(face) else D[2]
        px[h - 2][x] = (S[1] if lit(face) else S[2]) if x % 2 == 0 or face in ('right', 'left') else (KEY['s'] if lit(face) else S[3])
        px[h - 1][x] = S[2] if lit(face) else S[3]
    return px


def gauntlet(face, w, h):
    px = kit.cloth(face, w, h, D, 6)
    if face in ('top', 'bottom'):
        return grid(w, h, F[2] if face == 'top' else D[3])
    for x in range(w):                                 # fur looks out of its upper edge
        px[0][x] = F[0] if (x * 3) % 5 < 3 else F[1]
        if not lit(face):
            px[0][x] = F[2]
    seam(px, D[0], 1, "b")
    return px


def thigh(face, w, h):
    px = kit.cloth(face, w, h, TR, 8)
    if face == 'front':
        stains(px, 3, 2)
    if face == 'back':                                 # a pocket
        for y in range(3, 8):
            for x in range(2, w - 2):
                if y == 7 or x in (2, w - 3):
                    px[y][x] = TR[3]
        px[3][w // 2] = B[2]
    return px


def shin(face, w, h):
    px = kit.cloth(face, w, h, TR, 9)
    if face == 'bottom':
        return grid(w, h, D[3])
    if face == 'front':                                # a patch on the knee
        for y in range(1, 5):
            for x in range(2, w - 2):
                px[y][x] = TR[0]
        seam(px, TR[2], 1, "t")
    return px


def boot(face, w, h):
    px = kit.cloth(face, w, h, D, 10)
    if face in ('top', 'bottom'):
        return grid(w, h, F[1] if face == 'top' else D[3])
    for x in range(w):                                 # fur at the shaft's upper edge, a sole below
        k = (x * 5 + 2) % 7
        px[0][x] = (F[0] if k < 4 else F[1]) if lit(face) else F[2]
        if k % 3 != 1:
            px[1][x] = F[1] if lit(face) else F[3]
        px[h - 1][x] = IR[3]
    if face == 'front':
        for y in range(3, h - 2, 2):                   # lacing
            px[y][w // 2 - 1], px[y][w // 2] = A[0], A[0]
    return px


def toe(face, w, h):
    px = kit.cloth(face, w, h, D, 11)
    if face == 'top':
        for x in range(w):
            px[h - 1][x] = D[0]
        return px
    if face == 'bottom':
        return grid(w, h, IR[3])
    for x in range(w):
        px[h - 1][x] = IR[3]
    if face == 'front':                                # a steel cap
        for x in range(1, w - 1):
            px[0][x] = ST[2]
    return px


def apron(face, w, h):
    """The apron's skirt: stitched round its edge, a wide pocket with what he keeps in reach, and the day's oil."""
    if face != 'front':
        return grid(w, h, A[3] if face in ('back', 'bottom') else A[2])
    px = grain(grid(w, h, A[1]), 20)
    for y in range(h):
        px[y][0], px[y][w - 1] = A[0], A[2]
    for x in range(w):
        px[h - 1][x] = A[2]
    seam(px, A[0], 1, "blr")
    top, low = h // 2 - 1, h // 2 + 6                  # the pocket
    for y in range(top, low):
        for x in range(4, w - 4):
            px[y][x] = A[0] if y == top else A[1] if (x, y) != (w // 2, top + 1) else B[1]
        px[y][4], px[y][w - 5] = A[2], A[2]
    for x in range(4, w - 4):
        px[low][x] = A[2]
        px[top - 1][x] = A[3]                          # the pocket's mouth
    for x, c in ((6, ST[1]), (7, ST[2]), (10, R[1]), (w - 8, B[1]), (w - 7, B[2])):       # a gauge of steel, a red pencil, a brass rule
        px[top - 2][x], px[top - 1][x] = c, c
    px[top - 3][6], px[top - 3][w - 8] = ST[0], B[0]
    stains(px, 7, 4)
    return px


def bib(face, w, h):
    if face != 'front':
        return grid(w, h, A[2] if face in ('top', 'right') else A[3])
    px = grain(grid(w, h, A[1]), 21)
    for y in range(h):
        px[y][0], px[y][w - 1] = A[0], A[2]
    seam(px, A[0], 1, "tlr")
    cx = w // 2
    cog = ["..B.B..", ".BBBBB.", "BBb.bBB", ".B...B.", "BBb.bBB", ".BBBBB.", "..B.B.."]      # his sign, in brass
    for y, row in enumerate(cog):
        for x, ch in enumerate(row):
            if ch != '.':
                px[2 + y][cx - 3 + x] = B[1] if ch == 'B' else B[2]
    px[2][cx - 1], px[3][cx - 2] = B[0], B[0]
    stains(px, 9, 3)
    return px


def belt(face, w, h):
    if face in ('top', 'bottom'):
        return grid(w, h, D[2])
    px = grid(w, h, D[1] if lit(face) else D[2])
    for x in range(w):
        px[0][x] = D[0] if lit(face) else D[1]
        px[h - 1][x] = D[3]
        if x % 4 == 1:
            px[h // 2][x] = B[2]                       # eyelets
    return px


def buckle(face, w, h):
    px = metal(B)(face, w, h)
    if face == 'front':
        for y in range(1, h - 1):
            for x in range(1, w - 1):
                px[y][x] = D[2]
        for y in range(1, h - 1):
            px[y][w // 2] = B[0]                       # the pin
    return px


def pouch(face, w, h):
    px = kit.cloth(face, w, h, A, 22)
    if face == 'front':
        for x in range(w):
            px[h // 2 - 1][x] = A[2]                   # the flap's edge
        px[h // 2][w // 2] = B[1]
        px[h // 2][w // 2 - 1] = B[0]
    return px


def steel(face, w, h):
    return metal(ST)(face, w, h)


def scarf(face, w, h):
    return knit(face, w, h, R, CR, every=4, broad=1, seed=30) if face not in ('top', 'bottom') else knit(face, w, h, R, seed=30)


def scarf_end(face, w, h):
    px = knit(face, w, h, R, CR, every=6, broad=2, seed=31)
    if face not in ('top', 'bottom'):
        for x in range(w):                             # fringes
            if x % 2 == 1:
                px[h - 1][x] = CLEAR
            px[h - 2][x] = CR[1] if lit(face) else CR[2]
    return px


# the face, as you look at him; the nose and the moustache stand before it as boxes of their own
FACE = [
    "jhHHHHHHHHHHHHhj",
    "hHHHHHHHHHHHHHHh",
    "hHbaaaaaaaaaabHh",
    "hbBBBBaaaaBBBBbh",
    "hbbbbbbaabbbbbbh",
    "hbKKKKbaabKKKKbh",
    "HbWDDWbaabWDDWbH",
    "HbWIiWbaabWIiWbH",
    "hbwIIwbaabwIIwbh",
    "bbbbbbbaabbbbbbb",
    "brrbbbbaacbbbrrb",
    "bbrbbbbbbbbbbrob",
    "cbbbbbbbbbbbbbbc",
    "csbbbbcLLcbbbbsc",
    "cssbbbbccbbbbssc",
    "dcsssssssssssscd",
]
# what can lie over the eyes (columns 1 to 14, rows 4 to 8) and over the mouth (columns 5 to 10, rows 12 to 15)
EYES = {
    "eyes_shut": ["bbbbbbaabbbbbb", "bbbbbbaabbbbbb", "bbbbbbaabbbbbb", "bKKKKbaabKKKKb", "bbbbbbaabbbbbb"],
    "eyes_happy": ["bbbbbbaabbbbbb", "bbbbbbaabbbbbb", "bbKKbbaabbKKbb", "bKbbKbaabKbbKb", "bbbbbbaabbbbbb"],
    "eyes_half": ["bbbbbbaabbbbbb", "bbbbbbaabbbbbb", "bKKKKbaabKKKKb", "bWIiWbaabWIiWb", "bwIIwbaabwIIwb"],
    "eyes_wide": ["bKKKKbaabKKKKb", "bWWWWbaabWWWWb", "bWDDWbaabWDDWb", "bWIiWbaabWIiWb", "bwWWwbaabwWWwb"],
    "eyes_left": ["bbbbbbaabbbbbb", "bKKKKbaabKKKKb", "bDDWWbaabDDWWb", "bIiWWbaabIiWWb", "bIIwwbaabIIwwb"],
    "eyes_right": ["bbbbbbaabbbbbb", "bKKKKbaabKKKKb", "bWWDDbaabWWDDb", "bWWIibaabWWIib", "bwwIIbaabwwIIb"],
}
MOUTHS = {
    "mouth_open": ["bbbbbb", "bMMMMb", "bcLLcb", "ssssss"],
    "mouth_wide": ["bbbbbb", "bMMMMb", "bMllMb", "ssLLss"],
    "mouth_o": ["bbbbbb", "bbMMbb", "bbMMbb", "ssLLss"],
    "mouth_grin": ["bbbbbb", "LTTTTL", "bLLLLb", "ssssss"],
    "mouth_pout": ["bbbbbb", "bbLLbb", "bbccbb", "ssssss"],
    "mouth_chew": ["bbbbbb", "bbcLLr", "bbbccb", "ssssss"],          # shut, a cheek full, to one side
    "mouth_chew2": ["bbbbbb", "rLLcbb", "bccbbb", "ssssss"],         # and to the other
    "mouth_smile": ["bbbbbb", "LbbbbL", "bLLLLb", "ssssss"],
}
MOUSTACHE = [
    ".gHHHHg.",
    "HHHhhHHH",
    "Hh....hH",
]


def head(face, w, h):
    if face == 'front':
        return parse(FACE, KEY)
    if face == 'bottom':
        return grid(w, h, S[3])
    px = kit.strands(face, w, h, H)
    if face in ('left', 'right'):                      # what the cap's flap leaves of the cheek, and a sideburn
        near = [0, 1, 2, 3] if face == 'left' else [w - 1, w - 2, w - 3, w - 4]
        for y in range(5, h):
            for i, x in enumerate(near):
                if i < 2 or y > 10:
                    px[y][x] = KEY['s'] if y > 11 else S[1] if face == 'right' else S[2]
    return px


def nose(face, w, h):
    if face == 'front':
        return [[S[0], S[1]], [KEY['r'], S[1]], [S[1], S[2]]][:h]
    if face == 'bottom':
        return grid(w, h, S[3])
    px = grid(w, h, S[1] if lit(face) else S[2])
    for x in range(w):
        px[h - 1][x] = S[2] if lit(face) else S[3]
    return px


def moustache(face, w, h):
    if face == 'front':
        return parse(MOUSTACHE, KEY)
    if face == 'bottom':
        return [[H[3] if x < 2 or x >= w - 2 else CLEAR for x in range(w)] for _ in range(h)]
    if face == 'back':                                 # lies in the face
        return grid(w, h, CLEAR)
    return grid(w, h, H[1] if lit(face) else H[2])


def crown(face, w, h):
    """The cap: leather sewn from panels."""
    px = kit.cloth(face, w, h, A, 40)
    if face == 'top':
        for i in range(min(w, h)):
            px[i][w // 2] = A[2]
            px[h // 2][i] = A[2]
    elif face != 'bottom':
        for y in range(h):
            px[y][w // 2] = A[2] if lit(face) else A[3]
    return px


def flap(face, w, h):
    """An ear flap: leather outside, fur along its edge."""
    px = kit.cloth(face, w, h, A, 41)
    if face in ('top', 'bottom'):
        return grid(w, h, F[2])
    fur_hem(px, F, 2, lit(face))
    if w > 2:
        for y in range(h):
            px[y][0] = F[1] if lit(face) else F[2]
            px[y][w - 1] = F[2] if lit(face) else F[3]
    return px


def lens(face, w, h):
    """A goggle: a brass rim round dark glass that catches the sky."""
    if face == 'back':                                 # lies against the cap's band
        return grid(w, h, CLEAR)
    if face != 'front':
        return metal(B)(face, w, h)
    glass = ramp('#bfe6ee', '#4d8c9c', '#2a5564', '#173640')

    def at(r, a):
        if r > 1.05:
            return CLEAR
        if r > 0.72:
            return B[0] if a < -1.2 or a > 2.6 else B[1] if a < 0.6 else B[2]
        return glass[0] if r < 0.55 and -2.9 < a < -1.9 else glass[1] if a < -0.6 else glass[2]
    return disc(w, h, at)


def strap(face, w, h):
    if face in ('top', 'bottom'):
        return grid(w, h, CLEAR)
    px = grid(w, h, D[2] if lit(face) else D[3])
    for x in range(w):
        px[0][x] = D[1] if lit(face) else D[2]
    if face in ('left', 'right'):
        px[h // 2][w // 2] = B[1]                      # a buckle on either side
        px[h // 2][w // 2 - 1] = B[2]
    return px


def boiler(face, w, h):
    """Copper plate, round to the eye, with a brass band and a row of rivets at either end."""
    if face == 'bottom':
        return grid(w, h, C[3])
    if face == 'top':
        return grain(grid(w, h, C[1]), 50)
    px = grid(w, h, C[2])
    for y in range(h):
        for x in range(w):
            k = x / max(1, w - 1)                      # bright where the light falls, deep at the far edge
            c = 0 if 0.12 < k < 0.3 else 1 if k < 0.62 else 2 if k < 0.88 else 3
            px[y][x] = C[c if lit(face) else min(3, c + 1)]
    for x in range(w):
        for y in (0, h - 1):
            px[y][x] = (B[1] if x % 4 else B[0]) if lit(face) else B[2]
        for y in (2, h - 3):
            if x % 3 == 1:
                px[y][x] = C[0] if lit(face) else C[1]
    return grain(px, 51)


def firebox(face, w, h):
    """The boiler's foot: black iron."""
    px = kit.cloth(face, w, h, IR, 52)
    return px


def grate(face, w, h):
    """The fire door: embers behind bars."""
    if face != 'back':
        return grid(w, h, IR[2])
    return [[IR[3] if x % 2 == 0 else EMBER[min(3, y + rnd(x, y, 5, 2))] for x in range(w)] for y in range(h)]


def gauge(face, w, h):
    """A pressure gauge: a white dial in a brass ring, the needle well up."""
    if face != 'right':
        return metal(B)(face, w, h)

    def at(r, a):
        if r > 1.15:
            return CLEAR
        if r > 0.7:
            return B[1] if a < 0 else B[2]
        return rgb('#c8402c') if abs(a + 0.9) < 0.5 and r > 0.15 else rgb('#fffaf0')
    return disc(w, h, at)


def pipe(face, w, h):
    if face in ('top', 'bottom'):
        return grid(w, h, IR[3])
    px = grid(w, h, C[1] if lit(face) else C[2])
    for y in range(h):
        px[y][0] = C[0] if lit(face) else C[1]
        px[y][w - 1] = C[2] if lit(face) else C[3]
        if h > 6 and y % 6 == 3:
            for x in range(w):
                px[y][x] = B[1] if lit(face) else B[2]     # a brass sleeve where two lengths join
    if h > 6:
        for y in range(0, 3):                          # soot at its mouth
            for x in range(w):
                px[y][x] = tone(px[y][x], 0.55 + 0.12 * y)
    return px


def pipe_cap(face, w, h):
    return kit.cloth(face, w, h, IR, 53)


COG = [
    "....###....",
    ".#..###..#.",
    "..#######..",
    "..##.#.##..",
    "###..#..###",
    "#####o#####",
    "###..#..###",
    "..##.#.##..",
    "..#######..",
    ".#..###..#.",
    "....###....",
]


def cog(face, w, h):
    """A wheel of brass, cut out between its teeth and its spokes; seen on its flat sides."""
    if face not in ('front', 'back'):
        return grid(w, h, B[2] if lit(face) else B[3])
    if face == 'front':                                # lies against the boiler
        return [[B[3] if ch != '.' else CLEAR for ch in row] for row in COG]
    return [[CLEAR if ch == '.' else IR[1] if ch == 'o' else B[0] if x + y < 8 else B[1] if x + y < 14 else B[2] for x, ch in enumerate(row)] for y, row in enumerate(COG)]


def grip(face, w, h):
    px = knit(face, w, h, R, seed=60)
    return px


# ------------------------------------------------------------------------------------------
# what he takes out of his pockets, what the boiler gives off, what flies at him: drawn only
# while a movement shows it

STEAM = ramp('#ffffff', '#eef2f7', '#d3dbe6', '#a9b4c4')
SNOW = ramp('#ffffff', '#eef4fd', '#d6e2f2', '#b2c2da')
RAG = ramp('#ece2c8', '#d2c5a5', '#ab9d80', '#7f735c')
BREAD = ramp('#f6d79a', '#e2b76c', '#b98444', '#80562a')
SPARK = ramp('#ffffff', '#fff2a0', '#ffc040', '#ff8a20')
OIL = rgb('#3b3330')


def puff(shades):
    """A puff of steam or of breath: a soft lump, its corners left out so it reads round."""
    def paint(face, w, h):
        lit_ = face in ('front', 'right', 'top')
        px = grid(w, h, shades[0] if face == 'top' else shades[1] if lit_ else shades[2])
        for y in range(h):
            for x in range(w):
                if rnd(x, y, w * 7 + h, 5) == 0:
                    px[y][x] = shades[2] if lit_ else shades[3]
            if face != 'top':
                px[h - 1][min(y, w - 1)] = shades[2] if lit_ else shades[3]
        if w > 2 and h > 2:
            for x, y in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
                px[y][x] = CLEAR
        return px
    return paint


def lump(shades, seed):
    """Snow: white, bluish in its shadows, a crumb missing here and there."""
    def paint(face, w, h):
        px = grid(w, h, shades[0] if face == 'top' else shades[1] if lit(face) else shades[2])
        for y in range(h):
            for x in range(w):
                k = rnd(x, y, seed, 9)
                if k == 0:
                    px[y][x] = shades[2] if lit(face) else shades[3]
                elif k == 1 and face != 'bottom' and (y == 0 or x in (0, w - 1)) and w > 2:
                    px[y][x] = CLEAR
        return px
    return paint


def rag(face, w, h):
    """A cloth for the hands: washed thin, frayed at its lower edge, black where he wiped."""
    px = kit.cloth(face, w, h, RAG, 70)
    if face in ('front', 'back', 'right', 'left'):
        for x in range(w):
            if x % 2 == (0 if face in ('front', 'right') else 1):
                px[h - 1][x] = CLEAR
        if w > 3 and h > 3:
            stains(px, 71 if face == 'front' else 72, 3)
        for y in range(1, h - 1, 3):
            px[y][w // 2] = tone(px[y][w // 2], 0.55)
    return px


PAPER = ramp('#fdf8ea', '#f1e8cf', '#d8cba8', '#a99b7a')
NOTE = [   # g: his pencil, r: the red one from his apron pocket, b: a brass wheel drawn small
    "PPPPPPP",
    "PggggPr",
    "PPPPPrP",
    "PgggggP",
    "PggPggP",
    "PPPPPPP",
    "PPbPggP",
    "PbPbPPP",
    "PPbPrrP",
]


def note(face, w, h):
    """A job on a slip of paper, in his blunt pencil: a few lines, a little wheel drawn beside them, ticked in red."""
    if face == 'back':
        return grid(w, h, PAPER[2])
    if face != 'front':
        return grid(w, h, PAPER[1] if lit(face) else PAPER[3])
    ink = {'P': PAPER[0], 'g': rgb('#5a5650'), 'r': R[1], 'b': B[2]}
    return [[PAPER[1] if (x, y) == (w - 1, 0) else ink[NOTE[y * len(NOTE) // h][x * len(NOTE[0]) // w]] for x in range(w)] for y in range(h)]


SMALL_COG = [
    "...#...",
    ".#####.",
    ".##.##.",
    "##.o.##",
    ".##.##.",
    ".#####.",
    "...#...",
]


def small_cog(face, w, h):
    """A little brass wheel from the pocket, its spokes cut out."""
    if face not in ('front', 'back'):
        return grid(w, h, B[1] if lit(face) else B[2])
    return [[CLEAR if ch == '.' else IR[1] if ch == 'o' else B[0] if x + y < 5 else B[1] if x + y < 9 else B[2] for x, ch in enumerate(row)] for y, row in enumerate(SMALL_COG)]


def sandwich(bitten):
    """Two slices with sausage and cheese between, and his black thumbs on top."""
    def paint(face, w, h):
        if face == 'top':
            px = grid(w, h, BREAD[1])
            for x in range(w):
                px[0][x] = px[h - 1][x] = BREAD[2]
            for y in range(h):
                px[y][0] = BREAD[2]
                px[y][w - 1] = BREAD[2] if not bitten else BREAD[1]
            for x, y in ((1, 2), (2, 2), (1, 3), (w - 3, 1), (w - 3, 2)):      # oil
                if 0 <= x < w and 0 <= y < h:
                    px[y][x] = OIL
            if bitten:
                for y in range(1, h - 1, 2):
                    px[y][w - 1] = CLEAR                # the bite's teeth marks
            return px
        if face == 'bottom':
            return grid(w, h, BREAD[2])
        layers = [BREAD[2], BREAD[0], rgb('#c8443a'), rgb('#f4c430'), BREAD[0], BREAD[2]]
        rows = [layers[min(len(layers) - 1, int(y * len(layers) / h))] for y in range(h)]
        px = [[rows[y] if lit(face) else tone(rows[y], 0.82) for x in range(w)] for y in range(h)]
        if bitten and face == 'left':                   # where it was bitten, the inside shows soft
            for y in range(1, h - 1):
                for x in range(w):
                    if px[y][x] in (BREAD[0], tone(BREAD[0], 0.82)):
                        px[y][x] = rgb('#fbeacc')
        return px
    return paint


def watch(face, w, h):
    """A pocket watch: brass case, a white dial, the hands at ten to two."""
    if face != 'front':
        return metal(B)(face, w, h)

    def at(r, a):
        if r > 1.1:
            return CLEAR
        if r > 0.68:
            return B[0] if a < -1.5 else B[1] if a < 1.0 else B[2]
        return rgb('#141414') if r < 0.22 or (r < 0.55 and (abs(a + 2.2) < 0.3 or abs(a + 0.9) < 0.25)) else rgb('#fdf8ec')
    return disc(w, h, at)


def tin(face, w, h):
    """The oil can: copper, a brass band, a dark drop painted on its side."""
    px = metal(C)(face, w, h)
    if face in ('front', 'back', 'right', 'left'):
        for x in range(w):
            px[1][x] = B[1] if lit(face) else B[2]
        if face in ('front', 'left'):
            px[h - 2][w // 2] = OIL
            px[h - 3][w // 2] = OIL
    return px


def flame(face, w, h):
    return [[rgb('#ffffff') if x in range(1, w - 1) and y > 0 else rgb('#9fe4ff') for x in range(w)] for y in range(h)]


def spark(face, w, h):
    return grid(w, h, SPARK[1] if face in ('front', 'right', 'top') else SPARK[2])


def hot(face, w, h):
    return grid(w, h, rgb('#ffb04a') if lit(face) else rgb('#ff7a2a'))


def warm(face, w, h):
    return grid(w, h, rgb('#b05a3a') if lit(face) else rgb('#8a4030'))


def skin(face, w, h):
    px = grid(w, h, S[1] if lit(face) else S[2])
    if face not in ('top', 'bottom') and h > 2:
        px[h - 1] = [S[2] if lit(face) else S[3]] * w
    return px


def bolt_head(face, w, h):
    px = metal(ST)(face, w, h)
    if face == 'top':
        px[h // 2][w // 2] = ST[3]
    return px


def bolt_shaft(face, w, h):
    px = metal(ST)(face, w, h)
    for y in range(h):
        if y % 2 == 1 and face not in ('top', 'bottom'):
            px[y] = [ST[2] if lit(face) else ST[3]] * w     # the thread
    return px


def coil(face, w, h):
    """A spring: a steel wire wound round, the gaps between its turns left open."""
    if face in ('top', 'bottom'):
        return [[ST[1] if x in (0, w - 1) or y in (0, h - 1) else CLEAR for x in range(w)] for y in range(h)]
    return [[(ST[0] if lit(face) else ST[2]) if (x + y) % 3 == 0 else (ST[1] if lit(face) else ST[3]) if (x + y) % 3 == 1 else CLEAR for x in range(w)] for y in range(h)]


BIRD_C = ramp('#f4b07c', '#d27d46', '#a3582c', '#6c3619')


def bird_body(face, w, h):
    """The clockwork bird: a copper belly riveted along its seam."""
    px = metal(BIRD_C)(face, w, h)
    if face in ('right', 'left'):
        for x in range(0, w, 2):
            px[h // 2][x] = B[1]
    if face == 'bottom':
        px = grid(w, h, BIRD_C[2])
    return px


def bird_head(face, w, h):
    px = metal(BIRD_C)(face, w, h)
    if face in ('right', 'left'):                        # an eye of black glass with a spark of light
        px[1][1 if face == 'right' else w - 2] = rgb('#101010')
    return px


def feathers(face, w, h):
    px = metal(B)(face, w, h)
    if face in ('top', 'bottom'):
        for y in range(h):
            for x in range(w):
                if x % 2 == 1:
                    px[y][x] = B[2] if face == 'top' else B[3]
    return px


def wind_key(face, w, h):
    if face in ('right', 'left'):
        return [[CLEAR if 0 < x < w - 1 and 0 < y < h - 1 else B[1] for x in range(w)] for y in range(h)]
    return grid(w, h, B[2])


def glint(face, w, h):
    return grid(w, h, rgb('#ffffff'))


SMEAR = ["......OOO", "...OOOOOO", "OOOOOOO.."]


def smear(face, w, h):
    """Oil wiped across his cheek with the sleeve."""
    if face != 'front':
        return grid(w, h, CLEAR)
    return [[OIL if ch == 'O' and (x + y) % 4 else rgb('#5a4b40') if ch == 'O' else CLEAR for x, ch in enumerate(row)] for y, row in enumerate(SMEAR)]


# looks of his own besides the shared ones, in a group of their own over the eyes: a wink, up at what sits on his cap, cross-eyed
EYES2 = {
    "eyes_wink": ["bbbbbbaabbbbbb", "bKKKKbaabbbbbb", "bWDDWbaabbbbbb", "bWIiWbaabKKKKb", "bwIIwbaabbKKbb"],
    "eyes_up": ["bKKKKbaabKKKKb", "bWDDWbaabWDDWb", "bWIiWbaabWIiWb", "bWWWWbaabWWWWb", "bbwwbbaabbwwbb"],
    "eyes_cross": ["bbbbbbaabbbbbb", "bKKKKbaabKKKKb", "bWWDDbaabDDWWb", "bWWIibaabiIWWb", "bwwIIbaabIIwwb"],
}


def over_face(head, name, rows, key, col, row, group, depth=0.05):
    """Something that lies over the painted face like the eyes and mouths do, in a group of its own."""
    w, h = len(rows[0]), len(rows)
    corner = (head.corner[0] + col / kit.T, head.corner[1] + head.size[1] - (row + h) / kit.T, head.corner[2] - depth)
    return box(head.bone, name, corner, (w / kit.T, h / kit.T, 0.05), kit.strip(rows, key), group=group)


def prop(bone, name, corner, size, paint, glow=0, group=None):
    """A box seen only while a movement shows it: by its own name, unless it is one of several that take turns in a group."""
    return box(bone, name, corner, size, paint, glow, group or name)


# the props that are several boxes, by the names a movement shows them
PROPS = {
    "rag": ("rag", "rag_top"),
    "can": ("can", "can_spout"),
    "torch": ("torch", "torch_nozzle"),
    "bird": ("bird_body", "bird_head", "bird_beak", "bird_tail", "bird_wing_r", "bird_wing_l", "bird_key"),
    "bolt1": ("bolt1_head", "bolt1_shaft"), "bolt2": ("bolt2_head", "bolt2_shaft"), "bolt3": ("bolt3_head", "bolt3_shaft"),
    "stuck": ("stuck_shaft", "stuck_grip", "stuck_head", "stuck_jaw_a", "stuck_jaw_b"),
    "glint": ("glint_x", "glint_y", "glint_z"),
    "splat": ("splat", "splat_crumb"),
    "steam1": ("steam1", "steam1_b"), "steam2": ("steam2", "steam2_b"), "steam3": ("steam3", "steam3_b"), "steam4": ("steam4", "steam4_b"),
    "breath1": ("breath1", "breath1_b"), "breath2": ("breath2", "breath2_b"),
}


def bolt(n):
    return [prop("bolt%d" % n, "bolt%d_head" % n, (-0.6, 0.4, -0.6), (1.2, 0.6, 1.2), bolt_head),
            prop("bolt%d" % n, "bolt%d_shaft" % n, (-0.3, -1.0, -0.3), (0.6, 1.4, 0.6), bolt_shaft)]


# ------------------------------------------------------------------------------------------
# the figure

BODY = Body("male", "stout")
HEAD = BODY.head(head)

FIGURE = Figure(
    "mechanic", BODY,
    bones=[     # name, parent, joint from the parent's joint, rotation at rest
        ("hat", "head", (0, 8.5, 0), None),                # the cap sits high on the brow
        ("flap_r", "hat", (-4.75, -1.5, 0), (0, 0, 4)),
        ("flap_l", "hat", (4.75, -1.5, 0), (0, 0, -4)),
        ("scarf", "body", (2.5, 10.75, -3.1), (-3, 0, -4)),
        ("gear", "body", (0, 8.6, 6.25), None),
        # held in the fist and turned there so that, as he stands, it leans back and away from his head;
        # it goes wherever the fist goes, and a movement turns it in the fist with keys of its own
        ("spanner", "fore_r", (0, -5, 0), (70.2856, -25.7776, 3.4473)),
        ("goggles", "hat", (0, 0, 0), None),               # so they can be pulled down over the eyes
        ("hand_l", "fore_l", (0, -5, 0), None),            # where the left fist holds what he takes out
        ("sandwich", "hand_l", (0, -2.2, 0), None),
        ("glint", "spanner", (0, 14.5, 0), None),
        ("gear_fix", "body", (0, 8.6, 6.25), None),        # the wheel when it sticks: it does not rock
        ("steam1", "body", (6.25, 25.75, 4.25), None), ("steam2", "body", (6.25, 25.75, 4.25), None),
        ("steam3", "body", (6.25, 25.75, 4.25), None), ("steam4", "body", (6.25, 25.75, 4.25), None),
        ("breath1", "head", (0, 1.5, -5.5), None), ("breath2", "head", (0, 1.5, -5.5), None),
        # what moves free of him is placed by the movement, from his feet
        ("bird", "root", (0, 0, 0), None), ("bird_wing_r", "bird", (-0.9, 0.6, -0.2), None),
        ("bird_wing_l", "bird", (0.9, 0.6, -0.2), None), ("bird_key", "bird", (0, 0.8, 0.3), None),
        ("bolt1", "root", (0, 0, 0), None), ("bolt2", "root", (0, 0, 0), None), ("bolt3", "root", (0, 0, 0), None),
        ("stuck", "root", (0, 0, 0), None),                # the spanner when he has let go of it
        ("snowball", "root", (0, 0, 0), None), ("spring", "root", (0, 0, 0), None),
        ("spring_nose", "head", (0, 3.25, -5.0), (90, 0, 0)),     # the same spring on his nose, so it goes where his head goes
        ("chunk1", "root", (0, 0, 0), None), ("chunk2", "root", (0, 0, 0), None), ("chunk3", "root", (0, 0, 0), None),
        ("spark1", "root", (0, 0, 0), None), ("spark2", "root", (0, 0, 0), None), ("spark3", "root", (0, 0, 0), None),
        ("spark4", "root", (0, 0, 0), None), ("spark5", "root", (0, 0, 0), None),
    ],
    parts=[     # box(bone, name, low corner from the bone's joint, size, painter)
        BODY.legs(thigh, shin),
        BODY.over("shin", "boot", boot, out=0.4, rows=(2.5, 6)),
        pair("shin", "toe", (-2.65, -6, -3.6), (5.3, 1.75, 1.6), toe),
        BODY.torso(torso),
        BODY.waist(waist),
        box("body", "bib", (-3.5, 4.5, -3), (7, 5.5, 0.5), bib),
        box("body", "apron", (-5, -6, -3.95), (10, 11, 0.45), apron),
        BODY.over("waist", "belt", belt, out=(0.3, 0.6), rows=(1, 2.5)),
        box("body", "buckle", (-1, 2.25, -4.35), (2, 2, 0.25), buckle),
        box("body", "pouch", (2.25, -0.25, -4.7), (2.5, 2.75, 0.75), pouch),
        box("body", "scarf_wrap", (-4.25, 10.75, -3.1), (8.5, 2, 6.2), scarf),
        box("scarf", "scarf_end", (-1, -4.75, -0.75), (2, 4.75, 0.75), scarf_end),
        # the boiler on his back
        box("body", "boiler", (-3, 5.5, 2.5), (6, 6, 3.5), boiler),
        box("body", "boiler_top", (-2.5, 11.5, 3), (5, 0.75, 2.5), metal(B)),
        box("body", "firebox", (-3.25, 3.5, 2.5), (6.5, 2, 3.75), firebox),
        box("body", "grate", (-1.75, 3.75, 6.15), (3.5, 1.5, 0.2), grate, glow=1),
        box("body", "gauge", (-3.35, 9, 3.5), (0.35, 1.5, 1.5), gauge),
        box("body", "pipe_out", (3, 9, 3.5), (2.5, 1.5, 1.5), pipe),
        box("body", "pipe_up", (5.5, 9, 3.5), (1.5, 15, 1.5), pipe),
        box("body", "pipe_ring", (5.25, 22, 3.25), (2, 0.75, 2), metal(B)),
        box("body", "pipe_stem", (5.75, 24, 3.75), (1, 0.75, 1), pipe_cap),
        box("body", "pipe_cap", (4.75, 24.75, 2.75), (3, 0.5, 3), pipe_cap),
        box("gear", "gear", (-2.75, -2.75, -0.2), (5.5, 5.5, 0.5), cog),
        HEAD,
        box("head", "nose", (-0.5, 2.5, -5), (1, 1.5, 1), nose),
        box("head", "moustache", (-2, 1, -4.5), (4, 1.5, 0.5), moustache),
        box("hat", "crown", (-4.5, -1.5, -4.5), (9, 2.5, 9), crown),
        box("hat", "crown_top", (-3.5, 1, -3.5), (7, 1, 7), crown),
        box("hat", "band", (-4.25, -1.5, -5.25), (8.5, 2.5, 0.75), fur(F)),
        box("hat", "neck_flap", (-4.5, -7.5, 4.25), (9, 6, 0.75), flap),
        box("goggles", "strap", (-4.6, -0.75, -5.35), (9.2, 1, 10), strap),
        box("goggles", "lens_r", (-3.25, -1.5, -6.1), (2.5, 2.5, 0.75), lens),
        box("goggles", "lens_l", (0.75, -1.5, -6.1), (2.5, 2.5, 0.75), lens),
        box("goggles", "bridge", (-0.75, -0.75, -5.85), (1.5, 1, 0.5), metal(B)),
        box("flap_r", "flap_r", (-0.5, -5, -2.5), (1, 5, 4.5), flap),
        box("flap_l", "flap_l", (-0.5, -5, -2.5), (1, 5, 4.5), flap),
        BODY.arms(sleeve, forearm),
        BODY.over("fore", "gauntlet", gauntlet, out=0.35, rows=(2.25, 4)),
        # the spanner: flat, its jaws at the far end
        box("spanner", "spanner_shaft", (-0.75, -3, -0.5), (1.5, 14, 1), steel),
        box("spanner", "spanner_grip", (-0.85, -2.5, -0.6), (1.7, 4.5, 1.2), grip),
        box("spanner", "spanner_head", (-2.75, 11, -0.5), (5.5, 2, 1), steel),
        box("spanner", "spanner_jaw_a", (-2.75, 13, -0.5), (1.75, 3, 1), steel),
        box("spanner", "spanner_jaw_b", (1, 13, -0.5), (1.75, 3, 1), steel),
        face(HEAD, FACE, KEY, EYES, MOUTHS, eyes_at=(1, 4), mouth_at=(5, 12)),
        [over_face(HEAD, name, rows, KEY, 1, 4, "eyes2") for name, rows in EYES2.items()],
        over_face(HEAD, "smear", SMEAR, {"O": OIL, ".": CLEAR}, 7, 9, "smear"),               # rows 9 to 11: between the eyes and the mouth
        # props
        prop("gear_fix", "gear_fix", (-2.75, -2.75, -0.2), (5.5, 5.5, 0.5), cog),
        [[prop("steam%d" % i, "steam%d" % i, (-1.25, -1.25, -1.25), (2.5, 2.5, 2.5), puff(STEAM)),
          prop("steam%d" % i, "steam%d_b" % i, (-0.4, 0.1, -1.0), (2.0, 2.0, 2.0), puff(STEAM))] for i in (1, 2, 3, 4)],
        [[prop("breath%d" % i, "breath%d" % i, (-0.75, -0.75, -0.75), (1.5, 1.5, 1.5), puff(STEAM)),
          prop("breath%d" % i, "breath%d_b" % i, (-0.2, 0.1, -0.5), (1.2, 1.2, 1.2), puff(STEAM))] for i in (1, 2)],
        prop("hand_l", "rag", (-1.3, -4.6, -0.2), (2.6, 3.6, 0.4), rag),
        prop("hand_l", "rag_top", (-1.0, -1.6, -0.6), (2.0, 1.0, 1.2), rag),
        prop("hand_l", "cog_small", (-1.75, -4.6, -0.25), (3.5, 3.5, 0.5), small_cog),
        prop("hand_l", "note", (-1.75, -5.6, -0.1), (3.5, 4.5, 0.2), note),
        prop("sandwich", "sandwich_full", (-2, -0.8, -1.3), (4, 1.6, 2.6), sandwich(False), group="sandwich"),
        prop("sandwich", "sandwich_bite1", (-2, -0.8, -1.3), (3, 1.6, 2.6), sandwich(True), group="sandwich"),
        prop("sandwich", "sandwich_bite2", (-2, -0.8, -1.3), (2, 1.6, 2.6), sandwich(True), group="sandwich"),
        prop("hand_l", "watch", (-1.1, -3.3, -0.3), (2.2, 2.2, 0.6), watch),
        prop("hand_l", "can", (-1.1, -3.4, -1.1), (2.2, 2.2, 2.2), tin),
        prop("hand_l", "can_spout", (-0.25, -2.6, -3.6), (0.5, 0.5, 2.5), metal(B)),
        prop("hand_l", "torch", (-0.5, -3.6, -0.5), (1, 3, 1), metal(IR)),
        prop("hand_l", "torch_nozzle", (-0.3, -3.4, -2.1), (0.6, 0.6, 1.6), metal(C)),
        prop("hand_l", "flame", (-0.25, -3.35, -3.3), (0.5, 0.5, 1.2), flame, glow=1),
        prop("hand_l", "finger", (-0.45, -3.2, -1.6), (0.9, 2.4, 0.9), skin),
        prop("hand_l", "thumb", (-0.45, -0.9, -3.4), (0.9, 0.9, 1.6), skin),
        [prop("glint", n, c, s, glint, glow=1) for n, c, s in (("glint_x", (-1.5, -0.15, -0.15), (3, 0.3, 0.3)),
                                                                ("glint_y", (-0.15, -1.5, -0.15), (0.3, 3, 0.3)),
                                                                ("glint_z", (-0.15, -0.15, -1.5), (0.3, 0.3, 3)))],
        prop("spanner", "hot", (-2.9, 12.3, -0.6), (2.3, 1.9, 1.2), hot, glow=1, group="hot"),
        prop("spanner", "warm", (-2.9, 12.3, -0.6), (2.3, 1.9, 1.2), warm, group="hot"),
        prop("bird", "bird_body", (-0.9, -0.7, -1.2), (1.8, 1.5, 2.6), bird_body),
        prop("bird", "bird_head", (-0.7, 0.4, -2.3), (1.4, 1.4, 1.4), bird_head),
        prop("bird", "bird_beak", (-0.25, 0.8, -3.1), (0.5, 0.4, 0.8), metal(B)),
        prop("bird", "bird_tail", (-0.6, 0.1, 1.2), (1.2, 0.3, 1.8), feathers),
        prop("bird_wing_r", "bird_wing_r", (-2.2, -0.15, -1.0), (2.2, 0.3, 2.0), feathers),
        prop("bird_wing_l", "bird_wing_l", (0, -0.15, -1.0), (2.2, 0.3, 2.0), feathers),
        prop("bird_key", "bird_key", (-0.15, 0, -0.6), (0.3, 1.2, 1.2), wind_key),
        bolt(1), bolt(2), bolt(3),
        prop("stuck", "stuck_shaft", (-0.75, -3, -0.5), (1.5, 14, 1), steel),
        prop("stuck", "stuck_grip", (-0.85, -2.5, -0.6), (1.7, 4.5, 1.2), grip),
        prop("stuck", "stuck_head", (-2.75, 11, -0.5), (5.5, 2, 1), steel),
        prop("stuck", "stuck_jaw_a", (-2.75, 13, -0.5), (1.75, 3, 1), steel),
        prop("stuck", "stuck_jaw_b", (1, 13, -0.5), (1.75, 3, 1), steel),
        prop("snowball", "snowball", (-0.7, -0.7, -0.7), (1.4, 1.4, 1.4), lump(SNOW, 80)),
        prop("hat", "splat", (-3.0, 0.4, -5.3), (6.0, 1.6, 3.8), lump(SNOW, 81)),
        prop("hat", "splat_crumb", (-1.25, 1.9, -4.7), (3.0, 1.0, 2.4), lump(SNOW, 82)),
        [prop("chunk%d" % i, "chunk%d" % i, (-0.45, -0.45, -0.45), (0.9, 0.9, 0.9), lump(SNOW, 82 + i)) for i in (1, 2, 3)],
        prop("spring", "spring", (-0.8, 0, -0.8), (1.6, 3.5, 1.6), coil),
        prop("spring_nose", "spring_nose", (-0.8, 0, -0.8), (1.6, 3.5, 1.6), coil),
        [prop("spark%d" % i, "spark%d" % i, (-0.2, -0.2, -0.2), (0.4, 0.4, 0.4), spark, glow=1) for i in (1, 2, 3, 4, 5)],
    ],
    sway={
        "flap_r": {"z": (0, 1.5, 1.7, 0)},
        "flap_l": {"z": (0, 1.5, 1.7, 1.2)},
        "scarf": {"x": (0, 2.5, 1.9, 0.6), "z": (0, 1.5, 1.3, 0)},
        "gear": {"z": (0, 24, 1.4, 0)},                # the wheel rocks to and fro, a tooth at a time
    },
)
