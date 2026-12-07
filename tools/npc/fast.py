"""Draws a villager the way the game draws an entity: flat faces, the texture's pixels sharp,
one brightness per face from the game's two entity lights. No ray tracing, no noise: a frame
takes about a second on two cores, and what it shows is close to what the client will show.

    python3 fast.py KIND OUT_DIR --turn [N]              N views round the figure at rest, one sheet
    python3 fast.py KIND OUT_DIR --card [FONT_DIR]       the figure's sheet: front, side, back, three-quarter, the face close up
    python3 fast.py KIND OUT_DIR --faces                 the face close up with every pair of eyes and every mouth
    python3 fast.py KIND,KIND OUT_DIR --lineup [FONT_DIR]   several villagers side by side at one scale, their names under them
    python3 fast.py KIND OUT_DIR --still SECONDS         one frame of the villager's line (--line NAME, the first if left out)
    python3 fast.py KIND OUT_DIR --clip FONT_DIR         the whole line with speech box and sound
    python3 fast.py KIND OUT_DIR --anim NAME --sheet [N] N moments of one of the things it does by itself, one sheet
    python3 fast.py KIND OUT_DIR --anim NAME --clip      that movement as a clip (no voice, no speech box); A+B+C joins several
                                                         (--wide: the whole figure and what happens at its feet and above it)

The stage (snow, spruces, dusk) is this script's own; in the game the world is there already.
FONT_DIR is the game's jar unpacked (see compose.py); without it names are set in a plain font.
"""
import math
import os
import subprocess
import sys
import time

import numpy as np
from PIL import Image, ImageDraw, ImageFont

import anim
import compose
import villagers
from kit import rects, texels

W, H, SS = 1280, 720, 2                        # the picture, and how many times finer it is drawn before it is shrunk
LENS = 50 / 36.0                               # focal length over sensor width
SUN = np.array([-0.42, -0.5, 0.76])            # towards the light, for shadows on the ground (x right, y away, z up)
SUN /= np.linalg.norm(SUN)
# the game's entity lighting: two lights and a floor of brightness (model axes)
LIGHTS = [np.array(v) / np.linalg.norm(v) for v in ((0.2, 1.0, -0.7), (-0.2, 1.0, 0.7))]
FACES = ("front", "back", "right", "left", "top", "bottom")
CAMERA = (   # a plain view for looking at a movement: time, eye, target (metres: x to the right, y away, z up)
    (0.0, (2.0, -6.4, 1.95), (0.3, 0, 1.8)),
    (60.0, (2.0, -6.4, 1.95), (0.3, 0, 1.8)),
)
WIDE = (     # the whole figure, from the snow at its feet to well above its head (--wide)
    (0.0, (1.9, -8.6, 1.9), (0.2, -0.3, 1.55)),
    (60.0, (1.9, -8.6, 1.9), (0.2, -0.3, 1.55)),
)


def to_world(p):
    """Model units (x left, y up, z back) to stage metres (x right, y away, z up)."""
    return np.stack([p[..., 0], p[..., 2], p[..., 1]], axis=-1) / 16.0


