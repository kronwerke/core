#!/usr/bin/env python3
"""The pixel art of the HUD. Every sprite below is a map of characters, one character per
pixel, and a palette; the picture is exactly what the maps say, nothing is computed here.

    goalbar.png        the goal's boss bar: a gold crown with points of ice on a forged bar,
                       wings of ice at its ends, crystals on top, icicles below
    goalbar_fill.png   what fills the bar's two windows: one row per stage, one for a goal
                       that waits for its event, and the empty bar
    world_*.png        the small worlds of the tab list
    tavuru*.png, elchi*.png   the partner's lettering and the studio's logo (only with their
                       source files, see below)

    hud.py                           writes the textures
    hud.py sheet.png                 also writes a picture to look at them
    hud.py sheet.png TAVURU ELCHI    also rebuilds the two logos from their source pictures

The bar is drawn at half the size of the interface: one of its pixels is half an interface
pixel (client/GoalBar), so it has the detail of a large picture and the size of a boss bar.

Same input, same files.
"""
import json
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
GUI = os.path.join(HERE, "..", "..", "src", "main", "resources", "assets", "kronwerke", "textures", "gui")


def rgb(h):
    h = h.lstrip('#')
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


# One palette for the whole bar. It is dark on purpose: forged iron close to black, and two
# things that shine on it, the ice and the gold.
PAL = {
    '0': '#05060f',                                                                    # the outline
    '1': '#0d1024', '2': '#171c3a', '3': '#232b54', '4': '#344074', '5': '#4d5c9c', '6': '#8ea2e0',   # iron, dark to light
    'a': '#ffffff', 'b': '#c9f4ff', 'c': '#7fe0ff', 'd': '#2fb4f0', 'e': '#1a6fc4', 'f': '#123c86', 'g': '#0c2358',   # ice, light to deep
    'p': '#fff2b0', 'q': '#f5cb52', 'r': '#d2942a', 's': '#8e5a16', 't': '#4f300c',   # gold
}
PAL = {k: rgb(v) for k, v in PAL.items()}


class Art:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.px = np.zeros((h, w, 4), np.uint8)

    def put(self, rows, x, y, pal=PAL, flip=False):
        """Sets a map's pixels; '.' leaves what is there. flip mirrors it left to right."""
        for j, row in enumerate(rows):
            for i, ch in enumerate(row[::-1] if flip else row):
                if ch != '.' and 0 <= x + i < self.w and 0 <= y + j < self.h:
                    self.px[y + j, x + i] = (*pal[ch], 255)

    def clear(self, x0, y0, x1, y1):
        self.px[y0:y1, x0:x1] = 0

    def image(self, scale=1):
        im = Image.fromarray(self.px, 'RGBA')
        return im.resize((self.w * scale, self.h * scale), Image.NEAREST) if scale != 1 else im


