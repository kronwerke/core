"""The report on the whole pack, and the coverage of the recipe types."""
import collections
import os
import re

from . import mechanics
from .model import NEVER, STAGES
from .nodes import DIM, PREFIXES, base_of, is_item



def coverage_text(pack, full=False):
    rows = pack.coverage()
    by_state = collections.Counter()
    recipes_by_state = collections.Counter()
    for r in rows:
        by_state[r["state"]] += 1
        recipes_by_state[r["state"]] += r["recipes"]
    total = sum(r["recipes"] for r in rows)
    out = ["%d recipes of %d types: %d read into rules, %d left out on purpose, %d could not be read" % (
        total, len(rows), sum(r["read"] for r in rows), sum(r["left_out"] for r in rows), sum(r["failed"] for r in rows))]
    for state in ("read", "partly", "not read", "left out"):
        out.append("  %-9s %4d types, %6d recipes" % (state, by_state[state], recipes_by_state[state]))
    for state in ("not read", "partly", "left out", "read"):
        sel = [r for r in rows if r["state"] == state]
        if not sel or (state == "read" and not full):
            continue
        out.append("")
        out.append("%s:" % state)
        for r in sel:
            out.append("  %-55s %5d recipes, %5d read, %4d left out, %4d not read%s" % (
                r["type"], r["recipes"], r["read"], r["left_out"], r["failed"], "  (%s)" % r["how"] if r["how"] else ""))
            if full or state != "left out":
                for why, n in sorted(r["reasons"].items(), key=lambda kv: -kv[1]):
                    if not full and why.startswith("left out"):
                        continue
                    out.append("      %5d  %s%s" % (n, why, "  e.g. " + r["examples"][why] if r["examples"].get(why) else ""))
            if full:
                for leaf, n in sorted(r["unsure"].items(), key=lambda kv: -kv[1])[:8]:
                    out.append("      %5d  no part given to: %s" % (n, leaf))
                for name, n in sorted(r["uncovered"].items(), key=lambda kv: -kv[1])[:6]:
                    out.append("      %5d  the JSON names %s, the rule does not" % (n, name))
    if pack.station_not_known:
        out.append("")
        out.append("station not known (taken to need no machine): %d types" % len(pack.station_not_known))
        counts = {r["type"]: r["read"] for r in rows}
        for t in sorted(pack.station_not_known, key=lambda t: -counts.get(t, 0)):
            if counts.get(t):
                out.append("  %-55s %5d rules" % (t, counts[t]))
    if pack.station_unknown:
        out.append("")
        out.append("ids of the station table that are no items of this pack: " + ", ".join(pack.station_unknown))
    return "\n".join(out)


