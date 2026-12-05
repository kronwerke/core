#!/usr/bin/env python3
"""Writes the parts of direction A, the cabinet, into Core's assets, where the Kronwerke screens
draw them from (assets/kronwerke/textures/gui/sprites/works, the sprite kronwerke:works/<name>).

    worksassets.py            writes the sprites (and removes ones of this folder it no longer makes)
    worksassets.py SHEET.png  also writes a sheet of them, four times enlarged

Every sprite is one texel per GUI pixel, painted by works.py (and the few the cabinet shares with
the book: the plates, the ink signs, the paper's slot, bar and rule). A .mcmeta next to a sprite
tells the game to nine-slice it with the border the design uses, or to tile it; the game tiles
the middle and the edges of a nine-slice, as the mockups do, so the screens show what the
mockups show. Same input, same files.
"""
import json
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import book as B  # noqa: E402
import bookhub as BH  # noqa: E402
import works as Wk  # noqa: E402
import worksview as A  # noqa: E402
from kit import Pix, hexc, mix  # noqa: E402
from pal import BRASS, DARK, ENAMEL, GLOW, INK_BLUE, RED, WASH_BRASS, WASH_GREEN, WOOD  # noqa: E402

OUT = os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', 'kronwerke', 'textures', 'gui', 'sprites', 'works')
K = BRASS

# the bands of the punch cards: the player's own big card, the first three, the player's row, the rest
CARD_BANDS = {'own': RED[1], 'gold': hexc('#c79a2e'), 'silver': hexc('#a7a9b4'), 'bronze': hexc('#b06a3a'),
              'mine': INK_BLUE, 'plain': hexc('#7a6a58')}
# the ink signs the cabinet's buttons and pages use, painted white so the game tints them
GLYPHS = ('book', 'map', 'chat', 'globe', 'head', 'shield', 'cog', 'key', 'help', 'crown', 'lock', 'tick')
STEAM_FRAMES = 12


def crown():
    """The crown of the name plate as worksview.crown_mark draws it (the crown is the logo's, drawn
    where the crowns are drawn): cut to its pixels, as wide on both sides of its middle and ending
    on the row above its base, so the screens set it with its middle on cx and its foot on base,
    whatever size the crown has."""
    cx, base = 20, 30
    p = Pix(41, 31)
    A.crown_mark(p, cx, base)
    al = p.a[..., 3] > 0
    ys, xs = np.nonzero(al)
    half = int(max(cx - xs.min(), xs.max() - cx))
    return p.crop(cx - half, int(ys.min()), cx + half + 1, base)


def obelisk():
    """The obelisk sketch of the operating manual, 27 by 60 with the obelisk's axis at x 13 and its tip at y 9."""
    p = Pix(27, 60)
    BH.obelisk_sketch(p, 13, 9, 44)
    return p


def step_disc():
    """The brass disc a step of the manual is numbered on, 11 by 11."""
    p = Pix(11, 11)
    p.disc(5, 5, 5.2, K[3])
    p.disc(5, 5, 4.2, K[2])
    return p


def punch():
    """A hole punched into the daily gift's field, 9 by 9."""
    p = Pix(9, 9)
    p.disc(4, 4, 3.6, mix(WOOD[4], DARK, 0.3))
    return p


def enamel_lit():
    """The enamel sign of the open page: the plate lit from behind, its shade lines gone in the light."""
    p = Wk.enamel(24, 14)
    p.rect(2, 2, 22, 12, mix(ENAMEL[0], GLOW[1], 0.6))
    return p


