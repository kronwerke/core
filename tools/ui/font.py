"""The game's own font, read from the client jar, so that a mockup's text has the widths and the
shapes the screens will really have.

Core's screens draw with Minecraft.font, which is minecraft:default: no mod and no resource
pack of the pack replaces it (Core's own font file, kronwerke:tags, holds one tag picture and
nothing else). minecraft:default is a list of bitmap sheets; the first sheet that has a
character draws it. This reads them in the game's order and measures every glyph the way
BitmapProvider does: the width is the last column with any pixel plus one, the advance one
more than that. A space is 4 wide. The shadow is the colour at a quarter, one pixel right and
down; bold draws the glyph again one pixel to the right and advances one more, a space too
(GlyphInfo.getAdvance(bold) adds the bold offset to every glyph, the space provider's as well).
"""
import glob
import io
import json
import os
import zipfile

import numpy as np
from PIL import Image


def find_jar():
    """The vanilla client jar: KW_CLIENT_JAR, else the first one found in the usual places."""
    if os.environ.get('KW_CLIENT_JAR'):
        return os.environ['KW_CLIENT_JAR']
    from sources import KW
    for pattern in (os.path.join(KW, 'mcclient', 'versions', '1.21.1', '1.21.1.jar'), os.path.expanduser('~/.minecraft/versions/1.21.1/1.21.1.jar')):
        for p in glob.glob(pattern):
            return p
    raise SystemExit('no Minecraft 1.21.1 client jar found; set KW_CLIENT_JAR')


class Font:
    LINE = 9                      # Font.lineHeight

    def __init__(self, jar=None):
        self.jar = zipfile.ZipFile(jar or find_jar())
        self.glyphs = {}          # char -> (alpha array or None, top offset, advance)
        self._load('minecraft:default')

    def _read(self, loc, kind):
        ns, path = loc.split(':') if ':' in loc else ('minecraft', loc)
        return self.jar.read('assets/%s/%s/%s' % (ns, kind, path))

    def _load(self, ref):
        ns, path = ref.split(':')
        spec = json.loads(self.jar.read('assets/%s/font/%s.json' % (ns, path)))
        for p in spec['providers']:
            if p['type'] == 'reference':
                if p.get('filter', {}).get('uniform') is True:
                    continue
                if p['id'].endswith('unifont'):
                    continue          # the fallback for scripts the sheets lack; no text here needs it
                self._load(p['id'])
            elif p['type'] == 'space':
                for ch, adv in p['advances'].items():
                    self.glyphs.setdefault(ch, (None, 0, adv))
            elif p['type'] == 'bitmap':
                sheet = np.array(Image.open(io.BytesIO(self._read(p['file'], 'textures'))).convert('RGBA'))[:, :, 3]
                rows = p['chars']
                ch_h = sheet.shape[0] // len(rows)
                ch_w = sheet.shape[1] // len(rows[0])
                height = p.get('height', 8)
                ascent = p['ascent']
                scale = height / ch_h
                for r, row in enumerate(rows):
                    for c, ch in enumerate(row):
                        if ch in ('\x00', ' ') or ch in self.glyphs:
                            continue
                        cell = sheet[r * ch_h:(r + 1) * ch_h, c * ch_w:(c + 1) * ch_w]
                        cols = np.where(cell.any(axis=0))[0]
                        width = int(cols.max()) + 1 if len(cols) else 0
                        advance = int(0.5 + width * scale) + 1
                        assert scale == 1, 'a scaled sheet; not needed for Latin text'
                        self.glyphs[ch] = (cell[:, :max(width, 1)] > 0, 7 - ascent, advance)

    def advance(self, ch, bold=False):
        if ch not in self.glyphs:
            raise KeyError('the font has no %r (it would come from unifont)' % ch)
        return self.glyphs[ch][2] + (1 if bold else 0)

    def width(self, s, bold=False):
        return sum(self.advance(ch, bold) for ch in s)

    def draw(self, pix, s, x, y, col, shadow=False, bold=False):
        """Draws s with its top at y (the game's drawString y). Returns the width."""
        if shadow:
            sc = tuple((v & 0xFC) >> 2 for v in col[:3])
            self._draw(pix, s, x + 1, y + 1, sc, bold)
        return self._draw(pix, s, x, y, col, bold)

    def _draw(self, pix, s, x, y, col, bold):
        x0 = x
        for ch in s:
            mask, up, adv = self.glyphs[ch]
            if mask is not None:
                pix.mask_at(mask, x, y + up, col)
                if bold:
                    pix.mask_at(mask, x + 1, y + up, col)
            x += adv + (1 if bold else 0)
        return x - x0

    def fit(self, s, w):
        """Ui.fit: cut to the width with three dots."""
        if self.width(s) <= w:
            return s
        out = ''
        for ch in s:
            if self.width(out + ch) > w - self.width('...'):
                break
            out += ch
        return out + '...'

    def split(self, s, w):
        """Lines of at most w, broken at spaces, the way StringSplitter does for plain text."""
        lines = []
        for para in s.split('\n'):
            line = ''
            for word in para.split(' '):
                cand = word if not line else line + ' ' + word
                if self.width(cand) <= w or not line:
                    line = cand
                else:
                    lines.append(line)
                    line = word
            lines.append(line)
        return lines
