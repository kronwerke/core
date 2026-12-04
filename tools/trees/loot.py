"""What a loot table can give: every item it names, through the tables it draws on.

Conditions, functions and chances are not looked at: an entry that drops only with silk touch
or one time in a thousand counts like any other.
"""


import re


class LootTables:
    def __init__(self, facts):
        self.f = facts
        self._memo = {}
        self.added = {}          # loot table -> items a loot modifier adds to it
        self.added_tables = set()   # tables that only exist to be added by a modifier
        self.unbound = []        # (modifier file, items) of modifiers that name no table to add to
        self.modifiers()

    def modifiers(self):
        """NeoForge's loot modifiers, as far as their files say what they add and where.

        A modifier is code with a JSON file of settings. Read here: the tables it is bound to
        (conditions of the kind loot_table_id, a block_state_property condition that names the
        broken block, an entity_properties condition that names the type of the mob that dies) and the items its settings name, or the table it
        adds (neoforge:add_table and its like). What a modifier does beyond adding is not known.
        """
        known = self.f.items
        tables = self.f.loot_tables
        for d in self.f.data_files:
            if "loot_modifiers/" not in d["file"] or not isinstance(d.get("json"), dict):
                continue
            j = d["json"]
            targets, items = [], set()

            def walk(x, in_conditions):
                if isinstance(x, dict):
                    # a condition on the block that is broken binds the modifier to that block's table
                    if in_conditions and x.get("condition") == "minecraft:block_state_property" and isinstance(x.get("block"), str):
                        table = (self.f.blocks.get(x["block"]) or {}).get("loot")
                        if table:
                            targets.append(table)
                    # and one on the type of the mob that dies to that mob's table
                    if in_conditions and x.get("condition") == "minecraft:entity_properties" and x.get("entity") == "this":
                        kind = (x.get("predicate") or {}).get("type") if isinstance(x.get("predicate"), dict) else None
                        for kind in kind if isinstance(kind, list) else [kind]:
                            if not isinstance(kind, str):
                                continue
                            mobs = self.f.tag("minecraft:entity_type", kind[1:]) if kind.startswith("#") else [kind]
                            targets.extend(t for t in ((self.f.entities.get(m) or {}).get("loot") for m in mobs) if t)
                    for k, v in x.items():
                        if k == "loot_table_id" and isinstance(v, str):
                            targets.append(v)
                        elif isinstance(v, str):
                            if in_conditions:
                                continue
                            if v in tables and k in ("table", "loot_table", "lootTable", "injected_table"):
                                items.update(self.items(v))
                                self.added_tables.add(v)
                            elif v in known:
                                items.add(v)
                        else:
                            walk(v, in_conditions or k == "conditions")
                elif isinstance(x, list):
                    for v in x:
                        walk(v, in_conditions)

            walk(j, False)
            if not items:
                continue
            bound = set()
            for t in targets:
                if t in tables:
                    bound.add(t)
                else:
                    try:
                        rx = re.compile(t)
                        bound |= {name for name in tables if rx.fullmatch(name)}
                    except re.error:
                        pass
            if bound:
                for t in bound:
                    self.added.setdefault(t, set()).update(items)
            else:
                self.unbound.append((d["file"], items))
        self._memo.clear()

    def items(self, ref):
        if isinstance(ref, str):
            if ref in self._memo:
                return self._memo[ref]
            self._memo[ref] = set()        # a table that draws on itself
            j = self.f.loot_tables.get(ref)
            out = self.items(j) if isinstance(j, dict) else set()
            out = out | self.added.get(ref, set())
            self._memo[ref] = out
            return out
        out = set()
        if isinstance(ref, dict):
            kind = str(ref.get("type", "")).replace("minecraft:", "")
            name = ref.get("name")
            if kind == "item" and isinstance(name, str):
                out.add(name)
            elif kind == "tag" and isinstance(name, str):
                out |= set(self.f.tag("minecraft:item", name))
            elif kind == "loot_table" and "value" in ref:
                out |= self.items(ref["value"])
            for k, v in ref.items():
                if isinstance(v, (dict, list)) and k not in ("conditions", "functions", "value"):
                    out |= self.items(v)
        elif isinstance(ref, list):
            for x in ref:
                if isinstance(x, (dict, list)):
                    out |= self.items(x)
        return out
