"""The pack as one graph of rules, and the questions asked of it.

What "can be made at stage N" means here
- An item is open at stage N when no stage file lists it for a later stage. A dimension is
  open when its stage is (Core's dimensions.locked). Fluids, chemicals, blocks in the world,
  mobs and bees are never locked themselves.
- A rule can be used at stage N when Core does not hold it back (a recipe is held until the
  stage of its result item; without an item result until the highest stage among the ids its
  file names as results), every input group has a member that is there and open, and every
  tool group (machine, catalyst) has one too.
- What a usable rule gives is there. It counts as made only if it is open: a locked thing
  that falls out of an open recipe or drops in the world is listed as a leak and is not used
  to make anything else. (In the game such an item can be carried and fed to a machine. The
  second pass, "carried", allows locked items as inputs of recipes, never as tools, and the
  report lists what only becomes possible that way.)
- Rules marked soft rest on an assumption (see sources.py): they are left out. A third pass
  with them tells what would be possible if the assumptions hold. A quest's reward is shown
  as a way and never counted: it comes once.
"""
import collections
import hashlib
import json
import os
import pickle
import re

from . import mechanics, recipes, sources, stations
from .facts import Facts
from .nodes import BEE, BLOCK, CHEM, DIM, FLUID, MOB, QUEST, PREFIXES, Group, Out, Rule, base_of, is_item

STAGES = (1, 2, 3, 4, 5)
NEVER = 99


