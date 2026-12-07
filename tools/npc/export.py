"""Writes villagers and their movements as the files a server holds and sends to the games.

    python3 export.py [KIND ...]     (from tools/npc; writes npc/<kind>/ at the repository's root; every villager if none is named)

Nothing of a figure is part of the mod. npc/<kind>/ is copied into kronwerke/npc/<kind>/ in a
server's folder; "/kwnpc reload" there reads it again and every game fetches what changed.

For a villager it writes the model (model.json: bones, boxes with the place of every face on
the texture, what sways, what stays upright, and the lights with their colour if it has any),
the painted texture (texture.png), the figure seen from the front and its face for the journal
(figure.png, face.png; front.py), every animation sampled twenty times a second
(anim/<name>.json: angles per bone as in anim.py, without the sway: the game adds that itself),
its name per language of the game and the spoken lines with the time of every word
(lines.json), the voices (voice/<line>.ogg), and for the server the list of what the villager
may do by itself and how long everything takes (acts.json). File names: small letters, digits and _.

    python3 export.py --pictures [KIND ...]   only figure.png and face.png, from what is there
"""
import hashlib
import json
import os
import subprocess
import sys

import front
import villagers
from kit import rects, texels

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.normpath(os.path.join(HERE, "..", "..", "npc"))
VOICES = os.path.join(HERE, "voices.json")
RATE = 20
FACES = ("front", "back", "right", "left", "top", "bottom")


def model(figure):
    uv = figure.layout()
    out = os.path.join(OUT, figure.kind)
    os.makedirs(out, exist_ok=True)
    figure.paint_atlas(uv, os.path.join(out, "texture.png"))
    cubes = []
    for i, (bone, cube, corner, size, _, glow) in enumerate(figure.BOXES):
        rc = rects(*uv[i], *texels(size))
        cubes.append({"bone": bone, "name": cube, "from": list(corner), "size": list(size), "uv": [list(rc[f]) for f in FACES], "glow": bool(glow),
                      "group": figure.GROUP.get(cube)})
    out = {"texture": figure.ATLAS,
           "bones": [{"name": n, "parent": p, "pivot": list(v), "rest": list(r or (0, 0, 0))} for n, p, v, r in figure.BONES],
           "cubes": cubes,
           "sway": {b: {a: list(v) for a, v in axes.items()} for b, axes in figure.SWAY.items()},
           "upright": {b: list(v) for b, v in figure.UPRIGHT.items()}}
    if figure.LIGHT:
        out["light"] = {b: list(c) for b, c in figure.LIGHT.items()}
    return out


def animation(tr):
    n = int(round(tr.seconds * RATE)) + 1
    poses = [tr.at(i / RATE) for i in range(n)]
    return {"seconds": tr.seconds, "rate": RATE,
            "bones": {b: [[round(v, 2) for v in p["rot"][b]] for p in poses] for b in tr.rots},
            "moves": {b: [[round(v, 3) for v in p["move"][b]] for p in poses] for b in tr.moves},
            "sizes": {b: [[round(v, 3) for v in p["size"][b]] for p in poses] for b in tr.sizes},
            "shown": {g: [[round(t, 3), which] for t, which in times] for g, times in tr.shows.items()},
            "values": {v: [round(p["value"][v], 3) for p in poses] for v in tr.values}}


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
        f.write("\n")


def voice(source, kind, line):
    """The recording as the game wants it: Ogg Vorbis, one channel, so it can come from where the villager stands. Returns the file's name among the figure's files."""
    name = "voice/" + line + ".ogg"
    out = os.path.join(OUT, kind, name)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    # An encoding differs every time, so a voice is encoded only when its recording is new. Which
    # recording a file was made from is kept by its content in voices.json beside this file: file
    # dates say nothing after a checkout. A file that exists without an entry is taken as it is.
    stamps = {}
    if os.path.exists(VOICES):
        with open(VOICES) as f:
            stamps = json.load(f)
    with open(source, "rb") as f:
        made_from = hashlib.sha256(f.read()).hexdigest()
    key = kind + "/" + name
    if not os.path.exists(out) or stamps.get(key, made_from) != made_from:
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", source, "-ac", "1", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "5", out], check=True)
    if stamps.get(key) != made_from:
        stamps[key] = made_from
        with open(VOICES, "w") as f:
            json.dump(stamps, f, indent=1, sort_keys=True)
            f.write("\n")
    return name


def pictures(kind):
    """The villager straight from the front (figure.png) and its face (face.png), for the journal, cut from
    the model and texture just written (front.py)."""
    from PIL import Image
    import numpy as np
    base = os.path.join(OUT, kind)
    with open(os.path.join(base, "model.json"), encoding="utf-8") as f:
        m = json.load(f)
    tex = np.array(Image.open(os.path.join(base, "texture.png")).convert("RGBA"))
    front.write(m, tex, os.path.join(base, "figure.png"), os.path.join(base, "face.png"))


def export(kind):
    v = villagers.load(kind)
    base = os.path.join(OUT, kind)
    write(os.path.join(base, "model.json"), model(v.FIGURE))
    pictures(kind)
    write(os.path.join(base, "anim", "rest.json"), animation(v.rest()))
    lines = {}
    for name, line in v.LINES.items():
        write(os.path.join(base, "anim", name + ".json"), animation(line.build()))
        sound = voice(os.path.join(HERE, line.AUDIO), kind, name)
        lines[name] = {"voice": sound, "animation": name, "lead": line.LEAD, "text": line.TEXT, "words": [list(w) for w in line.WORDS], "pages": [list(p) for p in line.PAGES]}
    for name in v.ACTS:
        write(os.path.join(base, "anim", name + ".json"), animation(villagers.act(v, name)))
    write(os.path.join(base, "acts.json"), {
        "idles": [{"name": n, "seconds": villagers.act(v, n).seconds, "big": tier == "big", "weight": weight} for n, (_, tier, weight) in v.ACTS.items()],
        "lines": {name: line.SECONDS for name, line in v.LINES.items()}})
    write(os.path.join(base, "lines.json"), {"name": v.NAME, "names": dict(v.NAMES), "lines": lines})


if __name__ == "__main__":
    # --pictures: only figure.png and face.png, from the model and texture already there
    only = "--pictures" in sys.argv
    for kind in [a for a in sys.argv[1:] if not a.startswith("--")] or villagers.KINDS:
        pictures(kind) if only else export(kind)
