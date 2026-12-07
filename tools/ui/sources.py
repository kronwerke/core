"""What the mockups take from outside this folder: item icons, player heads, the villagers and a
picture of the world to lay the screens over. None of it is painted here.

- Item icons: the 256 px renders Core's probe (probe/IconExport) made of every item the game
  draws, one icon per 16 texels. They are scaled to the size the game draws an item at the
  view's GUI scale (16 GUI pixels), nearest neighbour, which is what the game's own rasterizer
  does to a flat item; a block's 3D icon keeps the finer pixels it has on screen.
- Player heads: the face and its hat layer from Minecraft's default skins in the client jar,
  as the game's PlayerFaceRenderer draws them.
- Villagers: each figure's model.json and texture.png from the repository's npc/ folder, seen
  straight from the front (tools/npc/front.py, which also writes the face.png and figure.png
  the game shows).
"""
import io
import json
import os
import zipfile

import numpy as np
from PIL import Image

from kit import Pix

# the folder that holds Core's checkout next to the pack, the village and the renders
KW = os.environ.get('KW_HOME', os.path.dirname(os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))))
ICONS = os.environ.get('KW_ICONS', os.path.join(KW, 'renders', 'big'))
NPC = os.environ.get('KW_NPC', os.path.join(os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))), 'npc'))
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


def _front():
    """tools/npc/front.py, which also writes the villagers' face.png and figure.png the game shows; loaded by
    its path, because tools/npc has a kit.py of its own."""
    import importlib.util
    path = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'npc', 'front.py')
    spec = importlib.util.spec_from_file_location('npc_front', path)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


_figures = {}


def figure(kind):
    """The villager seen from the front as a Pix at two texels to a model unit, and where its head is on it."""
    if kind not in _figures:
        m = json.load(open(os.path.join(NPC, kind, 'model.json')))
        tex = np.array(Image.open(os.path.join(NPC, kind, 'texture.png')).convert('RGBA'))
        can, head = _front().figure(m, tex)
        p = Pix(1, 1)
        p.a = can
        _figures[kind] = (p, head)
    return _figures[kind]


def face(kind, w=18, h=18, up=2):
    """The villager's head for a small frame: w by h around the head, a little hat above it (front.face)."""
    fig, head = figure(kind)
    p = Pix(1, 1)
    p.a = _front().face(fig.a, head, w, h, up)
    return p


def world(w, h):
    """The picture of the world behind a screen, w by h screen pixels."""
    im = Image.open(WORLD).convert('RGB')
    s = max(w / im.width, h / im.height)
    im = im.resize((int(round(im.width * s)), int(round(im.height * s))), Image.LANCZOS)
    x0, y0 = (im.width - w) // 2, (im.height - h) // 2
    return im.crop((x0, y0, x0 + w, y0 + h))
