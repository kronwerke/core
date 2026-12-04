"""A villager seen straight from the front, cut from its own model and texture: the figure the
journal shows on a villager's page, and the face of its register tab.

Every box's front face is laid where the box is, the nearer boxes over the farther ones; that
is the figure as it stands, without its movements. A figure painted at four texels to a unit
(the sorceress) is brought down to two, like the others, by taking each 2x2 block's commonest
colour, so all of them sit at the same size in the book.

Plain numpy and PIL and nothing else of the tools: tools/ui (the menus' drafts) reads it too.
"""
from collections import Counter

import numpy as np
from PIL import Image

FACE = 20          # the face picture's size; the register tabs show its 18 by 18 from x 1
FACE_UP = 2        # how far above the head the face picture starts (a little of a hat)


def _down2(a):
    """Halves a picture: each 2x2 block becomes its commonest colour (transparent only if most of it is)."""
    h, w = a.shape[0] // 2, a.shape[1] // 2
    out = np.zeros((h, w, 4), np.uint8)
    for y in range(h):
        for x in range(w):
            block = [tuple(a[2 * y + dy, 2 * x + dx]) for dy in (0, 1) for dx in (0, 1)]
            solid = [b for b in block if b[3] > 0]
            if len(solid) < 2:
                continue
            c = Counter(solid).most_common()
            best = c[0][0]
            if c[0][1] == 1:
                # four different colours: the darkest keeps eyes and outlines
                best = min(solid, key=lambda b: sum(b[:3]))
            out[y, x] = best
    return out


def figure(model, texture):
    """The figure as an RGBA array at two texels to a model unit, and its head's x, y and size on it.
    model: the parsed model.json; texture: its texture.png as an RGBA array."""
    T = model['texture'] // 128
    cubes = [c for c in model['cubes'] if not c.get('group')]
    xs = [v for c in cubes for v in (c['from'][0], c['from'][0] + c['size'][0])]
    ys = [v for c in cubes for v in (c['from'][1], c['from'][1] + c['size'][1])]
    x0, y1 = min(xs), max(ys)
    W = int(np.ceil((max(xs) - x0) * T)) + 2
    H = int(np.ceil((y1 - min(ys)) * T)) + 2
    can = np.zeros((H, W, 4), np.uint8)
    for c in sorted(cubes, key=lambda c: -c['from'][2]):
        u, v, w, h = c['uv'][0]
        if w <= 0 or h <= 0:
            continue
        face = texture[v:v + h, u:u + w]
        sx = int(round((c['from'][0] - x0) * T))
        sy = int(round((y1 - (c['from'][1] + c['size'][1])) * T))
        tw, th = max(1, int(round(c['size'][0] * T))), max(1, int(round(c['size'][1] * T)))
        if face.shape[:2] != (th, tw):
            face = np.array(Image.fromarray(face).resize((tw, th), Image.NEAREST))
        sub = can[sy:sy + th, sx:sx + tw]
        a = face[..., 3:4] > 0
        sub[:] = np.where(a, face, sub)[:sub.shape[0], :sub.shape[1]]
    hc = next(c for c in model['cubes'] if c['name'] == 'head')
    hx = (hc['from'][0] - x0) * T
    hy = (y1 - (hc['from'][1] + hc['size'][1])) * T
    hs = hc['size'][0] * T
    if T == 4:
        can = _down2(can)
        hx, hy, hs = hx / 2, hy / 2, hs / 2
    # trim empty rows and columns
    al = can[..., 3] > 0
    rows, cols = np.where(al.any(axis=1))[0], np.where(al.any(axis=0))[0]
    ty, tx = rows.min(), cols.min()
    can = can[ty:rows.max() + 1, tx:cols.max() + 1]
    return can, (int(hx - tx), int(hy - ty), int(hs))


def face(fig, head, w=FACE, h=FACE, up=FACE_UP):
    """The head out of the figure, w by h, starting up pixels above the head."""
    hx, hy, hs = head
    x0 = hx + hs // 2 - w // 2
    y0 = hy - up
    out = np.zeros((h, w, 4), np.uint8)
    fx0, fy0 = max(0, x0), max(0, y0)
    fx1, fy1 = min(fig.shape[1], x0 + w), min(fig.shape[0], y0 + h)
    if fx1 > fx0 and fy1 > fy0:
        out[fy0 - y0:fy1 - y0, fx0 - x0:fx1 - x0] = fig[fy0:fy1, fx0:fx1]
    return out


def write(model, texture, figure_path, face_path):
    """Writes the figure and the face of one villager as PNG files."""
    fig, head = figure(model, texture)
    Image.fromarray(fig, 'RGBA').save(figure_path, optimize=True)
    Image.fromarray(face(fig, head), 'RGBA').save(face_path, optimize=True)
