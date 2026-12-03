#!/usr/bin/env python3
"""The pixel art of the HUD. Every sprite below is a map of characters, one character per
pixel, and a palette; the picture is exactly what the maps say, nothing is computed here.

    goalbar.png        the goal's boss bar: a gold crown with points of ice on a forged bar,
                       wings of ice at its ends, crystals on top, icicles below
    goalbar_fill.png   what fills the bar's two windows: one row per stage, one for a goal
                       that waits for its event, and the empty bar
    world_*.png        the small worlds of the tab list
    tab_self.png       the highlight under one's own row there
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
# The left wing: a forged bone with a joint and a claw, a gold ring where it meets the bar,
# and three layers of ice blades hanging from it, deep blue at the root and white at the tip.
# 50 by 58; the right wing is its mirror image.
#
# The crown: seven points of ice in front of a dark wheel; a gold band with a rim of pearls,
# an engraved lattice and three stones in gold settings; an iron plate with a gold edge
# below, and a stone hanging from it in a gold cap. 60 by 60, lit from the left.
#
# The left half of the bar between wing and crown: iron forged in plates, with seams, rivets
# and slots, a window, gold clamps at both ends and a gold mark half way; crystals on top in
# clusters that grow towards the crown; icicles below in two rows, short dark ones behind
# long bright ones. 85 by 60; the right half is its mirror image.
WING = [
    "...0005655555500000000.....0......................",
    "..05554444444465555555000005000...................",
    ".05444333336334444444465555455600.................",
    "0542222222212333336333444443444550................",
    "542111111111122222122333363333344000..............",
    "43100ffgeefgd1111111122231333333355500............",
    "3200ffgeefgccde0000001112223333334445600..........",
    "210eeegdefgcaddgefgdde0011122333333644550.........",
    "10eeegdddegbacdgffgdde000001122333313344500.......",
    "00decgddeegaacgefgccddgef0000112233333334550......",
    ".0ddcgcbeegaagdefgbaadgffgdde00112233333344600....",
    ".0dcgccbddgabgdeegbaccgffgdde0.0011233333634pp0...",
    "0cdcgcbbdggagddeegbacgefgccdd000.00122333133qqp0..",
    "0ccdgbbddgfgddbeegaagdeegcaadgef000011233333rrqp0.",
    "0ccd0bbcgffgcbbeegabgdeegbacdgefgdde00123333rrrq50",
    "0ad0bbcgcfgccbddggagddeegbacgeffgdde0.012333rrrr45",
    "ba00aacgefgccbddgfgddbeegaacgefgccdd00001233rrrr34",
    "a0.0aagcee0cbddgfgccbbeegaagddfgcaadgef00123rrrr33",
    "0..0agceegbbbddgfgccbddggabgdeegbacdgef0.012rrrr33",
    "...0gdcee0bbbcgffgccbddggagddeegbacgeff00de1srrr33",
    "..0cdcee00bbcgcffgcbbdgffgddbeegaacgeffgdde0tsrr33",
    "..0cccee00bbcgffgccbddgffgddbeegaagddeegccd00tsr33",
    "..0ccdd0.0acgcee0bbbddgffgccbdegabgddegccadgf0ts33",
    ".0cccd0.0gagceee0bbbcgfff0cbbddgagdddegbbacgf00t23",
    ".0ccdd0.0aagcee00bbccgffgccbddgfggddbegbaacgfggg12",
    ".0ccd0..0agceee00bbcgfffgccbddgffgcdbegaabgefggg01",
    "0bad0..0dgccee0.0acgcfff0bbbdgfffgcbddgaabgeeggg00",
    "0bac0..0ddcee0.0aabgceee0bbccgfff0cbddggagdeeggg0.",
    "0ac0..0ccccee0.0aagceee00bbcgcffgccbddggagbbeggg0.",
    "0a0...0cccdd0..0abgceee0bbbcgcffgccbdgefgcbddggg0.",
    "a0....0cccdd0..0agceee00bbccgfff0bbbdgffgcbddgff0.",
    "0....0cccdd0..0dgdcee0.0aacgceef0bbccgcfgcbdgfff0.",
    ".....0cccd0...0ddceee0.0aagccee00bbcgccfgcbdgfff0.",
    ".....0ccdd0...0ddcee0..0aagceee00bbcgcffgbbcgcff0.",
    "....0ccad0...0ccccee0..0agdceee00bacgcegbbbcgcff0.",
    "....0bad0....0cccdd0...0agccee0.0aagdcee0bcgcef0..",
    "....0bac0....0cccdd0...0gdceee0.0abgccee0acgcee0..",
    "....0ac0....0cccdd0....0ddcee0..0agdceee0agdcee0..",
    "...0ba0.....0cccdd0...0ccccee0..0agdcee00agdcee0..",
    "...0ac0.....0ccdd0....0cccdd0....0ddcee00agdcee0..",
    "...0a0......0ccdd0....0cccdd0...0ddccee0.0ddce0...",
    "..0a0......0caad0.....0cccdd0...0cccee0..0ccce0...",
    "...0.......0bad0.....0cccdd0....0cccdd0..0cccd0...",
    "...........0bac0.....0cccdd0....0cccdd0..0cccd0...",
    "...........0ac0......0cccd0.....0cccd0...0cccd0...",
    "..........0ba0.......0ccdd0.....0ccdd0...0ccd0....",
    "..........0aa0.......0cad0......0ccdd0...0cad0....",
    "..........0a0.......0bacc0......0ccd0....0bac0....",
    "..........0a0.......0bac0.......0cad0.....0ac0....",
    ".........0a0........0ba0.......0bac0......0a0.....",
    "..........0.........0ac0.......0bac0......0a0.....",
    "....................0a0........0ba0.......0a0.....",
    "....................0a0........0ba0........0......",
    "...................0a0.........0ac0...............",
    "...................0a0.........0a0................",
    "....................0..........0a0................",
    "................................0.................",
    "..................................................",
]

CROWN = [
    "............................0b20............................",
    ".................0.........03b220.........0.................",
    "................030........0abc20........020................",
    "....0...........0330.......0abc20.......0220...........0....",
    "...0a0..........03330.....00abc200.....02220..........0c0...",
    "...0bc0.........033330000044abcc440000022220.........0ac0...",
    "...0bc0.........03333344444bbbcc444422222220.........0bc0...",
    "....0ac0.........0334444222abbdd22222222220.........0bc0....",
    "....0bc0.........034b222233abbdd3332222c220.........0bc0....",
    "....0bcc0.......0444b223331abbddd133322c2220.......0bbc0....",
    "....0bad0......0442abc3111babbddd11113acc2220......0bdd0....",
    "....0bbdd000..04422abc1112aabbddd22111acc22220..000bbdd0....",
    "....0bbdd3330044223abc1222abbbdddd2221bcc3222200222bbdd0....",
    "....0bbadd33a342233abdd222abbbeeee222abdd332222c22bbddd0....",
    ".....0bbdd33ac4233aabdd22babbbeeee222abddd3322ac22bbdd0.....",
    ".....0bbeee3ac2231abbdd22ccccceeeee22abddd1322bc2bbbee0.....",
    ".....0bbbee3acc311abbddd2ccccceeeee2abbddd113bbc2bbeee0.....",
    ".....0ccceefbad311abbeee2ccccceeeee2abbeee113bddfcceee0.....",
    ".....0ccceefbadd1cccceefcccccceeeee2ccceeee1bbddfcceee0.....",
    ".....0ccccefbaeefcccceefcccccceeeeeefcceeeefbbeefceeee0.....",
    ".....0cccpefcccpfccccepfccccccfffffffpceeeefpeeefcpeee0.....",
    ".....00crqsfccrqsccccrqsddddddffffffrqseeeerqseefrqsf00.....",
    "....0pppppppppppppppppppppppptptppppppppppppppppppppqqq0....",
    "....0qpqrpqrpqrptrpqrpqrpqrptpcptpqrpqrpqrpqtpqrpqrprsq0....",
    "...03sssssssssstptssssssssstpbacptssssssssstptsssssssss20...",
    "...02sqsrrrsrstpcptsrrrsrstpbbaccptsrsrrrstpcptsrsrrsss20...",
    "....0qqqsrsrrtpbacptsrsrrtpbbbacccptrrsrstpbacptrrsrsss0....",
    "....0qqqrsrrtpbbaccptsrrtpbbbbaccccptrrstpbbaccptrrssss0....",
    "....0qqqsrstpbaaddddptstpbaaaaddddddptstpbaaddddptsrsss0....",
    "....0sqsrrrstqddeeeqtrrstqddddeeeeeqtsrrtqddeeeqtsrrss0.....",
    ".....0sqrrrrstqdeeqtrrrrstqdddeeeeqtsrrrrtqdeeqtsrrrss0.....",
    ".....0qsrrrsrstqeqtsrrrsrstqddeeeqtsrsrrrstqeqtsrsrrss0.....",
    ".....0ttttttttttqtttttttttttqdeeqtttttttttttqttttttttt0.....",
    ".....0pppppppppptppppppppppptqeqtppppppppppptpppppppqq0.....",
    ".....0qqqqqqqqqqqqqqqqqqqqqqqtqtqqqqqqqqqqqqqqqqqqqqrr0.....",
    ".....0qqrrrrrrrrrrrrrrrrrrrrrrtrrrrrrrrrrrrrrrrrrrrrss0.....",
    ".....0ssssssssssssssssssssssssssssssssssssssssssssssss0.....",
    "......022222111111111111111111111111111111111110222220......",
    ".......000000q2222222222222222222222222222222r0.00000.......",
    ".............0q22444444444444444444444444444r0..............",
    "..............0q223333333333333333333333333r0...............",
    "...............0q2222222222222222222222222r0................",
    "................0q22522222222252222222225r0.................",
    "................02q2122222222212222222221220................",
    "................022q222222pppppppp22222r2220................",
    "................0222q22222qqqqqqqq2222r02220................",
    "................02200qqqqqqrrrrrrrrrrr0.0220................",
    "................020..000000ssssss00000...020................",
    ".................0........0gbbaccg0.......0.................",
    "..........................0gbbaccg0.........................",
    ".........................0gbabacccg0........................",
    "........................0gbbbbaccccg0.......................",
    ".......................0gaaaaaccccccg0......................",
    "........................0gddddeeeeeg0.......................",
    "........................0gddddeeeeeg0.......................",
    ".........................0gdddeeeeg0........................",
    "..........................0gddeeeg0.........................",
    "...........................0gdeeg0..........................",
    "...........................0gdeeg0..........................",
    "............................0geg0...........................",
]

HALF = [
    ".....................................................................................",
    ".....................................................................................",
    ".....................................................................................",
    ".....................................................................................",
    ".....................................................................................",
    ".....................................................................................",
    ".......................................................................0.............",
    "......................................................................0c0............",
    "......................................................................0c0............",
    "..................................................................0..0acc0...........",
    ".................................................................0b0.0acc0...........",
    "........................................0........................0b0.0add0..0........",
    ".......................................0b0.......................0bc00add0.0c0.......",
    ".........0.............................0b0....................0.0abc00add0.0c0.......",
    "........0a0.........................0.0abc0..................0a00abd0aaddd0acc0......",
    "........0ac0.0.....................0a00abd0..................0ac0abd0abeee0add0.0....",
    "........0ad00a0....................0ac0abd0..0...............0ad0abefcceee0add00c0...",
    "......00bad00ac0.................0.0ad0abee00c0............00bad0ccefcceee0aee00c0...",
    ".....0a0bbefaad0.0..............0a0aadfccee0ac0.0.........0a0bbfcccefcceee0cee0ad0...",
    "...00aafccefbbe00c000.........00aafccfcccee0bdd0c000....00aafccfcccfcccfffcceefbee00.",
    "000eccafccffccefbddce000000000eaccfcafdddffccefbddce0000ecccfacfdddfdddfffddfffceece0",
    "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000",
    "qppq66666666666666666666666666666666666666ps6666666666666666666666666666666666666qppq",
    "qpqq55555555551555555555555555555155555555qs5555555515555555555555555551555555555qpqq",
    "qqqr44444446441446444222222444644144644422rs2244464414464442222224446441446444224qqqr",
    "rqqr33333331331331333333333333133133133333st3333313313313333333333331331331333333rqqr",
    "rqqr00000000000000000000000000000000000000000000000000000000000000000000000000000rqqr",
    "rrrr00000000000000000000000000000000000000000000000000000000000000000000000000000rrrr",
    "rrrr0...........................................................................0rrrr",
    "rrrr0...........................................................................0rrrr",
    "rrrs0...........................................................................0rrrs",
    "rrrs00000000000000000000000000000000000000000000000000000000000000000000000000000rrrs",
    "srss00000000000000000000000000000000000000qs0000000000000000000000000000000000000srss",
    "ssss33333335330335333333333333533033533333rs3333353303353333333333335330335333333ssss",
    "ssst22222222222222222222222222222222222222st2222222222222222222222222222222222222ssst",
    "tstt11111111111111111111111111111111111111111111111111111111111111111111111111111tstt",
    "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000",
    "00g0eg0ef0eg0ef0eg0egeefg0eg0eg0ef0eg0ef00eg0ef0egeefg0eg0ef00eg0ef00eg0ef00eg0ef0000",
    ".0f0dg0ef0cg0ef0dg0dfeefg0dg0cf0ef0df0ef00dg0ef0cgeefg0df0ef00df0ef00dg0ef00dg0ef0...",
    "..00cf0df0ag0df0cf0c0eefg0df0a00df0c00ef00cf0de0afeefg0d00df00c00ef00df0df00cf0de0...",
    "...0a00de00f0de0c00a0ddff0c0.0.0de0a00df00c00ce000deff0c00de00a00df00c00de00c00ce0...",
    "....0.0ce0.00de0a0.00ddf00b0...0ce00.0de00a00ce0.0ddf00b00de0.0.0de00b00ce00a00ce0...",
    "......0c0...0ce00...0dde00a0...0ce0..0de0.0.0b0..0dde00a00ce0...0de00a00ce0.0.0b0....",
    "......0b0...0ce0.....0de0.0....0c0...0ce0...0a0..0dde0.0.0c0....0ce0.0.0c0....0a0....",
    "......0a0...0c0......0ce0......0b0...0ce0....0....0de0...0c0....0ce0...0b0.....0.....",
    ".......0....0b0......0ce0......0a0...0c0..........0ce0...0b0....0c0....0a0...........",
    "............0b0......0c0........0....0b0..........0ce0...0a0....0c0.....0............",
    "............0a0......0c0.............0b0..........0ce0....0.....0b0..................",
    ".............0.......0c0.............0a0..........0c0...........0b0..................",
    ".....................0b0..............0...........0c0...........0a0..................",
    ".....................0b0..........................0b0............0...................",
    ".....................0a0..........................0b0................................",
    "......................0...........................0b0................................",
    "..................................................0a0................................",
    "...................................................0.................................",
    ".....................................................................................",
    ".....................................................................................",
    ".....................................................................................",
    ".....................................................................................",
    ".....................................................................................",
]

# what the game needs to know to draw the bar; client/GoalBar.java carries the same numbers
BAR_W, BAR_H = 320, 60
CY = 29                           # the row in the middle of the bar's window
WIN_Y0, WIN_Y1 = CY - 2, CY + 3
SEG = [(54, 131), (189, 266)]     # the two windows, left and right of the crown


def goalbar():
    art = Art(BAR_W, BAR_H)
    art.put(HALF, 50, 0)
    art.put(HALF, 185, 0, flip=True)
    art.put(WING, 0, CY - 27)
    art.put(WING, BAR_W - 50, CY - 27, flip=True)
    art.put(CROWN, 130, 0)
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
    # the highlight under one's own row of the tab list: a sprite and not a filled rectangle, so a mod that batches
    # the interface's drawing keeps it under the world's picture, which is drawn after it from the same sheet
    from PIL import Image
    p = os.path.join(GUI, "sprites", "tab_self.png")
    Image.new("RGBA", (8, 8), (0x2d, 0x25, 0x38, 255)).save(p, optimize=True)
    if len(sys.argv) > 3:
        logos(sys.argv[2], sys.argv[3])
    if len(sys.argv) > 1:
        sheet(sys.argv[1], bar, fill, planets)
