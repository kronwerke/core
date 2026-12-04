"""The huntress as data: colours, the painted texture, bones and boxes.

Tall and lean, the whole skin of a grey wolf over her: its head as her hood, its ears up,
its fangs over her brow, its forepaws over her shoulders and its tail down the back of her
knees. Under it dark leather and a moss green tunic, a crimson sash, tall boots. A black
braid over her shoulder, a scar through her brow, three red strokes on her cheek. A recurve
bow in her left hand, a quiver over her back, a knife and a horned skull at her belt. The
bones she adds to the shared ones are the wolf's muzzle, ears and tail, the sash's ends, the
quiver, the trophy and the bow.
"""
import kit
from body import Body
from kit import CLEAR, Figure, box, face, grid, lit, metal, pair, parse, ramp, rgb, rnd, seam, tone

# ------------------------------------------------------------------------------------------
# colours

# the wolf's shades lie close together: fur in layers reads as fur only while its shadows stay soft, and as stone or
# camouflage once they are hard
WF = ramp('#e2e1dd', '#c9c7c2', '#b1aea8', '#97948e', '#7c7973')       # the wolf's grey, its flanks, from the light ends of its locks to their roots
WS = ramp('#968c82', '#7e756c', '#6a625a', '#575049', '#45403b')       # its darker saddle, down the back and over the head, a little warm
WC = ramp('#fbf5e8', '#e4d9c4', '#c4b49a', '#988870')                  # the cream of its cheeks, its muzzle's sides and its throat
HIDE = rgb('#7e6452')                                                  # the skin's inside, tanned, where it turns towards her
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


