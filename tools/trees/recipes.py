"""Turns the dumped recipes into rules: what goes in, what must stand there, what comes out.

A rule has inputs (a list of groups; a group is satisfied by any one of its nodes), tools
(groups like inputs that are needed and not used up: machines, catalysts, moulds) and outputs.

Nodes are plain strings, see nodes.py.

How a recipe is read
- Crafting, cooking, stonecutting and smithing recipes: from the vanilla interface (the
  ingredients as the game resolves them, the result item).
- Every other type: from what the game's recipe object holds (the dump's "scan"). The kind of
  a thing decides its part where it can: an ingredient is taken, never given. Stacks, fluids
  and plain registry entries go by the name of the field they sit in (OUT_WORDS, IN_WORDS,
  TOOL_WORDS below), and by ROLES for the types where the names mislead. SPECIAL holds the
  types that need more than that.
- A recipe that yields no input or no output this way is not guessed at: its type is counted
  in the coverage (see Book.coverage).
"""
import collections
import json
import re

from . import stations
from .loot import LootTables
from .nodes import BEE, BLOCK, CHEM, DIM, FLUID, MOB, Group, Out, Rule, base_of

# ---- words that tell what part a field plays ----

OUT_WORDS = ("output", "result", "secondar", "tertiary", "byproduct", "slag", "spoils", "drops", "stripp", "returned",
             "disassembly", "upgradedblock", "stateto", "newsoil", "afterburning", "product", "essenceoutput")
TOOL_WORDS = ("catalyst", "tool", "mold", "mould", "drill", "focusitems", "invariantitems")
IN_WORDS = ("ingredient", "reagent", "cast", "seed", "soil", "fuel", "cost", "material", "template", "base", "addition",
            "source", "solvent", "solute", "sacrifice", "sapling", "leaf", "ammo", "pedestal", "essences", "container",
            "statefrom", "mercury", "salt", "sulfur", "hand", "optional", "evaporant", "starter", "startitem",
            "storagecell", "upgradeitem", "target", "spirits", "recipeitems", "validitems", "gearitem", "items")
SKIP_WORDS = ("icon", "render", "display", "background", "cached", "cache", "biome", "dimension", "highlight",
              "incompatible", "rarity", "statchanges", "particletimeline", "transitional")

# Per type: path pattern (indices and map keys removed) -> in, out, tool, skip, or "any" (one of the
# leaves under this pattern is enough: they form one group).
ROLES = {
    "create:sequenced_assembly": {},   # SPECIAL
    "immersiveengineering:*": {r"renderFunction.*": "skip"},
    "mekanism:*": {r".*chemicalHolders": "skip"},
    "mekmm:*": {r".*chemicalHolders": "skip"},
    "theurgy:reformation": {r"sourcesNonNullList": "skip", r"target": "tool"},
    "theurgy:*": {r"result\.tag": "skip"},
    "occultism:*": {r"result\.tag": "skip"},
    "occultism:ritual": {r"ritualDummy": "skip", r"ritualRequirementSettings\.activationItem": "in",
                         r"ritualStartSettings\.itemToUse": "in"},
    "ars_nouveau:enchanting_apparatus": {r"ingredients": "skip"},   # the same as pedestalItems
    "ars_nouveau:enchantment": {r"ingredients": "skip"},
    "ars_nouveau:reactive_enchantment": {r"ingredients": "skip"},
    "ars_nouveau:spell_write": {r"ingredients": "skip"},
    "ars_nouveau:armor_upgrade": {r"ingredients": "skip"},
    "sauce:armor_upgrade": {r"ingredients": "skip"},
    "ars_elemental:netherite_upgrade": {r"ingredients": "skip"},
    "create:mechanical_crafting": {r"pattern\.data\.key": "skip"},
    "eidolon_repraised:worktable": {r"pattern_(core|outer)\.data\.key": "skip"},
    "botania:mana_infusion": {r"catalyst\.block": "tool"},
    "ae2:storage_cell_disassembly": {r"storageCell": "in", r"disassemblyItems": "out"},
    "ae2:crafting_unit_transform": {r"upgradedBlock": "out", r"upgradeItem": "in"},
    "farmersdelight:cooking": {r"container": "in", r"containerOverride": "skip"},
    "farmingforblockheads:market": {r"icon": "skip"},
    "malum:spirit_repair": {r"validItems": "skip"},     # repairs an item, makes none
    "malum:unchained_transmutation": {},
    "mysticalagriculture:awakening": {r"essences": "in"},
    "mysticalagriculture:enchanter": {r"inputs\.values\.(item|tag)": "skip"},
    "mysticalagriculture:soulium_spawner": {r"inputs\.values\.(item|tag)": "skip"},
    "productivebees:advanced_beehive": {r"itemOutput\.ingredient": "out"},
    "productivebees:centrifuge": {r"itemOutput\.ingredient": "out", r"fluidOutput": "out"},
    "productivetrees:sawmill": {r"secondary": "out", r"tertiary": "out"},
    "functionalstorage:custom_compacting": {r".*": "skip"},
    "irons_spellbooks:alchemist_cauldron_fill": {r"returned": "out"},
    "enderio:fire_crafting": {r"bases": "any", r"blockAfterBurning": "skip", r"results\.result": "out"},
    "botanypots:crop": {r"properties\.(soil|display.*|block|drops\.block|drops\.harvestState)": "skip",
                        r"properties\.input": "in", r"properties\.seed": "skip", r"properties\.drops\.drops\.drop": "out"},
    "pneumaticcraft:heat_properties": {r".*": "skip"},
    "ars_nouveau:caster_tome": {r".*": "skip"},
    "minecraft:blasting": {r"rawOutput": "skip", r"outputCache": "skip"},
    "forbidden_arcanus:clibano_combustion": {r"residueChance.*": "skip", r"requiredEnhancer.*": "skip"},
    "apotheosis:reforging": {r".*": "skip"},
    "industrialforegoing:laser_drill_ore": {r"output": "out", r"catalyst": "tool"},
    "industrialforegoing:laser_drill_fluid": {r"output": "out", r"catalyst": "tool", r"entityData.*": "skip"},
    "industrialforegoing:crusher": {r"output": "out"},
    "naturesaura:animal_spawner": {r"entity": "out"},
    "aether:incubation": {r"entity": "out"},
    "nuclear_radiation:mutation": {r"input\.type": "in", r"result\.type": "out"},
    "productivebees:block_conversion": {r"stateFrom": "in", r"stateTo": "out"},
    "eternal_starlight:geyser_smoking": {r"input": "in"},
    "ars_additions:charm_charging": {r"input": "in"},
    "immersiveengineering:metal_press": {r"mold": "tool"},
    "justdirethings:fluiddroprecipe": {r"catalyst": "in"},
    "create_mechanical_spawner:spawner": {r"mob\.mob": "skip", r"customLoot\.item": "out"},
    "apothic_spawners:spawner_modifier": {r".*": "skip"},
    "oritech:augment_data": {r".*": "skip"},
    "createoreexcavation:vein": {r".*": "skip"},
    "immersiveengineering:mineral_mix": {r"background": "skip"},
    "hexerei:mixingcauldron": {r"fluid": "in"},
    "hexerei:dipper": {r"input": "in", r"fluid": "in"},
    "hexerei:cauldron_filling": {r"fluid": "out"},
    "hexerei:cauldron_emptying": {r"fluid": "in"},
    "hexerei:fluid_mixing": {r"fluid": "in"},
    "irons_spellbooks:alchemist_cauldron_empty": {r"fluid": "in"},
    "irons_spellbooks:alchemist_cauldron_brew": {r"fluidIn": "in"},
    "ae2:transform": {r"circumstance\.fluidTag": "tool"},
    "nuclearcraft:nc_ore_veins": {r"ores\.ingredient": "out"},
    "framedblocks:frame": {r"additives\.srcTag": "skip"},
}

