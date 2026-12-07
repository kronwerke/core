# The village: conversations, quests and unlocks

Core is the machine. What a villager says, which quests it has, what unlocks what and every
text are files on the server. They can change while people play; no game is updated for it.
Progress and every unlock belong to one player, never to a team.

This document says where the data lies, what it looks like, what the server keeps for a
player, what travels between the servers and what a game is told.

## Where the data lies

Everything is in `kronwerke/npc/` in a server's folder, the folder `/kwnpc pull <set>` puts in
place from a zip and `/kwnpc reload` reads again. Its source is `npc/` in this repository.

```
kronwerke/npc/
  <kind>/model.json, texture.png, anim/*.json, lines.json, voice/*.ogg    the figure (tools/npc/export.py)
  <kind>/acts.json        what the figure does by itself and how long things take (export.py)
  <kind>/talk.json        the villager's conversation                       written by hand
  <kind>/quests.json      the villager's quests                             written by hand
  <kind>/research.json    a research tree (the scientist's), a design       written by hand
  village/locks.json      what is locked and which unlock lifts it          written by hand
  village/village.json    settings                                          written by hand
```

`village` is a folder name no figure can have.

A game is sent the figure's files only (model, texture, movements, lines, voices), as before.
`talk.json`, `quests.json`, `acts.json`, `research.json` and everything in `village/` stay on the server: the
server reads them and tells each game what it has to show. So a quest nobody has reached yet
is in nobody's game.

Each of the network's servers has its own `kronwerke/npc/`. `/kwnpc pull` and `/kwnpc reload`
on one server are passed on over the launcher's bus, so one command changes all of them.
Files put in place by hand have to be put on every server.

`tools/npc/check.py` reads `npc/` the way the server does and names what does not fit (a
choice that leads nowhere, a quest that is required but does not exist, a line without a
recording). The workflow `npc.yml` runs it before it makes the zip.

## Texts

A text is either a string or an object with one string per language:

```json
{"de": "Bring mir acht Glowstonestaub.", "en": "Bring me eight glowstone dust."}
```

The server picks by the language of the player's game: `de` for every German locale, `en`
for everything else, and the other one if the wanted one is missing.

## Items

One form everywhere an item is named: in a task (`give`, `have`, `craft`), in the condition
`has`, in a reward and in the effect `give`. It is an id, a `#tag`, or an id with components,
written as the game's commands write them:

```json
{"type": "give", "item": "productivebees:configurable_honeycomb[productivebees:bee_type=\"productivebees:frosty\"]", "count": 16}
```

Several components are parted by commas; a value is JSON, a bare word is a string. This is
for mods that make many kinds out of one item (the honeycombs and spawn eggs of Productive
Bees), and for anything else a stack carries.

- Asked for (a task, `has`): a stack matches when every named component, written by its
  codec, is that value; components that are not named are not looked at. A `#tag` carries no
  components.
- Given (a reward, the effect `give`): the stack is made with the named components. A `#tag`
  cannot be given.
