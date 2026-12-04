"""What the sorceress conjures, catches and drops in her idles, painted, and the bones it rides on.

Every box here has a group of its own: it is drawn only while a movement names it. Things
in her hand ride on `palm` (above the palm when the forearm lies level) or `fist` (where the
fingers close); both stay upright whatever the arm does, so a cup does not spill and a fish
hangs down. Things loose in the air ride on `air_a`, `air_b`, `air_c`, whose joints lie at her
feet: a movement places them by shifting them. Her own small faces (a blush, a wink, a tongue)
lie on the head like the eyes and mouths do.
"""
import math

from kit import CLEAR, box, grid, parse, rgb, rnd

from .figure import F, FACE, FACE_KEY, G, H, I, N, P, S, SNOWFLAKE, V, W, EYES

SNOW = [rgb(c) for c in ('#ffffff', '#eef4fc', '#d6e2f2', '#b4c6e0')]
SMOKE = [rgb(c) for c in ('#f2f0f6', '#d2d0dc', '#aaa8b8', '#84829a')]
FLAME = [rgb(c) for c in ('#fffbe0', '#ffe27a', '#ffb03a', '#f2701e', '#c8401a')]
LEATHER = [rgb(c) for c in ('#9a6a42', '#7a4f2e', '#5a371f', '#3c2414')]
FISH = [rgb(c) for c in ('#e6f2f6', '#a9c8d6', '#6f97ae', '#3f6580', '#24405a')]
CARROT = [rgb(c) for c in ('#ffb050', '#f08428', '#c0601a')]
COAL = rgb('#26232e')
PAPER = [rgb(c) for c in ('#fff8e6', '#f1e6c8', '#d8c8a0')]
INK = rgb('#7a6a8a')
TEA = [rgb(c) for c in ('#c27a3a', '#9a5420')]
WATER = [rgb(c) for c in ('#eaf6ff', '#bfe4fb', '#8fcdf2')]


def blank(w, h):
    return grid(w, h, CLEAR)


def flat(draw, sides=('front', 'back')):
    """Something flat: `draw(w, h, face)` paints the broad faces named, the rest is left clear."""
    def paint(face, w, h):
        return draw(w, h, face) if face in sides else blank(w, h)
    return paint


def lumpy(shades, seed, round_off=True, dots=None):
    """A soft round thing out of a box: every face shaded towards its middle, the corners clear so it reads round."""
    def paint(face, w, h):
        px = blank(w, h)
        cx, cy = (w - 1) / 2, (h - 1) / 2
        lit = face in ('front', 'right', 'top')
        for y in range(h):
            for x in range(w):
                r = math.hypot((x - cx) / max(1, w / 2), (y - cy) / max(1, h / 2))
                if round_off and r > 1.12 and w > 3 and h > 3:
                    continue
                k = 0 if r < 0.45 else 1 if r < 0.85 else 2
                if not lit:
                    k += 1
                if y < cy - 0.5 and k > 0 and face != 'bottom':
                    k -= 1                                     # the light falls from above
                if face == 'bottom':
                    k = 3
                if rnd(x, y, seed + len(face), 11) == 0:
                    k = min(3, k + 1)
                px[y][x] = shades[min(3, k)]
        if dots and face == 'front':
            for x, y, c in dots(w, h):
                px[y][x] = c
        return px
    return paint


# ------------------------------------------------------------------------------------------
# snow and smoke


def powder(face, w, h):
    """A burst of powder snow: loose flakes on every face, most of the box clear."""
    px = blank(w, h)
    for y in range(h):
        for x in range(w):
            k = rnd(x, y, 71 + len(face) * 3, 9)
            if k == 0:
                px[y][x] = SNOW[0]
            elif k == 1:
                px[y][x] = SNOW[2]
    return px