class Analysis:
    """Everything the report says, worked out once."""

    def __init__(self, pack):
        self.p = pack
        p = pack
        self._blocking = {}
        self.items = sorted(p.items)
        wanted = set()
        for n in p.users:
            wanted.add(n)
        for n in p.makers:
            wanted.add(n)
        self.wanted = wanted
        self.classify()
        self.missing_sources()
        self.cycles()
        self.downgrades()
        self.easier()
        self.leaks()
        self.carried()

    def mod(self, node):
        return base_of(node).split(":")[0]

    # ---- every item against its stage ----

    def classify(self):
        p = self.p
        self.listed_never, self.listed_late, self.listed_assumed = [], [], []
        self.open_never, self.open_late, self.open_assumed = [], [], []
        self.fine = collections.Counter()
        self.unused = 0
        self.aside = collections.defaultdict(list)
        self.per_stage = collections.Counter()
        for it in self.items:
            st = p.stage(it)
            self.per_stage[st] += 1
            first, assumed = p.first.get(it), p.first_assumed.get(it)
            if first is not None and first == st:
                self.fine[st] += 1
                continue
            if it not in self.wanted and st == 1:
                self.unused += 1       # nothing gives it and nothing asks for it: creative items, technical blocks
                continue
            row = (it, st, first, assumed)
            listed = st > 1
            aside = self.aside_kind(it)
            if first is None and aside:
                self.aside[aside].append(row)
                continue
            if assumed is not None and assumed <= st and (first is None or first > st):
                (self.listed_assumed if listed else self.open_assumed).append(row)
            elif first is None:
                (self.listed_never if listed else self.open_never).append(row)
            else:
                (self.listed_late if listed else self.open_late).append(row)

    def blocking(self, n):
        """How many rules wait for this thing alone: it is in a group of theirs, and no other member of that group can be had."""
        if n not in self._blocking:
            p, usable = self.p, self.p.usable[5]
            count = 0
            for ri in set(p.users.get(n, ())):
                r = p.rules[ri]
                if r.kind in ("quest", "egg"):
                    continue
                if any(n in grp.nodes and not any(m in usable for m in grp.nodes) for grp in r.ins + r.tools):
                    count += 1
            self._blocking[n] = count
        return self._blocking[n]

    def aside_kind(self, it):
        """Why an item that cannot be had is no finding: it is not meant to be had in survival. None for a real one."""
        info = self.p.items.get(it, {})
        path = it.split(":", 1)[1]
        if info.get("unified_to"):
            return "unified away by Almost Unified"
        if it in self.p.transitional:
            return "half-made item of a sequenced assembly"
        if info.get("egg") or path.endswith("spawn_egg"):
            return "spawn egg"
        if re.search(r"(^|_)(creative|debug|admin|missing|dev|test)(_|$)", path):
            return "creative, debug or test item"
        for pattern, why in mechanics.NOT_MEANT:
            if re.fullmatch(pattern, it):
                return why
        # Theurgy makes a sulfur only from a material whose tag is not empty (its recipes' conditions)
        if it.startswith("theurgy:alchemical_sulfur_"):
            return "for a material that is not in the pack"
        # Mystical Agriculture makes a crop's seeds only when it finds the crop's material (crop_has_material)
        m = re.fullmatch(r"(mysticalagriculture|mysticalagradditions):(.+)_(seeds|essence)", it)
        if m:
            seeds = "mysticalagriculture:%s_seeds" % m.group(2)
            if seeds in self.p.items and not any(self.p.rules[ri].kind != "quest" for ri in self.p.makers.get(seeds, ())
                                                 if not self.p.rules[ri].id.startswith(("break:", "crop:"))):
                return "a crop whose material is not in the pack"
        return None

    def reason(self, it, stage=None):
        """One line on what stands between an item and a stage (its own by default)."""
        p = self.p
        stage = stage or min(max(p.stage(it), 1), 5)
        a = p.needs(it, stage)
        bl = [b for b in a["blockers"] if b["what"] != "own stage"]
        if not bl:
            return ""
        parts = []
        for b in bl[:3]:
            if b["what"] in ("no way", "held", "empty"):
                parts.append(b["why"])
            else:
                parts.append("%s %s (%s)" % (b["node"], b["why"], b["rule"]))
        return "; ".join(parts)

    # ---- things that are asked for and that nothing gives ----

    def missing_sources(self):
        """Nodes with no way to them at all that rules ask for, ranked by what having them would open."""
        p = self.p
        usable = p.usable[5]
        rows = []
        for n in sorted(p.users):
            if n in usable or n.startswith("quest:"):
                continue
            makers = [ri for ri in p.makers.get(n, ()) if p.rules[ri].kind != "quest"]
            if makers and not all(p.rules[ri].soft for ri in makers):
                continue
            # asked for where nothing else would do: the only member of the group, or all members are out of reach
            sole = 0
            for ri in set(p.users[n]):
                r = p.rules[ri]
                if r.kind in ("quest", "egg"):
                    continue
                for grp in r.ins + r.tools:
                    if n in grp.nodes and not any(m in usable for m in grp.nodes):
                        sole += 1
                        break
            if not sole:
                continue
            gain = [x for x in p.what_if([n]) if is_item(x) and x != n]
            rows.append({"node": n, "stage": p.stage(n), "rules": sole, "opens": len(gain), "examples": sorted(gain, key=lambda x: (p.stage(x), x))[:6],
                         "assumed": bool(makers), "quest": any(p.rules[ri].kind == "quest" for ri in p.makers.get(n, ()))})
        rows.sort(key=lambda r: (-r["opens"], -r["rules"], r["node"]))
        self.missing = rows

    # ---- rings of recipes with no way in ----

    def cycles(self):
        p = self.p
        usable = p.usable[5]
        stuck = [n for n in p.makers if n not in usable and p.stage(n) <= 5 and not n.startswith("quest:")]
        stuck_set = set(stuck)
        edges = {}
        for n in stuck:
            out = set()
            for ri in p.makers[n]:
                r = p.rules[ri]
                if r.kind == "quest" or r.soft:
                    continue
                for grp in r.ins + r.tools:
                    if not any(m in usable for m in grp.nodes):
                        out |= set(grp.nodes)
            edges[n] = out
        # Tarjan, without recursion
        index, low, on, order, comps = {}, {}, set(), [], []
        counter = [0]
        for root in stuck:
            if root in index:
                continue
            work = [(root, iter(edges.get(root, ())))]
            index[root] = low[root] = counter[0]
            counter[0] += 1
            order.append(root)
            on.add(root)
            while work:
                v, it = work[-1]
                advanced = False
                for w in it:
                    if w not in stuck_set:
                        continue
                    if w not in index:
                        index[w] = low[w] = counter[0]
                        counter[0] += 1
                        order.append(w)
                        on.add(w)
                        work.append((w, iter(edges.get(w, ()))))
                        advanced = True
                        break
                    if w in on:
                        low[v] = min(low[v], index[w])
                if advanced:
                    continue
                work.pop()
                if work:
                    low[work[-1][0]] = min(low[work[-1][0]], low[v])
                if low[v] == index[v]:
                    comp = []
                    while True:
                        w = order.pop()
                        on.discard(w)
                        comp.append(w)
                        if w == v:
                            break
                    comps.append(comp)
        rings = []
        for comp in comps:
            cs = set(comp)
            if len(comp) == 1 and comp[0] not in edges.get(comp[0], ()):
                continue
            # no way in: nothing the ring waits for lies outside it
            outside = set()
            for n in comp:
                outside |= {m for m in edges[n] if m not in cs}
            if outside:
                continue
            rings.append(sorted(comp))
        rings.sort(key=lambda c: (-len(c), c))
        self.rings = rings

    # ---- recipes that give something of a lower stage out of higher inputs ----

    def downgrades(self):
        p = self.p
        rows = []
        for ri, r in enumerate(p.rules):
            if r.kind != "recipe":
                continue
            first = p.rule_first(ri)
            if first is None:
                continue
            for o in r.outs:
                st = p.stage(o.node)
                if not is_item(o.node) or first <= st:
                    continue
                # what holds it: the highest stage among the things it must wait for
                worst = None
                for grp in r.ins + r.tools:
                    best = min(grp.nodes, key=lambda m: (p.first.get(m, NEVER), m), default=None)
                    if best is not None and (worst is None or p.first.get(best, NEVER) > p.first.get(worst, NEVER)):
                        worst = best
                other = p.first.get(o.node)
                rows.append({"rule": r.id, "type": r.type, "gives": o.node, "stage": st, "usable_from": first, "waits_for": worst,
                             "waits_for_stage": p.stage(worst) if worst else None, "item_first": other})
        rows.sort(key=lambda x: (-(x["usable_from"] - x["stage"]), x["gives"], x["rule"]))
        self.down = rows
        self.down_only = [x for x in rows if x["item_first"] is None or x["item_first"] > x["stage"]]

    # ---- things that are much easier than their stage ----

    def easier(self):
        p = self.p
        rows = []
        for it in self.items:
            st = p.stage(it)
            nat = p.natural.get(it)
            if st > 1 and nat is not None and nat < st:
                usable = p.usable[nat]
                how = next((p.rules[ri].id for ri in p.makers.get(it, ()) if p.rules[ri].kind in ("recipe", "mechanic", "ritual")
                            and all(any(m in usable for m in grp.nodes) for grp in p.rules[ri].ins + p.rules[ri].tools)), "")
                rows.append((it, st, nat, how))
        rows.sort(key=lambda x: (-(x[1] - x[2]), x[0]))
        self.easy = rows

    # ---- locked things that are there before their stage ----

    def leaks(self):
        p = self.p
        rows = {}
        for s in STAGES:
            for n in p.there[s] - p.usable[s]:
                if not is_item(n) or n in rows:
                    continue
                st = p.stage(n)
                if st <= s:
                    continue
                r = p.rules[p.via[s][n]]
                rows[n] = {"node": n, "stage": st, "there_from": s, "rule": r.id, "kind": r.kind, "type": r.type}
        self.leak = sorted(rows.values(), key=lambda x: (-(x["stage"] - x["there_from"]), x["kind"], x["node"]))

    # ---- what only works with locked items carried into recipes ----

    def carried(self):
        p = self.p
        rows = []
        for it in self.items:
            st = p.stage(it)
            first, c = p.first.get(it), p.first_carried.get(it)
            if c is not None and (first is None or c < first):
                rows.append((it, st, first, c))
        rows.sort(key=lambda x: ((x[2] or NEVER) - x[3]) * -1)
        self.carry = rows


