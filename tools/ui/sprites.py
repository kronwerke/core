#!/usr/bin/env python3
"""Writes the journal's sprites into Core's assets, painted by the same code as the drafts
(book.py, bookview.py, crown.py), so the book in the game is the book of the pictures.

    python3 tools/ui/sprites.py

Everything goes under assets/kronwerke/textures/gui/sprites/journal/ (the game stitches it
into the GUI atlas; one texel is one GUI pixel), each stretched sprite with its .mcmeta: a
nine-slice keeps its corners and tiles its edges and middle (GuiGraphics.blitNineSlicedSprite),
a tiled one repeats from its corner. Files of that folder this script does not write are
removed, so the folder is exactly what is painted here. One texture lies outside the atlas,
textures/gui/journal/dither.png: the darkening of a page that stands up while it turns, drawn
with the texture repeating.

The villagers' faces and figures are not among them: they come from the server with the
villagers' files (npc/<kind>/face.png, figure.png). Same input, same files.
"""
import json
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import book as B  # noqa: E402
import bookview as V  # noqa: E402
import crown  # noqa: E402
from kit import Pix, hexc, mix, BAYER4  # noqa: E402
from pal import PAPER, INK2, INK_RED, INK_BLUE, INK_FADE, INK_GREEN, LEATHER, WASH_BRASS, WASH_GREEN  # noqa: E402

TEXTURES = os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', 'kronwerke', 'textures', 'gui')
OUT = os.path.join(TEXTURES, 'sprites', 'journal')

# a tab for a villager the tints do not know yet: the cover's leather
DEFAULT_TINT = ('#93533a', '#77402b', '#5e3122')
# the width of the snow on the cover's top edge for the book at full size (draw_book: w - 30); smaller books show its start
BOOK_W = 452


def flip(p):
    q = Pix(1, 1)
    q.a = p.a[:, ::-1].copy()
    return q


def fold_head():
    """Where the pages bend down into the fold, their top edge sinks: 14 by 3, its middle at 7."""
    p = Pix(14, 3)
    for dx in range(-7, 7):
        sink = 1 if abs(dx + 0.5) > 3.5 else 2
        p.rect(dx + 7, 0, dx + 8, sink, LEATHER[3])
        p.px(dx + 7, sink, PAPER[3])
    return p


def fold_foot():
    """The stack of pages dipping into the fold at the bottom: 12 by 2, its middle at 6."""
    p = Pix(12, 2)
    for dx in range(-6, 6):
        k = 1 if abs(dx + 0.5) > 3 else 2
        p.rect(dx + 6, 0, dx + 7, k, PAPER[4])
    return p


def open_tab(tint_kind):
    """The tab of the open page: it comes out of the page itself, so the page's paper runs into it (draw_book)."""
    t = B.fore_tab(tint_kind, True, 40) if tint_kind in B.TAB_TINTS else _tab(DEFAULT_TINT, True, 40)
    p = Pix(40, t.h)
    p.blit(t.crop(5, 0, t.w, t.h), 5, 0)
    p.rect(0, 1, 7, t.h - 1, PAPER[1])
    p.hline(0, 7, 0, PAPER[3])
    p.hline(0, 7, t.h - 1, PAPER[3])
    return p


def _tab(tint, chosen, w):
    B.TAB_TINTS['_default'] = tint
    try:
        return B.fore_tab('_default', chosen, w)
    finally:
        del B.TAB_TINTS['_default']


def row_mark():
    """The chosen quest in the list: a pale yellow wash with a red line on its left (nine-slice, 1 px left border)."""
    p = Pix(8, 12, mix(PAPER[1], (246, 214, 120, 255), 0.5))
    p.vline(0, 0, 12, INK_RED)
    return p


def face_frame():
    p = Pix(24, 24, PAPER[3])
    p.rect(1, 1, 23, 23, PAPER[0])
    return p


def dither():
    """17 levels of the 4x4 Bayer pattern side by side, 4 by 4 each: level n darkens n of 16 pixels by a fifth."""
    p = Pix(17 * 4, 4)
    for n in range(17):
        for y in range(4):
            for x in range(4):
                if BAYER4[y, x] * 16 - 0.5 < n:
                    p.px(n * 4 + x, y, (0, 0, 0, 51))
    return p