# Outputs a recipe holds only as an amount, the fluid being fixed by its type: (field, fluid).
IMPLIED = {
    "immersiveengineering:coke_oven": [("creosoteOutput", "immersiveengineering:creosote")],
}

# Types whose recipes take nothing: they stand for the world or a machine that makes things from nothing.
NO_INPUT = {"nuclearcraft:nc_ore_veins", "immersiveengineering:mineral_mix", "industrialforegoing:stonework_generate"}

# Recipe types that change an item instead of making one, or that are no recipe at all (fuel
# values, heat tables, bans): they are left out on purpose and counted as such.
NOT_A_RECIPE = {
    "almostunified:client_recipe_tracker": "Almost Unified's list for clients",
    "pneumaticcraft:heat_properties": "a table of block temperatures",
    "pneumaticcraft:fuel_quality": "fuel values",
    "immersiveengineering:generator_fuel": "fuel values",
    "immersiveengineering:blast_furnace_fuel": "fuel values",
    "immersiveengineering:thermoelectric_source": "heat values",
    "immersiveengineering:windmill_biome": "wind values",
    "immersiveengineering:fertilizer": "fertilizer values",
    "createaddition:liquid_burning": "fuel values",
    "oritech:fuel_generator": "fuel values", "oritech:bio_generator": "fuel values",
    "oritech:lava_generator": "fuel values", "oritech:steam_engine": "fuel values", "oritech:reactor": "fuel values",
    "oritech:augment_data": "research costs of augments",
    "aether:item_placement_ban": "a ban", "aether:block_placement_ban": "a ban",
    "aether:accessory_freezable": "freezing of worn items", "aether:icestone_freezable": "freezing of blocks",
    "apothic_spawners:spawner_modifier": "changes a spawner",
    "apotheosis:reforging": "rerolls an item", "apotheosis:socketing": "changes an item",
    "apotheosis:add_sockets": "changes an item", "apotheosis:unnaming": "changes an item",
    "apotheosis:withdrawal": "changes an item", "apotheosis:malice": "changes an item",
    "apotheosis:supremacy": "changes an item", "apotheosis:purity_upgrade": "changes a gem",
    "ars_nouveau:caster_tome": "spells of the tomes found as loot",
    "ars_nouveau:scry_ritual": "what a ritual shows", "ars_additions:locate_structure": "what a ritual finds",
    "eidolon_repraised:chant": "a spell", "enderio:weather_change": "changes the weather",
    "malum:spirit_repair": "repairs an item", "reliquary:infernal_tear_value": "experience values",
    "botanypots:fertilizer": "fertilizer values", "botanypots:pot_interaction": "changes the soil of a pot",
    "botanypots:soil": "soils of the pots", "createoreexcavation:vein": "where veins are (drilling holds what they give)",
    "nuclear_radiation:shielding_upgrade": "changes an item", "ae2:matter_cannon": "ammunition values",
    "functionalstorage:custom_compacting": "what a compacting drawer treats as one",
    "immersiveengineering:rgb": "a colour", "forbidden_arcanus:apply_modifier": "changes an item",
    "eternal_starlight:tool_modification": "changes an item",
    "minecraft:smithing_trim": "trims an armour piece",
    "mysticalagriculture:enchanter": "enchants an item", "enderio:enchanting": "gives an enchantment",
    "ars_nouveau:enchantment": "enchants an item", "ars_nouveau:reactive_enchantment": "enchants an item",
    "ars_nouveau:spell_write": "writes a spell on an item", "ars_nouveau:prestidigitation": "changes an item",
    "ars_nouveau:armor_upgrade": "changes an item", "ars_elemental:netherite_upgrade": "changes an item",
    "ars_additions:imbue_scroll": "changes an item", "ars_additions:bulk_scribing": "changes an item",
    "ars_nouveau:dispel_entity": "changes a mob", "ars_nouveau:summon_ritual": "what a ritual summons",
    "malum:soul_binding": "binds a geas to an item", "botania:brew": "a brew, no item of its own",
    "ironfurnaces:generator_blasting": "fuel values", "tempad:upgrade": "changes an item",
    "apotheosis:gem_cutting": "changes a gem", "productivebees:bee_nbt_changer": "changes a bee",
    "mekanism:energy_conversion": "energy values", "oritech:cooler": "coolant values",
    "nuclearcraft:fusion_coolant": "coolant values", "nuclearcraft:accelerator_coolant": "coolant values",
    "eidolon_repraised:ritual_brazier_location": "what a ritual finds",
}


