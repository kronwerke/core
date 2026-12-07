"""Reads npc/ the way a server reads kronwerke/npc and names what does not fit.

    python3 tools/npc/check.py [folder]        (default: npc/ at the repository's root)

It looks at what is written by hand (docs/VILLAGE.md): every villager's talk.json and
quests.json, village/locks.json and village/village.json, and a research tree
(<kind>/research.json) where there is one. A conversation must lead somewhere, a line it
names must be recorded, a movement must exist, a quest that is named must be there, tasks
and rewards must be of a known kind, an unlock that is given must lift a lock (or be named
by a feature), and a lock must catch something (items, dimensions, enchantments or a data
component's values) or be a feature, and name its unlock. Ends with status 1 if anything is
wrong, so the workflow that makes the zip stops before a broken set is released.
"""
import datetime
import json
import os
import re
import sys

CONDITIONS = {"done", "active", "ready", "available", "unlock", "flag", "knows", "stage", "has", "counter", "points", "weekday", "date", "exists", "not", "any", "all"}
EFFECTS = {"start", "hand_in", "finish", "give", "unlock", "anim", "flag", "unflag", "counter", "points", "command"}
TASKS = {"give": "item", "have": "item", "craft": "item", "kill": "entity", "catch": "entity", "explore": "dimension", "talk": "npc", "counter": "name", "visit": None}
REWARDS = {"item", "unlock", "points", "effect", "attribute", "command", "counter"}
WEEKDAYS = {"mon", "tue", "wed", "thu", "fri", "sat", "sun", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"}
NAME = re.compile(r"^[a-z0-9_]+$")
SHARED = "village"


def load(path, problems):
    if not os.path.isfile(path):
        return None
    try:
        with open(path, encoding="utf-8") as f:
            data = json.load(f)
        if not isinstance(data, dict):
            raise ValueError("not an object")
        return data
    except (ValueError, OSError) as e:
        problems.append(f"{path}: does not read: {e}")
        return None


def text_ok(text):
    if isinstance(text, str):
        return bool(text)
    return isinstance(text, dict) and any(isinstance(text.get(k), str) and text.get(k) for k in ("de", "en"))


def both_languages(text):
    return isinstance(text, str) or (isinstance(text, dict) and all(text.get(k) for k in ("de", "en")))


def names(value):
    return [value] if isinstance(value, str) else list(value) if isinstance(value, list) else []


def a_date(text):
    try:
        datetime.date.fromisoformat(text)
        return True
    except (TypeError, ValueError):
        return False


SPEC = re.compile(r"^(#?)([a-z0-9_.-]+:[a-z0-9_./-]+)(?:\[(.+)\])?$")


def split_components(body):
    """The parts between commas that are not inside quotes, braces or brackets."""
    parts, depth, quoted, cur, i = [], 0, False, "", 0
    while i < len(body):
        c = body[i]
        if quoted:
            if c == "\\" and i + 1 < len(body):
                cur += body[i:i + 2]
                i += 2
                continue
            quoted = c != '"'
        elif c == '"':
            quoted = True
        elif c in "{[":
            depth += 1
        elif c in "}]":
            depth -= 1
        elif c == "," and depth == 0:
            parts.append(cur.strip())
            cur, i = "", i + 1
            continue
        cur += c
        i += 1
    parts.append(cur.strip())
    return [p for p in parts if p]


def item_spec(spec, given=False):
    """What is wrong with an item as a task, "has", a reward or "give" names it (logic/ItemSpec), or None. One that is given cannot be a tag."""
    if not isinstance(spec, str):
        return "an item is a string"
    m = SPEC.match(spec.strip())
    if not m:
        return f"\"{spec}\" is no item id, #tag or id[component=value]"
    if given and m.group(1):
        return f"\"{spec}\": what is given is one item, not a tag"
    if m.group(3) is not None:
        if m.group(1):
            return f"\"{spec}\": a tag carries no components"
        for part in split_components(m.group(3)):
            key, eq, value = part.partition("=")
            if not eq or ":" not in key.strip() or not value.strip():
                return f"\"{spec}\": a component is namespace:name=value ({part.strip()})"
    return None


def condition(cond, where, quests, problems, unlocks=None):
    if cond is None:
        return
    if not isinstance(cond, dict):
        problems.append(f"{where}: a condition is an object")
        return
    for key, value in cond.items():
        if key not in CONDITIONS:
            problems.append(f"{where}: \"{key}\" is no condition (it would never hold)")
        elif key in ("done", "active", "ready", "available"):
            for q in names(value):
                if q not in quests:
                    problems.append(f"{where}: the condition names the quest {q}, which does not exist")
        elif key == "unlock" and unlocks is not None:
            for u in names(value):
                if u not in unlocks:
                    problems.append(f"{where}: the condition asks for the unlock {u}, which lifts no lock of village/locks.json")
        elif key == "weekday":
            for d in names(value):
                if d.lower() not in WEEKDAYS:
                    problems.append(f"{where}: \"{d}\" is no weekday (mon to sun)")
        elif key == "date":
            sides = [value] if isinstance(value, str) else [value.get(k) for k in ("from", "to") if k in value] if isinstance(value, dict) else [None]
            if not sides or any(not a_date(d) for d in sides):
                problems.append(f"{where}: a date is \"2027-02-14\" or {{\"from\": ..., \"to\": ...}} with such days")
        elif key == "not":
            condition(value, where, quests, problems, unlocks)
        elif key in ("any", "all"):
            for c in value if isinstance(value, list) else []:
                condition(c, where, quests, problems, unlocks)
        elif key == "has" and not (isinstance(value, dict) and "item" in value):
            problems.append(f"{where}: \"has\" needs an item")
        elif key == "has" and item_spec(value["item"]):
            problems.append(f"{where}: {item_spec(value['item'])}")
        elif key in ("counter", "points") and not (isinstance(value, dict) and "name" in value):
            problems.append(f"{where}: \"{key}\" needs a name")


def effects(list_, where, kind, quests, anims, unlocks, problems):
    if list_ is None:
        return
    if not isinstance(list_, list):
        problems.append(f"{where}: \"do\" is a list of effects")
        return
    for fx in list_:
        if not isinstance(fx, dict) or len(fx) != 1 or next(iter(fx)) not in EFFECTS:
            problems.append(f"{where}: no known effect: {json.dumps(fx)}")
            continue
        key, value = next(iter(fx.items()))
        if key in ("start", "hand_in", "finish") and value not in quests:
            problems.append(f"{where}: names the quest {value}, which does not exist")
        if key == "anim" and value not in anims:
            problems.append(f"{where}: the movement {value} is not among {kind}'s (anim/{value}.json)")
        if key == "unlock" and value not in unlocks:
            problems.append(f"{where}: grants the unlock {value}, which lifts no lock of village/locks.json")
        if key == "give":
            if not isinstance(value, dict) or "item" not in value:
                problems.append(f"{where}: \"give\" needs an item")
            elif item_spec(value["item"], given=True):
                problems.append(f"{where}: {item_spec(value['item'], given=True)}")


def research(root, kind, unlocks, points, quests, problems):
    """A research tree (<kind>/research.json): its nodes must hang together and give what can be given."""
    path = os.path.join(root, kind, "research.json")
    tree = load(path, problems)
    if tree is None:
        return
    where = f"{kind}/research.json"
    if tree.get("points") not in points:
        problems.append(f"{where}: is paid in the points {tree.get('points')}, which village.json does not name")
    own = set(unlocks)
    for i, lock in enumerate(tree.get("locks") or []):
        if not lock.get("unlock") or not (lock.get("items") or lock.get("feature") is True):
            problems.append(f"{where}: lock {lock.get('id', i)} names no unlock, or catches nothing and is no feature")
        for field in ("name", "text"):
            if not both_languages(lock.get(field)):
                problems.append(f"{where}: lock {lock.get('id', i)}: \"{field}\" is missing in German or English")
        own.add(lock.get("unlock"))
    branches = tree.get("branches") or {}
    for name, b in branches.items():
        if not both_languages((b or {}).get("name")):
            problems.append(f"{where}: the branch {name} needs a \"name\" in German and English")
    nodes = tree.get("nodes") or {}
    for nid, n in nodes.items():
        at = f"{where}: node {nid}"
        if n.get("branch") not in branches:
            problems.append(f"{at} is in the branch {n.get('branch')}, which is not there")
        for field in ("name", "text"):
            if not both_languages(n.get(field)):
                problems.append(f"{at}: \"{field}\" is missing in German or English")
        if not (isinstance(n.get("cost"), int) and n["cost"] > 0):
            problems.append(f"{at}: cost is a whole number of points above 0")
        if "stage" in n and n["stage"] not in (1, 2, 3, 4, 5):
            problems.append(f"{at}: stage is 1 to 5")
        for need in n.get("needs", []):
            if need not in nodes:
                problems.append(f"{at} needs the node {need}, which is not there")
            elif nodes[need].get("stage", 1) > n.get("stage", 1):
                problems.append(f"{at} opens in stage {n.get('stage', 1)} but needs {need}, which opens in stage {nodes[need]['stage']}")
        condition(n.get("if"), at, quests, problems, own)
        for g in n.get("gives", []):
            if not isinstance(g, dict) or not any(k in g for k in REWARDS):
                problems.append(f"{at} gives something of no known kind: {json.dumps(g)}")
            elif "unlock" in g and g["unlock"] not in own:
                problems.append(f"{at} gives the unlock {g['unlock']}, which no lock lifts, here or in village/locks.json")
    # a node that needs itself, over any number of steps, can never be bought
    state = {}

    def visit(nid):
        if state.get(nid) == 1:
            return True
        if state.get(nid) == 2:
            return False
        state[nid] = 1
        loop = any(visit(m) for m in nodes.get(nid, {}).get("needs", []) if m in nodes)
        state[nid] = 2
        return loop

    for nid in nodes:
        if visit(nid):
            problems.append(f"{where}: node {nid} needs itself over its needs")
            break
    total = sum(n.get("cost", 0) for n in nodes.values() if isinstance(n.get("cost"), int))
    print(f"{where}: {len(nodes)} nodes in {len(branches)} branches, {total} points in all")


def check(root):
    problems = []
    if not os.path.isdir(root):
        return [f"{root} is no folder"]
    kinds = sorted(d for d in os.listdir(root) if os.path.isdir(os.path.join(root, d)) and d != SHARED)

    locks = load(os.path.join(root, SHARED, "locks.json"), problems) or {}
    unlocks = set()
    for i, lock in enumerate(locks.get("locks", [])):
        name = f"lock {lock.get('id', i)}"
        if not lock.get("unlock"):
            problems.append(f"{name}: names no unlock")
        unlocks.add(lock.get("unlock"))
        catches = lock.get("items") or lock.get("dimensions") or "enchant" in lock or "component" in lock
        if lock.get("feature") is True:
            if catches:
                problems.append(f"{name}: is a feature, which catches nothing, but names what it would catch")
        elif not catches:
            problems.append(f"{name}: catches nothing (a feature that code reads by name says \"feature\": true)")
        for item in lock.get("items", []) + lock.get("except", []):
            body = item[1:] if item[:1] in "#@" else item
            if not body or (not item.startswith("@") and ":" not in body):
                problems.append(f"{name}: \"{item}\" is no item id, @mod or #tag")
        if "component" in lock:
            c = lock["component"]
            if not isinstance(c, dict) or ":" not in str(c.get("id", "")):
                problems.append(f"{name}: component needs the \"id\" of a data component")
            elif not c.get("values"):
                problems.append(f"{name}: component needs \"values\"")
        if "enchant" in lock and "above" not in lock["enchant"]:
            problems.append(f"{name}: enchant needs \"above\"")
        if lock.get("show", "mark") not in ("mark", "hide"):
            problems.append(f"{name}: show is \"mark\" or \"hide\"")
        if lock.get("from") and lock["from"] not in kinds:
            problems.append(f"{name}: is learned from {lock['from']}, who is no villager here")
        for field in ("name", "text"):
            if not both_languages(lock.get(field)):
                problems.append(f"{name}: \"{field}\" is missing in German or English")

    quests = {}
    files = {}
    for kind in kinds:
        if not NAME.match(kind):
            problems.append(f"{kind}: a villager's folder has small letters, digits and _ only")
            continue
        data = load(os.path.join(root, kind, "quests.json"), problems)
        files[kind] = data
        for name, q in (data or {}).get("quests", {}).items():
            if not NAME.match(name):
                problems.append(f"{kind}/{name}: a quest's name has small letters, digits and _ only")
            quests[f"{kind}/{name}"] = q

    for qid, q in quests.items():
        for field in ("title", "text"):
            if not both_languages(q.get(field)):
                problems.append(f"quest {qid}: \"{field}\" is missing in German or English")
        condition(q.get("requires"), f"quest {qid}", quests, problems, unlocks)
        if q.get("finish", "talk") not in ("talk", "auto"):
            problems.append(f"quest {qid}: finish is \"talk\" or \"auto\"")
        rep = q.get("repeat")
        if rep is not None and rep not in ("daily", "weekly") and not (isinstance(rep, int) and not isinstance(rep, bool) and rep > 0):
            problems.append(f"quest {qid}: repeat is \"daily\", \"weekly\" or a number of seconds above 0")
        seen = set()
        for i, t in enumerate(q.get("tasks", [])):
            tid = t.get("id", f"t{i}")
            if tid in seen:
                problems.append(f"quest {qid}: two tasks are called {tid}")
            seen.add(tid)
            kind_ = t.get("type")
            if kind_ not in TASKS:
                problems.append(f"quest {qid}: task {tid} has no known type ({kind_})")
                continue
            need = TASKS[kind_]
            if need and need not in t:
                problems.append(f"quest {qid}: task {tid} ({kind_}) needs \"{need}\"")
            elif need == "item" and item_spec(t["item"]):
                problems.append(f"quest {qid}: task {tid}: {item_spec(t['item'])}")
            if kind_ == "visit" and not any(k in t for k in ("dimension", "pos", "biome", "structure")):
                problems.append(f"quest {qid}: task {tid} (visit) names no place")
            if kind_ == "talk" and t.get("npc") not in kinds:
                problems.append(f"quest {qid}: task {tid} wants a talk with {t.get('npc')}, who is no villager here")
            if "text" in t and not both_languages(t["text"]):
                problems.append(f"quest {qid}: the text of task {tid} is missing in German or English")
            wants_text = kind_ == "counter" or (kind_ in ("kill", "catch") and str(t.get("entity", "")).startswith("#")) or (kind_ == "visit" and ("structure" in t or str(t.get("biome", "")).startswith("#")))
            if wants_text and "text" not in t:
                problems.append(f"quest {qid}: task {tid} needs a \"text\": Core has no words of its own for it")
        for r in q.get("rewards", []):
            if not isinstance(r, dict) or not any(k in r for k in REWARDS):
                problems.append(f"quest {qid}: a reward of no known kind: {json.dumps(r)}")
            elif "unlock" in r and r["unlock"] not in unlocks:
                problems.append(f"quest {qid}: rewards the unlock {r['unlock']}, which lifts no lock of village/locks.json")
            elif "counter" in r and not isinstance(r["counter"], str):
                problems.append(f"quest {qid}: a counter reward names its counter: {{\"counter\": \"name\", \"count\": 1}}")
            elif "command" in r and "text" not in r:
                pass                        # a command that shows nothing in the journal is fine
            if isinstance(r, dict) and "item" in r:
                if item_spec(r["item"], given=True):
                    problems.append(f"quest {qid}: a reward: {item_spec(r['item'], given=True)}")
                if "glint" in r:
                    problems.append(f"quest {qid}: the reward {r['item']} says \"glint\"; the glint is a component of the item: [minecraft:enchantment_glint_override=true]")
                if "name" in r and not both_languages(r["name"]):
                    problems.append(f"quest {qid}: the name of the reward {r['item']} is missing in German or English")
                for line in r.get("lore", []):
                    if not both_languages(line):
                        problems.append(f"quest {qid}: a line under the reward {r['item']} is missing in German or English")

    for kind in kinds:
        talk = load(os.path.join(root, kind, "talk.json"), problems)
        if talk is None:
            if files.get(kind):
                problems.append(f"{kind}: has quests but no talk.json, so nobody can take them")
            continue
        spoken = (load(os.path.join(root, kind, "lines.json"), problems) or {}).get("lines", {})
        anim_dir = os.path.join(root, kind, "anim")
        anims = {f[:-5] for f in os.listdir(anim_dir)} if os.path.isdir(anim_dir) else set()
        nodes = talk.get("nodes")
        if not isinstance(nodes, dict) or not nodes:
            problems.append(f"{kind}/talk.json has no nodes")
            continue
        if "name" in talk:
            problems.append(f"{kind}/talk.json names the villager; its name comes from the figure's lines.json (names)")
        start = talk.get("start", [])
        if isinstance(start, str):
            start = [{"go": start}]
        for s in start:
            if s.get("go") not in nodes:
                problems.append(f"{kind}: start leads to {s.get('go')}, which is no node")
            condition(s.get("if"), f"{kind}: start", quests, problems, unlocks)
        if start and start[-1].get("if"):
            problems.append(f"{kind}: the last entry of start has a condition; when none holds the villager says nothing")
        reached = {s.get("go") for s in start} if start else {next(iter(nodes))}
        for nid, n in nodes.items():
            where = f"{kind}: node {nid}"
            line = n.get("line")
            if line:
                if line not in spoken:
                    problems.append(f"{where}: the line {line} is not in lines.json")
                elif not (isinstance(n.get("text"), dict) and n["text"].get("en")) and not isinstance(n.get("text"), str):
                    problems.append(f"{where}: the recorded line {line} has no English text")
            elif not both_languages(n.get("text")):
                problems.append(f"{where}: its text is missing in German or English")
            if n.get("anim") and n["anim"] not in anims:
                problems.append(f"{where}: the movement {n['anim']} is not among {kind}'s (anim/{n['anim']}.json)")
            effects(n.get("do"), where, kind, quests, anims, unlocks, problems)
            if n.get("next"):
                if n["next"] not in nodes:
                    problems.append(f"{where}: leads to {n['next']}, which is no node")
                reached.add(n["next"])
                if n.get("choices"):
                    problems.append(f"{where}: has choices and \"next\"; with choices a click does not go on")
            for c in n.get("choices", []):
                if not both_languages(c.get("text")):
                    problems.append(f"{where}: a choice's text is missing in German or English")
                condition(c.get("if"), f"{where}, a choice", quests, problems, unlocks)
                effects(c.get("do"), f"{where}, a choice", kind, quests, anims, unlocks, problems)
                if c.get("go"):
                    if c["go"] not in nodes:
                        problems.append(f"{where}: a choice leads to {c['go']}, which is no node")
                    reached.add(c["go"])
            if n.get("choices") and all(c.get("if") for c in n["choices"]):
                problems.append(f"{where}: every choice has a condition; when none holds the player can only leave with Escape")
        for nid in nodes:
            if nid not in reached:
                problems.append(f"{kind}: node {nid} is never reached")
        # every quest of this villager can be taken, handed in where it wants things, and ended
        used = json.dumps(talk)
        for qid, q in quests.items():
            if not qid.startswith(kind + "/"):
                continue
            if f'"start": "{qid}"' not in used:
                problems.append(f"{kind}: no node or choice starts the quest {qid}")
            if q.get("finish", "talk") == "talk" and f'"finish": "{qid}"' not in used:
                problems.append(f"{kind}: no node or choice finishes the quest {qid}")
            if any(t.get("type") == "give" for t in q.get("tasks", [])) and f'"hand_in": "{qid}"' not in used:
                problems.append(f"{kind}: the quest {qid} wants things handed over, but no node or choice has hand_in for it")

    for kind in kinds:
        research(root, kind, unlocks, (load(os.path.join(root, SHARED, "village.json"), []) or {}).get("points") or {}, quests, problems)

    settings = load(os.path.join(root, SHARED, "village.json"), problems)
    for name, text in ((settings or {}).get("points") or {}).items():
        if not both_languages(text):
            problems.append(f"village.json: the points {name} are missing a name in German or English")
    calendar = (settings or {}).get("calendar")
    if calendar is not None:
        try:
            import zoneinfo
            zoneinfo.ZoneInfo(calendar.get("zone", "Europe/Berlin"))
        except Exception:
            problems.append(f"village.json: the calendar's zone {calendar.get('zone')} is no time zone (like Europe/Berlin)")
        if not (isinstance(calendar.get("day_starts", 4), int) and 0 <= calendar.get("day_starts", 4) <= 23):
            problems.append("village.json: the calendar's day_starts is an hour from 0 to 23")
    return problems, len(kinds), len(quests), len(locks.get("locks", []))


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "npc"))
    result = check(root)
    if isinstance(result, list):
        problems, counts = result, (0, 0, 0)
    else:
        problems, counts = result[0], result[1:]
    for p in problems:
        print(p)
    print(f"{root}: {counts[0]} villagers, {counts[1]} quests, {counts[2]} locks, {len(problems)} problems")
    sys.exit(1 if problems else 0)


if __name__ == "__main__":
    main()
