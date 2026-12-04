"""The huntress as data: colours, the painted texture, bones and boxes.

Tall and lean, the whole skin of a grey wolf over her: its head as her hood, its ears up,
its fangs over her brow, its forepaws over her shoulders and its tail down the back of her
knees. Under it dark leather and a moss green tunic, a crimson sash, tall boots. A black
braid over her shoulder, a scar through her brow, three red strokes on her cheek. A recurve
bow in her left hand, a quiver over her back, a knife and a horned skull at her belt. The
bones she adds to the shared ones are the wolf's ears and tail, the sash's ends, the quiver,
the trophy and the bow.
"""
import kit
from body import Body
from kit import CLEAR, Figure, box, face, grid, lit, metal, pair, parse, ramp, rgb, rnd, seam, tone

# ------------------------------------------------------------------------------------------
# colours

WF = ramp('#e2e5ea', '#c3c9d0', '#9ba2ac', '#6e7580')       # the wolf's grey, its belly and flanks
WS = ramp('#9c958f', '#7c756f', '#5b5652', '#3c3936')       # its darker saddle, down the back
LE = ramp('#86644a', '#634834', '#463326', '#2c2019')       # dark leather
TU = ramp('#74897b', '#57695d', '#3f4e44', '#2a352e')       # the tunic and trousers, a moss grey
CR = ramp('#e65a62', '#bd3444', '#8c2232', '#5d1522')       # the crimson sash, the war paint, the fletchings
BN = ramp('#f7f0dc', '#ded1ae', '#b9a780', '#887754')       # bone: teeth, claws, the skull
YW = ramp('#b47c4c', '#8b5a32', '#653f22', '#422915')       # the bow's yew
H = ramp('#55443e', '#352826', '#241b1a', '#161010')        # hair, near black
S = ramp('#cf946a', '#b07650', '#905c3c', '#6c432b')        # skin, brown and wind-burnt
KEY = {
    'a': S[0], 'b': S[1], 'c': S[2], 'd': S[3],
    'g': H[0], 'H': H[1], 'h': H[2], 'j': H[3],
    'K': rgb('#1e1414'), 'W': rgb('#f6f0e6'), 'w': rgb('#d8cfc4'),
    'D': rgb('#3a1d08'), 'I': rgb('#d48a1c'), 'i': rgb('#ffd878'),
    'z': rgb('#d8a888'), 'r': rgb('#c07560'),
    'P': CR[1], 'p': CR[2],
    'L': rgb('#6a2c30'), 'M': rgb('#3a1416'), 'l': rgb('#c06a6a'), 'T': rgb('#fbf6ec'), '.': CLEAR,
}

# ------------------------------------------------------------------------------------------
# painting


