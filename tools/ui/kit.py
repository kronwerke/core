"""A small pixel toolkit for the sprites and the mockups: an RGBA picture, hard edged shapes,
Bayer dithered ramps instead of gradients, the nine-slice the game draws, text in the game's font.

Coordinates are GUI pixels; rectangles are half open, [x0, x1) by [y0, y1). Nothing here
smooths: a colour is either there or not, and a ramp is bands of flat colour that dither
into each other on the 4x4 Bayer grid, as in the pack's menu art.
"""
import numpy as np
from PIL import Image

BAYER4 = (np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) + 0.5) / 16.0


def hexc(h, a=255):
    h = h.lstrip('#')
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (a,)


def cols(*hs):
    return [hexc(h) for h in hs]


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3)) + (a[3] if len(a) > 3 else 255,)


def rgba(c):
    return tuple(c) if len(c) == 4 else tuple(c) + (255,)


class Pix:
    def __init__(self, w, h, fill=None):
        self.a = np.zeros((h, w, 4), np.uint8)
        if fill is not None:
            self.a[:, :] = rgba(fill)

    @property
    def w(self):
        return self.a.shape[1]

    @property
    def h(self):
        return self.a.shape[0]

    @staticmethod
    def of(img):
        p = Pix(1, 1)
        p.a = np.array(img.convert('RGBA'))
        return p

    def copy(self):
        p = Pix(1, 1)
        p.a = self.a.copy()
        return p

    def crop(self, x0, y0, x1, y1):
        p = Pix(1, 1)
        p.a = self.a[y0:y1, x0:x1].copy()
        return p

    # ---- plain shapes ----------------------------------------------------------------------

    def _clip(self, x0, y0, x1, y1):
        return max(0, int(x0)), max(0, int(y0)), min(self.w, int(x1)), min(self.h, int(y1))

    def rect(self, x0, y0, x1, y1, c):
        x0, y0, x1, y1 = self._clip(x0, y0, x1, y1)
        if x1 > x0 and y1 > y0:
            c = rgba(c)
            if c[3] == 255 or c[3] == 0:
                # full colour, or a hole: both replace what is there
                self.a[y0:y1, x0:x1] = c
            else:
                self._blend(np.s_[y0:y1, x0:x1], c)

    def _blend(self, sl, c):
        reg = self.a[sl].astype(np.float32)
        al = c[3] / 255.0
        reg[..., :3] = reg[..., :3] * (1 - al) + np.array(c[:3], np.float32) * al
        reg[..., 3] = np.maximum(reg[..., 3], c[3]) if True else reg[..., 3]
        self.a[sl] = reg.astype(np.uint8)

    def px(self, x, y, c):
        x, y = int(x), int(y)
        if 0 <= x < self.w and 0 <= y < self.h:
            c = rgba(c)
            if c[3] == 255 or c[3] == 0:
                self.a[y, x] = c
            else:
                self._blend(np.s_[y:y + 1, x:x + 1], c)

    def hline(self, x0, x1, y, c):
        self.rect(x0, y, x1, y + 1, c)

    def vline(self, x, y0, y1, c):
        self.rect(x, y0, x + 1, y1, c)

    def frame(self, x0, y0, x1, y1, c):
        self.hline(x0, x1, y0, c)
        self.hline(x0, x1, y1 - 1, c)
        self.vline(x0, y0, y1, c)
        self.vline(x1 - 1, y0, y1, c)

    def line(self, x0, y0, x1, y1, c):
        """Bresenham, one pixel wide."""
        x0, y0, x1, y1 = int(round(x0)), int(round(y0)), int(round(x1)), int(round(y1))
        dx, dy = abs(x1 - x0), -abs(y1 - y0)
        sx, sy = (1 if x0 < x1 else -1), (1 if y0 < y1 else -1)
        err = dx + dy
        while True:
            self.px(x0, y0, c)
            if x0 == x1 and y0 == y1:
                break
            e2 = 2 * err
            if e2 >= dy:
                err += dy
                x0 += sx
            if e2 <= dx:
                err += dx
                y0 += sy

    def grid(self):
        yy, xx = np.mgrid[0:self.h, 0:self.w]
        return xx, yy

    def mask(self, m, c):
        c = rgba(c)
        if c[3] == 255:
            self.a[m] = c
        else:
            reg = self.a[m].astype(np.float32)
            al = c[3] / 255.0
            reg[:, :3] = reg[:, :3] * (1 - al) + np.array(c[:3], np.float32) * al
            reg[:, 3] = np.maximum(reg[:, 3], c[3])
            self.a[m] = reg.astype(np.uint8)

    def mask_at(self, m, x, y, c):
        """A small boolean mask with its corner at x, y."""
        h, w = m.shape
        x0, y0, x1, y1 = max(0, x), max(0, y), min(self.w, x + w), min(self.h, y + h)
        if x1 <= x0 or y1 <= y0:
            return
        sub = m[y0 - y:y1 - y, x0 - x:x1 - x]
        self.a[y0:y1, x0:x1][sub] = rgba(c)

    def disc(self, cx, cy, r, c, ry=None):
        xx, yy = self.grid()
        ry = r if ry is None else ry
        self.mask(((xx - cx) / r) ** 2 + ((yy - cy) / ry) ** 2 <= 1.0, c)

    def ring(self, cx, cy, r0, r1, c):
        xx, yy = self.grid()
        d = np.hypot(xx - cx, yy - cy)
        self.mask((d <= r1) & (d > r0), c)

    def poly(self, pts, c):
        from PIL import ImageDraw
        im = Image.new('1', (self.w, self.h), 0)
        ImageDraw.Draw(im).polygon([(int(round(x)), int(round(y))) for x, y in pts], fill=1)
        self.mask(np.array(im, bool), c)

    # ---- dithered ramps ---------------------------------------------------------------------

    def ramp(self, m, colours, t, soft=0.35):
        """Bands of the colours along t (0..1 per pixel); soft is the share of a band that dithers into the next."""
        xx, yy = self.grid()
        bayer = BAYER4[yy % 4, xx % 4]
        t = np.clip(np.broadcast_to(np.asarray(t, float), (self.h, self.w)), 0, 1)
        n = len(colours)
        f = t * (n - 1)
        lo = np.clip(np.floor(f).astype(int), 0, n - 1)
        frac = f - lo
        up = (np.clip((frac - 0.5) / soft + 0.5, 0, 1) > bayer) if soft > 0 else frac >= 0.5
        idx = np.clip(lo + up, 0, n - 1)
        pal = np.array([rgba(c) for c in colours], np.uint8)
        self.a[m] = pal[idx][m]

    def dither(self, m, c1, c2, t):
        """c2 where t beats the Bayer threshold, else c1."""
        xx, yy = self.grid()
        bayer = BAYER4[yy % 4, xx % 4]
        pick = np.broadcast_to(np.asarray(t, float), (self.h, self.w)) > bayer
        self.a[m & ~pick] = rgba(c1)
        self.a[m & pick] = rgba(c2)

    def rmask(self, x0, y0, x1, y1):
        m = np.zeros((self.h, self.w), bool)
        x0, y0, x1, y1 = self._clip(x0, y0, x1, y1)
        m[y0:y1, x0:x1] = True
        return m

    # ---- putting pictures together ------------------------------------------------------------

    def blit(self, src, x, y, alpha=1.0):
        """Draws src (Pix) with its corner at x, y; its alpha blends as the game's GUI blend does."""
        s = src.a if isinstance(src, Pix) else src
        h, w = s.shape[:2]
        x, y = int(x), int(y)
        x0, y0, x1, y1 = max(0, x), max(0, y), min(self.w, x + w), min(self.h, y + h)
        if x1 <= x0 or y1 <= y0:
            return
        sub = s[y0 - y:y1 - y, x0 - x:x1 - x].astype(np.float32)
        dst = self.a[y0:y1, x0:x1].astype(np.float32)
        al = sub[..., 3:4] / 255.0 * alpha
        dst[..., :3] = dst[..., :3] * (1 - al) + sub[..., :3] * al
        dst[..., 3:4] = np.maximum(dst[..., 3:4], al * 255)
        self.a[y0:y1, x0:x1] = dst.astype(np.uint8)

    def tile(self, src, x0, y0, x1, y1, ox=0, oy=0):
        """Fills the rectangle with src repeated from its corner (the way a tiled sprite fills)."""
        s = src.a if isinstance(src, Pix) else src
        h, w = s.shape[:2]
        x0, y0, x1, y1 = int(x0), int(y0), int(x1), int(y1)
        if x1 <= x0 or y1 <= y0:
            return
        reps = ((y1 - y0 + oy) // h + 2, (x1 - x0 + ox) // w + 2)
        big = np.tile(s, (reps[0], reps[1], 1))[oy:oy + y1 - y0, ox:ox + x1 - x0]
        p = Pix(1, 1)
        p.a = big
        self.blit(p, x0, y0)

    def nine(self, src, x, y, w, h, border):
        """GuiGraphics.blitNineSlicedSprite: corners as they are, edges and middle tiled."""
        s = src.a if isinstance(src, Pix) else src
        sh, sw = s.shape[:2]
        l, t, r, b = border if isinstance(border, (tuple, list)) else (border,) * 4
        cw, ch = sw - l - r, sh - t - b
        parts = [
            (0, 0, l, t, x, y, l, t), (sw - r, 0, r, t, x + w - r, y, r, t),
            (0, sh - b, l, b, x, y + h - b, l, b), (sw - r, sh - b, r, b, x + w - r, y + h - b, r, b),
            (l, 0, cw, t, x + l, y, w - l - r, t), (l, sh - b, cw, b, x + l, y + h - b, w - l - r, b),
            (0, t, l, ch, x, y + t, l, h - t - b), (sw - r, t, r, ch, x + w - r, y + t, r, h - t - b),
            (l, t, cw, ch, x + l, y + t, w - l - r, h - t - b),
        ]
        for sx, sy, sw_, sh_, dx, dy, dw, dh in parts:
            if sw_ <= 0 or sh_ <= 0 or dw <= 0 or dh <= 0:
                continue
            piece = s[sy:sy + sh_, sx:sx + sw_]
            self.tile(piece, dx, dy, dx + dw, dy + dh)

    def text(self, font, s, x, y, c, shadow=False, bold=False):
        return font.draw(self, s, x, y, rgba(c), shadow, bold)

    def outline(self, c, inner=False):
        """A one pixel line around everything that has alpha (outside it, or along its inside)."""
        al = self.a[..., 3] > 0
        p = np.pad(al, 1)
        anyn = p[:-2, 1:-1] | p[2:, 1:-1] | p[1:-1, :-2] | p[1:-1, 2:]
        alln = p[:-2, 1:-1] & p[2:, 1:-1] & p[1:-1, :-2] & p[1:-1, 2:]
        m = (al & ~alln) if inner else (~al & anyn)
        self.a[m] = rgba(c)

    def image(self, scale=1):
        im = Image.fromarray(self.a, 'RGBA')
        return im.resize((self.w * scale, self.h * scale), Image.NEAREST) if scale != 1 else im

    def save(self, path, scale=1):
        self.image(scale).save(path, optimize=True)


def seamless_noise(w, h, seed):
    """Values in 0..1 that repeat every w by h, for textures that tile without a seam."""
    rng = np.random.default_rng(seed)
    out = np.zeros((h, w))
    for period, amp in ((max(2, w // 2), 1.0), (max(2, w // 4), 0.5), (max(2, w // 8), 0.25)):
        gx, gy = max(1, w // period), max(1, h // period)
        g = rng.uniform(0, 1, (gy, gx))
        yy, xx = np.mgrid[0:h, 0:w]
        fx, fy = xx / w * gx, yy / h * gy
        x0, y0 = np.floor(fx).astype(int), np.floor(fy).astype(int)
        tx, ty = fx - x0, fy - y0
        tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
        x1, y1 = (x0 + 1) % gx, (y0 + 1) % gy
        x0, y0 = x0 % gx, y0 % gy
        out += amp * ((g[y0, x0] * (1 - tx) + g[y0, x1] * tx) * (1 - ty) + (g[y1, x0] * (1 - tx) + g[y1, x1] * tx) * ty)
    return out / 1.75