def by_mod(rows, key=lambda r: r[0], limit=12):
    c = collections.Counter(base_of(key(r)).split(":")[0] for r in rows)
    return ", ".join("%s %d" % kv for kv in c.most_common(limit)) + (" ..." if len(c) > limit else "")


def write_list(folder, name, header, rows):
    if not folder:
        return
    os.makedirs(folder, exist_ok=True)
    with open(os.path.join(folder, name), "w", encoding="utf-8") as f:
        f.write("\t".join(header) + "\n")
        for row in rows:
            f.write("\t".join("" if v is None else str(v) for v in row) + "\n")


def write(pack, out=None, lists=None):
    a = Analysis(pack)
    p = pack
    rows = p.coverage()
    L = []
    w = L.append
    counts = p.meta.get("counts", {})
    kinds = collections.Counter(r.kind for r in p.rules)

    w("# Crafting trees: report on the pack")
    w("")
    w("Made from a facts dump of a running server (Core %s, Minecraft %s, %d mods). Stages: %s." % (
        p.meta.get("core"), p.meta.get("minecraft"), len(p.meta.get("mods", [])),
        "as the server had them" if p.dumped_stages else "CHANGED for this run (--stages or --move)"))
    w("")
    w("## Numbers")
    w("")
    w("- Recipes in the dump: %d of %d types (%d of them held back at stage 1). Read into rules: %d. Left out on purpose (no recipes, or they change an item): %d. Could not be read: %d." % (
        sum(r["recipes"] for r in rows), len(rows), counts.get("recipes_held_at_stage_1", 0), sum(r["read"] for r in rows),
        sum(r["left_out"] for r in rows), sum(r["failed"] for r in rows)))
    states = collections.Counter(r["state"] for r in rows)
    w("- Recipe types: %d read, %d partly, %d not read, %d left out." % (states["read"], states["partly"], states["not read"], states["left out"]))
    w("- Items: %d. Stage 1 (in no stage list): %d, stage 2: %d, stage 3: %d, stage 4: %d, stage 5: %d." % (
        len(a.items), a.per_stage[1], a.per_stage[2], a.per_stage[3], a.per_stage[4], a.per_stage[5]))
    w("- Rules that are no recipes: %s." % ", ".join("%s %d" % kv for kv in sorted(kinds.items()) if kv[0] != "recipe"))
    w("- Items that can be made at their own stage: %s. Items nothing gives and nothing asks for (not looked at): %d." % (
        ", ".join("stage %d: %d" % (s, a.fine[s]) for s in STAGES), a.unused))
    if p.hold_mismatch:
        w("- CHECK: for %d recipes the tool works out another holding stage than Core did (first: %s)." % (len(p.hold_mismatch), p.hold_mismatch[:3]))
    else:
        w("- Self check: for every recipe the tool works out the same holding stage as Core's locks did on the server.")
    w("")
    w("| problem | count |")
    w("| --- | --- |")
    w("| set aside: no way to it, and not meant to be had (%s) | %d |" % (
        ", ".join("%s %d" % (k, len(v)) for k, v in sorted(a.aside.items())), sum(len(v) for v in a.aside.values())))
    w("| listed for a stage, no way to it at any stage | %d |" % len(a.listed_never))
    w("| listed for a stage, can only be made at a later stage | %d |" % len(a.listed_late))
    w("| listed for a stage, a way exists only through sources the tool assumes | %d |" % len(a.listed_assumed))
    w("| in no stage list, asked for or given by something, no way to it at any stage | %d |" % len(a.open_never))
    w("| in no stage list, can only be had from a later stage | %d |" % len(a.open_late))
    w("| in no stage list, a way exists only through sources the tool assumes | %d |" % len(a.open_assumed))
    w("| things that rules ask for and nothing gives (roots of the above) | %d |" % len(a.missing))
    w("| rings of recipes with no way in | %d |" % len(a.rings))
    w("| recipe outputs of a lower stage than the recipe's inputs allow (harmless) | %d |" % len(a.down))
    w("| ... of which the output has no other way at its own stage | %d |" % len(a.down_only))
    w("| locked items easier than their stage (a recipe of theirs needs only what is open earlier) | %d |" % len(a.easy))
    w("| ... by two stages or more | %d |" % sum(1 for x in a.easy if x[1] - x[2] >= 2))
    w("| locked items that are there before their stage (drops, loot, by-products) | %d |" % len(a.leak))
    w("| items that only become possible, or possible earlier, with locked items carried into recipes | %d |" % len(a.carry))
    w("")

    # 1
    w("## 1. Listed for a stage, cannot be made at that stage")
    w("")
    w("### 1a. No way at any stage (%d)" % len(a.listed_never))
    w("")
    w("By mod: %s" % by_mod(a.listed_never))
    w("")
    w("These follow from the roots in section 3 where a root is named. The first 60, by how many rules wait for them alone:")
    w("")
    ranked = sorted(a.listed_never, key=lambda r: (-a.blocking(r[0]), r[1], r[0]))
    for it, st, first, assumed in ranked[:60]:
        w("- `%s` (stage %d, %d rules wait for it): %s" % (it, st, a.blocking(it), a.reason(it) or "no recipe and no known source"))
    w("")
    w("### 1b. Can only be made at a later stage (%d)" % len(a.listed_late))
    w("")
    w("By mod: %s" % by_mod(a.listed_late))
    w("")
    for it, st, first, assumed in sorted(a.listed_late, key=lambda r: (-(r[2] - r[1]), -len(set(p.users.get(r[0], ()))), r[0]))[:60]:
        w("- `%s`: listed for stage %d, first at stage %d: %s" % (it, st, first, a.reason(it)))
    w("")
    w("### 1c. A way exists only through assumed sources (%d)" % len(a.listed_assumed))
    w("")
    w("Loot tables and structures the tool cannot place, mobs it finds no spawn for. To be looked at by hand. By mod: %s" % by_mod(a.listed_assumed))
    w("")
    for it, st, first, assumed in a.listed_assumed[:40]:
        ways = [p.rules[ri] for ri in p.makers.get(it, ()) if p.rules[ri].soft]
        w("- `%s` (stage %d): %s" % (it, st, "; ".join("%s (%s)" % (r.id, r.note) for r in ways[:2])))
    w("")

    # 2
    w("## 2. In no stage list (open from the start)")
    w("")
    w("### 2a. Asked for or given by something, no way at any stage (%d)" % len(a.open_never))
    w("")
    w("By mod: %s" % by_mod(a.open_never))
    w("")
    ranked = sorted(a.open_never, key=lambda r: (-a.blocking(r[0]), r[0]))
    for it, st, first, assumed in ranked[:60]:
        w("- `%s` (%d rules wait for it): %s" % (it, a.blocking(it), a.reason(it, 5) or "no recipe and no known source"))
    w("")
    w("### 2b. Can only be had from a later stage (%d)" % len(a.open_late))
    w("")
    c = collections.Counter(r[2] for r in a.open_late)
    w("Not locked themselves, but what they need is: first at stage 2: %d, stage 3: %d, stage 4: %d, stage 5: %d. By mod: %s" % (
        c[2], c[3], c[4], c[5], by_mod(a.open_late)))
    w("")
    w("### 2c. A way exists only through assumed sources (%d)" % len(a.open_assumed))
    w("")
    w("By mod: %s" % by_mod(a.open_assumed))
    w("")

    # 3
    w("## 3. Things that rules ask for and nothing gives (%d)" % len(a.missing))
    w("")
    w("Each is the only thing that would do in at least one rule. \"Opens\" is how many items would become possible at stage 5 if it were simply there.")
    w("")
    w("| thing | stage | rules that need it | opens | for example | note |")
    w("| --- | --- | --- | --- | --- | --- |")
    for r in a.missing[:80]:
        note = "only assumed sources" if r["assumed"] else "a quest gives it" if r["quest"] else ""
        w("| `%s` | %d | %d | %d | %s | %s |" % (r["node"], r["stage"], r["rules"], r["opens"], ", ".join("`%s`" % x for x in r["examples"][:3]), note))
    w("")

    # 4
    w("## 4. Rings of recipes with no way in (%d)" % len(a.rings))
    w("")
    w("Every member is only made from other members, and nothing else leads in.")
    w("")
    for ring in a.rings[:40]:
        w("- %s" % ", ".join("`%s`" % n for n in ring[:8]) + (" ... (%d in all)" % len(ring) if len(ring) > 8 else ""))
    w("")

    # 5
    w("## 5. Recipes that give something of a lower stage out of higher inputs (%d outputs)" % len(a.down))
    w("")
    w("Harmless where the item has another way at its own stage. %d outputs have none: their item is in section 1 or 2." % len(a.down_only))
    w("")
    c = collections.Counter((x["stage"], x["usable_from"]) for x in a.down)
    w("By stage of the output and stage the recipe opens: " + ", ".join("%d->%d: %d" % (k[0], k[1], v) for k, v in sorted(c.items())))
    w("")
    for x in a.down[:40]:
        w("- `%s` (%s) gives `%s` (stage %d) but opens at stage %d; it waits for `%s`" % (x["rule"], x["type"], x["gives"], x["stage"], x["usable_from"], x["waits_for"]))
    w("")

    # 6
    w("## 6. Locked items that are easier than their stage (%d)" % len(a.easy))
    w("")
    w("Everything one of their recipes needs is open at an earlier stage; only the item's own lock (and the hold of the recipe) keeps them back. Drops and loot are in section 7. By two stages or more:")
    w("")
    big = [x for x in a.easy if x[1] - x[2] >= 2]
    c = collections.Counter((x[1], x[2]) for x in a.easy)
    w("Locked for stage -> could be made at: " + ", ".join("%d->%d: %d" % (k[0], k[1], v) for k, v in sorted(c.items())))
    w("")
    w("Two stages or more, by mod: %s" % by_mod(big, limit=30))
    w("")
    for it, st, nat, how in big[:60]:
        w("- `%s`: stage %d, everything `%s` needs is open at stage %d" % (it, st, how, nat))
    w("")

    # 7
    w("## 7. Locked items that are there before their stage (%d)" % len(a.leak))
    w("")
    w("They drop, lie in loot or fall out of an open recipe while still locked. They cannot be held or placed then, but they can be carried.")
    w("")
    c = collections.Counter(x["kind"] for x in a.leak)
    w("By way: " + ", ".join("%s %d" % kv for kv in c.most_common()))
    w("")
    for x in a.leak[:50]:
        w("- `%s` (stage %d) is there from stage %d: %s (%s)" % (x["node"], x["stage"], x["there_from"], x["rule"], x["type"]))
    w("")

    # 8
    w("## 8. Possible only with locked items carried into recipes (%d)" % len(a.carry))
    w("")
    w("Core lets a locked item be carried and put into a machine or a grid. With that allowed, these items can be made earlier than with open things alone.")
    w("")
    for it, st, first, c_ in a.carry[:40]:
        w("- `%s` (stage %d): %s, with carried items from stage %d" % (it, st, "from stage %d" % first if first else "never", c_))
    w("")

    # 9
    w("## 9. Coverage")
    w("")
    w("```")
    w(coverage_text(p))
    w("```")
    w("")
    w("What the readers noted about sources:")
    w("")
    for k, v in sorted(p.world_notes.items()):
        w("- %s: %d" % (k, v))
    w("- blocks placed by world generation, per dimension: %s" % ", ".join("%s %d" % kv for kv in sorted(p.dim_blocks.items())))
    w("")

    write_list(lists, "listed_never.tsv", ["item", "stage", "first", "assumed_first", "rules_waiting", "why"],
               [r + (a.blocking(r[0]), a.reason(r[0])) for r in sorted(a.listed_never, key=lambda r: (-a.blocking(r[0]), r[0]))])
    write_list(lists, "listed_late.tsv", ["item", "stage", "first", "assumed_first", "why"], [r + (a.reason(r[0]),) for r in a.listed_late])
    write_list(lists, "listed_assumed.tsv", ["item", "stage", "first", "assumed_first"], a.listed_assumed)
    write_list(lists, "open_never.tsv", ["item", "stage", "first", "assumed_first", "rules_waiting", "why"],
               [r + (a.blocking(r[0]), a.reason(r[0], 5)) for r in sorted(a.open_never, key=lambda r: (-a.blocking(r[0]), r[0]))])
    write_list(lists, "open_late.tsv", ["item", "stage", "first", "assumed_first"], a.open_late)
    write_list(lists, "open_assumed.tsv", ["item", "stage", "first", "assumed_first"], a.open_assumed)
    write_list(lists, "missing_sources.tsv", ["thing", "stage", "rules", "opens", "examples", "assumed", "quest"],
               [(r["node"], r["stage"], r["rules"], r["opens"], " ".join(r["examples"]), r["assumed"], r["quest"]) for r in a.missing])
    write_list(lists, "rings.tsv", ["size", "members"], [(len(r), " ".join(r)) for r in a.rings])
    write_list(lists, "downgrades.tsv", ["rule", "type", "gives", "stage", "usable_from", "waits_for", "waits_for_stage", "item_first"],
               [(x["rule"], x["type"], x["gives"], x["stage"], x["usable_from"], x["waits_for"], x["waits_for_stage"], x["item_first"]) for x in a.down])
    write_list(lists, "easier.tsv", ["item", "stage", "could_be_made_at", "by"], a.easy)
    write_list(lists, "leaks.tsv", ["item", "stage", "there_from", "rule", "kind", "type"],
               [(x["node"], x["stage"], x["there_from"], x["rule"], x["kind"], x["type"]) for x in a.leak])
    write_list(lists, "set_aside.tsv", ["item", "stage", "why"], [(r[0], r[1], k) for k, rs in sorted(a.aside.items()) for r in rs])
    write_list(lists, "carried.tsv", ["item", "stage", "first", "first_with_carried"], a.carry)
    if lists:
        with open(os.path.join(lists, "coverage.txt"), "w", encoding="utf-8") as f:
            f.write(coverage_text(p, full=True) + "\n")

    text = "\n".join(L) + "\n"
    if out:
        with open(out, "w", encoding="utf-8") as f:
            f.write(text)
    return text