def variant(entry):
    """The node of an item entry "id" or "id{components}". Only a bee's kind makes another node."""
    i = entry.find("{")
    if i < 0:
        return entry
    base = entry[:i]
    if base.startswith("productivebees:"):
        try:
            comp = json.loads(entry[i:])
        except ValueError:
            return base
        return bee_item(base, comp)
    return base


def bee_item(base, comp):
    if not isinstance(comp, dict):
        return base
    kind = comp.get("productivebees:bee_type")
    if not kind and isinstance(comp.get("minecraft:entity_data"), dict):
        kind = comp["minecraft:entity_data"].get("type")
    return "%s[%s]" % (base, kind) if isinstance(kind, str) else base


def norm_path(path):
    return re.sub(r"\[\d+\]|\{[^}]*\}", "", path)


class Book:
    """All rules made from the dump's recipes, and what could not be read."""

    def __init__(self, facts):
        self.f = facts
        self.items = facts.items
        self.sets = facts.itemsets
        self.fluid_source = {k: v.get("source", k) for k, v in facts.fluids.items()}
        self.rules = []
        # per type: how many recipes, how they were read
        self.count = collections.Counter()
        self.read = collections.Counter()        # recipes turned into a rule
        self.unread = collections.defaultdict(collections.Counter)   # type -> reason -> n
        self.unsure = collections.defaultdict(collections.Counter)   # type -> "kind path" -> n (leaves with no part)
        self.uncovered = collections.defaultdict(collections.Counter)  # type -> id named in the JSON, in no leaf
        self.how = {}                            # type -> "interface", "fields", "special"
        self.example = {}                        # (type, reason) -> one recipe id
        self.role_cache = {}
        self.known = None
        self.loot = LootTables(facts)
        wg = facts.worldgen or {}
        self.biome_dims = collections.defaultdict(set)
        for d, info in wg.get("dimensions", {}).items():
            for b in info.get("biomes", []):
                self.biome_dims[b].add(d)

    # ---- nodes of leaves ----

    def fluid(self, fid):
        return FLUID + self.fluid_source.get(fid, fid)

    def ing_nodes(self, leaf):
        if "s" in leaf:
            return frozenset(variant(e) for e in self.sets[leaf["s"]])
        if "i" in leaf:
            return frozenset([variant(leaf["i"])])
        return frozenset()

    def ing_label(self, leaf):
        if leaf.get("tags"):
            return " | ".join("#" + t for t in leaf["tags"])
        if leaf.get("custom"):
            return leaf["custom"]
        return ""

    def leaf_nodes(self, leaf):
        """(nodes, count) of a scan leaf, or None when it names nothing a rule can use."""
        k = leaf["k"]
        of = leaf.get("of") or {}
        if k == "ing":
            return self.ing_nodes(leaf), leaf.get("n", of.get("count", 1))
        if k == "stack":
            comp = leaf.get("c")
            node = bee_item(leaf["id"], comp) if leaf["id"].startswith("productivebees:") else leaf["id"]
            return frozenset([node]), leaf.get("n", 1)
        if k == "item":
            n = of.get("count", of.get("amount", 1))
            return frozenset([leaf["id"]]), n if isinstance(n, (int, float)) and n > 0 else 1
        if k == "fluid_ing":
            if "s" in leaf:
                return frozenset(self.fluid(e) for e in self.sets[leaf["s"]]), leaf.get("n", 1000)
            if "i" in leaf:
                return frozenset([self.fluid(leaf["i"])]), leaf.get("n", 1000)
            return frozenset(), leaf.get("n", 1000)
        if k in ("fluid", "fluid_ref"):
            return frozenset([self.fluid(leaf["id"])]), leaf.get("n", of.get("amount", 1000))
        if k == "block":
            return frozenset([BLOCK + leaf["id"]]), 1
        if k == "entity":
            return frozenset([MOB + leaf["id"]]), 1
        if k == "reg":
            reg = leaf.get("reg", "")
            if reg == "mekanism:chemical":
                return frozenset([CHEM + leaf["id"]]), of.get("amount", 1)
            if reg.startswith("malum:spirit"):
                item = leaf["id"] + "_spirit"
                return (frozenset([item]), of.get("count", 1)) if item in self.items else None
            return None
        if k == "tag":
            reg = leaf.get("reg", "")
            members = self.f.tag(reg, leaf["id"])
            if reg == "minecraft:item":
                return frozenset(members), 1
            if reg == "minecraft:fluid":
                return frozenset(self.fluid(m) for m in members), 1000
            if reg == "minecraft:block":
                return frozenset(BLOCK + m for m in members), 1
            if reg == "mekanism:chemical":
                return frozenset(CHEM + m for m in members), 1
            if reg == "minecraft:entity_type":
                return frozenset(MOB + m for m in members), 1
            if reg == "minecraft:worldgen/biome":
                # a recipe tied to biomes: the dimensions that have one of them
                dims = set()
                for m in members:
                    dims |= self.biome_dims.get(m, set())
                return (frozenset(DIM + d for d in dims), 1) if dims else None
            return None
        return None

    # ---- parts ----

    def role(self, rtype, leaf):
        path = norm_path(leaf["p"])
        key = (rtype, leaf["k"], path)
        if key not in self.role_cache:
            self.role_cache[key] = self._role(rtype, leaf["k"], path)
        return self.role_cache[key]

    def _role(self, rtype, kind, path):
        for scope in (rtype, rtype.split(":")[0] + ":*"):
            for pattern, role in ROLES.get(scope, {}).items():
                if re.fullmatch(pattern, path):
                    return role
        if kind == "key":
            return "skip"
        if kind == "tag" and "biome" in path.lower():
            return "where"
        for seg in path.lower().split("."):
            if any(w in seg for w in SKIP_WORDS):
                return "skip"
            if "input" in seg:
                return "in"
            if any(w in seg for w in OUT_WORDS):
                return "out"
            if any(w in seg for w in TOOL_WORDS):
                return "tool"
            if any(w in seg for w in IN_WORDS):
                return "in"
        if kind in ("ing", "fluid_ing"):
            return "in"
        if kind in ("stack", "fluid"):
            return "out?"
        return None

    # ---- building ----

    def build(self):
        for r in self.f.recipes:
            rtype = r["type"] if r["type"] != "null" else r.get("serializer", "null")
            r["_type"] = rtype
            self.count[rtype] += 1
            needs = stations.of(rtype, r, self)
            r["_station"] = bool(needs)
            rule = self.one(r, rtype)
            if rule is None:
                continue
            if all(o.node in {n for g in rule.ins for n in g.nodes if len(g.nodes) == 1} for o in rule.outs):
                self.miss(rtype, "left out: gives only what it takes (changes or multiplies an item)", r["id"])
                continue
            for key, fluid in IMPLIED.get(rtype, ()):
                amount = (r.get("own") or {}).get(key)
                if isinstance(amount, (int, float)) and amount > 0 and fluid in self.f.fluids:
                    rule.outs.append(Out(self.fluid(fluid), amount, 1.0))
            rule.hold = r.get("hold", 0)
            if "v_out" in r:
                rule.primary = r["v_out"]["id"]
            rule.lock_ids = r.get("lock_ids")
            if rule.lock_ids is None and rule.primary is None:
                rule.lock_ids = named_results(r.get("json"))
            for g in needs:
                if g not in rule.tools:
                    rule.tools.append(g)
            self.rules.append(rule)
            self.read[rtype] += 1
            self.check_json(r, rtype, rule)
        return self.rules

    def miss(self, rtype, why, rid=""):
        self.unread[rtype][why] += 1
        self.example.setdefault((rtype, why), rid)
        return None

    def one(self, r, rtype):
        if rtype in NOT_A_RECIPE:
            return self.miss(rtype, "left out: " + NOT_A_RECIPE[rtype], r["id"])
        if r.get("serializer") in NOT_A_RECIPE:
            return self.miss(rtype, "left out: " + NOT_A_RECIPE[r["serializer"]], r["id"])
        special = SPECIAL.get(rtype)
        if special:
            self.how[rtype] = "special"
            rule = special(self, r, rtype)
            if rule is None:
                return self.miss(rtype, "its own reader found no input or no output", r["id"])
            return rule
        if rtype in INTERFACE:
            self.how[rtype] = "interface"
            return self.from_interface(r, rtype)
        self.how.setdefault(rtype, "fields")
        return self.from_fields(r, rtype)

    def from_interface(self, r, rtype):
        """Crafting and the furnaces: the ingredients and the result as the game answers them."""
        ins = collections.OrderedDict()
        for leaf in r.get("v_in", []):
            nodes = self.ing_nodes(leaf)
            key = (nodes, self.ing_label(leaf))
            ins[key] = ins.get(key, 0) + 1
        out = r.get("v_out")
        if not ins or out is None:
            if r.get("special") or not ins:
                # made by code from what lies in the grid (dyeing, cloning, repairing, a mod's upgrade)
                fallback = self.from_fields(r, rtype, quiet=True)
                if fallback is not None:
                    self.how[rtype] = "interface"
                    return fallback
                return self.miss(rtype, "made by code, the grid's content decides (%s)" % r.get("serializer", r.get("class", "?")), r["id"])
            return self.miss(rtype, "no result item", r["id"])
        rule = Rule(r["id"], rtype)
        rule.ins = [Group(nodes, n, label) for (nodes, label), n in ins.items()]
        node = bee_item(out["id"], out.get("c")) if out["id"].startswith("productivebees:") else out["id"]
        rule.outs = [Out(node, out.get("n", 1), 1.0)]
        return rule

    def from_fields(self, r, rtype, quiet=False):
        leaves = r.get("scan") or []
        rule = Rule(r["id"], rtype)
        seen = set()
        any_groups = collections.OrderedDict()
        # Immersive Engineering keeps a result as it was written (rawData, maybe a tag) and, once
        # asked, as the stack it settled on (cachedStack): the stack wins where it is there
        settled = {l["p"][:-len(".cachedStack")] for l in leaves if l["p"].endswith(".cachedStack")}
        where = set()
        for leaf in leaves:
            role = self.role(rtype, leaf)
            if role == "skip":
                continue
            if ".rawData" in leaf["p"]:
                if leaf["p"][:leaf["p"].index(".rawData")] in settled:
                    continue
            if role == "where":
                got = self.leaf_nodes(leaf)
                if got:
                    where |= got[0]
                continue
            got = self.leaf_nodes(leaf)
            if role is None or got is None:
                if not quiet:
                    self.unsure[rtype]["%s %s" % (leaf["k"], norm_path(leaf["p"]))] += 1
                continue
            nodes, n = got
            if role == "out?":
                if not quiet:
                    self.unsure[rtype]["stack %s (taken as a result)" % norm_path(leaf["p"])] += 1
                role = "out"
            if role == "any":
                any_groups.setdefault(norm_path(leaf["p"]), set()).update(nodes)
                continue
            if role == "out":
                of = leaf.get("of") or {}
                chance = of.get("chance", of.get("probability", 1.0))
                chance = chance if isinstance(chance, (int, float)) and 0 < chance <= 1 else 1.0
                if leaf["k"] in ("ing", "tag") and len(nodes) > 1:
                    nodes = frozenset([self.prefer(nodes, r["id"])])   # a tag as a result gives one of its items
                for node in nodes:
                    if (role, node) not in seen:
                        seen.add((role, node))
                        rule.outs.append(Out(node, n, chance))
            else:
                # the same thing held twice by a recipe (a field and a list that repeats it) counts once;
                # twice in the same list it is asked for twice
                root = norm_path(leaf["p"]).split(".")[0]
                if any(k[0] == role and k[1] == nodes and k[2] != root for k in seen):
                    continue
                seen.add((role, nodes, root))
                g = Group(nodes, n, self.ing_label(leaf) if leaf["k"] == "ing" else ("#" + leaf["id"] if leaf["k"] == "tag" else ""))
                (rule.tools if role == "tool" else rule.ins).append(g)
        for path, nodes in any_groups.items():
            rule.ins.append(Group(frozenset(nodes), 1, path))
        if where:
            rule.tools.append(Group(frozenset(where), 1, "in a biome of"))
        # what the fields do not show the vanilla interface may
        if not rule.outs and "v_out" in r:
            out = r["v_out"]
            rule.outs.append(Out(bee_item(out["id"], out.get("c")) if out["id"].startswith("productivebees:") else out["id"], out.get("n", 1), 1.0))
        if not rule.ins and not rule.tools and r.get("v_in"):
            for leaf in r["v_in"]:
                nodes = self.ing_nodes(leaf)
                rule.ins.append(Group(nodes, leaf.get("n", 1), self.ing_label(leaf)))
        if not rule.outs or not (rule.ins or rule.tools or r.get("_station") or rtype in NO_INPUT):
            if quiet:
                return None
            why = "no input found" if rule.outs else "no output found" if (rule.ins or rule.tools) else "nothing found in the recipe"
            return self.miss(rtype, why, r["id"])
        return rule

    def prefer(self, nodes, rid):
        """One item of a tag that a recipe gives: the recipe's own mod first, then minecraft, then by name."""
        ns = rid.split(":")[0]
        return min(nodes, key=lambda n: (0 if n.startswith(ns + ":") else 1 if n.startswith("minecraft:") else 2, n))

    # ---- a second look: does the recipe's JSON name anything the rule does not have? ----

    def check_json(self, r, rtype, rule):
        j = r.get("json")
        if not isinstance(j, dict):
            return
        if self.known is None:
            self.known = set(self.f.items) | set(self.f.fluids)
        have = set()
        for g in rule.ins + rule.tools:
            have.update(base_of(n) for n in g.nodes)
        for o in rule.outs:
            have.add(base_of(o.node))
        for s in strings(j):
            if s in self.known and s not in have and self.fluid_source.get(s, s) not in have:
                self.uncovered[rtype][s] += 1

    # ---- what was read and what was not ----

    def coverage(self):
        """Per type: recipes, read, how, and the notes that make it less than full."""
        rows = []
        for rtype, n in self.count.most_common():
            read = self.read[rtype]
            reasons = self.unread.get(rtype, {})
            left_out = sum(c for why, c in reasons.items() if why.startswith("left out"))
            failed = n - read - left_out
            unsure = sum(self.unsure.get(rtype, {}).values())
            if read == 0 and failed == 0:
                state = "left out"
            elif read == 0:
                state = "not read"
            elif failed or unsure:
                state = "partly"
            else:
                state = "read"
            rows.append({"type": rtype, "recipes": n, "read": read, "left_out": left_out, "failed": failed, "state": state,
                         "how": self.how.get(rtype, ""),
                         "reasons": dict(reasons), "examples": {why: self.example.get((rtype, why), "") for why in reasons},
                         "unsure": dict(self.unsure.get(rtype, {})),
                         "uncovered": dict(self.uncovered.get(rtype, {}))})
        return rows