def tufts(w, layer, seed):
    """The tufts of one layer of fur along its lower edge, column by column: how far each column hangs below the edge,
    and how far the tuft it belongs to hangs at its middle. Tufts are three to five wide and pointed."""
    out, i = [], 0
    while len(out) < w + 10:
        width, deep = 3 + rnd(i, layer, seed, 3), 1 + rnd(i, layer, seed + 1, 2)
        out += [(max(0, deep - abs(2 * u - (width - 1)) // 2), deep) for u in range(width)]
        i += 1
    s = rnd(layer, 1, seed, 3)
    return out[s:s + w]


def wolf(shades, seed=0, hem=True, tier=5):
    """The wolf's fur, in layers: each hangs its pointed tufts over the shadow they cast on the next, and is deeper at
    its roots than at its ends; the middle of a long tuft catches the light, and a lock two pixels wide lies deeper
    here and there. Light and dark scattered pixel by pixel read as stone or as noise; layers and clusters read as
    fur. The faces turned from the light show it a shade deeper."""
    sh = list(shades) + [tone(shades[-1], 0.75)] * (5 - len(shades))

    def paint(face, w, h):
        if face == 'bottom':
            return grid(w, h, sh[3])
        off = 0 if lit(face) or face == 'top' else 1
        if face == 'top':                                   # seen from above: the ends of the locks, a deeper lock here and there
            return [[sh[2] if rnd(x // 2, y // 2, seed, 5) == 0 else sh[1] for x in range(w)] for y in range(h)]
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
                        k = 0 if t == deep == 2 and v == 0 else 1      # a tuft of the layer above, its middle catching the light
                    elif v == t:
                        k = 2                                   # the soft shadow under it
                if k is None:
                    k = 2 if v < tier / 2 - 1 else 1
                    if v <= tier / 2 and rnd(x // 2, (y + rnd(x // 2, r, seed + 3, 3)) // 3, seed + 2, 7) == 0:
                        k += 1
                row.append(sh[max(0, min(4, k + off))])
            px.append(row)
        if hem:
            last = tufts(w, 99, seed)
            for x in range(w):
                for i in range(2 - min(2, last[x][0])):
                    px[h - 1 - i][x] = CLEAR
        return px
    return paint


def blend(face, w, h, a, b, mask):
    """Two furs on one face, the second where mask(x, y) says."""
    pa, pb = a(face, w, h), b(face, w, h)
    return [[pb[y][x] if mask(x, y) else pa[y][x] for x in range(w)] for y in range(h)]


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
    """A leather bracer laced over the sleeve, a fingerless glove, her fingers. Seen end on, the fist shows the glove
    over her knuckles and her bare fingers curled under it, so it reads as a hand round the bow or the knife."""
    if face == 'top':
        return grid(w, h, TU[2])
    if face == 'bottom':
        out = []
        for y in range(h):
            row = []
            for x in range(w):
                if y < 2:
                    c = LE[1] if y == 0 else LE[2]          # the glove over the knuckles
                else:
                    c = S[3] if x % 2 == 1 and x < w - 1 else S[1] if y < h - 1 else S[2]     # a finger each, a crease between
                row.append(c)
            out.append(row)
        return out
    px = kit.cloth(face, w, h, LE, 6)
    for x in range(w):
        for y in range(0, 2):
            px[y][x] = TU[1] if lit(face) else TU[2]
    if face in ('front', 'back', 'left', 'right'):
        for y in range(3, h - 5, 2):                        # the bracer's lacing
            px[y][w // 2] = BN[2] if lit(face) else BN[3]
    for y in range(h - 4, h - 1):                           # the glove over the back of the hand
        for x in range(w):
            px[y][x] = LE[1] if lit(face) else LE[2]
        px[y][0] = LE[0] if lit(face) else LE[1]
    for x in range(w):
        px[h - 4][x] = LE[3]                                # the bracer's lower edge
        px[h - 2][x] = (LE[0] if x % 2 == 0 else LE[1]) if lit(face) else LE[2]       # the knuckles
        px[h - 1][x] = (S[1] if x % 2 == 0 or face in ('left', 'right') else S[3]) if lit(face) else (S[2] if x % 2 == 0 else S[3])     # the bare fingers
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


def skin_shape(x, y, w, h):
    """Whether the wolf's skin down her back covers a pixel of its back face: full across the shoulders, drawn in
    at the flanks, full again over the haunches, and cut away at its lower end between the haunches and the tail.
    A rectangle of fur reads as a blanket; the shape of the animal reads as a wolf's skin."""
    d = min(x, w - 1 - x)                                   # from the nearer side edge
    if 0.3 * h <= y < 0.6 * h:                              # the flanks
        inset = 2 if 0.36 * h <= y < 0.54 * h else 1
        return d >= inset + (1 if rnd(y // 2, 0, 41, 3) == 0 else 0)
    if y >= h - 4:                                          # the haunches end in the legs; between them and the tail the skin is cut away
        notch = 4 <= d < 7 + (1 if y >= h - 2 else 0)
        return not (notch and y >= h - 4 + (d - 4) % 3 // 2)
    return True


def pelt(face, w, h):
    """The wolf's skin down her back: the flank's grey, the dark saddle down the middle widening to the haunches,
    in the hood's shadow at the top, shaped like the animal."""
    if face == 'top':
        return grid(w, h, WS[3])
    if face == 'front':                                     # the skin's inside, towards her back
        px = grid(w, h, HIDE)
        return [[px[y][x] if skin_shape(w - 1 - x, y, w, h) else CLEAR for x in range(w)] for y in range(h)]
    if face != 'back':                                      # its edge, seen only where the skin reaches out to it
        px = wolf(WF, 3, tier=5)(face, w, h)
        return [[px[y][x] if skin_shape(0, y, 18, h) else CLEAR for x in range(w)] for y in range(h)]
    px = blend(face, w, h, wolf(WF, 3, tier=5), wolf(WS, 4, tier=5),
               lambda x, y: abs(x - (w - 1) / 2) < 2 + y * 2.5 / h + rnd(y // 2, 0, 4, 2) * 0.8)
    for y in range(3):                                      # the hood's shadow over its upper end
        px[y] = [tone(c, 0.7 + 0.1 * y) if c[3] else c for c in px[y]]
    return [[px[y][x] if skin_shape(x, y, w, h) else CLEAR for x in range(w)] for y in range(h)]


def hood_side(inner, seed, back=False):
    """A side of the hood: the wolf's neck and cheek over hers, in two lengths, the one behind lower so the hood reads
    round. The saddle's dark runs along its top and back, the flank's grey down its middle, and the cream of the
    wolf's throat along the edge round her face, so the side reads as the side of an animal and not as a grey board."""
    def paint(face, w, h):
        if back:
            return hood_side_back(face, w, h, inner, seed)
        if face == inner:
            return grid(w, h, HIDE)
        if face == 'front':                                 # the edge round her face: the long pale fur of the throat
            return throat(seed + 1, hem=True)(face, w, h)
        if face == 'top':
            return grid(w, h, WS[1])
        if face == 'bottom':
            return grid(w, h, WF[3])
        at = (lambda i: i) if face == 'left' else (lambda i: w - 1 - i)     # columns from its front edge
        grey, saddle, cream = wolf(WF, seed), wolf(WS, seed + 2), throat(seed + 3)
        g, sd, cr = grey(face, w, h), saddle(face, w, h), cream(face, w, h)
        px = [[None] * w for _ in range(h)]
        for y in range(h):
            for i in range(w):
                x = at(i)
                edge = 2 + (1 if y > h // 2 else 0) + rnd(y // 3, 0, seed, 2)     # the cream, wider towards the throat
                rear = w - 4 + rnd(y // 3, 1, seed, 2)
                top = 3 + rnd(i // 3, 2, seed, 2)
                px[y][x] = cr[y][x] if i < edge else sd[y][x] if i > rear or y < top else g[y][x]
                if px[y][x][3]:                             # the hood is round: lighter where it turns to the face, deeper to the back
                    px[y][x] = tone(px[y][x], 1.06 - 0.12 * i / (w - 1) - (0.06 if y > h - 6 and i > 3 else 0))
        last = tufts(w, 97, seed)                           # its lower edge hangs in tufts over the shoulder
        for i in range(w):
            for k in range(2 - min(2, last[i][0])):
                px[h - 1 - k][at(i)] = CLEAR
        return px
    return paint


def hood_side_back(face, w, h, inner, seed):
    """The back length of a side of the hood: grey under the saddle, deeper as it turns away to the back."""
    if face == inner or face == 'front':
        return grid(w, h, HIDE)
    if face == 'top':
        return grid(w, h, WS[1])
    if face == 'bottom':
        return grid(w, h, WF[3])
    at = (lambda i: i) if face == 'left' else (lambda i: w - 1 - i)
    g, sd = wolf(WF, seed)(face, w, h), wolf(WS, seed + 2)(face, w, h)
    px = [[None] * w for _ in range(h)]
    for y in range(h):
        for i in range(w):
            x = at(i)
            px[y][x] = sd[y][x] if y < 3 + rnd(i // 3, 2, seed, 2) or i > w - 4 + rnd(y // 3, 1, seed, 2) else g[y][x]
            if px[y][x][3]:
                px[y][x] = tone(px[y][x], 0.94 - 0.1 * i / (w - 1))
    if face in ('left', 'right'):                           # the round of the head at the back: deeper where it turns away
        for y in range(6):
            for i in range(max(0, w - (6 - y)), w):
                px[y][at(i)] = tone(px[y][at(i)], 0.78)
    last = tufts(w, 98, seed)                               # its lower edge hangs in tufts over the shoulder
    for i in range(w):
        for k in range(2 - min(2, last[i][0])):
            px[h - 1 - k][at(i)] = CLEAR
    return px


def throat(seed, hem=False):
    """The long pale fur of the wolf's throat and cheeks: soft locks, light and lighter, a shadow here and there.
    Deep shadows in so pale a fur read as dirt."""
    def paint(face, w, h):
        off = 0 if lit(face) or face == 'top' else 1
        px = [[WC[min(3, (0 if (x + y // 3) % 3 == 0 else 2 if rnd(x, y, seed, 7) == 0 else 1) + off)] for x in range(w)] for y in range(h)]
        if hem and face not in ('top', 'bottom'):
            for x in range(w):
                if rnd(x, 0, seed, 2) == 0:
                    px[h - 1][x] = CLEAR
                if rnd(x, 1, seed, 3) == 0:
                    px[0][x] = CLEAR
        return px
    return paint


def hood_back(face, w, h):
    """The back of the hood: the wolf's dark nape, a deeper stripe down the spine, darker than the skin below it so
    head and skin read apart; its upper corners rounded off."""
    if face == 'front':
        return grid(w, h, HIDE)
    if face != 'back':
        return wolf(WS, 6)(face, w, h)
    px = wolf(WS, 6)('back', w, h)
    spine = wolf([WS[2], WS[3], WS[4], WS[4], WS[4]], 7)('back', w, h)
    for y in range(h):
        for x in range(w):
            if abs(x - (w - 1) / 2) < 1.6 + rnd(y // 3, 0, 7, 2) * 0.6:
                px[y][x] = spine[y][x]
    for y in range(4):                                      # the round of the head: deeper where it turns away at the corners
        for x in list(range(4 - y)) + list(range(w - 4 + y, w)):
            px[y][x] = tone(px[y][x], 0.78)
    return px


def scruff(face, w, h):
    """The skin of the wolf's neck where the hood falls onto her shoulders behind: a thick fold of dark fur, so the
    hood's back runs out into the skin below it instead of standing as a wall."""
    if face == 'front':
        return grid(w, h, HIDE)
    if face == 'top':
        return [[WS[3] if rnd(x // 2, y, 31, 3) == 0 else WS[2] for x in range(w)] for y in range(h)]
    px = wolf(WS, 31, tier=3)(face, w, h)
    for x in range(w):                                      # its upper edge ragged where the locks stand up
        if rnd(x, 0, 31, 3) == 0:
            px[0][x] = CLEAR
    return px


def ruff(face, w, h):
    """The wolf's cheek fur, standing off the hood beside her jaw: cream, its ends ragged."""
    if face in ('back', 'top'):
        return wolf(WF, 16, tier=3)(face, w, h)
    return throat(17, hem=True)(face, w, h)


EYE = rgb('#2a1c14')


def skull(face, w, h):
    """The top of the wolf's head: the saddle's grey over the crown, its eyes on either side of the muzzle, a pale spot
    above each the way a wolf's face is marked."""
    if face == 'bottom':
        return grid(w, h, WS[3])
    if face == 'top':
        px = wolf(WS, 8)(face, w, h)
        for y in range(h):                                  # the dark line down the middle of its brow
            px[y][w // 2 - 1] = WS[3]
            px[y][w // 2] = WS[3]
        return px
    if face != 'front':
        return blend(face, w, h, wolf(WS, 8, hem=False, tier=3), wolf(WC, 9, hem=False, tier=3), lambda x, y: y >= h - 2)
    px = [[WS[1] if (x + y) % 4 else WS[0] for x in range(w)] for y in range(h)]
    for y in range(h):
        px[y][w // 2 - 1], px[y][w // 2] = WS[2], WS[2]
    cx = w // 2
    for side in (-1, 1):                                    # the eyes, almond-shaped and slanted, amber under a dark rim
        x0 = cx + side * 3 - (1 if side < 0 else 0)
        for dx, dy, c in ((0, 0, EYE), (side, 0, rgb('#c08a28')), (2 * side, -1, EYE), (-side, 1, EYE), (side, 1, EYE)):
            if 0 <= x0 + dx < w and 0 <= h - 3 + dy < h:
                px[h - 3 + dy][x0 + dx] = c
        for dx in (0, side):                                # the pale spot over each eye
            if 0 <= x0 + dx < w:
                px[h - 5][x0 + dx] = WC[0]
        for dx in range(-1, 4):                             # the cream of the cheek under it
            xx = x0 + dx * side
            if 0 <= xx < w:
                px[h - 1][xx] = WC[1]
    return px


def cheek(face, w, h):
    """A cheek of the wolf, wider than its crown, its fur cream and tufted."""
    if face in ('top', 'back'):
        return wolf(WS, 18, tier=3)(face, w, h)
    return throat(19, hem=face != 'bottom')(face, w, h)


def muzzle(face, w, h):
    """The wolf's muzzle reaching over her brow: dark along its bridge, cream on its sides, the black line of its lip
    along the lower edge, its teeth under the lip at the front."""
    if face == 'bottom':
        return grid(w, h, WC[3])
    if face == 'top':
        px = [[WS[1] if rnd(x, y, 10, 4) else WS[0] for x in range(w)] for y in range(h)]
        for y in range(h):
            px[y][w // 2 - 1], px[y][w // 2] = WS[2], WS[2]
        return px
    if face == 'back':
        return grid(w, h, WS[2])
    if face == 'front':
        px = [[WC[1] if 0 < x < w - 1 else WC[2] for x in range(w)] for _ in range(h)]
        for x in range(w):
            px[0][x] = WS[1]
            px[h - 2][x] = EYE                              # the lip
            px[h - 1][x] = BN[0] if 0 < x < w - 1 and x % 2 else WC[3]     # its front teeth
        for y in range(1, h - 2):
            px[y][w // 2 - 1] = WC[3]                       # the cleft under the nose
        return px
    px = blend(face, w, h, wolf(WS, 11, hem=False, tier=3), wolf(WC, 12, hem=False, tier=3), lambda x, y: y >= 2)
    for x in range(w):
        px[h - 1][x] = EYE                                  # the lip line runs back to the corner of the mouth
    return px


def bridge(face, w, h):
    """The ridge of the nose along the top of the muzzle, so it reads round."""
    if face in ('top', 'front'):
        return [[WS[0] if rnd(x, y, 13, 4) == 0 else WS[1] for x in range(w)] for y in range(h)]
    return grid(w, h, WS[1] if lit(face) else WS[2])


def wet_nose(face, w, h):
    px = grid(w, h, rgb('#1a1516'))
    if face in ('front', 'top'):
        px[0][0] = rgb('#6e6466')
        if w > 2:
            px[0][1] = rgb('#4a4244')
    if face == 'front' and h > 1:
        px[h - 1][w // 2 - 1], px[h - 1][w // 2] = rgb('#0c0a0a'), rgb('#0c0a0a')     # the nostrils
    return px


def fang(face, w, h):
    return [[BN[0] if y == 0 or lit(face) else BN[1] for _ in range(w)] for y in range(h)]


def ear(face, w, h):
    """An ear, standing and pointed: the saddle's grey outside with a dark tip, cream fur inside."""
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
                    row.append(WS[4])
                elif inside and abs(x - (w - 1) / 2) < (y - 1) * w / (2 * h) - 0.6:
                    row.append(WC[1] if (x + y) % 3 else WC[2])      # the long pale hairs inside
                else:
                    row.append(WS[1] if face == 'back' or x < w / 2 else WS[2])
            px.append(row)
        if inside:
            for x in range(w):
                if px[h - 1][x] != CLEAR and abs(x - (w - 1) / 2) < 1:
                    px[h - 1][x] = rgb('#6a5a52')               # its hollow, deep in
        return px
    if face == 'top':
        return grid(w, h, CLEAR)
    px = grid(w, h, WS[1] if lit(face) else WS[2])
    for y in range(h):
        for x in range(w):
            if y < 2:
                px[y][x] = WS[4]
    if face in ('left', 'right'):                           # its sides slope to the point: nothing stands there above the middle
        for y in range(0, h // 2):
            px[y] = [CLEAR] * w
    return px


def paw(face, w, h):
    """A forepaw hanging over her shoulder, the claws white at its end."""
    px = wolf(WF, 12, hem=False, tier=3)(face, w, h)
    if face not in ('top', 'bottom'):
        for x in range(w):
            px[h - 1][x] = BN[0] if x % 2 == 0 else WF[4]
            px[h - 2][x] = WC[1] if lit(face) else WC[2]
    return px


def hind_leg(face, w, h):
    """A hind leg of the skin, hanging at a corner of it below her knees: grey, buff on its inside, claws at its end."""
    if face == 'front':
        return grid(w, h, HIDE)
    px = wolf(WF, 24, hem=False, tier=4)(face, w, h)
    if face in ('back', 'left', 'right'):
        for x in range(w):
            px[h - 1][x] = BN[1] if x % 2 == 0 else WF[4]
            px[h - 2][x] = WF[3]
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
        ("snout", "hat", (0, 1, -4.75), (14, 0, 0)),          # the wolf's muzzle, dipping over her brow
        ("ear_r", "hat", (-2.1, 2.5, -0.5), (-6, 0, 18)),
        ("ear_l", "hat", (2.1, 2.5, -0.5), (-6, 0, -18)),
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
        box("cape", "hind_leg_r", (-4.75, -16, 0.1), (1.75, 3.5, 0.8), hind_leg),
        box("cape", "hind_leg_l", (3, -16, 0.1), (1.75, 3.5, 0.8), hind_leg),
        box("tail", "tail", (-1.25, -7, -1), (2.5, 7.5, 2), tail),
        box("quiver", "quiver", (-1.25, -5, -1), (2.5, 9, 2), quiver),
        box("quiver", "arrow_a", (-0.65, 4, -0.5), (0.3, 2.5, 0.3), shaft),
        box("quiver", "arrow_b", (0.35, 4, 0.1), (0.3, 3, 0.3), shaft),
        box("quiver", "fletch_a", (-0.85, 5.25, -0.7), (0.7, 2, 0.7), fletching),
        box("quiver", "fletch_b", (0.15, 5.75, -0.1), (0.7, 2, 0.7), fletching),
        box("quiver", "fletch_c", (-0.35, 4.75, 0.45), (0.7, 1.75, 0.7), fletching),
        HEAD,
        box("head", "nose", (-0.5, 3, -4.6), (1, 1.5, 0.6), nose),
        # the hood: the wolf's neck and cheeks over her head, reaching down onto the mantle, its cheek fur standing off
        # beside her jaw
        box("head", "hood_r", (-4.7, -1, -4.4), (0.7, 9.75, 5.4), hood_side('left', 20)),
        box("head", "hood_l", (4, -1, -4.4), (0.7, 9.75, 5.4), hood_side('right', 21)),
        box("head", "hood_r_back", (-4.7, -1, 1), (0.7, 9, 3), hood_side('left', 28, back=True)),
        box("head", "hood_l_back", (4, -1, 1), (0.7, 9, 3), hood_side('right', 29, back=True)),
        box("head", "hood_back", (-4.7, -1, 4), (9.4, 8.25, 0.7), hood_back),
        box("head", "scruff", (-0.5, -2, 4.7), (4.7, 3.5, 1.1), scruff),       # on her left: on her right the quiver's mouth stands there
        box("head", "ruff_r", (-5.4, -1.25, -4.6), (0.9, 5.5, 3.25), ruff),
        box("head", "ruff_l", (4.5, -1.25, -4.6), (0.9, 5.5, 3.25), ruff),
        box("hat", "hood_top", (-4.7, 0, -4.4), (9.4, 0.75, 5), wolf(WS, 5)),
        # the wolf's head on hers: its crown, wider at the cheeks, its neck stepping down behind it so the head reads
        # round from the side; the muzzle below the line of the crown, a ridge along its bridge, the nose at its tip
        # and the fangs of the upper jaw over her brow
        box("hat", "skull", (-3, 0.25, -4.75), (6, 2.5, 5.25), skull),
        box("hat", "wolf_neck", (-4, -0.25, 0.5), (8, 1.5, 2.25), wolf(WS, 22)),
        box("hat", "wolf_nape", (-4, -1, 2.75), (8, 1.25, 2), wolf(WS, 30)),
        box("hat", "cheek_r", (-4.25, 0.1, -4.6), (1.5, 1.75, 2.75), cheek),
        box("hat", "cheek_l", (2.75, 0.1, -4.6), (1.5, 1.75, 2.75), cheek),
        box("snout", "muzzle", (-1.5, -1.25, -3.5), (3, 2, 3.75), muzzle),
        box("snout", "bridge", (-1, 0.75, -3), (2, 0.5, 3.25), bridge),
        box("snout", "nose_tip", (-0.75, 0, -4), (1.5, 1, 0.75), wet_nose),
        box("snout", "fang_r", (-1.35, -2, -3.25), (0.45, 0.75, 0.45), fang),
        box("snout", "fang_l", (0.9, -2, -3.25), (0.45, 0.75, 0.45), fang),
        box("ear_r", "ear_r", (-1.5, 0, -0.5), (3, 3, 1), ear),
        box("ear_l", "ear_l", (-1.5, 0, -0.5), (3, 3, 1), ear),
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
