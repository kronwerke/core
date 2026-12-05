"""The short lines a villager says around a conversation, read from villagers/<kind>/phrases.json.

    python3 phrases.py [KIND ...]     (from tools/npc; checks every villager if none is named)

Besides its scripted lines (LINES in the villager's package: a recording with its own movement
and camera, like the sorceress's greeting) a villager has a set of short lines for the moments
of a conversation, any of which fits whenever that moment comes. They are written by hand:

    {"lines": [
      {"id": "greeting", "moment": "first", "de": "...", "en": "..."},
      {"id": "approach_1", "moment": "approach", "de": "...", "en": "..."},
      ...
    ]}

    id      the line's name: small letters, digits and _, once per villager and not the name of one
            of its scripted lines. It names the recording too (voice/<id>.ogg among the figure's files).
    moment  when the line is said, one of MOMENTS.
    de      the German text. Only German is recorded, so this is what is heard.
    en      the English text, shown in English games. It is written for English players, not
            translated word for word, so it need not match the recording.

A line is spoken: a few words, two short sentences at most; approach and farewell shortest.
Any line of a moment may be the one said, so a refuse line fits all three reasons for a no (not
yet, something missing, locked), and a give or done line any of the villager's quests. No
dashes and no emoji, as in every text that ships.
"""
import json
import os
import re
import sys
import unicodedata

import villagers

HERE = os.path.dirname(os.path.abspath(__file__))
MOMENTS = {
    "first": "the first meeting: who the villager is and what it does for the player (only one, named greeting, "
             "because that is the line a click plays where a villager has no conversation)",
    "approach": "a player comes near",
    "greet": "a conversation opens",
    "talk": "while it speaks a longer line",
    "give": "it hands a quest over",
    "done": "a quest comes back finished",
    "refuse": "not yet: something is missing, or it is locked",
    "farewell": "the conversation ends, or the player walks away",
}
NAME = re.compile(r"^[a-z0-9_]+$")
DASHES = re.compile(r"[‐-―−⸺⸻]|\s-\s|^-|-$")


def path(kind):
    return os.path.join(HERE, "villagers", kind, "phrases.json")


def problems_in(text):
    found = []
    if not isinstance(text, str) or not text.strip():
        return ["empty"]
    if text != text.strip() or "  " in text:
        found.append("stray spaces")
    if DASHES.search(text):
        found.append("a dash")
    if any(unicodedata.category(c) in ("So", "Cs") or ord(c) >= 0x1F000 for c in text):
        found.append("an emoji or symbol")
    return found


def load(kind):
    """The villager's phrases as a list of dicts (id, moment, de, en), in the file's order; none if it has no file.
    Raises ValueError naming everything that does not fit."""
    if not os.path.exists(path(kind)):
        return []
    with open(path(kind), encoding="utf-8") as f:
        data = json.load(f)
    lines = data.get("lines") if isinstance(data, dict) else None
    if not isinstance(lines, list):
        raise ValueError(f"{kind}: phrases.json holds an object with a list \"lines\"")
    scripted = set(villagers.load(kind).LINES)
    wrong, seen = [], set()
    for n, line in enumerate(lines):
        where = f"{kind} line {n + 1}"
        if not isinstance(line, dict):
            wrong.append(f"{where}: not an object")
            continue
        where = f"{kind}/{line.get('id')}"
        extra = set(line) - {"id", "moment", "de", "en"}
        if extra:
            wrong.append(f"{where}: unknown fields {sorted(extra)}")
        name = line.get("id")
        if not isinstance(name, str) or not NAME.match(name):
            wrong.append(f"{where}: the id is small letters, digits and _")
        elif name in seen:
            wrong.append(f"{where}: the id is there twice")
        elif name in scripted:
            wrong.append(f"{where}: a scripted line has this name")
        seen.add(name)
        moment = line.get("moment")
        if moment not in MOMENTS:
            wrong.append(f"{where}: unknown moment {moment!r}")
        elif moment == "first" and name != "greeting":
            wrong.append(f"{where}: the first meeting's line is named greeting")
        for lang in ("de", "en"):
            for p in problems_in(line.get(lang)):
                wrong.append(f"{where}: {lang} has {p}" if p != "empty" else f"{where}: {lang} is missing")
    if wrong:
        raise ValueError("\n".join(wrong))
    return lines


def main(kinds):
    failed, total = False, 0
    for kind in kinds:
        try:
            lines = load(kind)
        except (ValueError, json.JSONDecodeError) as e:
            print(e)
            failed = True
            continue
        counts = {m: sum(1 for l in lines if l["moment"] == m) for m in MOMENTS}
        chars = sum(len(l["de"]) for l in lines)
        total += chars
        print(f"{kind:13} {len(lines):3} lines  " + "  ".join(f"{m} {c}" for m, c in counts.items() if c) + f"  ({chars} characters in German)")
    print(f"{total} characters in German")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:] or villagers.KINDS))