class Pack:
    def __init__(self, facts, stage_dir=None, moves=None):
        self.f = facts
        self.items = facts.items
        self.book = recipes.Book(facts)
        self.rules = list(self.book.build())
        self.world = sources.World(facts, self.book)
        self.rules += self.world.build()
        self.variants()
        self.set_stages(stage_dir, moves)
        self.index()
        self.solve()
        # what the readers noted on the way, kept as plain data (the readers themselves are not cached)
        self.coverage_rows = self.book.coverage()
        self.station_unknown = sorted(stations.unknown)
        self.station_not_known = sorted(stations.not_known)
        self.world_notes = dict(self.world.notes)
        self.dim_blocks = {d: len(b) for d, b in self.world.dim_blocks.items()}
        self.meta = facts.meta
        # the half-made items of Create's sequenced assembly: in the world only while a recipe runs
        self.transitional = {r["json"]["transitional_item"]["id"] for r in facts.recipes
                             if r["type"] == "create:sequenced_assembly" and isinstance(r.get("json"), dict)
                             and isinstance(r["json"].get("transitional_item"), dict) and "id" in r["json"]["transitional_item"]}

    # ---- loading, with a cache next to the dump ----

    @classmethod
    def load(cls, folder, stage_dir=None, moves=None, cache=True):
        facts = Facts(folder)
        here = os.path.dirname(os.path.abspath(__file__))
        stamp = [facts.stamp(), stage_dir and sorted((n, os.path.getmtime(os.path.join(stage_dir, n))) for n in os.listdir(stage_dir)),
                 sorted((moves or {}).items()),
                 sorted((n, os.path.getmtime(os.path.join(here, n))) for n in os.listdir(here) if n.endswith(".py"))]
        key = hashlib.sha1(json.dumps(stamp, sort_keys=True, default=str).encode()).hexdigest()[:16]
        path = os.path.join(folder, ".trees-cache-%s.pickle" % key)
        if cache and os.path.isfile(path):
            try:
                with open(path, "rb") as fh:
                    pack = pickle.load(fh)
                pack.f = facts
                return pack
            except Exception:
                pass
        pack = cls(facts, stage_dir, moves)
        if cache:
            for old in os.listdir(folder):
                if old.startswith(".trees-cache-"):
                    os.remove(os.path.join(folder, old))
            keep = pack.f
            pack.f = None
            try:
                with open(path, "wb") as fh:
                    pickle.dump(pack, fh, protocol=pickle.HIGHEST_PROTOCOL)
            finally:
                pack.f = keep
        return pack

    def __getstate__(self):
        d = dict(self.__dict__)
        d["f"] = d["world"] = d["book"] = None
        return d

    # ---- variants ----

    def variants(self):
        """An item with a kind (a comb of a bee) is also the plain item for whoever asks for any."""
        seen = set()
        for r in list(self.rules):
            for o in r.outs:
                if "[" in o.node and is_item(o.node) and o.node not in seen:
                    seen.add(o.node)
                    self.rules.append(Rule("plain:" + o.node, "variant", "variant", [Group(frozenset([o.node]), 1, "")], [],
                                           [Out(base_of(o.node), 1, 1.0)], note="any kind of it is the item"))

    # ---- stages ----

    def set_stages(self, stage_dir=None, moves=None):
        st = self.f.stages
        self.dumped_stages = stage_dir is None and not moves
        dims = None
        if stage_dir:
            # Core locks a dimension by the "dimensions" of the stage file that names it, so the files
            # of a working copy bring their dimensions with them
            items, dims = {}, {}
            for name in sorted(os.listdir(stage_dir)):
                m = re.fullmatch(r"stage(\d+)\.json", name)
                if not m:
                    continue
                with open(os.path.join(stage_dir, name), encoding="utf-8") as fh:
                    data = json.load(fh)
                for it in data.get("items", []):
                    items[it] = min(items.get(it, NEVER), int(m.group(1)))
                for d in data.get("dimensions", []):
                    dims[d] = min(dims.get(d, NEVER), int(m.group(1)))
        else:
            items = dict(st["items"])
        for it, n in (moves or {}).items():
            if n <= 1:
                items.pop(it, None)
            else:
                items[it] = n
        self.item_stage = items
        self.dim_stage = {}
        for d, s in st.get("dimensions", {}).items():
            m = re.search(r"stage(\d+)$", s)
            if m:
                self.dim_stage[d] = int(m.group(1))
        if dims is not None:
            self.dim_stage = {d: n for d, n in dims.items() if n > 1}
        # Core: a fluid whose bucket is locked is locked with it, and locks.fluids names the rest
        self.fluid_stage = {}
        for fl, info in self.f.fluids.items():
            b = info.get("bucket")
            if b and b in items:
                self.fluid_stage[fl] = items[b]
        for e in st.get("fluids_in_config", []):
            k, _, v = e.partition("=")
            if v.strip().isdigit():
                self.fluid_stage[k.strip()] = min(int(v), self.fluid_stage.get(k.strip(), NEVER))
        self.hold_mismatch = []
        for r in self.rules:
            if r.kind != "recipe":
                continue
            hold = self.hold_of(r)
            if self.dumped_stages and hold != r.hold:
                self.hold_mismatch.append((r.id, r.hold, hold))
            if not self.dumped_stages or self.f.meta.get("lock_ids_from") == "files" or r.primary:
                r.hold = hold

    def hold_of(self, rule):
        """The stage Core holds a recipe back until, worked out the way MachineLocks does."""
        if rule.primary:
            s = self.item_stage.get(rule.primary, 0)
            return s if s > 1 else 0
        best = 0
        for i in rule.lock_ids or ():
            s = self.item_stage[i] if i in self.item_stage else self.fluid_stage.get(i, 0)
            best = max(best, s)
        return best if best > 1 else 0

    def stage(self, node):
        if node.startswith(DIM):
            return self.dim_stage.get(node[len(DIM):], 1)
        if node.startswith(PREFIXES):
            return 1
        return self.item_stage.get(base_of(node), 1)

    # ---- the graph ----

    def index(self):
        self.makers = collections.defaultdict(list)
        self.users = collections.defaultdict(list)
        self.in_index = collections.defaultdict(list)     # node -> (rule, group number) for input groups
        self.tool_index = collections.defaultdict(list)
        self.group_count = []
        for ri, r in enumerate(self.rules):
            for o in r.outs:
                self.makers[o.node].append(ri)
            n_in = len(r.ins)
            for gi, grp in enumerate(r.ins):
                for n in grp.nodes:
                    self.in_index[n].append((ri, gi))
                    self.users[n].append(ri)
            for gi, grp in enumerate(r.tools):
                for n in grp.nodes:
                    self.tool_index[n].append((ri, n_in + gi))
                    self.users[n].append(ri)
            self.group_count.append(n_in + len(r.tools))
        self.nodes = set(self.makers) | set(self.users) | set(self.items)

    def reach(self, stage, carried=False, soft=False, keep=None, kinds=None):
        """What is there at a stage: (usable, there, via, order).

        usable: there and open. there: usable plus the locked things that fall out anyway.
        via: node -> the rule that first gave it. order: usable nodes in the order they came.
        """
        rules = self.rules
        left = list(self.group_count)
        done = [None] * len(rules)
        usable, there, via, order = set(), set(), {}, []
        stack = collections.deque()     # first come, first served: what is found early is found by short ways
        # a quest's reward comes once: it is shown as a way, never counted as one
        active = [r.hold <= stage and (soft or not r.soft) and r.kind != "quest" and (kinds is None or r.kind in kinds) for r in rules]

        def fire(ri):
            for o in rules[ri].outs:
                n = o.node
                if n in there:
                    continue
                there.add(n)
                via[n] = ri
                if self.stage(n) <= stage:
                    usable.add(n)
                    order.append(n)
                    stack.append((n, True))
                elif carried:
                    stack.append((n, False))

        def mark(ri, gi):
            d = done[ri]
            if d is None:
                d = done[ri] = set()
            if gi in d:
                return
            d.add(gi)
            left[ri] -= 1
            if left[ri] == 0 and active[ri]:
                fire(ri)

        for ri, r in enumerate(rules):
            if left[ri] == 0 and active[ri]:
                fire(ri)
        while stack:
            n, open_ = stack.popleft()
            for ri, gi in self.in_index.get(n, ()):
                # a locked item passes as an input of a recipe, nowhere else
                if open_ or rules[ri].kind == "recipe":
                    mark(ri, gi)
            if open_:
                for ri, gi in self.tool_index.get(n, ()):
                    mark(ri, gi)
        if keep is not None:
            keep.update(left=left, done=done, active=active)
        return usable, there, via, order

    def what_if(self, given, stage=5):
        """What would newly be usable at a stage if these things were simply there (they count as open)."""
        base = self.base[stage]
        rules = self.rules
        left = list(base["left"])
        base_done, active = base["done"], base["active"]
        base_usable, base_there = self.usable[stage], self.there[stage]
        done, new, there = {}, [], set()
        queue = collections.deque()
        for n in given:
            if n not in base_usable:
                there.add(n)
                queue.append(n)

        def mark(ri, gi):
            d = done.get(ri)
            if d is None:
                d = done[ri] = set(base_done[ri] or ())
            if gi in d:
                return
            d.add(gi)
            left[ri] -= 1
            if left[ri] == 0 and active[ri]:
                for o in rules[ri].outs:
                    n = o.node
                    if n in base_there or n in there:
                        continue
                    there.add(n)
                    if self.stage(n) <= stage:
                        new.append(n)
                        queue.append(n)

        while queue:
            n = queue.popleft()
            for ri, gi in self.in_index.get(n, ()):
                mark(ri, gi)
            for ri, gi in self.tool_index.get(n, ()):
                mark(ri, gi)
        return new

    def solve(self):
        self.usable, self.there, self.via, self.rank = {}, {}, {}, {}
        self.first, self.first_carried, self.first_assumed = {}, {}, {}
        self.natural = {}
        self.base = {}
        for s in STAGES:
            self.base[s] = {}
            usable, there, via, order = self.reach(s, keep=self.base[s])
            self.usable[s], self.there[s], self.via[s] = usable, there, via
            self.rank[s] = {n: i for i, n in enumerate(order)}
            for n in usable:
                self.first.setdefault(n, s)
            # what a stage could make if nothing of it were locked: its own lock and the hold of its recipes left
            # aside. Only what players make counts; what drops or lies in chests early is a leak (report.py)
            for ri, r in enumerate(self.rules):
                if r.kind in ("recipe", "mechanic", "ritual") and all(any(m in usable for m in grp.nodes) for grp in r.ins + r.tools):
                    for o in r.outs:
                        self.natural.setdefault(o.node, s)
            for n in self.reach(s, carried=True)[0]:
                self.first_carried.setdefault(n, s)
            for n in self.reach(s, soft=True)[0]:
                self.first_assumed.setdefault(n, s)

    # ---- names ----

    def name(self, node):
        info = self.items.get(base_of(node))
        return info.get("name", "") if info else ""

    def show(self, node):
        s = self.stage(node)
        return "%s%s" % (node, " (stage %d)" % s if s > 1 else "")

    def resolve(self, text):
        """A node from what somebody typed: an id, with or without prefix."""
        text = text.strip()
        if text in self.nodes or text.startswith(PREFIXES):
            return text
        if ":" not in text and "minecraft:" + text in self.nodes:
            return "minecraft:" + text
        for p in (FLUID, CHEM, MOB, BLOCK, BEE, DIM):
            if p + text in self.nodes:
                return p + text
        hits = [n for n in self.nodes if is_item(n) and (n.endswith(":" + text) or self.name(n).lower() == text.lower())]
        if len(hits) == 1:
            return hits[0]
        if hits:
            raise SystemExit("%s is not one thing: %s" % (text, ", ".join(sorted(hits)[:12])))
        raise SystemExit("%s is nothing the dump knows" % text)

    # ---- answers ----

    def first_stage(self, node):
        """The first stage at which the thing can be had, or None when it never can."""
        return self.first.get(node)

    def rule_first(self, ri):
        """The first stage at which a rule can be used, or None."""
        r = self.rules[ri]
        worst = max(r.hold, 1)
        for grp in r.ins + r.tools:
            best = min((self.first.get(m, NEVER) for m in grp.nodes), default=NEVER)
            if best == NEVER:
                return None
            worst = max(worst, best)
        return worst

    def rule_rank(self, ri, stage):
        """How early in a stage a rule could be used: the place in the order of finding of the last thing it waits for."""
        rank = self.rank[stage]
        worst = 0
        for grp in self.rules[ri].ins + self.rules[ri].tools:
            worst = max(worst, min((rank.get(m, 10 ** 9) for m in grp.nodes), default=10 ** 9))
        return worst

    def group_state(self, grp, stage):
        """How a group stands at a stage: the members that are there, and for the others why not."""
        usable = self.usable[stage]
        ok = sorted((m for m in grp.nodes if m in usable), key=lambda m: self.rank[stage].get(m, 0))
        blocked = []
        if not ok:
            for m in sorted(grp.nodes, key=lambda m: (self.first.get(m, NEVER), m)):
                st, first = self.stage(m), self.first.get(m)
                if st > stage:
                    why = "belongs to stage %d" % st
                elif first is None:
                    why = "cannot be had at any stage" if (self.makers.get(m)) else "has no recipe and no known source"
                else:
                    why = "can first be had at stage %d" % first
                blocked.append({"node": m, "stage": st, "first_stage": first, "why": why})
        return ok, blocked

    def way(self, ri, stage):
        r = self.rules[ri]
        parts, possible = [], r.hold <= stage
        for role, groups in (("input", r.ins), ("tool", r.tools)):
            for grp in groups:
                ok, blocked = self.group_state(grp, stage)
                if not ok:
                    possible = False
                parts.append({"role": role, "count": grp.count, "label": grp.label, "any_of": len(grp.nodes),
                              "chosen": ok[0] if ok else None, "alternatives": ok[1:6], "ok": bool(ok),
                              "blocked_by": blocked[:8], "empty": not grp.nodes})
        return {"rule": r.id, "type": r.type, "kind": r.kind, "note": r.note, "soft": r.soft,
                "held_until": r.hold if r.hold > 1 else None, "first_stage": self.rule_first(ri),
                "possible": possible, "parts": parts,
                "gives": [{"node": o.node, "count": o.count, "chance": o.chance} for o in r.outs[:12]]}

    def needs(self, item, stage):
        """What is needed for a thing at a stage, and what stands in the way if it cannot be had.

        Answers a dict: possible (at this stage, using only what is open and only sources the
        dump confirms), item_stage, first_stage (None: never), assumed_first_stage (with the
        sources the tool only assumes), carried_first_stage (allowing locked items as recipe
        inputs), ways (every rule that gives it, the usable ones first), and blockers (for the
        way that opens earliest: what is missing at this stage, each with its own stage and
        first stage).
        """
        node = self.resolve(item)
        stage = int(stage)
        st = self.stage(node)
        ways = [self.way(ri, stage) for ri in self.makers.get(node, ())]
        rank = {self.rules[ri].id: self.rule_rank(ri, self.rule_first(ri) or stage) for ri in self.makers.get(node, ())}
        # breaking the thing's own block says nothing about how it is had: such ways come last
        ways.sort(key=lambda w: (w["kind"] == "quest", w["soft"], not w["possible"], w["first_stage"] or NEVER,
                                 w["kind"] in ("break", "place", "variant"), rank.get(w["rule"], 0), w["rule"]))
        possible = node in self.usable[stage]
        blockers = []
        if not possible:
            if st > stage:
                blockers.append({"what": "own stage", "node": node, "stage": st, "why": "%s itself belongs to stage %d" % (node, st)})
            if not ways:
                blockers.append({"what": "no way", "node": node, "why": "no recipe gives it and no source is known"})
            elif st <= stage or True:
                best = ways[0]
                if best["held_until"] and best["held_until"] > stage:
                    blockers.append({"what": "held", "rule": best["rule"], "stage": best["held_until"],
                                     "why": "the recipe %s is held back until stage %d" % (best["rule"], best["held_until"])})
                for p in best["parts"]:
                    if p["ok"]:
                        continue
                    if p["empty"]:
                        blockers.append({"what": "empty", "rule": best["rule"], "why": "%s %s of %s accepts no item at all" % (p["role"], p["label"] or "?", best["rule"])})
                    for b in p["blocked_by"][:4]:
                        blockers.append(dict(b, what=p["role"], rule=best["rule"], label=p["label"]))
        return {"item": node, "name": self.name(node), "stage": stage, "item_stage": st, "possible": possible,
                "first_stage": self.first.get(node), "assumed_first_stage": self.first_assumed.get(node),
                "carried_first_stage": self.first_carried.get(node), "natural_stage": self.natural.get(node),
                "ways": ways, "blockers": blockers}

    # ---- a plan: one way down to what is found, with amounts ----

    # what a player finds by walking, digging, farming and fighting, without a recipe or luck
    FOUND_KINDS = ("travel", "world", "grow", "place", "break", "spawn", "kill", "egg", "bucket", "variant")
    MAKE_KINDS = ("recipe", "mechanic")

    def without_luck(self, stage):
        """The search of a stage with only what is found and what is made: no loot, structures, trades or quests."""
        cache = self.__dict__.setdefault("_without_luck", {})
        if stage not in cache:
            usable, _, via, order = self.reach(stage, kinds=self.FOUND_KINDS + self.MAKE_KINDS)
            cache[stage] = (usable, via, {n: i for i, n in enumerate(order)})
        return cache[stage]

    def plan(self, item, stage, count=1):
        """One way to have `count` of a thing at a stage, made from what is found.

        Found: what is there by world generation, farming, breaking blocks and killing mobs
        (FOUND_KINDS). Everything else is made by the rule that first gave it in a search
        without loot, structures, trades and quests: a short way, not the cheapest. Each group
        takes its member that came first. What is only had from loot, structures or trades is
        listed apart under "luck" and not followed. Chances of outputs are not counted: a 25 %
        by-product is taken as sure. Answers possible, and when possible: steps (rule, times),
        raw (thing -> amount; fluids in mB), stations (needed once; how to make them is in
        steps and raw too) and luck. When it is not possible, the answer of needs() is under "why".
        """
        node = self.resolve(item)
        stage = int(stage)
        if node not in self.usable[stage]:
            return {"item": node, "stage": stage, "possible": False, "why": self.needs(node, stage)}
        usable, via, rank = self.without_luck(stage)
        raw, luck, steps, stations, made_tools = collections.Counter(), collections.Counter(), collections.Counter(), set(), set()

        def pick(grp):
            return min((m for m in grp.nodes if m in usable), key=lambda m: (rank[m], m))

        def expand(n, k):
            if n not in usable:
                luck[n] += k
                return
            r = self.rules[via[n]] if n in via else None
            if r is None or r.kind not in self.MAKE_KINDS:
                raw[n] += k
                return
            per = next((o.count for o in r.outs if o.node == n), 1) or 1
            times = -(-k // per) if isinstance(per, int) and isinstance(k, int) else k / per
            steps[r.id] += times
            # every member picked came before n in the search, so this ends
            for grp in r.ins:
                expand(pick(grp), grp.count * times)
            for grp in r.tools:
                m = pick(grp)
                stations.add(m)
                if m not in made_tools:
                    made_tools.add(m)
                    expand(m, 1)

        expand(node, count)
        return {"item": node, "stage": stage, "possible": True, "count": count, "steps": steps.most_common(),
                "raw": dict(raw.most_common()), "luck": dict(luck.most_common()), "stations": sorted(stations)}

    # ---- trees ----

    def tree(self, item, stage=None, depth=4, ways=3):
        """Every way to make a thing, down to what is not made, as nested dicts.

        With a stage only what is usable then is followed; without, everything, and each node
        carries its own stage and first stage. A node met again further down is not opened twice.
        """
        root = self.resolve(item)
        look = stage or 5
        opened = set()

        def node(n, d):
            out = {"node": n, "name": self.name(n), "stage": self.stage(n), "first_stage": self.first.get(n)}
            makers = self.makers.get(n, ())
            if not makers:
                out["end"] = "no recipe and no known source"
                return out
            if n in opened:
                out["end"] = "see above"
                return out
            if d >= depth:
                out["end"] = "%d way(s), not opened at this depth" % len(makers)
                return out
            opened.add(n)
            # luck (chests, structures, trades) after the ways that can be repeated
            order = sorted(makers, key=lambda ri: (self.rules[ri].kind == "quest", self.rules[ri].soft, self.rule_first(ri) or NEVER,
                                                   self.rules[ri].kind in ("chest", "structure", "loot", "trade"),
                                                   self.rule_rank(ri, self.rule_first(ri) or look), self.rules[ri].id))
            if stage:
                order = [ri for ri in order if (self.rule_first(ri) or NEVER) <= stage] or order[:1]
            limit = ways if d else max(ways, 50)
            out["ways"] = []
            for ri in order[:limit]:
                r = self.rules[ri]
                w = {"rule": r.id, "type": r.type, "kind": r.kind, "first_stage": self.rule_first(ri), "note": r.note, "soft": r.soft}
                if r.hold > 1:
                    w["held_until"] = r.hold
                w["parts"] = []
                for role, groups in (("input", r.ins), ("tool", r.tools)):
                    for grp in groups:
                        best = sorted(grp.nodes, key=lambda m: (m not in self.usable[look], self.first.get(m, NEVER), self.rank[look].get(m, 10 ** 9), m))
                        part = {"role": role, "count": grp.count, "label": grp.label, "any_of": len(grp.nodes)}
                        if best:
                            part["via"] = node(best[0], d + 1)
                        else:
                            part["end"] = "accepts no item at all"
                        w["parts"].append(part)
                out["ways"].append(w)
            if len(order) > limit:
                out["more_ways"] = len(order) - limit
            return out

        return node(root, 0)

    # ---- coverage ----

    def coverage(self):
        """Per recipe type: how many recipes, how many were read, how, and what was left open."""
        return self.coverage_rows


def render_tree(t, indent=0, out=None):
    """A tree from Pack.tree as lines of text."""
    out = [] if out is None else out
    pad = "  " * indent
    first = t.get("first_stage")
    head = "%s%s" % (pad, t["node"])
    if t.get("name"):
        head += "  \"%s\"" % t["name"]
    head += "  [stage %d, %s]" % (t["stage"], "first at %d" % first if first else "never")
    if t.get("end"):
        head += "  -- " + t["end"]
    out.append(head)
    for w in t.get("ways", []):
        first = w.get("first_stage")
        line = "%s  * %s  (%s%s%s%s)" % (pad, w["rule"], w["type"], ", from stage %d" % first if first else ", never usable",
                                         ", held until stage %d" % w["held_until"] if w.get("held_until") else "",
                                         ", assumed" if w.get("soft") else "")
        if w.get("note"):
            line += "  " + w["note"]
        out.append(line)
        for p in w["parts"]:
            what = "%sx " % fmt(p["count"]) if p["count"] != 1 else ""
            label = (" of %s" % p["label"] if p["label"] else "") + (" (%d choices)" % p["any_of"] if p["any_of"] > 1 else "")
            out.append("%s      %s: %s%s" % (pad, p["role"], what, label.strip() or ""))
            if "via" in p:
                render_tree(p["via"], indent + 4, out)
            else:
                out.append("%s        %s" % (pad, p.get("end", "")))
    if t.get("more_ways"):
        out.append("%s  ... and %d more way(s)" % (pad, t["more_ways"]))
    return out


def fmt(x):
    return ("%g" % x) if isinstance(x, float) else str(x)
