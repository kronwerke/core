# Crafting trees

Answers, for every item of the pack, how it is had and from which stage on: every way to make
it down to what is found in the world, whether it can be had at a given stage and what stands
in the way, and a report on the whole pack. Everything comes from a dump that a running server
writes after KubeJS, Almost Unified and Core's stage locks have done their work, so the tool
sees the recipes as players get them, the held back ones included.

Python 3 (run with 3.13), nothing to install, no network. The first run on a dump takes under a minute
and leaves a cache next to the dump; later runs take a few seconds.

## Making a dump

On a server with a Core that has the dump (this branch, `lock/Facts.java`):

- in game or on the console: `/kw admin dumpfacts`. It writes to `kronwerke-dump/facts` in the
  server's folder, a slice every tick, and says when it is done (about two minutes with the
  whole pack; players can stay on).
- or start the server with `-Dkronwerke.dumpfacts=<folder>`: it writes as soon as it is up and
  then stops. `-Dkronwerke.dumpfacts.skip=trades,quests` leaves parts out, should one of them
  fail.

Then the structures (read from the mods' files, not from the running server, which has no
memory to spare for them):

    python3 tools/trees --dump <folder> structures <server folder>

On a test server with the whole pack, without touching its config: put the jar of this
branch into `mods` in place of Core's, start the server in its folder with
`JAVA_TOOL_OPTIONS="$JAVA_TOOL_OPTIONS -Dkronwerke.dumpfacts=<folder>" java @user_jvm_args.txt
@libraries/net/neoforged/neoforge/21.1.252/unix_args.txt nogui`, put the old jar back once it
has stopped by itself, then run the structures step. The server needs its 4.5 GB heap; the
dump keeps the peak below that by working in slices.

What the dump holds (one folder, JSON):

| file | what |
| --- | --- |
| `meta.json` | versions, mods, counts, seconds per part |
| `recipes.jsonl` | every recipe: id, type, serializer, class, `hold` (the stage Core holds it back until, 0 for none), its own codec's JSON (`json`), the vanilla view (`v_in`, `v_out`), what the recipe object holds field by field (`scan`, `own`), and for recipes without an item result the ids the file names as results (`lock_ids`) |
| `itemsets.json` | the item lists of ingredients, as the game resolves them (`scan` points into it) |
| `tags.json`, `ids.json` | every tag and every id of every registry |
| `things.json` | items (name, block, bucket fluid, spawn egg mob, remainder, `unified_to` for items Almost Unified replaces), blocks (item, loot table, fluid, `grows`: the configured features a sapling, fungus or mushroom grows into), fluids, entity types |
| `stages.json` | the stage of every listed item and fluid as Core's locks read them, the locked dimensions |
| `loot_tables.jsonl` | every loot table through its codec |
| `data_files.jsonl` | loot modifiers, data maps, Occultism's pentacles, Productive Bees' bee files, Forbidden Arcanus' forge rituals, Hostile Neural Networks' data models |
| `worldgen.json` | dimensions and their biomes, per biome the placed features and spawns with the biome modifiers applied, every placed and configured feature, noise settings, structures, template pools |
| `trades.json` | the villagers' and the wandering trader's offers, rolled out |
| `professions.json` | the job site blocks of every villager profession |
| `quests.json` | the quest book: tasks, rewards, dependencies |
| `structures.jsonl` | per structure file: blocks, chest loot tables, spawners, entities, items, jigsaw pools |

## Questions

Run from Core's folder as `python3 tools/trees --dump <folder> <command>`, or set `KW_FACTS` to
the folder and leave out `--dump`. Items are ids (`create:brass_ingot`); `minecraft:` may be left
out, and a name that fits only one item works too. Other things carry a prefix:
`fluid:`, `chem:` (Mekanism), `block:` (standing in the world), `mob:`, `bee:`, `dim:`.

| question | command |
| --- | --- |
| every way to make X, down to what is not made | `tree X` (`--stage N` follows only what is usable then, `--depth`, `--ways`, `--json`) |
| can X be had at stage N, and what stands in the way | `can X N` (`--json`) |
| what is needed for X at stage N, with amounts | `plan X N --count K` (`--json`) |
| the first stage at which X can be had | `first X Y Z` |
| what asks for X | `uses X` |
| everything wrong in the whole pack | `report --out report.md --lists lists/` |
| which recipe types were read, partly read, not read | `coverage` (`--full` for the reasons) |
| what if X were in another stage | any command with `--move X=3` (`--move X=1` unlocks it); `--stages <folder>` takes the `stageN.json` files of a working copy of the pack instead of the dump's, their items and their dimensions |

`can` answers with the first stage X can be had at, what it would be with the sources the tool
only assumes (see below) and with locked items carried into recipes, every way to it (usable
ones first) and, when it cannot be had, the blockers: X's own stage, a recipe held back, or for
each missing part the things that would do and why each cannot be had.

`plan` gives one way, made from what is found: the found things with amounts (fluids in mB),
the stations, the steps, and apart from them what only comes from loot, structures or trades.
It takes a short way, not the cheapest, and counts a chance by-product as a sure one.

From Python, for checking quests:

```python
import sys
sys.path.insert(0, "<core>/tools")
from trees import Pack

pack = Pack.load("/home/claude/kw/trees/dump2")
a = pack.needs("mekanism:elite_control_circuit", 4)   # possible, first_stage, ways, blockers
p = pack.plan("mekanism:elite_control_circuit", 4, count=8)   # raw, luck, stations, steps
pack.first_stage("minecraft:elytra")                  # None when it can never be had
pack.what_if(["minecraft:nether_star"], stage=3)      # what would newly be possible
```