def strings(j):
    if isinstance(j, str):
        yield j
    elif isinstance(j, dict):
        for k, v in j.items():
            if k in ("type", "group", "category", "id_suffix"):
                continue
            yield from strings(v)
    elif isinstance(j, list):
        for v in j:
            yield from strings(v)


def named_results(j):
    """The ids a recipe's JSON names as results, the way Core's MachineLocks reads a recipe file."""
    found = []

    def walk(el):
        if isinstance(el, str):
            found.append(el)
        elif isinstance(el, dict):
            for key in ("id", "item", "fluid", "chemical", "gas", "infuse_type", "pigment", "slurry"):
                if isinstance(el.get(key), str):
                    found.append(el[key])
            for v in el.values():
                if isinstance(v, (dict, list)):
                    walk(v)
        elif isinstance(el, list):
            for x in el:
                walk(x)

    if isinstance(j, dict):
        for k, v in j.items():
            if "result" in k.lower() or "output" in k.lower():
                walk(v)
    return [i for i in dict.fromkeys(found) if re.match(r"^[a-z0-9_.-]+:[a-z0-9_./-]+$", i)]


# Types read through the vanilla interface.
INTERFACE = {"minecraft:crafting", "minecraft:smelting", "minecraft:blasting", "minecraft:smoking",
             "minecraft:campfire_cooking", "minecraft:stonecutting"}


