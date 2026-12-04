"""Direction A put together: the cabinet, its header with the levers, and its four pages.

Text sits on paper or enamel in dark ink, or on the wood in cream with the game's shadow.
"""
import numpy as np

import book as B
import bookview as V
import bookhub as BH
import data as D
import sources
import works as Wk
from kit import Pix, mix, hexc
from pal import BRASS, RED, DARK, CREAM, WOOD, ENAMEL, IRON, ICE, SNOW, GLOW, PAPER, INK, INK2, INK_FADE, INK_RED, INK_GREEN, INK_BLUE, STAGE, WASH_BRASS, WASH_GREEN

K = BRASS
PAGES = [('goals', ('Ziele', 'Goals')), ('ranks', ('Rangliste', 'Ranking')), ('options', ('Optionen', 'Options')), ('help', ('Hilfe', 'Help'))]
CAB_W, CAB_H = 456, 292
HEAD_H, RAIL_H, FRAME = 32, 28, 14
ENGRAVE = hexc('#3b2410')
LIGHT_TXT = CREAM


def cabinet(sc, f, page, lang, gw=640, gh=360, lever_pos=None, hover=None, compact=False, t=0):
    """The whole screen of direction A at a page. lever_pos overrides the levers' positions (for the motion)."""
    ui = sc.ui
    W, H = (CAB_W, CAB_H) if not compact else (gw - 12, gh - 12)
    x, y = (gw - W) // 2, (gh - H) // 2 + 2
    ui.blit(B.shadow(W, H), x + 3, y + 4)
    # the back wall first, then the frame over it
    ix0, iy0, ix1, iy1 = x + FRAME, y + FRAME, x + W - FRAME, y + H - FRAME
    ui.blit(Wk.plank_panel(ix1 - ix0, iy1 - iy0), ix0, iy0)
    ui.nine(Wk.cabinet(), x, y, W, H, 14)
    # snow and icicles as the strips the game repeats along the edges
    ui.tile(Wk.snow_strip(128, 1, 5), x + 3, y - 5, x + W - 3, y + 1)
    ui.tile(Wk.icicle_strip(256, 5), x + 12, y + H, x + W - 12, y + H + 10)
    geo = dict(x=x, y=y, W=W, H=H, ix0=ix0, iy0=iy0, ix1=ix1, iy1=iy1,
               cy0=iy0 + HEAD_H, cy1=iy1 - RAIL_H, compact=compact)
    header(sc, f, ui, geo, page, lang, lever_pos)
    rail(sc, f, ui, geo, lang, hover)
    # the content's own inner shadow under the header beam
    ui.rect(ix0, geo['cy0'], ix1, geo['cy0'] + 2, (0, 0, 0, 90))
    if page == 'goals':
        goals(sc, f, ui, geo, lang, t)
    else:
        {'ranks': ranks, 'options': options, 'help': help_page}[page](sc, f, ui, geo, lang)
    return geo