def parts():
    """name, picture, scaling: None, 'tile', or the nine-slice border (one number or left, top, right, bottom)."""
    out = [
        ('cabinet', Wk.cabinet(), 14),
        ('planks', Wk.plank_panel(16, 64, 4), 'tile'),
        ('recess', Wk.recess(9), 1),
        ('beam', Wk.beam_tile(1), (0, 1, 0, 3)),
        ('rail', Wk.beam_tile(2, rail=True), (0, 2, 0, 3)),
        ('nameplate', Wk.nameplate(48, 21), Wk.NAMEPLATE_BORDER),
        ('crown', crown(), None),
        ('snow', Wk.snow_strip(128, 1, 5), 'tile'),
        ('icicles', Wk.icicle_strip(256, 5), 'tile'),
        ('stop', Wk.stop_button(), None),
        ('stop_hover', Wk.stop_button(True), None),
        ('enamel', Wk.enamel(24, 14), 4),
        ('enamel_lit', enamel_lit(), 4),
        ('glow', Wk.halo(21, GLOW[2], 60), None),
        ('glow_small', Wk.halo(19, GLOW[2], 60), None),
        ('gauge', Wk.gauge(13), None),
        ('gauge_frozen', Wk.gauge(13, True), None),
        ('gauge_small', Wk.gauge(11), None),
        ('gauge_small_frozen', Wk.gauge(11, True), None),
        ('toggle_on', Wk.toggle(True), None),
        ('toggle_off', Wk.toggle(False), None),
        ('knob_de', Wk.knob(-0.75), None),
        ('knob_en', Wk.knob(0.75), None),
        ('slider_knob', Wk.slider_knob(), None),
        ('sheet', Wk.sheet(), 6),
        ('tack', Wk.tack(), None),
        ('slot', B.slot(), None),
        ('bar_frame', B.bar_frame(), 2),
        ('bar_brass', B.bar_fill(WASH_BRASS), 'tile'),
        ('bar_green', B.bar_fill(WASH_GREEN), 'tile'),
        ('rule_line', B.rule(64).crop(0, 0, 8, 5), 'tile'),
        ('rule_knot', B.rule(64).crop(24, 0, 40, 5), None),
        ('obelisk', obelisk(), None),
        ('step', step_disc(), None),
        ('punch', punch(), None),
    ]
    out += [('lever_%d' % k, Wk.lever(k / 4.0), None) for k in range(5)]
    out += [('lamp_' + s, Wk.lamp(s), None) for s in ('off', 'amber', 'green', 'red')]
    out += [('cog_%d' % k, Wk.cog(6, 8, k / 8.0), None) for k in range(8)]
    out += [('steam_%d_%d' % (s, j), Wk.puff(j / float(STEAM_FRAMES) * 0.85, seed=s), None) for s in (0, 1) for j in range(STEAM_FRAMES)]
    out += [('snow_cap_%d' % i, Wk.snow_heap(18, seed=i, hmax=3), None) for i in range(5)]
    out += [('card_' + k, Wk.card(48, 24, c), 5) for k, c in CARD_BANDS.items()]
    out += [('holder_' + m, Wk.card_holder(m), None) for m in ('gold', 'silver', 'bronze')]
    for kind in ('plain', 'main', 'brass'):
        out.append(('plate_' + kind, Wk.plate(kind), 4))
        out.append(('plate_%s_hover' % kind, Wk.plate(kind, True), 4))
    out.append(('plate_off', Wk.plate('off'), 4))
    out += [('glyph_' + g, B.glyph(g, (255, 255, 255, 255)), None) for g in GLYPHS]
    return out


def write(out_dir=OUT):
    os.makedirs(out_dir, exist_ok=True)
    made = set()
    for name, pix, scaling in parts():
        png = os.path.join(out_dir, name + '.png')
        pix.image(1).save(png, optimize=True)
        made.add(name + '.png')
        meta = png + '.mcmeta'
        if scaling is None:
            if os.path.exists(meta):
                os.remove(meta)
            continue
        made.add(name + '.png.mcmeta')
        if scaling == 'tile':
            gui = {'type': 'tile', 'width': pix.w, 'height': pix.h}
        else:
            l, t, r, b = scaling if isinstance(scaling, tuple) else (scaling,) * 4
            border = l if l == t == r == b else {'left': l, 'top': t, 'right': r, 'bottom': b}
            gui = {'type': 'nine_slice', 'width': pix.w, 'height': pix.h, 'border': border}
        with open(meta, 'w') as fh:
            json.dump({'gui': {'scaling': gui}}, fh, indent=2)
            fh.write('\n')
    # a part this script no longer paints leaves the folder with it
    for f in os.listdir(out_dir):
        if f not in made:
            os.remove(os.path.join(out_dir, f))
    return len([m for m in made if m.endswith('.png')])


def sheet(path):
    import sheets
    from font import Font
    groups = {}
    for name, pix, scaling in parts():
        key = name.split('_')[0]
        border = None if scaling is None else ('tile' if scaling == 'tile' else scaling)
        groups.setdefault(key, []).append((name, pix, border))
    tmp = os.path.join(os.path.dirname(os.path.abspath(path)), '.worksassets')
    sheets.write([(k, None, v) for k, v in groups.items()], tmp, path, 'Das Schaltwerk im Spiel: die Bauteile', Font())
    for f in os.listdir(tmp):
        os.remove(os.path.join(tmp, f))
    os.rmdir(tmp)


if __name__ == '__main__':
    n = write()
    print(n, 'sprites in', os.path.normpath(OUT))
    if len(sys.argv) > 1:
        sheet(sys.argv[1])