# ---------------------------------------------------------------------------------------------
# The left wing: a forged bone and blades of ice hanging from it, deep blue at the root and
# white at the tip. 44 by 52; the right wing is its mirror image.
#
# The crown: five points of ice in front of a dark wheel, a gold band with three stones,
# an iron plate below and a stone hanging from it. 56 by 58, lit from the left.
#
# The left half of the bar between wing and crown: forged iron with a window, gold clamps at
# both ends, crystals on top that rise towards the crown, icicles below. 82 by 58; the right
# half is its mirror image.
WING = [
    "..00555555500000000.........................",
    ".05544444465555555500000....................",
    ".0443333333444444465555500..................",
    ".011111111333333333444445500................",
    "..0000000011111333333333445500..............",
    "....0ffg0f0000011111333333645500............",
    "...0fffg0eefg0f0000011133333445500..........",
    "...0effg0eeff0gg0fff000113333344550.........",
    "...0eefg0ecff0gg0ffggg00011333334450........",
    "..0eeeff0dce0fgg0eeggg0g0001333333650.......",
    "..0eeeff0dce0ggg0eeff0ggg0001133333450......",
    "..0eecff0cc0fgg0eecff0gg0fff00113333450.....",
    ".0ddccf00ad0egg0ddcf0fgg0fffgg0013333450....",
    ".0ddcee00a0efff0dcee0ggg0efggg0g013333450...",
    ".0dccee000eefff0dce0fggg0eeff0fgg013333450..",
    ".0dcee00eeefff00cce0fgg0eeeff0ggg0013333450.",
    ".0dce0.0eeccff00ad0eggg0decf0fgg0ff013333650",
    ".0aad0.0eecfff00a0eefff0dcce0fgg0fff01333345",
    ".0ad0.0ddecff0..0eeefff0dcee0ggg0efgg0133334",
    "0ca0..0ddccff0.0eeeffff0dce0fggg0eeff0013333",
    "0aa0..0ddcee0..0eeefff00aa0ffgg0eeeff0f01333",
    "0a0..0ddccee0..0eecfff00ad0eeff0decf0ffg0133",
    ".0...0ddcee0..0eeecff0.0a0eefff0dcce0ffgg013",
    ".....0ddcee0..0eeccff0..0eeefff0dcee0fggg001",
    ".....0dcce0...0ddcfff0..0eeefff0dce0ffggg0.0",
    ".....0ccee0..0dddcee0..0eeeefff0aa0fffggg0..",
    ".....0cad0...0ddccee0..0eeecff00ad0eefggg0..",
    "....0cadd0...0ddceee0..0eeccff00a00eeefff0..",
    "....0cad0....0ddcee0...0eecfff0.0.0eeeff0...",
    "....0aa0....0ddccee0...0ddcef0....0eefff0...",
    "....0ad0....0ddcee0...0dddcee0....0eefff0...",
    "....0a0.....0ddcee0...0ddceee0...0eeccff0...",
    "...0aa0.....0ccce0....0ddcee0....0eeccff0...",
    "...0a0......0cadd0....0ddcee0....0ddcff0....",
    "....0.......0cad0.....0dccee0....0ddcee0....",
    "...........0caad0....0ddcee0.....0ddcee0....",
    "...........0cad0.....0ddcee0.....0ddcee0....",
    "...........0ca0......0ccce0......0dcce0.....",
    "...........0aa0......0caad0......0dcce0.....",
    "...........0a0.......0cad0.......0dcee0.....",
    "...........0a0.......0cad0.......0cce0......",
    "..........0a0........0aa0........0cad0......",
    "..........0a0........0ad0........0cad0......",
    "...........0.........0ad0........0aa0.......",
    "....................0ba0.........0aa0.......",
    "....................0aa0.........0ad0.......",
    "....................0a0..........0a0........",
    "....................0a0..........0a0........",
    ".....................0...........0a0........",
    "..................................0.........",
    "............................................",
    "............................................",
]

