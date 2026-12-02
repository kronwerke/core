#!/usr/bin/env python3
"""The pixel art of the HUD, drawn by hand: every sprite below is a map of characters, one
character per pixel, and a palette. Nothing here is generated from shapes or noise.

    goalbar.png        the goal's boss bar: an ice crown on a steel bar with crystal ends, a shield for the per cent
    goalbar_fill.png   what fills the bar's two windows: one row per stage, one for a goal
                       that waits for its event, and the empty bar
    world_*.png        the small worlds of the tab list
    tavuru*.png        the partner's lettering (only with a source file, see below)

    hud.py                    writes the textures
    hud.py sheet.png          also writes a picture to look at them
    hud.py sheet.png LOGO     also rebuilds the partner's lettering from LOGO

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


# One palette for everything on the bar: night steel, ice, gold. Light to dark in each ramp.
PAL = {
    '0': '#0a0c1c',                                                    # the outline
    '1': '#171d3a', '2': '#262f58', '3': '#3b4a80', '4': '#5c70ad', '5': '#93a8dc',   # steel, dark to light
    'a': '#ffffff', 'b': '#dcf5ff', 'c': '#a5e2fb', 'd': '#62c0ef', 'e': '#3190da', 'f': '#1d59ad', 'g': '#132c6e',   # ice
    'p': '#fff3b8', 'q': '#f7d15c', 'r': '#dc9c2c', 's': '#a0661a', 't': '#633b12',   # gold
}
PAL = {k: rgb(v) for k, v in PAL.items()}
OUT = '0'

# for the half of a sprite that lies in the shade: every colour one step down its ramp
SHADE = dict(zip("abcdefpqrs12345", "bcdefgqrstt1234"))


class Sprite:
    """A grid of palette characters; '.' is empty."""

    def __init__(self, rows):
        w = max(len(r) for r in rows)
        self.g = [list(r.ljust(w, '.')) for r in rows]

    @property
    def w(self):
        return len(self.g[0])

    @property
    def h(self):
        return len(self.g)

    def mirror_x(self, shared=True):
        """The left half given: adds its mirror image on the right. shared: the last column is the middle one."""
        self.g = [r + (r[-2::-1] if shared else r[::-1]) for r in self.g]
        return self

    def mirror_y(self, shade=True):
        """The upper half given, the last row is the middle one: adds the lower half, one step darker."""
        low = [[SHADE.get(ch, ch) if shade else ch for ch in r] for r in self.g[-2::-1]]
        self.g = self.g + low
        return self

    def flip_x(self):
        s = Sprite(["."])
        s.g = [r[::-1] for r in self.g]
        return s

    def outline(self, ch=OUT):
        """A dark line around the sprite, one pixel, where it borders on nothing."""
        h, w = self.h, self.w
        g = [['.'] * (w + 2)] + [['.'] + r + ['.'] for r in self.g] + [['.'] * (w + 2)]
        out = [r[:] for r in g]
        for y in range(h + 2):
            for x in range(w + 2):
                if g[y][x] != '.':
                    continue
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    yy, xx = y + dy, x + dx
                    if 0 <= yy < h + 2 and 0 <= xx < w + 2 and g[yy][xx] not in '.':
                        out[y][x] = ch
                        break
        self.g = out
        return self


class Art:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.px = np.zeros((h, w, 4), np.uint8)

    def put(self, s, x, y, pal=PAL):
        for j, row in enumerate(s.g):
            for i, ch in enumerate(row):
                if ch == '.':
                    continue
                if 0 <= x + i < self.w and 0 <= y + j < self.h:
                    self.px[y + j, x + i] = (*pal[ch], 255)

    def row(self, x0, x1, y, ch):
        self.px[y, x0:x1] = (*PAL[ch], 255)

    def clear(self, x0, y0, x1, y1):
        self.px[y0:y1, x0:x1] = 0

    def image(self, scale=1):
        im = Image.fromarray(self.px, 'RGBA')
        return im.resize((self.w * scale, self.h * scale), Image.NEAREST) if scale != 1 else im


# ---------------------------------------------------------------------------------------------
# The crown of the logo: five points of ice, a band, three blue stones. Left half, the last
# column is the middle one. 45 by 26.
CROWN = [
    "......................a",
    ".....................ba",
    ".....................ba",
    "...a................bba",
    "...ab...............cba",
    "...abc..............cba",
    "....abc............bcba",
    "....abcd......a....bcba",
    "....abbd......a....bcba",
    ".....abcd....abc...bcba",
    ".....abcd....abd..bccba",
    ".....abbcd..abbcd.bccba",
    ".....abbcd..abccd.bccba",
    "......abbcd.abccd.bccba",
    "......abccdabbccdbcccba",
    "......abccdabcccdbcccbg",
    "......abccdbbcccdbcccgc",
    ".....aaaaaaaaaaaaaaagcb",
    "......bbbbbgbbbbbbbgdca",
    "......ccccgdgcccccgddcb",
    "......cccgdcegccccgeddc",
    "......cccgdeegccccgeedd",
    "......ccccgegccccccgeed",
    "......dddddgddddddddgfe",
    "......eeeeeeeeeeeeeeegf",
    ".....fffffffffffffffffg",
]

# An end piece, the left one: a gold spear point on the bar's middle line, a gold collar where
# the bar begins, and ice crystals fanning out behind it. Upper half, the last row is the
# middle line. 34 by 41.
END = [
    "...................a..............",
    "............a......ba.............",
    "...........aba.....bad............",
    "............c.......bad...........",
    "..cba...............bbad..........",
    "....dcba.............bbad.........",
    "......edcbba.........bbadd........",
    "........edccbbbaa.....bbadd.......",
    ".........eddcccbbbbaa.cbbadd......",
    "...a.......eddccccbbbbacbbadd.....",
    "..aba........eddcccbbbacbbadde....",
    "...c...........eddccbbbabbadde....",
    ".................edccbbabbaddepppq",
    "..................eddccbabaddepqrs",
    ".........bba........edccbbaddepqrs",
    "...........cbbbaa.....edccbbdepqrs",
    "..............dccccbbba.edccdepqrs",
    "...................eedddccdccepqrs",
    "..............................pqrs",
    ".........qqqqqqqqqqqqqqqqqqqqqpqrs",
    ".ppppppppppppppppppppppppppppppqrs",
]

# A ridge of ice on the bar that rises towards the crown. The left one; 22 by 8.
RIDGE = [
    "..................a...",
    "..................ba..",
    ".............a....bad.",
    "........a....ba..bbad.",
    "........ba...bad.cbadd",
    "....a...bad.bbad.cbadd",
    ".a..ba.bbad.cbaddcbade",
    "bbabbadcbaddcbadecbdde",
]

# The shield under the crown that carries the goal's per cent: steel in a gold rim, a stone
# at its point. Left half, 35 by 15.
SHIELD = [
    "qqqqqqqqqqqqqqqqqq",
    "r11111111111111111",
    "r11111111111111111",
    "r11111111111111111",
    "r11111111111111111",
    "r11111111111111111",
    "r11111111111111111",
    "r11111111111111111",
    "r11111111111111111",
    ".rr111111111111111",
    "..rrr111111111111b",
    "....rrrrr1111111dc",
    "........rrrrrr1edc",
    ".............rrrfe",
    ".................f",
]

# Snow lying on the bar, three sizes.
SNOW = {
    'small': ["..aaa..",
              ".aaaab.",
              "aaabbbc"],
    'mid': ["....aaa.....",
            "..aaaaaa.aa.",
            ".aaaaabaaaab",
            "aabaabbbabbc"],
    'large': [".......aaa........",
              ".....aaaaaa..aa...",
              "..aaaaaaaabaaaaa..",
              ".aaabaaaabbaaabab.",
              "aabbbaabbbbabbbbbc"],
}

# Icicles hanging from the bar.
ICE = {
    'one': ["b", "c", "d"],
    'two': ["bc", "c.", "d.", "e."],
    'three': ["bcb", "bc.", "cd.", "c..", "d..", "d..", "e.."],
    'five': ["bcbcb", "bc.c.", "cd.d.", "c..e.", "d....", "d....", "e....", "e....", "f...."],
    'four': ["cb.b", "c..c", "d..c", "d..d", "e...", "e..."],
}

# what the game needs to know to draw the bar; client/GoalBar.java carries the same numbers
BAR_W, BAR_H = 272, 46
CX = BAR_W // 2
TRACK_Y = 18                 # the bar's top outline; it is 11 rows: outline, 2 steel, 5 window, 2 steel, outline
WIN_Y0, WIN_Y1 = TRACK_Y + 3, TRACK_Y + 8
SEG = [(36, 116), (156, 236)]    # the two windows, left and right of the crown

# a gold clamp where a half of the bar ends at the crown, as tall as the bar
CLAMP = ["000",
         "ppq",
         "pqr",
         "qqr",
         "qrr",
         "qrs",
         "qrs",
         "rrs",
         "rss",
         "sst",
         "000"]


def goalbar():
    art = Art(BAR_W, BAR_H)
    mid = TRACK_Y + 5

    # the bar: two halves between the end pieces and the crown
    for x0, x1 in ((34, 120), (152, 238)):
        for dy, ch in enumerate("053.....210"):
            if ch != '.':
                art.row(x0, x1, TRACK_Y + dy, ch)
    for a, b in SEG:
        art.clear(a, WIN_Y0, b, WIN_Y1)
        for y in range(WIN_Y0, WIN_Y1):
            art.px[y, a - 1] = (*PAL['0'], 255)
            art.px[y, b] = (*PAL['0'], 255)
        # where the bar's plates meet: a seam every twenty pixels
        for x in range(a + 19, b - 4, 20):
            for dy, ch in ((1, '3'), (2, '1'), (8, '0'), (9, '0')):
                art.px[TRACK_Y + dy, x] = (*PAL[ch], 255)
            art.px[TRACK_Y + 1, x + 1] = (*PAL['a'], 255)
    clamp = Sprite(CLAMP)
    art.put(clamp, 117, TRACK_Y)
    art.put(clamp.flip_x(), BAR_W - 117 - 3, TRACK_Y)

    # the end pieces
    end = Sprite(END).mirror_y().outline()
    art.put(end, 0, mid - 21)
    art.put(end.flip_x(), BAR_W - end.w, mid - 21)

    # winter on the bar: snow on top, icicles below, the same on both halves
    snow = {k: Sprite(v).outline() for k, v in SNOW.items()}
    ice = {k: Sprite(v).outline() for k, v in ICE.items()}
    top = TRACK_Y + 1
    for name, x in (('mid', 38), ('small', 57), ('large', 70)):
        s = snow[name]
        art.put(s, x, top - s.h + 1)
        art.put(s.flip_x(), BAR_W - x - s.w, top - s.h + 1)
    ridge = Sprite(RIDGE).outline()
    art.put(ridge, 94, top - ridge.h + 2)
    art.put(ridge.flip_x(), BAR_W - 94 - ridge.w, top - ridge.h + 2)
    low = TRACK_Y + 10
    for name, x in (('two', 37), ('five', 44), ('one', 54), ('three', 60), ('one', 68), ('four', 74), ('two', 84), ('one', 91), ('five', 96), ('three', 106), ('one', 112)):
        s = ice[name]
        art.put(s, x, low - 1)
        art.put(s.flip_x(), BAR_W - x - s.w, low - 1)

    # the crown in the middle, its band on the bar, and under it the shield for the per cent
    shield = Sprite(SHIELD).mirror_x().outline()
    art.put(shield, CX - shield.w // 2, TRACK_Y + 9)
    crown = Sprite(CROWN).mirror_x().outline()
    art.put(crown, CX - crown.w // 2, mid - 21 - 1)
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
EMPTY = ('#0e1126', '#141936', '#0a0c1c')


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
        art.put(Sprite(rows), 0, 0, {k: rgb(v) for k, v in pal.items()})
        out[name] = art
    return out


def partner(src):
    """The partner's white lettering in two sizes, drawn smaller than its file with smoothing."""
    im = Image.open(src).convert("RGBA")
    im = im.crop(im.getchannel("A").point(lambda v: 255 if v > 8 else 0).getbbox())
    for name, h in (("tavuru.png", 48), ("tavuru_small.png", 24)):
        w = round(im.width * h / im.height)
        a = np.array(im.resize((w, h), Image.LANCZOS))
        a[..., :3] = 255          # white everywhere, so the smoothing has no dark rim to pull in
        p = os.path.join(GUI, "brand", name)
        Image.fromarray(a, "RGBA").save(p, optimize=True)
        with open(p + ".mcmeta", "w") as f:
            json.dump({"texture": {"blur": True, "clamp": True}}, f, indent=2)


