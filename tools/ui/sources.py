"""What the mockups take from outside this folder: item icons, player heads, the villagers and a
picture of the world to lay the screens over. None of it is painted here.

- Item icons: the 256 px renders Core's probe (probe/IconExport) made of every item the game
  draws, one icon per 16 texels. They are scaled to the size the game draws an item at the
  view's GUI scale (16 GUI pixels), nearest neighbour, which is what the game's own rasterizer
  does to a flat item; a block's 3D icon keeps the finer pixels it has on screen.
- Player heads: the face and its hat layer from Minecraft's default skins in the client jar,
  as the game's PlayerFaceRenderer draws them.
- Villagers: each figure's model.json and texture.png from the village's npc/ folder, seen
  straight from the front: every box's front face where the box is, the nearer boxes over
  the farther ones. That is the figure as it stands, without its movements, cut from its own
  texture. The sorceress is painted at four texels to a unit, the others at two; she is
  brought down to two by taking each 2x2 block's commonest colour.
"""
import io
import json
import os
import zipfile
from collections import Counter

import numpy as np
from PIL import Image

from kit import Pix

# the folder that holds Core's checkout next to the pack, the village and the renders
KW = os.environ.get('KW_HOME', os.path.dirname(os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))))
ICONS = os.environ.get('KW_ICONS', os.path.join(KW, 'renders', 'big'))
NPC = os.environ.get('KW_NPC', os.path.join(KW, 'core-village', 'npc'))
WORLD = os.environ.get('KW_WORLD_PICTURE', os.path.join(KW, 'renders', 'im-spiel', 'alle-neun.png'))
BRAND = os.path.join(os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))), 'src', 'main', 'resources', 'assets', 'kronwerke', 'textures', 'gui', 'brand')
PACK_ITEMS = os.environ.get('KW_PACK', os.path.join(KW, 'pack')) + '/kubejs/assets/kronwerke/textures/item'

_icon_cache = {}


def icon(item_id, px):
    """The item as the game draws it in a slot, px screen pixels wide (16 times the GUI scale)."""
    key = (item_id, px)
    if key in _icon_cache:
        return _icon_cache[key]
    ns, path = item_id.split(':')
    f = os.path.join(ICONS, ns, path + '.png')
    if os.path.exists(f):
        im = Image.open(f).convert('RGBA')
    elif ns == 'kronwerke' and os.path.exists(os.path.join(PACK_ITEMS, path + '.png')):
        # the pack's own items are flat 16 px textures
        im = Image.open(os.path.join(PACK_ITEMS, path + '.png')).convert('RGBA')
    else:
        raise SystemExit('no icon for ' + item_id + ' in ' + ICONS)
    out = im.resize((px, px), Image.NEAREST)
    _icon_cache[key] = out
    return out


def _client_jar():
    from font import find_jar
    return zipfile.ZipFile(find_jar())


_skins = {}


def head(skin, size=8):
    """A player's face with the hat layer over it, size GUI pixels (8 or 16)."""
    if skin not in _skins:
        z = _client_jar()
        _skins[skin] = np.array(Image.open(io.BytesIO(z.read('assets/minecraft/textures/entity/player/wide/%s.png' % skin))).convert('RGBA'))
    s = _skins[skin]
    face = s[8:16, 8:16].copy()
    hat = s[8:16, 40:48]
    face[hat[..., 3] > 0] = hat[hat[..., 3] > 0]
    p = Pix(1, 1)
    p.a = face
    if size != 8:
        p.a = np.array(Image.fromarray(face).resize((size, size), Image.NEAREST))
    return p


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


_figures = {}


def figure(kind):
    """The villager seen from the front as a Pix at two texels to a model unit, and where its head is on it."""
    if kind in _figures:
        return _figures[kind]
    m = json.load(open(os.path.join(NPC, kind, 'model.json')))
    tex = np.array(Image.open(os.path.join(NPC, kind, 'texture.png')).convert('RGBA'))
    T = m['texture'] // 128
    cubes = [c for c in m['cubes'] if not c.get('group')]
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
        face = tex[v:v + h, u:u + w]
        sx = int(round((c['from'][0] - x0) * T))
        sy = int(round((y1 - (c['from'][1] + c['size'][1])) * T))
        tw, th = max(1, int(round(c['size'][0] * T))), max(1, int(round(c['size'][1] * T)))
        if face.shape[:2] != (th, tw):
            face = np.array(Image.fromarray(face).resize((tw, th), Image.NEAREST))
        sub = can[sy:sy + th, sx:sx + tw]
        a = face[..., 3:4] > 0
        sub[:] = np.where(a, face, sub)[:sub.shape[0], :sub.shape[1]]
    hc = next(c for c in m['cubes'] if c['name'] == 'head')
    hx = (hc['from'][0] - x0) * T
    hy = (y1 - (hc['from'][1] + hc['size'][1])) * T
    hs = hc['size'][0] * T
    if T == 4:
        can = _down2(can)
        hx, hy, hs = hx / 2, hy / 2, hs / 2
    # trim empty rows and columns
    al = can[..., 3] > 0
    rows, colsx = np.where(al.any(axis=1))[0], np.where(al.any(axis=0))[0]
    ty, tx = rows.min(), colsx.min()
    can = can[ty:rows.max() + 1, tx:colsx.max() + 1]
    p = Pix(1, 1)
    p.a = can
    _figures[kind] = (p, (int(hx - tx), int(hy - ty), int(hs)))
    return _figures[kind]


def face(kind, w=18, h=18, up=None):
    """The villager's head for a small frame: w by h around the head, a little hat above it."""
    fig, (hx, hy, hs) = figure(kind)
    x0 = hx + hs // 2 - w // 2
    y0 = hy + hs - h + 1 if up is None else hy - up
    out = Pix(w, h)
    out.blit(fig, -x0, -y0)
    return out


def world(w, h):
    """The picture of the world behind a screen, w by h screen pixels."""
    im = Image.open(WORLD).convert('RGB')
    s = max(w / im.width, h / im.height)
    im = im.resize((int(round(im.width * s)), int(round(im.height * s))), Image.LANCZOS)
    x0, y0 = (im.width - w) // 2, (im.height - h) // 2
    return im.crop((x0, y0, x0 + w, y0 + h))
