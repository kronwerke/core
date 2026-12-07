"""The crown of the season's logo, drawn again by hand for every place the menus show it.

The logo's crown (tools/logo cuts it out of the logo; Core carries it as the server icon,
textures/gui/brand/server_icon.png): an ice crown seen a little from the left, three points of
which the middle one is the tallest and the outer ones lean outwards, the right one standing
higher than the left; round valleys between them; a blue rhombus under the middle point with a
white spark in it and the edges of two more at the sides; a pale band at its foot. It is ice and
nothing else: its gold is the KRON of the lettering it stands on. So the crown of the name plate
is ice standing on gold, and where a crown is a mark in ink or wax it is the same outline in
that material.

Shrinking the logo does not make these: at 9 to 17 pixels a reduced copy turns into a blot.
Every crown here is a grid of pixels set by hand, one character a pixel:

    o   the dark edge the logo has round its crown (the server icon's dark halo)
    W   ice in the light          I   ice          M   ice in shade        S   the band's shade
    n   the gem's dark edge       B   the gem      C   the gem's light     *   its spark
    X   ink or wax                .   nothing
"""
import numpy as np

from kit import Pix, hexc, mix
from pal import PAPER, INK2, INK_BLUE, RED, WASH_BLUE

# the logo's own colours, read off its crown (tools/logo/out/crown.png)
LOGO = {
    'o': hexc('#101530'), 'W': hexc('#f4fafd'), 'I': hexc('#bfe5f2'), 'M': hexc('#8dcde2'), 'S': hexc('#6fb0c4'),
    'n': hexc('#1a2a9e'), 'B': hexc('#2462d0'), 'C': hexc('#5ee4f2'), '*': hexc('#ffffff'),
}

# 17 by 13: the crown before KRONWERKE on the cabinet's brass name plate (direction A)
PLATE = [
    '.......o.........',
    '......oWo......o.',
    '.o....oWo.....oWo',
    'oWo...oWIo...oWIo',
    'oWo..oWWIo...oWIo',
    'oWIo.oWWIo..oWIMo',
    '.oWIoWWnIIooWIMo.',
    '.oWIoWnCnIooWIMo.',
    '.oBIWnC*BnWIIICo.',
    '.onIInBBBnIWIIno.',
    '.oWWWWnBnWWWWWWo.',
    '..oMSMMnMMSMMSo..',
    '...ooooooooooo...',
]

# 15 by 11: the crown on the tower of the empty journal's title vignette, drawn in ink with a wash
EMBLEM = [
    '......o........',
    '.....oWo.....o.',
    '.o...oWo....oWo',
    'oWo.oWWIo..oWIo',
    'oWo.oWWIo.oWIMo',
    'oWIoWWnIIooWIo.',
    '.oWIWC*nIWWIMo.',
    '.oBIInBnIIWICo.',
    '.oWWWWnWWWWWWo.',
    '..oMMMMMMMMMo..',
    '...ooooooooo...',
]

# 9 by 9: the outline alone, for ink (the chapter tab of the ranking) and for the wax of the seal;
# the gem is left open, so the ground shows through it as the spark does in the logo
MARK = [
    '....X....',
    '....X...X',
    'X..XXX..X',
    'X..XXX.XX',
    'XX.XXX.XX',
    '.XXX.XXX.',
    '.XX...XX.',
    '.XXX.XXX.',
    '..XXXXX..',
]


def grid(rows, colours):
    p = Pix(len(rows[0]), len(rows))
    for y, row in enumerate(rows):
        assert len(row) == p.w, row
        for x, ch in enumerate(row):
            if ch in colours:
                p.px(x, y, colours[ch])
    return p


def mask(rows):
    return np.array([[ch == 'X' for ch in row] for row in rows])


def ice():
    """The crown of the name plate, in the logo's colours."""
    return grid(PLATE, LOGO)


def ink(colour):
    """The crown as a mark in one ink, 9 by 9 like the book's other signs."""
    return grid(MARK, {'X': colour})


def emblem():
    """The crown of the title vignette: ink lines, the ice a pale blue wash over the paper, the gem in blue ink."""
    return grid(EMBLEM, {'o': INK2, 'W': PAPER[0], 'I': WASH_BLUE[0], 'M': WASH_BLUE[1], 'S': WASH_BLUE[1],
                         'n': INK_BLUE, 'B': WASH_BLUE[2], 'C': WASH_BLUE[0], '*': PAPER[0]})


def seal(n=19):
    """A red wax seal pressed onto the page: a rim, the field the stamp sank into, and the crown standing up in it
    (the stamp is cut into the metal, so its crown comes out raised), lit from the top left."""
    p = Pix(n, n)
    c = n // 2
    xx, yy = p.grid()
    d = np.hypot(xx - c, yy - c)
    ang = np.arctan2(yy - c, xx - c)
    blob = d <= (n / 2 - 1.3) + 0.9 * np.sin(ang * 5 + 0.7)
    p.mask(blob, RED[1])
    p.mask(blob & ~np.roll(blob, 1, axis=0), RED[0])
    p.mask(blob & ~np.roll(blob, 1, axis=1), RED[0])
    p.mask(blob & ~np.roll(blob, -1, axis=0), RED[3])
    p.mask(blob & ~np.roll(blob, -1, axis=1), RED[3])
    field = blob & (d <= n / 3.0)
    p.mask(field, RED[2])
    # the field's wall: in shadow along its upper left, catching the light along its lower right
    p.mask(field & ~(np.roll(field, 1, 0) & np.roll(field, 1, 1)), RED[3])
    p.mask(field & ~(np.roll(field, -1, 0) & np.roll(field, -1, 1)), RED[1])
    m = np.zeros((n, n), bool)
    k = mask(MARK)
    m[c - 4:c - 4 + k.shape[0], c - 4:c - 4 + k.shape[1]] = k
    p.mask(m, RED[0])
    p.mask(m & (~np.roll(m, 1, axis=0) | ~np.roll(m, 1, axis=1)), hexc('#e27078'))
    p.mask(~m & (np.roll(m, 1, axis=0) | np.roll(m, 1, axis=1)) & field, RED[3])
    # a glint on the wax
    p.px(c - 4, 2, hexc('#f0c8c8'))
    return p