# ---- types that need their own reader ----

def _leaves(book, r, rtype, pattern, kinds=None):
    out = []
    for leaf in r.get("scan") or []:
        if re.fullmatch(pattern, norm_path(leaf["p"])) and (kinds is None or leaf["k"] in kinds):
            out.append(leaf)
    return out


def _group(book, leaf):
    nodes, n = book.leaf_nodes(leaf)
    return Group(nodes, n, book.ing_label(leaf) if leaf["k"] == "ing" else "")


def _out(book, leaf):
    nodes, n = book.leaf_nodes(leaf)
    of = leaf.get("of") or {}
    chance = of.get("chance", 1.0)
    return [Out(node, n, chance if isinstance(chance, (int, float)) and 0 < chance <= 1 else 1.0) for node in nodes]


def sequenced_assembly(book, r, rtype):
    """Create: the start item, what every step adds, the machines of the steps; the half made item is neither."""
    rule = Rule(r["id"], rtype)
    trans = {l["id"] for l in _leaves(book, r, rtype, r"transitionalItem\.item")}
    for leaf in _leaves(book, r, rtype, r"ingredient", ("ing",)):
        rule.ins.append(_group(book, leaf))
    seen = set()
    for leaf in _leaves(book, r, rtype, r"sequence\.wrapped\.params\.(ingredients|fluidIngredients)"):
        g = _group(book, leaf)
        if g.nodes & trans:
            continue
        rule.ins.append(g)
    for leaf in _leaves(book, r, rtype, r"resultPool\.item"):
        for o in _out(book, leaf):
            if o.node not in seen:
                seen.add(o.node)
                rule.outs.append(o)
    # the steps name their own types in the JSON
    j = r.get("json") or {}
    for step in j.get("sequence", []) if isinstance(j, dict) else []:
        t = step.get("type") if isinstance(step, dict) else None
        if isinstance(t, str):
            for g in stations.of(t if ":" in t else "minecraft:" + t, {"json": step}, book):
                if g not in rule.tools:
                    rule.tools.append(g)
    return rule if rule.ins and rule.outs else None