def puff(face, w, h):
    """A puff of grey smoke, dense in the middle and coming apart at the edge."""
    px = blank(w, h)
    cx, cy = (w - 1) / 2, (h - 1) / 2
    for y in range(h):
        for x in range(w):
            r = math.hypot(x - cx, y - cy) / (w / 2)
            k = rnd(x, y, 33 + len(face), 7)
            if r < 0.6 or (r < 0.95 and k > 2) or (r < 1.2 and k == 6):
                shade = 0 if y < cy - 1 else 1 if r < 0.7 else 2
                if face in ('back', 'left', 'bottom'):
                    shade += 1
                px[y][x] = SMOKE[min(3, shade)]
    return px


def shoulder_snow(face, w, h):
    """Snow that settled on her shoulder: a mound, round on top, crumbling at its foot."""
    if face == 'bottom':
        return grid(w, h, SNOW[2])
    px = blank(w, h)
    c = (w - 1) / 2
    if face == 'top':                                            # only the crown of the mound reaches the top
        for y in range(h):
            for x in range(w):
                if math.hypot((x - c) / (w / 2), (y - (h - 1) / 2) / (h / 2)) < 0.62:
                    px[y][x] = SNOW[0] if rnd(x, y, 5, 6) else SNOW[1]
        return px
    lit = face in ('front', 'right')
    for x in range(w):
        top = int(round((h - 1) * ((x - c) / (w / 2)) ** 2 * 0.9))
        for y in range(top, h):
            px[y][x] = (SNOW[0] if y <= top + 1 else SNOW[1]) if lit else (SNOW[1] if y <= top + 1 else SNOW[2])
        if rnd(x, 1, 7 + len(face), 3) == 0:                     # the foot crumbles
            px[h - 1][x] = CLEAR
    return px


def frost(face, w, h):
    """Her breath on the crystal: a pale bloom with the ice showing through it."""
    px = blank(w, h)
    for y in range(h):
        for x in range(w):
            k = rnd(x, y, 19 + len(face), 5)
            if k < 3:
                px[y][x] = SNOW[1] if k == 0 else SNOW[2] if k == 1 else rgb('#cfe6f4')
    return px


def glint(w, h, face):
    """A four pointed twinkle."""
    px = blank(w, h)
    c = w // 2
    for i in range(w):
        d = abs(i - c)
        col = I[0] if d < 2 else I[1]
        if d < c:
            px[c][i] = col
            px[i][c] = col
    for dx, dy in ((1, 1), (-1, -1), (1, -1), (-1, 1)):
        px[c + dy][c + dx] = I[0]
    px[c][c] = rgb('#ffffff')
    return px


# ------------------------------------------------------------------------------------------
# fire, light and ice


def flame(shades, seed):
    """A tongue of flame: broad at the root, ragged towards the tip, the faces alike so it burns all round."""
    def paint(face, w, h):
        if face == 'bottom':
            return grid(w, h, shades[1])
        if face == 'top':
            return blank(w, h)
        px = blank(w, h)
        for y in range(h):
            up = (h - 1 - y) / max(1, h - 1)                  # 0 at the root, 1 at the tip
            half = (w / 2) * (1 - up ** 1.6) + 0.3
            for x in range(w):
                d = abs(x - (w - 1) / 2)
                if d > half or (up > 0.55 and rnd(x, y, seed + len(face), 3) == 0 and d > half - 1):
                    continue
                k = 0 if d < half * 0.35 and up < 0.6 else 1 if d < half * 0.7 else 2
                if up > 0.75:
                    k = min(len(shades) - 1, k + 1)
                px[y][x] = shades[min(len(shades) - 1, k)]
        return px
    return paint


def ball(shades):
    """A ball of light: bright at heart, a ring of colour, the corners clear."""
    def paint(face, w, h):
        px = blank(w, h)
        c = (w - 1) / 2
        for y in range(h):
            for x in range(w):
                r = math.hypot(x - c, y - c) / (w / 2)
                if r > 1.05:
                    continue
                px[y][x] = shades[0] if r < 0.4 else shades[1] if r < 0.8 else shades[2]
        return px
    return paint


