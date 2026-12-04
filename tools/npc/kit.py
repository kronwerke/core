"""What every villager's figure is built with: colours, painting, boxes, and the figure itself.

A figure is data: a body (body.py: the shared skeleton in one of its builds), the bones it
adds, and its parts, each a box on a bone with a painter. `Figure` turns that into what the
other tools read: BONES, BOXES, the place of every box on the painted atlas. Nothing here
draws or animates. `fast.py` draws a figure the way the game does, a villager's movements
move it, `export.py` writes the files a server holds.

Model units are Minecraft pixels (16 to a block): x to the figure's left, y up, z to its back.
The texture has two pixels to the model's unit, so a face is 16 by 16.
"""
import math
from collections import namedtuple

from PIL import Image

T = 2                                          # texture pixels to the model's unit

# ------------------------------------------------------------------------------------------
# colours


def rgb(h):
    h = h.lstrip('#')
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def ramp(*colours):
    """Shades of one material, light to deep."""
    return [rgb(c) for c in colours]


CLEAR = (0, 0, 0, 0)
SHINE = (150, 225, 255)                        # the light a glowing bone sheds unless its figure names another

# ------------------------------------------------------------------------------------------
# painting: every painter gets a face's name and its size in texture pixels and returns the
# pixels, row by row from the top. 'front' is painted as you see the figure from the front.
# The light comes from the figure's upper right: 'front', 'right' and 'top' are the lit faces.


def grid(w, h, fill):
    return [[fill] * w for _ in range(h)]


def parse(rows, key):
    """Pixels from rows of letters, by a key of letter to colour."""
    return [[key[ch] for ch in row] for row in rows]


def rnd(x, y, seed, m):
    """A number below m for a place, the same one every time."""
    return (((x * 73856093) ^ (y * 19349663) ^ (seed * 83492791)) >> 3) % m


def tone(c, k):
    return (min(255, int(c[0] * k)), min(255, int(c[1] * k)), min(255, int(c[2] * k)), c[3])


def grain(px, seed=0):
    """The weave: a pixel here and there a shade darker or lighter."""
    for y, row in enumerate(px):
        for x, c in enumerate(row):
            if c[3] == 0:
                continue
            k = rnd(x, y, seed, 100)
            if k < 9:
                row[x] = tone(c, 0.93)
            elif k >= 93:
                row[x] = tone(c, 1.06)
    return px


def cloth(face, w, h, shades, seed=0):
    """A box of cloth in four shades: the lit faces lighter, the far sides a shade deeper, edges picked out."""
    if face == 'top':
        return grain(grid(w, h, shades[0]), seed)
    if face == 'bottom':
        return grid(w, h, shades[3])
    lit = face in ('front', 'right')
    px = grid(w, h, shades[1] if lit else shades[2])
    for y in range(h):
        if w > 3:
            px[y][0] = shades[0] if lit else shades[1]
            px[y][w - 1] = shades[2] if lit else shades[3]
    if h > 5:
        for x in range(w):
            px[h - 1][x] = shades[2] if lit else shades[3]
    return grain(px, seed)


def fur_hem(px, shades, rows=2, lit=True):
    """A trim of fur along the lower edge of what is painted already, tufts standing up into it."""
    h, w = len(px), len(px[0])
    for x in range(w):
        k = (x * 5 + 2) % 7
        if k % 3 != 1:
            px[h - rows - 1][x] = shades[1] if lit else shades[2]
        for y in range(h - rows, h):
            px[y][x] = (shades[0] if k < 4 else shades[1]) if lit else (shades[1] if k < 4 else shades[2])
        if k in (2, 5):
            px[h - 1][x] = shades[2] if lit else shades[3]


def fur(shades):
    """A box of fur."""
    def paint(face, w, h):
        if face == 'bottom':
            return grid(w, h, shades[3])
        px = grid(w, h, shades[0])
        for y in range(h):
            for x in range(w):
                k = (x * 3 + y * 5) % 7
                px[y][x] = shades[1] if k < 2 else shades[0]
                if y == h - 1 and face != 'top':
                    px[y][x] = shades[2] if k % 2 == 0 else shades[1]
        if face in ('back', 'left'):
            px = [[shades[1] if c == shades[0] else shades[2] if c == shades[1] else shades[3] for c in row] for row in px]
        return px
    return paint