def bee(name):
    return BEE + re.sub(r"_bee$", "", name) if isinstance(name, str) and ":" in name else None


def advanced_beehive(book, r, rtype):
    """Productive Bees: a bee of a kind in a hive gives its combs."""
    j = r.get("json") or {}
    b = bee(j.get("ingredient"))
    rule = Rule(r["id"], rtype)
    for leaf in _leaves(book, r, rtype, r"itemOutput\.ingredient"):
        nodes, n = book.leaf_nodes(leaf)
        if nodes:
            rule.outs.append(Out(book.prefer(nodes, r["id"]), n, 1.0))
    if not b or not rule.outs:
        return None
    rule.tools.append(Group(frozenset([b]), 1, "bee"))
    return rule


def bee_centrifuge(book, r, rtype):
    rule = Rule(r["id"], rtype)
    for leaf in _leaves(book, r, rtype, r"ingredient", ("ing",)):
        rule.ins.append(_group(book, leaf))
    for leaf in _leaves(book, r, rtype, r"itemOutput\.ingredient|fluidOutput"):
        nodes, n = book.leaf_nodes(leaf)
        if nodes:
            rule.outs.append(Out(book.prefer(nodes, r["id"]), n, 1.0))
    return rule if rule.ins and rule.outs else None


def bee_breeding(book, r, rtype):
    j = r.get("json") or {}
    a, b = bee(j.get("parent1")), bee(j.get("parent2"))
    kids = j.get("offspring")
    kids = [kids] if isinstance(kids, str) else [k.get("offspring") if isinstance(k, dict) else k for k in kids or []]
    outs = [bee(k) for k in kids]
    if not a or not b or not all(outs) or not outs:
        return None
    rule = Rule(r["id"], rtype)
    rule.tools = [Group(frozenset([a]), 1, "parent"), Group(frozenset([b]), 1, "parent")]
    rule.outs = [Out(o, 1, 1.0) for o in outs]
    return rule