def header(sc, f, ui, g, page, lang, lever_pos):
    ix0, iy0, ix1 = g['ix0'], g['iy0'], g['ix1']
    ui.blit(Wk.beam(ix1 - ix0, HEAD_H), ix0, iy0)
    # the name plate: the works' name engraved, a crown of ice and gold before it
    small = g.get('compact')
    # in a small window the plate keeps only the crown
    nw = (f.width('KRONWERKE', bold=True) + 32) if not small else 26
    ui.nine(Wk.nameplate(48, 21), ix0 + 5, iy0 + 5, nw, 21, Wk.NAMEPLATE_BORDER)
    crown_mark(ui, ix0 + 17 if not small else ix0 + 18, iy0 + 21)
    if not small:
        ui.text(f, 'KRONWERKE', ix0 + 27, iy0 + 12, ENGRAVE, bold=True)
    # the levers: one per page, the open page's lever pulled and its plate lit
    x = ix0 + nw + (14 if not small else 9)
    i = 0 if lang == 'de' else 1
    for k, (key, names) in enumerate(PAGES):
        on = key == page
        pos = (1.0 if on else 0.0) if lever_pos is None else lever_pos.get(key, 1.0 if on else 0.0)
        ui.blit(Wk.lever(pos), x, iy0 + 2)
        lamp_w = 0 if small else 12
        lw = f.width(names[i]) + 9 + lamp_w
        lx = x + 15
        ui.nine(Wk.enamel(24, 14), lx, iy0 + 9, lw, 14, 4)
        lit = pos > 0.5
        if lit:
            ui.rect(lx + 2, iy0 + 11, lx + lw - 2, iy0 + 21, mix(ENAMEL[0], GLOW[1], 0.6))
        if not small:
            ui.blit(Wk.lamp('amber' if lit else 'off'), lx + 3, iy0 + 11)
        ui.text(f, names[i], lx + 3 + lamp_w, iy0 + 12, INK if lit else INK2)
        x = lx + lw + (7 if not small else 4)
    # the stop button closes
    sx = ix1 - 20
    ui.disc(sx + 7, iy0 + 15, 8.4, DARK)
    ui.disc(sx + 7, iy0 + 15, 7.4, K[3])
    ui.disc(sx + 7, iy0 + 15, 5.6, RED[2])
    ui.disc(sx + 6.5, iy0 + 14.5, 4.6, RED[1])
    ui.px(sx + 5, iy0 + 12, RED[0])
    for d in range(-2, 3):
        ui.px(sx + 7 + d, iy0 + 15 + d, CREAM)
        ui.px(sx + 7 + d, iy0 + 15 - d, CREAM)


def crown_mark(ui, cx, base):
    """A small crown of ice with a gold band, after the season's logo."""
    ui.rect(cx - 6, base - 3, cx + 7, base, DARK)
    ui.rect(cx - 5, base - 2, cx + 6, base, K[2])
    ui.hline(cx - 5, cx + 6, base - 2, K[0])
    pts = [(cx - 6, base - 3), (cx - 7, base - 10), (cx - 3, base - 6), (cx, base - 12), (cx + 3, base - 6), (cx + 7, base - 10), (cx + 6, base - 3)]
    ui.poly([(px_ - 0, py_ - 0) for px_, py_ in pts], DARK)
    inner = [(cx - 5, base - 3), (cx - 6, base - 8), (cx - 3, base - 5), (cx, base - 10), (cx + 3, base - 5), (cx + 6, base - 8), (cx + 5, base - 3)]
    ui.poly(inner, ICE[3])
    ui.poly([(cx - 1, base - 3), (cx, base - 9), (cx + 2, base - 3)], ICE[1])
    ui.px(cx - 5, base - 7, ICE[0])
    ui.px(cx, base - 9, ICE[0])
    for gx in (cx - 3, cx + 1, cx + 4):
        ui.px(gx, base - 2, STAGE[4] if gx == cx + 1 else STAGE[2])


def rail(sc, f, ui, g, lang, hover):
    ix0, ix1, iy1 = g['ix0'], g['ix1'], g['iy1']
    ry = iy1 - RAIL_H
    ui.blit(Wk.beam(ix1 - ix0, RAIL_H), ix0, ry)
    ui.hline(ix0, ix1, ry, K[3])
    ui.hline(ix0, ix1, ry + 1, K[1])
    BH.ways_out(ui, f, ix0 + 6, ix1 - 6, ry + 5, lang, hover=hover, icons_only=g.get('compact'))


def on_wood(ui, f, s, x, y, c=None):
    return ui.text(f, s, x, y, c or LIGHT_TXT, shadow=True)


# ---- goals: the gauges on their pipe, the delivery note ------------------------------------------

