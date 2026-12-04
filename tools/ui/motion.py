"""The one motion that matters most for each direction, as frames at 10 per second (the pace of
the pack's own menu animations).

A, the cabinet: the running gauge works (its cog turns a tooth every frame, steam puffs from
the valve, the needle trembles a little), then the player pulls the lever of another page: the
lever runs down its slot, the old one goes back, a roller shutter drops over the board and
rises on the new page.

B, the book: the right page lifts at its edge, turns over the fold and lies down as the new
left page; the new chapter's tab comes to the front when the page passes the middle.

Items are drawn at their 16 GUI pixels into the frames here, because a turning page squeezes
them with the paper.
"""
import numpy as np
from PIL import Image

import bookhub as BH
import sources
import works as Wk
import worksview as A
from kit import Pix, mix, BAYER4
from pal import WOOD, BRASS, DARK, PAPER, INK2
from screen import Screen

K = BRASS


def flatten(sc):
    """The screen at GUI resolution with its items drawn in at 16 px, as an RGBA array."""
    ui = sc.ui.copy()
    for it in sc.items:
        item_id, x, y = it[:3]
        ic = Pix.of(sources.icon(item_id, 16))
        if len(it) > 3:
            cx0, cy0, cx1, cy1 = it[3]
            ic = ic.crop(max(0, cx0 - x), max(0, cy0 - y), min(16, cx1 - x), min(16, cy1 - y))
            ui.blit(ic, max(x, cx0), max(y, cy0))
            continue
        ui.blit(ic, x, y)
    ui.blit(sc.over, 0, 0)
    return ui


def to_image(ui, scale=3, world=None):
    """Lays a GUI layer over the dimmed world and scales it up."""
    s = Screen(ui.w, ui.h, scale)
    s.ui = ui
    return s.render()


def shutter(ui, x0, y0, x1, y1, frac):
    """A roller shutter of wooden slats with a brass foot, let down to frac of the board's height."""
    h = int(round((y1 - y0) * frac))
    if h <= 0:
        return
    slat = 6
    for y in range(y0, y0 + h):
        k = (y - y0 + (slat - h % slat)) % slat
        c = WOOD[1] if k == 0 else WOOD[2] if k < slat - 2 else WOOD[3] if k == slat - 2 else DARK
        ui.hline(x0, x1, y, c)
    ui.rect(x0, y0 + h - 4, x1, y0 + h, K[3])
    ui.hline(x0, x1, y0 + h - 4, K[1])
    ui.hline(x0, x1, y0 + h - 1, DARK)
    mx = (x0 + x1) // 2
    ui.rect(mx - 8, y0 + h - 2, mx + 9, y0 + h + 2, DARK)
    ui.rect(mx - 7, y0 + h - 1, mx + 8, y0 + h + 1, K[2])


def works_frames(f, lang='de'):
    frames = []
    pct = None

    def screen(page, t, levers=None, shut=0.0):
        sc = Screen()
        g = A.cabinet(sc, f, page, lang, lever_pos=levers, t=t)
        if shut > 0:
            y_bottom = g['cy0'] + int(round((g['cy1'] - g['cy0']) * shut))
            sc.items = [tuple(it[:3]) + ((0, y_bottom, 9999, 9999),) for it in sc.items]
            shutter(sc.ui, g['ix0'], g['cy0'], g['ix1'], g['cy1'], shut)
        return flatten(sc)

    for t in range(24):
        frames.append(('Ziele', screen('goals', t)))
    for k in range(4):
        p = (k + 1) / 4.0
        frames.append(('Hebel', screen('goals', 24 + k, {'goals': 1 - p, 'ranks': p})))
    for k in range(4):
        frames.append(('Rolltor', screen('goals', -(28 + k), {'goals': 0.0, 'ranks': 1.0}, (k + 1) / 4.0)))
    for k in range(4):
        frames.append(('Rolltor', screen('ranks', 0, None, 1.0 - (k + 1) / 4.0 + 0.0001 if k < 3 else 0.0)))
    still = screen('ranks', 0)
    for k in range(20):
        frames.append(('Rangliste', still))
    return frames


def book_frames(f, lang='de'):
    def full(chapter):
        sc = Screen()
        bk = BH.hub_book(sc, f, chapter, lang, journal=('sorceress', 'the_gate'))
        return flatten(sc), bk

    old, bk = full('goals')
    new, _ = full('ranks')
    px0, py0, px1, py1 = bk['block']
    spine = bk['spine']
    frames = [('Ziele', old)] * 10
    n = 12
    for k in range(1, n + 1):
        s = k / (n + 1)
        frames.append(('Umblättern', turn(old, new, bk, s)))
    frames += [('Rangliste', new)] * 20
    return frames