BALLS = (
    [rgb(c) for c in ('#ffffff', '#9be6ff', '#36a9ea')],          # ice
    [rgb(c) for c in ('#fbefff', '#c690ff', '#8d52e4')],          # violet
    [rgb(c) for c in ('#fffbe6', '#f5cb52', '#d2942a')],          # gold
)


def flake(w, h, face):
    key = {'I': I[1], 'i': I[2], 'W': I[0], '.': CLEAR}
    return parse(SNOWFLAKE, key)


def star(w, h, face):
    """A fallen star of five points, gold with a white heart."""
    px = blank(w, h)
    c = (w - 1) / 2
    for y in range(h):
        for x in range(w):
            dx, dy = x - c, y - c
            r = math.hypot(dx, dy) / (w / 2)
            a = math.atan2(dx, -dy)
            edge = 0.42 + 0.58 * abs(math.cos(a * 2.5)) ** 3   # five points, the first straight up
            if r <= edge:
                px[y][x] = rgb('#ffffff') if r < 0.2 else G[0] if r < 0.45 else G[1] if r < edge - 0.15 else G[2]
    return px


def ring(w, h, face):
    """A ring of runes on the ground: two bands of light and signs between them, open in the middle."""
    px = blank(w, h)
    c = (w - 1) / 2
    glyphs = ("x.x/.x./x.x", ".x./xxx/.x.", "xx./.x./.xx", "x../xxx/..x", ".xx/x.x/xx.", "x.x/x.x/.x.")
    for y in range(h):
        for x in range(w):
            r = math.hypot(x - c, y - c)
            if c - 1.2 < r <= c + 0.2:
                px[y][x] = I[1]
            elif c - 2.2 < r <= c - 1.2 and (x + y) % 3 == 0:
                px[y][x] = I[2]
            elif c - 8.6 < r <= c - 7.6:
                px[y][x] = V[1]
            elif c - 9.4 < r <= c - 8.6 and (x * 3 + y) % 4 == 0:
                px[y][x] = V[2]
    n = 12                                                       # the signs, round the ring between the bands
    for i in range(n):
        a = 2 * math.pi * i / n
        gx, gy = c + math.cos(a) * (c - 4.8), c + math.sin(a) * (c - 4.8)
        rows = glyphs[i % len(glyphs)].split("/")
        for yy, row in enumerate(rows):
            for xx, ch in enumerate(row):
                if ch == 'x':
                    px[int(round(gy)) - 1 + yy][int(round(gx)) - 1 + xx] = I[0] if i % 2 else V[0]
    return px


def flecks(w, h, face):
    """Dots of coloured light a mirror ball throws on the snow."""
    px = blank(w, h)
    c = (w - 1) / 2
    cols = (I[0], V[1], G[1], rgb('#ff8fc0'), rgb('#9dffb8'))
    for i in range(46):
        a = i * 2.39996
        r = 4 + (c - 3) * math.sqrt((i + 0.5) / 46)
        x, y = int(round(c + math.cos(a) * r)), int(round(c + math.sin(a) * r))
        col = cols[i % len(cols)]
        for dx, dy in ((0, 0), (1, 0), (0, 1), (1, 1)):
            if 0 <= x + dx < w and 0 <= y + dy < h:
                px[y + dy][x + dx] = col
    return px


