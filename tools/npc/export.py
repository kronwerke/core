"""Writes the figure and its movements as the files a server holds and sends to the games.

    python3 export.py            (from tools/npc; writes npc/<kind>/ at the repository's root)

Nothing of a figure is part of the mod. npc/<kind>/ is copied into kronwerke/npc/<kind>/ in a
server's folder; "/kwnpc reload" there reads it again and every game fetches what changed.

For a figure it writes the model (model.json: bones, boxes with the place of every face on
the texture, what sways, what stays upright), the painted texture (texture.png), every
animation sampled twenty times a second (anim/<name>.json: angles per bone as in anim.py,
without the sway: the game adds that itself), the spoken lines with the time of every word
(lines.json), the voices (voice/<line>.ogg), and for the server the list of what she may do
by herself and how long everything takes (acts.json). File names: small letters, digits and _.
"""
import json
import os
import subprocess

import figure
import greeting
import idles

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.normpath(os.path.join(HERE, "..", "..", "npc"))
RATE = 20
FACES = ("front", "back", "right", "left", "top", "bottom")


def model(name):
    uv = figure.layout()
    out = os.path.join(OUT, name)
    os.makedirs(out, exist_ok=True)
    figure.paint_atlas(uv, os.path.join(out, "texture.png"))
    cubes = []
    for i, (bone, cube, corner, size, _, glow) in enumerate(figure.BOXES):
        rc = figure.rects(*uv[i], *figure.texels(size))
        cubes.append({"bone": bone, "name": cube, "from": list(corner), "size": list(size), "uv": [list(rc[f]) for f in FACES], "glow": bool(glow),
                      "group": figure.GROUP.get(cube)})
    return {"texture": figure.ATLAS,
            "bones": [{"name": n, "parent": p, "pivot": list(v), "rest": list(r or (0, 0, 0))} for n, p, v, r in figure.BONES],
            "cubes": cubes,
            "sway": {b: {a: list(v) for a, v in axes.items()} for b, axes in figure.SWAY.items()},
            "upright": {b: list(v) for b, v in figure.UPRIGHT.items()}}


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
    """The recording as the game wants it: Ogg Vorbis, one channel, so it can come from where she stands. Returns the file's name among the figure's files."""
    name = "voice/" + line + ".ogg"
    out = os.path.join(OUT, kind, name)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    if not os.path.exists(out) or os.path.getmtime(out) < os.path.getmtime(source):       # an encoding differs every time: only when the recording is new
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", source, "-ac", "1", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "5", out], check=True)
    return name


def main():
    base = os.path.join(OUT, "sorceress")
    write(os.path.join(base, "model.json"), model("sorceress"))
    write(os.path.join(base, "anim", "greeting.json"), animation(greeting.build()))
    write(os.path.join(base, "anim", "rest.json"), animation(greeting.rest()))
    sound = voice(os.path.join(HERE, greeting.AUDIO), "sorceress", "greeting")
    for name in idles.ACTS:
        write(os.path.join(base, "anim", name + ".json"), animation(idles.build(name)))
    write(os.path.join(base, "acts.json"), {
        "idles": [{"name": n, "seconds": idles.build(n).seconds, "big": tier == "big", "weight": weight} for n, (_, tier, weight) in idles.ACTS.items()],
        "lines": {"greeting": greeting.SECONDS}})
    write(os.path.join(base, "lines.json"), {"name": greeting.NAME, "lines": {
        "greeting": {"voice": sound, "animation": "greeting", "lead": greeting.LEAD, "text": greeting.TEXT, "words": [list(w) for w in greeting.WORDS], "pages": [list(p) for p in greeting.PAGES]}}})


main()
