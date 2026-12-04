"""One screen of a mockup: the world behind it, dimmed as the game dims it, the GUI layer drawn at
one GUI pixel per pixel, the items the game draws at the window's resolution, and what lies
over the items (their counts, a tooltip). Rendered at a whole GUI scale, nearest neighbour.

The dim is the game's own (Screen.renderTransparentBackground, which Core's screens call): a
vertical blend from 0xC0101010 at the top to 0xD0101010 at the bottom.
"""
import numpy as np
from PIL import Image

import sources
from kit import Pix


class Screen:
    def __init__(self, gw=640, gh=360, scale=3, world=True, dim=True):
        self.gw, self.gh, self.scale = gw, gh, scale
        self.ui = Pix(gw, gh)
        self.over = Pix(gw, gh)
        self.items = []
        self.world, self.dim = world, dim

    def item(self, item_id, x, y, count=None, font=None):
        """An item at GUI x, y (its 16 by 16 corner) and the count the game writes over it."""
        self.items.append((item_id, x, y))
        if count is not None and count > 1:
            s = str(count)
            self.over.text(font, s, x + 17 - font.width(s), y + 9, (255, 255, 255, 255), shadow=True)

    def render(self):
        s = self.scale
        W, H = self.gw * s, self.gh * s
        if self.world:
            base = np.array(sources.world(W, H).convert('RGB')).astype(np.float32)
        else:
            base = np.zeros((H, W, 3), np.float32) + 20
        if self.dim:
            t = np.linspace(0, 1, H)[:, None, None]
            a = (0xC0 + (0xD0 - 0xC0) * t) / 255.0
            base = base * (1 - a) + 0x10 * a
        out = Image.fromarray(base.astype(np.uint8)).convert('RGBA')
        ui = self.ui.image(s)
        out.alpha_composite(ui)
        for it in self.items:
            item_id, x, y = it[:3]
            ic = sources.icon(item_id, 16 * s)
            if len(it) > 3:
                # an item in a scrolled list is cut by the list's edge, as the game's scissor cuts it
                cx0, cy0, cx1, cy1 = it[3]
                box = (max(0, (cx0 - x) * s), max(0, (cy0 - y) * s), min(16 * s, (cx1 - x) * s), min(16 * s, (cy1 - y) * s))
                if box[2] <= box[0] or box[3] <= box[1]:
                    continue
                out.alpha_composite(ic.crop(box), (x * s + box[0], y * s + box[1]))
                continue
            out.alpha_composite(ic, (x * s, y * s))
        out.alpha_composite(self.over.image(s))
        return out.convert('RGB')