def bee_conversion(book, r, rtype):
    j = r.get("json") or {}
    a, b = bee(j.get("source")), bee(j.get("result"))
    if not a or not b:
        return None
    rule = Rule(r["id"], rtype)
    rule.tools = [Group(frozenset([a]), 1, "bee")]
    for leaf in _leaves(book, r, rtype, r"item", ("ing",)):
        rule.ins.append(_group(book, leaf))
    rule.outs = [Out(b, 1, 1.0)]
    return rule


def bee_spawning(book, r, rtype):
    """A nest block, set down and baited, draws wild bees."""
    j = r.get("json") or {}
    outs = [bee(b) for b in j.get("results", []) if isinstance(b, str)]
    outs += [bee(b.get("bee")) for b in j.get("results", []) if isinstance(b, dict)]
    outs = [o for o in outs if o]
    rule = Rule(r["id"], rtype)
    for leaf in _leaves(book, r, rtype, r"ingredient|spawnItem", ("ing",)):
        rule.ins.append(_group(book, leaf))
    rule.outs = [Out(o, 1, 1.0) for o in outs]
    return rule if rule.ins and rule.outs else None


def bee_fishing(book, r, rtype):
    j = r.get("json") or {}
    b = bee(j.get("bee"))
    if not b:
        return None
    rule = Rule(r["id"], rtype)
    rule.tools = [Group(frozenset(["minecraft:fishing_rod"]), 1, "")]
    rule.outs = [Out(b, 1, 1.0)]
    return rule


def occultism_ritual(book, r, rtype):
    """A ritual gives its result item, or summons a spirit or mob; a summoned spirit stands for its dummy item."""
    rule = book.from_fields(r, rtype, quiet=True)
    if rule is None:
        rule = Rule(r["id"], rtype)
        for leaf in _leaves(book, r, rtype, r"ritualRequirementSettings\.(ingredients|activationItem)", ("ing",)):
            rule.ins.append(_group(book, leaf))
    dummy = [l["id"] for l in _leaves(book, r, rtype, r"ritualDummy")]
    result = [l for l in _leaves(book, r, rtype, r"result")]
    # the dummy stands for "this ritual was done": spirit jobs and trades ask for it
    for d in dummy:
        if not any(o.node == d for o in rule.outs):
            rule.outs.append(Out(d, 1, 1.0))
    # a result that is only the icon of what the ritual does is no item a player gets
    if result and result[0]["id"] in ("occultism:jei_dummy/none", "occultism:mysterious_egg_icon"):
        rule.outs = [o for o in rule.outs if o.node != result[0]["id"]]
    return rule if rule.ins and rule.outs else None


def spawner_recipe(book, r, rtype):
    """Create Mechanical Spawner: a fluid in, a mob out."""
    rule = Rule(r["id"], rtype)
    for leaf in _leaves(book, r, rtype, r"fluidIngredient"):
        rule.ins.append(_group(book, leaf))
    for leaf in _leaves(book, r, rtype, r"mob\.mob", ("key",)):
        if leaf.get("reg") == "minecraft:entity_type":
            rule.outs.append(Out(MOB + leaf["id"], 1, 1.0))
    for leaf in _leaves(book, r, rtype, r"customLoot\.item"):
        rule.outs += _out(book, leaf)
    return rule if rule.ins and rule.outs else None


