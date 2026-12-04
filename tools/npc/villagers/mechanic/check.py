"""Checks the mechanic's gestures for what the game needs of them.

    python3 -m villagers.mechanic.check          (from tools/npc)

The game eases into a movement and out of it over STILL seconds and can follow any gesture with any
other, so every gesture has to start and end exactly as he stands, hold still over its first and
last STILL seconds, and show nothing then, not even a look on his face. Between two of the samples
the game is sent (twenty a second) no bone may turn so far that the step shows as a jump, and only
one set of eyes may lie over his face at a time. A talking gesture plays while a line moves his
mouth and eyes, so it leaves both alone. Prints one line per gesture and ends with a failure if any
is wrong.
"""
import re
import sys

import numpy as np

import export
import villagers

from .moves import STILL

LENGTHS = {"approach": (1.5, 3.0), "farewell": (1.5, 3.0), "talk": (2.0, 4.0), "greet": (2.0, 5.0), "give": (2.0, 5.0), "done": (2.0, 5.0), "refuse": (2.0, 5.0)}
FACE = ("eyes", "eyes2", "mouth")
FINE = 100                                       # samples a second where stillness is looked for: finer than the game's
JUMP = 45.0                                      # degrees between two of the game's samples that would show as a jump
SHIFT = 3.0                                      # model units the same for a bone's shift; what flies free of him is not held to it
FREE = ("bird", "bolt", "stuck", "snowball", "spring", "chunk", "spark", "steam", "breath")


def shown(times, t):
    now = None
    for at, which in times:
        if at <= t + 1e-6:
            now = which
    return now


def seen(figure):
    """The bones that carry something drawn when nothing is shown, and those they hang on: a bone that only carries
    props may stand anywhere while they are hidden."""
    parent = {b[0]: b[1] for b in figure.BONES}
    out = set()
    for bone, cube, *_ in figure.BOXES:
        if figure.GROUP.get(cube) is None:
            while bone and bone not in out:
                out.add(bone)
                bone = parent[bone]
    return [b[0] for b in figure.BONES if b[0] in out]


def faults(v, moment, name):
    tr = villagers.act(v, name)
    rest = v.rest().at(0)
    bones = seen(v.FIGURE)
    out = []
    low, high = LENGTHS[moment]
    if not low <= tr.seconds <= high:
        out.append("lasts %.1f s, not %.1f to %.1f" % (tr.seconds, low, high))
    # as he stands, and still, over the first and the last STILL seconds
    ends = [k / FINE for k in range(int(STILL * FINE) + 1)]
    ends += [tr.seconds - t for t in ends]
    for t in ends:
        p = tr.at(t)
        for b in bones:
            want = rest["rot"].get(b, [0, 0, 0])
            got = p["rot"].get(b, want)
            if max(abs(x - y) for x, y in zip(got, want)) > 0.05:
                out.append("%s turned at %.2f s" % (b, t))
            if max(abs(x) for x in p["move"].get(b, (0, 0, 0))) > 0.005:
                out.append("%s shifted at %.2f s" % (b, t))
            if max(abs(x - 1) for x in p["size"].get(b, (1, 1, 1))) > 0.001:
                out.append("%s resized at %.2f s" % (b, t))
        for group, times in tr.shows.items():
            if shown(times, t):
                out.append("%s shows %s at %.2f s" % (group, shown(times, t), t))
    # no jumps between the game's samples
    a = export.animation(tr)
    for b, rows in a["bones"].items():
        step = np.abs(np.diff(np.array(rows), axis=0)).max(initial=0)
        if step > JUMP:
            out.append("%s turns %.0f degrees between two samples" % (b, step))
    for b, rows in a["moves"].items():
        step = np.abs(np.diff(np.array(rows), axis=0)).max(initial=0)
        if step > SHIFT and not b.startswith(FREE):
            out.append("%s moves %.1f units between two samples" % (b, step))
    # one set of eyes at a time: at every sample, and at every moment a set changes
    moments = {k / FINE for k in range(int(tr.seconds * FINE) + 1)}
    for g in ("eyes", "eyes2"):
        moments |= {at for at, _ in tr.shows.get(g, [])}
    for t in sorted(moments):
        if shown(tr.shows.get("eyes", []), t) and shown(tr.shows.get("eyes2", []), t):
            out.append("two sets of eyes at %.2f s" % t)
            break
    if moment == "talk":
        for g in FACE:
            if any(which for _, which in tr.shows.get(g, [])):
                out.append("talks but shows %s" % g)
    return tr.seconds, list(dict.fromkeys(out))


def main():
    v = villagers.load("mechanic")
    bad = 0
    names = list(v.ACTS) + [n for m in v.GESTURES.values() for n in m]
    for n in sorted({n for n in names if names.count(n) > 1}):
        print("%s: the name stands for more than one movement" % n)
        bad += 1
    for n in names:
        if not re.fullmatch(r"[a-z0-9_]+", n):
            print("%s: not a file name the game takes" % n)
            bad += 1
    for moment in LENGTHS:
        named = v.GESTURES.get(moment, {})
        if len(named) < 5:
            print("%s: %d gestures, not at least five" % (moment, len(named)))
            bad += 1
        for name in named:
            seconds, out = faults(v, moment, name)
            print("%-9s %-24s %4.1f s  %s" % (moment, name, seconds, "ok" if not out else "; ".join(out[:5]) + (" (and %d more)" % (len(out) - 5) if len(out) > 5 else "")))
            bad += bool(out)
    if bad:
        sys.exit("%d wrong" % bad)
    print("all %d gestures ok" % sum(len(m) for m in v.GESTURES.values()))


if __name__ == "__main__":
    main()
