"""The parts each direction is made of, on one sheet each, and as single files.

Every sprite is written as it would go under textures/gui/sprites (one texel per GUI pixel),
with sprites.json listing the nine-slice border of those the game stretches. The sheet shows
them four times enlarged, named, with their size.
"""
import json
import os

import numpy as np
from PIL import Image

import book as B
import sources
import works as Wk
from kit import Pix, hexc
from pal import STAGE, GLOW

BG = (27, 22, 32)


def book_parts():
    parts = [('Einband', None, [
        ('book_cover', B.cover(), 13), ('leather', B.leather_tile(), 'tile'), ('corner_guard', B.corner_guard(13), None),
        ('headband', B.headband(10), None), ('ribbon', B.ribbon(30), None), ('snow_cap', B.snow_cap(64, 3), 'tile'),
        ('shadow', B.shadow(24, 24), 2), ('close_stud', B.stud_close(), None), ('close_stud_hover', B.stud_close(True), None)]),
        ('Seiten', None, [
            ('paper', B.paper_tile(), 'tile'), ('page_edge', B.page_edge(), 'tile'), ('page_bottom', B.page_bottom(), 'tile'),
            ('gutter', B.gutter(), 'tile')]),
        ('Reiter der Kapitel', None, [('chapter_tab_%d' % i, B.top_tab(48, False, t[3], 23), (4, 4, 4, 0)) for i, t in enumerate(__import__('bookhub').CHAPTERS)]
         + [('chapter_tab_open', B.top_tab(48, True, None, 23), (4, 4, 4, 0))]),
        ('Reiter der Dorfbewohner (Gesichter aus ihren Texturen)', None,
         [('villager_tab_%s' % k, _tab_with_face(k, False), None) for k in B.TAB_TINTS] + [('villager_tab_%s_open' % k, _tab_with_face(k, True), None) for k in ('sorceress',)]),
        ('Dorfbewohner von vorn (aus model.json und texture.png)', None,
         [('figure_%s' % k, sources.figure(k)[0], None) for k in B.TAB_TINTS]),
        ('Tinte', None, [
            ('box_open', B.box('open'), None), ('box_done', B.box('done'), None), ('box_ready', B.box('ready'), None),
            ('slot_paper', B.slot(), None), ('bar_frame', B.bar_frame(), 2), ('bar_brass', B.bar_fill(B.WASH_BRASS), 'tile'),
            ('bar_green', B.bar_fill(B.WASH_GREEN), 'tile'), ('bar_blue', B.bar_fill(B.WASH_BLUE), 'tile'), ('rule', B.rule(64), (8, 0, 8, 0)),
            ('seal', B.seal(), None), ('stamp', B.stamp(24, 14), 3)]
            + [('ink_' + n, B.glyph(n), None) for n in B.GLYPHS]),
        ('Knöpfe (die Platten des Pausenmenüs)', None, [
            ('plate', B.plate(48, 18, 'plain'), 4), ('plate_hover', B.plate(48, 18, 'plain', True), 4),
            ('plate_main', B.plate(48, 18, 'main'), 4), ('plate_main_hover', B.plate(48, 18, 'main', True), 4)])]
    return parts


def _tab_with_face(kind, chosen):
    t = B.fore_tab(kind, chosen, 36 + (4 if chosen else 0))
    t.blit(sources.face(kind, 18, 18, up=2), t.w - 23, 3)
    return t


