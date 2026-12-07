```
 _  __                                 _        
| |/ /_ __ ___  _ ____      _____ _ __| | _____ 
| ' /| '__/ _ \| '_ \ \ /\ / / _ \ '__| |/ / _ \
| . \| | | (_) | | | \ V  V /  __/ |  |   <  __/
|_|\_\_|  \___/|_| |_|\_/\_/ \___|_|  |_|\_\___|
                                                
                          c o r e
```

**The server mod behind the Kronwerke community server: whitelist slots for streamers, goals the whole server works on, and progression that unlocks in stages.**

[![ci](https://github.com/kronwerke/core/actions/workflows/ci.yml/badge.svg)](https://github.com/kronwerke/core/actions/workflows/ci.yml)
![status](https://img.shields.io/badge/status-early-orange)
![java](https://img.shields.io/badge/java-21-blue)
![neoforge](https://img.shields.io/badge/neoforge-1.21.1-blue)
![licence](https://img.shields.io/badge/licence-MIT-green)
[![made by](https://img.shields.io/badge/made%20by-Elchi-black)](https://github.com/Elchi-dev)

## Overview

Kronwerke is a Minecraft server where a handful of streamers each bring some of their viewers. Season 1 ran on a hybrid server with plugins and fell over regularly, and the players who knew modded Minecraft were at the endgame while everyone else was still lost. This mod replaces the plugins and fixes the second problem: the server progresses as a community.

## The trick

Nothing important is unlocked by an individual. The server has a list of goals, everyone can pay into the current one, and when it is reached the next stage opens for every player at once.

```
  players deposit items          goal reached          stage unlocked
  ──────────────────────►  ████████████░░░  ────►  commands run for everyone
   obelisk, by hand only          boss bar               (Chapters, titles, rewards)
```

Whitelist slots work the same way in miniature: each streamer has a budget of invites and manages it in game, or through the [Discord bot](https://github.com/kronwerke/bot), which talks to this mod over RCON.

## Parts

| Part | What it does |
| --- | --- |
| `slot` | Slot budgets per streamer, invites and revokes, kept in sync with the vanilla whitelist |
| `goal` | Goals with tech and magic pillars, scaling by activity, hold point before the event, starter kits, boss bar |
| `obelisk` | The obelisk block, the deposit point at spawn |
| `command` | `/kw` for players, streamers and admins, `/kw test` for test servers |
| `privacy` | Deletes rotated server logs after `logDays` (30), since they hold names and addresses |
| `lock` | Locked items the SevTech way: they can be picked up and carried, but not held, worn or used. One in a hand or armour slot is moved into the inventory (dropped only when it is full), with a line in the action bar saying which stage it belongs to; the tooltip says the same. Replaces Chapters' audit, which dropped every locked item and refused to pick it up again. On the client, locked items are veiled (a dark cover with a question mark, "???" as the name), and JEI shows the next stage's items veiled while later stages stay hidden |
| `compat` | On clients: hands Chapters' stage locks to JEI in one batch instead of one call per item, which froze joining for minutes |
| `config` | `kronwerke-common.toml`: default slots, whitelist enforcement, boss bar, chat announcements, log retention |

## Quick look

```
./gradlew build
cp build/libs/kronwerke-*.jar /path/to/server/mods/
```

On first start the mod writes `config/kronwerke/goals.json` with the first two stages. A goal looks like this:

```json
{
  "id": "stage2",
  "title": "The Brass Engine",
  "description": "Brass and mana. Machines that work while you sleep.",
  "requires": ["stage1"],
  "holdAt": 0.98,
  "scale": true,
  "pillars": [
    { "id": "tech", "title": "Tech", "items": [
      { "item": "create:brass_ingot", "base": 2000 },
      { "item": "create:precision_mechanism", "base": 150, "weight": 5 },
      { "item": "kronwerke:brass_heart", "base": 8, "fixed": true, "weight": 300 }
    ]},
    { "id": "magic", "title": "Magic", "items": [
      { "item": "botania:mana_pearl", "base": 600, "weight": 2 },
      { "item": "botania:terrasteel_ingot", "base": 50, "weight": 20 }
    ]}
  ],
  "stages": ["kronwerke:stage2"],
  "onComplete": ["say Stage 2 is open."],
  "starterKit": [ { "item": "create:brass_ingot", "count": 16 } ]
}
```

- **Pillars.** Every item of every pillar has to reach its target. An item is an id or a `#tag`.
- **Stages.** Chapters stage ids. Granted to everyone online when the goal completes, and to everyone else on their next login, so nobody misses a stage by being offline.
- **Scaling.** When a goal becomes active, each base amount is multiplied by `clamp(active / basePlayers, minFactor, maxFactor)`, where `active` is the number of players with at least `minHours` of play in the last `days` (all in the config). The targets are then fixed for that goal. `/kw admin goal rescale` recomputes them. Items with `"fixed": true` keep their base amount, for milestone items that every server builds the same number of.
- **Weight.** The bar counts points, not items: every item is worth its `weight` (1 when left out). A handful of hard milestone items can carry as much of a goal as thousands of ingots.
- **Hold point.** At `holdAt` of the points, the obelisk stops taking deposits and the boss bar turns purple. `/kw admin goal open <goal>` lifts the hold for the event; the last items go in and the goal completes.
- **Starter kit.** Given once to every player after the goal completes, including players who join later.

### The obelisk

The obelisk is a build nineteen blocks tall: the `kronwerke:obelisk` core in the middle of a stepped plinth (9x9, 7x7, 5x5), a 3x3 trunk with two glowing rune bands, a cap, the tip and above it a floating crystal with three shards circling it and a beacon style beam from its point, all unbreakable outside creative mode. Crystal and beam take their colour from the running goal (cyan to gold as it fills, purple while it waits for the event, gold when done) and flare on every deposit; the rune bands are animated and shed glowing motes. Four **pedestals** stand at the corners, six blocks out: the first three show the last item that went into the stone, tech and magic pillar of the running goal, with the pillar's progress above it; the fourth shows the last deposit of any kind. Every deposit sends a trail of light from its pedestal to the trunk. An operator places the core (creative tab Operator Utilities, or `/give`) or runs `/kw admin obelisk build <pos>`, and the rest appears around it; breaking the core in creative mode removes the build. `/kw admin obelisk set <pos>` still turns any other block into the obelisk. Every block of the build takes deposits.

The **leaderboard wall** (`/kw admin obelisk board`, or the button in the admin panel) goes up four blocks in front of you and faces you: 7 by 4 blocks that read as one dark panel in a brass frame, with the most diligent hands of the running goal written on it in gold, refreshed every five seconds. `/kw admin obelisk board <width> <height>` makes it another size, `/kw admin obelisk board remove` takes it down.

The obelisk **grows with the stages** (`obelisk/ObeliskTiers`): each completed goal adds something around the build, from paving to a crown of end rods, remembered so a rebuild puts the ground back; `/kw admin obelisk tier <n>` previews a tier. A completed goal starts the **rite** (`obelisk/ObeliskRite`, `client/RiteFx`), ninety seconds in five acts: stillness, the pull (a vortex of copied ground blocks round the beam, players lifted, the air bent by `shaders/post/lens`), the burst (the obelisk breaks apart in slow motion), the return (the pieces rejoin, the new tier is built, arcs of light) and the galaxy with the roll call; `/kw admin obelisk rite` rehearses it. Deposits are answered by their size (a note per item, a pulse up the trunk, a title, a word to the server), the stone hums and misfires, and counts a daily offering streak per player. On the client (`client/ObeliskEffects`) the obelisk reaches beyond its blocks: the torn sky of a completed stage (`shaders/core/galaxy`, told to every player by `SkyPayload`), the shockwave and the veil (`shaders/post`), the beam (`shaders/core/beam`, `client/ObeliskBeam`), the fog colour by tier, the aurora from the fourth stage and the camera shake. `StatePayload` tells every client where the obelisk stands and how it feels, so the far effects do not need its blocks in view: the signal, ribbons of light winding into the sky that grow with the stage, the rune rings on the pavement that flare with every gift, the rite's great beam seen from across the map, the thin sky above the obelisk between rites, the pylons' light during the intake and the cracks of light at the burst. The tiers are built from the obelisk's own blocks (`tools/textures/tiers.py` draws them with their glow layers; `tools/textures/core.py` draws the masonry of the obelisk itself and the paving, flagstone and shard of its grounds).

Handing in is done by hand, at the obelisk, and nowhere else. There is no command and no menu button for it, the feeder block (`kronwerke:obelisk_intake`) and the container feeders are gone since 0.39.30, nobody places hoppers, pipes or belts next to it (the spawn protection covers the obelisk like the rest of the spawn), and a machine's fake player that clicks it is turned away.

- **Right click** it to hand in the stack in your hand. Sneak and right click to hand in everything in your inventory that the goal takes. When nothing fits, it says what it wants.

| Command | Who | What |
| --- | --- | --- |
| `/kw invite <player>` | streamer | Whitelist a viewer using one of your slots |
| `/kw revoke <player>` | streamer | Remove a viewer you invited |
| `/kw slots` | streamer | Your slots and who has them |
| `/kw goals` | everyone | All goals and their progress |
| `/kw top [goal]` | everyone | Top contributors |
| `/kw admin slots <streamer> <n>` | op | Set base slots |
| `/kw admin bonus <streamer> <n>` | op | Add or remove bonus slots |
| `/kw admin list` | op | All streamers and their invites |
| `/kw admin goal reload\|complete\|reset\|open\|rescale` | op | Manage goals |
| `/kw admin goal progress <goal> "<item>" <n>` | op | Set the progress of one item (quote the item id) |
| `/kw admin active` | op | How many players count as active for scaling |
| `/kw admin obelisk set <pos>\|clear\|info` | op | Where the obelisk is |
| `/kw admin bypass [on\|off] [player]`, `bypass list` | op | Every stage a goal grants, for testing; off takes back what the community has not earned yet. Without arguments it toggles your own |
| `/kw admin invite\|revoke <streamer> <player>` | op, the bot | Slots on behalf of a streamer; one line, `OK` or `ERR` |
| `/kw admin grant <player> [slots]` | op, the bot | Whitelist without a streamer's slot, with slots of their own (streamers, Season 1 players) |
| `/kw admin ungrant <player>` | op, the bot | Take that place back, and every slot the player gave |
| `/kw admin goals json` | op, the bot | Every goal with state, progress and top five, as `OK <json>` |
| `/kw test join\|leave\|give\|inv\|slots\|audit\|deposit\|kits\|list` | op, test servers | Server side test players, see below |

### Testing without a client

With `testCommands = true` in `kronwerke-common.toml`, `/kw test` creates test players that exist only as inventory and data: `/kw test join Anna`, `/kw test give Anna create:andesite_alloy 200`, `/kw test deposit Anna all`, `/kw test kits Anna`. That is how deposits, the hold point, completion, stages and starter kits are checked over RCON on a headless server. Never turn it on in a season.

## The menus

Every screen sits on the same frame (`client/ui/KwScreen`): a brass framed panel on night violet in the pixel look of the pack's menus, a header with the pixel brand, the screen's name and a close cross, tooltips on every button. The sprites under `textures/gui/sprites` are drawn by `tools/textures/gui.py` (with the small toolkit `px.py`, the same the pack's menu art uses) and nine-sliced by their `.mcmeta`. `/kw` opens the hub, four pages behind tabs: the goals (the five stages as a path of rings in their colours on the left, the selected stage on the right with its ring, description and, while it runs, every item with icon, count and bar grouped by pillar), the ranking (the ten most diligent hands of the running goal with their heads, the first of every pillar, the player's own part), the options (language, the goal's bar, softer light, cloud height, the moving loading picture, and the way to the game's own options and key binds) and the help (how handing in works and the commands, a click puts one into the chat). Below them the quest book, the map, Discord, the website, the whitelist for streamers and the admin panel for operators. Nothing in the menu and no command hands anything in: that happens at the obelisk, by hand. `/kw team` is the team screen: every streamer with their slots (plus and minus change the allowance), the players in them, and per player a button to take the place away or to move them to the streamer typed in the field. Consoles get the text help from `/kw`.

Outside a world the menus have music of their own (`client/MenuMusic`, written by `tools/sounds/menu.py`): one quiet piece that loops on the title screen, in the menus and through connecting, and fades out when the world is there. It replaces the game's menu music, follows the Music slider, and the option `menuMusic` (in the `/kw` menu's options) turns it off.

`/kw menu` (also `/kw invite` or `/kw revoke` without a name) opens a screen on the client: the slots as a row, every invited player with head, name and online dot, a remove button, and a field to invite the next one. The screen talks to the server through two packets (`net/KwNetwork`); the text commands keep working for consoles and bots. `/kw` alone lists the commands with clickable lines.

## Bosses

`bosses.scaling` lists the bosses that grow with the group (the Cataclysm and Mowzie's bosses, the Chaos Guardian, the dragon and the wither by default). Every player near the boss beyond the first adds `healthPerPlayer` (60 percent) health and `damagePerPlayer` (15 percent) damage, capped at `maxPlayers`. With two or more players the boss uses three extra attacks every `attackInterval` ticks: lightning on one player, a shockwave around itself, and a rage that heals it and makes it hit harder for a few seconds. All of it runs on events; the boss mods stay untouched (Cataclysm's licence allows no derivatives). A player who comes within 96 blocks of the Chaos Guardian gets the four lines on how the fight works, once per session.

`bosses.gate` keeps a boss from coming into being before something opens, as `boss=what`: a dimension (the boss waits for the stage that opens it under `dimensions.locked`, so moving the Nether moves the wither) or a stage like `kronwerke:stage3`. By default the wither waits for the Nether. The wither is stopped in its own check of the pattern (`mixin/WitherSummonGateMixin`), after the pattern is found and before the skulls and the soul sand are cleared, so they stay where they are, whoever placed the last skull: a player, a dispenser that a hopper fills, a deployer. Players within 32 blocks read why, in their language. Any other boss of the list, and a wither a mod makes by itself, is stopped when it enters the world; whatever that way used up is gone. `/summon` and `/execute summon` pass, as do bosses loaded with their chunk and bosses that came while they were allowed (they carry a mark, so they may travel or come out of a mob jar). The list is read again when the config changes; a line that is no `boss=what` or names no entity of the game is said in the log.

## Mobs and the stages

Hostile mobs get tougher with every stage that opens: more health, more damage, some armor (`mobs` in `kronwerke-common.toml`, per stage). Some mobs spawn naturally only from a stage on, and a crowded mod can be told to spawn less (`minStage`, `spawnChance`, by entity or `mod:*`). Spawners, eggs and structures are left alone, bosses scale with the group instead. Side worlds take the stage from main over the bus.

## The test world

`/kw testworld` (operators) teleports into `kronwerke:testworld`, a void dimension the pack defines, and builds the screenshot scenes on the first visit. `/kw testworld rebuild` builds them again (from the console too) and removes the scene mobs first; `/kw testworld back` returns to spawn. The pack lists the rows of boxes with their area in `data/kronwerke/shots/rows.json`; Core loads a row's chunks and runs its function, one row per server tick, so a rebuild on the live server only stutters briefly.

## Tab list and ranks

Ranks are scoreboard teams with a glyph prefix from the Nautical Ranks resource pack the modpack ships: owner (`tab.owners` in the config), admin (operators), streamer (players with whitelist slots) and member. The tab list header shows the season and `tab.line`, the footer the running goal and the player count.

## Spawn, join kit and locked dimensions

- `spawn.radius` (96) protects the square around the overworld spawn: no breaking or placing by players without op, no block damage from explosions, no mob griefing, no hostile spawns, no PvP. 0 turns it off. On a side world only the arrival place is protected (8 blocks), and no monster spawns within 32 blocks of it.
- `arrival.graceSeconds` (120): who joins or comes over from another server takes no damage and is no mob's target until their client is through loading, plus three seconds, and for that many seconds at the most. It ends when they hurt someone. 0 turns it off.
- `rules.sleepPercent` (25), `rules.phantoms` (false), `rules.farmlandTrample` (false): the night is skipped when a quarter of a world sleeps, no phantoms, farmland is not trampled. The first two are game rules set at every server start.
- `spawn.blastProof` lists blocks no explosion removes anywhere (bedrock, end portal frames and portals, end gateways and reinforced deepslate are always kept; the Cataclysm altars and boss respawners by default). Patterns with `*` work.

- Every player gets the `join.kit` items once, on the first join (a waystone and warp dust by default). The client asks for the language (Deutsch or English) after the first join and remembers the answer in its config.
- `dimensions.locked` lists dimensions as `dimension=stage`. A player without the stage cannot enter, by portal or by command; creative players can. The Nether opens with stage 2, the End with stage 4 by default.
- Items in goals and messages are shown by name, tags as "Bruchstein (alle Arten)".

## The network

With the Kronwerke launcher (bus, roles) Core joins its servers into one network: chat, joins and the tab list are shared, the Minenportal moves players between main and a side world with everything they carry, and the shared network lets the mods' own wireless things work across the servers as if both worlds were one:

| Mod | What works between the servers |
| --- | --- |
| Mekanism | Quantum Entangloporters on the same frequency (name, owner, security): items, fluids, chemicals and energy flow to the side that empties its buffer, heat evens out |
| Applied Energistics 2 | A Quantum Network Bridge ring with one singularity of a pair on main and the other on a side world: the side world's network sees main's ME storage as a drive, takes out of it and puts into it. Channels and autocrafting stay on each side |
| Flux Networks | main's networks exist on the side worlds with the same number, name, members and password. Plugs on one server feed points on the other; what is left fills the other side's storages |
| Powah | Ender Cells and Ender Gates: each player's channels are one buffer on every server, energy flows to the side that draws from them |
| Functional Storage | Ender Drawers: a frequency on both servers is one drawer whose contents live on main; a side world keeps a stack at hand and sends the rest home |
| Mekanism QIO | A QIO frequency on a side world sends everything in it home to main's frequency of the same name |
| Waystones | main's waystones are in the list on a side world; choosing one moves the player home to it |
| Sophisticated linked storage | A group of linked backpacks and storage blocks is on one server at a time and comes to where it is wanted: opened there, carried there by a player, or carried there while it lies unused elsewhere. Where it is not, it holds nothing and takes nothing. A side world sends it home when nobody there uses it, and main keeps a copy in case a side world is reset without sending it |
| FTB Quests | One quest book: a player's team progress travels with them, what they do on a side world comes back, and both sides exchange it every ten seconds |

Nothing moves twice: whatever one server gives has already left its world and waits in a saved outbox until the other server answers; gives are numbered per start and taken exactly once, in order; a world that was reset sends back what it never took. `sync.players` must be on for both servers. `/kw share` (operators) shows the state, `/kw move <players>` sends players through the portal without the portal.

## Player numbers and the join queue

Every server has two numbers. `players.shown` (60) is the maximum the players see: the server list, the answer to `list` (the launcher hands it to the bot, whose status the website shows) and the queue screen. `players.limit` (100) is how many players the server lets in; it takes the place of `max-players` in server.properties, which only counts again with `players.limit = 0` (and `players.shown = 0` shows the admitted number). A crowd beyond the shown number still gets in while there is room. Each server can set its own in `kronwerke/overrides.properties` (`players.limit=120`), and both are read on every login and ping, so a config reload is enough.

On main the join queue (`join.queue`, on) holds the whole network (main and the side worlds together) to `join.networkLimit`, which is 0 by default and then follows main's `players.limit`. A joining player beyond it waits on the queue screen, still connected, until a place is free; operators, owners, streamers and players coming back from a side world never wait. `/kw admin queue` shows the queue with both numbers, `/kw admin queue limit <n>` sets the network's limit in game (kept in `kronwerke/queue-limit.txt`, it wins over the config), `/kw admin queue limit 0` gives it back to the config.

## Planned

- A screen for the obelisk showing both pillars and the top contributors (needs the mod on clients).
- A screen for streamers to manage their slots.
- Rewards for the top contributors of each goal.

## Non-goals

- Replacing FTB Quests or Chapters. Which items a stage locks stays in Chapters' stage files; this mod only changes what a locked item does in the inventory.
- A general permission system. Operator levels are enough for this server.
- Anything client side that the server does not need. Screens are the exception.

## Status

Early. Slots and goals work and were tested on a dedicated server with the full pack: invite, revoke, deposit, pillars, hold point, release, completion, prerequisites, starter kits, admin commands, and the bot's RCON commands with the bot's own RCON client. The obelisk and its feeders were tested the same way: a chest next to it, filled over RCON, is emptied into the goal, stops at the hold point and goes on after `open`. The stage bypass was checked over RCON as far as it goes without a player online. Locked items were checked with test players: one in the hand moves into the inventory, and is dropped when the inventory is full. Right clicking, picking up, the action bar, the veiled items and JEI's next stage, and the bypass itself need a client and wait for the beta. No screens yet. Not yet used in a season.

## Docs

| Page | What |
| --- | --- |
| `CHANGELOG.md` | What changed per version |
| `config/kronwerke/goals.json` | Written on first start, the format is above |

## Licence

MIT. See `LICENSE`.

Made by [Elchi](https://github.com/Elchi-dev)