def botany_crop(book, r, rtype):
    """Botany Pots: a seed in a pot gives the crop's drops."""
    rule = Rule(r["id"], rtype)
    for leaf in _leaves(book, r, rtype, r"properties\.input", ("ing",)):
        rule.tools.append(_group(book, leaf))
    seen = set()
    for leaf in _leaves(book, r, rtype, r"properties\.drops\.drops\.drop"):
        for o in _out(book, leaf):
            if o.node not in seen:
                seen.add(o.node)
                rule.outs.append(o)
    # drops given as a block's own (sugar cane, cactus): what breaking that block gives
    for leaf in _leaves(book, r, rtype, r"properties\.drops\.block", ("block",)):
        table = book.f.blocks.get(leaf["id"], {}).get("loot")
        for item in sorted(book.loot.items(table)) if table else []:
            if item not in seen:
                seen.add(item)
                rule.outs.append(Out(item, 1, 1.0))
    # drops given as a loot table (the trees)
    drops = (r.get("json") or {}).get("drops")
    for d in drops if isinstance(drops, list) else [drops]:
        if isinstance(d, dict) and isinstance(d.get("table_id"), str):
            for item in sorted(book.loot.items(d["table_id"])):
                if item not in seen:
                    seen.add(item)
                    rule.outs.append(Out(item, 1, 1.0))
    return rule if rule.tools and rule.outs else None


def framing_saw(book, r, rtype):
    """FramedBlocks: the saw cuts any framed block into another; the framed cube is the measure, additives come on top."""
    rule = Rule(r["id"], rtype)
    amount = (r.get("own") or {}).get("materialAmount", 6144)
    rule.ins.append(Group(frozenset(["framedblocks:framed_cube"]), max(1, round(amount / 6144)), "any framed block of the same material"))
    for leaf in _leaves(book, r, rtype, r"additives\.ingredient", ("ing",)):
        rule.ins.append(_group(book, leaf))
    for leaf in _leaves(book, r, rtype, r"result"):
        rule.outs += _out(book, leaf)
    return rule if rule.outs and "framedblocks:framed_cube" in book.items else None


def market(book, r, rtype):
    """Farming for Blockheads: the market sells for emeralds (the price is the preset's; the dump does not hold the presets)."""
    rule = Rule(r["id"], rtype)
    rule.ins.append(Group(frozenset(["minecraft:emerald"]), 1, "payment"))
    for leaf in _leaves(book, r, rtype, r"resultItem"):
        rule.outs += _out(book, leaf)
    return rule if rule.outs else None


def chipped(book, r, rtype):
    """Chipped: a workbench turns any block of one of its tags into any other block of that tag."""
    rule = Rule(r["id"], rtype)
    for leaf in _leaves(book, r, rtype, r"ingredients", ("ing",)):
        nodes = book.ing_nodes(leaf)
        if len(nodes) < 2:
            continue
        rule.ins.append(Group(nodes, 1, book.ing_label(leaf)))
        rule.outs += [Out(n, 1, 1.0) for n in sorted(nodes)]
    if not rule.outs:
        return None
    # one tag is enough: the groups are alternatives, so they become one group
    rule.ins = [Group(frozenset().union(*[g.nodes for g in rule.ins]), 1, "a block of one of the bench's tags")]
    if r["id"] in book.items:
        rule.tools.append(Group(frozenset([r["id"]]), 1, ""))
    return rule


def mekanism_rotary(book, r, rtype):
    """The rotary condensentrator turns a chemical into its fluid and back: either one gives the other."""
    chems, fluids = set(), set()
    for leaf in r.get("scan") or []:
        got = book.leaf_nodes(leaf)
        if got is None or "chemicalHolders" in leaf["p"]:
            continue
        for n in got[0]:
            (chems if n.startswith(CHEM) else fluids if n.startswith(FLUID) else set()).add(n)
    if not chems or not fluids:
        return None
    rule = Rule(r["id"], rtype)
    rule.ins = [Group(frozenset(chems | fluids), 1, "either form")]
    rule.outs = [Out(n, 1, 1.0) for n in sorted(chems | fluids)]
    return rule


SPECIAL = {
    "create:sequenced_assembly": sequenced_assembly,
    "productivebees:advanced_beehive": advanced_beehive,
    "productivebees:centrifuge": bee_centrifuge,
    "productivebees:bee_breeding": bee_breeding,
    "productivebees:bee_conversion": bee_conversion,
    "productivebees:bee_spawning": bee_spawning,
    "productivebees:bee_fishing": bee_fishing,
    "occultism:ritual": occultism_ritual,
    "create_mechanical_spawner:spawner": spawner_recipe,
    "botanypots:crop": botany_crop,
    "mekanism:rotary": mekanism_rotary,
    "framedblocks:frame": framing_saw,
    "farmingforblockheads:market": market,
    "chipped:workbench": chipped,
}
