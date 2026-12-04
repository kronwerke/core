"""Direction A: the Kronwerke menu as a machine of the works, a switch cabinet ("Schaltwerk").

A cabinet of walnut with brass strips and rivets hangs in the snow. Its header carries the
brass name plate and four levers, one per page: the page that is open has its lever thrown
and its lamp lit. Inside, each page is a different instrument: the five stages as five
pressure gauges on one pipe (the done ones full, the running one turning its cog and letting
off steam, the locked ones frozen over), a delivery note pinned under them with what the
stage needs; a rack of punch cards for the ranking; a switch board for the options; an
operating manual for the help. The ways out are the pack's brass plates on the bottom rail.

Every function returns a sprite at one texel per GUI pixel, light from the top left.
"""
import numpy as np

from kit import Pix, mix, rgba, seamless_noise, hexc
from pal import BRASS, NIGHT, RED, DARK, CREAM, WOOD, ENAMEL, IRON, ICE, SNOW, GLOW, PAPER, INK, INK2, INK_FADE, INK_RED, STAGE

K = BRASS
Wd = WOOD


# ---- wood ----------------------------------------------------------------------------------

def wood_tile(w=48, h=16, seed=2, base=None, vertical=False):
    """Walnut with its grain running along the board: long darker streaks, a lighter one here and
    there, no speckle. Tiles along the grain."""
    R = base or Wd
    p = Pix(w, h, R[2])
    rng = np.random.default_rng(seed)
    xx, yy = p.grid()
    along, across = (yy, xx) if vertical else (xx, yy)
    L = h if not vertical else w
    length = w if not vertical else h
    for k in range(0, L, 2):
        if rng.uniform() < 0.45:
            continue
        off = rng.uniform(0, 6.28)
        amp = rng.uniform(0.2, 0.9)
        line = np.abs(across - (k + amp * np.sin(along / length * 2 * np.pi + off))) < 0.5
        # streaks break off along the board, so the grain does not run as stripes
        gate = np.sin(along / length * 2 * np.pi * int(rng.integers(1, 3)) + rng.uniform(0, 6.28)) > rng.uniform(-0.6, 0.2)
        p.mask(line & gate, R[3] if rng.uniform() < 0.75 else R[1])
    return p


def plank_panel(w, h, seed=4):
    """The cabinet's back wall: vertical planks with dark joints, the light from the top left."""
    p = Pix(w, h)
    t = wood_tile(16, 64, seed, base=[mix(c, DARK, 0.42) for c in Wd], vertical=True)
    p.tile(t, 0, 0, w, h)
    for x in range(0, w, 16):
        p.vline(x, 0, h, mix(Wd[5], DARK, 0.5))
        p.vline(x + 1, 0, h, mix(Wd[3], DARK, 0.3))
    return p


def rivet(c=None):
    """A domed brass rivet, 3 by 3."""
    p = Pix(3, 3)
    p.rect(0, 0, 3, 3, K[3])
    p.px(0, 0, K[0])
    p.px(1, 0, K[1])
    p.px(0, 1, K[1])
    p.px(2, 2, K[5])
    p.px(1, 2, K[4])
    p.px(2, 1, K[4])
    return p