CROWN = [
    "..........................0a20..........................",
    "..........................0ac0..........................",
    "...0...........000.......0aac20.......000...........0...",
    "..0a0.........03330......0aac20......02220.........0c0..",
    "..0ac0........033330....00aacc00....022220........0ac0..",
    "..0ac0.........03330.0004aaacc44000.02220.........0ac0..",
    "..0aac0........0333304444aaacc44444022220........0acc0..",
    "..0aac0........0333444433aaaddd3344442220........0acc0..",
    "...0acc0.......0a4444333aaaaddd33334444c0.......0aac0...",
    "...0add0......0aac433332bbbbddd2233334ac0.......0aad0...",
    "...0bbdd0.....0aac332222bbbbdddd222233acc0.....0bbdd0...",
    "...0bbdd3000.04aac32222bbbbbdddd222223acc40.0002bbdd0...",
    "...0bbddd33304aaacc2222bbbbbdddd22222aacc440222bbbdd0...",
    "...0bbbdd33344aaadd2222bbbbbeeeee2222aaddd44222bbddd0...",
    "...0bbbddd3344bbbddd222bbbbbeeeee222bbbddd4422bbbddd0...",
    "...0bbbeee344bbbbddd22bbbbbbeeeee222bbbddd3442bbbeee0...",
    "...0bbbbeee44bbbbddd22bbbbbbeeeeee22bbbdddd44bbbeeee0...",
    "...0bbbbeee43bbbbeeee2cccccceeeeee2bbbbeeee34bbbeeee0...",
    "....0ccceeefbbbbbeeefccccccceeeeee2bbbbeeee3cccceee0....",
    "....0ccceeefccccceeefccccccceeeeeeefccceeeeefccceee0....",
    "....0cccceefccccceeefccccccceeeeeeefccceeeeefcceeee0....",
    "...0pppppppppppppppppppppppppppppppppppppppppppppppp0...",
    "...0qqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqq0...",
    "...0qqqqqqqqqqqqqqqqqqqqqqqttqqqqqqqqqqqqqqqqqrrrrrr0...",
    "...0qqqqrrrrrrrrrrrrrrrrrrtbctrrrrrrrrrrrrrrrrssssss0...",
    "...0sssssssssttsssssssssstbbcctssssssssssttsssssssss0...",
    "...0qqqqrrrrtbctrrrrrrrrtbbaccctrrrrrrrrtbctrrssssss0...",
    "...0qqqqrrrtbacctrrrrrrtbbbbcccctrrrrrrtbacctrssssss0...",
    "....0qqqprtbbbccctrrrptbbbbbccccctrprrtbbbccctsspss0....",
    "....0qqqsrrtddeeetrrrsrtddddeeeeetrsrrrtddeeetsssss0....",
    "....0qqqrrrrtdeetrrrrrrrtdddeeeetrrrrrrrtdeetrsssss0....",
    "....0tttttttttetttttttttttddeeetttttttttttetttttttt0....",
    "....0ssssssssstssssssssssstdeetssssssssssstssssssss0....",
    "....0sssssssssssssssssssssstetsssssssssssssssssssss0....",
    "....0tttttttttttttttttttttttttttttttttttttttttttttt0....",
    ".....0022221111111111111111111111111111111112222200.....",
    "......02200044444444444444444444444444444440000220......",
    ".......00...0422222222222222222222222222240....00.......",
    ".............04222222222222222222222222240..............",
    "..............0422222222222gg222222222240...............",
    "...............04222222222gbcg22222222420...............",
    "...............02422222222gbccg2222224220...............",
    "...............0224222222gbbccg2222242220...............",
    "..............0222242222gbbbcccg2224022220..............",
    "..............0222003333gbbaccccg330.02220..............",
    "...............000..000gbbabccccg00...000...............",
    "......................0gbbbbcccccg0.....................",
    ".....................0gbbbbbcccccg0.....................",
    "......................0gddddeeeeeg0.....................",
    "......................0gddddeeeeg0......................",
    ".......................0gdddeeeeg0......................",
    ".......................0gdddeeeg0.......................",
    "........................0gddeeeg0.......................",
    "........................0gddeeg0........................",
    ".........................0gdeeg0........................",
    "..........................0geg0.........................",
    "..........................0geg0.........................",
    "...........................0g0..........................",
]