def turn(old, new, bk, s):
    """One frame of the right page turning over: s from 0 (lying right) to 1 (lying left)."""
    px0, py0, px1, py1 = bk['block']
    spine = bk['spine']
    out = (old if s < 0.5 else new).copy()
    a, o, nw = out.a, old.a, new.a
    # under the turning page: the old left page on the left, the new right page on the right
    a[py0 - 2:py1 + 2, px0 - 1:spine] = o[py0 - 2:py1 + 2, px0 - 1:spine]
    a[py0 - 2:py1 + 2, spine:px1 + 1] = nw[py0 - 2:py1 + 2, spine:px1 + 1]
    P = px1 - spine
    c = np.cos(np.pi * s)
    edge = spine + P * c
    lift = np.sin(np.pi * s)
    if c >= 0:
        src = o[py0:py1, spine:px1]                    # the old right page, seen from its front
        x0, x1 = spine, int(round(edge))
    else:
        src = nw[py0:py1, px0:spine]                   # its back is the new left page
        src = src[:, ::-1]                             # measured from the fold outwards
        x0, x1 = int(round(edge)), spine
    width = abs(x1 - x0)
    if width < 1:
        return out
    ph = py1 - py0
    # a shadow the lifted page throws on the page it uncovers
    sh = int(6 + 10 * lift)
    if c >= 0:
        for k in range(sh):
            xx = x1 + k
            if xx < px1:
                col = a[py0:py1 - 4, xx, :3].astype(float)
                a[py0:py1 - 4, xx, :3] = (col * (0.72 + 0.28 * k / sh)).astype(np.uint8)
    else:
        for k in range(sh):
            xx = x0 - 1 - k
            if xx > px0:
                col = a[py0:py1 - 4, xx, :3].astype(float)
                a[py0:py1 - 4, xx, :3] = (col * (0.72 + 0.28 * k / sh)).astype(np.uint8)
    for i in range(width):
        u = (i + 0.5) / width                          # 0 at the fold, 1 at the free edge
        col_src = min(src.shape[1] - 1, int(u * src.shape[1]))
        if c < 0:
            xx = spine - 1 - i
        else:
            xx = spine + i
        # the free edge comes up towards the eye, so the page grows there
        grow = 1 + 0.07 * lift * u
        hh = int(round(ph * grow))
        top = py0 - (hh - ph) // 2 - int(3 * lift * u)
        ys = np.clip(((np.arange(hh) + 0.5) / grow).astype(int), 0, ph - 1)
        column = src[ys, col_src].copy()
        # the page darkens as it stands up, most near the fold; dithered, not smoothed
        dark = (1 - abs(c)) * 0.32 + (1 - u) * 0.12
        yy = np.arange(hh)
        thresh = BAYER4[(top + yy) % 4, xx % 4]
        m = (thresh < dark * 2.2) & (column[:, 3] > 0)
        column[m, :3] = (column[m, :3].astype(float) * 0.8).astype(np.uint8)
        y_a, y_b = max(0, top), min(a.shape[0], top + hh)
        a[y_a:y_b, xx] = column[y_a - top:y_b - top]
        a[y_a, xx] = PAPER[4]
        a[y_b - 1, xx] = PAPER[5]
    # the free edge itself, a dark line
    ex = x1 - 1 if c >= 0 else x0
    for xx in (ex,):
        hh = int(round(ph * (1 + 0.07 * lift)))
        top = py0 - (hh - ph) // 2 - int(3 * lift)
        a[max(0, top):top + hh, xx] = PAPER[5]
    return out


def write(frames, path_mp4, path_gif, path_strip, picks, labels, scale=3, closeups=()):
    import os
    import subprocess
    import tempfile
    d = tempfile.mkdtemp(prefix='kwclip')
    imgs = []
    for i, (_, ui) in enumerate(frames):
        im = to_image(ui, scale)
        im.save(os.path.join(d, 'f_%04d.png' % i))
        imgs.append(im)
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-framerate', '10', '-i', os.path.join(d, 'f_%04d.png'),
                    '-vf', 'scale=iw:ih:flags=neighbor', '-c:v', 'libx264', '-pix_fmt', 'yuv420p', '-crf', '12', '-preset', 'slow', path_mp4], check=True)
    small = [im.resize((im.width * 2 // 3, im.height * 2 // 3), Image.NEAREST) if False else
             to_image(frames[i][1], 2) for i, im in enumerate(imgs)]
    small[0].save(path_gif, save_all=True, append_images=small[1:], duration=100, loop=0, optimize=False)
    # the stills: picked frames side by side, two rows, each labelled
    tw, th = 640, 360
    cols = 3
    rows = (len(picks) + cols - 1) // cols
    sheet = Image.new('RGB', (cols * tw + (cols + 1) * 12, rows * (th + 30) + 12), (24, 20, 28))
    from PIL import ImageDraw
    for k, (fi, lab) in enumerate(zip(picks, labels)):
        im = to_image(frames[fi][1], 1)
        x = 12 + (k % cols) * (tw + 12)
        y = 12 + (k // cols) * (th + 30)
        sheet.paste(im, (x, y + 18))
        lp = Pix(tw, 16)
        from font import Font
        Font_ = Font()
        lp.text(Font_, lab, 0, 4, (242, 237, 227, 255), shadow=True)
        sheet.paste(lp.image(1), (x, y), lp.image(1))
    sheet = sheet.resize((sheet.width * 2, sheet.height * 2), Image.NEAREST)
    # close-ups: a few frames of one spot, enlarged six times, so a small motion shows in stills
    rows_img = [sheet]
    from font import Font
    fnt = Font()
    for fis, box, lab in closeups:
        x0, y0, x1, y1 = box
        z = 6
        cw, ch = (x1 - x0) * z, (y1 - y0) * z
        strip = Image.new('RGB', (sheet.width, ch + 70), (24, 20, 28))
        lp = Pix(sheet.width // 2, 14)
        lp.text(fnt, lab, 12, 2, (249, 200, 96, 255), shadow=True)
        strip.paste(lp.image(2), (0, 4), lp.image(2))
        for k, fi in enumerate(fis):
            im = to_image(frames[fi][1], 1).crop((x0, y0, x1, y1)).resize((cw, ch), Image.NEAREST)
            strip.paste(im, (24 + k * (cw + 16), 40))
        rows_img.append(strip)
    total = Image.new('RGB', (sheet.width, sum(r.height for r in rows_img)), (24, 20, 28))
    yy = 0
    for r in rows_img:
        total.paste(r, (0, yy))
        yy += r.height
    total.save(path_strip)