- Shown: the journal names such an item as the stack with those components ("Frosty
  Honeycomb") and draws that stack, in a task and in a reward.

`logic/ItemSpec` reads the form, `village/ItemSpecs` holds it against the game's items; the
locks by component (below) compare a component's value through the same code.

## Conditions

One form everywhere (which conversation node opens, whether a choice shows, what a quest
needs before it can be taken). An object; every key in it must hold.

| Key | Holds when |
| --- | --- |
| `"done": "sorceress/first_light"` | the quest was finished at least once (a list: all of them); one that repeats stays done while it runs again |
| `"active": "..."` | the quest runs |
| `"ready": "..."` | the quest runs and every task is done |
| `"available": "..."` | the quest can be taken: not taken yet, or one that repeats whose time has come again; and its `requires` holds |
| `"unlock": "starlight"` | the player has the unlock (a list: all of them) |
| `"stage": 3` | the season's stage is at least 3 |
| `"has": {"item": "minecraft:diamond", "count": 2}` | the player carries the items (an item as under "Items": an id, a `#tag`, an id with components) |
| `"flag": "met_sorceress"` | the flag is set (a list: all of them) |
| `"counter": {"name": "captured", "min": 5}` | the named counter is at least that |
| `"points": {"name": "research", "min": 10}` | the named points are at least that |
| `"knows": "smith"` | the player has talked to that villager |
| `"weekday": ["sat", "sun"]` | today is one of these days (`mon` to `sun`, or the whole English name) |
| `"date": {"from": "2027-02-08", "to": "2027-02-09"}` | today is one of these days, both included; a side left out is open; `"2027-02-14"` is that one day |
| `"exists": "kronwerke:specimen_jar"` | the game has an item of that id (a list: all of them): data can wait for content a later Core brings |
| `"not": { ... }` | the condition inside does not hold |
| `"any": [ { ... }, { ... } ]` | one of them holds |
| `"all": [ { ... }, { ... } ]` | all of them hold |

## Effects

A list of objects, run in order. Used by conversation nodes and choices (`"do"`).

| Effect | Does |
| --- | --- |
| `{"start": "sorceress/first_light"}` | starts the quest if it can be taken |
| `{"hand_in": "sorceress/first_light"}` | takes the items of the quest's `give` tasks out of the inventory, as many as are there and still needed |
| `{"finish": "sorceress/first_light"}` | finishes the quest if every task is done: rewards are given |
| `{"give": {"item": "minecraft:cookie", "count": 2}}` | gives items (an id, or an id with components) |
| `{"unlock": "starlight"}` | grants an unlock |
| `{"anim": "donut"}` | the figure plays a movement |
| `{"flag": "met_sorceress"}`, `{"unflag": "..."}` | sets or clears a flag |
| `{"counter": {"name": "captured", "add": 1}}` | raises a named counter |
| `{"points": {"name": "research", "add": 5}}` | gives named points |
| `{"command": "say %player% was here"}` | a console command; `%player%` is the player's name |

## A conversation: `<kind>/talk.json`

```json
{
  "start": [
    {"if": {"ready": "sorceress/first_light"}, "go": "first_done"},
    {"if": {"active": "sorceress/first_light"}, "go": "first_wait"},
    {"go": "hello"}
  ],
  "nodes": {
    "hello": {
      "line": "greeting",
      "text": {"en": "Ah, there you are. Welcome to Kronwerke, traveller."},
      "choices": [
        {"text": {"de": "Was liegt hinter dem Portal?", "en": "What lies behind the portal?"}, "go": "about"},
        {"text": {"de": "Ich helfe dir.", "en": "I will help you."}, "if": {"available": "sorceress/first_light"},
         "do": [{"start": "sorceress/first_light"}], "go": "first_task"},
        {"text": {"de": "Bis bald.", "en": "See you."}}
      ]
    },
    "about": {
      "text": {"de": "Ein Himmel ohne Sonne.", "en": "A sky without a sun."},
      "anim": "look_around",
      "next": "hello"
    }
  }
}
```

- `start`: the first entry whose `if` holds (or that has none) says where a conversation
  begins.
- A node shows one line.
  - `line` names a recorded line of `lines.json`: its voice, the time of every word and the
    movement that goes with it. The German text is the recorded one; `text` adds the other
    language (and may replace the German one).
  - Without `line` the node needs `text`; `anim` names a movement to play with it.
  - `do`: effects, run when the node is shown.
  - `choices`: what the player can answer. Each has a `text`, optionally `if`, `do`, and `go`
    (the next node). A choice without `go` ends the conversation. `"journal": true` opens the
    journal at this villager instead.
  - `next`: without choices, where a click leads. Without `next` the conversation ends.

How it runs: a right click on the villager opens the conversation. The server holds it; the
game shows the line in the speech box, word by word with the voice, or letter by letter
where there is none or it has not arrived yet. A click shows the whole line, the next click
goes on. Choices are picked with the mouse or the number keys. Escape leaves, and so does
walking more than eight blocks away (the movement keys work while the box is open). Everybody
near sees the movement and hears a recorded line, as before; the box with the choices is the
talking player's own.

A villager without `talk.json` plays its `greeting` line on a click, as before.

The first words at a first meeting can stand in two places: in the node of `talk.json` that
`start` leads to for somebody the villager has not met, and as a recording, the phrase of the
moment `first` in the figure's `lines.json` (its id is `greeting`; the sorceress's `greeting` is
a line with a movement of its own). The recording wins: when a player who has never talked to
the villager opens a conversation and the figure has such a recording, the first node is shown
with the recording's text (its English text from `lines.json` for an English game) and its voice,
and keeps its own choices and effects. Without a recording the node's `text` is shown as
written. All nine villagers have a recorded greeting.