def sprites():
    """(name, picture, scaling): scaling None (drawn as it is), 'tile', or a nine-slice border (an int, or left, top, right, bottom)."""
    out = [
        ('cover', B.cover(), 13), ('shadow', B.shadow(24, 24), 2),
        ('snow', B.snow_cap(BOOK_W - 30, seed=BOOK_W), None),
        ('paper', B.paper_tile(), 'tile'), ('page_edge', B.page_edge(), 'tile'), ('page_edge_right', flip(B.page_edge()), 'tile'),
        ('page_bottom', B.page_bottom(), 'tile'), ('gutter_left', B.gutter(h=32), 'tile'), ('gutter_right', flip(B.gutter(h=32)), 'tile'),
        ('fold_head', fold_head(), None), ('fold_foot', fold_foot(), None),
        ('headband', B.headband(10), None), ('ribbon', B.ribbon(30), (0, 0, 0, 3)),
        ('close', B.stud_close(), None), ('close_hover', B.stud_close(True), None),
        ('box_open', B.box('open'), None), ('box_done', B.box('done'), None), ('box_ready', B.box('ready'), None),
        ('slot', B.slot(), None), ('bar_frame', B.bar_frame(), 2),
        ('bar_brass', B.bar_fill(WASH_BRASS, 5), 'tile'), ('bar_green', B.bar_fill(WASH_GREEN, 5), 'tile'),
        ('rule_line', B.rule(64).crop(0, 0, 8, 5), 'tile'), ('rule_knot', B.rule(64).crop(24, 0, 40, 5), None),
        ('stamp', B.stamp(24, 14), 3), ('seal', crown.seal(), None),
        ('plate', B.plate(48, 18, 'plain'), 4), ('plate_hover', B.plate(48, 18, 'plain', True), 4),
        ('plate_main', B.plate(48, 18, 'main'), 4), ('plate_main_hover', B.plate(48, 18, 'main', True), 4),
        ('row_mark', row_mark(), (1, 0, 0, 0)),
        ('portrait', V.portrait_back(54, 98), None), ('portrait_corners', V.portrait_corners(54, 98), None),
        ('face_frame', face_frame(), None), ('frame_dotted', V.dotted_frame(), None), ('emblem', V.emblem(), None),
    ]
    for kind in B.TAB_TINTS:
        out.append(('tab_' + kind, B.fore_tab(kind, False, 36), None))
        out.append(('tab_' + kind + '_open', open_tab(kind), None))
    out.append(('tab_default', _tab(DEFAULT_TINT, False, 36), None))
    out.append(('tab_default_open', open_tab('_none'), None))
    # the ink signs, in the inks the pages use them in
    for name in ('key', 'star', 'cup', 'sword', 'compass', 'flag', 'talk', 'hand', 'quill', 'lock', 'tick'):
        out.append(('ink_' + name, B.glyph(name), None))
    out.append(('ink_star_red', B.glyph('star', INK_RED), None))
    out.append(('ink_arrow_red', B.glyph('arrow', INK_RED), None))
    out.append(('ink_eye_blue', B.glyph('eye', INK_BLUE), None))
    # the eye a running quest gets under the mouse, before it is followed; the tick of what a villager has opened
    out.append(('ink_eye_fade', mono('eye', INK_FADE), None))
    out.append(('ink_tick_green', mono('tick', INK_GREEN), None))
    return out


def mono(name, ink):
    """An ink sign wholly in one ink, its coloured parts too."""
    p = B.glyph(name)
    p.a[p.a[..., 3] > 0] = ink
    return p


def write():
    os.makedirs(OUT, exist_ok=True)
    written = set()
    for name, pix, scaling in sprites():
        path = os.path.join(OUT, name + '.png')
        pix.save(path)
        written.add(name + '.png')
        meta = path + '.mcmeta'
        if scaling is None:
            continue
        if scaling == 'tile':
            spec = {'type': 'tile', 'width': pix.w, 'height': pix.h}
        else:
            border = scaling if isinstance(scaling, int) else dict(zip(('left', 'top', 'right', 'bottom'), scaling))
            spec = {'type': 'nine_slice', 'width': pix.w, 'height': pix.h, 'border': border}
        with open(meta, 'w') as fh:
            json.dump({'gui': {'scaling': spec}}, fh, indent=2)
            fh.write('\n')
        written.add(name + '.png.mcmeta')
    for f in os.listdir(OUT):
        if f not in written:
            os.remove(os.path.join(OUT, f))
    d = os.path.join(TEXTURES, 'journal')
    os.makedirs(d, exist_ok=True)
    dither().save(os.path.join(d, 'dither.png'))
    print(len([w for w in written if w.endswith('.png')]), 'sprites in', os.path.normpath(OUT))


if __name__ == '__main__':
    write()