def cabinet(w=48, h=48):
    """The cabinet's frame as a nine-slice (border 14): a dark outline, walnut, a brass strip with rivets, and the inner shadow."""
    p = Pix(w, h)
    p.rect(1, 0, w - 1, h, DARK)
    p.rect(0, 1, w, h - 1, DARK)
    p.tile(wood_tile(), 1, 1, w - 1, h - 1)
    # bevel of the frame
    p.hline(2, w - 2, 1, Wd[0])
    p.vline(1, 2, h - 2, Wd[1])
    p.hline(2, w - 2, h - 2, Wd[4])
    p.vline(w - 2, 2, h - 2, Wd[4])
    # the brass strip round the opening
    b0, b1 = 8, 11
    p.frame(b0, b0, w - b0, h - b0, K[4])
    p.frame(b0 + 1, b0 + 1, w - b0 - 1, h - b0 - 1, K[2])
    p.hline(b0 + 1, w - b0 - 1, b0 + 1, K[1])
    p.vline(b0 + 1, b0 + 1, h - b0 - 1, K[1])
    p.frame(b0 + 2, b0 + 2, w - b0 - 2, h - b0 - 2, K[3])
    p.frame(b1 + 2, b1 + 2, w - b1 - 2, h - b1 - 2, DARK)
    # brass brackets on the four corners, two rivets each
    r = rivet()
    for fx, fy in ((0, 0), (1, 0), (0, 1), (1, 1)):
        bx = w - 13 if fx else 1
        by = h - 13 if fy else 1
        br = Pix(12, 12)
        br.rect(0, 0, 12, 4, DARK)
        br.rect(0, 0, 4, 12, DARK)
        br.rect(0, 0, 11, 3, K[2])
        br.rect(0, 0, 3, 11, K[2])
        br.hline(0, 11, 0, K[1])
        br.vline(0, 0, 11, K[1])
        br.blit(r, 0, 0)
        br.blit(r, 7, 0)
        br.blit(r, 0, 7)
        a = br.a
        if fx:
            a = a[:, ::-1]
        if fy:
            a = a[::-1]
        q = Pix(1, 1)
        q.a = a.copy()
        p.blit(q, bx, by)
    # the inside of the opening is clear: the content is drawn there
    p.rect(b1 + 3, b1 + 3, w - b1 - 3, h - b1 - 3, (0, 0, 0, 0))
    return p


def beam(w, h=30):
    """A horizontal wooden beam inside the cabinet (the header and the bottom rail), with a brass edge below."""
    p = Pix(w, h)
    p.tile(wood_tile(48, 16, 7), 0, 0, w, h)
    p.hline(0, w, 0, Wd[1])
    p.hline(0, w, h - 3, K[3])
    p.hline(0, w, h - 2, K[4])
    p.hline(0, w, h - 1, DARK)
    return p


def beam_tile(h_top=1, rail=False):
    """The beam as the game stretches it (nine-slice, top border h_top, bottom 3): the top edge,
    one period of the wood in the order the beam shows it, the brass edge below. The rail's top
    edge is brass, where it meets the board."""
    t = wood_tile(48, 16, 7)
    p = Pix(48, h_top + 16 + 3)
    for k in range(16):
        p.a[h_top + k] = t.a[(h_top + k) % 16]
    if rail:
        p.hline(0, 48, 0, K[3])
        p.hline(0, 48, 1, K[1])
    else:
        p.hline(0, 48, 0, Wd[1])
    p.hline(0, 48, h_top + 16, K[3])
    p.hline(0, 48, h_top + 17, K[4])
    p.hline(0, 48, h_top + 18, DARK)
    return p


def recess(seed=9):
    """A panel let into the back wall (nine-slice, border 1): a dark joint round darker planks, for lists on the wood."""
    p = Pix(18, 66, DARK)
    p.blit(plank_panel(16, 64, seed), 1, 1)
    return p


def icicle_strip(w=256, seed=5):
    """Icicles as a strip that repeats every w pixels without a seam (the cabinet's foot and the frozen pipe)."""
    p = Pix(w, 10)
    rng = np.random.default_rng(seed)
    x = int(rng.integers(2, 10))
    while x < w:
        for _ in range(int(rng.integers(1, 4))):
            ln = int(rng.integers(2, 10))
            for y in range(ln):
                p.px(x % w, y, ICE[1] if y < ln - 1 else ICE[3])
                if y < ln // 3:
                    p.px((x + 1) % w, y, ICE[3])
            p.px(x % w, 0, ICE[0])
            x += int(rng.integers(2, 4))
        x += int(rng.integers(8, 26))
    for x in range(w):
        if p.a[0, x, 3] == 0:
            p.px(x, 0, ICE[2] if (x * 7) % 5 else ICE[3])
    return p


