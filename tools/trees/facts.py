"""Reads a facts dump written by Core (/kw admin dumpfacts or -Dkronwerke.dumpfacts=<folder>).

Nothing here interprets anything: the files are loaded as they are, each only when it is
first asked for.
"""
import json
import os


class Facts:
    def __init__(self, folder):
        self.folder = folder
        if not os.path.isfile(os.path.join(folder, "meta.json")):
            raise SystemExit("%s holds no facts dump (meta.json is missing); see tools/trees/README.md" % folder)
        self._cache = {}

    def _json(self, name, default=None):
        if name not in self._cache:
            path = os.path.join(self.folder, name)
            if not os.path.isfile(path):
                self._cache[name] = default
            else:
                with open(path, encoding="utf-8") as f:
                    self._cache[name] = json.load(f)
        return self._cache[name]

    def _lines(self, name):
        if name not in self._cache:
            path = os.path.join(self.folder, name)
            out = []
            if os.path.isfile(path):
                with open(path, encoding="utf-8") as f:
                    for line in f:
                        if line.strip():
                            out.append(json.loads(line))
            self._cache[name] = out
        return self._cache[name]

    def stamp(self):
        """Changes when the dump does: the time and size of every file in it."""
        out = []
        for name in sorted(os.listdir(self.folder)):
            if name.startswith("."):
                continue
            st = os.stat(os.path.join(self.folder, name))
            out.append((name, st.st_size, int(st.st_mtime)))
        return out

    @property
    def meta(self):
        return self._json("meta.json")

    @property
    def things(self):
        return self._json("things.json")

    @property
    def items(self):
        return self.things["items"]

    @property
    def blocks(self):
        return self.things["blocks"]

    @property
    def fluids(self):
        return self.things["fluids"]

    @property
    def entities(self):
        return self.things["entities"]

    @property
    def tags(self):
        return self._json("tags.json")

    def tag(self, registry, name):
        return self.tags.get(registry, {}).get(name, [])

    @property
    def ids(self):
        return self._json("ids.json")

    @property
    def stages(self):
        return self._json("stages.json")

    @property
    def itemsets(self):
        return self._json("itemsets.json")

    @property
    def recipes(self):
        return self._lines("recipes.jsonl")

    @property
    def loot_tables(self):
        if "loot" not in self._cache:
            self._cache["loot"] = {r["id"]: r["json"] for r in self._lines("loot_tables.jsonl")}
        return self._cache["loot"]

    @property
    def data_files(self):
        return self._lines("data_files.jsonl")

    @property
    def worldgen(self):
        return self._json("worldgen.json")

    @property
    def structures(self):
        return self._lines("structures.jsonl")

    @property
    def trades(self):
        return self._json("trades.json", {})

    @property
    def professions(self):
        return self._json("professions.json", {})

    @property
    def quests(self):
        return self._json("quests.json", {"quests": [], "tables": {}})
