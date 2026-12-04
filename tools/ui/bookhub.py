"""Direction B: the Kronwerke menu as one book. Its chapters are tabs on the top edge (goals,
ranking, journal, options, help); the journal is one of them, the same spread as on its own.
The ways out of the menu hang under the book as the pack's brass plates, the same objects as
the buttons of the pause screen.

Every page is ink on paper. Goals: the five works as a path of seals down the left page, the
running one with its progress drawn as a ring, the locked ones only pencilled; the stage's
items on the right page, grouped by pillar. Ranking: the player's own page on the left with
the daily streak as tally marks, the ledger of the most diligent hands on the right. Options:
ink boxes and a scale. Help: how giving works, the commands to click.
"""
import numpy as np

import book as B
import bookview as V
import data as D
import sources
from kit import Pix, mix, hexc
from pal import PAPER, INK, INK2, INK_FADE, INK_RED, INK_GREEN, INK_BLUE, LEATHER, WASH_BRASS, WASH_GREEN, STAGE, CREAM, BRASS, SNOW

CHAPTERS = [('goals', 'obelisk', ('Ziele', 'Goals'), ('#4b7a8c', '#386070', '#284652')),
            ('ranks', 'crown', ('Rangliste', 'Ranking'), ('#9a7a3a', '#7a5f2b', '#57431e')),
            ('journal', 'quill', ('Tagebuch', 'Journal'), ('#6a7f4a', '#536539', '#3b4829')),
            ('options', 'cog', ('Optionen', 'Options'), ('#6e5a8e', '#56466f', '#3e3251')),
            ('help', 'help', ('Hilfe', 'Help'), ('#8e4a4a', '#703939', '#512828'))]
BOOK_W, BOOK_H = 452, 262


def chapter_tabs(f, active, lang):
    """The layer callbacks for draw_book that put the chapter tabs on the top edge."""
    i = 0 if lang == 'de' else 1
    spans = []

    def layout(px0):
        x = px0 + 8
        out = []
        for key, icon, names, tint in CHAPTERS:
            w = f.width(names[i]) + 26
            out.append((key, icon, names[i], tint, x, w))
            x += w + 2
        return out

    def under(ui, g, mode):
        if mode != 'board':
            return
        px0, py0, px1, py1 = g
        top = py0 - 21
        # the snow lies on the cover's top edge; the tabs stand in it
        ui.blit(B.snow_cap(px1 - px0 + 10, seed=7), px0 - 5, py0 - 11)
        for key, icon, name, tint, x, w in layout(px0):
            spans.append((key, x, w))
            if key == active:
                continue
            t = B.top_tab(w, False, tint, h=23)
            ui.blit(t, x, top + 2)
            ui.blit(B.snow_cap(w - 6, seed=x), x + 3, top - 1)
            col = BRASS[1]
            gl = B.glyph(icon, col)
            ui.blit(gl, x + 6, top + 6)
            ui.text(f, name, x + 18, top + 7, col, shadow=True)

    def over(ui, g):
        px0, py0, px1, py1 = g
        top = py0 - 21
        for key, icon, name, tint, x, w in layout(px0):
            if key != active:
                continue
            t = B.top_tab(w, True, None, h=23)
            ui.blit(t, x, top)
            # the open chapter's tab is part of its page
            ui.rect(x + 1, py0 - 1, x + w - 1, py0 + 2, PAPER[1])
            gl = B.glyph(icon, INK_RED)
            ui.blit(gl, x + 6, top + 4)
            ui.text(f, name, x + 18, top + 5, INK)
            ui.blit(B.snow_cap(w - 6, seed=x), x + 3, top - 3)
    return under, over


WAYS = [('book', ('Questbuch', 'Quest book')), ('map', ('Karte', 'Map')), ('chat', ('Discord', 'Discord')), ('globe', ('Website', 'Website'))]
WAYS_TEAM = [('head', ('Whitelist', 'Whitelist')), ('shield', ('Admin', 'Admin'))]