HALF = [
    "..................................................................................",
    "..................................................................................",
    "..................................................................................",
    "..................................................................................",
    "..................................................................................",
    "..................................................................................",
    "..................................................................................",
    "..................................................................................",
    "..................................................................................",
    ".....................................................................0............",
    "....................................................................0c0...........",
    "....................................................................0c0...........",
    "...........0...................................................0...0acc0..........",
    "..........0c0........................0........................0c0..0add0...0......",
    "..........0c0.......................0c0.......................0c0..0bdd0..0c0.....",
    ".......0.0acc0.....................0ac0...................0..0acc00bbddd00ac0.....",
    "......0c00bdd0.0.................0.0add0.0...............0c0.0bdd00bbeee00add0....",
    ".....0acc0bee00c0...............0c00bdd00c0.............0acc00bee00bbeee00bdd0....",
    ".....0bdfcceefad00.............0ad0bbee0ad00...........00bdd0cceefccceeefbbee0....",
    "....eccefcceefbeece...........ecbefcceefbeece.........eccceefcceefccceeefcceeee...",
    "0000000000000000000000000000000000000000000000000000000000000000000000000000000000",
    "qpp5555555555555555555555555555555555555555555555555555555555555555555555555555ppq",
    "qpq4444446444444444444644444444444464444444444446444444444444644444444444464444qpq",
    "qqq3333333333333333333333333333333333333333333333333333333333333333333333333333qqq",
    "rqq0000000000000000000000000000000000000000000000000000000000000000000000000000qqr",
    "rqr............................................................................rqr",
    "rrr............................................................................rrr",
    "rrr............................................................................rrr",
    "rrr............................................................................rrr",
    "srr............................................................................rrs",
    "srs0000000000000000000000000000000000000000000000000000000000000000000000000000srs",
    "sss3333333333333333333333333333333333333333333333333333333333333333333333333333sss",
    "sss2222221222222222222122222222222212222222222221222222222222122222222222212222sss",
    "tst1111111111111111111111111111111111111111111111111111111111111111111111111111tst",
    "0000000000000000000000000000000000000000000000000000000000000000000000000000000000",
    "..0e00ef0e00ef0e00e0eef00e00e00ef0e00ef00e00ef0e0eef00e00ef00e00ef00e00ef00e0.....",
    "..0d00ef0a00ef0d00d0eef00d00a00ef0d00ef00d00ef0a0eef00d00ef00d00ef00d00ef00d0.....",
    "..0a00de00.0de0c00a0def00d0.0.0de0a00ef00c00de000def00d00de00a00ef00d00de00c0.....",
    "...0.0ce0..0de0a0.00dde00c0...0de00.0de00a00ce0.0def00c00de0.0.0de00c00de00a0.....",
    ".....0c0...0de00...0dde00a0...0ce0..0de0.0.0c0..0dde00a00ce0...0de00a00ce0.0......",
    ".....0a0...0ce0.....0de0.0....0c0...0ce0...0a0...0de0.0.0c0....0de0.0.0c0.........",
    "......0....0c0......0de0......0a0...0c0.....0....0de0...0a0....0ce0...0a0.........",
    "...........0a0......0ce0.......0....0c0..........0de0...0a0....0c0.....0..........",
    "...........0a0......0c0.............0a0..........0ce0....0.....0c0................",
    "............0.......0c0.............0a0..........0c0...........0a0................",
    "....................0a0..............0...........0c0...........0a0................",
    "....................0a0..........................0c0............0.................",
    ".....................0...........................0a0..............................",
    ".................................................0a0..............................",
    "..................................................0...............................",
    "..................................................................................",
    "..................................................................................",
    "..................................................................................",
    "..................................................................................",
    "..................................................................................",
    "..................................................................................",
    "..................................................................................",
    "..................................................................................",
]

# what the game needs to know to draw the bar; client/GoalBar.java carries the same numbers
BAR_W, BAR_H = 300, 58
CY = 27                           # the row in the middle of the bar's window
WIN_Y0, WIN_Y1 = CY - 2, CY + 3
SEG = [(47, 123), (177, 253)]     # the two windows, left and right of the crown


def goalbar():
    art = Art(BAR_W, BAR_H)
    art.put(HALF, 44, 0)
    art.put(HALF, 174, 0, flip=True)
    art.put(WING, 0, CY - 26)
    art.put(WING, BAR_W - 44, CY - 26, flip=True)
    art.put(CROWN, 122, 0)
    for a, b in SEG:
        art.clear(a, WIN_Y0, b, WIN_Y1)
    return art