def sheet(path, bar, fill, planets):
    """The bar as the game shows it, half full, on a night sky and on a day sky, four times its size."""
    k = 5
    w, h = BAR_W + 16, BAR_H + 14
    im = Image.new("RGBA", (w * k, (h * 2 + 24) * k), (0, 0, 0, 255))
    for n, sky in enumerate(((18, 20, 44), (126, 170, 236))):
        tile = Image.new("RGBA", (w, h), (*sky, 255))
        ox, oy = 8, 6
        stage = 1 if n == 0 else 2
        fh = len(GRAIN)
        total = fill.w
        done = int(total * (0.62 if n == 0 else 0.3))
        fim = fill.image()
        for i, (a, b) in enumerate(SEG):
            off = 0 if i == 0 else SEG[0][1] - SEG[0][0]
            seg = b - a
            tile.alpha_composite(fim.crop((off, len(FILLS) * fh, off + seg, len(FILLS) * fh + fh)), (ox + a, oy + WIN_Y0))
            got = max(0, min(seg, done - off))
            if got:
                tile.alpha_composite(fim.crop((off, stage * fh, off + got, stage * fh + fh)), (ox + a, oy + WIN_Y0))
        tile.alpha_composite(bar.image(), (ox, oy))
        im.alpha_composite(tile.resize((w * k, h * k), Image.NEAREST), (0, n * h * k))
    x = 8 * k
    y = 2 * h * k + 4 * k
    for name, art in planets.items():
        im.alpha_composite(art.image(k * 2), (x, y))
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
    if len(sys.argv) > 2:
        partner(sys.argv[2])
    if len(sys.argv) > 1:
        sheet(sys.argv[1], bar, fill, planets)