def ways_out(ui, f, x0, x1, y, lang, team=True, hover=None, icons_only=False):
    """The ways out of the menu as a row of the pack's plates; the team's on the right. Where the
    window is small they keep only their signs (the pause screen does the same), and say their
    name when the mouse is on them."""
    i = 0 if lang == 'de' else 1
    x = x0
    for icon, names in WAYS:
        w = f.width(names[i]) + 30 if not icons_only else 22
        V.button(ui, f, names[i] if not icons_only else '', x, y, w, 'plain', hover == icon, icon=icon)
        x += w + 4
    if team:
        x = x1
        for icon, names in reversed(WAYS_TEAM):
            w = f.width(names[i]) + 30 if not icons_only else 22
            x -= w
            V.button(ui, f, names[i] if not icons_only else '', x, y, w, 'plain', hover == icon, icon=icon)
            x -= 4


def hub_book(sc, f, active, lang, gw=640, gh=360, hover=None, journal=None):
    """The whole screen of direction B at one chapter. Returns the book's geometry."""
    ui = sc.ui
    W, H = BOOK_W, BOOK_H
    x = (gw - W - 14) // 2
    y = (gh - (H + 16 + 26)) // 2 + 16
    under, over = chapter_tabs(f, active, lang)
    tabs = (D.KNOWN, journal[0], y + 18) if active == 'journal' else None
    bk = V.draw_book(ui, x, y, W, H, tabs=tabs, under=under, over=over, ribbon=17)
    ways_out(ui, f, x + 4, x + W - 4, y + H + 7, lang, hover=hover)
    page = {'goals': goals, 'ranks': ranks, 'options': options, 'help': help_pages}.get(active)
    if page:
        page(sc, f, ui, bk, lang)
    elif active == 'journal':
        V.journal_spread(sc, f, ui, bk, journal[0], journal[1], lang)
    return bk


# ---- goals ---------------------------------------------------------------------------------------

def seal_medallion(ui, cx, cy, i, state, frac):
    """A stage's seal on the path: filled in its colour when done, a ring of progress while it runs, pencilled while locked."""
    col = STAGE[i]
    if state == 'done':
        ui.disc(cx, cy, 9.4, INK2)
        ui.disc(cx, cy, 8.2, col)
        ui.disc(cx - 1, cy - 1, 5.5, mix(col, (255, 255, 255, 255), 0.35))
        ui.disc(cx, cy, 5.2, col)
        g = B.glyph('tick', INK)
        ui.blit(g, cx - 4, cy - 3)
    elif state == 'running':
        xx, yy = ui.grid()
        d = np.hypot(xx - cx, yy - cy)
        ang = (np.arctan2(xx - cx, -(yy - cy)) % (2 * np.pi)) / (2 * np.pi)
        ring = (d <= 10.6) & (d > 7.4)
        ui.mask(ring, PAPER[3])
        ui.mask(ring & (ang <= frac), col)
        ui.mask(ring & (ang <= frac) & (d > 9.6), mix(col, INK, 0.35))
        ui.ring(cx, cy, 10.6, 11.6, INK2)
        ui.ring(cx, cy, 6.4, 7.4, INK2)
        ui.disc(cx, cy, 6.4, PAPER[0])
    else:
        xx, yy = ui.grid()
        d = np.hypot(xx - cx, yy - cy)
        ang = np.arctan2(yy - cy, xx - cx)
        dash = ((ang * 12 / np.pi) % 2) < 1.1
        ui.mask((d <= 9.6) & (d > 8.6) & dash, INK_FADE)
        g = B.glyph('lock', INK_FADE)
        ui.blit(g, cx - 4, cy - 4)