def strands(face, w, h, shades, tips=0):
    """Hair in strands that shift every few rows; `tips` rows at the lower end are ragged."""
    if face == 'bottom':
        return grid(w, h, shades[3])
    px = grid(w, h, shades[1])
    lit = face in ('front', 'right', 'top')
    for y in range(h):
        for x in range(w):
            k = (x * 7 + (y // 5) * 3) % 5
            c = shades[0] if k == 0 else shades[2] if k in (2, 3) and (x + y // 3) % 2 == 0 else shades[1]
            if not lit:
                c = shades[1] if c == shades[0] else shades[2] if c == shades[1] else shades[3]
            px[y][x] = c
    if face != 'top' and h > 8 and lit:            # a band of shine below the crown
        for x in range(w):
            if (x * 7) % 5 in (1, 4):
                px[2][x] = shades[0]
                px[3][x] = shades[0]
    for i in range(tips):
        for x in range(w):
            if ((x * 5 + i * 3) % 7) < 2 + i:
                px[h - 1 - i][x] = CLEAR
    return px


def metal(shades):
    """A plain bar of metal: a bright edge towards the light, a deep one away from it."""
    def paint(face, w, h):
        lit = face in ('front', 'right', 'top')
        px = grid(w, h, shades[1] if lit else shades[2])
        for y in range(h):
            px[y][0] = shades[0] if lit else shades[1]
            if w > 1:
                px[y][w - 1] = shades[2] if lit else shades[3]
        return px
    return paint


def lit(face):
    return face in ('front', 'right', 'top')


def seam(px, colour, inset=1, sides="tblr"):
    """Stitches: every other pixel along the edges named (top, bottom, left, right), `inset` pixels in."""
    h, w = len(px), len(px[0])
    for x in range(inset, w - inset):
        if x % 2 == 0:
            if "t" in sides:
                px[inset][x] = colour
            if "b" in sides:
                px[h - 1 - inset][x] = colour
    for y in range(inset, h - inset):
        if y % 2 == 0:
            if "l" in sides:
                px[y][inset] = colour
            if "r" in sides:
                px[y][w - 1 - inset] = colour


def quilt(px, step=4, k=0.84):
    """Quilting: seams that cross in diamonds, a shade deeper than what they run over."""
    for y, row in enumerate(px):
        for x, c in enumerate(row):
            if c[3] and ((x + y) % step == 0 or (x - y) % step == 0):
                row[x] = tone(c, k)
    return px


def knit(face, w, h, shades, stripes=None, every=6, broad=2, seed=0):
    """Knitted wool in ribs; `stripes` (shades of a second colour) lays bands across it, `broad` rows of every `every`."""
    def at(x, y):
        s = stripes if stripes and y % every < broad else shades
        if face == 'bottom':
            return s[3]
        c = s[1] if lit(face) else s[2]
        if x % 2 == 0:
            c = s[0] if lit(face) else s[1]
        if rnd(x, y, seed, 7) == 0:
            c = s[2] if lit(face) else s[3]
        return c
    return [[at(x, y) for x in range(w)] for y in range(h)]


def disc(w, h, at):
    """A round thing on a flat face: at(r, a) gives the colour for a place by its distance from the middle (the rim is 1) and its angle."""
    cx, cy = (w - 1) / 2, (h - 1) / 2
    return [[at(math.hypot(x - cx, y - cy) / (min(w, h) / 2), math.atan2(y - cy, x - cx)) for x in range(w)] for y in range(h)]


def strip(rows, key):
    """Something flat that lies over a face: painted on its front, nothing on its other sides."""
    def paint(face, w, h):
        return parse(rows, key) if face == 'front' else grid(w, h, CLEAR)
    return paint


# ------------------------------------------------------------------------------------------
# parts: boxes on bones

Box = namedtuple("Box", "bone name corner size paint glow group")


def box(bone, name, corner, size, paint, glow=0, group=None):
    """A box on a bone. `corner` is its low corner (lowest x, y and z) measured from the bone's joint, so a part
    keeps its place on the limb whatever the build of the body. `glow` boxes are drawn at full brightness.
    A box with a `group` is one of several that take turns (eyes, mouths) or lies hidden until an animation shows it."""
    return Box(bone, name, tuple(corner), tuple(size), paint, glow, group)


def pair(bone, name, corner, size, paint, glow=0):
    """The same box on the right and the left limb (`bone`_r and `bone`_l), given as it lies on the right one."""
    x, y, z = corner
    return [box(bone + "_r", name + "_r", corner, size, paint, glow), box(bone + "_l", name + "_l", (-(x + size[0]), y, z), size, paint, glow)]


def face(head, rows, key, eyes, mouths, eyes_at=(1, 6), mouth_at=(5, 11)):
    """What lies over a painted face: every pair of eyes and every mouth as a thin box before the head's front.

    `head` is the head's box (body.head), `rows` the face as painted on its front. `eyes` and `mouths` map a
    name to rows of letters that replace the face's from the column and row given, one at a time; the names
    are the same for every villager (body.EYES and body.MOUTHS), so a movement can call for them.
    """
    assert len(rows) == round(head.size[1] * T) and all(len(r) == round(head.size[0] * T) for r in rows), "the face does not fit the head"
    out = []
    for group, looks, (col, row) in (("eyes", eyes, eyes_at), ("mouth", mouths, mouth_at)):
        for name, lines in looks.items():
            w, h = len(lines[0]), len(lines)
            corner = (head.corner[0] + col / T, head.corner[1] + head.size[1] - (row + h) / T, head.corner[2] - 0.05)
            out.append(box(head.bone, name, corner, (w / T, h / T, 0.05), strip(lines, key), group=group))
    return out


# ------------------------------------------------------------------------------------------
# the figure


def num(v):
    """A measure as it is written down: whole where it is whole, no noise from adding up."""
    v = round(v, 4)
    return int(v) if v == int(v) else v


def flat(parts):
    for p in parts:
        if isinstance(p, Box):
            yield p
        else:
            yield from flat(p)


def texels(size):
    return tuple(max(1, math.ceil(v * T - 1e-6)) for v in size)


def rects(u, v, w, h, d):
    """Where a box's six faces lie on the atlas when its corner there is (u, v): x, y, width, height."""
    return {'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d), 'right': (u, v + d, d, h), 'front': (u + d, v + d, w, h),
            'left': (u + d + w, v + d, d, h), 'back': (u + d + w + d, v + d, w, h)}


class Figure:
    """A villager's figure, put together from its description.

    kind     the villager's name among the files: small letters, digits and _
    body     the build it stands on (body.Body)
    parts    its boxes (box, pair, face, the body's own), in any nesting of lists
    bones    the bones it places itself: (name, parent, joint measured from the parent's joint, rotation at rest
             or None). A shared bone (body.SHARED) named here gets this place instead of the body's; any other
             name is a bone of the figure's own (a tool, a prop) and comes after the shared ones.
    sway     what never stops, per bone and axis: (offset, swing, speed, phase), angle = offset + swing * sin(t * speed + phase).
             The body's breath is added to it. The game lays the same on top of whatever animation plays.
    upright  bones that stand level in the world whatever their parents do, and how they lean there; they face the
             way the body faces (anim.place)
    light    the bones whose glowing boxes shine brighter with an animation's value "glow" and shed light round
             themselves: a bone, several, or {bone: colour of its light}; without a colour the light is the ice
             blue of the sorceress's crystal
    atlas    the side of the square texture

    Of the shared bones a figure has the ones every figure has and those it wears something on. The boxes
    are listed bone by bone in the order of the bones; those shown only on call come last.
    """

    def __init__(self, kind, body, parts, bones=(), sway=None, upright=None, light=None, atlas=256):
        self.kind, self.body, self.ATLAS = kind, body, atlas
        if isinstance(light, str):
            light = [light]
        if not isinstance(light, dict):
            light = {bone: SHINE for bone in light or ()}
        self.LIGHT = {bone: tuple(rgb(c)[:3] if isinstance(c, str) else c) for bone, c in light.items()}
        parts = list(flat(parts))
        placed = {b[0]: b for b in bones}
        shared = dict(body.SHARED)
        parent = dict(shared)
        parent.update({b[0]: b[1] for b in bones})
        worn = set(body.CORE)
        for name in [p.bone for p in parts] + list(placed):
            while name is not None and name not in worn:
                worn.add(name)
                name = parent[name]
        self.BONES, self.PIVOT = [], {}
        for name in [n for n in shared if n in worn] + [b[0] for b in bones if b[0] not in shared]:
            if name in placed:
                _, up, joint, rest = placed[name]
                assert name not in shared or up == shared[name], name + " hangs on " + str(shared.get(name)) + " in every figure"
                pivot = tuple(num(a + b) for a, b in zip(self.PIVOT[up], joint)) if up else tuple(joint)
            else:
                assert name in body.joints, "the figure has to place " + name + " itself"
                up, (pivot, rest) = shared[name], body.joints[name]
                pivot = tuple(num(v) for v in pivot)
            self.BONES.append((name, up, pivot, rest))
            self.PIVOT[name] = pivot
        order = {b[0]: i for i, b in enumerate(self.BONES)}
        parts.sort(key=lambda p: (p.group is not None, order[p.bone] if p.group is None else 0))
        assert len({p.name for p in parts}) == len(parts), "two boxes of one name"
        self.BOXES = [(p.bone, p.name, tuple(num(a + b) for a, b in zip(self.PIVOT[p.bone], p.corner)), tuple(num(v) for v in p.size), p.paint, p.glow) for p in parts]
        self.GROUP = {p.name: p.group for p in parts if p.group}
        for group, names in (("eyes", body.EYES), ("mouth", body.MOUTHS)):
            has = {n for n, g in self.GROUP.items() if g == group}
            assert not has or has == set(names), "a face needs every one of " + ", ".join(names)
        self.SWAY = dict(sway or {})
        for bone, axes in body.breath.items():
            if bone in order:
                self.SWAY.setdefault(bone, axes)
        self.UPRIGHT = dict(upright or {})
        for bone in list(self.UPRIGHT) + list(self.LIGHT):
            assert bone in order, "the figure has no bone " + bone

    def layout(self):
        """Gives every box its corner on the atlas: boxes side by side on shelves, tallest first."""
        order = sorted(range(len(self.BOXES)), key=lambda i: -(texels(self.BOXES[i][3])[1] + texels(self.BOXES[i][3])[2]))
        x = y = shelf = 0
        uv = {}
        for i in order:
            w, h, d = texels(self.BOXES[i][3])
            bw, bh = 2 * (w + d), d + h
            if x + bw > self.ATLAS:
                x, y, shelf = 0, y + shelf + 1, 0
            uv[i] = (x, y)
            x += bw + 1
            shelf = max(shelf, bh)
        assert y + shelf <= self.ATLAS, "the atlas is full"
        return uv

    def paint_atlas(self, uv, path):
        im = Image.new("RGBA", (self.ATLAS, self.ATLAS), CLEAR)
        for i, (_, name, _, size, painter, _) in enumerate(self.BOXES):
            w, h, d = texels(size)
            for side, (x, y, fw, fh) in rects(*uv[i], w, h, d).items():
                px = painter(side, fw, fh)
                assert len(px) == fh and all(len(r) == fw for r in px), (name, side, fw, fh, len(px), len(px[0]))
                for yy in range(fh):
                    for xx in range(fw):
                        im.putpixel((x + xx, y + yy), px[yy][xx])
        im.save(path)
        return im