def snow_strip(w=128, seed=1, hmax=5):
    """Snow on a top edge as a strip that repeats every w pixels: the humps of snow_heap, wrapped round."""
    p = Pix(w, hmax + 1)
    rng = np.random.default_rng(seed)
    hs = np.zeros(w)
    x = 0
    while x < w:
        ln = int(rng.integers(8, 26))
        top = rng.uniform(1.5, hmax)
        for i in range(ln):
            t = i / max(1, ln - 1)
            k = (x + i) % w
            hs[k] = max(hs[k], top * np.sin(np.pi * t) ** 0.6)
        x += ln - int(rng.integers(2, 6))
    for x in range(w):
        hh = int(round(hs[x]))
        if hh <= 0:
            if rng.uniform() < 0.5:
                p.px(x, hmax, SNOW[2])
            continue
        for k in range(hh + 1):
            c = SNOW[0] if k == hh else (SNOW[1] if k > hh // 2 else SNOW[2])
            p.px(x, hmax - k, c)
    return p


def icicles(w, seed=3):
    """Icicles hanging from an edge in small clusters, two to nine long, with bare stretches between."""
    p = Pix(w, 10)
    rng = np.random.default_rng(seed)
    x = int(rng.integers(2, 10))
    while x < w - 2:
        for _ in range(int(rng.integers(1, 4))):
            if x >= w - 2:
                break
            ln = int(rng.integers(2, 10))
            for y in range(ln):
                p.px(x, y, ICE[1] if y < ln - 1 else ICE[3])
                if y < ln // 3:
                    p.px(x + 1, y, ICE[3])
            p.px(x, 0, ICE[0])
            x += int(rng.integers(2, 4))
        x += int(rng.integers(8, 26))
    # a thin rim of ice along the whole edge they hang from
    for x in range(w):
        if p.a[0, x, 3] == 0:
            p.px(x, 0, ICE[2] if (x * 7) % 5 else ICE[3])
    return p


def snow_heap(w, seed=1, hmax=5):
    """Snow lying on a top edge: a soft hump line with a light top and a blue shade under it."""
    p = Pix(w, hmax + 1)
    rng = np.random.default_rng(seed)
    hs = np.zeros(w)
    x = 0
    while x < w:
        ln = int(rng.integers(8, 26))
        top = rng.uniform(1.5, hmax)
        for i in range(ln):
            if x + i < w:
                t = i / max(1, ln - 1)
                hs[x + i] = max(hs[x + i], top * np.sin(np.pi * t) ** 0.6)
        x += ln - int(rng.integers(2, 6))
    for x in range(w):
        hh = int(round(hs[x]))
        if hh <= 0:
            if rng.uniform() < 0.5:
                p.px(x, hmax, SNOW[2])
            continue
        for k in range(hh + 1):
            y = hmax - k
            c = SNOW[0] if k == hh else (SNOW[1] if k > hh // 2 else SNOW[2])
            p.px(x, y, c)
    return p


# ---- plates, paper, tacks ---------------------------------------------------------------------

def enamel(w=24, h=14, kind='cream'):
    """An enamel sign with a dark rim and two screws (nine-slice, border 4): dark text reads on it."""
    p = Pix(w, h)
    base = ENAMEL if kind == 'cream' else [hexc('#2f3f5a'), hexc('#26344b'), hexc('#1d283a')]
    p.rect(1, 0, w - 1, h, DARK)
    p.rect(0, 1, w, h - 1, DARK)
    p.rect(1, 1, w - 1, h - 1, mix(base[2], DARK, 0.3))
    p.rect(2, 2, w - 2, h - 2, base[0])
    p.hline(2, w - 2, h - 3, base[1])
    p.vline(w - 3, 2, h - 2, base[1])
    return p


NAMEPLATE_BORDER = 7


def nameplate(w=48, h=21):
    """The brass name plate on the header (nine-slice, border 7): bevelled, with a screw at each end.
    The screws sit inside the border, so a plate wider than the sprite does not repeat them."""
    p = Pix(w, h)
    p.rect(1, 0, w - 1, h, DARK)
    p.rect(0, 1, w, h - 1, DARK)
    xx, yy = p.grid()
    m = p.rmask(1, 1, w - 1, h - 1)
    p.ramp(m, [K[0], K[1], K[2], K[2], K[3]], (yy - 1) / float(h - 2), soft=0.35)
    p.hline(1, w - 1, 1, K[0])
    p.hline(1, w - 1, h - 2, K[4])
    p.vline(w - 2, 1, h - 1, K[4])
    p.vline(1, 1, h - 1, K[1])
    p.frame(3, 3, w - 3, h - 3, K[3])
    for sx in (4, w - 7):
        sy = h // 2 - 1
        p.rect(sx, sy, sx + 3, sy + 3, K[4])
        p.px(sx, sy + 2, K[5])
        p.px(sx + 2, sy, K[2])
        p.px(sx + 1, sy + 1, K[5])
    return p


def stop_button(hover=False):
    """The red stop button that closes the cabinet, 17 by 17: a brass ring, a red cap, a cream cross."""
    p = Pix(17, 17)
    R = RED if not hover else [mix(c, (255, 120, 120, 255), 0.25) for c in RED]
    p.disc(8, 8, 8.4, DARK)
    p.disc(8, 8, 7.4, K[3] if not hover else K[2])
    p.disc(8, 8, 5.6, R[2])
    p.disc(7.5, 7.5, 4.6, R[1])
    p.px(6, 5, R[0])
    for d in range(-2, 3):
        p.px(8 + d, 8 + d, CREAM)
        p.px(8 + d, 8 - d, CREAM)
    return p


def plate(kind='plain', hover=False, w=48, h=18):
    """A button of the cabinet (nine-slice, border 4). plain and main are the pack's plates (the
    title and pause screen's buttons); brass is a plate of polished brass for the one thing a
    window is for, with engraved writing; off is a plain plate gone dull, for what cannot be pressed."""
    import book as B
    if kind in ('plain', 'main'):
        return B.plate(w, h, kind, hover)
    if kind == 'off':
        p = B.plate(w, h, 'plain', False)
        a = p.a.astype(np.float32)
        grey = a[..., :3].mean(axis=2, keepdims=True)
        a[..., :3] = (a[..., :3] * 0.35 + grey * 0.65) * 0.7
        p.a = a.astype(np.uint8)
        return p
    R = K if not hover else [K[0], K[0], K[1], K[2], K[3], K[4]]
    p = Pix(w, h)
    p.rect(1, 0, w - 1, h, DARK)
    p.rect(0, 1, w, h - 1, DARK)
    xx, yy = p.grid()
    m = p.rmask(1, 1, w - 1, h - 1)
    p.ramp(m, [R[0], R[1], R[2], R[2], R[3]], (yy - 1) / float(h - 2), soft=0.35)
    p.hline(1, w - 1, 1, R[0])
    p.vline(1, 1, h - 1, R[1])
    p.hline(1, w - 1, h - 2, R[4])
    p.vline(w - 2, 1, h - 1, R[4])
    return p


def sheet(w=48, h=48):
    """A sheet of paper pinned to the wood (nine-slice, border 6): its shadow on the wood, a curled lower right corner."""
    from book import paper_tile
    p = Pix(w, h)
    p.rect(2, 2, w, h, (10, 6, 4, 120))
    p.tile(paper_tile(), 0, 0, w - 2, h - 2)
    p.frame(0, 0, w - 2, h - 2, PAPER[4])
    p.hline(1, w - 3, 1, PAPER[0])
    return p


def tack(c=None):
    """A brass drawing pin, 5 by 5, with its shadow."""
    p = Pix(6, 6)
    p.rect(1, 1, 6, 6, (10, 6, 4, 110))
    p.rect(1, 0, 4, 5, K[3])
    p.rect(0, 1, 5, 4, K[3])
    p.rect(1, 1, 3, 3, K[1])
    p.px(1, 1, K[0])
    p.px(3, 3, K[4])
    p.px(0, 1, K[4])
    p.px(4, 3, K[5])
    p.px(3, 4, K[5])
    return p


# ---- the levers of the header --------------------------------------------------------------------

def lever(pos=0.0):
    """A page lever seen from the front, 13 by 28: a brass plate with a slot, the red knob at pos
    along it (0 at the top, pushed back; 1 at the bottom, pulled). Halfway the rod is shortest,
    as it points at the viewer."""
    p = Pix(13, 28)
    p.rect(1, 2, 12, 26, DARK)
    p.rect(2, 1, 11, 27, DARK)
    p.rect(2, 2, 11, 26, K[3])
    p.rect(3, 3, 10, 25, K[2])
    p.hline(3, 10, 3, K[1])
    p.vline(3, 3, 25, K[1])
    p.hline(3, 10, 24, K[4])
    for sy in (4, 22):
        p.px(9, sy, K[4])
    # the slot
    p.rect(5, 6, 8, 22, DARK)
    p.vline(7, 6, 22, IRON[5])
    # the rod from the pivot in the middle to the knob, the knob a ball
    ky = 8 + 12 * pos
    cy = 14
    for y in range(int(min(cy, ky)), int(max(cy, ky)) + 1):
        p.px(6, y, IRON[1])
        p.px(5, y, IRON[3])
    p.disc(6, ky, 3.6, DARK)
    p.disc(6, ky, 2.7, RED[1])
    p.disc(5.4, ky - 0.6, 1.4, RED[0])
    p.px(5, int(ky) - 1, (255, 200, 190, 255))
    return p


def lamp(state='off'):
    """A small signal lamp in a brass ring, 9 by 9: off, amber, green or red."""
    p = Pix(9, 9)
    p.disc(4, 4, 4.4, DARK)
    p.disc(4, 4, 3.6, K[3])
    p.px(2, 1, K[1])
    glass = {'off': (hexc('#4a3a30'), hexc('#2e241f'), hexc('#6b5646')), 'amber': (GLOW[2], GLOW[3], GLOW[0]),
             'green': (hexc('#7fd66a'), hexc('#3f9a3a'), hexc('#d6ffc4')), 'red': (hexc('#f06a5a'), hexc('#a8302a'), hexc('#ffd0c4'))}[state]
    p.disc(4, 4, 2.5, glass[1])
    p.disc(3.6, 3.6, 1.6, glass[0])
    p.px(3, 3, glass[2])
    return p


def halo(r, c, a=70):
    """A lamp's light on the wood: two flat see-through discs, no blur."""
    p = Pix(2 * r + 1, 2 * r + 1)
    p.disc(r, r, r, c[:3] + (a // 2,))
    p.disc(r, r, r * 0.6, c[:3] + (a,))
    return p


# ---- the gauges ------------------------------------------------------------------------------------

def gauge(r=13, frozen=False):
    """A pressure gauge: brass bezel, enamel face with its scale (240 degrees), the hub; the needle comes on top."""
    s = 2 * r + 3
    p = Pix(s, s)
    c = s / 2 - 0.5
    p.disc(c, c, r + 1.2, DARK)
    p.disc(c, c, r + 0.4, K[3])
    p.disc(c - 0.6, c - 0.6, r - 0.4, K[2])
    p.disc(c - 0.4, c - 0.4, r - 1.0, K[1])
    p.disc(c, c, r - 1.6, K[4])
    p.disc(c, c, r - 2.4, ENAMEL[0])
    xx, yy = p.grid()
    d = np.hypot(xx - c, yy - c)
    ang = np.arctan2(xx - c, -(yy - c))
    # the red end of the scale
    red = (d <= r - 3.0) & (d > r - 5.2) & (ang > 1.35) & (ang < 2.1)
    p.mask(red, hexc('#c0503e'))
    for k in range(11):
        a = -2.1 + 4.2 * k / 10
        r0 = r - 3.0
        r1 = r - (6.2 if k % 5 == 0 else 4.8)
        for t in np.linspace(0, 1, 4):
            rr = r0 + (r1 - r0) * t
            p.px(int(round(c + rr * np.sin(a))), int(round(c - rr * np.cos(a))), INK)
    p.disc(c, c, 1.5, IRON[4])
    if frozen:
        # hoar frost over the glass, thicker towards the rim
        face = d <= r - 1.6
        t = np.clip((d - 2) / (r - 2), 0, 1) * 0.8 + 0.15
        tmp = Pix(s, s)
        tmp.a = p.a.copy()
        tmp.dither(face, (0, 0, 0, 0), ICE[1], t * 0.9)
        m = (tmp.a[..., 3] > 0) & face
        p.a[m] = tmp.a[m]
        for k, (dx, dy) in enumerate(((-5, -4), (3, -6), (6, 2), (-3, 5), (0, -1))):
            p.px(int(c + dx), int(c + dy), ICE[0])
    return p


def needle(pix, cx, cy, r, frac, col=None):
    """Draws a gauge's needle onto pix from the hub at cx, cy: frac 0 is the scale's start, 1 its end."""
    a = -2.1 + 4.2 * max(0.0, min(1.0, frac))
    col = col or RED[1]
    for t in np.linspace(0, 1, int(r * 2)):
        rr = (r - 4.2) * t
        pix.px(int(round(cx + rr * np.sin(a))), int(round(cy - rr * np.cos(a))), col)
    pix.px(int(round(cx - 2 * np.sin(a))), int(round(cy + 2 * np.cos(a))), INK)
    pix.rect(int(cx) - 1, int(cy) - 1, int(cx) + 2, int(cy) + 2, IRON[4])
    pix.px(int(cx), int(cy), IRON[1])


def cog(r=6, teeth=8, phase=0.0, frozen=False):
    """A small cog: a ring with square teeth and four spokes; phase (a fraction of one tooth's
    pitch) turns teeth and spokes together, so eight frames make one tooth of motion."""
    s = 2 * r + 7
    p = Pix(s, s)
    c = s / 2 - 0.5
    R = K if not frozen else [mix(c_, ICE[2], 0.55) for c_ in IRON]
    step = 2 * np.pi / teeth
    off = phase * step
    # the teeth: a 3 by 3 block on the rim for each, outlined
    for k in range(teeth):
        a = k * step + off
        tx, ty = c + (r + 1.1) * np.cos(a), c + (r + 1.1) * np.sin(a)
        p.rect(int(round(tx - 1.5)), int(round(ty - 1.5)), int(round(tx - 1.5)) + 3, int(round(ty - 1.5)) + 3, DARK)
    p.disc(c, c, r + 0.7, DARK)
    for k in range(teeth):
        a = k * step + off
        tx, ty = c + (r + 0.9) * np.cos(a), c + (r + 0.9) * np.sin(a)
        lit = np.cos(a + 2.3) > 0
        p.rect(int(round(tx - 1)), int(round(ty - 1)), int(round(tx - 1)) + 2, int(round(ty - 1)) + 2, R[1] if lit else R[3])
    xx, yy = p.grid()
    d = np.hypot(xx - c, yy - c)
    body = d <= r
    p.mask(body, R[2])
    p.mask(body & ((xx - c) + (yy - c) > 2.5), R[3])
    p.mask(body & ((xx - c) + (yy - c) < -3.5), R[1])
    # the open middle with four spokes that turn with it
    inner = (d <= r - 2.0) & (d > 1.6)
    ang = np.arctan2(yy - c, xx - c) - off
    spoke = np.abs(np.sin(2 * ang)) * d < 0.9
    p.mask(inner & ~spoke, R[5] if not frozen else IRON[4])
    p.disc(c, c, 1.5, R[1])
    p.px(int(c), int(c), R[4])
    return p


def puff(t, seed=0):
    """A puff of steam at age t (0 to 1): a small cloud of three lobes that grows, rises and frays
    at its edge until little of it is left. Light from the top left."""
    p = Pix(18, 18)
    rng = np.random.default_rng(seed + 11)
    r = 2.0 + 4.0 * t
    cy = 13 - 7 * t
    body = Pix(18, 18)
    for dx, dy, k in ((0, 0, 1.0), (-0.55, 0.25, 0.7), (0.6, 0.3, 0.65)):
        body.disc(9 + dx * r, cy + dy * r, r * k, (1, 1, 1, 255))
    m = body.a[..., 3] > 0
    xx, yy = p.grid()
    # fray: an ever larger share of the outer pixels drops out, by a fixed scatter, not a grid
    d = np.hypot(xx - 9, yy - cy) / max(1.0, r)
    noise = rng.uniform(0, 1, (18, 18))
    keep = noise > (t * 0.6) * np.clip(d * 1.3, 0.35, 1.0)
    m &= keep
    p.mask(m, SNOW[1])
    p.mask(m & ((xx - 9) + (yy - cy) < -r * 0.6), SNOW[0])
    p.mask(m & ((xx - 9) + (yy - cy) > r * 0.7), SNOW[2])
    return p


# ---- switches ---------------------------------------------------------------------------------------

def toggle(on):
    """A toggle switch on a brass plate, 14 by 20: the lever up (on) or down (off)."""
    p = Pix(14, 20)
    p.rect(1, 0, 13, 20, DARK)
    p.rect(0, 1, 14, 19, DARK)
    p.rect(1, 1, 13, 19, K[3])
    p.rect(2, 2, 12, 18, K[2])
    p.hline(2, 12, 2, K[1])
    p.hline(2, 12, 17, K[4])
    for sy in (3, 15):
        p.px(6, sy, K[5])
        p.px(7, sy, K[4])
    p.disc(6.5, 9.5, 3.2, DARK)
    p.disc(6.5, 9.5, 2.3, IRON[2])
    if on:
        p.rect(6, 1, 8, 9, IRON[1])
        p.vline(6, 1, 9, IRON[0])
        p.rect(5, -1 + 1, 9, 3, IRON[0])
        p.rect(5, 0, 9, 1, DARK)
    else:
        p.rect(6, 10, 8, 19, IRON[3])
        p.vline(6, 10, 19, IRON[2])
        p.rect(5, 17, 9, 20, IRON[2])
        p.rect(5, 19, 9, 20, DARK)
    return p


def knob(angle):
    """A rotary switch's knob, 17 by 17: a fluted iron knob with a white pointer at angle (radians, 0 is up)."""
    p = Pix(17, 17)
    p.disc(8, 8, 8.2, DARK)
    xx, yy = p.grid()
    d = np.hypot(xx - 8, yy - 8)
    a = np.arctan2(yy - 8, xx - 8)
    ridges = (d > 5.5) & (d <= 7.4) & (((a * 18 / np.pi) % 2) < 1)
    p.disc(8, 8, 7.4, IRON[3])
    p.mask(ridges, IRON[4])
    p.disc(7.5, 7.5, 5.4, IRON[2])
    p.disc(7, 7, 3.6, IRON[1])
    for t in np.linspace(0.0, 7.0, 16):
        x_, y_ = 8 + t * np.sin(angle), 8 - t * np.cos(angle)
        p.px(int(round(x_)), int(round(y_)), CREAM)
        p.px(int(round(x_ + np.cos(angle))), int(round(y_ + np.sin(angle))), DARK if t > 5.5 else IRON[0])
    return p


def slider_slot(w, notches):
    """The notched slot of a lever that stops at a few places (the cloud height)."""
    p = Pix(w, 9)
    p.rect(0, 3, w, 6, DARK)
    p.hline(0, w, 2, K[4])
    p.hline(0, w, 6, K[2])
    for k in range(notches):
        x = 2 + (w - 5) * k // (notches - 1)
        p.rect(x, 0, x + 2, 3, DARK)
        p.rect(x, 6, x + 2, 9, DARK)
    return p


def slider_knob():
    p = Pix(9, 13)
    p.rect(1, 0, 8, 13, DARK)
    p.rect(0, 1, 9, 12, DARK)
    p.rect(1, 1, 8, 12, RED[1])
    p.rect(1, 1, 8, 2, RED[0])
    p.vline(1, 1, 12, RED[0])
    p.rect(1, 11, 8, 12, RED[3])
    p.vline(4, 3, 10, RED[3])
    return p


# ---- the punch cards of the ranking ----------------------------------------------------------------

def card(w=48, h=24, band=None):
    """A time card (nine-slice, border 5): cream board, a coloured band at the top, its shadow on the rack."""
    p = Pix(w, h)
    p.rect(2, 2, w, h, (10, 6, 4, 120))
    p.rect(0, 0, w - 2, h - 2, PAPER[4])
    p.rect(1, 1, w - 3, h - 3, PAPER[0])
    p.hline(1, w - 3, 1, band or RED[1])
    p.hline(1, w - 3, 2, band or RED[1])
    return p


def card_holder(metal):
    """The clip of a rack slot, 10 by 7, in gold, silver, bronze or plain brass."""
    cols = {'gold': (K[0], K[1], K[3]), 'silver': (hexc('#ffffff'), hexc('#c9cfd6'), hexc('#7d8590')),
            'bronze': (hexc('#f0b080'), hexc('#c07a48'), hexc('#7a4626')), 'brass': (K[2], K[3], K[4])}[metal]
    p = Pix(10, 7)
    p.rect(0, 0, 10, 7, DARK)
    p.rect(1, 1, 9, 6, cols[1])
    p.hline(1, 9, 1, cols[0])
    p.hline(1, 9, 5, cols[2])
    p.vline(8, 1, 6, cols[2])
    return p


def counter_wheel(ch_font, digit, w=7, h=11):
    """One window of the mechanical counter: a dark wheel, the digit in cream, the next digits peeking."""
    p = Pix(w, h)
    p.rect(0, 0, w, h, IRON[5])
    p.hline(0, w, 0, IRON[4])
    p.hline(0, w, h - 1, IRON[4])
    return p
