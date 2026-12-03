"""What lies over a drawn frame: snowfall and the speech box with the line appearing word by
word, in the game's own letters.

The game's font files are not kept with these tools: `Letters(root)` reads them as they lie in
the game's jar (assets/minecraft/font/include/default.json and the sheets it names).
"""
import json
import math
import os

from PIL import Image, ImageDraw

GUI = 3                                        # one pixel of the interface is three of the picture


class Letters:
    """The game's bitmap font: every provider's sheet cut into glyphs."""

    def __init__(self, root):
        self.glyphs = {}
        spec = json.load(open(os.path.join(root, "assets/minecraft/font/include/default.json")))
        for p in reversed(spec["providers"]):          # earlier providers win
            if p["type"] != "bitmap":
                continue
            sheet = Image.open(os.path.join(root, "assets/minecraft/textures", p["file"].split(":")[1])).convert("RGBA")
            rows = p["chars"]
            cw, ch = sheet.size[0] // len(rows[0]), sheet.size[1] // len(rows)
            for r, row in enumerate(rows):
                for c, char in enumerate(row):
                    if char in ("\u0000", " "):
                        continue
                    cell = sheet.crop((c * cw, r * ch, (c + 1) * cw, (r + 1) * ch))
                    dots = [(x, y) for y in range(ch) for x in range(cw) if cell.getpixel((x, y))[3] > 0]
                    if dots:
                        self.glyphs[char] = (dots, max(x for x, _ in dots) + 1, p["ascent"])

    def width(self, text):
        return sum(4 if ch == " " else self.glyphs[ch][1] + 1 for ch in text)

    def draw(self, d, x, y, text, colour, k=GUI, shadow=True, bold=False):
        """Writes text with its line's top at y; returns where it ends."""
        for ch in text:
            if ch == " ":
                x += 4 * k
                continue
            dots, w, ascent = self.glyphs[ch]
            top = y + (7 - ascent) * k
            for layer, col in ((1, tuple(v // 4 for v in colour[:3]) + (255,)), (0, colour)) if shadow else ((0, colour),):
                for gx, gy in dots:
                    for b in range(2 if bold else 1):
                        px, py = x + (gx + layer + b) * k, top + (gy + layer) * k
                        d.rectangle((px, py, px + k - 1, py + k - 1), fill=col)
            x += (w + 1 + (1 if bold else 0)) * k
        return x


def rnd(i, salt):
    return (((i + 1) * 73856093) ^ (salt * 19349663)) % 10007 / 10007.0


def snow(im, t):
    w, h = im.size
    layer = Image.new("RGBA", im.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    for i in range(150):
        far = i % 3 == 0
        speed = (38 + 50 * rnd(i, 1)) * (0.6 if far else 1.0)
        x = (rnd(i, 2) * (w + 80) + (16 if far else 28) * math.sin(t * (0.6 + rnd(i, 3)) + rnd(i, 4) * 6.28) + 14 * t) % (w + 80) - 40
        y = (rnd(i, 5) * (h + 40) + speed * t) % (h + 40) - 20
        s = 3 if far else 6 if i % 7 == 0 else 4
        d.rectangle((int(x), int(y), int(x) + s - 1, int(y) + s - 1), fill=(255, 255, 255, 110 if far else 215))
    im.alpha_composite(layer)


def frame(d, x, y, w, h, fill, edge, light, k=GUI):
    """A panel with its corners cut: an edge one interface pixel wide, a lighter line under its top."""
    d.rectangle((x + k, y, x + w - k - 1, y + h - 1), fill=edge)
    d.rectangle((x, y + k, x + w - 1, y + h - k - 1), fill=edge)
    d.rectangle((x + k, y + k, x + w - k - 1, y + h - k - 1), fill=fill)
    d.rectangle((x + 2 * k, y + k, x + w - 2 * k - 1, y + 2 * k - 1), fill=light)


def speech_box(im, letters, t, name, text, words, pages, lead):
    """The box at the foot of the picture: who speaks, and the line as far as it has been said."""
    said = [i for i, (a, _) in enumerate(words) if lead + a <= t + 0.02]
    if not said:
        return
    now = said[-1]
    first, last = next(p for p in pages if p[0] <= now < p[1])
    parts = text.split(" ")
    k = GUI
    w, h = im.size
    bw, bh = 330 * k, 46 * k
    x0, y0 = (w - bw) // 2, h - bh - 8 * k
    layer = Image.new("RGBA", im.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    dark = (8, 10, 26, 235)
    frame(d, x0 - k, y0 - k, bw + 2 * k, bh + 2 * k, dark, dark, dark)
    frame(d, x0, y0, bw, bh, (20, 25, 54, 232), (67, 189, 242, 255), (31, 39, 83, 232))
    nw = (letters.width(name) + len(name) + 12) * k
    frame(d, x0 + 7 * k, y0 - 10 * k, nw + 2 * k, 17 * k, (8, 10, 26, 255), (8, 10, 26, 255), (8, 10, 26, 255))
    frame(d, x0 + 8 * k, y0 - 9 * k, nw, 15 * k, (31, 39, 83, 255), (245, 203, 82, 255), (63, 77, 146, 255))
    letters.draw(d, x0 + 14 * k, y0 - 5 * k, name, (255, 242, 176, 255), k, bold=True)
    x, y = x0 + 12 * k, y0 + 12 * k
    for i in range(first, last):
        ww = letters.width(parts[i]) * k
        if x + ww > x0 + bw - 12 * k:
            x, y = x0 + 12 * k, y + 12 * k
        if i <= now:
            speaking = i == now and t < lead + words[i][1] + 0.05
            letters.draw(d, x, y, parts[i], (155, 230, 255, 255) if speaking else (255, 255, 255, 255), k)
        x += ww + 4 * k
    if now == last - 1 and t > lead + words[now][1] + 0.15 and int(t * 2.5) % 2 == 0:      # a mark that the page is done
        mx, my = x0 + bw - 14 * k, y0 + bh - 10 * k
        for i in range(3):
            d.rectangle((mx + i * k, my + i * k, mx + (5 - i) * k - 1, my + (i + 1) * k - 1), fill=(245, 203, 82, 255))
    rise = max(0.0, 1.0 - (t - lead) / 0.25)                                               # the box rises into place at the start
    if rise > 0:
        moved = Image.new("RGBA", im.size, (0, 0, 0, 0))
        moved.paste(layer, (0, int(rise * 14 * k)))
        layer = Image.blend(Image.new("RGBA", im.size, (0, 0, 0, 0)), moved, 1 - rise)
    im.alpha_composite(layer)