A villager quest that asks for X at stage N is sound when `needs(X, N)["possible"]` is true;
`assumed_first_stage` and `carried_first_stage` tell whether it only works through a source
the tool cannot confirm or through locked items fed to machines.

## How the pack becomes one graph

Every way of having something is a rule: inputs (used up), tools (must be there: a machine,
a catalyst, a block in the world, a mob, a dimension) and outputs. A group in a rule is met by
any one of its members (a tag, the items an ingredient accepts).

- Recipes. Crafting, cooking, stonecutting and smithing are read through the vanilla view.
  Every other type through what the recipe object holds: an ingredient is always an input,
  stacks, fluids and registry entries go by the name of the field they sit in (`recipes.py`:
  `OUT_WORDS`, `IN_WORDS`, `TOOL_WORDS`, and `ROLES` where the names mislead). A few types have
  their own reader (`SPECIAL`): Create's sequenced assembly, Productive Bees, Occultism's
  rituals, Botany Pots, Mekanism's rotary condensentrator and others. The machine a type needs
  is in `stations.py`, written by hand.
- The world: blocks that world generation places per dimension (the features of every biome,
  with the biome modifiers applied, and the noise settings), what saplings and fungi grow into,
  blocks set down from items and broken again (by their loot tables), mobs that spawn in
  biomes and structures and what they drop, fluids in buckets, the blocks, chests and spawners
  of structure files, fishing, bartering, archaeology, villager trades (with the job site
  block of the profession), Forbidden Arcanus' forge rituals, Hostile Neural Networks' data
  models, the quest book (`sources.py`).
- Game rules no data names: in `mechanics.py`, each with a line on why (portals, lava and
  water, milking, blaze burners, Mystical Agriculture's crops, budding quartz and others).
- What a mod makes in code and its data does not say (a forge built on a smithing table, scrolls
  drawn in blood, a P2P tunnel attuned, a mob reaped with a scythe): read from the mods' jars and
  written down in `mechanics.py` with the class or file it comes from. Data that the dump leaves out
  but a jar has (Malum's reaping data, Productive Trees' mutations) is copied there as a table.
- What is not meant to be had is set aside in the report with its reason, not counted as a hole:
  formed multiblock blocks, icons, a machine's or dungeon's own blocks, items for mods or materials
  the pack does not have (`mechanics.NOT_MEANT`; Theurgy's sulfurs and Mystical Agriculture's crops
  by their recipes' conditions).

Stages work as Core does them: an item listed for a stage cannot be held before it, a recipe
is held back until the stage of its result (without an item result: the highest stage among
the ids its file names as results), a locked dimension cannot be entered. The tool works out
the hold of every recipe itself and compares it with what Core did on the server; the report
says if one differs.

## Assumptions

- Everything a recipe, loot table or structure can give counts, whatever its chance, the tool
  used or the conditions of a loot table.
- A machine, catalyst or station is needed once and not used up. A multiblock counts as its
  key blocks (`stations.py`).
- A recipe type that `stations.py` does not know needs no machine (listed in the coverage as
  "station not known"). A type whose id is an item's id needs that item.
- A locked item that falls out of something open (a drop, a chest, a by-product) is there but
  not usable: it is listed as a leak. A second pass lets locked items be inputs of recipes
  (machines take what is put in by pipes), never tools; the report lists what becomes possible
  only that way. Forge rituals and hand rules do not take locked items.
- Sources the dump only says exist, not where, are "assumed" (soft) and kept out of the
  confirmed answer: a loot table nothing uses that the tool can see, a mob no biome or
  structure spawns (bosses, summoned mobs), a structure file whose place is not known, a
  dimension whose way in is not written down, a block whose loot table is missing (its drops
  are code; it is taken to drop its own item), Productive Bees' incubator. `can` and the
  report say what holds only with them.
- A quest's rewards come once: they are shown as ways and never counted.
- Fluids and chemicals are not locked except where Core locks them (a fluid whose bucket is
  locked, `locks.fluids`). Blocks in the world, mobs and bees are never locked themselves.
- Amounts are not followed in the reachability: one of a thing is as good as a thousand.
  `plan` counts amounts along its one way.
- A dimension is entered with what `mechanics.py` writes down for it (a portal frame and
  what lights it); the end needs the eyes and a stronghold of the overworld.

## What cannot be known from the dump

- Anything a mod does in code instead of data: drops added in code (a boss's special loot),
  blocks changed by right-clicking with an item, mobs spawned by structures in code,
  conversions in the world (dropping things into fluids, lightning, explosions) unless a recipe
  type or `mechanics.py` names them. The report's "no way at any stage" lists are partly made
  of these; each entry says what is missing, and the ones checked by hand are in the report.
- Which items the recipe viewers hide: that is decided on the client.
- Whether a recipe that is read is complete where its type keeps parts in code (an output
  given only as an amount, as Immersive Engineering's coke oven does with creosote, is filled
  in through `IMPLIED` in `recipes.py`; others may exist). `coverage --full` lists, per type,
  ids that a recipe's JSON names and its rule does not have.
- Recipe types that could not be read are listed with their counts in the coverage, not
  guessed. The same goes for recipes made by code from what lies in the grid (dyeing,
  repairing, copying).
- Where a structure stands is known for jigsaw structures (through their pools) and for code
  structures whose files share their name; other structure files are placed by a word in
  their name or are "assumed".
- Cost and time: the tool says whether something can be had, not how hard it is. "Easier than
  its stage" means every input of one of its recipes is open earlier, not that it is cheap.