def wolf(shades, seed=0, hem=True):
    """The wolf's fur: locks two pixels wide that lie downwards, each its own shade, parted every few rows."""
    def paint(face, w, h):
        if face == 'bottom':
            return grid(w, h, shades[3])
        s = shades if lit(face) or face == 'top' else [shades[1], shades[2], shades[3], shades[3]]
        px = []
        for y in range(h):
            row = []
            for x in range(w):
                lock = x // 2 + ((y + rnd(x // 2, 0, seed, 5)) // 5) * 7
                k = rnd(lock, 1, seed, 5)
                c = s[0] if k == 0 else s[2] if k == 4 else s[1]
                if (y + rnd(x // 2, 0, seed, 5)) % 5 == 4:
                    c = s[2] if c != s[2] else s[3]         # where one lock ends over the next
                row.append(c)
            px.append(row)
        if hem and face != 'top':
            for x in range(w):
                if (x * 5 + seed) % 7 in (1, 4):
                    px[h - 1][x] = CLEAR
        return px
    return paint


def leather(seed):
    def paint(face, w, h):
        return kit.cloth(face, w, h, LE, seed)
    return paint


def torso(face, w, h):
    """The jerkin, laced at the neck over the tunic; the quiver's strap across it from her right shoulder."""
    px = leather(1)(face, w, h)
    if face == 'front':
        cx = w // 2
        for y in range(0, 5):                               # the tunic in the laced opening
            for x in range(cx - 2 + y // 2, cx + 2 - y // 2):
                px[y][x] = TU[1]
            if y % 2 == 1:
                px[y][cx - 2 + y // 2], px[y][cx + 1 - y // 2] = BN[2], BN[2]
        for y in range(5, h):
            px[y][cx], px[y][cx - 1] = (LE[3], LE[2]) if y % 2 else (LE[2], LE[3])
    if face in ('front', 'back'):
        for y in range(h):
            x = int(y * (w - 2) / max(1, h - 1)) if face == 'front' else w - 2 - int(y * (w - 2) / max(1, h - 1))
            for dx in (0, 1):
                if 0 <= x + dx < w:
                    px[y][x + dx] = LE[0] if lit(face) else LE[1]
            if y == h // 2 and face == 'front':
                px[y][x], px[y][x + 1] = metal(BN)('front', 2, 1)[0]
    return px


def chest(face, w, h):
    px = leather(2)(face, w, h)
    if face == 'front':
        for x in range(w):
            px[0][x] = LE[0]
        for y in range(h):                                  # the strap goes on across
            x = 2 + y
            if x + 1 < w:
                px[y][x], px[y][x + 1] = LE[0], LE[1]
    if face == 'bottom':
        return grid(w, h, LE[3])
    return px


def necklace(face, w, h):
    """Teeth and claws on a cord: what she brought back."""
    if face != 'front':
        return grid(w, h, CLEAR)
    px = grid(w, h, CLEAR)
    for x in range(w):
        y = 0 if x in (0, w - 1) else 1 if x in (1, w - 2) else 2
        px[min(y, h - 1)][x] = LE[3]
    for x in (2, 4, 6, 8, 10):
        if x < w:
            px[h - 1][x] = BN[0] if x != 6 else CR[1]
            if x != 6 and h > 3:
                px[h - 2][x] = BN[1]
    return px


def waist(face, w, h):
    """The crimson sash, wound three times."""
    if face in ('top', 'bottom'):
        return grid(w, h, CR[2])
    px = []
    for y in range(h):
        band = (y // 3) % 2
        c = (CR[0] if band == 0 else CR[1]) if lit(face) else (CR[1] if band == 0 else CR[2])
        row = [c if (x + y) % 5 else tone(c, 0.88) for x in range(w)]
        px.append(row)
    for x in range(w):
        for y in range(2, h, 3):
            px[y][x] = CR[2] if lit(face) else CR[3]
    return px


def sash_end(face, w, h):
    px = kit.cloth(face, w, h, CR, 30)
    if face not in ('top', 'bottom'):
        for x in range(w):
            if x % 2:
                px[h - 1][x] = CLEAR
            px[h - 3][x] = CR[3]
    return px


def knot(face, w, h):
    return kit.cloth(face, w, h, CR, 31)


def belt(face, w, h):
    if face in ('top', 'bottom'):
        return grid(w, h, LE[3])
    px = grid(w, h, LE[1] if lit(face) else LE[2])
    for x in range(w):
        px[0][x] = LE[0] if lit(face) else LE[1]
        px[h - 1][x] = LE[3]
    return px


def buckle(face, w, h):
    """A buckle of bone."""
    px = metal(BN)(face, w, h)
    if face == 'front':
        for y in range(1, h - 1):
            for x in range(1, w - 1):
                px[y][x] = LE[2]
    return px


def sleeve(face, w, h):
    px = kit.cloth(face, w, h, TU, 5)
    if face == 'back':
        seam(px, TU[3], 1, "lr")
    return px


def forearm(face, w, h):
    """A leather bracer laced over the sleeve, a fingerless glove, her fingers."""
    if face == 'top':
        return grid(w, h, TU[2])
    if face == 'bottom':
        return [[S[2] if x % 2 else LE[2] for x in range(w)] for _ in range(h)]
    px = kit.cloth(face, w, h, LE, 6)
    for x in range(w):
        for y in range(0, 2):
            px[y][x] = TU[1] if lit(face) else TU[2]
    if face in ('front', 'back', 'left', 'right'):
        for y in range(3, h - 5, 2):                        # the bracer's lacing
            px[y][w // 2] = BN[2] if lit(face) else BN[3]
    for y in range(h - 3, h):                               # the hand
        for x in range(w):
            px[y][x] = S[1] if lit(face) else S[2]
        px[y][w - 1] = S[2] if lit(face) else S[3]
    for x in range(w):
        px[h - 4][x] = LE[2]
        px[h - 1][x] = S[2] if lit(face) else S[3]
        if face == 'front' and x % 2:
            px[h - 2][x] = S[2]
    return px


def thigh(face, w, h):
    px = kit.cloth(face, w, h, TU, 8)
    if face in ('front', 'right', 'left') and h > 8:        # a patch of leather where she kneels
        for y in range(h - 4, h - 1):
            for x in range(1, w - 1):
                px[y][x] = LE[1] if lit(face) else LE[2]
    return px


def shin(face, w, h):
    return kit.cloth(face, w, h, TU, 9)


def cord(face, w, h):
    return grid(w, h, LE[3])


def boot(face, w, h):
    """Tall boots, laced up the front, a cuff of the wolf's fur at the top."""
    px = kit.cloth(face, w, h, LE, 10)
    if face in ('top', 'bottom'):
        return grid(w, h, WF[1] if face == 'top' else LE[3])
    for x in range(w):
        k = (x * 5 + 1) % 7
        px[0][x] = (WF[0] if k < 4 else WF[1]) if lit(face) else WF[2]
        px[1][x] = (WF[1] if k < 5 else WF[2]) if lit(face) else WF[3]
        if k % 3 == 1:
            px[2][x] = WF[2] if lit(face) else WF[3]
        px[h - 1][x] = LE[3]
    if face == 'front':
        for y in range(4, h - 2, 2):
            px[y][w // 2 - 1], px[y][w // 2] = BN[2], BN[1]
            px[y + 1][w // 2 - 1], px[y + 1][w // 2] = LE[2], LE[2]
    return px


def toe(face, w, h):
    px = kit.cloth(face, w, h, LE, 11)
    if face == 'bottom':
        return grid(w, h, LE[3])
    if face != 'top':
        for x in range(w):
            px[h - 1][x] = LE[3]
    return px


def pelt(face, w, h):
    """The wolf's skin down her back: grey, the dark saddle down the middle, ragged at the end."""
    if face == 'front':                                     # the skin's inside, towards her back
        return grid(w, h, rgb('#b99a82'))
    px = wolf(WF, 3, hem=False)(face, w, h)
    if face == 'back':
        saddle = wolf(WS, 4, hem=False)('back', w, h)
        for y in range(h):
            half = 2 + (y * 3) // h                         # the saddle widens towards the haunches
            for x in range(w // 2 - half, w // 2 + half):
                px[y][x] = saddle[y][x]
    if face not in ('top', 'bottom'):
        for x in range(w):
            k = (x * 5 + 3) % 7
            for y in range(h - 1 - k % 3, h):
                px[y][x] = CLEAR
    return px


def hood(face, w, h):
    """The hood: the wolf's grey, its inside the pale of the skin."""
    if face == 'back' and w > 2 and h > 2:
        return wolf(WS, 6, hem=False)('back', w, h)
    return wolf(WF, 5, hem=False)(face, w, h)


def hood_side(inner):
    def paint(face, w, h):
        if face == inner:
            return grid(w, h, rgb('#a3866f'))
        px = wolf(WF, 7, hem=False)(face, w, h)
        if face == 'front':                                 # the edge round her face: longer fur, lighter
            px = [[WF[0] if (x + y) % 3 else WF[1] for x in range(w)] for y in range(h)]
        return px
    return paint


def skull(face, w, h):
    """The top of the wolf's head on hers: the saddle's grey, its eyes shut on either side of the muzzle."""
    px = wolf(WS, 8, hem=False)(face, w, h)
    if face == 'front':
        for y in range(h):
            for x in range(w):
                px[y][x] = WS[1] if (x + y) % 4 else WS[0]
        for x0 in (2, w - 5):                               # the eyes, long and narrow, shut
            px[h - 2][x0], px[h - 2][x0 + 1], px[h - 2][x0 + 2] = rgb('#1b1515'), rgb('#1b1515'), WS[3]
            px[h - 3][x0 + 1] = WS[2]
        for x in range(w):
            px[h - 1][x] = WF[2]
    return px


def snout(face, w, h):
    """The wolf's muzzle over her brow, pale beneath, its nose black."""
    if face == 'bottom':
        return grid(w, h, WF[2])
    px = wolf(WS, 9, hem=False)(face, w, h)
    if face in ('left', 'right'):                           # the pale of the lip along the lower edge
        for x in range(w):
            px[h - 1][x] = WF[1]
            px[h - 2][x] = WF[1] if lit(face) else WF[2]
    if face == 'front':
        px = [[WF[1] if y > 1 else WS[1] for _ in range(w)] for y in range(h)]
        for x in range(w // 2 - 1, w // 2 + 1):
            px[0][x] = rgb('#151112')
            px[1][x] = rgb('#151112')
        px[0][w // 2 - 1] = rgb('#615759')                  # the shine on the nose
        for x in range(w):
            px[h - 1][x] = WF[2]
    if face == 'top':
        for y in range(h):
            px[y][w // 2 - 1] = WS[3] if y < h - 2 else WS[2]
            px[y][w // 2] = WS[2]
    return px


def wet_nose(face, w, h):
    px = grid(w, h, rgb('#1a1516'))
    if face in ('front', 'top'):
        px[0][0] = rgb('#5e5456')
    return px


def fang(face, w, h):
    return [[BN[0] if y == 0 or lit(face) else BN[1] for _ in range(w)] for y in range(h)]


def ear(face, w, h):
    """An ear, standing and pointed: grey outside, dark at its tip, darker and soft inside."""
    if face in ('front', 'back'):
        inside = face == 'front'
        px = []
        for y in range(h):
            row = []
            for x in range(w):
                edge = abs(x - (w - 1) / 2) - (y + 1) * w / (2 * h)
                if edge > 0.01:
                    row.append(CLEAR)
                elif y < 2:
                    row.append(WS[3])
                elif inside and abs(x - (w - 1) / 2) < (y - 1) * w / (2 * h) - 0.6:
                    row.append(rgb('#5e4f4a') if y < h - 2 else rgb('#d6d0c8'))
                else:
                    row.append(WS[1] if face == 'back' or x < w / 2 else WS[2])
            px.append(row)
        return px
    if face == 'top':
        return grid(w, h, CLEAR)
    px = grid(w, h, WS[1] if lit(face) else WS[2])
    for y in range(h):
        for x in range(w):
            if y < 2:
                px[y][x] = WS[3]
    if face in ('left', 'right'):                           # its sides slope to the point: nothing stands there above the middle
        for y in range(0, h // 2):
            px[y] = [CLEAR] * w
    return px


def paw(face, w, h):
    """A forepaw hanging over her shoulder, the claws white at its end."""
    px = wolf(WF, 12, hem=False)(face, w, h)
    if face not in ('top', 'bottom'):
        for x in range(w):
            px[h - 1][x] = BN[0] if x % 2 == 0 else WF[3]
            px[h - 2][x] = WF[2] if lit(face) else WF[3]
    return px


def tail(face, w, h):
    """The tail: bushy, the saddle's dark along its top, a black tip."""
    px = wolf(WF, 14, hem=False)(face, w, h)
    if face in ('back', 'right', 'left'):
        dark = wolf(WS, 15, hem=False)(face, w, h)
        for y in range(h // 2):
            px[y] = dark[y]
    if face not in ('top', 'bottom'):
        for y in range(h - 3, h):
            for x in range(w):
                px[y][x] = rgb('#2a2626') if (x + y) % 3 else rgb('#3c3636')
        for x in range(w):
            if x in (0, w - 1):
                px[h - 1][x] = CLEAR
    if face == 'bottom':
        return grid(w, h, rgb('#2a2626'))
    return px


def quiver(face, w, h):
    px = kit.cloth(face, w, h, LE, 40)
    if face in ('top', 'bottom'):
        return grid(w, h, LE[3])
    for x in range(w):                                      # a band of fur at its mouth, rings of crimson cord
        px[0][x] = WF[1] if lit(face) else WF[2]
        px[1][x] = WF[2] if lit(face) else WF[3]
        px[h // 3][x] = CR[1] if lit(face) else CR[2]
        px[2 * h // 3][x] = CR[1] if lit(face) else CR[2]
    if face == 'back':
        for y in range(h // 3 + 2, 2 * h // 3 - 1):
            px[y][w // 2] = BN[1] if y % 2 else BN[2]       # bone beads
    return px


def shaft(face, w, h):
    return [[YW[0] if lit(face) else YW[1] for _ in range(w)] for _ in range(h)]


def fletching(face, w, h):
    px = [[CR[0] if (y + x) % 3 else CR[1] for x in range(w)] for y in range(h)]
    if face not in ('top', 'bottom'):
        for x in range(w):
            px[h - 1][x] = BN[1]
    return px


def sheath(face, w, h):
    px = kit.cloth(face, w, h, LE, 42)
    if face not in ('top', 'bottom'):
        for y in range(1, h, 3):
            for x in range(w):
                px[y][x] = BN[2] if lit(face) else BN[3]
    return px


def antler(face, w, h):
    px = grid(w, h, BN[1] if lit(face) else BN[2])
    for y in range(h):
        if y % 2:
            px[y][0] = BN[3]
    return px


def trophy(face, w, h):
    """A small skull with horns, the first of the big ones she brought down."""
    px = grid(w, h, BN[1] if lit(face) else BN[2])
    if face == 'front':
        px = [[BN[1] for _ in range(w)] for _ in range(h)]
        px[1][0], px[1][w - 1] = rgb('#1a1212'), rgb('#1a1212')         # the eye holes
        px[1][1], px[1][w - 2] = rgb('#2c1e1c'), rgb('#2c1e1c')
        px[h - 1][1], px[h - 1][2] = BN[3], BN[0]
        px[0][1] = BN[0]
    if face == 'top':
        px[0][0] = BN[0]
    return px


def horn(face, w, h):
    return [[BN[2] if y == 0 else BN[3] if not lit(face) else BN[1] for _ in range(w)] for y in range(h)]


def limb(face, w, h):
    """The bow's yew, dark along its back."""
    px = grid(w, h, YW[1] if lit(face) else YW[2])
    if w > 1:
        for y in range(h):
            px[y][0] = YW[0] if lit(face) else YW[1]
    return px


def grip(face, w, h):
    return [[CR[1] if y % 2 else LE[1] for _ in range(w)] for y in range(h)]


def nock(face, w, h):
    return grid(w, h, BN[0] if lit(face) else BN[2])


def string(face, w, h):
    return grid(w, h, rgb('#efe6cf') if lit(face) else rgb('#c8bca0'))


# the face, as you look at her; her nose stands before it as a box of its own
FACE = [
    "HHHHHHHHHHHHHHHH",
    "HHgHHHHhhHHHHgHH",
    "hHHbaaaaaaaabHHh",
    "hhbazaaaaaaaabhh",
    "hbKKzbbaabbbKKbh",
    "hbbbKKbaabKKbbbh",
    "hbKKKKbaabKKKKbh",
    "hKWDiWbaabWDiWKh",
    "hbwIIwbaabwIIwbh",
    "hbPPcbbaabbcPPbh",
    "hPPbbbbaabbbbPPh",
    "hbbbbbbbbbbbbbbh",
    "hbbbbbbccbbLbbbh",
    "cbbbbLLLLLLbbbbc",
    "cbbbbbbccbbbbbbc",
    "dccbbbbbbbbbbccd",
]
# what can lie over the eyes and brows (columns 1 to 14, rows 4 to 8) and over the mouth (columns 4 to 11, rows 12 to 14)
EYES = {
    "eyes_shut": ["bKKzbbaabbbKKb", "bbbKKbaabKKbbb", "bbbbbbaabbbbbb", "KKKKKbaabKKKKK", "bbccbbaabbccbb"],
    "eyes_happy": ["bKKzKbaabKKKKb", "bbbbbbaabbbbbb", "bbKKbbaabbKKbb", "bKbbKbaabKbbKb", "bbbbbbaabbbbbb"],
    "eyes_half": ["bKKzbbaabbbKKb", "bbbKKbaabKKbbb", "bbbbbbaabbbbbb", "KKKKKbaabKKKKK", "bwIIwbaabwIIwb"],
    "eyes_wide": ["bKKzKbaabKKKKb", "bbbbbbaabbbbbb", "KKKKKbaabKKKKK", "bWDiWbaabWDiWb", "bWIIWbaabWIIWb"],
    "eyes_left": ["bKKzbbaabbbKKb", "bbbKKbaabKKbbb", "bKKKKbaabKKKKb", "KDiWWbaabDiWWK", "bIIwwbaabIIwwb"],
    "eyes_right": ["bKKzbbaabbbKKb", "bbbKKbaabKKbbb", "bKKKKbaabKKKKb", "KWWDibaabWWDiK", "bwwIIbaabwwIIb"],
}
MOUTHS = {
    "mouth_open": ["bbbccbbb", "bLMMMMLb", "bbLLLLbb"],
    "mouth_wide": ["bbbccbbb", "LMTTTTML", "bLMllMLb"],
    "mouth_o": ["bbbccbbb", "bbLMMLbb", "bbbLLbbb"],
    "mouth_grin": ["LbbccbbL", "bLTTTTLb", "bbLLLLbb"],
    "mouth_pout": ["bbbccbbb", "bbbLLbbb", "bbbccbbb"],
    "mouth_chew": ["bbbccbbb", "bbLLLLbr", "bbbbccbb"],         # shut, a cheek full, to one side
    "mouth_chew2": ["bbbccbbb", "rbLLLLbb", "bbccbbbb"],        # and to the other
    "mouth_smile": ["LbbccbbL", "bLLLLLLb", "bbbccbbb"],
}


def head(face, w, h):
    if face == 'front':
        return parse(FACE, KEY)
    if face == 'bottom':
        return grid(w, h, S[3])
    px = kit.strands(face, w, h, H)
    if face in ('left', 'right'):                           # her cheek before the hair
        front = (lambda i: i) if face == 'left' else (lambda i: w - 1 - i)
        for y in range(6, h):
            px[y][front(0)] = S[1] if face == 'right' else S[2]
            if y > 9:
                px[y][front(1)] = S[2]
    return px


def nose(face, w, h):
    if face == 'front':
        return [[S[0], S[1]], [S[1], S[2]], [S[2], S[3]]][:h]
    if face == 'bottom':
        return grid(w, h, S[3])
    return grid(w, h, S[1] if lit(face) else S[2])


def braid(face, w, h):
    """Her braid, bound with crimson cord near its end and a feather tucked into it."""
    if face in ('top', 'bottom'):
        return grid(w, h, H[2])
    px = []
    for y in range(h):
        row = []
        for x in range(w):
            k = (int(abs(x - (w - 1) / 2)) + y) % 4
            c = H[0] if k == 0 else H[3] if k == 3 else H[1] if k == 1 else H[2]
            if not lit(face) and face != 'back':
                c = H[2] if c in (H[0], H[1]) else H[3]
            row.append(c)
        px.append(row)
    for x in range(w):
        px[h - 6][x], px[h - 5][x] = CR[0] if lit(face) else CR[1], CR[2]
    for i, y in enumerate(range(h - 3, h)):
        for x in range(w):
            if x < i or x >= w - i:
                px[y][x] = CLEAR
    return px


def feather(face, w, h):
    if face not in ('front', 'back'):
        return grid(w, h, CLEAR)
    return [[CLEAR if (x == 0 and y < 2) else BN[0] if y % 3 else rgb('#3a3030') for x in range(w)] for y in range(h)]


# ------------------------------------------------------------------------------------------
# the bow: a recurve, its limbs stepping back towards the string and flicking forward at the tips

BOW_HALF, BOW_STEP, BOW_DRAW = 11.5, 1.5, 3.5


def bow_parts():
    """The bow's limbs as a staircase of short lengths, the string straight from tip to tip; in the bow's own measure, x towards the string."""
    parts = [box("bow", "bow_grip", (-0.5, -1.5, -0.5), (1, 3, 1), grip)]
    n = 7
    for side, sign in (("up", 1), ("lo", -1)):
        for i in range(n):
            y0 = 1.5 + i * BOW_STEP
            mid = y0 + BOW_STEP / 2
            off = round(BOW_DRAW * (mid / BOW_HALF) ** 2 * 4) / 4
            if i == n - 1:
                off -= 0.75                                  # the recurve
            y = y0 if sign > 0 else -y0 - BOW_STEP
            parts.append(box("bow", "bow_%s%d" % (side, i), (off - 0.5, y, -0.5), (1, BOW_STEP, 1), limb))
        tip_y = 1.5 + n * BOW_STEP
        parts.append(box("bow", "bow_nock_" + side, (BOW_DRAW - 1.5, tip_y if sign > 0 else -tip_y - 0.5, -0.5), (1, 0.5, 1), nock))
    parts.append(box("bow", "bow_string", (BOW_DRAW - 0.85, -12, -0.1), (0.2, 24, 0.2), string))
    return parts


# ------------------------------------------------------------------------------------------
# the figure

BODY = Body("female", "slim", height=1)
HEAD = BODY.head(head)

FIGURE = Figure(
    "huntress", BODY,
    bones=[     # name, parent, joint from the parent's joint, rotation at rest
        ("hair", "head", (-3.6, 1.25, -2.4), (-8, 0, 8)),         # the braid comes out from under the hood and lies over her right shoulder
        ("hat", "head", (0, 8, 0), None),                        # the wolf's head on hers
        ("ear_r", "hat", (-2.1, 3.25, 0), (-6, 0, 18)),
        ("ear_l", "hat", (2.1, 3.25, 0), (-6, 0, -18)),
        ("tail", "cape", (0, -13.5, 0.75), (12, 0, 0)),
        ("sash", "body", (3.25, 3.5, -1.5), (0, 0, -4)),
        ("trophy", "body", (3.4, 3.25, -2.1), None),
        ("quiver", "body", (-0.5, 8, 4.25), (0, 0, -26)),
        ("bow", "fore_l", (0, -5.25, 0), None),
    ],
    parts=[     # box(bone, name, low corner from the bone's joint, size, painter)
        BODY.legs(thigh, shin),
        BODY.over("shin", "boot", boot, out=0.35, rows=(0.5, 7)),
        pair("shin", "toe", (-1.95, -6.5, -2.9), (3.9, 1.5, 1.25), toe),
        BODY.torso(torso),
        BODY.chest(chest),
        BODY.waist(waist),
        BODY.over("waist", "belt", belt, out=(0.3, 0.45), rows=(3.25, 4.5)),
        box("body", "buckle", (-1, 0.5, -2.35), (2, 1.25, 0.25), buckle),
        box("body", "knot", (2.5, 3.25, -2.15), (2, 1.75, 1), knot),
        box("sash", "sash_end_a", (-0.75, -4.5, -0.4), (1.5, 4.5, 0.4), sash_end),
        box("sash", "sash_end_b", (0.5, -3.5, -0.2), (1.25, 3.5, 0.4), sash_end),
        box("body", "sheath", (-4.4, -3.5, -1.25), (1, 5, 1.5), sheath),
        box("body", "knife_grip", (-4.3, 1.5, -1.1), (0.8, 2, 1.2), antler),
        box("trophy", "trophy", (-0.9, -2.75, -0.9), (1.8, 2, 1.8), trophy),
        box("trophy", "trophy_horn_a", (-1.3, -1.25, -0.25), (0.5, 1.5, 0.5), horn),
        box("trophy", "trophy_horn_b", (0.8, -1.25, -0.25), (0.5, 1.5, 0.5), horn),
        box("trophy", "trophy_cord", (-0.15, -0.75, -0.15), (0.3, 0.75, 0.3), cord),
        BODY.over("torso", "mantle", wolf(WF, 1), out=(0.6, 0.75), rows=(-0.75, 2.5)),
        box("body", "necklace", (-2.75, 8.75, -3.35), (5.5, 1.5, 0.2), necklace),
        box("body", "paw_r", (-4.1, 6.25, -3.35), (1.75, 5, 0.75), paw),
        box("body", "paw_l", (2.35, 6.25, -3.35), (1.75, 5, 0.75), paw),
        box("cape", "pelt", (-4.5, -13.5, 0), (9, 14, 1), pelt),
        box("tail", "tail", (-1.25, -7, -1), (2.5, 7.5, 2), tail),
        box("quiver", "quiver", (-1.25, -5, -1), (2.5, 9, 2), quiver),
        box("quiver", "arrow_a", (-0.65, 4, -0.5), (0.3, 2.5, 0.3), shaft),
        box("quiver", "arrow_b", (0.35, 4, 0.1), (0.3, 3, 0.3), shaft),
        box("quiver", "fletch_a", (-0.85, 5.25, -0.7), (0.7, 2, 0.7), fletching),
        box("quiver", "fletch_b", (0.15, 5.75, -0.1), (0.7, 2, 0.7), fletching),
        box("quiver", "fletch_c", (-0.35, 4.75, 0.45), (0.7, 1.75, 0.7), fletching),
        HEAD,
        box("head", "nose", (-0.5, 3, -4.6), (1, 1.5, 0.6), nose),
        box("head", "hood_r", (-4.6, 0, -4.4), (0.6, 8.75, 8.4), hood_side('left')),
        box("head", "hood_l", (4, 0, -4.4), (0.6, 8.75, 8.4), hood_side('right')),
        box("head", "hood_back", (-4.6, 0, 4), (9.2, 8.75, 0.6), hood),
        box("hat", "hood_top", (-4.6, 0, -4.4), (9.2, 0.75, 9), hood),
        box("hat", "skull", (-3.25, 0.5, -4.75), (6.5, 2.75, 7), skull),
        box("hat", "snout", (-1.75, 0.5, -8.25), (3.5, 2.25, 3.5), snout),
        box("hat", "nose_tip", (-0.75, 2.25, -8.65), (1.5, 0.75, 1.25), wet_nose),
        box("hat", "fang_r", (-1.5, -0.25, -8), (0.5, 0.75, 0.5), fang),
        box("hat", "fang_l", (1, -0.25, -8), (0.5, 0.75, 0.5), fang),
        box("ear_r", "ear_r", (-1.25, 0, -0.4), (2.5, 3.5, 0.8), ear),
        box("ear_l", "ear_l", (-1.25, 0, -0.4), (2.5, 3.5, 0.8), ear),
        box("hair", "braid", (-0.75, -8.5, -0.75), (1.5, 8.5, 1.5), braid),
        box("hair", "feather", (-1.75, -6.5, -0.1), (1, 3, 0.2), feather),
        BODY.arms(sleeve, forearm),
        BODY.over("arm", "shoulder", wolf(WF, 2), out=((0.6, 0), 0.5), rows=(-0.5, 2)),
        bow_parts(),
        face(HEAD, FACE, KEY, EYES, MOUTHS, eyes_at=(1, 4), mouth_at=(4, 12)),
    ],
    sway={
        "cape": {"x": (-3, 2, 1.9, 0)},
        "tail": {"x": (0, 3, 1.9, 0.8), "z": (0, 6, 1.1, 0)},     # the tail swings as if it still had a will
        "hair": {"x": (0, 2, 1.9, 0.5)},
        "ear_r": {"z": (0, 2, 2.3, 0)},
        "ear_l": {"z": (0, 2, 2.3, 1.1)},
        "sash": {"x": (0, 3, 1.9, 0.3), "z": (0, 2, 1.4, 0)},
        "trophy": {"x": (0, 5, 1.9, 0.9)},
    },
    upright={"bow": (0, 180, -6)},             # the bow stands upright at her side, its string towards her, whatever her arm does
)