The moments of a conversation are played by the figure where it has something for them:
a gesture (acts.json, `gestures`; so far the mechanic's) and a recorded phrase of that moment
(`lines.json`, a line with `moment`), said over the gesture on a channel of its own, with the
mouth of the recording. The talking player's box keeps the node's text and shows the phrase in
a line above it; everybody near hears it.

| Moment | When |
| --- | --- |
| `approach` | a player comes within six blocks after nobody was that close for half a minute (at most once a minute) |
| `greet` | a player the villager knows opens a conversation |
| `give` | a choice or node takes a quest (`start`) |
| `done` | a quest is finished (`finish`) |
| `refuse` | a quest cannot be taken or finished, or a `hand_in` found nothing to take |
| `farewell` | the conversation ends: a choice without `go`, the last node clicked on, Escape, or walking away |

A node with a `line` of its own says that instead of the moment's phrase and gesture. A node's
`anim` gives way to the moment's gesture where the figure has one for that moment; the phrase
is said over either. A villager's name has one source: `names` in its `lines.json` (per language of the
game, written by `tools/npc/export.py` from `NAMES`); `talk.json` names no villager.

## Quests: `<kind>/quests.json`

A quest's id is `<kind>/<name>`. The quest book (FTB Quests) has no part in this.

```json
{
  "quests": {
    "first_light": {
      "title": {"de": "Ein erstes Licht", "en": "A first light"},
      "text": {"de": "Die Magierin braucht Glowstonestaub.", "en": "The sorceress needs glowstone dust."},
      "requires": {"stage": 1},
      "tasks": [
        {"id": "dust", "type": "give", "item": "minecraft:glowstone_dust", "count": 8},
        {"id": "undead", "type": "kill", "entity": "#minecraft:undead", "count": 3}
      ],
      "rewards": [
        {"item": "minecraft:experience_bottle", "count": 4},
        {"points": "research", "count": 5}
      ]
    }
  }
}
```

- `requires`: a condition. Until it holds the quest cannot be taken.
- `finish`: `"talk"` (the default: a conversation's `finish` effect ends the quest, at the
  villager) or `"auto"` (it ends the moment the last task is done).
- `order`: a number; the journal lists a villager's quests by it (default: the order in the file).
- `repeat`: `"daily"`, `"weekly"` or a number of seconds. A finished quest that repeats can be
  taken again: `daily` from the next day on, `weekly` from the next Monday on, a number that
  many seconds after it was finished. Days and weeks are the village's calendar (village.json),
  so a daily task done at one at night comes back at four that morning, not a day later. Taken
  again, its tasks count from nothing; how often it was done is kept (`runs`). A running one
  does not run out: it can be finished the next day as well. What it `requires` is asked anew
  each time, so a quest for Mondays has `"requires": {"weekday": "mon"}` and repeats `daily`.

Tasks. Every task may carry `id` (a name that stays when the list changes; without it the
place in the list is the name), `text` (its line in the journal, instead of the one Core
writes) and `count` (default 1).