def goals(sc, f, ui, bk, lang):
    de = lang == 'de'
    x0, y0, x1, y1 = bk['left']
    x, right = x0 + 9, x1 - 12
    ui.text(f, 'Die fünf Werke' if de else 'The five works', x, y0 + 10, INK_RED, bold=True)
    V.flourish(ui, x, y0 + 21, right)
    pct = D.stage2_percent()
    row = 35
    sy = y0 + 32
    cx = x + 12
    for i, st in enumerate(D.STAGES):
        cy = sy + i * row + 11
        if i + 1 < len(D.STAGES):
            # the path to the next seal: inked where it has been walked, dotted ahead
            for yy in range(cy + 12, cy + row - 11):
                if st['state'] == 'done':
                    ui.px(cx, yy, INK2)
                elif yy % 3 == 0:
                    ui.px(cx, yy, INK_FADE)
        sel = st['state'] == 'running'
        if sel:
            ui.rect(cx + 15, cy - 11, right + 3, cy + 12, mix(PAPER[1], (246, 214, 120, 255), 0.45))
            ui.rect(cx + 14, cy - 11, cx + 15, cy + 12, INK_RED)
        seal_medallion(ui, cx, cy, i, st['state'], pct / 100.0)
        tx = cx + 19
        name = '%d  %s' % (i + 1, st['name'][lang])
        ui.text(f, name, tx, cy - 10, INK if st['state'] != 'locked' else INK_FADE, bold=sel)
        sub = st['title'][lang]
        ui.text(f, f.fit(sub, right - tx), tx, cy, INK2 if st['state'] != 'locked' else INK_FADE)
        state = {'done': ('geschafft', 'done'), 'running': ('%d %%' % pct, '%d %%' % pct), 'locked': ('gesperrt', 'locked')}[st['state']][0 if de else 1]
        sc_col = INK_GREEN if st['state'] == 'done' else (INK_BLUE if sel else INK_FADE)
        ui.text(f, state, right - f.width(state), cy - 10, sc_col)
    # the player's own part, at the foot of the page
    fy = y1 - 26
    V.flourish(ui, x, fy - 6, right)
    ui.blit(sources.head('ari', 8), x, fy + 2)
    ui.text(f, 'Deine Gaben' if de else 'Your gifts', x + 12, fy + 2, INK_FADE)
    s = ('%s Punkte, Platz %d von %d' if de else '%s points, place %d of %d') % (V.fmt(D.MY_POINTS), D.MY_PLACE, D.HANDS)
    ui.text(f, s, x + 12, fy + 13, INK)

    # the right page: the running stage and what it needs
    x0, y0, x1, y1 = bk['right']
    x, right = x0 + 12, x1 - 9
    st = D.STAGES[1]
    ui.text(f, ('Stufe 2: %s' if de else 'Stage 2: %s') % st['title'][lang], x, y0 + 10, INK_RED, bold=True)
    V.flourish(ui, x, y0 + 21, right)
    y = V.wrap(ui, f, st['desc'][lang] + (' Abgegeben wird am Obelisken.' if de else ' Hand it in at the obelisk.'), x, y0 + 31, right - x, INK2)
    y += 4
    for pillar in ('tech', 'magic'):
        pn = D.PILLARS[pillar][lang]
        ui.text(f, pn, x, y, INK_FADE)
        V.flourish(ui, x + f.width(pn) + 4, y + 1, right)
        y += 12
        for p, item, names, have, need, w in D.STAGE2:
            if p != pillar:
                continue
            V.item_or_sign(sc, ui, item, x, y)
            full = have >= need
            count = '%s / %s' % (V.fmt(have), V.fmt(need))
            cw = f.width(count)
            nm = names[lang]
            lx = x + 24
            wtxt = 'x%d' % w if w > 1 else ''
            nw = right - lx - cw - 8 - (f.width(wtxt) + 4 if wtxt else 0)
            shown = f.fit(nm, nw)
            ui.text(f, shown, lx, y, INK)
            if wtxt:
                ui.text(f, wtxt, lx + f.width(shown) + 4, y, hexc('#a8701f'))
            ui.text(f, count, right - cw, y, INK_GREEN if full else INK)
            V.ink_bar(ui, lx, y + 10, right, have / need, WASH_GREEN if full else WASH_BRASS)
            y += 21
        y += 2


