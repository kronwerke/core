"""The book: the journal, and in direction B every page of the Kronwerke menu.

An open book lying on the screen: a cover of red brown leather with gold tooling and brass
corners, two paper pages with the stack of pages at their outer edges and the fold between
them, a red ribbon, register tabs on the fore edge (one per villager, with the villager's
face) and, in direction B, chapter tabs along the top. On the pages everything is ink: text,
check boxes, frames for items, bars with a coloured wash, rules with a flourish, a wax seal
for what is done, a red stamp for what is ready.

Every function returns a sprite at one texel per GUI pixel. SPRITES lists the ones the game
would load, with the nine-slice border where a sprite is stretched (the middle and edges are
tiled, as GuiGraphics.blitNineSlicedSprite does).
"""
import numpy as np

from kit import Pix, mix, rgba, seamless_noise, BAYER4
from pal import BRASS, RED, PAPER, INK, INK2, INK_FADE, INK_RED, INK_GREEN, INK_BLUE, LEATHER, WASH_BRASS, WASH_GREEN, WASH_BLUE, ICE, DARK, CREAM, NIGHT

K = BRASS
L = LEATHER


# ---- paper ---------------------------------------------------------------------------------

def paper_tile(n=64, seed=3):
    """Paper that tiles: one tone, a faint second one dithered in over wide soft patches (so a
    repeat does not show), and a few short fibres. Quiet enough for ink."""
    p = Pix(n, n, PAPER[1])
    t = seamless_noise(n, n, seed)
    m = np.ones((n, n), bool)
    p.dither(m, PAPER[1], mix(PAPER[0], PAPER[1], 0.45), np.clip((t - 0.45) * 0.9, 0, 0.35))
    rng = np.random.default_rng(seed + 9)
    for _ in range(n * n // 220):
        x, y = rng.integers(0, n, 2)
        ln = rng.integers(1, 3)
        c = mix(PAPER[1], PAPER[3], rng.uniform(0.2, 0.45))
        for k in range(ln):
            p.px((x + k) % n, y, c)
    return p


def snow_cap(w, seed=1):
    """Snow lying on a top edge: low soft humps, a light top and a blue shade under it (the
    cabinet's snow, lower, so it sits on a book's board and on its tabs)."""
    from works import snow_heap
    return snow_heap(w, seed, hmax=3)


def page_edge(h=32):
    """The stack of pages at a page's outer side, a strip that tiles downwards (read left to right: outside to page)."""
    p = Pix(5, h)
    for x, c in enumerate((PAPER[5], PAPER[3], PAPER[4], PAPER[2], PAPER[3])):
        p.rect(x, 0, x + 1, h, c)
    # the pages do not lie quite flush: a darker fleck here and there along the stack
    for y in range(0, h, 7):
        p.px(1, y + 2, PAPER[4])
        p.px(3, y + 5, PAPER[3])
    return p


def page_bottom(w=32):
    """The stack under a page, a strip that tiles sideways (top: the page, bottom: the outermost edge)."""
    p = Pix(w, 4)
    for y, c in enumerate((PAPER[3], PAPER[2], PAPER[4], PAPER[5])):
        p.rect(0, y, w, y + 1, c)
    for x in range(0, w, 9):
        p.px(x + 3, 1, PAPER[3])
        p.px(x + 7, 2, PAPER[3])
    return p


def gutter(h=32, width=14):
    """The fold: the paper darkens as it bends down into the spine. Left page's side; the right one is its mirror."""
    p = Pix(width, h)
    m = np.ones((h, width), bool)
    xx = np.arange(width)[None, :].repeat(h, 0)
    t = (xx / (width - 1)) ** 1.6
    p.a[:] = 0
    p.ramp(m, [PAPER[1], PAPER[2], PAPER[3], PAPER[4]], t, soft=0.7)
    p.rect(width - 1, 0, width, h, PAPER[5])
    return p


# ---- the cover -----------------------------------------------------------------------------

def leather_tile(n=16, seed=5, base=None):
    """Pebbled leather: a mid tone with lighter and darker grains."""
    Lb = base or L
    p = Pix(n, n, Lb[2])
    rng = np.random.default_rng(seed)
    for _ in range(n * n // 6):
        x, y = rng.integers(0, n, 2)
        p.px(x, y, Lb[1] if rng.uniform() < 0.45 else Lb[3])
    for _ in range(n * n // 40):
        x, y = rng.integers(0, n, 2)
        p.px(x, y, Lb[0])
    return p


def corner_guard(s=11):
    """A brass corner guard for the cover's top left; the others are its mirrors. Light comes from the top left."""
    p = Pix(s, s)
    xx, yy = p.grid()
    tri = (xx + yy) <= s - 1
    p.mask(tri, K[2])
    p.mask(tri & ((xx == 0) | (yy == 0)), K[1])
    p.mask(tri & (xx + yy == s - 1), K[4])
    p.mask(tri & (xx + yy == s - 2), K[3])
    p.px(0, 0, K[0])
    # a domed rivet
    p.rect(2, 2, 5, 5, K[3])
    p.px(2, 2, K[0])
    p.px(3, 2, K[1])
    p.px(2, 3, K[1])
    p.px(4, 4, K[5])
    # a line of tooling along the hypotenuse
    for i in range(1, s - 3):
        if i % 2 == 0:
            p.px(i, s - 4 - i + 1, K[3])
    return p


def cover(w=48, h=48):
    """The cover as a nine-slice (border 12): dark rim, leather, a raised edge, the double gold line, brass corners."""
    p = Pix(w, h)
    p.rect(1, 0, w - 1, h, L[5])
    p.rect(0, 1, w, h - 1, L[5])
    p.tile(leather_tile(), 1, 1, w - 1, h - 1)
    # the board's edge is rounded: light along the top and left, dark along the bottom and right
    p.hline(2, w - 2, 1, L[0])
    p.vline(1, 2, h - 2, L[1])
    p.hline(2, w - 2, h - 2, L[4])
    p.vline(w - 2, 2, h - 2, L[3])
    # gold tooling: a pressed line with its own light and shadow, and a row of dots inside it
    p.frame(3, 3, w - 3, h - 3, K[3])
    p.hline(4, w - 4, 3, K[2])
    p.vline(3, 4, h - 4, K[2])
    p.hline(4, w - 4, 4, L[4])
    p.vline(4, 4, h - 4, L[4])
    for i in range(7, w - 7, 3):
        p.px(i, 6, K[4])
        p.px(i, h - 7, K[4])
    for i in range(7, h - 7, 3):
        p.px(6, i, K[4])
        p.px(w - 7, i, K[4])
    g = corner_guard(13)
    for fx, fy in ((False, False), (True, False), (False, True), (True, True)):
        a = g.a
        if fx:
            a = a[:, ::-1]
        if fy:
            a = a[::-1]
        q = Pix(1, 1)
        q.a = a.copy()
        if fy:
            # the light still comes from the top left: the lower guards are darker on their outer rim
            q.a[(q.a[..., :3] == np.array(K[1][:3])).all(axis=2)] = K[3]
        p.blit(q, w - 13 if fx else 0, h - 13 if fy else 0)
    return p


def headband(w=10):
    """The little stitched band at the head of the spine, red and cream."""
    p = Pix(w, 4)
    p.rect(0, 0, w, 4, L[5])
    for x in range(1, w - 1):
        c = RED[0] if (x // 2) % 2 == 0 else CREAM
        p.px(x, 1, c)
        p.px(x, 2, mix(c, L[4], 0.45))
    return p


def ribbon(length=26):
    """The bookmark: a red ribbon that comes out of the fold and hangs over the bottom of the cover."""
    w = 7
    p = Pix(w, length)
    p.rect(0, 0, w, length - 3, RED[1])
    p.vline(0, 0, length - 3, RED[3])
    p.vline(1, 0, length - 3, RED[0])
    p.vline(w - 1, 0, length - 3, RED[3])
    p.vline(w - 2, 0, length - 3, RED[2])
    for y in range(3, length - 4, 5):
        p.px(3, y, RED[0])
    # the swallowtail
    for i in range(3):
        y = length - 3 + i
        p.rect(0, y, 3 - i, y + 1, RED[1 if i < 2 else 2])
        p.rect(w - 3 + i, y, w, y + 1, RED[2 if i < 2 else 3])
        p.px(0, y, RED[3])
        p.px(w - 1, y, RED[3])
    return p


def shadow(w, h, a=110):
    """A hard shadow the book throws on the world: flat and see-through, no blur."""
    p = Pix(w, h)
    p.rect(1, 0, w - 1, h, (8, 6, 12, a))
    p.rect(0, 1, w, h - 1, (8, 6, 12, a))
    return p


# ---- tabs ----------------------------------------------------------------------------------

TAB_TINTS = {
    # a tab's leather per villager, from what each wears: light, mid, dark
    'sorceress': ('#4f6fb8', '#3a5296', '#283a70'),
    'mechanic': ('#4f8f7a', '#3b705f', '#2a5246'),
    'scientist': ('#a04f86', '#7d3b69', '#5a2a4c'),
    'smith': ('#c2743a', '#9a5a2c', '#6e3f20'),
    'clockmaker': ('#b54452', '#8e3340', '#66232f'),
    'huntress': ('#6f7f58', '#566443', '#3d4830'),
    'innkeeper': ('#bf4a3c', '#98392e', '#6c2820'),
    'gardener': ('#6aa04e', '#53803c', '#3b5c2b'),
    'cartographer': ('#5e78a8', '#475d86', '#334462'),
}


def _hexes(t):
    from kit import hexc
    return [hexc(h) for h in t]


def fore_tab(kind, chosen=False, w=26, h=24):
    """A register tab on the right page's fore edge. Its left 6 px lie under the page; the face sits on a paper plate."""
    T = _hexes(TAB_TINTS[kind])
    if chosen:
        T = [mix(c, CREAM, 0.18) for c in T]
    p = Pix(w, h)
    # the outline: the left side runs on under the page, the two outer corners are rounded
    p.rect(0, 0, w - 2, h, DARK)
    p.rect(w - 2, 1, w - 1, h - 1, DARK)
    p.rect(w - 1, 2, w, h - 2, DARK)
    p.rect(0, 1, w - 2, h - 1, T[1])
    p.rect(w - 2, 2, w - 1, h - 2, T[1])
    p.hline(0, w - 3, 1, T[0])
    p.px(w - 3, 2, T[0])
    p.hline(0, w - 3, h - 2, T[2])
    p.px(w - 3, h - 3, T[2])
    p.vline(w - 2, 3, h - 3, T[2])
    # stitching along the outer edge
    for y in range(4, h - 4, 3):
        p.px(w - 4, y, mix(T[0], CREAM, 0.4))
    # the plate for the face, sunk into the tab
    px0, py0 = w - 24, 2
    p.rect(px0, py0, px0 + 20, py0 + 20, mix(T[2], DARK, 0.5))
    p.rect(px0 + 1, py0 + 1, px0 + 19, py0 + 19, PAPER[2] if not chosen else PAPER[1])
    p.hline(px0 + 1, px0 + 19, py0 + 1, PAPER[3])
    return p


def top_tab(w, active=False, tint=None, h=17):
    """A chapter tab on the top edge, w wide; the active one is paper and runs into its page."""
    p = Pix(w, h)
    xx, yy = p.grid()
    body = np.ones((h, w), bool)
    for (cx, cy) in ((2, 2), (w - 3, 2)):
        body &= ~((np.abs(xx - cx) >= 1) & (yy < 2) & (((xx - cx) ** 2 + (yy - cy) ** 2) > 4) & ((xx < 2) | (xx > w - 3)))
    if active:
        p.mask(body, PAPER[4])
        inner = body & (xx >= 1) & (xx < w - 1) & (yy >= 1)
        p.mask(inner, PAPER[1])
        p.mask(inner & (yy == 1), PAPER[0])
        p.mask(inner & (xx == w - 2), PAPER[2])
    else:
        T = _hexes(tint)
        p.mask(body, DARK)
        inner = body & (xx >= 1) & (xx < w - 1) & (yy >= 1)
        p.mask(inner, T[1])
        p.mask(inner & (yy == 1), T[0])
        p.mask(inner & (xx == 1), T[0])
        p.mask(inner & (xx == w - 2), T[2])
        # its foot is in the shadow of the page above it
        p.mask(inner & (yy >= h - 3), T[2])
        p.mask(inner & (yy == h - 1), mix(T[2], DARK, 0.5))
    return p


# ---- ink on paper --------------------------------------------------------------------------

def box(kind):
    """A check box drawn in ink, 9 by 9: open, done (a tick that runs out of the box), ready (a star)."""
    p = Pix(10, 9)
    p.frame(0, 1, 8, 9, INK2)
    if kind == 'done':
        for x, y in ((2, 5), (3, 6), (4, 5), (5, 4), (6, 3), (7, 2), (8, 1), (9, 0)):
            p.px(x, y, INK_GREEN)
            p.px(x, y - 1, INK_GREEN)
    elif kind == 'ready':
        for x, y in ((4, 2), (3, 3), (4, 3), (5, 3), (2, 4), (3, 4), (4, 4), (5, 4), (6, 4), (3, 5), (5, 5), (4, 6)):
            p.px(x, y, INK_RED)
        p.rect(3, 4, 6, 5, INK_RED)
    return p


def slot():
    """A frame for an item on paper: pencilled, with the paper inside a shade darker, 18 by 18."""
    p = Pix(18, 18)
    p.rect(0, 0, 18, 18, PAPER[4])
    p.rect(1, 1, 17, 17, PAPER[2])
    p.hline(1, 17, 1, PAPER[3])
    p.vline(1, 1, 17, PAPER[3])
    p.px(0, 0, (0, 0, 0, 0))
    p.px(17, 0, (0, 0, 0, 0))
    p.px(0, 17, (0, 0, 0, 0))
    p.px(17, 17, (0, 0, 0, 0))
    return p


def bar_frame(w=40, h=7):
    """An ink frame for a bar (nine-slice, border 2): the paper inside is a shade darker."""
    p = Pix(w, h)
    p.rect(1, 0, w - 1, h, INK2)
    p.rect(0, 1, w, h - 1, INK2)
    p.rect(1, 1, w - 1, h - 1, PAPER[3])
    p.hline(1, w - 1, 1, PAPER[4])
    return p


def bar_fill(colours, h=5, period=4):
    """A bar's wash: light top, dark foot, a diagonal hatching every few pixels (tiles sideways)."""
    p = Pix(period * 4, h, colours[1])
    p.hline(0, period * 4, 0, colours[0])
    p.hline(0, period * 4, h - 1, colours[2])
    for x in range(period * 4):
        for y in range(1, h - 1):
            if (x + y) % period == 0:
                p.px(x, y, colours[2])
    return p


def rule(w=64):
    """An ink line with a flourish in the middle (the middle is drawn once, the line tiles)."""
    p = Pix(w, 5)
    p.hline(0, w, 2, INK_FADE)
    c = w // 2
    for dx, dy in ((0, 0), (-1, 1), (1, 1), (0, 2), (-1, 3), (1, 3), (0, 4), (-2, 2), (2, 2)):
        p.px(c + dx, dy, INK2)
    p.hline(c - 5, c - 2, 1, INK_FADE)
    p.hline(c + 3, c + 6, 3, INK_FADE)
    return p


def seal(text_mark='crown'):
    """A red wax seal pressed onto the page, 17 by 17, the crown pressed into it."""
    p = Pix(17, 17)
    xx, yy = p.grid()
    d = np.hypot(xx - 8, yy - 8)
    ang = np.arctan2(yy - 8, xx - 8)
    blob = d <= 7.2 + 0.9 * np.sin(ang * 5 + 0.7)
    p.mask(blob, RED[2])
    p.mask(blob & (d <= 5.6), RED[1])
    p.mask(blob & (d <= 5.6) & (xx + yy < 14), RED[0])
    p.mask(blob & ~np.roll(blob, 1, axis=0), RED[0])
    p.mask(blob & ~np.roll(blob, -1, axis=0), RED[3])
    p.mask(blob & ~np.roll(blob, -1, axis=1), RED[3])
    # the impression: a crown with three points, sunk into the wax
    for x, y in ((5, 6), (8, 5), (11, 6), (5, 7), (8, 6), (11, 7), (5, 8), (6, 8), (7, 7), (8, 7), (9, 7), (10, 8), (11, 8), (5, 9), (6, 9), (7, 9), (8, 9), (9, 9), (10, 9), (11, 9)):
        p.px(x, y, RED[3])
    for x in range(5, 12):
        p.px(x, 10, RED[0])
    p.px(4, 3, (240, 200, 200, 255))
    return p


def stamp(w, h=13):
    """A red ink stamp frame (nine-slice, border 3), the ink a little uneven."""
    p = Pix(w, h)
    p.frame(0, 0, w, h, INK_RED)
    p.frame(2, 2, w - 2, h - 2, INK_RED)
    for x in range(3, w - 3, 5):
        p.px(x, 0, PAPER[1])
    for y in (4,):
        p.px(w - 1, y, PAPER[1])
    return p


GLYPHS = {
    # small ink signs, 9 by 9; X ink, r red ink, g green, b blue, o paper hole
    'sword': ['.......XX', '......X.X', '.....X.X.', '....X.X..', 'X..X.X...', '.XX.X....', '..XX.....', '.X.XX....', 'X...X....'],
    'compass': ['...XXX...', '..X.r.X..', '.X..r..X.', 'X...r...X', 'X..XXX..X', 'X...X...X', '.X..X..X.', '..X...X..', '...XXX...'],
    'flag': ['XXXXX....', 'XrrrrX...', 'XrrrrrX..', 'XrrrrX...', 'XXXXX....', 'X........', 'X........', 'X........', 'X........'],
    'talk': ['.XXXXXXX.', 'X.......X', 'X.X.X.X.X', 'X.......X', '.XXXXXXX.', '..X......', '.X.......', '.........', '.........'],
    'key': ['.XXX.....', 'X...X....', 'X.o.XXXXX', 'X...X.X.X', '.XXX..X..', '.........', '.........', '.........', '.........'],
    'crown': ['.........', 'X...X...X', 'XX.XXX.XX', 'XXXXXXXXX', 'XrXXbXXrX', 'XXXXXXXXX', '.........', '.........', '.........'],
    'quill': ['.......XX', '......XXX', '.....XXX.', '....XXX..', '...XXX...', '..XXX....', '..XX.....', '.X.......', 'X........'],
    'gear': ['...X.X...', '.XXXXXXX.', '.XX...XX.', 'XX..X..XX', '.X.XXX.X.', 'XX..X..XX', '.XX...XX.', '.XXXXXXX.', '...X.X...'],
    'eye': ['.........', '..XXXXX..', '.X.....X.', 'X..XbX..X', 'X..bbb..X', '.X..b..X.', '..XXXXX..', '.........', '.........'],
    'hand': ['..X......', '.X.X.....', '.X.XXX...', '.X.X.XXX.', 'XX.X.X.XX', 'X.......X', 'X.......X', '.X.....X.', '..XXXXX..'],
    'snow': ['....X....', '.X.XXX.X.', '..X.X.X..', '.X..X..X.', 'XXXXXXXXX', '.X..X..X.', '..X.X.X..', '.X.XXX.X.', '....X....'],
    'arrow': ['.........', '.....X...', '.....XX..', 'XXXXXXXX.', 'XXXXXXXXX', 'XXXXXXXX.', '.....XX..', '.....X...', '.........'],
    'star': ['....X....', '....X....', '...XXX...', 'XXXXXXXXX', '.XXXXXXX.', '..XXXXX..', '.XXX.XXX.', '.XX...XX.', 'X.......X'],
    'cup': ['.........', 'XXXXXXX..', 'X.....XXX', 'X.....X.X', 'X.....XXX', '.X...X...', '..XXX....', '.XXXXX...', '.........'],
    'obelisk': ['....X....', '...XXX...', '...X.X...', '...XrX...', '...X.X...', '...XrX...', '..X...X..', '.XXXXXXX.', 'XXXXXXXXX'],
    'cog': ['...X.X...', '.XXXXXXX.', '.X.....X.', 'XX.XXX.XX', '.X.X.X.X.', 'XX.XXX.XX', '.X.....X.', '.XXXXXXX.', '...X.X...'],
    'help': ['..XXXXX..', '.X.....X.', '.....XX..', '....X....', '....X....', '.........', '....X....', '.........', '.........'],
    'book': ['.XXX.XXX.', 'X...X...X', 'X.X.X.X.X', 'X...X...X', 'X.X.X.X.X', 'X...X...X', 'XXXXXXXXX', '....X....', '.........'],
    'map': ['XX....XX.', 'X.XXXX.X.', 'X.X..X.X.', 'X.X.XX.X.', 'X.XX...X.', 'X.X....X.', 'X.XXXXXX.', 'XX....XX.', '.........'],
    'chat': ['.XXXXXXX.', 'XXXXXXXXX', 'XX.X.X.XX', 'XXXXXXXXX', '.XXXXXXX.', '..XX.....', '..X......', '.........', '.........'],
    'globe': ['..XXXXX..', '.X..X..X.', 'X..X.X..X', 'XXXXXXXXX', 'X..X.X..X', 'XXXXXXXXX', 'X..X.X..X', '.X..X..X.', '..XXXXX..'],
    'head': ['..XXXXX..', '..X...X..', '..X.X.X..', '..X...X..', '..XXXXX..', '...X.X...', '.XXXXXXX.', 'X.......X', 'XXXXXXXXX'],
    'shield': ['XXXXXXXXX', 'X.......X', 'X..XXX..X', 'X..X.X..X', 'X..XXX..X', '.X.....X.', '..X...X..', '...X.X...', '....X....'],
    'lock': ['...XXX...', '..X...X..', '..X...X..', '.XXXXXXX.', '.X.....X.', '.X..X..X.', '.X..X..X.', '.XXXXXXX.', '.........'],
    'tick': ['........X', '.......X.', '......X..', 'X....X...', '.X..X....', '..XX.....', '.........', '.........', '.........'],
}


def glyph(name, ink=INK2):
    rows = GLYPHS[name]
    p = Pix(len(rows[0]), len(rows))
    key = {'X': ink, 'r': INK_RED, 'g': INK_GREEN, 'b': INK_BLUE, 'o': PAPER[1]}
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in key:
                p.px(x, y, key[ch])
    return p


# ---- brass on the book: buttons and the close stud ------------------------------------------

def plate(w, h, kind='plain', hover=False):
    """The pack's button plate (pack: tools/menus/art/ui.py plate), so a button in the book is the
    same object as the buttons of the title and pause screen."""
    R = [K[0], K[0], K[1], K[2], K[3], K[4]] if hover else K
    p = Pix(w, h)
    p.rect(1, 0, w - 1, h, DARK)
    p.rect(0, 1, w, h - 1, DARK)
    m = p.rmask(1, 1, w - 1, h - 1)
    xx, yy = p.grid()
    p.ramp(m, [R[1], R[2], R[2], R[3]], (yy - 1) / float(h - 2), soft=0.25)
    p.hline(1, w - 1, 1, R[0])
    p.vline(1, 1, h - 2, R[1])
    p.hline(1, w - 1, h - 2, R[4])
    p.vline(w - 2, 2, h - 1, R[3])
    f = 2
    I = RED if kind == 'main' else NIGHT
    if hover:
        I = [tuple(min(255, int(v * 1.22 + 8)) for v in c[:3]) + (255,) for c in I]
    p.rect(f, f, w - f, h - f, R[5])
    inset = p.rmask(f + 1, f + 1, w - f - 1, h - f - 1)
    p.ramp(inset, [I[1], I[2], I[3]], (yy - f) / float(h - 2 * f), soft=0.3)
    p.hline(f + 1, w - f - 1, f + 1, I[3])
    p.hline(f + 1, w - f - 1, h - f - 2, I[0])
    return p


def stud_close(hover=False):
    """The cover's close stud: a round brass boss with a cross, 13 by 13."""
    p = Pix(13, 13)
    p.disc(6, 6, 6.2, DARK)
    p.disc(6, 6, 5.2, K[3] if not hover else K[2])
    p.disc(5.5, 5.5, 4.0, K[2] if not hover else K[1])
    p.px(4, 3, K[0])
    p.px(3, 4, K[0])
    for i in range(5):
        c = RED[3] if not hover else RED[1]
        p.px(4 + i, 4 + i, c)
        p.px(8 - i, 4 + i, c)
        p.px(4 + i, 5 + i, K[4])
        p.px(8 - i, 5 + i, K[4])
    return p


def nameplate(w, h=13):
    """A brass label riveted to the top of the cover, nine-slice (border 4); dark ink is engraved into it."""
    p = Pix(w, h)
    p.rect(1, 0, w - 1, h, DARK)
    p.rect(0, 1, w, h - 1, DARK)
    xx, yy = p.grid()
    m = p.rmask(1, 1, w - 1, h - 1)
    p.ramp(m, [K[0], K[1], K[2], K[3]], (yy - 1) / float(h - 2) * 0.9 + 0.05, soft=0.3)
    p.hline(1, w - 1, h - 2, K[4])
    p.vline(w - 2, 1, h - 1, K[3])
    for rx in (2, w - 4):
        p.px(rx, h // 2 - 1, K[4])
        p.px(rx + 1, h // 2, K[5])
        p.px(rx, h // 2, K[3])
    return p


def frost(w):
    """A rim of frost and three short icicles that hang from a brass edge, w wide."""
    p = Pix(w, 5)
    rng = np.random.default_rng(w)
    for x in range(w):
        p.px(x, 0, ICE[1] if rng.uniform() < 0.7 else ICE[2])
    for x in range(2, w - 2, 7):
        ln = 2 + (x * 7) % 3
        for y in range(1, ln + 1):
            p.px(x, y, ICE[2] if y < ln else ICE[3])
    return p