| `type` | Fields | Done when |
| --- | --- | --- |
| `give` | `item` (see "Items"), `count` | that many were handed over in a conversation (`hand_in`); they are taken |
| `have` | `item`, `count` | the player carries that many (looked at when asked; nothing is taken) |
| `kill` | `entity` (id or `#tag`), `count` | the player has killed that many since the quest began; a boss counts for everybody who fought it (below) |
| `catch` | `entity` (id or `#tag`), `count` | the player has caught that many with the item that catches since the quest began (see "Catching animals") |
| `visit` | any of `dimension`, `pos` ([x, z] or [x, y, z]) with `radius`, `biome` (id or `#tag`), `structure` (id or `#tag`) | the player was once at a place where all that is given holds |
| `explore` | `dimension`, `count` (chunks) | the player has seen that many chunks of the dimension, ever |
| `craft` | `item`, `count` | the player has crafted or smelted that many since the quest began |
| `talk` | `npc` (a kind) | the player has talked to that villager since the quest began |
| `counter` | `name`, `count`, optionally `"fresh": true` | the named counter is at least that (`fresh`: counted from the quest's start) |

A boss falls to a group, so a kill of a boss counts for every player who hurt it in the last
minute before it died (on the server it died on), not only for whoever struck the last blow,
and also when it died of something else (a fall, a pet). A boss is an entity of the tag
`#c:bosses` (the mods put their bosses there) or of Core's list of bosses that grow with the
group (`bosses.scaling` in `kronwerke-common.toml`). Any other kill counts for the killer only.

Rewards.

| Reward | Gives |
| --- | --- |
| `{"item": "minecraft:diamond", "count": 2}` | items (what does not fit is dropped at the player's feet); an id or an id with components |
| `{"item": "cataclysm:lacrima[minecraft:enchantment_glint_override=true]", "name": {...}, "lore": [{...}]}` | an item as a keepsake: its own name and lines under it, in the player's language, `%player%` and `%date%` filled in |
| `{"unlock": "starlight"}` | an unlock |
| `{"points": "research", "count": 10}` | named points |
| `{"effect": "minecraft:haste", "level": 1}` | an effect that stays: it is put back after death, milk and on every server |
| `{"attribute": "minecraft:generic.max_health", "amount": 2}` | a lasting change of an attribute; several add up |
| `{"command": "say %player% ..."}` | a console command |
| `{"counter": "clockmaker_days", "count": 1}` | raises a named counter (the journal shows it only with a `text`) |

A reward may carry `text`, its line in the journal.

A keepsake's `name` and `lore` are texts for one player in that player's language, which a
component in the data cannot be; that is why they are fields of the reward. Everything else
about the stack is a component of its `item`: the glint of an enchanted thing is
`minecraft:enchantment_glint_override=true`. The journal lists a keepsake by its `name` and
draws the item with its components.

A counter as a reward makes a line out of quests that repeat: the daily quests raise a counter,
and a later quest wants it at 10 with a `counter` task, which the journal shows as progress.

Explored chunks: a chunk counts as seen once the player was within `explore.radius` chunks
of it (village.json, default 3). Chunks past the world's edge do not count. The Nether and
the End are counted on their own servers under their dimension's id; a side world that is
no dimension server (the mining world) counts under `<role>/<dimension>`, so its ground,
which is reset, is not taken for the main world's.

## Catching animals

The `catch` task is counted when an item that catches calls `Quests.caught(player, animal)`,
once, when the animal goes in. No such item is in Core yet; the scientist's quests that want a
catch wait for it with `"exists": "kronwerke:specimen_jar"` in their `requires`, so nobody is
offered a task that cannot be done. What the item has to do for the machine:

- Call `Quests.caught` on the server with the player and the animal, before the animal is
  taken out of the world. It returns whether the catch counted.
- Keep the animal's whole saved data (`Entity.save`) and put it back on release. A catch counts
  once per animal and player: the animal carries the players who caught it in its own data
  (`kronwerke:caught_by` in NeoForge's persistent data), so letting it go and catching it again
  counts nothing, while another player may catch the same animal for their own quest.
- Machines and fake players never count.

`/kwnpc caught <player> <animal>` counts a catch the same way, for support and to try a quest's
catch tasks before the item exists.

What it catches (animals, not monsters, bosses or other players' pets), what it looks like and
how it is made is the item's own design (the scientist's questline in `npc/scientist` and its
overview).

## A research tree: `<kind>/research.json`

The scientist pays in research points, and they are meant to be spent on a research tree. No
Core reads the tree yet; `research.json` is its design as data, in the form the machine is to
read, and `check.py` checks it (nodes that hang together, what they give, the sum of the costs).

```json
{
  "points": "research",
  "branches": {"body": {"name": {"de": "Körper", "en": "Body"}, "text": {...}, "column": 0}},
  "nodes": {
    "body_heart_1": {"branch": "body", "row": 0, "name": {...}, "text": {...}, "cost": 10, "stage": 1,
                     "gives": [{"attribute": "minecraft:generic.max_health", "amount": 2}]},
    "body_heart_2": {"branch": "body", "row": 1, "name": {...}, "text": {...}, "cost": 20, "stage": 2,
                     "needs": ["body_heart_1"], "gives": [{"attribute": "minecraft:generic.max_health", "amount": 2}]}
  },
  "locks": [ ...what the tree would lock and the cosmetics it names, in the form of village/locks.json... ]
}
```

- `points`: the kind of points it is bought with (village.json names them).
- A node can be bought when the season's stage is at least its `stage`, every node in `needs`
  is bought, its `if` (a condition, optional) holds and the player has `cost` points. Buying
  spends the points and gives `gives`: rewards as a quest has them (attribute, effect,
  unlock, item, points, counter, command). Nodes are not sold back.
- `branch`, `row` and the branch's `column` place a node in the screen that will show the tree.
- `locks` are what the tree's unlocks would close, and the features that name the cosmetics it
  gives. They are moved into `village/locks.json` when the tree is built and not before: a lock
  that nothing can lift would close its items for everybody.

## Locks and unlocks: `village/locks.json`

An unlock is a name a player has or has not. A lock names what it closes and the unlock
that lifts it.

```json
{
  "locks": [
    {
      "id": "starlight",
      "unlock": "starlight",
      "from": "sorceress",
      "name": {"de": "Eternal Starlight", "en": "Eternal Starlight"},
      "text": {"de": "Hilf ihr, dann öffnet sie dir den Weg.", "en": "Help her and she opens the way."},
      "items": ["@eternal_starlight"],
      "except": ["eternal_starlight:book"],
      "dimensions": ["eternal_starlight:starlight"],
      "show": "mark"
    },
    {
      "id": "enchant_2",
      "unlock": "enchant_2",
      "from": "sorceress",
      "name": {"de": "Verzauberungen der Stufe II", "en": "Enchantments of level II"},
      "text": {"de": "...", "en": "..."},
      "enchant": {"above": 1}
    }
  ]
}
```

- `items`: an id, `@mod` (every item of that mod), or `#tag`. `except`: the same, for what the lock leaves open
  after all (the guide book of a mod that is locked as a whole).
- `dimensions`: ids of dimensions.
- `enchant`: `{"above": 1}` locks every item that carries an enchantment of a level above 1.
  `"of": ["minecraft:mending", "#c:..."]` narrows it to those enchantments. Only the
  enchantments that work on the item count, not the ones stored in a book.
- `component`: locks items by what a data component of theirs holds, for things one item id
  covers in many grades (Apotheosis' rarities on every affix item, the purity of its gems):

  ```json
  "component": {"id": "apotheosis:purity", "values": ["flawless", "perfect"], "inside": ["apotheosis:socketed_gems"]}
  ```

  `id` is the component, `values` what it may not hold, written as the component's codec
  writes it (a rarity is `"apotheosis:epic"`, a purity `"perfect"`; `/data get entity @s
  SelectedItem` shows it). `inside` names components that carry other items (a container,
  the gems in an item's sockets): an item is caught as well when one of the items it carries
  has the component with one of the values, so a gem that cannot be used cannot be used set
  into a sword either. Like enchantments, grades are several locks, each naming its grade and
  the ones above it.
- `unlock`: the name that lifts the lock. `from`: the villager the player learns it from.
- `name`: what is locked, in a few words (the journal shows it as a reward, where about 26
  letters fit behind "Unlock:"). `text`: the
  short sentence for the player. It follows "Learn this from: Sorceress." in the action bar,
  which is one line: forty letters is a good length.
- `show`: `"mark"` (default: the item keeps its name and picture and wears a small lock) or
  `"hide"` (EMI leaves it out of its list until it is unlocked).

Several locks can catch one thing; the player needs all their unlocks, and is told about
the first one that is missing. Levels of enchantments are simply several locks (above 1,
above 2, ...).

A feature is an entry with `"feature": true` that catches nothing: its unlock is read by name
somewhere else (a cosmetic at the mirror, an ability such as travelling by the map). The entry
gives that unlock its name for the journal and the chat, and its sentence; for a cosmetic the
sentence says what it looks like. A feature names no items, dimensions, enchantments or
components, and it is not sent to the games. Cosmetics are unlocks named `cosmetic.<name>`.

```json
{
  "id": "innkeeper_kitchen_spirits",
  "unlock": "cosmetic.kitchen_spirits",
  "from": "innkeeper",
  "name": {"de": "Küchengeister", "en": "Kitchen spirits"},
  "text": {"de": "Topf, Pfanne und Kelle schweben um dich herum ...", "en": "A pot, a pan and a ladle float round you ..."},
  "feature": true
}
```

Titles are features as well, unlocks named `title.<name>`: the `name` is the title a player may
wear beside their own, the sentence says how it was earned. Nothing shows a title in the game
yet; it is kept and named.

Which of the server's items and data components a lock names, and how many items it catches,
is written to the log for every lock when the data is read; a name nothing answers to is a
warning there.

What a lock does is what a stage lock does, through the same code (`lock/LockedItems`,
`LockedAccessories`, `LockedDimensions`): the item can be picked up and carried but not
held, worn, used or placed; the way into the dimension is refused at the change of dimension
(and at a move to another server that names a place there), whatever the way is. The lock is
on using: nothing stops a machine or another player from making the thing. Players in
creative mode walk into locked dimensions, as with stages.

Where a stage says "opens in stage 3", an unlock says who to learn it from and the lock's
sentence: in the tooltip, in the action bar on a try, and so in EMI, which shows the same
tooltip.

No file, or a file without locks: nothing is locked and nothing is checked.

## Features that wait for their code

The questlines already grant these unlocks; what they do is to be built.

- `cosmetic.<name>`: a cosmetic, chosen at the mirror. The feature's `name` and `text` (what
  it looks like) are in `village/locks.json`: `cosmetic.pocket_portal` and
  `cosmetic.star_cloak` (sorceress), `cosmetic.emberling` (smith), `cosmetic.ghost_pup`
  (huntress), `cosmetic.clockwork_wings` (mechanic), `cosmetic.rift` (scientist),
  `cosmetic.time_wreath` and `cosmetic.hourglass` (clockmaker), `cosmetic.kitchen_spirits`
  (innkeeper), `cosmetic.blossom_trail` (gardener), `cosmetic.map_cloak` (cartographer). Four
  more are named in the scientist's research tree and come with it.
- `title.<name>`: the clockmaker's ten titles. Nothing shows a title yet.
- `cartographer_map_travel`: travel by the map, the end of the cartographer's line. It is
  meant to be hard to earn (stage 4, the whole world explored) and must behave exactly so:
  - Asked for in JourneyMap's full-screen map: the teleport entry of a right click on a place
    or on a waypoint. JourneyMap's server config allows teleporting for everybody in the
    overworld and for nobody in any other dimension (`teleport` and `teleportEnabled` per
    dimension), so the entry shows; the server decides. For a player who is not an operator,
    JourneyMap's own teleport never runs (JourneyMap 6.0.9: `JourneyMapTeleport.attemptTeleport`);
    Core's travel does. Operators keep JourneyMap's own.
  - Without the unlock it is refused with the feature's line, as a lock says it ("Learn this
    from: Cartographer." and the sentence).
  - From and to the overworld of main only: not from or into the Nether, the End, the mining
    world or a dimension on main (Aether, Undergarden, Otherside, Starlight). Not while riding,
    sleeping or dead, not within 10 seconds of dealing or taking damage, and only standing on
    the ground or swimming. Survival and adventure players only; creative players fly.
  - Any x and z inside the world's edge (`WorldEdge`, `world.edge`) and at least 2 chunks
    (32 blocks) away from it; without an edge, inside the vanilla world border by as much.
    Chunks that were never generated are refused, never generated for this. The y that
    JourneyMap sends is ignored.
  - The surface only: the feet one block above the top of the `MOTION_BLOCKING_NO_LEAVES`
    heightmap (the ground under tree crowns, never a cave). Water there: the surface of the
    water, swimming. The landing needs two blocks of room without collision and nothing that
    hurts (lava, fire, magma, powder snow, cactus, berry bushes, wither roses, campfires);
    otherwise the nearest column within 8 blocks that has both, else it is refused.
  - A warm-up of 3 seconds standing still, with a sound and particles; moving more than half a
    block or taking damage cancels it. The target chunk is loaded with a ticket meanwhile;
    not loaded after 5 seconds, it is refused.
  - Only the player goes: no mount, no passenger, no leashed animal, no pet.
  - A cooldown of 20 minutes of real time (a setting, default 1200 seconds), counted from a
    travel that happened; a refused or cancelled try costs nothing. It is kept in the player's
    state file, so it holds across log-outs and servers. A try during the cooldown says how
    many minutes are left; the journal shows when the map is ready again.
  - Every travel is written to the log (player, from, to). `/kwnpc` gets a command that clears
    a player's cooldown.

## Settings: `village/village.json`

```json
{
  "explore": {"radius": 3},
  "reach": 8,
  "points": {"research": {"de": "Forschungspunkte", "en": "Research points"}},
  "calendar": {"zone": "Europe/Berlin", "day_starts": 4}
}
```

`reach`: how many blocks from the villager a conversation holds. `points`: what each kind of
points is called. `calendar`: the time zone the village's days are counted in and the hour a
day begins (default Europe/Berlin and 4): it decides `weekday`, `date` and when a quest that
repeats comes back.

## What the server keeps for a player

One file per player: `<world>/kronwerke/village/<uuid>.json`.

```json
{
  "season": 2,
  "known": ["sorceress"],
  "quests": {"sorceress/first_light": {"state": "active", "tasks": {"dust": 5, "undead": 3}, "started": 1796400000},
             "clockmaker/monday": {"state": "done", "tasks": {"coal": 32}, "started": 1796400000, "finished": 1796403600, "runs": 3}},
  "unlocks": ["starlight"],
  "flags": ["met_sorceress"],
  "counters": {"captured": 4},
  "points": {"research": 15},
  "effects": {"minecraft:haste": 1},
  "attributes": {"minecraft:generic.max_health": 2.0},
  "seen": {"minecraft:overworld": {"0,0": "<1024 bits, base64>"}},
  "followed": "sorceress/first_light"
}
```

Why a file of its own in the world's folder, and not the player's own data:

- It is the world's state. A world's backup holds it, a new world starts empty.
- It can be read, copied, changed and deleted with any editor while the player is off.
- The player's own data is partly lost at death and is merged in parts when a player comes
  home from a side world; this file is taken whole.
- It is written with the player's file (the game's save event), so the inventory and the
  record of what was handed over are from the same moment.

A new season: the file carries the number of the season it belongs to. When the season's
number (main's, told to the side worlds with its state) is higher, the file is put aside as
`<uuid>.season<N>.json` and the player starts empty. `/kwnpc reset <player>` does the same
for one player at any time, keeping the old file as `<uuid>.reset-<time>.json`.

## What travels between the servers

The file goes where the player goes, in the same messages as the advancements and
statistics (`portal/Travel`): with the handoff when the player moves, with every checkpoint
of a side world, and home when the player logs out there. The server that receives it writes
it before the player is in. So a task done in the Nether counts for a quest taken on main:
the Nether's server has the player's whole state while the player is there, and main has it
again when the player is back.

The data (conversations, quests, locks) is the same on every server because `pull` and
`reload` are passed on; the season's stage and number reach the side worlds with main's
state as before.

## The journal and the tracker

The journal opens with its own key (`,` by default, "Villagers' journal" in the key settings) and from a
conversation (its button, or a choice with `"journal": true`). It is an open book with a
register tab for every villager the player knows, showing the villager's face. The left page
is the villager's: the figure, its quests, what it can open for the player (the locks that
name it in `from`, with their `name` and `text`), and at the foot the player's points, unlocks
and lasting effects. The right page is the chosen quest's: its text, tasks with the item they
want (or a sign for what is no item) and a bar, its rewards. A task's line that does not fit
beside its count is broken into lines, not cut. An item with components is drawn and named as
that stack, a keepsake by its own name. An unlock is listed by its lock's `name`, a feature
(a cosmetic, a title) like any other; a reward that raises a counter shows with its `text`.
A quest that repeats says how it repeats and how often it was done; a finished one says at
its foot where to take it again, or from when: its time by the village's calendar, moved on
to the first of the next fourteen days on which what it `requires` holds as things are, so
a quest for Mondays says Monday. Another villager or quest turns a page. The face and the figure are the villager's own files `face.png` and `figure.png`
(`tools/npc/export.py` writes them with the model), fetched like the rest of its files.
"Follow" (the button on the quest's page, or the eye beside a quest in the list) puts a quest
on the tracker at the screen's right edge. A quest the player takes in a
conversation is followed at once; when the followed quest ends, the next running one is.
A server turns the tracker off for everybody with `questtracker` in `[client] off` of
`kronwerke-common.toml` (net/Switches), live.

## What a game is told

| Packet | Direction | Holds |
| --- | --- | --- |
| `village_locks` | to the game | every lock (what it catches, who to learn it from, name and sentence in both languages) and the player's unlocks. At login, after a reload, and whenever the player's unlocks change: the game forgets what it worked out, and EMI's list is cut again. |
| `village_view` | to the game | what the journal and the tracker show, in the player's language: the villagers the player knows, their running and finished quests, tasks with progress and what each is (its type and the item it wants, as the data names it), rewards (for an item the item as the data names it), what each villager can open for the player and whether it has, points, lasting effects, the followed quest, the season's name; for a quest that repeats how it does (`repeat`), how often it was done (`runs`), whether a finished one is on offer again (`offered`) and if not from when (`again`, seconds since 1970; 0 when it is on offer or no day for it is in sight). Sent at login and whenever something in it changed, at most once a second, and when the clock brings a quest back. |
| `village_say` | to the game | a conversation's line: the villager, the text, the recorded line or movement, the choices. |
| `village_end` | to the game | the conversation is over. |
| `village_act` | to the server | go on, choice n, leave, open the journal's side of things (follow a quest). |

The game decides nothing: a locked item in a hand is put back by the server, a choice that
is not offered is ignored, and progress is only ever counted on the server.

## Commands

All under `/kwnpc`, for operators (level 2):

```
/kwnpc state <player>                              what the server keeps for the player
/kwnpc unlock give|take <player> <name>
/kwnpc quest start|finish|reset <player> <quest>
/kwnpc quest advance <player> <quest> [task] [amount]
/kwnpc counter <player> <name> <amount>            raises a named counter (a negative amount lowers it)
/kwnpc points <player> <name> <amount>
/kwnpc caught <player> <animal>                    counts a catch of that animal, as the item that catches does (once per animal)
/kwnpc reset <player>                              everything of the player
/kwnpc reload                                      reads all data again and tells the games; passed on to the other servers
/kwnpc pull <set>                                  fetches a set and puts it in place; passed on to the other servers
```

A quest is named with a dot in a command (`sorceress.first_light`), because a command's word
cannot hold `/`; the slash form works where it is quoted. Tab completion offers the dotted names.
`start` takes a quest whatever its `requires` says.

`state`, `unlock` and `reset` also work for a player who is off, on the server that holds
the player's file.

## Writing a questline

1. `npc/<kind>/quests.json`: the quests, each with `requires` naming the one before.
2. `npc/<kind>/talk.json`: for every quest three nodes are usual: the offer (a choice with
   `start`), the wait (shown while it is `active`; a choice with `hand_in` if things are to
   be handed over), and the end (shown when it is `ready`; `finish` in its `do`). `start`
   lists them from the last quest to the first, most specific first.
3. `npc/village/locks.json`: what the questline opens, and the reward `{"unlock": "..."}` on
   its last quest.
4. `python3 tools/npc/check.py`, then on a test server copy `npc/` to `kronwerke/npc/` and
   `/kwnpc reload`.