def works_parts():
    return [
        ('Schrank', None, [
            ('cabinet', Wk.cabinet(), 14), ('wood', Wk.wood_tile(), 'tile'), ('planks', Wk.plank_panel(32, 64), 'tile'),
            ('beam', Wk.beam(48, 32), (0, 0, 0, 3)), ('rivet', Wk.rivet(), None), ('nameplate', Wk.nameplate(48, 21), 6),
            ('icicles', Wk.icicles(96, 5), 'tile'), ('snow_heap', Wk.snow_heap(96, 2, 5), 'tile')]),
        ('Hebel und Lampen', None,
         [('lever_%d' % k, Wk.lever(k / 4.0), None) for k in range(5)]
         + [('lamp_' + s, Wk.lamp(s), None) for s in ('off', 'amber', 'green', 'red')]
         + [('lamp_glow', Wk.halo(21, GLOW[2], 60), None), ('enamel', Wk.enamel(24, 14), 4)]),
        ('Messwerke', None,
         [('gauge', Wk.gauge(13), None), ('gauge_frozen', Wk.gauge(13, True), None), ('gauge_small', Wk.gauge(11), None)]
         + [('cog_%d' % k, Wk.cog(6, 8, k / 8.0), None) for k in range(8)]
         + [('steam_%d' % k, Wk.puff(k / 5.0 * 0.85), None) for k in range(6)]),
        ('Schalter', None, [
            ('toggle_on', Wk.toggle(True), None), ('toggle_off', Wk.toggle(False), None),
            ('knob_de', Wk.knob(-0.75), None), ('knob_en', Wk.knob(0.75), None),
            ('slider_slot', Wk.slider_slot(64, 5), (4, 0, 4, 0)), ('slider_knob', Wk.slider_knob(), None)]),
        ('Papier, Karten, Fahrkarten', None, [
            ('sheet', Wk.sheet(), 6), ('tack', Wk.tack(), None), ('card', Wk.card(48, 24), 5),
            ('card_gold', Wk.card_holder('gold'), None), ('card_silver', Wk.card_holder('silver'), None),
            ('card_bronze', Wk.card_holder('bronze'), None), ('ticket', _ticket(), 4)]),
    ]


def _ticket():
    import worksview as A
    p = Pix(60, 22)
    A.ticket(p, 0, 0, 58, 20)
    return p


def write(parts, out_dir, sheet_path, title, font):
    os.makedirs(out_dir, exist_ok=True)
    meta = {}
    scale = 4
    W = 1900
    blocks = []
    for section, _, items in parts:
        blocks.append(('h', section))
        for name, pix, border in items:
            pix.save(os.path.join(out_dir, name + '.png'))
            if border is not None:
                meta[name] = 'tile' if border == 'tile' else {'nine_slice': list(border) if isinstance(border, tuple) else [border] * 4}
            blocks.append(('s', name, pix, border))
    with open(os.path.join(out_dir, 'sprites.json'), 'w') as fh:
        json.dump(meta, fh, indent=1, sort_keys=True)
    # lay the sheet out
    x, y, rowh = 24, 80, 0
    placed = []
    for b in blocks:
        if b[0] == 'h':
            if x > 24:
                y += rowh + 40
            x, rowh = 24, 0
            placed.append(('h', b[1], 24, y))
            y += 34
            continue
        _, name, pix, border = b
        w, h = pix.w * scale, pix.h * scale
        lab = '%s  %dx%d' % (name, pix.w, pix.h) + ('' if border is None else '  ' + ('kachelt' if border == 'tile' else 'Rand %s' % (border if not isinstance(border, tuple) else ','.join(map(str, border)))))
        lw = font.width(lab) * 2
        cw = max(w, lw)
        if x + cw > W - 24:
            x, y, rowh = 24, y + rowh + 30, 0
        placed.append(('s', name, pix, x, y, lab))
        x += cw + 28
        rowh = max(rowh, h + 26)
    H = y + rowh + 40
    sheet = Pix(W, H, BG)
    lp = Pix(W // 2, H // 2)
    lp.text(font, title, 12, 12, (242, 237, 227, 255), shadow=True)
    for p in placed:
        if p[0] == 'h':
            lp.text(font, p[1], p[2] // 2, p[3] // 2, (249, 200, 96, 255), shadow=True)
            continue
        _, name, pix, x, y, lab = p
        big = Pix(1, 1)
        big.a = np.array(pix.image(scale))
        # a checker under see-through parts, so holes show as holes; ink is shown on paper
        cb = Pix(big.w, big.h)
        xx, yy = cb.grid()
        ink = name.startswith(('ink_', 'box_', 'bar_frame', 'rule', 'stamp'))
        c1, c2 = ((239, 226, 195), (230, 214, 178)) if ink else ((44, 38, 50), (36, 31, 42))
        cb.a[...] = np.where((((xx // 8) + (yy // 8)) % 2 == 0)[..., None], np.array(c1 + (255,), np.uint8), np.array(c2 + (255,), np.uint8))
        sheet.blit(cb, x, y)
        sheet.blit(big, x, y)
        lp.text(font, lab, x // 2, (y + pix.h * scale + 6) // 2, (200, 190, 175, 255))
    out = sheet.image(1)
    labels = lp.image(2)
    out.alpha_composite(labels)
    out.convert('RGB').save(sheet_path, optimize=True)