def mirrorball(face, w, h):
    """The crystal as a mirror ball: small square mirrors in dark grout, a few catching the light or a colour."""
    px = blank(w, h)
    tiles = (rgb('#dfe7f4'), rgb('#b9c6dc'), rgb('#94a4c2'), rgb('#ffffff'), I[0], rgb('#ffb3d6'))
    for y in range(h):
        for x in range(w):
            if x % 3 == 2 or y % 3 == 2:
                px[y][x] = rgb('#4a5878') if face in ('front', 'right', 'top') else rgb('#3a4562')
                continue
            k = rnd(x // 3, y // 3, 3 + len(face), 9)
            c = tiles[3] if k == 0 else tiles[4] if k == 1 else tiles[5] if k == 2 else tiles[0] if k < 5 else tiles[1] if k < 8 else tiles[2]
            if (x % 3, y % 3) == (0, 0) and c in tiles[:3]:
                c = tiles[0]                                     # each mirror lit at its upper corner
            px[y][x] = c
    for x in (0, w - 1):
        for y in (0, h - 1):
            px[y][x] = CLEAR
    return px


# ------------------------------------------------------------------------------------------
# what comes out of the portal before the donut


FISH_ROWS = [         # held by the tail, head down; as it hangs before her
    "..k....k..",
    "..kk..kk..",
    "...kkkk...",
    "....kk....",
    "....ss....",
    "...sssd...",
    "..ssssdd..",
    "..sssssd..",
    ".fssssssd.",
    ".sssssssd.",
    ".lsssssdd.",
    ".llssssdd.",
    "..lsssssf.",
    "..llsssd..",
    "..lllssd..",
    "..lwBlsd..",
    "..llllsd..",
    "...lllp...",
    "....pp....",
]


def fish(w, h, face):
    key = {'k': FISH[3], 's': FISH[2], 'd': FISH[3], 'l': FISH[1], 'f': FISH[4], 'w': rgb('#ffffff'), 'B': rgb('#14141c'), 'p': rgb('#d9909a'), '.': CLEAR}
    px = parse(FISH_ROWS, key)
    if face == 'back':                                           # the other flank: the same fish, the eye on its side
        px = [list(reversed(r)) for r in px]
    return px


def fish_body(face, w, h):
    if face in ('front', 'back'):
        return fish(w, h, face)
    return blank(w, h)


def boot_shaft(face, w, h):
    """An old boot's shaft, hanging by its rim: worn leather, laces gone grey, a patch."""
    if face == 'top':
        px = grid(w, h, LEATHER[3])                              # the dark inside
        for x in range(w):
            px[0][x] = px[h - 1][x] = LEATHER[1]
        for y in range(h):
            px[y][0] = px[y][w - 1] = LEATHER[1]
        return px
    if face == 'bottom':
        return grid(w, h, LEATHER[2])
    lit = face in ('front', 'right')
    px = grid(w, h, LEATHER[1] if lit else LEATHER[2])
    for y in range(h):
        px[y][0] = LEATHER[0] if lit else LEATHER[1]
        px[y][w - 1] = LEATHER[2] if lit else LEATHER[3]
    for x in range(w):
        px[0][x] = LEATHER[0] if lit else LEATHER[1]
    if face == 'front':                                          # the laces, criss-cross
        for y in range(2, h - 1, 2):
            px[y][1], px[y][w - 2] = SMOKE[1], SMOKE[1]
            px[y + 1 if y + 1 < h else y][w // 2] = SMOKE[2]
    if face == 'right':
        for y in range(2, 5):
            for x in range(1, 3):
                px[y][x] = P[1]                                  # a patch of the cape's cloth
    return px


def boot_foot(face, w, h):
    """The foot of the boot, its toe to her left so it shows its side: a scuffed toe cap, a thick sole with nails."""
    if face == 'bottom':
        px = grid(w, h, rgb('#2a1a10'))
        for x in range(1, w - 1, 2):
            px[h // 2][x] = rgb('#5a4030')                       # nails in the sole
        return px
    if face == 'top':
        px = grid(w, h, LEATHER[1])
        for y in range(h):
            for x in range(w - 3, w):
                px[y][x] = LEATHER[0]
        return px
    lit = face in ('front', 'right', 'left')
    px = grid(w, h, LEATHER[1] if lit else LEATHER[2])
    for x in range(w):
        px[h - 1][x] = rgb('#2a1a10')                            # the sole
        px[0][x] = LEATHER[0] if lit else LEATHER[1]
    if face in ('front', 'back'):
        toe = range(w - 3, w) if face == 'front' else range(0, 3)
        for x in toe:                                            # the toe cap, rubbed pale
            for y in range(0, h - 1):
                px[y][x] = LEATHER[0]
        hole = w - 2 if face == 'front' else 1
        px[1][hole] = LEATHER[3]                                 # and a hole in it
    return px


def snowball(face, w, h):
    return lumpy(SNOW, 40)(face, w, h)


def splat(face, w, h):
    """The snowball, flattened on her hat: a cap of snow with drips down the sides."""
    if face == 'top':
        return lumpy(SNOW, 41, round_off=False)(face, w, h)
    if face == 'bottom':
        return grid(w, h, SNOW[2])
    px = grid(w, h, SNOW[0] if face in ('front', 'right') else SNOW[1])
    for x in range(w):
        drip = rnd(x, 0, 9 + len(face), 5)
        for y in range(h):
            if y >= 2 + drip and y > 1:
                px[y][x] = CLEAR
    return px


# ------------------------------------------------------------------------------------------
# the snowman and what he leaves


def snow_part(seed, buttons=False):
    def paint(face, w, h):
        px = lumpy(SNOW, seed)(face, w, h)
        if buttons and face == 'front':
            for y in (h // 3, 2 * h // 3):
                px[y][w // 2] = COAL
        return px
    return paint


def snow_head(face, w, h):
    px = lumpy(SNOW, 52)(face, w, h)
    if face == 'front':
        px[2][1] = px[2][w - 2] = COAL                           # eyes
        for x in range(1, w - 1):                                # a smile of coal
            if x in (1, w - 2):
                continue
            px[4][x] = COAL if x % 2 == 0 else px[4][x]
    return px


def carrot(face, w, h):
    px = grid(w, h, CARROT[1] if face in ('front', 'right', 'top') else CARROT[2])
    if face in ('left', 'right', 'top', 'bottom'):
        for x in range(w):
            if x % 2 == 0:
                px[0 if face != 'bottom' else h - 1][x] = CARROT[2]
    if face == 'front':
        px[0][0] = CARROT[0]
    return px


def tiny_hat(face, w, h):
    """Her own hat, as small as a snowman wears it."""
    if face == 'bottom':
        return grid(w, h, N[3])
    px = grid(w, h, N[1] if face in ('front', 'right', 'top') else N[2])
    for x in range(w):
        px[h - 1][x] = G[1]
    if face == 'front':
        px[1][w // 2] = G[0]
    return px


def puddle(face, w, h):
    """What is left: a puddle with the nose, two coals and the little hat in it."""
    px = blank(w, h)
    if face != 'top':
        return px
    c, d = (w - 1) / 2, (h - 1) / 2
    for y in range(h):
        for x in range(w):
            r = math.hypot((x - c) / (w / 2), (y - d) / (h / 2))
            if r < 0.95 - 0.08 * (rnd(x, y, 3, 3) == 0):
                px[y][x] = WATER[0] if r < 0.35 and x < c else WATER[1] if r < 0.75 else WATER[2]
    for x in range(int(c) - 1, int(c) + 3):
        px[int(d)][x] = CARROT[1]
    px[int(d) - 1][int(c) + 3] = CARROT[0]
    px[int(d) - 3][int(c) - 3] = COAL
    px[int(d) + 2][int(c) + 4] = COAL
    for x in range(2, 5):
        px[int(d) + 1][x] = N[1]
    px[int(d)][3] = G[1]
    return px


# ------------------------------------------------------------------------------------------
# tea


def cup(face, w, h):
    """A porcelain cup with a band of blue, full of tea."""
    if face == 'top':
        px = grid(w, h, TEA[0])
        for x in range(w):
            px[0][x] = px[h - 1][x] = SNOW[1]
        for y in range(h):
            px[y][0] = px[y][w - 1] = SNOW[1]
        px[1][1] = rgb('#e0a060')
        return px
    if face == 'bottom':
        return grid(w, h, SNOW[3])
    lit = face in ('front', 'right')
    px = grid(w, h, SNOW[0] if lit else SNOW[2])
    for x in range(w):
        px[1][x] = I[2] if lit else I[3]
        px[h - 1][x] = SNOW[2] if lit else SNOW[3]
    if face == 'front':
        px[2][w // 2] = G[1]
    return px


def handle(face, w, h):
    px = grid(w, h, SNOW[1] if face in ('front', 'left', 'top') else SNOW[2])
    if face in ('front', 'back') and h > 2 and w > 1:
        px[1][0] = CLEAR                                         # the eye of the handle
    return px


def saucer(face, w, h):
    if face == 'top':
        px = grid(w, h, SNOW[0])
        for x in range(w):
            px[0][x] = px[h - 1][x] = I[2]
        for y in range(h):
            px[y][0] = px[y][w - 1] = I[2]
        return px
    return grid(w, h, SNOW[2] if face != 'bottom' else SNOW[3])


def steam(w, h, face):
    """Three wisps rising, swaying as they go."""
    px = blank(w, h)
    for i, x0 in enumerate((1, 3, 5)):
        for y in range(h):
            x = int(round(x0 + 0.8 * math.sin(y * 0.9 + i * 2)))
            if 0 <= x < w and rnd(x, y, i + 5, 4) != 0 and y < h - (i % 2):
                px[y][x] = rgb('#ffffff') if y < h // 2 else rgb('#e8eef8')
    return px


# ------------------------------------------------------------------------------------------
# the book


def cover(face, w, h):
    """One half of an open book: pages on top, violet leather below and round the edge."""
    if face == 'top':
        px = grid(w, h, PAPER[0])
        for y in range(h):
            px[y][0] = PAPER[2]
            px[y][w - 1] = PAPER[1]
        for y in range(2, h - 2, 2):                              # lines of writing
            for x in range(1, w - 1):
                if rnd(x, y, 4, 5) != 0:
                    px[y][x] = INK
        for x in range(1, w - 1):
            px[0][x] = px[h - 1][x] = PAPER[1]
        return px
    if face == 'bottom':
        px = grid(w, h, V[3])
        for x in range(w):
            px[0][x] = px[h - 1][x] = G[2]
        cx, cy = w // 2, h // 2
        for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
            px[cy + dy][cx + dx] = G[0] if (dx, dy) == (0, 0) else G[1]
        return px
    px = grid(w, h, PAPER[1])                                    # the edges of the pages, the cover below them
    for x in range(w):
        px[h - 1][x] = V[3]
    return px


def page(face, w, h):
    if face in ('top', 'bottom'):
        px = grid(w, h, PAPER[0])
        for y in range(2, h - 2, 2):
            for x in range(1, w - 1):
                if rnd(x, y, 8 + len(face), 5) != 0:
                    px[y][x] = INK
        return px
    return grid(w, h, PAPER[1])


# ------------------------------------------------------------------------------------------
# small company


def spirit(face, w, h):
    """A snow spirit: a puff of snow with a face, a blush and a light inside."""
    px = lumpy([rgb('#ffffff'), rgb('#f0f8ff'), rgb('#cfe8fa'), rgb('#a8d4f2')], 60)(face, w, h)
    if face == 'front':
        px[2][1] = px[2][w - 2] = rgb('#1a3f8f')
        px[3][1] = px[3][w - 2] = rgb('#36a9ea')
        px[3][0] = px[3][w - 1] = rgb('#ffb8c8')
        px[4][w // 2 - 1] = px[4][w // 2] = rgb('#d5687a')
    return px


def wings(w, h, face):
    """Two small wings of ice either side of the spirit, nothing between."""
    px = blank(w, h)
    for side in (0, 1):
        for y in range(h):
            for i in range(3 - abs(y - 1)):
                x = i if side == 0 else w - 1 - i
                px[y][x] = I[0] if i == 0 else I[1]
    return px


Z_ROWS = ["zzzz", "..z.", ".z..", "zzzz"]


def zed(w, h, face):
    return parse(Z_ROWS, {'z': rgb('#dfeaff'), '.': CLEAR})


# ------------------------------------------------------------------------------------------
# her own small faces, laid over the painted face as the eyes and mouths are


def over_face(rows, col, row, key=FACE_KEY):
    return rows, col, row, key


BLUSH = ["lLLl......lLLl", "brrb......brrb"]
WINK = [EYES["eyes_shut"][0][:7] + FACE[6][8:15], EYES["eyes_shut"][1][:7] + FACE[7][8:15],
        EYES["eyes_shut"][2][:7] + FACE[8][8:15], EYES["eyes_shut"][3][:7] + FACE[9][8:15]]
DIZZY = ["bKbbKbbbbKbbKb", "bbKKbbbbbbKKbb", "bbKKbbabbbKKbb", "bKbbKbcbbKbbKb"]


def face_strip(head, rows, col, row, depth=0.1):
    """A thin box before the face, as kit.face places one, a little further out than the eyes and mouths."""
    from kit import T, strip
    w, h = len(rows[0]), len(rows)
    corner = (head.corner[0] + col / T, head.corner[1] + head.size[1] - (row + h) / T, head.corner[2] - depth)
    return corner, (w / T, h / T, 0.05), strip(rows, FACE_KEY)


def parts(head):
    """Every box of what she conjures, with its bone and group."""
    out = []

    def one(bone, name, corner, size, paint, glow=0):
        out.append(box(bone, name, corner, size, paint, glow, group=name))

    # on her
    one("body", "shoulder_snow", (4.0, 12.6, -2.2), (4.8, 1.8, 4.0), shoulder_snow)
    one("crystal", "frost", (-1.2, -2.2, -1.2), (2.4, 4.4, 2.4), frost)
    one("crystal", "mirrorball", (-2.25, -2.25, -2.25), (4.5, 4.5, 4.5), mirrorball, glow=1)
    one("crystal", "glint", (-2.6, 0.2, -1.6), (3.5, 3.5, 0.05), flat(glint), glow=1)
    one("hat_mid", "splat", (-3.3, 2.6, -3.3), (6.6, 1.5, 6.6), splat)
    for name, rows, col, row in (("blush", BLUSH, 1, 10), ("wink", WINK, 1, 6), ("dizzy", DIZZY, 1, 6)):
        corner, size, paint = face_strip(head, rows, col, row)
        out.append(box("head", name, corner, size, paint, group=name))
    one("head", "tongue", (-0.6, 0.75, -4.75), (1.2, 0.6, 0.7), lambda f, w, h: grid(w, h, rgb('#e37888') if f in ('top', 'front') else rgb('#c45468')))
    # in her hand
    one("palm", "flame", (-1.1, 0, -1.1), (2.2, 3.6, 2.2), flame(FLAME[1:], 3), glow=1)
    one("palm", "flame_heart", (-0.6, 0, -0.6), (1.2, 2.0, 1.2), flame(FLAME[:3], 5), glow=1)
    one("palm", "flake", (-3.25, 0.5, -0.05), (6.5, 6.5, 0.1), flat(flake), glow=1)
    one("palm", "snowball", (-1.1, 0, -1.1), (2.2, 2.2, 2.2), snowball)
    one("palm", "saucer", (-1.8, 0, -1.8), (3.6, 0.4, 3.6), saucer)
    one("palm", "cup", (-1.2, 0.4, -1.2), (2.4, 2.0, 2.4), cup)
    one("palm", "cup_handle", (1.2, 0.8, -0.3), (0.7, 1.2, 0.6), handle)
    one("steam", "steam", (-1.8, 0, -0.05), (3.5, 4.5, 0.1), flat(steam))
    one("fist", "fish", (-2.5, -9.5, -0.5), (5, 9.5, 1), fish_body)
    one("fist", "boot_shaft", (-1.1, -4.2, -1.1), (2.2, 4.2, 2.2), boot_shaft)
    one("fist", "boot_foot", (-1.1, -5.6, -1.1), (4.6, 1.6, 2.2), boot_foot)
    # loose in the air
    one("air_a", "ball_a", (-1, -1, -1), (2, 2, 2), ball(BALLS[0]), glow=1)
    one("air_b", "ball_b", (-1, -1, -1), (2, 2, 2), ball(BALLS[1]), glow=1)
    one("air_c", "ball_c", (-1, -1, -1), (2, 2, 2), ball(BALLS[2]), glow=1)
    one("air_a", "star", (-2.25, -2.25, -0.05), (4.5, 4.5, 0.1), flat(star), glow=1)
    one("air_a", "spirit", (-1.5, -1.5, -1.5), (3, 3, 3), spirit, glow=1)
    one("air_b", "wings", (-3, -0.5, 0.2), (6, 1.5, 0.05), flat(wings), glow=1)
    one("air_a", "flying_snowball", (-1.1, -1.1, -1.1), (2.2, 2.2, 2.2), snowball)
    one("air_a", "zed_a", (-1, -1, -0.05), (2, 2, 0.1), flat(zed))
    one("air_b", "zed_b", (-1, -1, -0.05), (2, 2, 0.1), flat(zed))
    one("air_b", "powder", (-2, -2, -2), (4, 4, 4), powder)
    one("air_c", "puff", (-2, -2, -2), (4, 4, 4), puff)
    one("air_a", "snow_bits", (-1.5, -1.5, -1.5), (3, 3, 3), powder)
    # on the ground
    one("ring", "runes", (-12, -12, -0.05), (24, 24, 0.1), flat(ring), glow=1)
    one("ring", "flecks", (-11, -11, -0.05), (22, 22, 0.1), flat(flecks), glow=1)
    one("snowman", "snow_base", (-2.5, 0, -2.5), (5, 4, 5), snow_part(50))
    one("snowman", "snow_belly", (-1.8, 3.6, -1.8), (3.6, 3, 3.6), snow_part(51, buttons=True))
    one("snowman", "snow_head", (-1.4, 6.3, -1.4), (2.8, 2.6, 2.8), snow_head)
    one("snowman", "snow_nose", (-0.25, 7.1, -2.9), (0.5, 0.5, 1.6), carrot)
    one("snowman", "snow_hat", (-1.0, 8.8, -1.0), (2, 1.5, 2), tiny_hat)
    one("air_c", "puddle", (-4.5, 0.02, -3.5), (9, 0.06, 7), puddle)
    # the book
    one("book_l", "book_left", (0, -0.4, -2.6), (3.6, 0.6, 5.2), cover)
    one("book_r", "book_right", (-3.6, -0.4, -2.6), (3.6, 0.6, 5.2), cover)
    one("page", "book_page", (-3.4, -0.05, -2.4), (3.4, 0.1, 4.8), page)
    return out


BONES = [   # name, parent, joint from the parent's joint, rotation at rest
    ("palm", "fore_l", (0, -5.3, -2.0), None),               # above the palm: what she holds up or conjures in her hand
    ("steam", "palm", (0, 2.6, 0), None),
    ("fist", "fore_l", (0, -6.2, -0.2), None),               # where the fingers close: what she holds by a tail or a rim
    ("air_a", "root", (0, 0, 0), None),                      # loose in the air, placed by shifting
    ("air_b", "root", (0, 0, 0), None),
    ("air_c", "root", (0, 0, 0), None),
    ("ring", "root", (0, 0.12, 0), (90, 0, 0)),              # lying on the snow round her feet
    ("snowman", "root", (3, 0, -11), None),
    ("book", "root", (1, 21.5, -10), (-40, 0, 0)),           # open before her at the height of her chest, tilted towards her
    ("book_l", "book", (0, 0, 0), (0, 0, -14)),
    ("book_r", "book", (0, 0, 0), (0, 0, 14)),
    ("page", "book", (0, 0.25, 0), (0, 0, 14)),
]
UPRIGHT = {"palm": (0, 0, 0), "fist": (0, 0, 0)}