# ---- ranking -------------------------------------------------------------------------------------

def ranks(sc, f, ui, bk, lang):
    de = lang == 'de'
    x0, y0, x1, y1 = bk['left']
    x, right = x0 + 9, x1 - 12
    ui.text(f, 'Deine Seite' if de else 'Your page', x, y0 + 10, INK_RED, bold=True)
    V.flourish(ui, x, y0 + 21, right)
    # the player's head in a pencilled frame, name and points
    hy = y0 + 32
    ui.rect(x, hy, x + 22, hy + 22, PAPER[3])
    ui.rect(x + 1, hy + 1, x + 21, hy + 21, PAPER[0])
    ui.blit(sources.head('ari', 16), x + 3, hy + 3)
    ui.text(f, D.ME, x + 30, hy + 2, INK, bold=True)
    ui.text(f, ('%s Punkte' if de else '%s points') % V.fmt(D.MY_POINTS), x + 30, hy + 13, INK2)
    y = hy + 30
    ui.text(f, ('Platz %d von %d' if de else 'Place %d of %d') % (D.MY_PLACE, D.HANDS), x, y, INK)
    share = D.MY_POINTS * 100 // sum(min(h, n) * w for _, _, _, h, n, w in D.STAGE2)
    s = ('Dein Anteil: %d %% von allem im Obelisken' if de else 'Your share: %d %% of all in the obelisk') % share
    ui.text(f, f.fit(s, right - x), x, y + 11, INK)
    y += 26
    ui.text(f, 'Tagesgabe' if de else 'Daily gift', x, y, INK_FADE)
    y += 12
    # the streak as tally marks: four strokes, the fifth across them
    for k in range(D.STREAK):
        ui.vline(x + 2 + k * 3, y, y + 9, INK)
    ui.text(f, ('%d Tage in Folge' if de else '%d days in a row') % D.STREAK, x + 20, y + 1, INK2)
    y += 16
    y = V.wrap(ui, f, 'Punkte: Stück mal Gewicht, wie der Balken zählt. Die Tagesgabe zählt, wenn du jeden Tag etwas abgibst.' if de else
               'Points: pieces times weight, as the bar counts. The daily gift counts when you hand in something every day.', x, y, right - x, INK_FADE)
    # the first of every pillar
    y = y1 - 64
    V.flourish(ui, x, y - 6, right)
    ui.text(f, 'Vorn in den Säulen' if de else 'First in the pillars', x, y + 2, INK_FADE)
    y += 15
    for pillar, name, skin, pts in D.CHAMPIONS:
        ui.text(f, D.PILLARS[pillar][lang], x, y, INK2)
        ui.blit(sources.head(skin, 8), x + 46, y)
        ui.text(f, name, x + 58, y, INK)
        ps = V.fmt(pts)
        ui.text(f, ps, right - f.width(ps), y, INK)
        y += 13

    x0, y0, x1, y1 = bk['right']
    x, right = x0 + 12, x1 - 9
    ui.text(f, 'Die fleißigsten Hände' if de else 'The most diligent hands', x, y0 + 10, INK_RED, bold=True)
    ui.text(f, 'Das Messingwerk' if de else 'The Brass Works', x, y0 + 21, INK2)
    V.flourish(ui, x, y0 + 32, right)
    y = y0 + 42
    ledger_red = mix(INK_RED, PAPER[1], 0.55)
    ui.vline(x + 15, y - 3, y + 10 * 19 - 2, ledger_red)
    for i, (name, skin, pts) in enumerate(D.TOP):
        mine = name == D.ME
        if mine:
            ui.rect(x - 3, y - 3, right + 3, y + 13, mix(PAPER[1], (246, 214, 120, 255), 0.5))
        rank = str(i + 1)
        rc = (INK_RED if i < 3 else INK2)
        ui.text(f, rank, x + 12 - f.width(rank), y + 1, rc, bold=i < 3)
        ui.blit(sources.head(skin, 8), x + 20, y)
        ui.text(f, name, x + 32, y + 1, INK, bold=mine)
        ps = V.fmt(pts)
        pw = f.width(ps)
        # the dotted leader between name and points, as in a ledger
        lx0 = x + 32 + f.width(name, bold=mine) + 4
        for dx in range(lx0, right - pw - 4, 3):
            ui.px(dx, y + 7, INK_FADE)
        ui.text(f, ps, right - pw, y + 1, INK if i else INK_RED)
        ui.hline(x - 2, right + 2, y + 15, mix(PAPER[2], (150, 180, 210, 255), 0.3))
        y += 19