def goals(sc, f, ui, g, lang, t=0):
    de = lang == 'de'
    ix0, ix1, cy0, cy1 = g['ix0'], g['ix1'], g['cy0'], g['cy1']
    n = len(D.STAGES)
    small = g.get('compact')
    span = (ix1 - ix0 - 20) / n
    gy = cy0 + (26 if not small else 22)
    r = 13 if not small else 11
    pct = D.stage2_percent()
    # the pipe that joins the five gauges
    px0, px1 = ix0 + 4, ix1 - 4
    ui.rect(px0, gy - 2, px1, gy + 3, DARK)
    ui.rect(px0, gy - 1, px1, gy + 2, K[3])
    ui.hline(px0, px1, gy - 1, K[1])
    ui.hline(px0, px1, gy + 1, K[4])
    for i, st in enumerate(D.STAGES):
        cx = int(ix0 + 10 + span * (i + 0.5))
        state = st['state']
        frozen = state == 'locked'
        if frozen:
            # the pipe is iced over where the works have not reached yet
            seg0, seg1 = int(cx - span / 2), int(cx + span / 2)
            ui.rect(seg0, gy - 1, seg1, gy + 2, mix(K[3], ICE[2], 0.6))
            ui.hline(seg0, seg1, gy - 1, ICE[1])
            # each frozen stretch takes its own part of the icicle strip
            iw = min(256, seg1 - seg0 - 6)
            u = (i * 53) % max(1, 256 - iw)
            ui.blit(Wk.icicle_strip(256, 5).crop(u, 0, u + iw, 10), seg0 + 3, gy + 3)
        # the flange the gauge sits on
        ui.rect(cx - 6, gy - 4, cx + 7, gy + 5, DARK)
        ui.rect(cx - 5, gy - 3, cx + 6, gy + 4, K[4] if not frozen else IRON[3])
        gp = Wk.gauge(r, frozen)
        if state == 'running':
            hl = Wk.halo(r + 8, GLOW[2], 60)
            ui.blit(hl, cx - hl.w // 2, gy - 4 - hl.h // 2)
        ui.blit(gp, cx - gp.w // 2, gy - gp.h // 2 - 4)
        hub_y = gy - 4 + (1 if gp.h % 2 else 0) - 1
        frac = 1.0 if state == 'done' else (pct / 100.0 + 0.012 * np.sin(t * 1.7) if state == 'running' else 0.0)
        Wk.needle(ui, cx, gy - 4, r, frac, RED[1] if not frozen else IRON[3])
        if frozen:
            # a crust of snow on top of the bezel
            ui.blit(Wk.snow_heap(18, seed=i, hmax=3), cx - 9, gy - 4 - r - 4)
        if state == 'running':
            cg = Wk.cog(6, 8, phase=(abs(t) % 8) / 8.0)
            ui.blit(cg, cx + 9, gy - 4 - r - 4)
            for k in range(2 if t >= 0 else 0):
                age = ((t / 12.0) + k / 2.0) % 1.0
                pf = Wk.puff(age * 0.85, seed=k)
                ui.blit(pf, cx - 16 - int(age * 3), gy - 4 - r - 15 - int(age * 5))
            # the valve the steam comes out of
            ui.rect(cx - 9, gy - 4 - r - 1, cx - 5, gy - 4 - r + 3, K[4])
            ui.rect(cx - 10, gy - 4 - r - 2, cx - 4, gy - 4 - r, K[2])
        # its name plate and state
        nm = st['name'][lang]
        pw = int(span) - 8
        py = gy + r + 2
        if not small:
            ui.nine(Wk.enamel(24, 14), cx - pw // 2, py, pw, 14, 4)
            ui.text(f, f.fit(nm, pw - 8), cx - min(f.width(nm), pw - 8) // 2, py + 3, INK if not frozen else INK_FADE)
        else:
            on_wood(ui, f, f.fit(nm, int(span) - 2), cx - min(f.width(nm), int(span) - 2) // 2, py + 3, ENAMEL[0] if not frozen else ICE[3])
        lab = {'done': ('geschafft', 'done'), 'running': ('läuft, %d %%' % pct, 'running, %d %%' % pct), 'locked': ('gesperrt', 'locked')}[state][0 if de else 1]
        col = {'done': hexc('#9ee07f'), 'running': GLOW[1], 'locked': ICE[2]}[state]
        if small:
            lab = {'done': ('geschafft', 'done'), 'running': ('%d %%' % pct, '%d %%' % pct), 'locked': ('gesperrt', 'locked')}[state][0 if de else 1]
        lw = f.width(lab) + 12
        lx = cx - lw // 2
        ui.blit(Wk.lamp({'done': 'green', 'running': 'amber', 'locked': 'off'}[state]), lx, py + 16 - (2 if small else 0))
        on_wood(ui, f, lab, lx + 12, py + 17 - (2 if small else 0), col)
    # the delivery note pinned under the gauges
    ny0 = gy + r + (34 if not small else 30)
    nx0, nx1, ny1 = ix0 + 8, ix1 - 8, cy1 - (6 if not small else 4)
    ui.nine(Wk.sheet(), nx0, ny0, nx1 - nx0, ny1 - ny0, 6)
    for tx in (nx0 + 4, nx1 - 12):
        ui.blit(Wk.tack(), tx, ny0 + 3)
    if small:
        end = V.clipped(sc, ui, (nx0 + 2, ny0 + 2, nx1 - 4, ny1 - 4), lambda s2, u2: note(s2, f, u2, nx0, ny0, nx1, ny1, lang, True))
        V.scroll_mark(ui, nx1 - 8, ny0 + 6, ny1 - 6, (ny1 - ny0 - 8) / (end - ny0))
        return
    note(sc, f, ui, nx0, ny0, nx1, ny1, lang, False)


def note(sc, f, ui, nx0, ny0, nx1, ny1, lang, small):
    """The delivery note's writing: the stage, what it needs by pillar, the player's own part."""
    de = lang == 'de'
    st = D.STAGES[1]
    x, right = nx0 + 14, nx1 - 14
    y = ny0 + 7
    head = ('Lieferschein  Stufe 2: %s' if de else 'Delivery note  Stage 2: %s') if not small else ('Stufe 2: %s' if de else 'Stage 2: %s')
    ui.text(f, f.fit(head % st['title'][lang], right - x), x, y, INK_RED, bold=True)
    mine = ('Deine Gaben: %d Punkte, Platz %d von %d' if de else 'Your gifts: %d points, place %d of %d') % (D.MY_POINTS, D.MY_PLACE, D.HANDS)
    y += 11
    if not small:
        ui.text(f, f.fit(st['desc'][lang], right - x), x, y, INK2)
        y += 13
    else:
        y += 2
    colw = (right - x - 14) // 2
    end = y
    for ci, pillar in enumerate(('tech', 'magic')):
        cx0 = x + ci * (colw + 14)
        cx1 = cx0 + colw
        yy = y
        pn = D.PILLARS[pillar][lang]
        ui.text(f, pn, cx0, yy, INK_FADE)
        V.flourish(ui, cx0 + f.width(pn) + 4, yy + 1, cx1)
        yy += 12
        for p, item, names, have, need, w in D.STAGE2:
            if p != pillar:
                continue
            V.item_or_sign(sc, ui, item, cx0, yy)
            full = have >= need
            count = '%s / %s' % (V.fmt(have), V.fmt(need))
            cw = f.width(count)
            lx = cx0 + 22
            wt = 'x%d' % w if w > 1 else ''
            shown = f.fit(names[lang], cx1 - lx - cw - 6 - (f.width(wt) + 3 if wt else 0))
            ui.text(f, shown, lx, yy, INK)
            if wt:
                ui.text(f, wt, lx + f.width(shown) + 3, yy, hexc('#a8701f'))
            ui.text(f, count, cx1 - cw, yy, INK_GREEN if full else INK)
            V.ink_bar(ui, lx, yy + 10, cx1, have / need, WASH_GREEN if full else WASH_BRASS)
            yy += 21
        end = max(end, yy)
    if small:
        return end + 6
    ui.text(f, mine, right - f.width(mine), ny1 - 14, INK2)
    ui.blit(sources.head('ari', 8), right - f.width(mine) - 12, ny1 - 15)
    return ny1


# ---- ranking: the rack of punch cards ----------------------------------------------------------------

def ranks(sc, f, ui, g, lang):
    de = lang == 'de'
    ix0, ix1, cy0, cy1 = g['ix0'], g['ix1'], g['cy0'], g['cy1']
    # the player's own card, large, on the left
    cx0, cy_0, cw, ch = ix0 + 8, cy0 + 8, 150, cy1 - cy0 - 16
    ui.nine(Wk.card(48, 24, RED[1]), cx0, cy_0, cw, ch, 5)
    ui.rect(cx0 + 1, cy_0 + 1, cx0 + cw - 3, cy_0 + 14, RED[1])
    ui.hline(cx0 + 1, cx0 + cw - 3, cy_0 + 1, RED[0])
    ui.text(f, 'Deine Karte' if de else 'Your card', cx0 + 6, cy_0 + 4, CREAM, shadow=True)
    x, right = cx0 + 7, cx0 + cw - 9
    y = cy_0 + 20
    ui.rect(x, y, x + 20, y + 20, PAPER[3])
    ui.blit(sources.head('ari', 16), x + 2, y + 2)
    ui.text(f, D.ME, x + 26, y + 2, INK, bold=True)
    ui.text(f, ('%d Punkte' if de else '%d points') % D.MY_POINTS, x + 26, y + 12, INK2)
    y += 26
    ui.text(f, ('Platz %d von %d' if de else 'Place %d of %d') % (D.MY_PLACE, D.HANDS), x, y, INK)
    y += 11
    share = D.MY_POINTS * 100 // sum(min(h, n) * w for _, _, _, h, n, w in D.STAGE2)
    ui.text(f, ('Anteil: %d %% des Obelisken' if de else 'Share: %d %% of the obelisk') % share, x, y, INK2)
    y += 15
    ui.text(f, 'Tagesgabe' if de else 'Daily gift', x, y, INK_FADE)
    y += 11
    # seven day fields; a punched hole for every day in a row
    for k in range(7):
        bx = x + k * 19
        ui.frame(bx, y, bx + 17, y + 13, INK_FADE)
        s = str(k + 1)
        ui.text(f, s, bx + 9 - f.width(s) // 2, y + 3, PAPER[3] if k < D.STREAK else INK_FADE)
        if k < D.STREAK:
            ui.disc(bx + 8, y + 6, 3.6, mix(WOOD[4], DARK, 0.3))
    y += 18
    ui.text(f, ('%d Tage in Folge' if de else '%d days in a row') % D.STREAK, x, y, INK2)
    # the first of each pillar, on brass plaques under the card's text
    y = cy_0 + ch - 44
    ui.hline(x, right, y - 4, PAPER[3])
    ui.text(f, 'Vorn in den Säulen' if de else 'First in the pillars', x, y, INK_FADE)
    y += 11
    for pillar, name, skin, pts in D.CHAMPIONS:
        ui.text(f, D.PILLARS[pillar][lang], x, y + 1, INK2)
        ui.blit(sources.head(skin, 8), x + 44, y)
        ps = V.fmt(pts)
        ui.text(f, f.fit(name, right - x - 60 - f.width(ps)), x + 56, y + 1, INK)
        ui.text(f, ps, right - f.width(ps), y + 1, INK)
        y += 11
    # the rack: ten cards in their pockets
    rx0, rx1 = cx0 + cw + 10, ix1 - 8
    ry0, ry1 = cy0 + 8, cy1 - 8
    ui.rect(rx0, ry0, rx1, ry1, DARK)
    ui.blit(Wk.plank_panel(rx1 - rx0 - 2, ry1 - ry0 - 2, seed=9), rx0 + 1, ry0 + 1)
    on_wood(ui, f, ('Die fleißigsten Hände: %s' if de else 'The most diligent hands: %s') % D.STAGES[1]['title'][lang], rx0 + 8, ry0 + 6, GLOW[1])
    y = ry0 + 20
    step = (ry1 - 6 - y) // 10
    for i, (name, skin, pts) in enumerate(D.TOP):
        mine = name == D.ME
        cx_ = rx0 + 8 + (6 if mine else 0)
        cwid = rx1 - rx0 - 16
        ui.nine(Wk.card(48, 24, [hexc('#c79a2e'), hexc('#a7a9b4'), hexc('#b06a3a')][i] if i < 3 else (INK_BLUE if mine else hexc('#7a6a58'))), cx_, y, cwid, step + 1, 5)
        if mine:
            ui.rect(cx_ + 1, y + 3, cx_ + cwid - 3, y + step - 1, mix(PAPER[0], GLOW[1], 0.45))
        rank = str(i + 1)
        ui.text(f, rank, cx_ + 16 - f.width(rank), y + 4, INK_RED if i < 3 else INK2, bold=i < 3)
        ui.blit(sources.head(skin, 8), cx_ + 21, y + 4)
        ui.text(f, name, cx_ + 33, y + 4, INK, bold=mine)
        ps = V.fmt(pts)
        ui.text(f, ps, cx_ + cwid - 8 - f.width(ps), y + 4, INK_RED if i == 0 else INK)
        # a thin gauge of how far behind the first
        bx0, bx1 = cx_ + 120, cx_ + cwid - 48
        frac = pts / D.TOP[0][2]
        ui.rect(bx0, y + 7, bx1, y + 10, PAPER[3])
        ui.rect(bx0, y + 7, bx0 + int((bx1 - bx0) * frac), y + 10, WASH_BRASS[1] if not mine else hexc('#6f9fd0'))
        # the pocket of the rack holds the card's foot
        ui.rect(cx_ - 2, y + step - 3, cx_ + cwid + 2, y + step + 1, DARK)
        ui.rect(cx_ - 1, y + step - 2, cx_ + cwid + 1, y + step, K[3])
        ui.hline(cx_ - 1, cx_ + cwid + 1, y + step - 2, K[1])
        if i < 3:
            ui.blit(Wk.card_holder(['gold', 'silver', 'bronze'][i]), cx_ + cwid // 2 - 5, y + step - 4)
        y += step


# ---- options: the switch board -----------------------------------------------------------------------

def options(sc, f, ui, g, lang):
    """The switch board: six modules of one size, each an enamel plate with its control on it."""
    de = lang == 'de'
    ix0, ix1, cy0, cy1 = g['ix0'], g['ix1'], g['cy0'], g['cy1']
    gap = 8
    mw = (ix1 - ix0 - 3 * gap) // 2
    mh = 48
    mods = [
        ('lang', 'Sprache' if de else 'Language', 'Wechselt sofort.' if de else 'Changes at once.'),
        ('toggle', 'Leiste des Ziels' if de else 'The goal\'s bar', 'Der Balken oben im Bild.' if de else 'The bar at the top.', True),
        ('toggle', 'Sanftes Licht' if de else 'Softer light', 'Weniger Blitze beim Ritus.' if de else 'Fewer flashes at the rite.', False),
        ('toggle', 'Bewegtes Ladebild' if de else 'Moving loading picture', 'Aus, falls das Spiel hakt.' if de else 'Off if the game stutters.', True),
        ('toggle', 'Menümusik' if de else 'Menu music', 'Im Menü und beim Verbinden.' if de else 'In the menu and while joining.', True),
        ('clouds', 'Höhe der Wolken' if de else 'Cloud height', ''),
    ]
    for k, mod in enumerate(mods):
        r_, c_ = divmod(k, 2)
        x0 = ix0 + gap + c_ * (mw + gap)
        y0 = cy0 + gap + r_ * (mh + 5)
        kind, title, tip = mod[0], mod[1], mod[2]
        ui.nine(Wk.enamel(24, 14), x0, y0, mw, mh, 4)
        ctrl = 46 if kind != 'clouds' else 0
        if ctrl:
            # the control sits on a brass plate at the module's right end
            bx = x0 + mw - ctrl
            ui.rect(bx, y0 + 3, bx + 1, y0 + mh - 3, ENAMEL[2])
        ui.text(f, title, x0 + 7, y0 + 8, INK, bold=True)
        if kind == 'toggle':
            on = mod[3]
            ui.text(f, f.fit(tip, mw - ctrl - 12), x0 + 7, y0 + 21, INK2)
            word = ('An' if on else 'Aus') if de else ('On' if on else 'Off')
            ui.text(f, word, x0 + 7, y0 + 33, INK_GREEN if on else INK_FADE)
            tx = x0 + mw - ctrl + 8
            ui.blit(Wk.toggle(on), tx, y0 + 14)
            ui.blit(Wk.lamp('green' if on else 'off'), tx + 19, y0 + 19)
        elif kind == 'lang':
            ui.text(f, 'Deutsch' if de else 'English', x0 + 7, y0 + 21, INK_RED)
            ui.text(f, tip, x0 + 7, y0 + 33, INK2)
            kx = x0 + mw - ctrl + 15
            ui.blit(Wk.knob(-0.75 if de else 0.75), kx, y0 + 20)
            ui.text(f, 'DE', kx - 5, y0 + 8, INK if de else INK_FADE)
            ui.text(f, 'EN', kx + 11, y0 + 8, INK if not de else INK_FADE)
        else:
            marks = [192, 256, 320, 448, 608]
            sw = mw - 24
            sx, sy = x0 + 12, y0 + 23
            ui.blit(Wk.slider_slot(sw, 5), sx, sy)
            for mi, m in enumerate(marks):
                mx = sx + 2 + (sw - 5) * mi // 4
                s = str(m)
                ui.text(f, s, mx + 1 - f.width(s) // 2, sy + 11, INK_RED if m == 448 else INK2, bold=m == 448)
                if m == 448:
                    ui.blit(Wk.slider_knob(), mx - 3, sy - 2)
            note = 'Vanilla 192' if de else 'vanilla 192'
            ui.text(f, note, x0 + mw - 7 - f.width(note), y0 + 8, INK_FADE)
    # the game's own options
    by = cy1 - 26
    w1 = f.width('Spieloptionen' if de else 'Game options') + 32
    w2 = f.width('Tastenbelegung' if de else 'Key binds') + 32
    V.button(ui, f, 'Spieloptionen' if de else 'Game options', ix0 + gap, by, w1, 'plain', icon='cog')
    V.button(ui, f, 'Tastenbelegung' if de else 'Key binds', ix0 + gap + 4 + w1, by, w2, 'plain', icon='key')
    on_wood(ui, f, 'Was nur dein Spiel betrifft.' if de else 'What only your game is about.', ix0 + gap + w1 + w2 + 14, by + 5, ENAMEL[2])


# ---- help: the operating manual ------------------------------------------------------------------------

def help_page(sc, f, ui, g, lang):
    de = lang == 'de'
    ix0, ix1, cy0, cy1 = g['ix0'], g['ix1'], g['cy0'], g['cy1']
    nx0, nx1, ny0, ny1 = ix0 + 8, ix0 + 232, cy0 + 8, cy1 - 6
    ui.nine(Wk.sheet(), nx0, ny0, nx1 - nx0, ny1 - ny0, 6)
    for tx in (nx0 + 4, nx1 - 12):
        ui.blit(Wk.tack(), tx, ny0 + 3)
    x, right = nx0 + 12, nx1 - 12
    y = ny0 + 9
    ui.text(f, 'Betriebsanleitung' if de else 'Operating manual', x, y, INK_RED, bold=True)
    y += 11
    ui.text(f, 'So gibst du ab' if de else 'How to hand in', x, y, INK2)
    y += 14
    steps = [('Rechtsklick auf den Obelisken am Spawn, den Stapel in der Hand. Schleichen gibt alles Passende.',
              'Right click the obelisk at spawn, the stack in your hand. Sneaking hands in all that fits.'),
             ('Nur von Hand: kein Befehl, kein Knopf, keine Maschine gibt für dich ab.',
              'Only by hand: no command, no button, no machine hands in for you.'),
             ('/kw undo holt eine Gabe zehn Sekunden lang zurück.', '/kw undo takes a gift back for ten seconds.')]
    tw = right - x - 14
    for k, (sde, sen) in enumerate(steps):
        ui.disc(x + 4, y + 4, 5.2, K[3])
        ui.disc(x + 4, y + 4, 4.2, K[2])
        n = str(k + 1)
        ui.text(f, n, x + 5 - f.width(n) // 2, y + 1, ENGRAVE)
        y = V.wrap(ui, f, sde if de else sen, x + 14, y, tw, INK) + 5
    sy = ny1 - 58
    BH.obelisk_sketch(ui, right - 30, sy, 44)
    sc.item('create:brass_ingot', right - 96, sy + 22)
    for k in range(9):
        t = k / 8.0
        ui.px(int(right - 76 + t * 32), int(sy + 22 - np.sin(t * np.pi) * 14 + t * 4), INK_FADE)
    ui.text(f, 'Rechtsklick' if de else 'Right click', right - 110, sy + 42, INK2)
    # the tickets: one per command, to click
    tx0, tx1 = nx1 + 10, ix1 - 8
    on_wood(ui, f, 'Befehle' if de else 'Commands', tx0, cy0 + 8, GLOW[1])
    hint = 'Klick: in den Chat' if de else 'click: into the chat'
    on_wood(ui, f, f.fit(hint, tx1 - tx0 - 50), tx1 - min(f.width(hint), tx1 - tx0 - 50), cy0 + 8, ENAMEL[2])
    cmds = [('/kw goals', 'Was der Obelisk braucht', 'What the obelisk needs'),
            ('/kw top', 'Die fleißigsten Hände', 'The most diligent hands'),
            ('/kw undo', 'Holt die letzte Gabe zurück', 'Takes the last gift back'),
            ('/kw bar', 'Leiste des Ziels an oder aus', 'The goal\'s bar on or off'),
            ('/kw ignore <Name>', 'Chat eines Spielers aus', 'Hide a player\'s chat'),
            ('/kw menu', 'Deine Whitelist', 'Your whitelist'),
            ('/kw help', 'Alle Befehle im Chat', 'Every command in the chat')]
    y = cy0 + 21
    step = (cy1 - 6 - y) // len(cmds)
    for k, (c, dde, den) in enumerate(cmds):
        hov = k == 1
        ticket(ui, tx0, y, tx1 - tx0, step - 2, hov)
        ui.text(f, c, tx0 + 9, y + 2, INK_RED)
        d = dde if de else den
        ui.text(f, f.fit(d, tx1 - tx0 - 18), tx0 + 9, y + 12, INK2)
        y += step


def ticket(ui, x, y, w, h, hover=False):
    """A ticket of thin card: cream, a perforated left end, its shadow on the wood."""
    ui.rect(x + 2, y + 2, x + w + 1, y + h + 1, (10, 6, 4, 110))
    base = PAPER[0] if not hover else mix(PAPER[0], GLOW[1], 0.5)
    ui.rect(x, y, x + w, y + h, PAPER[4])
    ui.rect(x + 1, y + 1, x + w - 1, y + h - 1, base)
    for yy in range(y + 1, y + h - 1, 2):
        ui.px(x + 4, yy, PAPER[3])
    ui.px(x, y, (0, 0, 0, 0))
    ui.px(x + w - 1, y, (0, 0, 0, 0))
    ui.px(x, y + h - 1, (0, 0, 0, 0))
    ui.px(x + w - 1, y + h - 1, (0, 0, 0, 0))
