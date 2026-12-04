"""Things that are not made: found in the world, dropped, grown, traded, looted, given.

Every source becomes a rule like a recipe's, so one reachability pass covers both. Where the
dump says where and when (a block that world generation places in a dimension, a mob that
spawns in a biome), the rule asks for that dimension. Where it only says that something
exists (a loot table no structure file names, a mob no biome spawns), the rule is marked
soft: the tool takes the source as there and says, for everything that rests on it, that it
could not check.

Kinds of rules made here
    world       a dimension holds blocks and fluids (world generation, read from the biomes' features
                with the mods' biome modifiers applied, and from the noise settings)
    grow        a sapling, fungus or mushroom grows into the blocks of its feature (the dump reads
                the features from the block's fields; a block that picks one in code is not seen)
    place       an item set down is its block, or another block that names it as its item (a
                skull or torch on a wall)
    break       a block gives what its loot table lists (every entry counts, whatever the tool); a
                block whose loot table is not in the dump drops by code and is taken to drop
                its own item (soft)
    spawn       a dimension's biomes or structures spawn a mob
    kill        a mob gives what its loot table lists
    egg         a spawn egg gives its mob
    bucket      a fluid goes into a bucket and out again
    structure   a structure file holds blocks, mobs, items
    chest       a loot table of a structure's containers
    loot        fishing, bartering, gifts, archaeology, and loot tables whose use is not known (soft)
    ritual      a ritual of Forbidden Arcanus' Hephaestus forge (data files, no recipes: Core holds
                none of them back); the essences it burns are not followed
    mechanic    also: Hostile Neural Networks' data models (learning, simulating, fabricating), read
                from their data files
    trade       a villager's offer
    quest       a quest of the quest book: its item tasks and earlier quests in, its rewards out (soft)
    mechanic    a game rule that is no recipe, written down by hand in mechanics.py
    travel      what it takes to enter a dimension (mechanics.py)
"""
import collections
import re

from . import mechanics
from .nodes import BEE, BLOCK, DIM, FLUID, MOB, QUEST, Group, Out, Rule
from .recipes import bee_item

ADMIN_DIMS = {"kronwerke:testworld"}

# Keys under which a configured feature holds placed features (random selectors, patches,
# vegetation patches, boolean selectors). Elsewhere a dict is read in the context it sits in.
PLACED_KEYS = ("feature", "features", "default", "vegetation_feature", "feature_true", "feature_false")


def g(*nodes, count=1, label=""):
    return Group(frozenset(nodes), count, label)


