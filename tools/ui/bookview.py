"""The book put together from its sprites, and the journal's pages drawn into it.

draw_book lays the cover, the pages, the stack of pages, the fold, the headbands and the
ribbon, the way the screen would: nine-slices and tiled strips, nothing drawn by hand per
size. The register tabs of the fore edge lie between the cover and the pages; the chosen one
lies on top, so it reads as the tab of the open page.

The journal's spread: on the left page the villager (the figure cut from its texture, its
name, its quests as a list with ink boxes, what it can open for the player), on the right page
the chosen quest (title with its state, text, tasks with items and bars, rewards, the button
to follow it).
"""
import numpy as np

import book as B
import crown as Crown
import data as D
import sources
from kit import Pix, mix
from pal import PAPER, INK, INK2, INK_FADE, INK_RED, INK_GREEN, INK_BLUE, LEATHER, WASH_BRASS, WASH_GREEN, WASH_BLUE, CREAM, BRASS, RED

L = LEATHER
TAB_W, TAB_STEP = 36, 28


def flip(p):
    q = Pix(1, 1)
    q.a = p.a[:, ::-1].copy()
    return q


def draw_book(ui, x, y, w, h, tabs=None, ribbon=True, under=None, over=None, close=True):
    """The open book with its corner at x, y. tabs: (kinds, chosen, first y). Returns the pages' rectangles."""
    ui.blit(B.shadow(w + (12 if tabs else 0), h), x + 3, y + 4)
    px0, py0, px1, py1 = x + 10, y + 8, x + w - 10, y + h - 9
    if under:
        # what sticks out of the page block (chapter tabs) lies on the cover's board, under the pages
        under(ui, (px0, py0, px1, py1), 'behind')
    ui.nine(B.cover(), x, y, w, h, 13)
    if under:
        under(ui, (px0, py0, px1, py1), 'board')
    else:
        ui.blit(B.snow_cap(w - 30, seed=w), x + 15, y - 3)
    spine = (px0 + px1) // 2
    chosen_tab = None
    if tabs:
        kinds, chosen, ty0 = tabs
        step = min(TAB_STEP, (py1 - py0 - 24) // max(1, len(kinds)))
        for i, k in enumerate(kinds):
            ty = ty0 + i * step
            if k == chosen:
                chosen_tab = (k, ty)
                continue
            t = B.fore_tab(k, False, TAB_W)
            ui.blit(t, px1 - 6, ty)
            ui.blit(sources.face(k, 18, 18, up=2), px1 - 6 + t.w - 23, ty + 3)
    # the pages throw a little shadow onto the leather to their right and below
    ui.rect(px0 + 1, py1, px1 + 1, py1 + 1, L[4])
    ui.rect(px1, py0 + 1, px1 + 1, py1, L[4])
    ui.tile(B.paper_tile(), px0, py0, px1, py1)
    edge = B.page_edge()
    ui.tile(edge, px0, py0 + 1, px0 + 5, py1)
    ui.tile(flip(edge), px1 - 5, py0 + 1, px1, py1)
    ui.tile(B.page_bottom(), px0 + 5, py1 - 4, px1 - 5, py1)
    for cx, d in ((px0, 1), (px1 - 1, -1)):
        ui.px(cx, py1 - 1, L[4])
        ui.px(cx + d, py1 - 1, PAPER[5])
    ui.hline(px0, px1, py0, PAPER[3])
    g = B.gutter(h=32)
    ui.tile(g, spine - g.w, py0 + 1, spine, py1 - 4)
    ui.tile(flip(g), spine, py0 + 1, spine + g.w, py1 - 4)
    # the stack below dips into the fold too
    for dx in range(-6, 6):
        k = 1 if abs(dx + 0.5) > 3 else 2
        ui.rect(spine + dx, py1 - 4, spine + dx + 1, py1 - 4 + k, PAPER[4])
    # near the fold the pages bend down, so their top edge sinks
    for dx in range(-7, 7):
        sink = 1 if abs(dx + 0.5) > 3.5 else 2
        ui.rect(spine + dx, py0, spine + dx + 1, py0 + sink, L[3])
        ui.px(spine + dx, py0 + sink, PAPER[3])
    ui.vline(spine - 1, py0 + 2, py1 - 2, PAPER[6])
    ui.vline(spine, py0 + 2, py1 - 2, PAPER[5])
    hb = B.headband(10)
    ui.blit(hb, spine - 5, py0 - 3)
    ui.blit(hb, spine - 5, py1 - 1)
    if chosen_tab:
        k, ty = chosen_tab
        t = B.fore_tab(k, True, TAB_W + 4)
        # the open page's tab: it comes out of the page itself, so the page's paper runs into it
        ui.blit(t.crop(5, 0, t.w, t.h), px1 - 1, ty)
        ui.rect(px1 - 6, ty + 1, px1 + 1, ty + t.h - 1, PAPER[1])
        ui.hline(px1 - 6, px1 + 1, ty, PAPER[3])
        ui.hline(px1 - 6, px1 + 1, ty + t.h - 1, PAPER[3])
        ui.blit(sources.face(k, 18, 18, up=2), px1 - 6 + t.w - 23, ty + 3)
    if over:
        over(ui, (px0, py0, px1, py1))
    if ribbon:
        ui.blit(B.ribbon(30 if ribbon is True else ribbon), spine + 3, py1 - 6)
    if close:
        # the close stud sits on the cover's top right corner guard
        ui.blit(B.stud_close(), x + w - 12, y - 1)
    return dict(left=(px0 + 5, py0, spine - 1, py1 - 4), right=(spine + 1, py0, px1 - 5, py1 - 4), spine=spine,
                block=(px0, py0, px1, py1), cover=(x, y, x + w, y + h))


def wrap(ui, f, s, x, y, w, c=INK, step=10):
    for line in f.split(s, w):
        ui.text(f, line, x, y, c)
        y += step
    return y


def ink_bar(ui, x0, y, x1, frac, wash, h=7):
    ui.nine(B.bar_frame(), x0, y, x1 - x0, h, 2)
    fill = int(round((x1 - x0 - 2) * max(0.0, min(1.0, frac))))
    if fill > 0:
        ui.tile(B.bar_fill(wash, h - 2), x0 + 1, y + 1, x0 + 1 + fill, y + h - 1)
        if fill < x1 - x0 - 2:
            ui.vline(x0 + 1 + fill, y + 1, y + h - 1, INK2)


def button(ui, f, label, x, y, w, kind='main', hover=False, h=18, icon=None):
    ui.nine(B.plate(48, h, kind, hover), x, y, w, h, 4)
    tw = f.width(label) + (12 if icon and label else 9 if icon else 0)
    col = CREAM if not hover else BRASS[0]
    tx = x + (w - tw) // 2 + (w % 2)
    if icon:
        g = B.glyph(icon, col)
        ui.blit(g, tx, y + (h - g.h) // 2)
        tx += 12
    if not label:
        return
    ui.text(f, label, tx, y + (h - 8) // 2, col, shadow=True)


def fmt(n):
    s = str(n)
    out = ''
    for i, ch in enumerate(s):
        if i > 0 and (len(s) - i) % 3 == 0:
            out += ' '
        out += ch
    return out


def flourish(ui, x0, y, x1):
    r = B.rule(64)
    ui.tile(r.crop(0, 0, 8, 5), x0, y, x1, y + 5)
    ui.blit(r.crop(24, 0, 40, 5), (x0 + x1) // 2 - 8, y)


def item_or_sign(sc, ui, icon, x, y):
    ui.blit(B.slot(), x, y)
    if ':' in icon:
        sc.item(icon, x + 1, y + 1)
    else:
        g = B.glyph(icon)
        ui.blit(g, x + 9 - g.w // 2, y + 9 - g.h // 2)


def task_row(sc, f, ui, x, y, right, label, have, need, icon, lang):
    """A task: its item (or sign) in a pencilled frame, its line and count, the bar under it."""
    done = have >= need
    item_or_sign(sc, ui, icon, x, y)
    if done:
        ui.blit(B.box('done'), x + 11, y - 2)
    count = '%s / %s' % (fmt(have), fmt(need)) if need > 1 else (('erledigt' if lang == 'de' else 'done') if done else ('offen' if lang == 'de' else 'open'))
    cw = f.width(count)
    lx = x + 24
    # a line that does not fit beside its count is broken, not cut, and the bar moves down with it
    ly = wrap(ui, f, label, lx, y, max(40, right - lx - cw - 6), INK2 if done else INK)
    ui.text(f, count, right - cw, y, INK_GREEN if done else (INK if need > 1 else INK_FADE))
    ink_bar(ui, lx, max(ly, y + 10), right, have / need, WASH_GREEN if done else WASH_BRASS)
    return max(ly, y + 10) + 12


# ---- the journal ------------------------------------------------------------------------------

def portrait(ui, kind, x, y, w, h):
    """The villager as a sketch pasted into the book: a frame of paper corners, a snowy ground in ink, the figure."""
    fig, _ = sources.figure(kind)
    ui.blit(portrait_back(w, h), x, y)
    clip = Pix(w - 4, h - 4)
    clip.blit(fig, (w - 4 - fig.w) // 2, h - 11 - fig.h)
    ui.blit(clip, x + 2, y + 2)
    ui.blit(portrait_corners(w, h), x - 1, y - 1)


def portrait_back(w, h):
    """The portrait's paper and backdrop: a pale winter sky band and two hills in ink, a few flakes, the figure's shadow."""
    p = Pix(w, h)
    p.rect(0, 0, w, h, PAPER[3])
    p.rect(1, 1, w - 1, h - 1, PAPER[0])
    p.rect(1, 1, w - 1, h * 2 // 3, mix(PAPER[0], (214, 228, 240, 255), 0.35))
    gy = h - 16
    for xx in range(1, w - 1):
        t = xx / w
        hill = int(round(gy - 6 - 5 * np.sin(t * 3.1 + 0.4)))
        p.rect(xx, hill, xx + 1, h - 1, PAPER[0])
        p.px(xx, hill, INK_FADE)
    for fx, fy in ((6, 8), (w - 9, 14), (12, 30), (w - 7, 40), (5, 52)):
        p.px(fx, fy, INK_FADE)
    # the figure stands on its little shadow
    p.rect(w // 2 - 11, h - 9, w // 2 + 11, h - 7, PAPER[2])
    return p


def portrait_corners(w, h):
    """The four paper corners that hold the portrait, over its edges and the figure; from one pixel outside it to two."""
    p = Pix(w + 3, h + 3)
    for cx, cy, pts in ((0, 0, ((0, 0), (5, 0), (0, 5))), (w + 2, 0, ((0, 0), (-5, 0), (0, 5))),
                        (0, h + 2, ((0, 0), (5, 0), (0, -5))), (w + 2, h + 2, ((0, 0), (-5, 0), (0, -5)))):
        p.poly([(cx + a, cy + b) for a, b in pts], PAPER[4])
    return p


def villager_page(sc, f, ui, rect, kind, quest_id, lang, compact=False):
    x0, y0, x1, y1 = rect
    x, right = x0 + 9, x1 - 12
    de = lang == 'de'
    names = D.VILLAGERS[kind]
    name = names[0] if de else names[1]
    quests = D.QUESTS[kind]
    if compact:
        return villager_small(sc, f, ui, rect, kind, quest_id, lang)
    pw, ph = 54, 98
    portrait(ui, kind, x, y0 + 10, pw, ph)
    tx = x + pw + 9
    ui.text(f, name, tx, y0 + 11, INK_RED, bold=True)
    running = sum(1 for q in quests if q['state'] != 'done')
    done = len(quests) - running
    yy = wrap(ui, f, ('%d laufend, %d abgeschlossen' if de else '%d running, %d finished') % (running, done), tx, y0 + 23, right - tx, INK2)
    # the quests, as a list beside the picture
    ly = yy + 6
    ui.text(f, 'Aufträge' if de else 'Quests', tx, ly, INK_FADE)
    ly += 12
    for q in quests:
        sel = q['id'] == quest_id
        if sel:
            ui.rect(tx - 3, ly - 2, right + 3, ly + 10, mix(PAPER[1], (246, 214, 120, 255), 0.5))
            ui.rect(tx - 4, ly - 2, tx - 3, ly + 10, INK_RED)
        state = q['state']
        ui.blit(B.box({'done': 'done', 'ready': 'ready'}.get(state, 'open')), tx, ly)
        followed = '%s/%s' % (kind, q['id']) == D.FOLLOWED
        tw = right - (tx + 13) - (12 if followed else 0)
        ui.text(f, f.fit(q['title'][lang], tw), tx + 13, ly + 1, INK_FADE if state == 'done' else INK)
        if followed:
            ui.blit(B.glyph('eye', INK_BLUE), right - 9, ly)
        ly += 13
    if kind in D.OFFERS:
        ui.blit(B.glyph('star', INK_RED), tx, ly)
        ui.text(f, f.fit('Hat eine Aufgabe für dich' if de else 'Has a task for you', right - tx - 13), tx + 13, ly + 1, INK_RED)
        ly += 13
    if not quests and kind not in D.OFFERS:
        ui.text(f, 'Noch keine.' if de else 'None yet.', tx + 2, ly + 1, INK_FADE)
    # what this villager can open for the player (the locks that name it in "from"); only the sorceress has one yet
    oy = y0 + 10 + ph + 10
    if kind != 'sorceress':
        oy = None
    if oy is not None:
        _opens(f, ui, x, oy, right, de)
    _foot(f, ui, x, y1, right, lang)


def villager_small(sc, f, ui, rect, kind, quest_id, lang):
    """The villager's page in a small window: the face in a pencilled frame, the list across the page."""
    x0, y0, x1, y1 = rect
    x, right = x0 + 9, x1 - 10
    de = lang == 'de'
    names = D.VILLAGERS[kind]
    quests = D.QUESTS[kind]
    ui.rect(x, y0 + 9, x + 24, y0 + 33, PAPER[3])
    ui.rect(x + 1, y0 + 10, x + 23, y0 + 32, PAPER[0])
    ui.blit(sources.face(kind, 20, 20, up=2), x + 2, y0 + 11)
    tx = x + 30
    ui.text(f, names[0] if de else names[1], tx, y0 + 11, INK_RED, bold=True)
    running = sum(1 for q in quests if q['state'] != 'done')
    ui.text(f, ('%d laufend, %d fertig' if de else '%d running, %d done') % (running, len(quests) - running), tx, y0 + 23, INK2)
    ly = y0 + 42
    ui.text(f, 'Aufträge' if de else 'Quests', x, ly, INK_FADE)
    ly += 12
    for q in quests:
        sel = q['id'] == quest_id
        if sel:
            ui.rect(x - 3, ly - 2, right + 3, ly + 10, mix(PAPER[1], (246, 214, 120, 255), 0.5))
            ui.rect(x - 4, ly - 2, x - 3, ly + 10, INK_RED)
        ui.blit(B.box({'done': 'done', 'ready': 'ready'}.get(q['state'], 'open')), x, ly)
        followed = '%s/%s' % (kind, q['id']) == D.FOLLOWED
        ui.text(f, f.fit(q['title'][lang], right - x - 13 - (12 if followed else 0)), x + 13, ly + 1, INK_FADE if q['state'] == 'done' else INK)
        if followed:
            ui.blit(B.glyph('eye', INK_BLUE), right - 9, ly)
        ly += 13
    if kind == 'sorceress':
        _opens(f, ui, x, ly + 6, right, de)
    _foot(f, ui, x, y1, right, lang)


def _opens(f, ui, x, oy, right, de):
    flourish(ui, x, oy, right)
    oy += 11
    ui.text(f, 'Öffnet dir' if de else 'Opens for you', x, oy, INK_FADE)
    oy += 12
    ui.blit(B.glyph('key', INK2), x, oy)
    ui.text(f, 'Eternal Starlight', x + 13, oy, INK, bold=False)
    oy += 11
    wrap(ui, f, 'Hilf ihr, dann öffnet sie dir den Weg.' if de else 'Help her and she opens the way.', x + 13, oy, right - x - 13, INK2)


def _foot(f, ui, x, y1, right, lang):
    """The foot of the left page: points, unlocks, lasting effects; on a narrow page one to a line."""
    de = lang == 'de'
    pts = D.POINTS[0]
    s0 = '%s: %d' % (pts[0][lang], pts[1])
    s1 = ('%d freigeschaltet' if de else '%d unlocked') % D.UNLOCKS
    s2 = ('%d dauerhaft' if de else '%d lasting') % D.BUFFS
    narrow = 12 + f.width(s1) + 12 + 12 + f.width(s2) > right - x
    fy = y1 - (37 if narrow else 27)
    flourish(ui, x, fy - 6, right)
    ui.blit(B.glyph('star'), x, fy + 1)
    ui.text(f, s0, x + 12, fy + 1, INK2)
    fy += 12
    ui.blit(B.glyph('key'), x, fy + 1)
    ui.text(f, s1, x + 12, fy + 1, INK2)
    if narrow:
        fy += 11
        sx = x
    else:
        sx = x + 12 + f.width(s1) + 12
    ui.blit(B.glyph('cup'), sx, fy + 1)
    ui.text(f, s2, sx + 12, fy + 1, INK2)


def quest_page(sc, f, ui, rect, kind, q, lang, hover_follow=False, clip=False):
    if clip:
        x0, y0, x1, y1 = rect
        body = (x0, y0, x1, y1 - 28)
        end = clipped(sc, ui, body, lambda s2, u2: quest_body(s2, f, u2, rect, kind, q, lang))
        if end > body[3]:
            scroll_mark(ui, x1 - 4, body[1] + 4, body[3] - 2, (body[3] - body[1]) / (end - body[1] + 6))
    else:
        quest_body(sc, f, ui, rect, kind, q, lang)
    quest_foot(sc, f, ui, rect, kind, q, lang, hover_follow)


def clipped(sc, ui, rect, draw):
    """Draws into rect only (the page of a small window); returns how far down the drawing went."""
    from screen import Screen
    x0, y0, x1, y1 = rect
    tmp = Screen(ui.w, ui.h)
    tmp.ui = ui.copy()
    end = draw(tmp, tmp.ui)
    ui.a[y0:y1, x0:x1] = tmp.ui.a[y0:y1, x0:x1]
    for it in tmp.items:
        if it[2] < y1 and it[2] + 16 > y0:
            sc.items.append(tuple(it[:3]) + (rect,))
    sc.over.a[y0:y1, x0:x1] = tmp.over.a[y0:y1, x0:x1]
    return end


def scroll_mark(ui, x, y0, y1, frac):
    """A pencilled scroll mark on the page's edge: the track, and how much of the page is in view."""
    for y in range(y0, y1, 2):
        ui.px(x, y, PAPER[4])
    h = max(8, int((y1 - y0) * min(1.0, frac)))
    ui.rect(x - 1, y0, x + 2, y0 + h, INK2)


def quest_body(sc, f, ui, rect, kind, q, lang):
    x0, y0, x1, y1 = rect
    x, right = x0 + 12, x1 - 9
    de = lang == 'de'
    y = y0 + 11
    state = q['state']
    label = {'running': ('läuft', 'running'), 'ready': ('bereit', 'ready'), 'done': ('fertig', 'done')}[state][0 if de else 1]
    sw = f.width(label) + 10
    if state == 'running':
        ui.text(f, label, right - f.width(label), y, INK_BLUE)
    elif state == 'ready':
        ui.nine(B.stamp(24), right - sw, y - 3, sw, 14, 3)
        ui.text(f, label, right - sw + 5, y, INK_RED)
    ui.text(f, f.fit(q['title'][lang], right - x - sw - 6), x, y, INK_RED, bold=True)
    y += 12
    flourish(ui, x, y, right if state != 'done' else right - 22)
    y += 10
    if state == 'done':
        ui.blit(B.seal(), right - 19, y0 + 4)
    y = wrap(ui, f, q['text'][lang], x, y, right - x, INK if state != 'done' else INK2)
    y += 7
    if q['tasks']:
        ui.text(f, 'Aufgaben' if de else 'Tasks', x, y, INK_FADE)
        y += 12
        for label_t, have, need, icon in q['tasks']:
            y = task_row(sc, f, ui, x, y, right, label_t[lang], have, need, icon, lang) + 2
        y += 3
    if q['rewards']:
        ui.text(f, ('Erhalten' if de else 'Received') if state == 'done' else ('Belohnung' if de else 'Reward'), x, y, INK_FADE)
        y += 12
        for kind_r, lab, icon in q['rewards']:
            item_or_sign(sc, ui, icon, x, y)
            ui.text(f, f.fit(lab[lang], right - x - 24), x + 24, y + 5, INK_RED if kind_r == 'unlock' else INK)
            y += 20
    return y


def quest_foot(sc, f, ui, rect, kind, q, lang, hover_follow=False):
    x0, y0, x1, y1 = rect
    x, right = x0 + 12, x1 - 9
    de = lang == 'de'
    state = q['state']
    fy = y1 - 26
    if state == 'running':
        follows = '%s/%s' % (kind, q['id']) == D.FOLLOWED
        lab = ('Nicht mehr verfolgen' if de else 'Stop following') if follows else ('Verfolgen' if de else 'Follow')
        bw = f.width(lab) + 20
        button(ui, f, lab, right - bw, fy + 4, bw, 'plain' if follows else 'main', hover_follow)
        word = 'verfolgt' if de else 'followed'
        if follows and x + 12 + f.width(word) + 6 < right - bw:
            ui.blit(B.glyph('eye', INK_BLUE), x, fy + 9)
            ui.text(f, word, x + 12, fy + 9, INK_BLUE)
    elif state == 'ready':
        names = D.VILLAGERS[kind]
        flourish(ui, x, fy - 4, right)
        ui.blit(B.glyph('arrow', INK_RED), x, fy + 7)
        s = ('Zurück zum %s: abgeben und abschließen.' if de else 'Back to the %s: hand in and finish.') % (names[0] if de else names[1].lower())
        wrap(ui, f, s, x + 13, fy + 4, right - x - 13, INK_RED)


def journal_spread(sc, f, ui, bk, kind, quest_id, lang, hover_follow=False, compact=False):
    villager_page(sc, f, ui, bk['left'], kind, quest_id, lang, compact)
    q = next(q for q in D.QUESTS[kind] if q['id'] == quest_id)
    quest_page(sc, f, ui, bk['right'], kind, q, lang, hover_follow, clip=compact)


def journal_empty(sc, f, ui, bk, lang):
    """Nobody met yet: a title page on the left, a word on how to start on the right."""
    de = lang == 'de'
    x0, y0, x1, y1 = bk['left']
    cx = (x0 + x1) // 2
    title = 'Tagebuch' if de else 'Journal'
    tw = f.width(title, bold=True)
    ui.text(f, title, cx - tw // 2, y0 + 24, INK_RED, bold=True)
    sub = 'Kronwerke, Season 2'
    ui.text(f, sub, cx - f.width(sub) // 2, y0 + 36, INK2)
    flourish(ui, cx - 44, y0 + 49, cx + 44)
    draw_emblem(ui, cx, y0 + 112)
    owner = ('Gehört: %s' if de else 'Belongs to: %s') % D.ME
    ui.text(f, owner, cx - f.width(owner) // 2, y1 - 34, INK2)
    x0, y0, x1, y1 = bk['right']
    x, right = x0 + 12, x1 - 9
    y = y0 + 26
    y = wrap(ui, f, 'Du kennst noch niemanden im Dorf.' if de else 'You have not met anyone in the village yet.', x, y, right - x, INK) + 4
    y = wrap(ui, f, 'Sprich die Leute an: ein Rechtsklick genügt.' if de else 'Talk to them: a right click is enough.', x, y, right - x, INK2) + 12
    flourish(ui, x, y, right)
    y += 14
    y = wrap(ui, f, 'Wen du kennenlernst, bekommt hier eine Seite und einen Reiter mit seinem Gesicht am Rand des Buchs.' if de
             else 'Everyone you meet gets a page here and a tab with their face at the edge of the book.', x, y, right - x, INK2)
    # pencilled frames, one for every face still to be met
    y += 10
    fx0 = x + (right - x - (5 * 26 - 4)) // 2
    for i in range(9):
        row, col = divmod(i, 5)
        fx = fx0 + col * 26 + (13 if row else 0)
        fy = y + row * 26
        ui.blit(dotted_frame(), fx, fy)
        ui.text(f, '?', fx + 9, fy + 7, PAPER[4])
    ui.text(f, 'Das Tagebuch öffnest du mit [,].' if de else 'Open the journal with [,].', x, y1 - 22, INK_FADE)


def dotted_frame(n=22):
    """A frame pencilled in dots, for a face still to be met."""
    p = Pix(n, n)
    for k in range(0, n, 3):
        p.px(k, 0, INK_FADE)
        p.px(k, n - 1, INK_FADE)
        p.px(0, k, INK_FADE)
        p.px(n - 1, k, INK_FADE)
    return p


def emblem(r=35):
    """The title vignette on its own, its middle at r, r."""
    p = Pix(2 * r + 1, 2 * r + 1)
    draw_emblem(p, r, r)
    return p


def draw_emblem(ui, cx, cy):
    """The works' tower with the logo's crown, drawn in ink inside a ring: the empty journal's title vignette."""
    ui.ring(cx, cy, 33, 34.2, INK2)
    ui.ring(cx, cy, 29.6, 30.4, INK_FADE)
    for i in range(24):
        a = i / 24 * 2 * np.pi
        ui.px(int(round(cx + 32 * np.cos(a))), int(round(cy + 32 * np.sin(a))), INK_FADE)
    tx0, tx1 = cx - 6, cx + 6
    top = cy - 14
    ui.rect(tx0, top, tx1 + 1, cy + 22, INK2)
    ui.rect(tx0 + 1, top + 1, tx1, cy + 22, PAPER[1])
    for yy in range(top + 4, cy + 22, 4):
        ui.hline(tx0 + 1, tx1, yy, PAPER[3])
        off = 3 if ((yy - top) // 4) % 2 else 0
        for xx in range(tx0 + 1 + off, tx1, 6):
            ui.vline(xx, yy - 3, yy, PAPER[3])
    ui.ring(cx, top + 9, 2.6, 3.6, INK2)
    ui.px(cx, top + 9, INK_RED)
    ui.rect(cx - 1, cy + 14, cx + 2, cy + 22, INK2)
    ui.rect(tx0 - 2, top - 2, tx1 + 3, top, INK2)
    ui.blit(Crown.emblem(), cx - 7, top - 13)
    for side in (-1, 1):
        hx0 = cx + side * 7
        hx1 = cx + side * 25
        a, b = min(hx0, hx1), max(hx0, hx1)
        ui.rect(a, cy + 6, b, cy + 22, INK2)
        ui.rect(a + 1, cy + 7, b - 1, cy + 22, PAPER[1])
        ui.poly([(a - 1, cy + 6), (b + 1 if side < 0 else b, cy + 6), ((a + b) // 2, cy - 2)], INK2)
        ui.poly([(a + 2, cy + 5), (b - 2, cy + 5), ((a + b) // 2, cy)], PAPER[2])
        for wx in range(a + 3, b - 2, 5):
            ui.rect(wx, cy + 11, wx + 2, cy + 15, INK_FADE)
    ui.hline(cx - 30, cx + 31, cy + 22, INK2)
    for i in range(-26, 27, 9):
        ui.px(cx + i, cy + 26, INK_FADE)
        ui.px(cx + i + 4, cy - 22 + (i % 5), INK_FADE)