class Boxes:
    """The figure's boxes as corners and texture rectangles, ready to be placed pose by pose."""

    def __init__(self, figure, atlas_path):
        self.figure = figure
        uv = figure.layout()
        figure.paint_atlas(uv, atlas_path)
        self.atlas = np.asarray(Image.open(atlas_path).convert("RGBA"), dtype=np.float32)
        self.items = []
        for i, (bone, name, corner, size, _, glow) in enumerate(figure.BOXES):
            x0, y0, z0 = corner
            x1, y1, z1 = x0 + size[0], y0 + size[1], z0 + size[2]
            quads = {   # as seen from outside, from the top left corner clockwise
                'front': [(x0, y1, z0), (x1, y1, z0), (x1, y0, z0), (x0, y0, z0)],
                'back': [(x1, y1, z1), (x0, y1, z1), (x0, y0, z1), (x1, y0, z1)],
                'right': [(x0, y1, z1), (x0, y1, z0), (x0, y0, z0), (x0, y0, z1)],
                'left': [(x1, y1, z0), (x1, y1, z1), (x1, y0, z1), (x1, y0, z0)],
                'top': [(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)],
                'bottom': [(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)],
            }
            rc = rects(*uv[i], *texels(size))
            local = np.array([quads[f] for f in FACES], dtype=float) - np.array(figure.PIVOT[bone], dtype=float)
            rect = np.array([rc[f] for f in FACES], dtype=float)
            overlay = figure.GROUP.get(name)
            self.items.append((bone, name, local, rect, glow, overlay))

    def quads(self, pose):
        """Every face in the world for a pose: corners (4x3, stage metres), texture rectangle, brightness."""
        world = anim.place(self.figure, pose)
        out = []
        for bone, name, local, rect, glow, overlay in self.items:
            if overlay and name not in pose["shown"]:
                continue
            r, o = world[bone]
            pts = local @ r.T + o                                  # 6 faces x 4 corners x 3
            for f in range(6):
                q = pts[f]
                n = np.cross(q[1] - q[0], q[3] - q[0])
                n /= np.linalg.norm(n) + 1e-9
                shade = min(1.0, 0.5 + 0.6 * max(0.0, float(n @ LIGHTS[0])) + 0.6 * max(0.0, float(n @ LIGHTS[1])))
                if glow:                                           # gives light: full brightness on every side, more on a light that glows
                    shade = 1.0 + (0.6 * pose["value"].get("glow", 0.0) if bone in self.figure.LIGHT else 0.0)
                out.append((to_world(q), rect[f], shade, None))
        return out, world

    def lights(self, pose, world):
        """Where each light shines from in a pose: the middle of its glowing boxes that are drawn (model units), and its colour."""
        out = []
        for light, colour in self.figure.LIGHT.items():
            mids = [world[bone][0] @ local.reshape(-1, 3).mean(axis=0) + world[bone][1] for bone, name, local, _, glow, overlay in self.items
                    if bone == light and glow and (not overlay or name in pose["shown"])]
            if mids:
                out.append((np.mean(mids, axis=0), colour))
        return out


def spruces():
    """The stage's trees as plain boxes: (corners 4x3, colour)."""
    out = []
    wood, green, dark, snow = (74, 51, 34), (31, 74, 58), (22, 58, 48), (238, 245, 255)
    def block(x, y, z, w, h, d, k, col):
        x0, y0, z0, x1, y1, z1 = x * k, y * k, z * k, (x + w) * k, (y + h) * k, (z + d) * k
        quads = [[(x0, y1, z0), (x1, y1, z0), (x1, y0, z0), (x0, y0, z0)], [(x1, y1, z1), (x0, y1, z1), (x0, y0, z1), (x1, y0, z1)],
                 [(x0, y1, z1), (x0, y1, z0), (x0, y0, z0), (x0, y0, z1)], [(x1, y1, z0), (x1, y1, z1), (x1, y0, z1), (x1, y0, z0)],
                 [(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)]]
        for q, lum in zip(quads, (0.8, 0.62, 0.7, 0.58, 1.0)):
            p = np.array(q, dtype=float)
            out.append((np.stack([p[:, 0], p[:, 2], p[:, 1]], axis=-1), None, lum, col))
    for x, z, k in ((-52, 34, .24), (60, 40, .24), (-36, 62, .26), (30, 70, .28), (-10, 100, .3), (78, 86, .26), (-90, 80, .28), (48, 126, .32), (-58, 134, .32),
                    (112, 112, .3), (-128, 118, .3), (8, 176, .34), (-22, 150, .3), (140, 160, .34), (-150, 170, .34)):
        block(x - 1, 0, z - 1, 2, 5, 2, k, wood)
        y = 4
        for i, w in enumerate((12, 10, 8, 6, 4, 2)):
            block(x - w / 2, y, z - w / 2, w, 3, w, k, green if i % 2 == 0 else dark)
            block(x - w / 2, y + 3, z - w / 2, w, 1, w, k, snow)
            y += 3 if w > 4 else 4
        block(x - 0.5, y, z - 0.5, 1, 2, 1, k, snow)
    return out