def write(art, *path):
    p = os.path.join(GUI, *path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    art.image().save(p, optimize=True)


# The five stages as the website and the menus colour them (light, body, shade, deep), then a
# goal that waits for its event.
FILLS = [
    ('#eef4e2', '#a8b596', '#7b886c', '#55604a'),
    ('#fff3b8', '#f0c04e', '#c98a26', '#8a5a1c'),
    ('#e2f1ff', '#8bb6dc', '#5a86b6', '#3a5f8c'),
    ('#f1e6ff', '#bb98f4', '#8763cf', '#5b3f9a'),
    ('#ffd0d6', '#f06579', '#bb3d56', '#84283f'),
    ('#f6dcff', '#c77dff', '#8c4dd0', '#5c2e96'),
]
# the grain of the filling, eight pixels that repeat: L light, M body, D shade
GRAIN = ["LLLLLLLL",
         "MMLMMMMM",
         "MMMMMDMM",
         "DMMMMMMD",
         "DDDDDDDD"]
EMPTY = ('#0a0c1c', '#11152c', '#05060f')


def fills():
    w = (SEG[0][1] - SEG[0][0]) + (SEG[1][1] - SEG[1][0])
    h = len(GRAIN)
    art = Art(w, h * (len(FILLS) + 1))
    for i, (light, body, shade, deep) in enumerate(FILLS):
        pal = {'L': rgb(light), 'M': rgb(body), 'D': rgb(shade)}
        for y, row in enumerate(GRAIN):
            for x in range(w):
                art.px[i * h + y, x] = (*pal[row[x % len(row)]], 255)
        art.px[i * h + h - 1, :] = (*rgb(deep), 255)
    y = len(FILLS) * h
    art.px[y:y + h, :] = (*rgb(EMPTY[0]), 255)
    art.px[y, :] = (*rgb(EMPTY[2]), 255)
    for x in range(0, w, 4):
        art.px[y + 2 + (x // 4) % 2, x] = (*rgb(EMPTY[1]), 255)
    return art


# The worlds of the tab list, eight by eight like a player's head: a small planet each.
WORLDS = {
    'overworld': (
        ['..bbbb..', '.bwggbb.', 'bwgggbbB', 'bbggbbgB', 'bbbgbggB', 'bgbbbbBB', '.BgbbBB.', '..BBBB..'],
        {'b': '#3f7fe0', 'B': '#254a9e', 'g': '#62b84a', 'w': '#a9d4ff'}),
    'mining': (
        ['..ssss..', '.slscss.', 'slsssssS', 'sscssysS', 'sssssssS', 'sysscsSS', '.SssssS.', '..SSSS..'],
        {'s': '#8f8f9a', 'S': '#5a5a66', 'l': '#c3c3cf', 'c': '#4fe0d8', 'y': '#f2c94c'}),
    'nether': (
        ['..nnnn..', '.nlnonn.', 'nlnoyonN', 'nnonnnnN', 'noynnonN', 'noonnoNN', '.NnonNN.', '..NNNN..'],
        {'n': '#8a2f2f', 'N': '#521b22', 'l': '#b85244', 'o': '#ff8a2a', 'y': '#ffd24a'}),
    'end': (
        ['..eeee..', '.eleeee.', 'eleepeeE', 'eeepvpeE', 'eeeepeeE', 'epeeeeEE', '.EeepEE.', '..EEEE..'],
        {'e': '#e3e0a4', 'E': '#a39f68', 'l': '#f8f6d2', 'p': '#2a1140', 'v': '#b65cf0'}),
    'aether': (
        ['..aaaa..', '.aaccaa.', 'aaccccyA', 'aaCCCCaA', 'aaaaaaaA', 'ayacccAA', '.AacCAA.', '..AAAA..'],
        {'a': '#8fd3ff', 'A': '#5596d2', 'c': '#ffffff', 'C': '#d3e8f6', 'y': '#ffe27a'}),
    'other': (
        ['..pppp..', '.plllpp.', 'pldddlpP', 'pldpdlpP', 'plddplpP', 'ppllllPP', '.PpppPP.', '..PPPP..'],
        {'p': '#7b3fe4', 'P': '#3d1d86', 'l': '#c9a4ff', 'd': '#1b0f3a'}),
}


def worlds():
    out = {}
    for name, (rows, pal) in WORLDS.items():
        art = Art(8, 8)
        art.put(rows, 0, 0, {k: rgb(v) for k, v in pal.items()})
        out[name] = art
    return out


def smooth(im, name, h, white):
    """A logo that is drawn smaller than its file, with smoothing: one size of it."""
    w = round(im.width * h / im.height)
    a = np.array(im.resize((w, h), Image.LANCZOS))
    if white:
        a[..., :3] = 255          # white everywhere, so the smoothing has no dark rim to pull in
    else:
        # the colour of the nearest solid pixel under the clear ones, for the same reason
        solid = a[..., 3] > 0
        for _ in range(6):
            grow = np.zeros_like(solid)
            acc = np.zeros(a.shape[:2] + (3,), np.float64)
            cnt = np.zeros(a.shape[:2], np.float64)
            for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                sh = np.roll(solid, (dy, dx), (0, 1))
                acc += np.roll(a[..., :3], (dy, dx), (0, 1)) * sh[..., None]
                cnt += sh
            grow = ~solid & (cnt > 0)
            a[grow, :3] = (acc[grow] / cnt[grow][:, None]).astype(np.uint8)
            solid |= grow
    p = os.path.join(GUI, "brand", name)
    Image.fromarray(a, "RGBA").save(p, optimize=True)
    with open(p + ".mcmeta", "w") as f:
        json.dump({"texture": {"blur": True, "clamp": True}}, f, indent=2)
    print(name, w, h)


def logos(tavuru, elchi):
    for src, name, sizes, white in ((tavuru, "tavuru", (48, 24), True), (elchi, "elchi", (48, 24), False)):
        im = Image.open(src).convert("RGBA")
        im = im.crop(im.getchannel("A").point(lambda v: 255 if v > 8 else 0).getbbox())
        smooth(im, name + ".png", sizes[0], white)
        smooth(im, name + "_small.png", sizes[1], white)


def sheet(path, bar, fill, planets):
    """The bar as the game shows it, on a night sky, a day sky and a forest, four times its size."""
    k = 4
    w, h = BAR_W + 16, BAR_H + 12
    im = Image.new("RGBA", (w * k, h * 3 * k + 20 * k), (0, 0, 0, 255))
    fh = len(GRAIN)
    fim = fill.image()
    for n, (sky, stage, part) in enumerate((((16, 18, 40), 1, 0.62), ((126, 170, 236), 2, 0.35), ((70, 96, 62), 4, 0.9))):
        tile = Image.new("RGBA", (w, h), (*sky, 255))
        ox, oy = 8, 6
        done = int(fill.w * part)
        off = 0
        for a, b in SEG:
            seg = b - a
            tile.alpha_composite(fim.crop((off, len(FILLS) * fh, off + seg, len(FILLS) * fh + fh)), (ox + a, oy + WIN_Y0))
            got = max(0, min(seg, done - off))
            if got:
                tile.alpha_composite(fim.crop((off, stage * fh, off + got, stage * fh + fh)), (ox + a, oy + WIN_Y0))
            off += seg
        tile.alpha_composite(bar.image(), (ox, oy))
        im.alpha_composite(tile.resize((w * k, h * k), Image.NEAREST), (0, n * h * k))
    x = 8 * k
    for name, art in planets.items():
        im.alpha_composite(art.image(k * 2), (x, h * 3 * k + 2 * k))
        x += 8 * k * 2 + 4 * k
    im.convert("RGB").save(path)


if __name__ == "__main__":
    bar = goalbar()
    write(bar, "hud", "goalbar.png")
    fill = fills()
    write(fill, "hud", "goalbar_fill.png")
    planets = worlds()
    for name, art in planets.items():
        write(art, "sprites", "world_" + name + ".png")
    if len(sys.argv) > 3:
        logos(sys.argv[2], sys.argv[3])
    if len(sys.argv) > 1:
        sheet(sys.argv[1], bar, fill, planets)