class World:
    def __init__(self, facts, book):
        self.f, self.book = facts, book
        self.wg = facts.worldgen or {}
        self.items, self.blocks = facts.items, facts.blocks
        self.rules = []
        self.notes = collections.Counter()
        self._feature = {}
        self.dims = [d for d in self.wg.get("dimensions", {}) if d not in ADMIN_DIMS]
        self.biome_dims = collections.defaultdict(set)
        for d in self.dims:
            for b in self.wg["dimensions"][d]["biomes"]:
                self.biome_dims[b].add(d)
        self.loot_users = collections.defaultdict(set)   # loot table -> kinds of users found

    def add(self, rid, kind, ins=(), tools=(), outs=(), soft=False, note=""):
        outs = [o if isinstance(o, Out) else Out(o, 1, 1.0) for o in outs]
        if not outs:
            return None
        rule = Rule(rid, kind, kind, ins, tools, outs, soft=soft, note=note)
        self.rules.append(rule)
        return rule

    def build(self):
        self.structure_links()
        self.world_blocks()
        self.grow_rules()
        self.block_rules()
        self.mob_rules()
        self.fluid_rules()
        self.structure_rules()
        self.loot_rules()
        self.trade_rules()
        self.ritual_rules()
        self.data_model_rules()
        self.quest_rules()
        self.bee_rules()
        self.mechanic_rules()
        self.unplaced_mobs()
        return self.rules

    def unplaced_mobs(self):
        """Mobs that drop something and that nothing puts into the world: bosses, summoned things, mobs spawned by code.

        They are taken as there (soft), in the dimension their name points to if it points to one.
        """
        have = set()
        for r in self.rules + self.book.rules:
            if r.kind in ("egg", "quest"):
                continue
            have |= {o.node for o in r.outs if o.node.startswith(MOB)}
        for e, info in sorted(self.f.entities.items()):
            if MOB + e in have or not info.get("loot") or not self.loot(info["loot"]):
                continue
            dim = mechanics.guess_dim(e, self.dims)
            self.add("unplaced:" + e, "spawn", tools=[g(DIM + dim)] if dim else [], outs=[MOB + e], soft=True,
                     note="a mob no biome, structure or recipe is found to spawn" + (", taken to be in %s by its name" % dim if dim else ""))
            self.notes["mobs taken as there (no spawn found)"] += 1

    # ---- world generation ----

    def feature_blocks(self, ref, placed=True, depth=0):
        """The blocks a placed or configured feature can put down, with the features it draws on.

        A placed feature names its configured feature under "feature"; inside a configured
        feature the keys of PLACED_KEYS name placed features again. The two kinds share their
        names, so they are kept apart.
        """
        if isinstance(ref, str):
            key = (placed, ref)
            if key in self._feature:
                return self._feature[key]
            self._feature[key] = set()     # a feature that draws on itself
            j = self.wg.get("placed_features" if placed else "configured_features", {}).get(ref)
            out = self.feature_blocks(j, placed, depth + 1) if j is not None and depth < 60 else set()
            self._feature[key] = out
            return out
        out = set()
        if isinstance(ref, dict):
            for k, v in ref.items():
                if k == "Name" and isinstance(v, str):
                    if v in self.blocks:
                        out.add(v)
                elif k == "feature" and placed and depth < 60:
                    out |= self.feature_blocks(v, False, depth + 1)
                elif k in PLACED_KEYS and depth < 60:
                    for x in (v if isinstance(v, list) else [v]):
                        if isinstance(x, (str, dict)):
                            out |= self.feature_blocks(x, True, depth + 1)
                elif isinstance(v, (dict, list)):
                    out |= self.feature_blocks(v, placed, depth + 1)
        elif isinstance(ref, list):
            for x in ref:
                if isinstance(x, (dict, list)):
                    out |= self.feature_blocks(x, placed, depth + 1)
        return out

    def names(self, j, out):
        if isinstance(j, dict):
            for k, v in j.items():
                if k == "Name" and isinstance(v, str) and v in self.blocks:
                    out.add(v)
                elif isinstance(v, (dict, list)):
                    self.names(v, out)
        elif isinstance(j, list):
            for x in j:
                self.names(x, out)

    def guess_blocks(self, ref):
        """The block a feature of a mod's own type with nothing in its settings is named after (crimson_kelp_feature)."""
        if not isinstance(ref, str):
            return set()
        placed = self.wg.get("placed_features", {}).get(ref) or {}
        conf = placed.get("feature")
        names = [ref]
        if isinstance(conf, str):
            names.append(conf)
            conf = self.wg.get("configured_features", {}).get(conf)
        if isinstance(conf, dict) and isinstance(conf.get("type"), str):
            names.append(conf["type"])
        out = set()
        for n in names:
            ns, _, path = n.partition(":")
            path = re.sub(r"(_feature|_placed|_common|_rare|_patch)+$", "", path)
            if ns != "minecraft" and "%s:%s" % (ns, path) in self.blocks:
                out.add("%s:%s" % (ns, path))
        return out

    def world_blocks(self):
        self.dim_blocks = {}
        for d in self.dims:
            info = self.wg["dimensions"][d]
            blocks, guessed = set(), set()
            for b in info["biomes"]:
                for feat in self.wg["biomes"].get(b, {}).get("features", []):
                    found = self.feature_blocks(feat)
                    blocks |= found
                    if not found:
                        guessed |= self.guess_blocks(feat)
            ns = info.get("noise_settings")
            if ns and ns in self.wg.get("noise_settings", {}):
                self.names(self.wg["noise_settings"][ns], blocks)
            blocks.discard("minecraft:air")
            self.dim_blocks[d] = blocks
            outs = [BLOCK + b for b in sorted(blocks)]
            self.add("world:" + d, "world", tools=[g(DIM + d)], outs=outs, note="placed by world generation")
            guessed -= blocks
            if guessed:
                self.add("world?:" + d, "world", tools=[g(DIM + d)], outs=[BLOCK + b for b in sorted(guessed)], soft=True,
                         note="placed by a feature of a mod's own type that names no block; taken to be the block it is named after")
                self.notes["blocks taken to be placed by features named after them"] += len(guessed)

    def grow_rules(self):
        for b, info in self.blocks.items():
            outs = set()
            for f in info.get("grows", ()):
                outs |= self.feature_blocks(f, placed=False)
            outs -= {b, "minecraft:air"}
            if outs:
                self.add("grow:" + b, "grow", tools=[g(BLOCK + b)], outs=[BLOCK + x for x in sorted(outs)],
                         note="grows into " + ", ".join(info["grows"]))

    # ---- blocks ----

    def loot(self, ref):
        return self.book.loot.items(ref)

    def block_rules(self):
        for item, info in self.items.items():
            b = info.get("block")
            if b:
                self.add("place:" + item, "place", ins=[g(item)], outs=[BLOCK + b])
        for b, info in self.blocks.items():
            item = info.get("item")
            if item in self.items and self.items[item].get("block") != b:
                self.add("place:%s>%s" % (item, b), "place", ins=[g(item)], outs=[BLOCK + b], note="the item set down another way")
            table = info.get("loot")
            if table:
                self.loot_users[table].add("block")
                drops = self.loot(table)
                if drops:
                    self.add("break:" + b, "break", tools=[g(BLOCK + b)], outs=sorted(drops))
                elif table not in self.f.loot_tables and item in self.items:
                    self.add("break:" + b, "break", tools=[g(BLOCK + b)], outs=[item], soft=True,
                             note="its loot table %s is not in the dump: the block drops by code, taken to drop its own item" % table)
                    self.notes["blocks taken to drop their own item (no loot table)"] += 1

    # ---- mobs ----

    def structure_dims(self, sid):
        s = self.wg.get("structures", {}).get(sid, {})
        biomes = s.get("biomes", [])
        if isinstance(biomes, str):
            biomes = self.f.tag("minecraft:worldgen/biome", biomes[1:]) if biomes.startswith("#") else [biomes]
        dims = set()
        for b in biomes:
            if isinstance(b, str):
                dims |= self.biome_dims.get(b, set())
        return dims

    def mob_rules(self):
        for d in self.dims:
            mobs = set()
            for b in self.wg["dimensions"][d]["biomes"]:
                mobs |= set(self.wg["biomes"].get(b, {}).get("spawns", []))
            self.add("spawn:" + d, "spawn", tools=[g(DIM + d)], outs=[MOB + m for m in sorted(mobs)], note="spawns in a biome")
        for sid, s in self.wg.get("structures", {}).items():
            mobs = set()
            for cat in (s.get("spawn_overrides") or {}).values():
                for sp in cat.get("spawns", []) if isinstance(cat, dict) else []:
                    if isinstance(sp, dict) and isinstance(sp.get("type"), str):
                        mobs.add(sp["type"])
            if not mobs:
                continue
            dims = self.structure_dims(sid)
            self.add("spawn:" + sid, "spawn", tools=[g(*[DIM + d for d in dims])] if dims else [],
                     outs=[MOB + m for m in sorted(mobs)], soft=not dims, note="spawns in the structure " + sid)
        for item, info in self.items.items():
            if info.get("egg"):
                self.add("egg:" + item, "egg", ins=[g(item)], outs=[MOB + info["egg"]])
        for e, info in self.f.entities.items():
            table = info.get("loot")
            if table:
                self.loot_users[table].add("mob")
                drops = self.loot(table)
                if drops:
                    self.add("kill:" + e, "kill", tools=[g(MOB + e)], outs=sorted(drops))

    # ---- fluids ----

    def fluid_rules(self):
        src = self.book.fluid_source
        for b, info in self.blocks.items():
            if info.get("fluid"):
                self.add("fluidblock:" + b, "world", tools=[g(BLOCK + b)], outs=[FLUID + src.get(info["fluid"], info["fluid"])],
                         note="the fluid of a block in the world")
        # a fluid poured out stands as its block
        for b, info in self.blocks.items():
            if info.get("fluid"):
                fl = src.get(info["fluid"], info["fluid"])
                self.add("pour:" + b, "world", tools=[g(FLUID + fl)], outs=[BLOCK + b], note="the fluid, poured out")
        for fl, info in self.f.fluids.items():
            bucket = info.get("bucket")
            if not bucket or src.get(fl, fl) != fl:
                continue
            empty = self.items.get(bucket, {}).get("remains", "minecraft:bucket")
            self.add("fill:" + bucket, "bucket", ins=[g(empty), g(FLUID + fl, count=1000)], outs=[bucket])
            self.add("empty:" + bucket, "bucket", ins=[g(bucket)], outs=[FLUID + fl, empty])

    # ---- structures ----

    def structure_links(self):
        """Which dimensions a structure file can stand in: through the jigsaw pools to the structures, to their biomes."""
        files = {s["id"]: s for s in self.f.structures}
        self.files = files
        pools = self.wg.get("template_pools", {})

        def pool_files(pid, seen_pools, out):
            if pid in seen_pools or pid not in pools:
                return
            seen_pools.add(pid)
            p = pools[pid]
            if isinstance(p.get("fallback"), str):
                pool_files(p["fallback"], seen_pools, out)

            def element(e):
                if not isinstance(e, dict):
                    return
                loc = e.get("location")
                if isinstance(loc, str) and loc not in out:
                    out.add(loc)
                    for nxt in files.get(loc, {}).get("pools", []):
                        pool_files(nxt, seen_pools, out)
                for sub in e.get("elements", []) if isinstance(e.get("elements"), list) else []:
                    element(sub)

            for el in p.get("elements", []):
                element(el.get("element") if isinstance(el, dict) else None)

        self.file_dims = collections.defaultdict(set)
        self.file_how = {}
        for sid, s in self.wg.get("structures", {}).items():
            dims = self.structure_dims(sid)
            if not dims:
                continue
            start = s.get("start_pool")
            if isinstance(start, str):
                found = set()
                pool_files(start, set(), found)
                for fid in found:
                    self.file_dims[fid] |= dims
                    self.file_how[fid] = "jigsaw"
            # structures built by code name their files after themselves
            ns, name = sid.split(":", 1)
            for fid in files:
                if fid not in self.file_how and fid.startswith(ns + ":") and (fid == sid or fid.startswith(sid + "/") or fid.split(":", 1)[1].startswith(name)):
                    self.file_dims[fid] |= dims
                    self.file_how.setdefault(fid, "name")
        self.notes["structure files"] = len(files)
        self.notes["structure files placed in a dimension"] = len(self.file_dims)

    def structure_rules(self):
        boxes = collections.defaultdict(lambda: {"blocks": set(), "mobs": set(), "items": set()})
        table_dims = collections.defaultdict(set)
        table_seen = set()
        for fid, s in self.files.items():
            dims = frozenset(self.file_dims.get(fid, ()))
            guessed = False
            if not dims:
                guess = mechanics.guess_dim(fid, self.dims)
                if guess:
                    dims, guessed = frozenset([guess]), True
                    self.notes["structure files placed by their name only"] += 1
                else:
                    self.notes["structure files whose place is not known"] += 1
            box = boxes[(dims, guessed)]
            box["blocks"] |= {b for b in s.get("blocks", []) if b in self.blocks}
            box["mobs"] |= {m for m in s.get("spawners", []) + s.get("entities", []) if m in self.f.entities}
            box["items"] |= {i for i in s.get("items", []) if i in self.items}
            for t in s.get("loot", []):
                table_seen.add(t)
                if not guessed:
                    table_dims[t] |= dims
        skip_blocks = {"minecraft:air", "minecraft:jigsaw", "minecraft:structure_block", "minecraft:structure_void", "minecraft:cave_air"}
        for (dims, guessed), box in boxes.items():
            tools = [g(*[DIM + d for d in sorted(dims)])] if dims else []
            name = "+".join(sorted(dims)) if dims else "somewhere"
            outs = [BLOCK + b for b in sorted(box["blocks"] - skip_blocks)] + [MOB + m for m in sorted(box["mobs"])] + sorted(box["items"])
            note = "stands in structures" + (" taken to be there by their name" if guessed else "" if dims else " whose place is not known")
            self.add("structures:" + name + ("?" if guessed else ""), "structure", tools=tools, outs=outs, soft=guessed or not dims, note=note)
        for sid, things in mechanics.CODE_STRUCTURES.items():
            dims = self.structure_dims(sid)
            outs = [t for t in things if t.startswith(MOB) and t[len(MOB):] in self.f.entities]
            outs += [BLOCK + b for b in things if b in self.blocks]
            if sid in self.wg.get("structures", {}) and outs:
                self.add("structures:" + sid, "structure", tools=[g(*[DIM + d for d in sorted(dims)])] if dims else [], outs=outs,
                         soft=not dims, note="stands in the structure %s, which is built by code (mechanics.CODE_STRUCTURES)" % sid)
        for t in table_seen:
            self.loot_users[t].add("structure")
            drops = self.loot(t)
            dims = table_dims[t]
            if drops:
                guess = None if dims else mechanics.guess_dim(t, self.dims)
                tools = [g(*[DIM + d for d in sorted(dims)])] if dims else [g(DIM + guess)] if guess else []
                self.add("chest:" + t, "chest", tools=tools, outs=sorted(drops), soft=not dims,
                         note="loot of containers in structures" + ("" if dims else " whose place is not known" + (", taken to be in %s by its name" % guess if guess else "")))

    # ---- loot that is neither a block's nor a mob's ----

    def loot_rules(self):
        referenced = set()

        def refs(j):
            if isinstance(j, dict):
                if str(j.get("type", "")).endswith("loot_table") and isinstance(j.get("value"), str):
                    referenced.add(j["value"])
                for v in j.values():
                    refs(v)
            elif isinstance(j, list):
                for v in j:
                    refs(v)

        for t, j in self.f.loot_tables.items():
            refs(j)
        for t, j in self.f.loot_tables.items():
            if self.loot_users.get(t) or not isinstance(j, dict):
                continue
            kind = str(j.get("type", "")).replace("minecraft:", "")
            drops = self.loot(t)
            if not drops:
                continue
            path = t.split(":", 1)[1]
            # a table named after an item belongs to that item (Botania's dice of fate rolls dice_of_fate/...)
            owner = "%s:%s" % (t.split(":", 1)[0], path.split("/")[0])
            if "/" in path and owner in self.items and kind in ("gift", "chest", "generic", "command", ""):
                self.add("use:" + t, "loot", ins=[g(owner)], outs=sorted(drops), note="what %s gives when used (the table is named after it)" % owner)
                continue
            if "/" in path and owner in self.f.entities and kind in ("entity", "gift", "generic", ""):
                self.add("kill:" + t, "kill", tools=[g(MOB + owner)], outs=sorted(drops), note="what %s leaves (the table is named after it)" % owner)
                continue
            if kind == "fishing":
                dim = mechanics.guess_dim(t, self.dims)
                self.add("fishing:" + t, "loot", tools=[g("minecraft:fishing_rod")] + ([g(DIM + dim)] if dim else []), outs=sorted(drops),
                         note="fishing" + (" in %s" % dim if dim else ""))
            elif kind == "barter":
                # the mob that barters is named in the table (stranghoul_bartering), else it is the piglin
                ns = t.split(":", 1)[0]
                word = re.sub(r"_?barter(ing)?$", "", path.split("/")[-1])
                mob = "%s:%s" % (ns, word) if "%s:%s" % (ns, word) in self.f.entities else "minecraft:piglin"
                self.add("barter:" + t, "loot", ins=[g("minecraft:gold_ingot")] if mob == "minecraft:piglin" else [], tools=[g(MOB + mob)],
                         outs=sorted(drops), note="bartering with " + mob + ("" if mob == "minecraft:piglin" else " (what it takes is not followed)"))
            elif kind == "gift":
                dim = mechanics.guess_dim(t, self.dims) or "minecraft:overworld"
                self.add("gift:" + t, "loot", tools=[g(DIM + dim)], outs=sorted(drops), note="a gift of a mob, in %s" % dim)
            elif kind == "archaeology":
                dims = mechanics.TABLE_DIMS.get(t)
                self.add("brush:" + t, "loot", tools=[g("minecraft:brush")] + ([g(DIM + dims)] if dims else []), outs=sorted(drops),
                         soft=not dims, note="brushed out of suspicious blocks")
            elif t in referenced:
                continue    # part of another table
            elif t in mechanics.TABLE_DIMS:
                self.add("chest:" + t, "chest", tools=[g(DIM + mechanics.TABLE_DIMS[t])], outs=sorted(drops),
                         note="loot of a structure the game builds by code")
            elif t in self.book.loot.added_tables:
                continue    # added to other tables by a loot modifier, counted there
            else:
                what = {"chest": "a container's loot that no structure file names", "entity": "a mob's loot that no mob type names",
                        "block": "a block's loot that no block names", "equipment": "what a mob wears"}.get(kind, "a loot table whose use is not known")
                dim = mechanics.guess_dim(t, self.dims)
                self.add("loot:" + t, "loot", tools=[g(DIM + dim)] if dim else [], outs=sorted(drops), soft=True,
                         note=what + (", taken to be in %s by its name" % dim if dim else ""))
                self.notes["loot tables taken as there (" + what + ")"] += 1
        for name, items in self.book.loot.unbound:
            self.add("modifier:" + name, "loot", outs=sorted(items), soft=True, note="a loot modifier that names no table it adds to")
            self.notes["loot modifiers that name no table"] += 1

    # ---- Forbidden Arcanus' forge ----

    def ritual_rules(self):
        """A ritual takes its main ingredient and the inputs on the pedestals, at a forge of at least its tier."""
        tiers = ["forbidden_arcanus:hephaestus_forge_tier_%d" % t for t in range(1, 6)]
        if not all(t in self.items for t in tiers):
            return
        for d in self.f.data_files:
            m = re.search(r"^(.+):forbidden_arcanus/hephaestus_forge/ritual/(.+)\.json$", d["file"])
            j = d.get("json")
            if not m or not isinstance(j, dict):
                continue
            rid = "%s:hephaestus_forge/%s" % (m.group(1), m.group(2))
            ins = []
            for part in [{"amount": 1, "ingredient": j.get("main_ingredient")}] + list(j.get("inputs") or []):
                nodes = self.ingredient(part.get("ingredient") if isinstance(part, dict) else None)
                if nodes is None:
                    self.notes["forge rituals left out (an ingredient that is not read)"] += 1
                    ins = None
                    break
                ins.append(Group(frozenset(nodes), part.get("amount", 1), ""))
            if ins is None:
                continue
            tier = j.get("forge_tier", 1)
            res = j.get("result") or {}
            tools = [g(*[BLOCK + "forbidden_arcanus:hephaestus_forge_tier_%d" % t for t in range(tier, 6)]), g("forbidden_arcanus:darkstone_pedestal")]
            item = res.get("result_item")
            # a stack, or the bare id of what a transmute_input result turns the main ingredient into
            item = {"id": item} if isinstance(item, str) else item
            if isinstance(item, dict) and item.get("id") in self.items:
                outs = [Out(bee_item(item["id"], item.get("components")), item.get("count", 1), 1.0)]
            elif isinstance(res.get("result_tier"), int):
                t = res["result_tier"]
                tools[0] = g(BLOCK + "forbidden_arcanus:hephaestus_forge_tier_%d" % (t - 1)) if t > 1 else tools[0]
                outs = [BLOCK + "forbidden_arcanus:hephaestus_forge_tier_%d" % t, "forbidden_arcanus:hephaestus_forge_tier_%d" % t]
            else:
                self.notes["forge rituals left out (a result that is no item)"] += 1
                continue
            self.add(rid, "ritual", ins=ins, tools=tools, outs=outs, note="a ritual of the Hephaestus forge, tier %d or higher" % tier)

    def ingredient(self, j):
        """The items of an ingredient written in a data file: an item, a tag, or a list of them. None if it is something else."""
        if isinstance(j, list):
            out = set()
            for x in j:
                got = self.ingredient(x)
                if got is None:
                    return None
                out |= got
            return out
        if isinstance(j, dict) and isinstance(j.get("item"), str):
            return {j["item"]} if j["item"] in self.items else set()
        if isinstance(j, dict) and isinstance(j.get("tag"), str):
            return set(self.f.tag("minecraft:item", j["tag"]))
        # Productive Bees' ingredient of an item with components: a bee's spawn egg of one kind
        if isinstance(j, dict) and j.get("type") == "productivebees:component" and isinstance(j.get("items"), str):
            return {bee_item(j["items"], j.get("components"))}
        return None

    # ---- Hostile Neural Networks ----

    def data_model_rules(self):
        """A data model learns a mob from kills; the simulation chamber turns it and a matrix into predictions, the fabricator predictions into drops."""
        need = ["hostilenetworks:blank_data_model", "hostilenetworks:deep_learner", "hostilenetworks:sim_chamber",
                "hostilenetworks:prediction_matrix", "hostilenetworks:loot_fabricator"]
        if not all(n in self.items for n in need):
            return
        for d in self.f.data_files:
            m = re.search(r"^[^:]+:data_models/(.+)\.json$", d["file"])
            j = d.get("json")
            if not m or not isinstance(j, dict) or j.get("entity") not in self.f.entities:
                continue
            e = j["entity"]
            model, pred = "hostilenetworks:data_model[%s]" % e, "hostilenetworks:prediction[%s]" % e
            self.add("hnn_learn:" + e, "mechanic", ins=[g("hostilenetworks:blank_data_model")], tools=[g("hostilenetworks:deep_learner"), g(MOB + e)],
                     outs=[model], note="a data model in a deep learner learns from killing the mob")
            outs = [pred]
            base = j.get("base_drop") or {}
            if base.get("id") in self.items:
                outs.append(Out(base["id"], base.get("count", 1), 1.0))
            self.add("hnn_simulate:" + e, "mechanic", ins=[g("hostilenetworks:prediction_matrix")], tools=[g("hostilenetworks:sim_chamber"), g(model)],
                     outs=outs, note="the simulation chamber runs the data model")
            drops = [Out(x["id"], x.get("count", 1), 1.0) for x in j.get("fabricator_drops") or [] if isinstance(x, dict) and x.get("id") in self.items]
            self.add("hnn_fabricate:" + e, "mechanic", ins=[g(pred)], tools=[g("hostilenetworks:loot_fabricator")], outs=drops,
                     note="the loot fabricator makes one of the mob's drops from its prediction")

    # ---- trades and quests ----

    def trade_rules(self):
        n = 0
        sites = self.f.professions
        for prof, offers in (self.f.trades or {}).items():
            trader = MOB + ("minecraft:wandering_trader" if prof == "wandering_trader" else "minecraft:villager")
            tools = [g(trader)]
            # a villager takes its profession at the job site block, which must be set down (dumps before
            # professions.json leave it out)
            site = [i for b in sites.get(prof, ()) for i in [self.blocks.get(b, {}).get("item")] if i in self.items]
            if site:
                tools.append(g(*site, label="job site"))
            for o in offers:
                ins = [g(o["a"]["id"], count=o["a"].get("n", 1))]
                if "b" in o:
                    ins.append(g(o["b"]["id"], count=o["b"].get("n", 1)))
                n += 1
                self.add("trade:%s:%d" % (prof, n), "trade", ins=ins, tools=tools,
                         outs=[Out(o["out"]["id"], o["out"].get("n", 1), 1.0)], note="%s, level %s" % (prof, o.get("level")))

    def quest_rules(self):
        q = self.f.quests or {}
        tables = q.get("tables", {})

        def rewards(rs, depth=0):
            out = []
            for r in rs:
                if "item" in r:
                    out.append(Out(r["item"]["id"], r.get("count", 1), 1.0))
                elif "table" in r and depth < 3:
                    out += rewards(tables.get(r["table"], {}).get("rewards", []), depth + 1)
            return out

        for quest in q.get("quests", []):
            tools = [g(QUEST + d) for d in quest.get("after", [])]
            for t in quest.get("tasks", []):
                if "item" in t:
                    tools.append(g(t["item"]["id"], count=t.get("count", 1)))
            outs = [Out(QUEST + quest["id"], 1, 1.0)] + rewards(quest.get("rewards", []))
            self.add("quest:" + quest["id"], "quest", tools=tools, outs=outs, soft=True,
                     note="quest \"%s\" in %s" % (quest.get("title") or quest["id"], quest.get("chapter_title") or quest.get("chapter")))

    # ---- bees ----

    def bee_rules(self):
        """A bee kind is there when its mob is, or its spawn egg; and a kind of bee is its mob."""
        kinds = set()
        for rule in self.book.rules:
            for grp in rule.needs():
                kinds |= {n for n in grp.nodes if n.startswith(BEE)}
            kinds |= {o.node for o in rule.outs if o.node.startswith(BEE)}
        eggs = set()
        for rule in self.book.rules:
            for grp in rule.needs():
                eggs |= {n for n in grp.nodes if n.startswith("productivebees:spawn_egg_configurable_bee[")}
            eggs |= {o.node for o in rule.outs if o.node.startswith("productivebees:spawn_egg_configurable_bee[")}
        incubator = "productivebees:incubator" in self.items and "productivebees:honey_treat" in self.items
        for egg in sorted(eggs):
            kind = egg[egg.index("[") + 1:-1]
            self.add("egg:" + egg, "egg", ins=[g(egg)], outs=[BEE + kind])
            if incubator:
                self.add("incubate:" + egg, "mechanic", ins=[g(*(self.f.tag("minecraft:item", "c:eggs") or ["minecraft:egg"])), g("productivebees:honey_treat")],
                         tools=[g("productivebees:incubator"), g(BEE + kind)], outs=[egg], soft=True,
                         note="the incubator makes the spawn egg from an egg and a honey treat that carries the type gene of a bee of this kind "
                              "(IncubatorBlockEntity); how the gene is had is not followed")
        for kind in sorted(kinds):
            mob = kind[len(BEE):]
            for cand in (mob, mob + "_bee"):
                if cand in self.f.entities:
                    self.add("bee:" + cand, "mechanic", tools=[g(MOB + cand)], outs=[kind], note="the mob is the bee")
                    break

    # ---- what is written down by hand ----

    def mechanic_rules(self):
        known = lambda n: mechanics.exists(n, self.f)
        for rid, kind, ins, tools, outs, note in mechanics.rules(self.f, self.book):
            groups = []
            ok = True
            for part in (ins, tools):
                gs = []
                for spec in part:
                    spec = spec if isinstance(spec, tuple) else (spec, 1)
                    nodes = set()
                    for alt in spec[0].split("|"):
                        nodes |= mechanics.expand(alt, self.f)
                    nodes = {n for n in nodes if known(n)}
                    if not nodes:
                        ok = False
                        self.notes["hand rules left out (an id is no thing of this pack): " + rid] += 1
                    gs.append(Group(frozenset(nodes), spec[1], spec[0] if "|" in spec[0] or spec[0].startswith("#") else ""))
                groups.append(gs)
            outs = [o for o in outs if known(o)]
            if ok and outs:
                self.add(rid, kind, ins=groups[0], tools=groups[1], outs=outs, note=note)
        # a dimension nobody wrote an entry for is taken to be open with its stage
        have = {o.node for r in self.rules if r.kind == "travel" for o in r.outs}
        for d in self.dims:
            if DIM + d not in have:
                start = d == "minecraft:overworld"
                self.add("travel:" + d, "travel", outs=[DIM + d], soft=not start,
                         note="where players start" if start else "how one gets there is not written down; taken as open with its stage (soft)")