SNOW_TONES = np.array([(242, 247, 255), (234, 242, 253), (224, 235, 249), (251, 253, 255)], dtype=np.float32)
SNOW = SNOW_TONES[np.array([[(0 if k > 3 and k != 8 else 3 if k == 0 else 2 if k == 1 else 1) for k in [(((x * 73856093) ^ (y * 19349663) ^ 6442450944) >> 3) % 11 for x in range(32)]] for y in range(32)])]
SKY = (np.array([0.0, 0.09, 0.32, 1.0]), np.array([(150, 172, 206), (84, 112, 170), (36, 48, 100), (30, 40, 90)], dtype=np.float32))
FOG = np.array((176, 192, 220), dtype=np.float32)


class Canvas:
    def __init__(self, eye, look, w=W, h=H, ss=SS, plain=None):
        self.w, self.h = w * ss, h * ss
        self.ss = ss
        self.eye = np.array(eye, dtype=float)
        f = np.array(look, dtype=float) - self.eye
        self.f = f / np.linalg.norm(f)
        r = np.cross(self.f, (0, 0, 1.0))
        self.r = r / np.linalg.norm(r)
        self.u = np.cross(self.r, self.f)
        self.focal = LENS * self.w
        self.plain = plain
        self.backdrop()

    def backdrop(self):
        """Sky and ground for every pixel, and how far away the ground is."""
        xs = (np.arange(self.w, dtype=np.float32) + 0.5 - self.w / 2) / self.focal
        ys = (self.h / 2 - np.arange(self.h, dtype=np.float32) - 0.5) / self.focal
        dz = self.f[2] + xs[None, :] * self.r[2] + ys[:, None] * self.u[2]
        dx = self.f[0] + xs[None, :] * self.r[0] + ys[:, None] * self.u[0]
        dy = self.f[1] + xs[None, :] * self.r[1] + ys[:, None] * self.u[1]
        length = np.sqrt(dx * dx + dy * dy + dz * dz)
        if self.plain is not None:
            floor, wall = self.plain
            self.rgb = np.where((dz < 0)[..., None], np.array(floor, dtype=np.float32), np.array(wall, dtype=np.float32)) * np.ones((self.h, self.w, 1), dtype=np.float32)
            self.depth = np.where(dz < 0, -self.eye[2] / np.minimum(dz, -1e-6), 1e9).astype(np.float32)
            self.ground = dz < 0
            return
        elev = np.clip(dz / length, 0, 1)
        stops, cols = SKY
        sky = np.stack([np.interp(elev, stops, cols[:, c]) for c in range(3)], axis=-1).astype(np.float32)
        t = -self.eye[2] / np.minimum(dz, -1e-6)
        gx, gy = self.eye[0] + t * dx, self.eye[1] + t * dy
        tex = SNOW[np.floor(gy * 16).astype(np.int64) % 32, np.floor(gx * 16).astype(np.int64) % 32]
        haze = (1 - np.exp(-np.clip(t, 0, 400) / 70.0))[..., None]
        ground = tex * (1 - haze) + FOG * haze
        self.ground = dz < 0
        self.rgb = np.where(self.ground[..., None], ground, sky).astype(np.float32)
        self.depth = np.where(self.ground, t, 1e9).astype(np.float32)

    def project(self, pts):
        d = pts - self.eye
        z = d @ self.f
        return np.stack([self.w / 2 + self.focal * (d @ self.r) / z, self.h / 2 - self.focal * (d @ self.u) / z, z], axis=-1)

    def shadows(self, quads):
        """What the faces cast on the ground, as seen from the light: one flat shade, no soft edge."""
        mask = np.zeros((self.h, self.w), dtype=bool)
        for q, _, _, _ in quads:
            if q[:, 2].max() < 0.02:               # lying flat on the snow: its shadow would be its own square, clear pixels and all
                continue
            flat = q - SUN * (q[:, 2:3] / SUN[2])
            p = self.project(flat)
            if (p[:, 2] <= 0.1).any():
                continue
            for a, b, c in ((0, 1, 2), (0, 2, 3)):
                self.fill(mask, p[[a, b, c], :2])
        on = mask & self.ground
        self.rgb[on] = self.rgb[on] * np.array((0.70, 0.76, 0.90), dtype=np.float32)

    def fill(self, mask, tri):
        x0, x1 = max(0, int(math.floor(tri[:, 0].min()))), min(self.w - 1, int(math.ceil(tri[:, 0].max())))
        y0, y1 = max(0, int(math.floor(tri[:, 1].min()))), min(self.h - 1, int(math.ceil(tri[:, 1].max())))
        if x1 < x0 or y1 < y0:
            return
        px, py = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
        (ax, ay), (bx, by), (cx, cy) = tri
        area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
        if abs(area) < 1e-9:
            return
        w0 = ((bx - px) * (cy - py) - (by - py) * (cx - px)) / area
        w1 = ((cx - px) * (ay - py) - (cy - py) * (ax - px)) / area
        mask[y0:y1 + 1, x0:x1 + 1] |= (w0 >= 0) & (w1 >= 0) & (1 - w0 - w1 >= 0)

    def draw(self, quads, atlas):
        for q, rect, shade, colour in quads:
            p = self.project(q)
            if (p[:, 2] <= 0.1).any():
                continue
            if rect is not None:
                rx, ry, rw, rh = rect
                uv = np.array([(rx, ry), (rx + rw, ry), (rx + rw, ry + rh), (rx, ry + rh)])
            for a, b, c in ((0, 1, 2), (0, 2, 3)):
                tri = p[[a, b, c]]
                x0, x1 = max(0, int(math.floor(tri[:, 0].min()))), min(self.w - 1, int(math.ceil(tri[:, 0].max())))
                y0, y1 = max(0, int(math.floor(tri[:, 1].min()))), min(self.h - 1, int(math.ceil(tri[:, 1].max())))
                if x1 < x0 or y1 < y0:
                    continue
                px, py = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
                (ax, ay, az), (bx, by, bz), (cx, cy, cz) = tri
                area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
                if abs(area) < 1e-9:
                    continue
                w0 = ((bx - px) * (cy - py) - (by - py) * (cx - px)) / area
                w1 = ((cx - px) * (ay - py) - (cy - py) * (ax - px)) / area
                w2 = 1 - w0 - w1
                inside = (w0 >= 0) & (w1 >= 0) & (w2 >= 0)
                if not inside.any():
                    continue
                iz = w0 / az + w1 / bz + w2 / cz
                z = 1 / iz
                view = self.depth[y0:y1 + 1, x0:x1 + 1]
                ok = inside & (z < view)
                if rect is not None:
                    (ua, va), (ub, vb), (uc, vc) = uv[[a, b, c]]
                    tu = (w0 * ua / az + w1 * ub / bz + w2 * uc / cz) * z
                    tv = (w0 * va / az + w1 * vb / bz + w2 * vc / cz) * z
                    tu = np.clip(tu, rx, rx + rw - 1e-3).astype(np.int64)
                    tv = np.clip(tv, ry, ry + rh - 1e-3).astype(np.int64)
                    texel = atlas[tv, tu]
                    ok &= texel[..., 3] > 127
                    col = texel[..., :3] * shade
                else:
                    col = np.array(colour, dtype=np.float32) * shade
                    haze = (1 - np.exp(-np.clip(z, 0, 400) / 170.0))[..., None]
                    col = col * (1 - haze) + FOG * haze
                if not ok.any():
                    continue
                self.rgb[y0:y1 + 1, x0:x1 + 1][ok] = (col[ok] if col.ndim == 3 else col)
                view[ok] = z[ok]

    def glow(self, at, strength, colour):
        """Light round what shines, laid over the picture."""
        if strength <= 0.01:
            return
        p = self.project(at[None, :])[0]
        if p[2] <= 0.1:
            return
        rad = self.focal * 0.55 / p[2]
        x0, x1, y0, y1 = max(0, int(p[0] - rad)), min(self.w, int(p[0] + rad)), max(0, int(p[1] - rad)), min(self.h, int(p[1] + rad))
        if x1 <= x0 or y1 <= y0:
            return
        px, py = np.meshgrid(np.arange(x0, x1) + 0.5, np.arange(y0, y1) + 0.5)
        d = np.sqrt((px - p[0]) ** 2 + (py - p[1]) ** 2) / rad
        k = (np.clip(1 - d, 0, 1) ** 2 * 0.75 * strength)[..., None]
        self.rgb[y0:y1, x0:x1] += (np.array(colour, dtype=np.float32) - self.rgb[y0:y1, x0:x1] * 0.3) * k

    def image(self):
        a = np.clip(self.rgb, 0, 255).reshape(self.h // self.ss, self.ss, self.w // self.ss, self.ss, 3).mean(axis=(1, 3))
        return Image.fromarray(a.astype(np.uint8), "RGB")


def camera_at(t, keys):
    eye = [anim.curve([(k[0], k[1][i]) for k in keys], t) for i in range(3)]
    look = [anim.curve([(k[0], k[2][i]) for k in keys], t) for i in range(3)]
    return eye, look


def frame(boxes, trees, tr, t, w=W, h=H, camera=CAMERA, ss=SS):
    pose = tr.at(t)
    quads, world = boxes.quads(pose)
    c = Canvas(*camera_at(t, camera), w, h, ss)
    c.shadows(quads + trees)
    c.draw(trees, None)
    c.draw(quads, boxes.atlas)
    for at, colour in boxes.lights(pose, world):
        c.glow(to_world(at), pose["value"].get("glow", 0.0), colour)
    return c.image()


BLUE = ((39, 49, 95), (58, 70, 124))           # the studio's floor and wall
DARK = ((27, 28, 33), (40, 41, 48))            # the same, neutral


def view(boxes, pose, angle, w=420, h=620, plain=BLUE, look=1.42, zoom=1.0, ss=SS):
    """The figure in a plain room from `angle` degrees round it (0: from the front, 90: from its left), looking at a height in metres."""
    quads, _ = boxes.quads(pose)
    a = math.radians(angle)
    c = Canvas((7.6 * math.sin(a), -7.6 * math.cos(a), look + 0.48), (0, 0, look), w, h, ss, plain=plain)
    c.focal = 70 / 36.0 * 1.72 * zoom * c.h * 420 / 620
    c.backdrop()
    c.shadows(quads)
    c.draw(quads, boxes.atlas)
    return c.image()


def turn(boxes, tr, n, out):
    sheet = Image.new("RGB", (420 * n, 620))
    for i in range(n):
        sheet.paste(view(boxes, tr.at(0), 360 * i / n), (i * 420, 0))
    sheet.save(out)


def height(boxes, pose):
    """How high the figure stands in a pose, in metres."""
    return max(q[:, 2].max() for q, _, _, _ in boxes.quads(pose)[0])


def fit(metres, fill=0.86):
    """The zoom at which something that high fills that much of a view's height."""
    return fill / (70 / 36.0 * 1.72 * 420 / 620 / 7.6 * metres)


def close_up(boxes, pose, angle=0, size=620, plain=DARK):
    """The head, filling the picture."""
    return view(boxes, pose, angle, size, size, plain, look=(boxes.figure.PIVOT["head"][1] + 4.8) / 16.0, zoom=2.9)


def label(im, text, x, y, letters=None, colour=(236, 238, 245, 255)):
    """A name with its middle at x and its top at y: in the game's letters if they are at hand."""
    d = ImageDraw.Draw(im)
    if letters:
        letters.draw(d, x - letters.width(text) * 3 // 2, y, text, colour, 3)
    else:
        font = ImageFont.load_default(26)
        d.text((x - d.textlength(text, font=font) / 2, y), text, fill=colour, font=font)


def card(boxes, villager, out, letters=None):
    """The figure's sheet: front, from its left, back, three-quarter, and the face."""
    pose = villager.rest().at(0)
    w, h, foot = 460, 620, 56
    tall = height(boxes, pose)
    sheet = Image.new("RGB", (w * 4 + h, h + foot), DARK[0])
    for i, (angle, name) in enumerate(((0, "front"), (90, "side"), (180, "back"), (-35, "three-quarter"))):
        sheet.paste(view(boxes, pose, angle, w, h, DARK, look=tall / 2, zoom=fit(tall)), (i * w, 0))
        label(sheet, name, i * w + w // 2, h + 14, letters, (150, 154, 170, 255))
    sheet.paste(close_up(boxes, pose, -12, plain=(DARK[1], DARK[1])), (w * 4, 0))
    label(sheet, villager.NAME, w * 4 + h // 2, h + 14, letters)
    sheet.save(out)


def faces(boxes, villager, out):
    """The face with every pair of eyes and every mouth, and a few of both together."""
    figure = boxes.figure
    eyes = [n for n, g in figure.GROUP.items() if g == "eyes"]
    mouths = [n for n, g in figure.GROUP.items() if g == "mouth"]
    looks = [()] + [(e,) for e in eyes] + [(m,) for m in mouths] + [("eyes_happy", "mouth_grin"), ("eyes_wide", "mouth_o"), ("eyes_half", "mouth_pout")]
    per, size = 6, 300
    sheet = Image.new("RGB", (per * size, ((len(looks) + per - 1) // per) * size))
    for n, shown in enumerate(looks):
        pose = villager.rest().at(0)
        pose["rot"]["head"] = [0, 0, 0]
        pose["shown"] = set(shown)
        sheet.paste(close_up(boxes, pose, 0, size, BLUE), ((n % per) * size, (n // per) * size))
    sheet.save(out)


def lineup(kinds, out_dir, out, letters=None):
    """Several villagers at rest, side by side at one scale, seen from the front right."""
    w, h, foot = 520, 700, 64
    sheet = Image.new("RGB", (w * len(kinds), h + foot), DARK[0])
    cast = [villagers.load(kind) for kind in kinds]
    stand = [Boxes(v.FIGURE, os.path.join(out_dir, v.FIGURE.kind + ".png")) for v in cast]
    tall = max(height(boxes, v.rest().at(0)) for v, boxes in zip(cast, stand))
    for i, (v, boxes) in enumerate(zip(cast, stand)):
        sheet.paste(view(boxes, v.rest().at(0), -30, w, h, DARK, look=tall / 2, zoom=fit(tall)), (i * w, 0))
        label(sheet, v.NAME, i * w + w // 2, h + 16, letters)
    sheet.save(out)


def main():
    kind, out = sys.argv[1], sys.argv[2]
    os.makedirs(out, exist_ok=True)

    def after(flag):
        i = sys.argv.index(flag)
        return sys.argv[i + 1] if len(sys.argv) > i + 1 and not sys.argv[i + 1].startswith("--") else None

    if "--lineup" in sys.argv:
        font = after("--lineup")
        lineup(kind.split(","), out, os.path.join(out, "lineup.png"), compose.Letters(font) if font else None)
        return
    villager = villagers.load(kind)
    boxes = Boxes(villager.FIGURE, os.path.join(out, kind + ".png"))
    if "--turn" in sys.argv:
        turn(boxes, villager.rest(), int(after("--turn") or 4), os.path.join(out, kind + "-turn.png"))
        return
    if "--card" in sys.argv:
        font = after("--card")
        card(boxes, villager, os.path.join(out, kind + "-card.png"), compose.Letters(font) if font else None)
        return
    if "--faces" in sys.argv:
        faces(boxes, villager, os.path.join(out, kind + "-faces.png"))
        return
    trees = spruces()
    if "--anim" in sys.argv:
        name = sys.argv[sys.argv.index("--anim") + 1]
        tr = villagers.act(villager, name.split("+")[0])
        camera = WIDE if "--wide" in sys.argv else CAMERA
        if "--sheet" in sys.argv:
            i = sys.argv.index("--sheet")
            n = int(sys.argv[i + 1]) if len(sys.argv) > i + 1 and sys.argv[i + 1].isdigit() else 12
            w, h, cols = 400, 400, 6
            t0, t1 = (float(v) for v in sys.argv[sys.argv.index("--span") + 1:][:2]) if "--span" in sys.argv else (0.0, tr.seconds)
            sheet = Image.new("RGB", (w * cols, h * ((n + cols - 1) // cols)))
            for k in range(n):
                t = t0 + (t1 - t0) * k / (n - 1)
                sheet.paste(frame(boxes, [], tr, t, w, h, camera, 1), ((k % cols) * w, (k // cols) * h))
            sheet.save(os.path.join(out, name + "-sheet.png"))
            return
        # a clip: one movement, or several joined by "+" with a breath of rest between them
        fps, shots = 24, []
        for part in name.split("+"):
            one = villagers.act(villager, part)
            shots += [(one, n / fps) for n in range(int(one.seconds * fps))] + [(villagers.act(villager, part), 0.0)] * (14 if "+" in name else 0)
        frames = os.path.join(out, "frames-" + name)
        os.makedirs(frames, exist_ok=True)
        began = time.time()
        for n, (one, t) in enumerate(shots):
            im = frame(boxes, trees, one, t, camera=camera).convert("RGBA")
            compose.snow(im, n / fps)
            im.convert("RGB").save(os.path.join(frames, "f_%04d.png" % (n + 1)), compress_level=1)
        print("%d frames in %.0f s" % (len(shots), time.time() - began))
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-framerate", str(fps), "-i", os.path.join(frames, "f_%04d.png"), "-c:v", "libx264", "-pix_fmt", "yuv420p",
                        "-crf", "16", "-preset", "slow", "-movflags", "+faststart", os.path.join(out, kind + "-" + name.replace("+", "-") + ".mp4")], check=True)
        return
    name = after("--line") if "--line" in sys.argv else next(iter(villager.LINES))
    line = villager.LINES[name]
    tr = line.build()
    if "--still" in sys.argv:
        t = float(sys.argv[sys.argv.index("--still") + 1])
        began = time.time()
        frame(boxes, trees, tr, t, camera=line.CAMERA).save(os.path.join(out, "still_%05.2f.png" % t))
        print("%.2f s" % (time.time() - began))
        return
    letters = compose.Letters(sys.argv[sys.argv.index("--clip") + 1])
    fps = 24
    frames = os.path.join(out, "final")
    os.makedirs(frames, exist_ok=True)
    began = time.time()
    for n in range(int(line.SECONDS * fps)):
        t = n / fps
        im = frame(boxes, trees, tr, t, camera=line.CAMERA).convert("RGBA")
        compose.snow(im, t)
        compose.speech_box(im, letters, t, villager.NAME, line.TEXT, line.WORDS, line.PAGES, line.LEAD)
        im.convert("RGB").save(os.path.join(frames, "f_%04d.png" % (n + 1)), compress_level=1)
    print("%d frames in %.0f s" % (int(line.SECONDS * fps), time.time() - began))
    here = os.path.dirname(os.path.abspath(__file__))
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-framerate", str(fps), "-i", os.path.join(frames, "f_%04d.png"), "-itsoffset", str(line.LEAD),
                    "-i", os.path.join(here, line.AUDIO), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "16", "-preset", "slow", "-c:a", "aac", "-b:a", "160k",
                    "-t", str(line.SECONDS), "-movflags", "+faststart", os.path.join(out, kind + "-" + name + ".mp4")], check=True)


if __name__ == "__main__":
    main()