# ---- options -------------------------------------------------------------------------------------

def option(f, ui, x, y, right, title, tip, on, de):
    """An option: its name, a line about it, and an ink box with a tick on the right."""
    ui.text(f, title, x, y, INK)
    lines = f.split(tip, right - x - 22)
    for k, line in enumerate(lines[:3]):
        ui.text(f, line, x, y + 11 + k * 10, INK_FADE)
    bx = right - 10
    ui.rect(bx, y, bx + 11, y + 11, INK2)
    ui.rect(bx + 1, y + 1, bx + 10, y + 10, PAPER[0])
    if on:
        for px_, py_ in ((2, 5), (3, 6), (4, 7), (5, 6), (6, 5), (7, 4), (8, 3), (9, 2), (10, 1), (11, 0)):
            ui.rect(bx + px_, y + py_, bx + px_ + 1, y + py_ + 2, INK_GREEN)
    word = ('an' if on else 'aus') if de else ('on' if on else 'off')
    ui.text(f, word, bx - 4 - f.width(word), y + 2, INK_GREEN if on else INK_FADE)
    return y + 12 + 10 * min(3, len(lines)) + 8


def options(sc, f, ui, bk, lang):
    de = lang == 'de'
    x0, y0, x1, y1 = bk['left']
    x, right = x0 + 9, x1 - 12
    ui.text(f, 'Für dich' if de else 'For you', x, y0 + 10, INK_RED, bold=True)
    V.flourish(ui, x, y0 + 21, right)
    y = y0 + 31
    # the language: two words, the chosen one circled in ink
    ui.text(f, 'Sprache' if de else 'Language', x, y, INK)
    V.wrap(ui, f, 'Menüs, Hinweise, Quests. Wechselt sofort.' if de else 'Menus, hints, quests. Changes at once.', x, y + 15, right - x, INK_FADE)
    lx = x - 2
    for k, word in enumerate(('Deutsch', 'English')):
        wx = lx + k * 52
        chosen = (k == 0) == de
        wx = right - 100 + k * 54
        ui.text(f, word, wx + 4, y, INK if chosen else INK_FADE)
        if chosen:
            ww = f.width(word) + 8
            ui.hline(wx + 2, wx + ww - 1, y - 3, INK_RED)
            ui.hline(wx + 1, wx + ww, y + 10, INK_RED)
            ui.vline(wx, y - 1, y + 9, INK_RED)
            ui.vline(wx + ww, y - 2, y + 9, INK_RED)
            ui.px(wx + 1, y - 2, INK_RED)
    y += 46
    y = option(f, ui, x, y, right, 'Leiste des Ziels' if de else 'The goal\'s bar',
               'Der Balken oben am Bildschirm, der zeigt, wie weit die Stufe ist.' if de else 'The bar at the top of the screen that shows how far the stage is.', True, de)
    y = option(f, ui, x, y, right, 'Sanftes Licht' if de else 'Softer light',
               'Weniger Blitze, Wackeln und Flackern beim Ritus des Obelisken.' if de else 'Fewer flashes, less shaking and flicker at the obelisk\'s rite.', False, de)

    # the game's own options, at the foot of the page
    by = y1 - 48
    V.flourish(ui, x, by - 8, right)
    V.button(ui, f, 'Spieloptionen' if de else 'Game options', x, by, right - x, 'plain', icon='cog')
    V.button(ui, f, 'Tastenbelegung' if de else 'Key binds', x, by + 21, right - x, 'plain', icon='key')

    x0, y0, x1, y1 = bk['right']
    x, right = x0 + 12, x1 - 9
    ui.text(f, 'Die Welt' if de else 'The world', x, y0 + 10, INK_RED, bold=True)
    V.flourish(ui, x, y0 + 21, right)
    y = y0 + 31
    ui.text(f, 'Höhe der Wolken' if de else 'Cloud height', x, y, INK)
    ui.text(f, 'Vanilla: 192. Hier wird bis 608 gebaut.' if de else 'Vanilla: 192. Here people build up to 608.', x, y + 11, INK_FADE)
    # the scale: five marks, the chosen one inked in
    sy = y + 28
    marks = [192, 256, 320, 448, 608]
    sx0, sx1 = x + 6, right - 6
    ui.hline(sx0, sx1 + 1, sy + 4, INK2)
    for k, m in enumerate(marks):
        mx = sx0 + (sx1 - sx0) * k // (len(marks) - 1)
        chosen = m == 448
        ui.vline(mx, sy + 1, sy + 8, INK2)
        if chosen:
            ui.poly([(mx - 4, sy - 5), (mx + 4, sy - 5), (mx, sy + 1)], INK_RED)
        s = str(m)
        ui.text(f, s, mx - f.width(s) // 2 + 1, sy + 11, INK_RED if chosen else INK2, bold=chosen)
    y = sy + 30
    y = option(f, ui, x, y, right, 'Bewegtes Ladebild' if de else 'Moving loading picture',
               'Das Bild bewegt sich beim Betreten. Aus, falls das Spiel dabei hakt.' if de else 'The picture moves while you join. Off if the game stutters.', True, de)
    y = option(f, ui, x, y, right, 'Menümusik' if de else 'Menu music',
               'Kronwerkes ruhige Musik im Menü und beim Verbinden.' if de else 'Kronwerke\'s quiet music in the menu and while joining.', True, de)


# ---- help ----------------------------------------------------------------------------------------

def help_pages(sc, f, ui, bk, lang):
    de = lang == 'de'
    x0, y0, x1, y1 = bk['left']
    x, right = x0 + 9, x1 - 12
    ui.text(f, 'So gibst du ab' if de else 'How to hand in', x, y0 + 10, INK_RED, bold=True)
    V.flourish(ui, x, y0 + 21, right)
    y = y0 + 32
    steps = [('Rechtsklick auf den Obelisken am Spawn, mit dem Stapel in der Hand. Schleichen gibt alles Passende aus dem Inventar.',
              'Right click the obelisk at spawn with the stack in your hand. Sneaking hands in everything that fits.'),
             ('Nur von Hand: kein Befehl, kein Menüknopf und keine Maschine gibt für dich ab.',
              'Only by hand: no command, no menu button and no machine hands in for you.'),
             ('/kw undo holt eine Gabe zehn Sekunden lang zurück.', '/kw undo takes a gift back for ten seconds.')]
    for k, (sde, sen) in enumerate(steps):
        n = str(k + 1)
        ui.disc(x + 4, y + 4, 5.2, INK_RED)
        ui.text(f, n, x + 5 - f.width(n) // 2, y + 1, PAPER[0])
        y = V.wrap(ui, f, sde if de else sen, x + 14, y, right - x - 14, INK) + 6
    # an ink sketch: a stack flies from the hand into the obelisk
    sy = y + 4
    ox = (x + right) // 2 + 26
    obelisk_sketch(ui, ox, sy, 58)
    sc.item('create:brass_ingot', ox - 62, sy + 30)
    for k in range(9):
        t = k / 8.0
        ax = ox - 42 + t * 32
        ay = sy + 30 - np.sin(t * np.pi) * 16 + t * 4
        ui.px(int(ax), int(ay), INK_FADE)
    ui.text(f, 'Rechtsklick' if de else 'Right click', ox - 72, sy + 50, INK2)

    x0, y0, x1, y1 = bk['right']
    x, right = x0 + 12, x1 - 9
    ui.text(f, 'Befehle' if de else 'Commands', x, y0 + 10, INK_RED, bold=True)
    V.flourish(ui, x, y0 + 21, right)
    cmds = [('/kw goals', 'Was der Obelisk gerade braucht', 'What the obelisk needs now'),
            ('/kw top', 'Die fleißigsten Hände', 'The most diligent hands'),
            ('/kw undo', 'Holt die letzte Gabe zurück', 'Takes the last gift back'),
            ('/kw bar', 'Leiste des Ziels an oder aus', 'The goal\'s bar on or off'),
            ('/kw ignore <Name>', 'Chat eines Spielers ausblenden', 'Hide a player\'s chat'),
            ('/kw menu', 'Deine Whitelist', 'Your whitelist'),
            ('/kw help', 'Alle Befehle im Chat', 'Every command in the chat')]
    note = 'Ein Klick setzt ihn in den Chat.' if de else 'A click puts it into the chat.'
    ui.blit(B.glyph('hand', INK_FADE), x, y1 - 20)
    ui.text(f, f.fit(note, right - x - 12), x + 12, y1 - 19, INK_FADE)
    y = y0 + 31
    for k, (c, dde, den) in enumerate(cmds):
        if k == 1:
            ui.rect(x - 3, y - 2, right + 3, y + 20, mix(PAPER[1], (246, 214, 120, 255), 0.45))
        ui.text(f, c, x, y, INK_RED)
        ui.text(f, f.fit(dde if de else den, right - x - 6), x + 6, y + 10, INK2)
        y += 24


def obelisk_sketch(ui, ox, top, hgt):
    """The obelisk at spawn as an ink drawing with a wash: stone, brass cap, glowing runes, its plinth."""
    from pal import BRASS as K
    stone = hexc('#cfc9d6')
    base = top + hgt
    ui.poly([(ox - 7, base), (ox - 5, top + 9), (ox, top), (ox + 5, top + 9), (ox + 7, base)], INK2)
    ui.poly([(ox - 6, base - 1), (ox - 4, top + 10), (ox, top + 3), (ox + 4, top + 10), (ox + 6, base - 1)], stone)
    ui.poly([(ox + 1, base - 1), (ox + 1, top + 4), (ox + 4, top + 10), (ox + 6, base - 1)], mix(stone, INK, 0.12))
    ui.poly([(ox - 4, top + 9), (ox, top + 1), (ox + 4, top + 9)], K[2])
    ui.poly([(ox, top + 2), (ox + 3, top + 8), (ox, top + 8)], K[3])
    ui.hline(ox - 4, ox + 5, top + 9, INK2)
    for i, yy in enumerate(range(top + 14, base - 6, 6)):
        pat = ((0, 0), (1, 0), (-1, 1), (0, 2), (1, 3)) if i % 2 == 0 else ((-1, 0), (0, 0), (1, 1), (0, 2), (-1, 3))
        for dx, dy in pat:
            ui.px(ox + dx, yy + dy, INK_RED)
    ui.rect(ox - 10, base, ox + 11, base + 3, INK2)
    ui.rect(ox - 9, base + 1, ox + 10, base + 2, PAPER[2])
    ui.rect(ox - 13, base + 3, ox + 14, base + 6, INK2)
    ui.rect(ox - 12, base + 4, ox + 13, base + 5, PAPER[3])
    for k, (dx, dy) in enumerate(((-9, -2), (8, 1), (-6, -9), (10, -6), (0, -6))):
        ui.px(ox + dx, top + dy, INK_RED if k % 2 else INK_FADE)
