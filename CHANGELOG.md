# Changelog

## 1.0.23

- Winter hunt, voice chat: players can no longer leave the group of their station or train, nor get into somebody else's. All groups stand in the voice chat's panel; operators go in and out as they like and travel along with the group they are in.

## 1.0.22

- Winter hunt, the book set anew: the place on a marked strip, numbered steps, lists with their keywords in blue, boxes that are ticked and struck through once done (a condition's `line`). What to do, how much is done, the partner, the hints and the faces of everybody met stand on the left page.
- No minimap during the hunt: it lay over the corner with the task and showed the stations from above. JourneyMap itself stays as it is.
- `opens` in event.json: until that time only the team gets onto the event server, everybody else on the whitelist reads when the door opens. The English time of a closed door names its minutes.
- A present the players packed is shown closed again in every player's game, whatever it believed before.
- `/kw admin clear <player>` (operators of level 3): a player who is not online begins anew on this server. Inventory, place, advancements, statistics, quests and the villagers' book are set aside in `kronwerke/cleared`, nothing is deleted.

## 1.0.21

- Winter hunt, a riddle with presents (`gifts`): the players unpack, sort, pack and name them in the present's own screen, and every packed one is answered with a sound and a line, right or wrong. Names may have typos and words around them.
- A riddle with a shovel (`dig`): the treasure is dug up where the condition `dug` says.
- After the third wrong typed answer the group waits 20 seconds instead of 5 before the next one counts.
- The self-playing test packs presents (`pack`), and `/kw event station prove` checks that every wanted thing lies in the station and that the treasure's ground can be dug.

## 1.0.20

- `/kw event try <station> <player> [<player>]`: two people at one station, at once and without the evening. With one name whoever gives the command plays with them. It works for everybody, also for who is on the `exclude` list, in creative or watching. `09.3` is the third variant, the first one named gets part A. When it is solved, skipped or ended with `/kw event try stop`, both are back where they were with their own inventory and game mode, with a line that says so, and station and hunt are as before. Who leaves in the middle gets their things at the next join.
- Empty hands between stations: at every departure, arrival, reset and leave the whole inventory goes, also what lay in the crafting grid, on the mouse or in an open pot, and not only what a station lists. What a pair dropped is gone with them.
- `/kw event station build` takes the old frames, pictures, figures and markers away before it builds, in loaded chunks. Every build had hung another set of item frames over the last one, and an older one a block beside it, in the air or in the wall.
- `/kw event station compare` looks at the frames too: how many, and which hang twice, in a block or on nothing.
- A test run or a try is not written into the state of the evening: after a restart in the middle the hunt is as it was before.

## 1.0.19

- After `/kw event reset` a station whose visit had the same number as one solved before did not run its `on_solve`: the gates of station 05 stayed shut behind the players. The list of solved visits is cleared with the reset.
- `/kw event station build <id|lobby|all>` builds piece by piece over the ticks, loads the chunks of every piece first (the game refuses a piece in chunks that are not loaded, without a word), says which pieces were not placed, and builds the lobby too.
- `/kw event station compare` reads the structure files itself instead of through the game (it ran a server out of memory), names blocks and properties the game does not know, and writes every difference into `kronwerke/event/compare-<id>.csv`.

## 1.0.18

- Closed train doors are solid. The sliding doors of the cars stood in the world closed but without collision until they had been opened and closed once; every car's doors are now set right once a second, and opening one leaf opens its twin.
- Until the finale the players stay in the station building and on the platforms (`area` in lobby.json); the square with the treasure, the market and the forest open with the finale. At a station `area` in its file does the same: nobody climbs over the hills round a puzzle or falls behind a fence without a way back. Whoever crosses the line stands again where they last stood inside it.
- The treasure chest stands only during the finale; a chest left over from an earlier evening is taken away.
- A solved station is put back only when nobody is in it any more. Before, the gates of station 05 fell shut in the moment of solving, with the players behind them.
- `/kw event test run <all|05|02+05> [every|<variant>]`: players without a client play the stations as a person would. They walk from the lobby into the train, ride, get out, walk, jump, climb and click through the puzzle, and walk back into the train. Nothing is set for them. `result` and `stop` as words instead of the stations. The walkthroughs are in `kronwerke_event/walk/<station>.json`.
- `/kw event station compare <id|lobby|all>`: every block of the world against the structures the build function places.
- `/kw event station reach <id|lobby|all>`: every place one gets to on foot from the start, and the places without a way back.
- `/kw event station place lobby` and `place cars` set the lobby's and the travel cars again.

## 1.0.17

- Every station is held loaded from the moment its pair is formed, and its setup waits until the box and its entities are there. Before, the setup ran a moment before the players stood in the box: markers came twice or without their values, and a puzzle done right was not seen.
- `/kw event station prove <id|all>`: the server plays every variant of a station by itself and says whether it can be solved. The same check on paper runs at every load and in the tests.
- Placeholders are filled from a variant's `texts` too: the answer of station 06 was compared with the word "{answer}" and no answer was right.
- Presents of Supplementaries in a station unpack by one right click; the screen for packing and naming no longer opens there. `deposit`: a right click with the wanted item in hand posts it, a wrong one is refused and said so.
- No stage lock applies while the hunt is on: every item of a station can be held and used. The main server is not touched by it.
- The corner of the screen shows the one thing to do (`goal`) and how much of it is done (`progress`).
- The book has "Prüfen" (`/jagd fertig`), which looks at the puzzle at once and says what is missing, and after `skip_after` seconds (150) "Weiterfahren" (`/jagd weiter`): when every member presses it, the group rides on.
- `/kw event solve <station|player>` lets a group through; `/kw event pair <a> <b> <station>` tries out one station.
- When one of three leaves, the other two take over the roles A and B; a puzzle for A and B could not be solved by B and C.
- Commentator: spectator mode always begins with the free camera, any key to walk, jump or sneak lets go of the followed player, and the mouse wheel no longer sets the fly speed to zero (no key moved the commentator after that).
- The scoreboard switch of the stations' datapack is set when the hunt starts; it had to be set by hand.
- Shorter lines in the chat.
- `/kw admin bypass off <name>` works on the main server also for somebody who is not online: what the bypass gave closes at their next join, also after a restart.

## 1.0.16

- A player sitting on a seat (stairs, a bench, a cart) is stood up before every teleport of the hunt: before, the game put them back onto the seat, and they stayed at the old station for the rest of the evening.
- The doors of the travel, lobby and station cars no longer open by a right click of a player before the puzzle is solved.
- The treasure chest appears also when nobody is near the lobby as the finale begins (its chunk is loaded first).
- The treasure opens by itself at the end of the evening (`minutes`), also when somebody is stuck or gone; until then the bar shows how many minutes are left.
- A piece already at the treasure stays counted when its player leaves.
- New optional `where` in treasure.json: where the treasure stands, in the finale message and in the book.
- Five minutes before the finale everybody is told; in the last three minutes before it no new meeting is formed.
- In the finale the train's line says "Im Zug zur Lobby" instead of looking for a partner.
- Voice in a train: each group hears only the people it travels with (a train can carry more than one group).
- The last piece is named with its word in quotes and its place in the sentence.
- Lobby text: any car with an open door is fine.
- Grammar: "%s sind gleich da" for more than one partner; "Finale in 1 Minute".
- Play interface (`/kw play`): sounds are heard, `look at`, `use sneak`, `use hold`, `put ... <slot>`, banner patterns, dyed leather colours, nixie tube text, lanterns, candles (with their count), cakes, campfires; a click that changes only what a block shows (a tube's text) is told.

## 1.0.15

- A station's setup that sets a block with data (a present with its contents, a banner with its pattern, a lever's state) clears the block first: the game ignores a setblock of the block already there, so presents stayed empty and banners kept their old pattern.
- The line "Die Lösung war: ..." no longer ends in a double full stop.
- The book's "Zuletzt gelöst" and the line at the end of a puzzle show its solution with the values of the visit (the route of station 07 read "{route}").
- The book's line in the train says what happens: with a partner the train takes both to their station; without one it says a new partner comes, if possible somebody not met yet (with few players somebody met before can come again).

## 1.0.14

- The commentator is anonymous: in the commentator mode they are off the other players' tab list, also for players who join later; back in creative or survival they are listed again. Setting `event.casterHidden` (on).
- Leaving the commentator mode while the camera sat in a car or a room no longer leaves the commentator inside its wall: they are moved up into the open, or to the lobby's spawn with `event.casterOutToLobby` (off).

## 1.0.9

- The quiet dimension titles of 1.0.8 also switch Traveler's Titles' own title renderer (it keeps a copy of the setting), so no "???" or "Overworld" appears on a ride or an arrival.

## 1.0.8

- No dimension titles of Traveler's Titles while a hunt runs ("Overworld" over every arrival at a station); the setting is switched in memory only and comes back afterwards.
- Players moved into a travel car without a place of their own (forced aboard) get different places in the car instead of all standing in its middle, inside each other.

## 1.0.7

- The event's weather is steady snowfall instead of clear sky (the stations and the lobby lie in snowy biomes).
- A snowstorm while riding the event's train: thick, cold grey-blue fog round the travel car, so the landscape outside fades into white a few blocks past the windows and nothing further off is seen (not the void, not the ends of the landscape strip, not the other travel cars), and snow blowing past the windows. The sky is not drawn during the ride, the fog colour fills it. Only in a travel car; the lobby and the stations look as before. The snow follows the particle setting.
- The landscape outside the train is fogged by its real distance from the eye, so its far end fades out instead of ending in a hard edge.
- The event is quieter: the tunnel rumble at 0.3 (was 0.5), the doors of the cars at 0.5 with one sound for the whole door instead of one at full volume for every door block, the rail clack at 0.25 (was 0.35), the cues for a player at 0.5 (were 0.7) and the loud ones lower still (challenge toast 0.35, level up, bell and beacon 0.4), the treasure chest appearing at 0.6 (was 1.0). The rolling of the wheels stays at 0.22.

## 1.0.6

- Where the event runs, every start sets the world rules of the evening: peaceful (no hunger, no monsters), no fall damage (spring launcher and crevasse), no mobs spawning, noon and clear weather that stay. The server's own settings would otherwise bring the difficulty back at a restart.

## 1.0.5

- The event server stands on its own: players join it directly (a server with the role `event` turned everyone but operators away as if it were a side world of main), and nothing of theirs goes to main when they leave (no home reports, no checkpoints, no hub at its spawn).
- At the event, whoever comes into the lobby has empty hands a few seconds later: the books and packages mods hand out at a first join are gone, the hunt's own items stay.
- `/kw event test bots` works on the event server without the test commands switched on, so a round can be tried there.

## 1.0.4

- The event travels by train (`docs/EVENT.md`). Each station is a box of its own in the event world (`kronwerke:testworld`); a pair (a trio when the count is odd) solves its puzzle there, the door of its car opens, and a moment of darkness with the rumble of the wheels later the group stands in a travel car of its own, with real landscape going by outside the windows (strips of the world read by the server, drawn by the client, the near land at least 6 blocks from the glass), until every member has a new partner; each gets off at their own station. Rides last at least 30 seconds. The walking trail with arrows and clues is gone.
- Puzzles are data: an answer typed in the book (lower case, umlauts written out, 5 seconds between tries), buttons pressed within seconds, an item brought to its place, plates stood on, or any set of conditions in the box held for a time (blocks and their state, a redstone signal, items in a container, players of a role in an area, items lying in an area). Variants with their own words, per visit setup, reset and on_solve commands run from the box's origin, two hints and the solution at set times, spawns per role, items taken back when leaving, the order by family, difficulty and minutes.
- The event's files can come from datapacks (`data/<namespace>/kronwerke_event/...`, so the pack's `kubejs/data`), merged with `kronwerke/event/`, the folder winning; `/reload` reads them again. Stations in the puzzle drafts' form are read as they are. `/kw event lobby place`, `car place`, `station build`, `station place` and `station check all` set the event world up from the structures kwevent:lobby and kwevent:car; the check names functions that did not load and blocks that are missing.
- The car's chunks are held loaded; a car just built whose chunks are not saved yet is looked at again a minute later. Voice chat groups for the boxes and the trains when Simple Voice Chat is there. The status and the measurement know the lobby, the boxes, the trains and the finale.
- A version line ("Kronwerke <pack> · Core <core> · <commit>") in small grey letters on the loading screen, the title screen and the pause menu. The titles of the event in Young Serif (SIL Open Font License, in the jar).
- Seen in the Core-only test network with the test client and bots on the 16 stations of the drafts: 16 built and checked (in that network 7 miss functions that need the pack's mods), two rounds through 10 stations of every condition kind with bots making the conditions true in the world, the finale and the chest. A simulation of 20 players over 90 minutes: 16.5 partners each on average, rides 47 seconds in the middle, the treasure open after 81 minutes.

## 1.0.3

- `/kw event` is there on a server whose role is not main as well (the event server runs with the role `event`). Before, such a server registered only the side world's `/kw`, so the event could not be run there.

## 1.0.2

- The event mode for the scavenger hunt on 18.12.2026 ("Winterjagd", `docs/EVENT.md`). Everyone follows a trail of their own; at each station two players meet (three when the count is odd), each holds a different piece of the riddle, and after solving it each gets their own next clue to another station and another partner. Pairing happens live, so nobody waits: a free player is paired with a free player they have not met; with nobody free within 20 seconds they search a snippet nearby (warm or cold) until someone is. A hint is offered after 4 minutes, the solution after 8; a partner who does not come within 90 seconds is replaced. All trails end at one treasure that opens only when every player has brought their last piece.
- Players see their clue and their piece in a book (`,`), a corner display with the way to the station (after 120 seconds, so the clue is read first), the partner and the number of people met, and a boss bar with the evening's phase. `/jagd` (`/hunt`) for players, `/kw event ...` for operators. Stations, riddles with variants, snippets and the treasure are files in `kronwerke/event/`, read again without a restart; nothing of it runs on a server without `kronwerke/event/event.json`.
- Where the event runs, the server writes what it costs every 10 seconds (tick times, memory, chunks, entities, players, groups) and one spark profile per phase into `kronwerke/event/bench/`, with a summary at the end.
- Seen in the Core-only test network with the test client and four bots; a simulation of 30 players over 90 minutes: 16 to 18 different partners each on average, nobody without something to do for more than 20 seconds, the treasure open after about 80 minutes.

## 1.0.1

- The maximum the players see and the number a server lets in are two settings (asked by Samuel on 07.12.2026: everywhere shows 60, the servers let up to 100 in). `players.shown` (60) is what the server list, `list` and with it the bot's status on the website, and the queue screen name, on every server. `players.limit` (100) is what each server admits (`PlayerListLimitMixin` on the login check and on `getMaxPlayers`); it takes the place of `max-players` in server.properties, which counts again only with `players.limit = 0`. The server list used to show the queue's limit on main and `max-players` elsewhere, and `list` always `max-players`, so the website, the server list and the console each said another number.
- The join queue's limit is `join.networkLimit`, 0 by default, and then follows main's `players.limit`, so the network queues at the number a server admits. It was `join.queueLimit` with a default of 50 that NeoForge had written into every server's config file, where it would have stayed after the update and kept the network at 50; under the new name the old line is dropped and a value set on purpose has to be set again. `/kw admin queue limit 0` forgets a limit set in game. `/kw admin queue` names the shown maximum next to the limit. The queue screen names the shown maximum and, once more players are on the network than that, only their number.

## 1.0.0

The release for Season 2. The village comes together: the nine villagers' questlines, the journal as a book, the boss gate, the Kronwerke menu as the switch cabinet and the first round of the performance work, on one branch.

- All nine villagers have their questlines as data (`npc/<kind>/talk.json`, `quests.json`; `npc/village/locks.json`): the sorceress 9 quests (enchantment levels II to VI, Eternal Starlight at the Gatekeeper's trial), the smith 7 (Apotheosis' rarities and gem purities), the huntress 8 (Cataclysm's eyes and summonings, Scylla), the mechanic 10, the scientist 22 (with his research tree as a design, `npc/scientist/research.json`), the clockmaker 23 (day's works, week's works, feast days), the innkeeper 10 (each dish a small lasting strength), the gardener 8 (Mystical Agriculture's tiers, Productive Bees' combs), the cartographer 7 (exploring, travel by the map): 104 quests, 57 locks. `tools/npc/check.py` reads them all without a problem.
- What the machine learned for them. Quests that repeat (`repeat`: daily, weekly or a number of seconds) on the village's calendar (`village.json`, `calendar`: time zone and the hour a day begins), and the conditions `weekday`, `date` and `exists`. The task `catch` (counted by an item that catches, once per animal; `/kwnpc caught`) and the reward `counter`. A boss's death counts for every player who hurt it in the last minute. Locks by the value of a data component, also inside what an item carries (Apotheosis' socketed gems). A talk task is met at a villager that only greets.
- Cosmetics, titles and abilities that lift nothing are features: entries of `locks.json` with `"feature": true`, which give the unlock its name and its sentence and catch nothing (`cosmetic.<name>`, `title.<name>`, `cartographer_map_travel`). What they do is still to be built (docs/VILLAGE.md, "Features that wait for their code").
- An item is named one way everywhere: a task, the condition `has`, a reward and the effect `give` take an id, a `#tag` or an id with components as the game's commands write them (`productivebees:configurable_honeycomb[productivebees:bee_type="productivebees:frosty"]`). `village/ItemSpecs` reads and writes a component's value for all of them and for the locks by component. A keepsake reward keeps its own `name` and `lore` (texts for one player, `%player%` and `%date%` filled in); its glint is the component `minecraft:enchantment_glint_override`.
- The journal is an open book (`client/village/JournalBook`, `JournalPages`, `PageTurn`): a register tab with the face of every villager the player knows, the villager's figure, quests and what it can open for the player on the left page, the chosen quest on the right, a turning page between them. Each villager's `face.png` and `figure.png` are its own files (`tools/npc/export.py` writes them). New on its pages: a task's line that does not fit is broken, not cut (also on the tracker); explored chunks are named by the dimension's short name ("Erkunden: Oberwelt"); an item with components is drawn and named as that stack; a quest that repeats says how it repeats, how often it was done and when a finished one is back (the server works the day out with what the quest requires, so a quest for Mondays says Monday, and tells the game when the clock brings it back); a counter has the quill for its sign. The crowns beside the logo are drawn anew for every size.
- The boss gate (asked by Samuel: the wither must not come into being before the Nether is open). `bosses.gate` in the server's config lists bosses with what they wait for, as `boss=what`: a dimension, whose stage under `dimensions.locked` counts (moving the Nether to another stage moves the wither with it), or a stage like `kronwerke:stage3`. By default `minecraft:wither=minecraft:the_nether`. A changed list counts at once, without a restart; a line that is no such pair, or names no entity of the game, is said in the log and skipped.
- The wither is stopped in its own check of the pattern (`mixin/WitherSummonGateMixin`), after the pattern is found and before the skulls and the soul sand are cleared, so nothing is lost, whoever placed the last skull: a player, a deployer, or a dispenser, which places a wither skeleton skull by itself when it completes the pattern while a hopper fills it from a chest. Locking the skull as an item could not stop that. The players within 32 blocks read over their hotbar: "Der Nether ist noch nicht offen. Der Wither erwacht erst dann." (en_us: "The Nether is not open yet. The Wither awakens only then."). Once the Nether is open, taking one skull off and setting it again builds the wither. The line is white with the names in colour: in the grey of Core's other hints it was hard to read over stone and snow (seen in the first test). The hint at a lit portal ("Das Portal brennt, aber ...") is white for the same reason.
- Every other boss of the list, and a wither that a mod makes by itself, is stopped when it enters the world (`boss/BossGate.onJoin`); what that way used up is gone. In the pack the one such way is Industrial Foregoing's wither builder (stage 3, and it takes a nether star). `/summon` and `/execute summon` pass (`mixin/CommandSummonMixin`), as do bosses loaded with their chunk and bosses that came while they were allowed: those carry the mark `kronwerke_awake`, so a wither may change dimension or come out of a mob jar later.
- `boss/GateRules` reads the list without the game; `GateRulesTest` checks the forms of a line, bad lines, and that the wither follows the Nether when the Nether moves to another stage.
- Seen in the Core-only test network with the test client, on a platform outside the spawn's protection. With the first goal open again (stage 1): the last skull set by hand builds no wither, three skulls and four soul sand stand, the line shows over the hotbar; a dispenser that a hopper filled from a chest sets its skull, builds no wither and keeps its second skull; a spawner of withers is turned away at every try, with the line, and the log hears of it once a minute; `/summon minecraft:wither` from the console makes one, and it carries the mark. After `/kw admin goal complete` and the rite (stage 2): one skull taken off and set again by hand builds the wither, and so does the dispenser with the skull it kept. Then, at stage 2 and without a restart: the Nether moved to stage 3 in the server's config file refuses the wither again (the line in English on an English game), and moved back it is built. Not seen: a deployer, Industrial Foregoing's wither builder, a side world, a boss other than the wither, the full pack.
- `/kw menu` is the switch cabinet of the works (`client/KwHubScreen`, the parts in `client/ui/Works` and `textures/gui/sprites/works`, painted by `tools/ui/worksassets.py`): the name plate with the journal's ice crown and a lever per page (goals as gauges on one pipe with the chosen stage's delivery note, the ranking as punch cards, the options as a switch board, the help as a manual with command tickets), the ways out on the bottom rail. Every Kronwerke screen sits in the cabinet (`client/ui/KwScreen`): admin panel, whitelist, language question, queue, pack update. In the admin panel every button shows its whole word, its question on the second click as well: each is as wide as the longest word it can show.
- The hints over the hotbar are white with the names in colour (a locked item, a recipe held back, the obelisk, the portals, the boss gate): the grey was lost over stone and snow.
- Performance, from profiles of the live main server under test players on 5 and 7 December 2026 (asked by Samuel: 20 TPS with 60 active players, and where the memory goes). Six changes; the first four have a switch in `[performance]` of the server's config, the last two change no behaviour and have none:
  - `structureStartsLoadedOnly`: a check whether a place lies in a structure (structure mobs in natural spawning, the location advancements of every player, mods) reads structure starts only from chunks that are loaded (`perf/StructureStarts`, `mixin/StructureStartLoadedMixin`). Vanilla reads the start chunk from disk on the spot and the server thread waits; with test players flying through new terrain that was 4 percent of the server thread and part of ticks of several seconds (0.1 percent with players who stay in place). The price: at the rim of a large structure whose start chunk is not loaded, the check says "no structure" until it is. World generation is left alone.
  - `trackerRefreshTicks` (10): a moving player asks which entities of the dimension it sees every ten ticks and at once when it enters another chunk section, instead of every tick (`perf/TrackerRefresh`, `mixin/TrackerMoveMixin`). The others still learn where the player is every tick. 5 to 12 percent of the server thread in the profiles.
  - `skipBlendingScan`: world generation no longer asks for every chunk whether a chunk of an old world version lies near it (`mixin/BlendingScanMixin`); in a world made on this version the answer is always no, and asking waited for the disk: 19 percent of the one world generation queue during the pregeneration. Turn it off for a world that was upgraded from an older game version.
  - `veinIndex`: Immersive Engineering checks every new mineral vein against every vein the world has (260 000 on main, 7 percent of the queue). The check sees only the veins near enough to matter (`perf/VeinIndex`, `mixin/IeVeinIndexMixin`).
  - Water and lava read the game rule for forming sources from its value instead of looking it up in the rule map for every flow (`perf/FluidRules`).
  - The entity tick list's spare copy is emptied when the tick is through with it (`mixin/TickListSpareMixin`). Vanilla leaves it filled, so entities removed afterwards stay in memory until the next change made while entities tick, which on a server without players never comes: the last players who left stayed with everything a player holds (in the pack about 9 MB of advancement progress each), and so did every bot of a load test.
- Load test bots confirm chunk batches as a client does (without it the server sent a bot one batch and then nothing, so no load test so far built chunk packets), travellers slower than a block per tick walk on the ground where the mobs are, and bots leave through the disconnect path of a client.
- Seen in the Core-only test server: the six mixins that have their target there are applied and the server runs with test players for some minutes; walkers at ground height moving at the set speed, flyers at their height; chunk packets in the heap in every one of six samples with the new bots and in none with the old ones; after `loadtest stop` and a full collection all 8 bots still in memory with the old and the new bots, held only by the spare copy of the entity tick list (heap dump), and none with the spare copy emptied. The vein index against the full scan outside the game: 200 000 checks, 36 675 overlaps, no difference. Not seen: any of it in the full pack or on a real server, so there is no number yet for what the changes win; the Immersive Engineering mixin has never been applied (its target is not in the test server); the structure check next to the pack's structure mods.
- A light glows with its animation (`client/npc/NpcRenderer`). The renderer read no value of an animation, so the sorceress's crystal stayed as bright in the donut, the sneeze and the greeting as at rest, where the previews show it flare. Now an animation's value `glow` makes the glowing boxes of the figure's lights brighter than full brightness (they are laid over themselves once more, added to what is there, 0.6 of themselves at `glow` 1) and sheds a light round them: a disc 0.55 blocks round, facing the eye, its colour falling off to its rim and covering what is behind it a little, the same sum `tools/npc/fast.py` lays over its pictures. The disc is brought half its size towards the eye so it lies over the figure round the light as it does in the previews.
- A figure can have several lights, each with the colour of its light (`light` in `kit.Figure`: a bone, several, or bone to colour; without a colour the ice blue of the crystal). `model.json` names them under `light` when a figure has any; only the sorceress has one, so hers is the only model file that changed (`"light":{"crystal":[150,225,255]}` at its end). Her light now shines from the middle of its glowing boxes, which for the crystal is where it shone before. Glowing boxes of any bone (the smith's hammer faces and the blade in his tongs, the mechanic's fire door, the scientist's jar and vials, the gardener's flame) were drawn with full light in the game but still shaded on their sides like any other box; they give light now and are drawn at full brightness on every side, as the previews draw them (NeoForge's unlit entity type).
- Upright bones (the sorceress's staff, the smith's sledge and tongs, the innkeeper's tray and spoon, the gardener's bell, the huntress's bow, the clockmaker's key and watch, the mechanic's spanner, the scientist's jar, the cartographer's chart) still stand level in the world as their figure tells, but face the way the body faces instead of the whole figure (`anim.place`, the renderer, `blender_view.py`): when she turns in an idle, the tray turns with her; when she bows, it stays level. Before, a turn of the body left them facing the old way. At rest this turns the props of the four figures whose body stands turned along with the body: the cartographer's chart by 14 degrees, the huntress's bow by -8, the gardener's bell by 6, the smith's sledge and tongs by 4.
- The head's look at a player stays within the neck's reach of the body together with how the head stands in the pose: 60 degrees to either side, 28 up, 22 down. Only the look was limited before, so the cartographer, whose head stands turned 22 degrees, could turn it 82 degrees against her body. An animation that turns the head further on purpose is not pulled back.
- Names come with the figure's files: `lines.json` names the figure per language (`names`, German and English for all nine; `export.py` writes it from the villager's `NAMES`). A game shows the name in its own language (or another of the same tongue, else English) wherever it names the entity, Jade included, and in the speech box, so a new figure or a new name needs no update of any game. The language files have all nine names (`kronwerke.npc.<kind>`) for a game that has not fetched the files yet or files written before they named the figure. What the server says about a figure goes out as the key with the name from the server's files for a game that does not know it.
- Probe: `state` names the entity looked at, as Jade takes the name.
- Seen in the Core-only test network with the test client, all nine figures side by side on a frozen lake in falling snow at noon, the first time all of them were in the game: textures, held things and glowing parts as on their character sheets, from the front and (through a spyglass, beyond the reach of the look) from the side; heads turning to the player, blinking, swaying; the sorceress's idles; the donut with the crystal flaring and its light round it as in the preview; the greeting with its speech box, and its voice recorded from the game's sound output (its loudness curve matches the file's at 0.96, 0.6 seconds after the command); a test movement of the body turning 40 degrees either way and bowing 25, with trays, bells and bows turning with the bodies and staying level; the cartographer's head stopping at 60 degrees with the player at her side; the names in English from the files, a name changed in the server's files shown after `/kwnpc reload`, and the language file's name for files without names. Not seen: a German game (the test client has no language files of the game; the choice of the language was checked on the built class), a shader pack, the full pack.
- Villagers say short lines over what they do. Besides its scripted lines (a recording with a movement of its own, like the sorceress's greeting) a figure has phrases for the moments of a conversation: approach, greet, give, done, refuse, farewell, and a first meeting for the eight without a greeting (`tools/npc/villagers/<kind>/phrases.json`, checked by `tools/npc/phrases.py`; written for all nine and recorded for all 215; the innkeeper's `give_3` reads "bevor es" as it is spoken, not "bevor's" as first written). Once a phrase is recorded, `tools/npc/export.py` writes it into `lines.json` without an animation but with the mouth to lay over the face, its text per language of the game (`texts`: `de_de`, `en_us`), its moment and its length, and its voice to `voice/<id>.ogg`; nothing else of a figure changes. A text changed after its recording is refused until it is recorded again.
- Such a line goes on a channel of its own beside the act (`NpcEntity.say`; `act("line:<name>")` and a click hand a line without a movement there), so the figure goes on with its idle or gesture while its mouth follows the line (`NpcRenderer`). The server reads how long such a line takes from `lines.json` (`NpcActs.saidTicks`), so a click does not start it again while it runs.
- The speech box shows a line in the game's language: in that language, else in another of the same tongue, else in English, else the recorded text (`client/npc/NpcText`). A text other than the recorded one comes up word by word evenly over the time the voice speaks, and where the file gives no pages the box cuts its own to fit.
- Seen: the unit tests (`NpcLinesTest`: the sorceress's greeting as exported reads as before; a phrase as `export.py` writes it, with its mouth, its texts and their fallbacks; a line written wrong is left out alone; the timing of a text in another language and the cutting into pages) and the build; `export.py` writes every file of all nine figures byte for byte as before; in a copy with stand-in recordings for two of the mechanic's phrases only his `lines.json` changed and the two voices were added, mono Ogg Vorbis, and a second run changed nothing. With the recordings in, `export.py` changed each figure's `lines.json`, added its voices under `voice/` and left every other file byte for byte as it was; each voice is as long as its line says and each line has a time for every word of its text. Not seen: any of it in the game, as no game was run. Nobody has listened to the recordings yet: each was only compared with its text by a transcript, which tells the words and not how they sound.
- A conversation plays the villager's gestures and recorded phrases at its moments (`village/Talks`, `NpcEntity.moment`): greet when a known player opens it, give for a quest taken, done for one finished, refuse when a quest cannot be taken or finished or nothing could be handed in, farewell when it ends or the player walks away, and approach when somebody comes up to the villager. The phrase is said over the gesture with its voice and mouth; the talking player's box shows it in a line above the node's text. A node with a line of its own says that instead; a node's movement gives way to the moment's gesture where the figure has one. At a first meeting the recorded greeting is said in place of the first node's words (docs/VILLAGE.md). A node whose line is a phrase is said on the phrase's channel, and the box follows its words.
- A villager's name has one source, `names` in its `lines.json`: the conversation, the journal, the locks' "learn this from" and the speech box read it from there; `talk.json` names no villager any more, and the checker says so if one does. The scientist is "Forscher" in German there too.

## 0.43.0

- Nothing of a villager is part of the mod any more (asked by Samuel on 04.12.2026: the villagers will be worked on for a long time, and nobody is to update a game for it; a figure in the jar meant a mod update with a start of the game for every change). The mod is the machine: figure, movement, speech box, voice. What a villager is made of lies in the server's folder under `kronwerke/npc/<kind>/` (`model.json`, `texture.png`, `anim/<name>.json`, `lines.json`, `acts.json`, `voice/<line>.ogg`), and the games fetch it from the server they play on (`npc/NpcStore`, `client/npc/NpcFiles`): a joining game is told every file's path, hash and size, keeps what it once got in `kronwerke/cache/npc` under the hash, asks for what it lacks and gets it in pieces of 32 KiB, at most 256 KiB a tick. A figure shows when its model and texture have come; a line whose voice has not come yet is read and not heard.
- `/kwnpc reload` reads the folder again and tells every game in the world, which fetches what changed while it plays. `/kwnpc pull <set>` fetches a zip (setting `npc.source`, by default the release `<set>` of this repository) and puts its content in the folder's place. A tag `npc-<n>` makes such a release from `npc/` (workflow `npc`, marked as a pre-release so the mod's newest release stays the newest).
- The sorceress moved from the mod's resources to `npc/sorceress/`; `tools/npc/export.py` writes there. Her texture is no file of a resource pack any more but one the game is handed (`NpcAssets`), and her voice plays from the fetched file (`client/npc/NpcVoice`, a sound that says itself that it is streamed and hands the game the file).
- Seen in the local test network with the test client: 17 files (289 KiB) fetched in one second on the first join, none on the second; the figure drawn, the greeting's box shown; the voice recorded from the game's sound output and laid over the file (the two loudness curves match, it sets in 0.49 s after the command); a texture changed in the server's folder and `/kwnpc reload` shows on the figure 0.2 s later in the game that is in; `/kwnpc pull` from a local stand-in, twice with a changed line, and a set that does not exist (answer with the reason, nothing changed). Not seen: the real server, a slow connection, many players fetching at once.

## 0.42.0

- The pack updates in the open game where it can (asked by Samuel on 04.12.2026: a start of the pack takes close to two minutes on his laptop, measured from his logs, and the switch that could shorten it stays off; so an update should not cost a start where it need not). Most of what changes between two pack versions is no mod file. For such an update the game asks the pack's sync to go to the server's version with a list of what may change while the game runs (`client/LiveUpdate`): the pack's version file, what only a server reads (`kubejs/data/`, `kubejs/server_scripts/`, `config/ftbquests/`, `config/servercore/`, `journeymap/server/`, `config/defaultoptions/`), Core's own settings, `kubejs/assets/` and `kubejs/client_scripts/` (the game then loads its pictures and texts again) and `config/fancymenu/` (FancyMenu reads its menus again). Anything else, every mod file and every other setting file first of all, needs a start as before: the sync touches nothing then, and the game asks whether to close.
- At the server's door: a game that is turned away for its pack no longer shows the sentence and leaves the player with it. The server names its version in its question, the game brings the pack there and joins again by itself (`client/PackUpdate`, `client/PackUpdateScreen`, `mixin/ConnectMemoMixin` remembers where it was going), or asks whether to close when the update needs a start. On the title screen the update button says "(no restart)" when the way is open and does the same.
- The sync has two new modes for that, `--plan` and `--live`, with `--allow` and `--to` (updater 1.1.0). A game only calls a sync that knows them: the first one would have taken the extra words for nothing and synced everything into the running game.
- Seen in the menu test client against a stand-in for status page and releases, with a server of the local test network on the newer pack: the button's two labels; a live update from the title (six files, menus and texts new on the screen, about five seconds); turned away at the door, updated and joined again eleven seconds after the first try; the same with a status page that still named the old version; an update with a mod file, at the door, ends in the question and changes nothing. Not seen: the full pack (its reload of pictures and texts will take much longer than the test client's two seconds), Windows, any launcher.

## 0.41.4

- The pause menu slides in and out (asked by Samuel on 04.12.2026). With the column on the right it comes in over the right edge, with the column in the middle from above, in a quarter of a second and from wholly outside the screen; the darkening and the blur behind it grow with it. Going back to the game with Escape or "Back to Game" sends it out the way it came, which takes 140 milliseconds the game would not have given it: that one close is held back (`mixin/PauseSlideMixin`) and done when the menu is out. Every other way out (a button that opens another screen, a pack button that closes the menu to open the quest book or the map, the game itself) is as fast as before, and coming back from the options the menu is simply there. Everything the menu is drawn with moves together, the game's buttons and the pack's layout over them (`client/PauseSlide`); the server can turn it off with `pauseslide` in `client.off`.
- Seen in the menu test client with both layouts, slowed down twelve times because the test machine draws three pictures a second with the blur: in and out by Escape and by "Back to Game", the quest book button closing at once, back from the options without a slide, the menu's size unchanged. One thing found on the way: ending the slide inside the menu's own drawing made FancyMenu show its editor's menu bar for one picture, so it ends before a picture is drawn.

## 0.41.3

- The nothing behind the world's edge has a voice: a tone that sinks for ever (seven voices an octave apart that slide down and trade places, so it never arrives), louder and lower the deeper a player walks in, and a short fall onto one point with a soft thump when the world gives the player back. Both are written in `tools/sounds/synth.py` (`edge_void`, `edge_back`) and are the client's own sounds, no registered sound events. They go with the switch `edge.trip`. Recorded from the test client's sound output during a walk in: the voice grows with the way, the return sound sits where the player comes back, then silence. Nobody has heard them yet.

## 0.41.2

- Switches a server holds for its players' games (asked by Samuel on 03.12.2026: as much as possible is set on the server, so an emergency needs a server setting and not a new pack on every computer). `client.off` in the server's config (or `kronwerke/overrides.properties`) names what the games are to leave off: `edge.picture`, `edge.trip`, `winter`, `tab`, `goalbar`, `obelisk.effects`, `lockhints`, `loadpictures`, `pausesize` (`net/Switches`). Every player is told on joining and everybody again when the list changes, without a restart. Turning a thing off takes no rule away: without the edge's picture the world still ends there and still gives back who walks out, without the tab list's drawing the game's own list shows. Seen in the Core-only test network with a player on: the nothing behind the edge and the winter's grey sky went when the server's list named them and came back when it no longer did; a name that is no switch is said in the log.

## 0.41.1

- The camera client waits longer between its tries to come back while the server keeps refusing it (30 seconds, doubling up to ten minutes), and stops for good when the server does not take its sign in: in November a camera whose sign in had run out knocked every 30 seconds for two weeks and left 123 errors in the server's log. Built, not run against a refusing server.
- The pause menu keeps its size also when FancyMenu builds the screen again (`PauseScaleWindowMixin` on the window's own size calculation): the pack's new button that moves the menu to the middle brought it back at half its size until it was opened again. Seen in the menu test client: moved to the middle and back, the size stayed, and the options opened from it came at the player's own size.
- The title screen's update button stands left of the pack's join button. At the top right it lay over the logo.
- The quiet list is set up before any mod is built, from Core's mixin plugin (`mixin/CorePlugin`), because some of what it keeps quiet is written that early. Two more rules of Core's own: the error about `Button$OnPress` at every server start (Cable Tiers lists a mixin for a client screen's button for both sides; a server skips it) and Power Grid's "Native backend failed" (its Java solver takes over). The console of a server with the whole pack was read from the first line to "Done" for this, not only the log files: Almost Unified writes its errors to the console and to a log of its own, so they never stood in `latest.log` (they are fixed in the pack).
- With an edge set, a server checks at its start that the three classes the edge is built into were changed (`worldgen/EdgeHook`), and says so as an error if another mod stood in the way.
- The edge of the world, three things more. Chunks outside it are neither read from the world's files nor written to them (`EdgeStoreMixin`): ground that was generated out there before the edge was set, and the half made neighbours of the last chunks, are never shown, and the empty chunks never replace what the disk has, so an edge that is moved outwards later finds the world as it was generated. Animals and monsters that end up past the edge are set back onto the last ground of the world once a second (what flies keeps its height), so nobody loses a horse to it; things fall as into any void. And nothing hurts a player who is out there. Seen in the Core-only test network: with the edge moved two chunks inwards the stored ground behind it was gone in the game and unchanged on the disk afterwards; a cow and a bat came back, an item fell; `damage` on a held player was refused.
- The winter of the season (asked by Samuel on 03.12.2026), set on the server and only drawn: in a square around the spawn it always snows, whatever the weather is, and everywhere else rain falls as snow; biomes without rain stay dry. Nothing of it touches the world: no snow is laid and no water freezes because of it. `winter/Winter` reads the settings (`winter.enabled`, `zone` as x,z,size, `snowfall`, `rainAsSnow`, `fullUntil`, `fadeDays` in the config) and the calendar: after the last day of full winter the snowfall thins out over the fade days and rain turns to snow only in ever colder biomes. The clients are told when they join and when the day changes it (`client/WinterFx`; `WinterRainMixin` on the rain level the picture is drawn with, `WinterBiomeMixin` on which kind of weather a biome shows, both for the drawing thread only). Seen in the Core-only test network: snowfall at the spawn in clear weather, snow instead of rain over a forest outside the square, nothing in clear weather there.
- A quiet list for the server's console (asked by Samuel on 03.12.2026: not one error in the console unless something really goes wrong). `logging/Quiet` drops lines of WARN and above that match a rule, on dedicated servers only. Rules are Core's own short list, each with its reason (the first: Iron's Lib's failed fetch of its supporters' list), and the lines of `kronwerke/quiet.txt` in the server's folder (`text` or `logger part | text`, read again when the file changes). Every rule counts what it kept quiet, and the counts are logged when the server stops.

## 0.41.0

- The pack updates itself (asked by Samuel on 03.12.2026: the next pack version is the last one installed by hand). The work is done by two small jars of their own (`updater/`): the starter lies in `mods/`, is loaded by NeoForge as an early service before the mods are found, and starts the sync as a process of its own; the sync (`kronwerke/updater/sync.jar`, a file of the pack, so it updates itself) asks the server's status page which pack the server runs and brings the game folder to that version's list of files: what the list no longer names is deleted, what is new or changed is fetched, checked against its hash and put in place, and nothing is touched before everything is fetched. A setting the pack did not change stays as the player has it. Without a network or an answer the game starts as it is.
- Nobody joins with another pack version than the server's (`pack/PackGate`): while a connection is being set up the server asks the game for its pack version (`kronwerke/pack.json`, written by the pack's build) and ends the connection with a plain sentence if it is not its own. A game too old to answer is told to install the pack again. A server without the file asks nothing.
- The title screen offers the update when the server runs another pack than the open game (`client/PackUpdate`): the button closes the game, the next start syncs.
- Seen in the local test network: the sync against a stand-in for server and release (deleted, fetched, a missing mod fetched again, a changed setting kept, its own jar swapped at the next start); the starter in a real client start, the sync finished before the first mod was found; a game with pack 0.9.9 turned away by a server with 1.0.0 with the sentence on its screen, the same game with 1.0.0 let in; the button on the title screen. Not seen: any of it in the Modrinth App, the CurseForge App or Prism, or on Windows.
- The sorceress does things by herself (03.12.2026, asked by Samuel: many idle animations, magic and funny ones, the donut from a portal for certain). The server chooses, so everybody near sees the same (`npc/NpcEntity.tick`, `NpcActs`): only while a player is within 32 blocks, a small moment every 8 to 20 seconds after the last, a big number every two to four minutes and only if somebody stands within 12 blocks, never the same twice in a row, chosen by weight. What she may do and how long everything takes is `assets/kronwerke/npc/<kind>/acts.json`, written by `export.py` and read by the server from the mod's own file.
- The first ten: the donut from a hole in the air (big: she looks whether anyone watches, opens the hole, rummages in it up to the elbow, pulls out a donut and eats it in three bites), looking round, straightening the hat, warming her hand with her breath, a yawn, a snowflake on the tongue, a stretch, humming, a sneeze that sets the crystal off, and blowing the fallen tip of her hat back up (`tools/npc/idles.py`).
- Props: a box can belong to a group and is then drawn only while an animation names it, as the eyes and mouths already were (the hole, its inner whirl, the donut whole and bitten twice). Three more mouths (chewing to either side, a smile).
- A bone can be drawn larger or smaller along its own axes (`sizes` of an animation; `Tracks.size`): the hole pops open and shut, and her forearm shortens while it is "inside", so nothing sticks out behind the hole from any side.
- One animation gives way to another without a jump: the renderer eases from the pose it drew last into the new animation over 0.3 seconds. A right click in the middle of something she does by herself starts her line; a line that runs is not started again by further clicks.
- `tools/npc`: `anim.reach` works out the arm's angles that bring a hand to a place (the hole, the mouth, the hat's brim); `fast.py --anim NAME --sheet` draws a movement as a sheet of moments, `--anim A+B --clip` as a clip; a bone a movement leaves alone stands in the previews as at rest, as in the game.
- Seen in the local test client: the donut from the hole in six moments as in the preview, and a small moment starting by itself.- The world gets an edge (03.12.2026, asked by Samuel: no vanilla border; from one block to the next the world stops existing, the normal side stays untouched, and one can look into what lies beyond). First part, the cut and the void: `worldgen/WorldEdge` holds the box of the overworld (for now from `-Dkronwerke.edge=minX,minZ,maxX,maxZ` on both sides, snapped to chunk borders). Chunks outside are generated empty (`EdgeGenMixin` passes over structures, ground, surface, caves, plants and animals there), and nothing built in the last chunk reaches across (`EdgeRegionMixin`), so the world ends in a clean cut with its inside open. Chunks that existed before the edge was set are not emptied.
- What lies beyond is drawn by the client (`client/EdgeFx`, `shaders/core/void`): with the eye in the world a wall on the planes of the edge, at its true depth and seen as far as the world is; with the eye outside all around, so the world lies in it like an island. The picture is worked out per pixel: a space folded into itself with square stars, and blocks of the game with their real textures (one of them the missing texture) hanging in it singly, in rows that never end and step along, as plates the size of a chunk and eight times too big. Not built yet: holding whoever walks in, the trip, the return to the spawn, the edge as a setting of the server, a calm version.
- Probe: `reload` reads the resource packs again, as F3+T does.
- Places and invitations survive a new world (03.12.2026: the main world was replaced and every streamer's list of invited players was empty for hours; Samuel: never again). `slot/SlotData` writes a copy outside the world with every save, `kronwerke/slots.dat` in the server's folder, and a world that has no slot data yet starts from it. Dedicated servers only. A world that brings its own file (a restored backup) keeps its own.
- The edge of the world, second part: walking in. `edge/EdgeWatch` (server) takes the weight off whoever is past the edge, holds them within three blocks of it at the height they came with (also off wings, boats and mounts, and against vanilla's "floating too long"), and sets them down at the spawn when their depth reaches 40 or after two minutes. The depth is counted by the client from the keys held (`client/EdgeTrip`) while the body stays: the camera leaves the body and moves out 3.5 blocks for each block of depth (`EdgeCameraMixin`), so the world really falls back and the blocks of the void really pass; the view widens, sways and turns over at last, and `shaders/post/trip` winds the picture, tears bands of it sideways and takes the colours apart. Walking back counts the depth down. The return is a flash in which the picture falls into one point and opens again. Spectators pass freely. With "fewer flashes" in the client's settings the turning, tearing and most of the flash are left out.
- The edge is a setting of the server now: `world.edge` in the config (`minX,minZ,maxX,maxZ`; `-Dkronwerke.edge` still wins on test set-ups), told to every client that joins. Nothing about it is installed on a player's side.
- Seen in the Core-only test network (creative player walked in, trip, return to the spawn; a clip of it made at 2 ticks a second). Not seen: in the full pack, with a shader pack, on a real graphics card, with two players watching each other, in survival on a server without flight allowed beyond the kick check.
## 0.40.4

- The server's log is no longer flooded when somebody boosts with a Soul Elytra worn in the elytra slot (03.12.2026, Samuel: errors flooding the console; each was two screens of trace). Elytra Slot 9.0.2, the last version for 1.21.1, reads the cooldown as a plain number on Deeper and Darker's config class; Deeper and Darker 1.4.1 keeps it as a config value on the config's instance, so the server threw `NoSuchFieldError` on every boost and the boost did nothing. `SoulElytraCooldownMixin` sends Elytra Slot's three reads to `compat/SoulElytra`, which reads the value where it is now (600 ticks if it cannot).
- Born in Chaos no longer tells players "You feel like something is chasing you..." and no longer plays the distant roar with it (asked by Samuel; the mod that does this, "I Do Not Feel Like Something Is Chasing Me", exists for Forge 1.20.1 only). `StalkerQuietMixin` leaves both out of the mod's procedure; the stalker itself and the warning before the minibosses stay.
- For a test server: `-Dkronwerke.touch=<class,class>` loads the named classes when the server has started, so that a mixin into a class that is otherwise loaded late can be looked at in the exported classes.

## 0.40.3

- The biomes of a world no longer depend on the order in which the mods happened to set up (03.12.2026: Samuel had the main world made again with the same seed and stood in a different world; the hills were the same, the biomes were not). TerraBlender gives every region a place in the order of its registration, the place decides where the region's biomes lie, and the mods register side by side. The logs of main show it: the start of 13:36 had `biomesoplenty:overworld_primary`, `_secondary`, `_rare` on the places 1 to 3 and `ars_nouveau:overworld` on 4, every start from 14:04 on had Ars Nouveau on 1 and Biomes O' Plenty on 2 to 4. Until now any restart could change the biomes of chunks made after it.
- `worldgen/RegionOrder` puts the regions into one fixed order when a server is about to start, before TerraBlender reads them: the order of the start of 13:36 (the world Samuel chose the spawn in), regions it does not name after them by name. The order is written to the log, with the order the regions came in when it differed.

## 0.40.2

- Tab list: the world's picture behind one's own name was missing in the whole pack (03.12.2026, seen by Samuel and then with the test player on the real server; never in the Core-only client). ImmediatelyFast batches the interface's drawing and draws filled rectangles after the sprites of the interface's sheet, so the highlight of the own row lay over the picture. The highlight is a sprite of the same sheet now (`tab_self`), and a row's contents are drawn a step in front of it.
- A villager is named by its kind where the game names an entity (Jade showed `entity.kronwerke.npc`): `kronwerke.npc.<kind>`, and the type itself has a name.

## 0.40.1

- The pause menu keeps its size (03.12.2026, asked by Samuel: with a small interface the menu's column was far too small, everything else may shrink). While it is open the interface is drawn at the largest size that fits the window, the size the option's "Auto" gives; the screens it opens and the game itself follow the player's choice again (`client/PauseScale`, `PauseScaleMixin` for a window resized meanwhile). The pack ships interface size 2, so this is what every new player saw.

## 0.40.0

- The villagers of the spawn, first piece: one entity type `kronwerke:npc` whose kind names the figure (`npc/NpcEntity`), drawn by Core itself from a model of bones and boxes (`client/npc/NpcRenderer`, `NpcAssets`). A figure stands where it is put, cannot be hurt or pushed, looks at whoever stands near, blinks, sways and breathes, and plays what the server names: `line:<name>` (a spoken line with its movement) or `anim:<name>`. Everybody near sees and hears the same.
- A spoken line: the voice comes from where the figure stands (sound category Voice), and a box at the foot of the screen shows who speaks and the line word by word as it is said (`client/npc/NpcSpeech`).
- The first figure is the sorceress (`assets/kronwerke/npc/sorceress`): model, texture, a rest pose, a greeting of twelve seconds with its line and voice. Right click plays the greeting.
- `/kwnpc spawn <kind>`, `/kwnpc act <line:name|anim:name>`, `/kwnpc remove` (permission 2).
- `tools/npc`: the figure as data (`figure.py`), movement as keys per bone (`anim.py`, `greeting.py`), a drawer that shows a figure the way the game does and renders clips with speech box and sound (`fast.py`, `compose.py`), a Blender view of the same model (`blender_view.py`), and `export.py`, which writes model, sampled animations, lines and voice into the resources. Preview and game add up a bone's turn the same way, so they stand the same.
- Seen in the local test client: the figure at rest, the look at the player, the greeting with the speech box. Not heard: the voice (the test client has no sound device).

## 0.39.45

- `/kwseeds map <seed> <x> <z> [half] [step]` writes the generator's own ground heights and the biomes of the square around a place to `kronwerke/seedscan/map-<seed>.txt`, so a candidate for the spawn can be drawn as a map before any world is generated. Same gate as the scan (`-Dkronwerke.seedscan=true`).

## 0.39.44

- A tool to find a place for the spawn (03.12.2026, Samuel wants a plateau of about 200 by 200 blocks): `/kwseeds <first> <count> [radius] [threads]` (`probe/SeedScan`), only on a server started with `-Dkronwerke.seedscan=true`. It looks through seeds without generating a world: it reads the ground's height off the terrain's shape (`initial_density_without_jaggedness`, halved down in nine steps, 0.3 ms a point against 13 to 17 ms for the generator's own column on the local machine), coarsely over the search area and finely where that is level and high, and has the generator confirm a hit on 25 points. Hits go to `kronwerke/seedscan/<first>-<count>.csv`. `/kwseeds check <seed>` compares the quick height with the generator's.
  - Measured on the full-pack test server, two threads: about 200 seeds a minute for one square kilometre around the origin each; 3 plateaus in 1000 seeds. The quick height is a steady 8 to 12 blocks lower than the generator's on level land and far off on rugged land, which is why the generator confirms.

## 0.39.43

- The tab list is drawn by Core (02.12.2026, asked by Samuel: redraw it, not too loud, the logo with the partner's on top, the ranks in the order owner, partner, omi, twitch, member, players of all servers mixed, no ping, a small picture of the world each player is in). Not released: Samuel looks at pictures first.
  - Client (`client/TabOverlay`): a panel in the look of Core's windows. Head: the logo's lettering, an x, Tavuru's lettering (`textures/gui/brand/tavuru*.png`), below it the config's tab line. The players in columns by rank, then name: head, badge, name in the rank's colour (dark chat colours lifted so they read on the panel), and at the right the world as a small planet (`sprites/world_*.png`: overworld, mining, nether, end, aether, other). The own row is marked. Foot: the running goal with a bar in its stage's colour, how many are online and in which world, TPS, tick time and the own ping. It picks the roomiest arrangement that fits above the hearts, then one down to the hotbar with a smaller head and foot, and only then shrinks as a whole. It replaces the game's list (`RenderGuiLayerEvent.Pre`) on a server that sends the data; while a scoreboard uses the list, the game draws its own. While it is open the boss bars are not drawn.
  - Server (`tab/TabList`, `net/TabPayloads`): every player's rank, world and place in the order goes to the clients when it changes (`tab_players`), the lines around the list every two seconds (`tab_info`). The player list between the servers carries the dimension. The teams, the header and the footer stay as they were, for name tags, chat and the game's own list.
- The goal's boss bar is a picture (`client/GoalBar`, `textures/gui/hud/goalbar.png`, asked by Samuel with the Enhanced Boss Bars pack as the model). Second design (03.12.2026; the first, an ice crown on a light steel bar with a shield for the per cent, looked odd to him and was too large): dark forged iron with two things that shine on it, ice and gold. In the middle a gold crown with points of ice in front of a dark wheel, three stones on its band, an iron plate below and a stone hanging from it; at the ends wings, a forged bone with blades of ice that are deep blue at the root and white at the tip; crystals on the bar that rise towards the crown, icicles of every length below. The bar fills in the colour of the goal's stage (purple while it waits for its event), a light runs over the filling, the ice glints now and then. Below it the stage, the goal's name and the state: "Stufe 1: Das Fundament des Kronwerks  74%" (`kronwerke.goal.stage`).
  - The picture is 300 by 58 pixels and drawn at half the interface's size, on whole screen pixels (one of its pixels is one screen pixel at interface size 2, two at sizes 3 and 4): the detail of a large picture in about the room of an ordinary boss bar, 150 to 200 interface pixels wide.
  - Every pixel stands in `tools/textures/hud.py` as a map of characters with one palette (iron, ice, gold); nothing is computed there.
  - A bar is taken for the goal's by its name being a goal title's translation key (`CustomizeGuiOverlayEvent.BossEventProgress`); other boss bars are untouched.
- The boss bar worked out further and without words (03.12.2026, Samuel: the text belongs in the tab list only, and the design should be better): the picture is 320 by 60 now. The wings have three layers of blades, a joint and a claw on the bone and a gold ring at the root; the crown has seven points of ice, a rim of pearls, an engraved lattice, stones in gold settings, gold leaves between the points, a gold edge on the plate and a gold cap on the hanging stone; the bar is forged in plates with seams, rivets and slots and has a gold mark at a quarter and three quarters; the crystals stand in clusters that grow towards the crown, the icicles in two rows. Nothing is written under the bar any more; "Stufe n:", the name and the per cent stand in the tab list.
- The tab list after Samuel's second round (03.12.2026): the config's tab line is gone from Core's list; the head's corners hold the server's ticks per second (left) and the logo of Elchi Studios with its name in small print (right, `textures/gui/brand/elchi*.png`, from the press page of elchi.dev); the line with tick time, ping and `/kw` is gone; who is in which world stands right under the players, the goal with "Stufe n:" and its bar below that.
- Seen in the test client against the local network with 40 and 60 test players at interface sizes 2, 3 and 4 on 1920x1080. Not seen: with the whole pack, with real skins, a goal that waits for its event, the list on a side world.
- Test tools for the tab list, none of them active on a real server or client (02.12.2026, before the tab list is redesigned):
  - `/kwfake <count> [elsewhere]` and `/kwfake clear` (`probe/FakePlayers`) fill the tab list with test players of every rank and tag, some of them as if they were on the other servers. Only on a server started with `-Dkronwerke.fake=true`. Those here reach the client the way a real player does (an entry and the name on its rank's team, `TabList.teamFor`), those elsewhere through the path of the players another server reports (`NetworkSync.fakePlayers`).
  - The probe has `scale <n>` for the interface size.
  - A test client (`-Dkronwerke.probe=true`) draws heads in the tab list on a server that does not check accounts (`TabHeadsProbeMixin`), as the real server does.

## 0.39.42

- The server list shows the logo (24.11.2026, asked by Samuel with the new logo: "replace the text part with our logo, not only the server icon"). A server can only send text and a 64 pixel icon, so the two halves are:
  - Server (`status/StatusBrand`, `ServerStatusBrandMixin`): every server of the network answers a status ping with the crown of the logo as its icon and with the name in the logo's colours as the first line: gold for KRON, ice blue for WERKE, one colour per letter, then `Season 2`. The second line says when the season starts. `status.brand`, `status.tag` and `status.line` in `kronwerke-common.toml` turn it off or change the words; no `server-icon.png` and no `motd` line has to be kept in step on four servers.
  - Client (`client/ServerListBrand`, `ServerListBrandMixin`): an entry whose text begins with the name is drawn with the logo's lettering as a picture where the entry's name and that first line stood, the tag beside it, the second line below. A client without Core, and a server list on the web, shows the coloured text.
- The join screen and the header of Core's windows carry the logo's lettering in place of the pixel name (`client/ui/Brand`; `textures/gui/brand/wordmark.png` and a half size copy, drawn with smoothing). The pixel logo files are gone and the art scripts no longer write them.
- A server without FTB Quests starts again. Since 0.39.40 the command class named FTB Quests' classes itself, so a server that does not have the mod (the test network) stopped while registering commands. The quest progress lives in a class of its own that is only loaded when both FTB mods are there.
- Seen in the test client against the local network: the server list entry with icon, lettering, tag and second line; the join screen; the header of `/kw`. Not seen: any of it with the whole pack.

## 0.39.41

- The Chaos Guardian grows with the group and gets his hint (20.11.2026). The boss list named `draconicevolution:chaos_guardian`, an id Draconic Evolution never had; the entity is `draconicevolution:draconic_guardian`. So the last boss of the season was the only one that did not scale, and the note a player hears on coming close never fired. The default list has the right id, and a config that still carries the old one is read as the right one, so no server config has to be edited.
- The hint itself was wrong about the crystals: their shields cannot be shot or beaten down. The Guardian's own attack has to hit a crystal, then its shield is unstable for ten seconds. Lines 1 and 2 say that now, in both languages.
- Test client only (`-Dkronwerke.probe=true`): two new probe lines for pictures the website uses. `icons LIST [size] [dir]` draws every item id of a list as an inventory does and writes one PNG each; `entities LIST [size] [dir]` does the same for mobs (in a world; lines are `name entity_id [yaw] [tilt] [snbt]`). Both draw once on black and once on white and work out colour and transparency from the two pictures, so the cut-outs have true alpha and no halo. An item whose renderer throws is left out and listed in `failed.txt`, the rest of its batch is drawn again. No change for players or servers.

## 0.39.40

- `kw admin quests <uuid> json` answers the quest progress of the player's FTB team for the website's quest book (20.11.2026): the ids of done and started quests, as FTB Quests writes them, with the team's name and size. The bot asks it for a signed in visitor (kronwerke.com/anmelden) and the book marks those quests.

## 0.39.39

- Refined Storage across the network's servers (16.11.2026, asked by Samuel). Its disks keep their contents in one world's storage repository and the item only carries a uuid, so on another server a disk was empty. Now every disk a travelling player has with them (inventory, ender chest, Curios, backpacks, a disk drive carried with Carry On) takes its repository entry along, like backpacks, and so does a disk thrown through a portal (`share/rs/RsDisks`, `portal/Compat`). Seen with three local servers: a 1k disk with 37 diamonds and 20 iron taken out of a drive in the main world, carried to the Nether server ("Refined Storage: 1 disks came with their contents"), put into a drive there, and the grid shows both.
- A Network Transmitter on another server links to a Network Receiver in the main world, the way AE2's quantum bridge does (`share/rs/RsBridgeLayer`, `RsRemote`, `RsEscrow`). A card bound to a receiver in the main world remembers that (`RsCardMixin`); a transmitter with such a card mounts the main world's network as one storage of its own network and shows "Linked to" the main world instead of an error (`RsTransmitterMixin`). Taking something fetches it first (the first click of a kind waits a moment, a stack is fetched ahead after that); what goes in is sent over and held until the main world has it. The receiver's chunk has to be loaded. Seen with three local servers: the Nether grid lists the main world's diamonds and iron, two clicks take 37 diamonds, putting them back lands them in the main world ("37 taken out, 37 put in"), and the transmitter reads "Linked to Hauptwelt". `/kw share` tells how each link stands.
- Refined Storage blocks set by a command (`/setblock`) do not join an existing network until it is rebuilt; that is Refined Storage itself, placed by hand they join at once.

## 0.39.38

- EMI really keeps its lists across a move (15.11.2026). 0.39.37 skipped EMI's clearing at the logout, but on a move EMI does not clear at all (it does that when the game goes back to the menu); it simply reloads when the new server's tags and recipes arrive, and that went through: seen with the test player on the way from main to the farm world, EMI started to build its lists again. Now that reload is left out when the arrival is a move, EMI's lists are whole and the new server has the same recipes within a handful (`client/EmiKeep`).
- Seen with 0.39.37 and the whole pack on the server: "Stage locks in EMI: 8901 of 42686 stacks hidden, next stage kronwerke:stage2" at the login, 157 pages in EMI instead of 198, and with the bypass on "0 of 42686 stacks hidden" at once, without a reload. No error from Chipped's workbench recipes any more (0 in the log, more than 170 before).

## 0.39.37

- The stage locks work in EMI (15.11.2026, decided by Samuel after the measurement in pack 0.24.48: with EMI next to JEI the wait after the login is 13 to 14 seconds instead of 28 to 29). JEI stays underneath, because 73 mods of the pack only have a JEI plugin, but it shows no list of its own then. `compat/EmiLocks` cuts EMI's shown list the way JEI's was cut: items of the next stage stay, veiled as "???", items of later stages are out, and so are locked fluids and chemicals; recipes are not touched. EMI derives the list it shows from the whole one in a tenth of a second (`bakeFiltered`), the cut hangs on the end of that (`EmiStackListMixin`), and when a stage opens the list is derived again, nothing reloads. What Chapters would hide in JEI's own list is left out with EMI (`JeiBatch`): EMI's JEI layer throws every stack JEI calls invisible out of EMI's list for good. Seen in the small client (Chapters, JEI, EMI, AE2): with stage 2 the log says "28 of 2705 stacks hidden, next stage kronwerke:stage3" and stage 3 items are veiled in the list; `chapters add` of stage 3 gives "0 of 2705 stacks hidden, next stage kronwerke:stage4" at once, without a reload, on the same page. Not seen with the whole pack.
- EMI keeps its lists across a move between the network's servers (`client/EmiKeep`, `EmiKeepMixin`), like JEI: it would forget everything at the logout and work for 38 seconds in the background at every arrival. Kept when the new server's recipe count is the same within a handful. Not seen yet, it needs two servers.
- EMI shows the recipes of Chipped's workbenches (`JemiSlotPositionMixin`). EMI 1.1.24's stand-in for JEI's slot builder lacks one method of JEI's interface (a slot placed inside an area by alignment); every recipe of a JEI plugin that calls it was dropped with an AbstractMethodError, more than 170 in the log at each start. The mixin adds the method. Not seen yet, the small client has no Chipped.
- Plain anvils work with Easy Anvils (15.11.2026, `compat/AnvilSwap`). The mod puts its own block in place of an anvil a player sets or a new chunk brings, and refuses every other one ("Unable to open. Break and replace to use."): one set by a command, a schematic or a structure placed later. Now a right click on such an anvil turns it into the mod's block, facing kept, and that block answers the click. Visual Workbench does the same for crafting tables by itself. Seen in the small client: a damaged anvil set by `/setblock` opens the mod's window at the first click, is `easyanvils:minecraft/damaged_anvil[facing=east]` afterwards, and a sword takes Sharpness V from a book in it, with Apotheosis installed. Not seen on the server.

## 0.39.36

- House rules, decided by Samuel on 15.11.2026 (`world/HouseRules`, settings under `rules`). The night is skipped when a quarter of the players in a world sleep (`rules.sleepPercent` 25, the game rule `playersSleepingPercentage`). No phantoms (`rules.phantoms` false, the game rule `doInsomnia`). Both are set at every server start, so a `/gamerule` by hand holds until the next restart. Farmland is not trampled, by players or by mobs (`rules.farmlandTrample` false). Seen in a small client in a singleplayer world: the two game rules read 25 and false, and a field stays a field under a player who drops onto it from three blocks. Not seen on the server.
- Kronwerke sets no keys any more (key layout 2, 15.11.2026). Every mod keeps its own default, as in other large packs, and the quest book prints the key the reader has bound (pack 0.24.46). An instance that ran an earlier layout still has its 90 keys in its options: once, on the first tick, every key that still sits where the earlier layout put it goes back to the mod's default. A key the player chose is left alone, a fresh instance has nothing to move. `assets/kronwerke/keys.tsv` is written by the pack's `tools/keys/defaults.py`. Seen in the small client: "Key layout 2 applied: 3 keys moved" (it has three of the 90 mods' keys).

## 0.39.35

- Founding, joining or leaving a party no longer costs the stages (15.11.2026). Chapters keeps the stages in the FTB team, and a new party is a new team with none. Whoever followed the first chapter of the quest book and founded a team stood at stage 1 again until the next login, with everything of the later stages taken out of their hands. In a singleplayer world that ended the open pack, because nothing there gives a stage back but the login: this is what the testers ran into ("the stages cannot be unlocked in singleplayer"). On the server it would have hit everyone who founds a party after stage 2 is reached. Now the team a player is in after the change gets what the player is due: every stage in a singleplayer world, what the goals and the bypass say on main, what main last said in a side world (`goal/TeamStages`, on FTB Teams' `PLAYER_CHANGED`). Seen in a small client with Chapters, FTB Teams, JEI and AE2: before, `/ftbteams party create` left "Stages: -" and the ME controller was taken out of the hand; with the fix the four stages stay and the controller stays. Not seen with the whole pack (it does not fit into this machine's memory) and not on the server.
- `/kw move` leaves the dead where they are and says so (13.11.2026). It carried a dead player to the other server, where they arrived on the death screen. Seen twice with the test player.

## 0.39.34

- Nobody dies while their game still loads (13.11.2026). A client that joins, or comes over from another server, stands in the world for the server long before it can do anything: it builds its recipe lists first and neither draws nor reacts, 26 seconds on the test client after a fresh start (measured on main with this version), more on a slow PC. Now an arrival takes no damage and no mob picks them as a target until their client answers a ping the server sends behind the login (the client works its packets off in order, so the answer comes when the loading is through), and for three seconds after. It ends at once when the arrival hurts someone, and after `arrival.graceSeconds` (120) at the latest. The void and `/kill` still kill. `spawn/ArrivalGrace`, `ArrivalPongMixin`; the server log says how long each arrival took. Seen in a local world without JEI (one second) and on main (26 seconds after a fresh start of the client, one second after a move from another server, where the client keeps its recipe lists). What set this off was weaker than first written here: the test player died twice at the farm world's portal, but both times after standing there for a minute and more as the bot it is, not while loading.
- The leaderboard wall is dark on its narrow sides and its back too (13.11.2026). They still wore the pedestal's texture, a framed square on every block, so from the side the one panel was four tiles again. Seen on the real server with 0.39.33; the front is right (one field, brass frame, names and points).

## 0.39.33

- A right click on the obelisk with a block in the hand no longer eats it on the client (13.11.2026). The server never set the block, but the client had already set it and taken one from the stack, and nothing corrected that: with a hopper in the hand the slot was empty after a click on the stone, 32 cobblestone were 31 after the first sneak click, until the inventory was sent again for another reason. Nothing was lost on the server. Now the client does not set a block against any part of the obelisk (the click still reaches the server), and the server sends the inventory after every click on it. Found with the test player on the real server.
- The leaderboard wall is one panel (13.11.2026). Every block of it had its own frame, so 7 by 4 blocks looked like a grid of 28 tiles with writing across the joints. Now the blocks know their neighbours (`left`, `right`, `up`, `down` in the block state) and only the outer edge of the wall carries a frame of brass, the field inside is one dark face without joints. The frame stands half a pixel proud of the field, the writing sits on the field. New textures `obelisk_board_field`, `obelisk_board_frame_h`, `obelisk_board_frame_v` (drawn by `tools/textures/core.py`), the old `obelisk_board` is gone. A wall that stands in a world keeps its tiles until it is taken down and put up again. Seen in the small test client without names on it.
- Less waiting at the portal on a side world: no monster spawns within 32 blocks of the arrival place (it was 8, the size of the protected place itself). The protection against digging stays at 8 blocks. Monsters still walk in from further out and still hurt, so this makes the arrival calmer, not safe. The test player was killed there twice within two minutes of arriving.

## 0.39.32

- The menus' music keeps still where it cannot play (13.11.2026). With the Music or the Master slider at zero the game throws such a sound out again in the same tick, and 0.39.31 started a new one every tick; the same on a client whose sound does not run at all. Now it is not wanted at volume zero, and a start that did not take is tried again after two seconds, not at once. Found in the test player, which has no sound.

## 0.39.31

- The menus have music of their own (13.11.2026): one quiet piece of two minutes forty that loops without a seam, on the title screen, in the menus outside a world and while the game connects, on under the join picture; it fades out over four seconds when the world is there. It takes the place of the game's own menu music (`SelectMusicEvent`), follows the Music slider, and the game's own music then waits five to ten minutes before its first piece instead of starting at the arrival. `tools/sounds/menu.py` writes and synthesises it (72 beats a minute, no drums, the trailer's theme on a music box over a pad, a harp and a low string). `client/MenuMusic` plays it as a sound of its own so that it can fade; `MenuMusicKeepMixin` keeps the game from cutting it off when the join button is pressed (the game stops every sound before it opens a connection). It is held in memory and not streamed, because a streamed sound runs dry while a world loads or JEI builds its recipes: no ticks, nothing feeds it. New option in the `/kw` menu and in the client's settings: `menuMusic`. Checked in the test client by letting OpenAL write what the game plays into a file: the piece plays on through connecting and through the loading of a world and fades in the world. Nobody has heard it yet.

## 0.39.30

- Handing in works by hand, at the obelisk, and nowhere else (13.11.2026). `/kw deposit` and `/kw deposit all` are gone, and so are the two buttons of the `/kw` menu ("Hand abgeben", "Alles abgeben") with their actions on the server. The feeder is gone too: the block `kronwerke:obelisk_intake` with its block entity, model and texture, the container feeders, `/kw admin obelisk feeder|unfeeder|drain`, and the settings `feederBlocks`, `containerFeeders`, `feederRadius`, `feedersPerPlayer`, `feederInterval`. The zone around the obelisk where anyone could place hoppers, pipes and belts is closed, the spawn protection covers it like the rest of the spawn. A machine's fake player that clicks the obelisk is turned away. What stays: the right click with a stack in the hand, sneaking for everything that fits, and `/kw undo`. An intake that still stands in a world disappears when its chunk loads.
- The obelisk no longer falls asleep. After a day without a gift it put its lights out, dimmed crystal, beam and rune rings, and the bar read "der Obelisk schläft"; the first gift woke it with a title. All of that is removed, with `/kw admin obelisk sleep` and the field `slumbering` of the season's status line. Lights an earlier night left dark are lit once after the start.
- The `/kw` menu and every other Kronwerke screen (admin, whitelist, language, queue) wear the pixel look of the pack's menus: brass frames with rivets, night violet fields, cream writing, the crown and KRONWERKE in raised brass letters in the header. `tools/textures/gui.py` draws the sprites with the pack's pixel toolkit (`px.py`).
- The picture of joining is new: an old works that still ticks. Three brass gears mesh on a mossy timber frame next to a crooked little house with light in the window, on a piece of ground that floats in the night; the crown stands in the large gear, a pendulum swings, smoke rises from the chimney, fireflies drift, a crow sits on the beam. Pixel art on the grid of the menus, painted by `tools/art/join_art.py` into `textures/gui/join` (the gears as sheets of a whole turn, since moss and a chipped tooth turn with them); `client/JoinOverlay` puts the layers together, lets the wheels tick and scales the picture in steps of whole screen pixels. Seen in the small test client only.
- The `/kw` menu has four pages behind tabs. Goals as before, the stages now in their colours. Ranking: the ten most diligent hands of the running goal with heads and a gauge, the first of every pillar, the player's own points, place and streak. Options: language (changes at once), the goal's bar, softer light at the rite, cloud height, the moving loading picture, and buttons to the game's options and key binds. Help: how handing in works and the commands, a click puts one into the chat. Below the pages: quest book, map, Discord, website, and as before the whitelist and the admin panel for those who have them.

## 0.39.29

- The test player can change its client's language (`probe lang de_de`), so pictures of screens for the quest book show the game in the book's language. The bootstrap starts the client in English every time (13.11.2026).

## 0.39.28

- 0.39.27 is taken back, it never ran on a server. The camera needs no way into main's copy of the Nether: a `kw cam shot` in `minecraft:the_nether` on main hands the camera to the Nether server like any player who is teleported there, it logs in there and stands at the place the shot named (seen on 13.11.2026 with Core 0.39.26). `kw cam shot` on that server then photographs the real Nether (13.11.2026).

## 0.39.27

- The camera may enter the main server's own copy of the Nether and the End (`execute in minecraft:the_nether run kw cam shot ...`). Every other player who is teleported there is handed to the server that runs the dimension; the camera cannot log in anywhere but over loopback, and it only looks. The copy comes from the same generator, so a fortress or a biome looks the way it does on the Nether server (13.11.2026).

## 0.39.26

- A build of the test world holds all its chunks loaded first and waits until their entities are there. A chunk loaded in the very tick its box was cleared had none yet, so what an earlier build had summoned survived: an armour stand of a scene that had since moved stood in another scene's picture, and item frames and displays piled up under each other (13.11.2026). The chunks are let go when the last file has run.

## 0.39.25

- The hand that builds the test world turns its head with its body, and looks north when it clicks a floor or a ceiling. A block that faces whoever sets it took the direction from the head, which never moved: drawers set by the hand stood with their backs to the camera (13.11.2026).

## 0.39.24

- The camera sees noon and dry weather, always. A run of ten minutes went from the afternoon into the night of the server, and its pictures from light to dark (13.11.2026). Only in the camera's own client: the server's time is what it was.
- A build of the test world ends with drying every block that holds water of its own. A block set by command without saying so takes its default, and a few mods leave that at "it does" (Eidolon's altars, effigies and stone hands): each became a spring and three scenes stood under water.

## 0.39.23

- 0.39.22 never built: its version bump emptied gradle.properties. Same content, built.
- `/kw cam sheet [prefix]` packs contact sheets of a run's pictures (eight a sheet, JPEG) for looking through them before anything is fetched in full: about a sixth of the data.

## 0.39.21

- The camera for the quest book's pictures waits until the chunks around it have arrived and gives what arrived last half a second more. The first picture of a run came out as sky, and a belt of Create that only learned its length when the camera came close was missing from its picture (13.11.2026).
- The camera and the test player turn Flywheel's backend off when they join. Without a graphics card its drawing lost what turns: shafts and cogwheels under speed were missing from the pictures and belts showed only their ends, while the same scene stood whole before anything moved (13.11.2026). Create then draws the plain way.
- Nothing of the HUD gets into a picture any more, also not what other mods draw there: an area title had put "???" over two pictures. Only on the camera's own client.

## 0.39.20

- An End portal that does not take the player sets them on its frame. The portal's blocks hold nobody and under a stronghold's portal is lava: who jumped in while the End was still locked (eyes of ender can be made from stage 2, the End opens with stage 4) or while its server was down got the message and then fell through into the lava with everything they carried. Found by reading the code on 13.11.2026.

## 0.39.19

- A waystone or a Mekanism teleporter (the block and the portable one) that stands in a dimension on another server no longer lets a player in who has no stage for that dimension. A portal and every teleport that changes the dimension ask the stage lock before the move starts, but these three move the player from server to server by a path of their own that never came past the lock: someone could have set a waystone in the Nether in creative, or a team with the stage could have shared a frequency. Found by reading the code after Samuel asked whether the locks still hold with the new animations (13.11.2026); not seen to happen.
- A player who dies inside the farm world's portal while it charges stays where they died. Before, the charge ran to its end and sent the dead player across.
- The light of the charging portal cannot stay on the screen any more. If the other world goes away during the two and a half seconds of the charge the server now says stop, and the client lets the light go by itself when neither go nor stop comes within four seconds after the charge.

## 0.39.18

- JEI starts once again when a login is sent on to a side world. Since 0.39.15 the join picture stays over that move instead of the stars, and with the stars went the mark that told JEI (and the chat) that this is a move: JEI stopped on main and built everything a second time in the side world, 22 and 18 seconds in the test client on the real servers (12.11.2026). Whether a move is under way no longer depends on which picture is on the screen.
- The pictures while the game stands still are on for everyone. In the test client on the real servers JEI's start (18 to 22 seconds) now gives 450 to 560 pictures, and the longest wait between two is 0.14 to 0.3 seconds; before, the screen stood for the whole time. The client's setting loadPictures (kronwerke-client.toml) turns them off, should a machine not like them: they have only been seen without a graphics card so far.

## 0.39.17

- The Grubenrahmen is a real model with depth: an iron cage along the edges, one step in a shell of cracked stone with a window in every face, and two steps further in a core of light that breathes. It was a flat picture of a frame on a cube. Frames next to each other join as before: the cage runs along the outside of the whole group and around the opening, with a bolt where a corner needs one, and the stone goes through without a seam. The pack's connected textures for the block (Athena) are gone with this; the block does it itself. In the hand and in the inventory it is the whole block with its cage.
- The frame burns while it holds a portal: the core turns bright and the cracks in the stone carry its light (a new state of the block, lit). It goes dark again when the portal ends. Frames of portals from before wake up by themselves.
- Lighting the portal is a sequence. The gem sounds, the light runs around the frame block by block from where the gem was put, each block with a chime and sparks, then the surface forms from the frame inwards, a thin veil first, then half, then whole, and it stands with a flash and a deep note. About a second for the smallest portal. The surface is only a way through once it is whole.
- The portal's surface has a second layer in the middle, darker, with gold sparks that rise slowly and a swirl of its own, so that it has depth when one walks past.
- The gem lights the portal from any side of a frame block. Before it had to be put on the side that faces the inside, otherwise the message said that the frame was not closed. A portal that stands is not lit again and takes no gem.
- The join picture grows with the screen (it was drawn for a small one and sat lost in the middle of a large one).
- Pictures while the game stands still also outside JEI's start, as long as the join picture or the stars cover the screen: while the server's tags are applied, the creative tabs and Patchouli's books are built, and inside JEI's lists of items and tags. Still only in the test client.

## 0.39.16

- The pictures during JEI's start are on in the test client (where the probe is on), so that they can be seen on the real servers before they go to the players. Where a picture is dear to draw, fewer are drawn: they get at most a fifth of the time.

## 0.39.15

- Joining the server has its own picture instead of the game's grey "Connecting to the server" and "Loading terrain" screens: three brass gears mesh and turn in front of a glow, a crown stands in the large one, embers rise, and the name comes in underneath. It is the same picture whatever world the player lands in. Who logged out in a side world comes in on main and is sent on at once; the picture stays over that move too and clears only in the world they end up in. It fades into the world over a second.
- A small gear turns in the top right corner while joining and while moving between the servers, next to a word for what is going on (connecting, loading the world). Where it stands still, the game does.
- The picture of the move between the servers and the join picture are no longer drawn through by the boss bar, the chat and other late parts of the HUD.
- The stars of a move between the servers stay on the whole way again. Since 0.39.7 they stopped at the moment the old connection closed: the game shows its "Connection Lost: Transferred to another server" screen for one frame in the middle of every move, the overlay took that for a failed move and went away, and the rest of the move showed the game's own connection screens, a white flash and the menu's background (seen in the local network on 12.11.2026 by grabbing the window, which also shows the frames the game draws outside its loop). That screen is now told apart from a real loss of the connection by its reason, and both pictures go over it.
- Pictures while JEI starts, switched off for now (-Dkronwerke.loadpump=true turns them on). JEI builds its recipes and its search on the game's thread in one go, 20 seconds in the test client on the real servers, and the screen stands still for that time. Core now draws the picture that is on the screen from inside that work, 30 times a second, and names in the corner what JEI is doing. Keys and clicks made meanwhile are dropped and the held keys are read anew afterwards. With the switch on, the log also says where the game stood whenever no picture came for 400 ms or more. It goes to the players once it has been seen in the real test client.

## 0.39.14

- One account plays on one server of the network at a time. A second game with the same account could log in on main while the first was playing in a side world: main asked that world for a waiting report, got none and let the second one in with its older copy of the player, so everything they carried existed twice (seen with two test clients on 12.11.2026). Main now has the side world close the first connection, as a single server does with a second login, and the new login gets in once what the first one had is home.

## 0.39.13

- The farm world's portal works from every world. Built in the Nether or the End it now leads into the farm world, not into the main world, and the portal in the farm world leads back to where the player came from: in front of the portal they used, on the server it stands on. Coming from the main world nothing changes. Main is told about a move between two side worlds, so it still knows where everyone is.
- A player who logged out in the farm world before it was reset stays in the main world at the next login, with a line that says why. Before, main still had the place they logged out at and sent them into the new world at the old coordinates (seen on 12.11.2026). The place is now kept together with the world it belongs to.

## 0.39.12

- The stage names are English in the English texts: stage 2 (Brass Works), stage 3 (Steel Works), stage 4 (Star Works), stage 5 (Chaos Works), as in the quest book. They had stayed German ("stage 2 (Messingwerk)").

## 0.39.11

- Mekanism frequencies show their owner's name on every server. Mekanism works the name out when it makes or loads a frequency, from the server's own list of players, and shows "<uuid>" for someone who was never on that server. Core took that stand-in for a name, let it replace the real one that had come from the owner's server, and passed it on (seen in the Nether on 12.11.2026: "Owner: <c4ce4ea4-...>"). A stand-in is no longer taken or sent, and a frequency that carries one gets the real name as soon as it is known.

## 0.39.10

- A move that fails no longer locks the player out of main. When the client cannot reach the other server (seen on 12.11.2026: the Nether server's port was closed from outside), the next login on main asks that server whether it holds a newer state and tells the player to try again in a few seconds. The answer was stored as -1 and removed within a second by the clean-up of old questions, so every login asked again and was sent away again, for good. The answer now stays until the login it was for, and a player who was sent off and did not arrive within 30 seconds is let in at once, without asking.

## 0.39.9

- A block that the spawn or the obelisk zone refuses no longer looks like a lost item. The server undid the placement, stack included, but the client had already taken one off the stack in the hand and kept showing one fewer for good (19 of 20 after one refused block at the obelisk, seen on the real servers). The player's inventory is sent once more a tick later.

## 0.39.8

- JEI is also kept across a move when the two servers differ by a handful of recipes (up to 3, or one in 2000). After a restart the farm world had 45077 recipes and main 45078; with 0.39.7 that no longer drops the connection but still stopped the game for JEI's whole start at every move.

## 0.39.7

- A move no longer ends in "Network Protocol Error" when the two servers do not have exactly the same recipes. JEI is kept across a move by skipping its stop; when the recipes differ JEI restarts itself, which is a stop and a start in one go, the stop was skipped again, and the start "from started to started" threw inside the handling of a packet, so the game dropped the connection. Seen on the real servers on 11.11.: the farm world had 45077 recipes and main 45078, the test player was thrown out of the farm world at every arrival and sent back there at every login. JEI is now stopped for real before such a start.
- The travel animation ends when the move fails: it no longer lies over "Connection Lost", the title screen or the server list, and it ends by itself after 90 seconds.

## 0.39.6

- Flux Networks: energy flows from a plug on one server to a point on another. A plug only takes in what its own network asks for, so with the generators at home and the machines in the farm world it took in nothing (seen on the real servers: plug on main, point in the farm world, both on the same network, 0 FE). The demand of the same network on the other servers now counts.
- The shared network keeps up with steady flows. Everything given stays in the outbox until the other server has saved (thousands of entries after a few minutes of energy flowing, 5749 seen in the farm world), and every channel of every layer went through all of them every tick to see whether something of its own was still on its way. That is now one lookup, and the same channel gives a few larger amounts a second instead of a small one every other tick.

## 0.39.5

- The /kw hub opens on every server. In the farm world, the Nether and the End it only said that season, goals and places are in the main world; now main builds the hub for the player who asked and the side world shows it, with the same goals, numbers and rank. Giving to the goal and the whitelist still need the main world and say so in the hub's own line.
- AE2: taking something out of a terminal that is still in main's storage (network linked over a quantum bridge between servers) takes one click: the click that came too early is done again when the things are here. Seen on the real servers before: the first click on the gold gave nothing, the second took it.

## 0.39.4

- Flux Networks: networks reach the other servers at all. Flux Networks starts the number counter of a new world at a random number up to 500 million; Core only raised it when it was below the server's block of numbers, so on the real servers main counted from 351730000 and the farm world from 364540000, and what was made with such a number belonged to no server and was never sent. The counter is now put into the server's block on the first tick, on every server. Networks that already have such a number stay where they are.
- Powah: an ender channel is as large on every server as on the one where it is largest. A channel only gets room from energy cells put into an ender cell, so a cell placed in the farm world showed 0/0 FE and took nothing while the same channel had room at home.

## 0.39.3

- The farm world runs with 60 percent of the mob caps of the other servers (`mobs.capScale`, by the launcher's role), on top of ServerCore's own caps.

## 0.39.2

- Flux Networks: a network made on any server exists on all of them. Before, only main's networks went to the others; one made in the Nether or the mining world stayed there, and the list on main never showed it. Every server makes its networks in a block of numbers of its own, tells the others, and a change or a deletion made elsewhere goes to the server the network was made on and from there to everyone.

## 0.39.1

- Taking something out of a QIO window that only another server has takes one click, as always: the click that came too early is done again as soon as the things are here (seen on the real servers with 0.39.0: the first click asked for the cobblestone on main and gave nothing, the second took it).
- Nuclear Radiation's table of tag bindings is copied once a second instead of once per item it is asked about: its JEI page asks about every item of the game, which was the largest single part of JEI's start at every login on the test client.

## 0.39.0

- Mekanism's QIO is one storage on every server of the network. A dashboard, an exporter or a crafting window sees everything a frequency holds on any server, and what is taken comes from the server that has it, a split second later. The things stay in the drives they were put in: every server tells the others what its own drives hold, and each shows that through a drive that only shows (the mirror), so Mekanism itself counts, lists, filters and searches the whole storage. What is asked for lands in a small transit drive; what is not used after ten seconds, and what is put in where the real drives are full or missing, goes to a server with room. Before, everything a side world's drives held was sent to main, and a dashboard in the Nether showed nothing of main's.
- The creative tabs are not filled again after a move between servers (one to two seconds of standstill right at the arrival).
- The test player comes back by itself 30 seconds after a restart or a kick.

## 0.38.5

- The chat stays while a player moves between the servers: the client empties it at every disconnect, so each move wiped what had just been said.
- Anyone who just arrived from another server is left alone by a Mekanism teleporter whose other end is on another server, until they step out of its frame. main puts a player who comes home where they left, and for one who left through a teleporter that is inside its frame: the test player came home through the Farmwelt's portal and was sent straight back.

## 0.38.4

- A player who comes out of a Mekanism teleporter from another server is not sent straight back: Mekanism keeps arrivals from bouncing by a list in the teleporter that it clears of everyone who is not standing there, and a player from another server is not standing there yet for seconds. On the real servers the test player went back and forth between main and the Farmwelt until one teleporter was removed.
- The mining world is called Farmwelt (Farm World) in the advancement's title.
- The test player's click moves the mouse, lets two frames draw and presses then: screens that work out what is under the mouse while they draw (Core's language choice) took an immediate press as a miss.

## 0.38.3

- The test player's clicks go the screen's own way (the camera's window has no display and reports no size, so the mouse handler's sums came out as nothing), and its standstill records are shorter.

## 0.38.2

- JEI stays up while a player moves between the servers of the network. It stopped at the logout and built everything again at the login, which stood the whole client still in the middle of the travel animation (25 seconds on the test client, most of the time of a move). The pack and its recipes are the same on every server, so on a move JEI is kept; a server with a different number of recipes makes it start again as before. Enchantments and the other data-driven registries are sent anew by every server: an object of the old connection that JEI still holds is found by its name when it is sent to the server.
- The quest book of a login no longer takes the old copy apart quest by quest (each one searched all 3 500 others): the old copy is only marked as gone.
- Mekanism's frequencies are one list on every server: a teleporter, QIO or entangloporter frequency made or deleted on one server is there or gone on the others a second later, with name, owner and security. Before, a frequency had to be made by hand with the same name on both sides.
- Mekanism's teleporter and portable teleporter reach a teleporter on another server: the servers tell each other where their active teleporters stand, and a teleport to one of another server moves the player there, in front of that teleporter, for the usual energy.
- A move to a place on another server (a waystone, a teleporter) from main remembers where the player stood, for a way back that names no place.

## 0.38.1

- The test player's pictures are JPEGs that fit through the console's API, its timeline keeps one line per standstill (the stacks go to `stalls.log`), `log REGEX` reads the client's own log, and one line takes several commands.

## 0.38.0

- A move between the servers of the network is silent. Before, the server a player left said "left the game" to everyone (the note that it was a move got lost on the way to the other servers) and the one they arrived on said "joined the game". Now nobody is told, as nobody is told when someone changes the dimension on one server; joining and leaving the network reads the same on every server, without a server's name in front. A move that ends nowhere (the client never arrives) is said as a leaving after 30 seconds.
- The travel overlay no longer waits for every screen to close before it clears: a window that opened on arrival sat invisible under the stars until the player pressed Escape. Only the screens of the reconnect itself hold it back now.
- A player's stages hold in every world of the network. Chapters keeps them in the player's FTB team, and every server has its own teams, so a stage given on main (by a goal, or all of them by the admin bypass) was unknown in the side worlds: whoever went to the mining world stood at stage 1 again. Now a player who moves takes their stages along, main sends the stages everybody has by now with its state and a side world gives them to whoever is there, and `/kw admin bypass` works in a side world (it threw there before): it sets the stages there and tells main, which keeps the list.
- The test player: `KronwerkeTest` logs in like the camera (without a Mojang account, only over loopback), but is a player like any other. Its client (`-Dkronwerke.probe=true`, the camera bootstrap's tester mode) is driven by lines in `kronwerke/probe/in.txt` (chat, commands, keys, mouse, slots, pictures of the frame) and keeps a timeline of what a player would see: every screen, world and connection change, the travel overlay's phases, every chat line, and every time the game stood still with the code that held it up. A move sends a client on loopback to the other server's loopback address.

## 0.37.11

- `/kw testworld use` clears the item's cooldown first: its hand never ticks, so the cooldown Create's belt sets after the first of its two clicks never ran out and the second click did nothing.
- A scene file's `#area` line clears every entity there but players, not only the tagged ones: an assembled contraption carries no tag.
- Removing an obelisk block that is not the server's obelisk (the screenshot world has some) no longer touches the real obelisk's tiers. Without an obelisk set it threw, with one set it ran the tier cleanup in the wrong dimension and emptied the record of what the tiers had replaced.
- `/kw cam clear` leaves the test world's scenes (`kronwerke/shots/world`) alone. It deleted part of them, failed on the folder and never reached the pictures.

## 0.37.10

- The Omi tag no longer shows a box between its icon and the name: the space after the icon inherited the icon's own font, which has no space. The same went for a name appended to the badge in `/kwtag list`.

## 0.37.9

- The screenshot world no longer comes with the pack. `/kw testworld pull [ref]` fetches the scenes from the `shots-world` branch of the pack repository into `kronwerke/shots/world`, `/kw testworld apply [name]` builds them, one file per tick, and writes what a failed command answered into a `.log` next to its file. A changed scene needs no pack update and no restart. `/kw testworld` and `/kw testworld rebuild` use these scenes when they are there.
- `/kw testworld place <name> <pos> [rotation]` places a structure file of that folder (the Ponder scenes of Create, for one), turned like a structure block turns it.
- `/kw testworld use <pos> <face> <item> [sneak]` uses a tool on a block the way a player would: the hammer that forms an Immersive Engineering multiblock. The stage locks do not apply to it.

## 0.37.0

- The camera: a Minecraft client without a screen (kronwerke/camera) that takes the quest book's pictures on the real server. With `-Dkronwerke.camera=true` the client runs on GLFW's null platform with an OSMesa context (rendering on the CPU, no X server, no GPU), hides HUD, signs and the floating labels of the screenshot world, keeps itself connected, and on the server's word takes a picture once the world around it has rendered, scales it down and sends it back as PNG.
- The server lets the player `KronwerkeCam` in without a Mojang account, but only over loopback; from outside that name goes through the normal login and gets the real account's UUID. The camera passes the whitelist, the start gate and the queue, counts as no active player, gets no kit, is always a spectator, and joins and leaves without a chat line.
- `/kw cam` (status), `/kw cam watch` (look through the camera), `/kw cam shot <name> <pos> <yaw> <pitch> [fov] [width height]`, `/kw cam run [prefix]` (every shot of `data/kronwerke/shots/shots.json`), `/kw cam stop`. Pictures go to `kronwerke/shots/<name>.png`.
- The language picker no longer opens on the camera.

## 0.36.2

- Entities also stay when they are teleported into the level of a dimension on another server (`/tp` and mods that copy an entity into another level instead of calling changeDimension). Found in the live test of 0.36.1: a pig sent with `/tp` into the Nether vanished into main's copy of it.

## 0.36.1

- Modular Routers' Sender Module Mk3 does not send into a dimension on another server ("bad dimension"); the items stay in the router.

## 0.36.0

- An animal, item, cart or any other entity that a mod sends into a dimension played on another server stays where it is. Each server still has its own copy of every dimension, which nobody can visit, so whatever went there was lost. Portals already kept everything but players on their side; this covers mods' own teleports.
- Create no longer lays a track through a Nether or End portal into a dimension on another server: the track would end in this server's unvisitable copy and a train would vanish there with its cargo. The track does not connect, as at a portal Create cannot use.

## 0.35.0

- A new stage no longer reloads every data pack (CORE-39). The recipes of the last load are filtered again for the stage and handed to the recipe manager, which takes milliseconds; before, the server stood still for 5 to 6 seconds even when empty, and every client's JEI rebuilt. The mods' own reload listeners run after it, mostly off the server thread, so mods with their own recipe lists (Mekanism, Create and others) build them anew. Clients always get every recipe now, the held back ones too, so a new stage sends them nothing; JEI and the recipe book show the recipes as before the machine locks, and Chapters still hides the locked items. `/kw admin locks refilter <stage>` filters for another stage as a test; the real stage comes back within seconds.
- Mekanism machines say which stage an item needs when a player clicks it into a slot and only a held back recipe would take it. Mekanism checks its slots against its own recipe list, so until now the slot refused the item without a word.

## 0.34.0

- Tags by hand: `/kwtag <player> <tag>` (also `/kw admin tag`) gives a player any icon of the Nautical Ranks pack (32 of them) or one of Kronwerke's own, with a fitting name colour. It changes at once in the tab list, in chat and above the head, without a relog, on every server of the network, and survives restarts (`config/kronwerke/tags.json`, main repeats the list to the side worlds). `/kwtag <player> auto` goes back to the automatic rank, `/kwtag list` shows who has one, `/kwtag tags` shows all. A tagged player keeps the place of their automatic rank in the tab list.
- First own tag: Omi, in the style of the seav icons, turquoise, from Core's font `kronwerke:tags`.

## 0.33.0

- A singleplayer or LAN world plays like a normal modpack: every stage opens at the first login, machines craft everything, the first steps that need the obelisk count as done, and a one time message says that the obelisk, the season and the whitelist only exist on the server. A world the game runs itself is told apart from a real server by where it runs (the client's integrated server).

## 0.32.1

- A move from main that arrives nowhere (the client could not connect to the other server) is told to the team online after 30 seconds and logged. The player's next login on main brings them back as before.
- The admin panel fits a window 240 pixels high: the overview and server tabs press their rows together instead of running into the footer.

## 0.32.0

- The admin panel lists the players of the whole network, with the server they are on; a kick reaches them there. On the Nether, End and mining servers `/kw admin` opens the panel with the network's players (teleport, game mode and spawn for those on that server, kick for everyone); season, goals and slots stay on main. (R3-16)

## 0.31.0

Round 2 and 3 of the production review.

- Reports from a side world to main (a logout there, a server stop, the checkpoint every 30 seconds) are delivered until main confirms it wrote them, also across a restart of either server: they wait in `kronwerke/home_reports.json` and go out again every ten seconds. A player main thinks is away on a side world that is up waits a moment at the login while main asks that server for their newest state ("Deine Daten kommen gerade noch aus dem Nether"); after its answer, or 20 seconds without one, they come in. Main writes who is away at once, not at the next autosave. Checkpoints carry the backpack contents of the same moment. (R3-01)
- After a pause the season goes on with "Season fortsetzen" (`/kw admin season resume`): same number, nothing reset. Once a season has run, a start always needs `confirm`, paused or not, and the panel's "Neue Season" needs the new number typed. (R3-02)
- During the travel freeze the hub's actions (deposits) and commands do nothing. (R2-01)
- A heavy last item no longer fills a goal past its hold: before the event a deposit stops short of the total, and if a single piece fills it, the goal waits full at the hold until the event. (R2-02)
- A frozen traveller's refused pickup of a locked item is not turned back on. (R3-09)
- Boss scaling counts its extra attacks by game time, so a reloaded boss keeps them. (R2-11)
- The tag index keeps entities in the order they were added, like vanilla's lookup. (R2-15)
- Machines with a fake player (deployers, placers, mob crushers) go by the stages open on the server: they cannot use a later stage's tools and weapons, and are never locked out once a stage is open. (R2-05)
- A pipe or farm feeding the obelisk is told in chat when it has been quiet for ten seconds, or once a minute while it runs, not every three seconds; the boss bar is sent at most once a second. (R2-08)
- /kw undo of the gift that started today's streak takes the day back. (R2-13)
- After the planned start time the start gate says "Gleich geht es los" instead of a time in the past. (R3-15)
- A rider in a Nether or End portal is told to get off, as at the mining portal. (R2-06)
- A player waiting on the Nether or End server for main (main restarting, a respawn on main) cannot walk off, build or be hurt; on the End server they wait on the End's platform, not in an overworld nobody plays. (R2-07)
- A season start first copies Kronwerke's own data (goals, obelisk, season, slots) to `kronwerke/season-backups/`, since the launcher's backup runs after the reset. (R2-03)
- Quest progress from a side world goes to main only when it changed; otherwise a short question, and main answers only with news. Members' quest books are resynced only after a merge that changed something. (R2-14)
- With slots managed in Discord the slot menu has no "Entfernen" and the server refuses a removal from there, like an invite. (R3-07)
- Bans, pardons, kicks and operator changes made in game count on every server of the network (without selectors). (R3-05)
- Waystones of the Nether and End servers show on every server, and choosing one moves the player there, as main's already did. (R3-06)
- An item thrown through the mining portal counts as delivered when the other server has it in its world (`kw.items.ok`); if that answer does not come, it drops back out of the portal here. Items unknown there come back. (R3-10)

## 0.30.0

- The first steps in the quest book check what the player really did. Core gives hidden advancements (`kronwerke:steps/claimed`, `team`, `obelisk`, `deposited`) when the player's team claimed a chunk, the player is in a team, stood at the obelisk (within 16 blocks) or deposited something; the quests use them instead of a tick box. They show nowhere else.

## 0.29.0

- `/kw admin lag [seconds]` (15 by default, on every server): for that long the server times every entity tick, every machine tick and every chunk tick and adds them up per chunk. Then it names the ten costliest chunks with milliseconds per tick, split into entities, machines and chunk ticks, the four biggest causes in each, the FTB Chunks team that claimed it and whether a chunk loader keeps it loaded. A click on a line puts the teleport there into the chat box. The report also goes into the log. Outside a scan nothing is timed.
- Why a machine did not craft shows where the player looks: as a banner over the machine's own window when it is open (whichever mod made it), otherwise as text floating over the machine, altar or ritual block for five seconds, for everyone within 8 blocks. The text names what is locked and from which stage ("Steel Ingot gibt es hier erst ab Stufe 3"). Players without Core get the action bar as before.
- Botania's Flügel Tiara check runs only for players who wear one or still have its flight (Kristi's idea): the wearers are kept in a set that follows Curios' change event, the login and a check every five seconds.

## 0.28.0

- Tag index for command selectors (`[performance] tagIndex`, on): a selector with a positive tag, like `@e[type=marker,tag=x]`, looks only at the entities that carry that tag instead of every entity of the dimension. Incendium and Tool Trims run about ten such selectors every tick; with 50 players in the Nether they were 15 percent of the tick. Type, box, limit and every other part of the selector are tested as before, so the result is the same. The index follows the entities the level tracks, and every entity's tag set reports its changes (commands, NBT, mods). `/kw admin tagindex` compares the index with a full scan, on every server.

## 0.27.3

- Load test on a Nether or End server: the bots join in that dimension. A player without saved data joins in the overworld whatever level it was made for, so the bots stood in the dimension server's own overworld, which nobody generated; they now get a player file with their dimension and position before they join, as a real player arriving from another server does. `loadtest stop` releases the spawn ticket in the bots' dimension, not in the overworld.

## 0.27.2

- The weeping well guard asks whether each chunk is loaded (`getChunkNow`). 0.27.1 still used `hasChunksAt`, which on a server only says that a ticket will keep the chunk loaded, so chunks still on their way from disk passed and Malum waited for them on the server thread: with 50 players in a pregenerated Nether, 57 percent of the time in ticks over half a second, and stalls of up to 58 seconds.

## 0.27.1

- Malum's weeping well check no longer loads chunks on the server thread. The guard from 0.25 checked 8 blocks around the player, but Lodestone's search reaches up to 26 blocks on the positive side; with 50 players flying through new Nether terrain the tick waited 60 seconds for such a chunk and the watchdog stopped the server. The guard now covers every chunk the search touches.

## 0.27.0

The Nether and the End on servers of their own, and every finding of the production review.

Network:
- The Nether and the End run on servers of their own (`network.dimensionServers`). Portals, teleports and respawns into them move the player there; the arriving server finds or builds the portal, the End platform or the bed in its own world after loading the chunks in the background. A player who logs out there comes back there. Without such a server on the bus the dimension stays on main.
- A player who arrives from another server is not kicked "for floating too long" in the first 20 seconds, while a slow client still loads the world under them.
- A player is frozen between the travel snapshot and the transfer (no damage, no pickups, no menus); a late or failed move is cancelled at the target and the player keeps everything. A backpack thrown through a portal takes its contents.
- A direct join to a side world is turned away at the door; main only takes a player file from the server it sent the player to. A world reset is called off when the players cannot be sent away (`evacuate_failed`).
- Shared quest and network data is acknowledged only after the receiver saved it; the spread autosave resumes its queue after a restart. Quest resets carry a generation.
- Network chat: `/kw ignore <name>` hides a player's chat on every server.

Goals and the obelisk:
- The item that crosses a goal's hold point goes in whole: goals no longer stall at 96 to 98 percent (with a test over the shipped goals.json). goals.json is checked before it replaces the goals in use.
- Stages, starter kits, the next goal and the monsters' new strength come at the rite's reveal; the rite warns first, lifts nobody who sneaks, sits in a menu or is in creative, and slows nothing down server wide.
- Deposits: batched feedback, "deposit all" asks once and keeps hotbar and offhand, `/kw undo` gives the last ten seconds back. Leaderboards count points. A boss bar per goal, `/kw bar` hides it. Admins see a rescale preview before they confirm.
- The hub shows each item's weight and share, the next stage as an estimate to stock up, the top hands of finished stages, and your own points, rank and daily streak.

Locks and protection:
- Machine locks also hold recipes that make a locked fluid or chemical (by bucket or `locks.fluids`); an open main result keeps its recipe even with a later byproduct. A warning comes before the recipes reload.
- Locked items in Curios and Accessories slots go back to the inventory; locked weapons do not hit. Dimension locks hold riders, items and mobs too and explain themselves at a lit portal.
- Spawn protection covers the obelisk zone, entities and indirect damage; only intakes, hoppers, pipes and belts go at the obelisk. Obelisk tiers keep player blocks.

Places and the season:
- Only players with a granted place hand out slots; stray entries are cleaned up; menu actions are rate limited; names resolve off the server thread. In game invites are off by default and confirm the account first. The bot's commands take UUIDs and find streamers by UUID.
- Season start needs a confirm while a season runs and asks the launcher for a backup first. The season json names the planned start and time zone.
- Settings changed on the server live in `kronwerke/overrides.properties` and survive pack updates (`/kw admin locks` writes there).

English:
- Every player screen and chat line reads from the lang files: the hub, the whitelist menu, the queue, the tab footer, the goal bar, the rite, the obelisk ledger and the player commands. Messages travel as components, so each client shows its own language. Goal titles, descriptions and pillars come from the pack's lang files. The language screen says the quest book is German for now.

Admin panel:
- A server tab (start gate, beta, list, queue limit, locks, scaling, network), places in the team tab with kinds, grant, Season 1, bonus and take back, players with their server and a kick.

## 0.26.0

Server:
- The join queue. When the network (main and the side worlds together) holds `queueLimit` players (50), a joining player is no longer turned away: the connection waits in its configuration phase, the client shows the queue screen with the place, and the join goes on by itself when a place is free. Nobody reconnects. Operators, owners, streamers and players coming back from a side world never wait. `/kw admin queue` shows the queue, `/kw admin queue limit <n>` changes the limit in game or from the console. Vanilla's max-players turns nobody away while the queue is on, and the server list shows the network's players out of the queue's limit.
- Stage locks for machines. Every recipe whose result belongs to a stage that is not open is held back when the recipes load (19,280 of 45,072 in stage 1): no machine, ritual, autocrafter or crafting grid makes it any more, not only the crafting table. Whoever tries, or the players next to the machine, read in the action bar which stage it needs. When a goal completes, the recipes load again once its rite is over. Admins with the bypass still craft by hand; `/kw admin locks off` turns the machine locks off for testing.
- `/kw admin dumprecipes` writes every recipe with its main result for the pack's progression checker.

Client:
- The queue screen.

## 0.25.0

Server:
- Big blasts run much faster. Primed TNT is asked with one ray instead of 27 how much of it an explosion sees (only its knockback depends on it, `cheapTntExposure`), and Iron Furnaces, which looked up every broken block once for every pushed entity to find exploding million furnaces, does that once per explosion now. In the 29,000 TNT test these two were most of the explosion time.
- Crowded animals cost less. A mob that decided not to flee, and a baby that decided not to follow its parent, ask again after a quarter second instead of every other tick (`goalPauseTicks`); both searched every entity around, which made a pen of 100 animals cost 26 ms per tick.
- Malum looks for a weeping well next to a player only in chunks that are loaded; right after a join or a teleport it used to load them on the server thread.
- Messages to the launcher's bus are written by a thread of their own; a large player handoff no longer holds up the tick while the launcher reads it. On shutdown the last messages still go out.
- The boss check on every entity tick no longer builds a text of the entity's name each time.

Client:
- The pack's key layout without clashes (from the pack's tools/keys/layout.py). Default Options only sets it in new instances, so Core moves every key that still sits on a mod default or on the earlier pack layout to the new one, once; keys a player set stay.
- A JourneyMap plugin that fails as mapping starts or stops is skipped instead of breaking what called it (on a server transfer that was the "Network Protocol Error").

## 0.24.2

Server:
- TNT can no longer hang the server. Thousands of TNT going off in the same tick each checked the line of sight to every other TNT around, which kept the server in one tick until the watchdog stopped it (29,000 TNT: 60 seconds, then a crash, and the saved TNT crashed every restart again). Explosions now get 25 ms per tick (`tntMsPerTick`); TNT due after that waits a tick and explodes then. Each explosion stays vanilla, a big blast just takes a few seconds longer.
- Explosions cast half the rays: each explosion asked twice per entity how much of it it can see (for damage and for knockback), 27 rays each time. The second question now gets the first answer when nothing changed in between, which gives exactly the vanilla result.

Client:
- The language question comes once the world is loaded and the player stands in it. Shown at the join, it sat on top of seconds of loading work and looked frozen.
- Items on the obelisk pedestals turn smoothly, and every obelisk effect animates smoothly: animations ran on the full game time as a float, which after some weeks only moves in quarter ticks. They now run on the game time modulo an hour.
- The portal to the mining world works again: on the transfer JourneyMap stops mapping, and Create Ore Excavation's map plugin then tried to save its veins into a folder that no longer existed. The error broke the transfer packet and ended in "Network Protocol Error". It is now caught, and the transfer goes on.
- The Nautical Ranks resource pack (rank icons in the tab list and chat) is always on, added by Core as a required pack. Default Options only switched it on at a client's very first start, so instances started before never got it.

## 0.24.1

Client fixes:
- Giving an item to the obelisk could crash the game ("BufferBuilder was empty"): when the gift's light trail was right in front of the camera, nothing was drawn, and drawing nothing threw. Every obelisk effect now skips an empty draw.
- Choosing the language after the first join no longer reloads every resource of every mod (which froze the game until Windows said "not responding"); only the language files are reloaded.
- The creative menu no longer freezes the first time it opens: after joining, the tabs are filled a few milliseconds per tick in the background (filling all at once took over three seconds even on a fast CPU). `/kw admin tabs` shows how long each tab takes to fill.
- The obelisk's beam keeps about three pixels of width at any distance (it was thinner than a pixel from across the map and flickered) and gets a little brighter far away.

## 0.24.0

Joining and the whitelist:
- Slow PCs no longer time out while joining. The server is done with a join long before the client has built its recipe lists, tags, quest book and first chunks, and while the client does that it answers no keep-alive. A connection now gets two minutes to answer in its first three minutes (vanilla: 15 seconds) and 45 seconds after that, and both sides close a silent connection after two minutes instead of 30 seconds. Needs this Core on the client for the client side part.
- The tab list shows the live server state for everyone, refreshed every two seconds: TPS (measured), tick time and the player's own ping, green, yellow or red. Whoever lags sees whether it is the server or their connection.
- Removing someone from the whitelist through the bot no longer gets stuck when the server has already forgotten them: a removal of a player with nothing left here counts as done (it answered ERR before, and the bot kept the player forever).

## 0.23.12

- Loaded chunks really stay unchanged now: the light engine's "already lit" pass over every chunk read from disk flipped its light flag off and on and marked it as changed (22 300 chunks in two minutes of the load test, undoing the clean start from 0.23.5). That pass no longer marks the chunk.
- The Lootr ticker skip from 0.23.9 never took effect: Lootr reports decay and refresh as active as soon as its structure tags exist, and it ships them empty. The settings are now checked directly, with the tags counting only when they list a structure. The log says once at start whether Lootr containers keep their ticker.
- The spawn gate logs the spawn interval of each mob category once.

## 0.23.11

Chunk saving, from the 50 player load test:
- The five minute autosave writes changed chunks a few per tick (2 ms per tick and dimension) instead of all in one tick. With 50 players it froze the server for almost seven seconds every five minutes. Player, level and entity data are still saved right away; save-all, save-all flush and shutdown save every chunk at once as before. `performance.spreadAutosave` and `performance.autosaveMsPerTick` in the config.
- Light updates only mark a chunk as changed when a block that affects light changed in or next to it, or a neighbour was lit for the first time, within the last minute. The light engine settling borders of loading and unloading chunks marked 13 600 chunks in two minutes against a few hundred real changes; that light follows from what is on disk. `performance.cleanLightUpdates` in the config.
- Ars Additions no longer marks every chunk a player starts watching as changed by writing "no local weather" into it again (2 700 chunks in two minutes). Chunks with real local weather are handled as before.

## 0.23.10

Per tick work, from the 50 player load test:
- Natural spawning: ServerCore lets each mob category spawn only every n ticks (monsters every second tick, animals every 400th), but vanilla still counted every mob in a dimension and walked every chunk through the spawner on every tick (4 % of the tick for the count alone). On ticks where no category is due, both are skipped. Due ticks spawn exactly as before.
- Mowzie's Mobs no longer fetches, creates and saves three data attachments on every mob every tick. Ordinary mobs only tick its frost data once something froze them or they carry an effect; players and Mowzie's own mobs run as before.
- JourneyMap only rebuilds its loaded chunk overlay (every three seconds, in one go) when an operator in that dimension has the overlay on, and once more after it is switched off so the map clears.
- Lodestone's curio check (used by Malum's Necklace of the Hidden Harmony whenever anything looks for a target) is kept per item and entity for the rest of the tick.

## 0.23.9

- Lootr containers (chests, trapped chests, barrels, pots, suspicious blocks) get no server ticker while nothing is set to decay or refresh. Their server tick only counts down decay and refresh, which this pack does not use, so every loot chest in every structure ticked for nothing (1.4 % of the tick with 50 players). Shulker boxes and the client lid animation are untouched.

## 0.23.8

- Mobs that wear nothing skip the Curios slot tick, curio searches and Artifacts' per tick update. Artifacts gives zombies, skeletons, piglins and others curio slots so a few spawn wearing an artifact; for that every such mob was ticked and searched every tick. Whether a mob's slots are empty is looked at when it is first seen and every five seconds after. Mobs that wear an artifact and all players run as before, and mobs still spawn with and drop artifacts.

## 0.23.7

- Reliquary checks each mob's target for mob charms four times a second instead of every tick.
- Iron's Spellbooks' curio check (whether an entity wears its ring) is kept per item and entity for the rest of the tick. It runs whenever anything asks whether an entity is invisible to someone.

## 0.23.6

Per mob work, from the 50 player load test:
- Apothic Enchanting asked for every animal and every nearby player, every tick, whether the player's item has an enchantment effect, and each answer ran through Apotheosis' gem and affix lookup (1.6 % of the tick). The answer per item stack and effect is kept for the rest of the tick.
- Draconic Evolution's modular armor tick only runs for players; mobs never wear it (1.1 %).
- Nuclear Radiation works out mob doses every fourth round with four times the time step, so mobs collect the same dose in larger steps. Players as before.

## 0.23.5

- Chunks read from disk start out unchanged. Vanilla marks every loaded chunk as changed while reading it, so every chunk a player passed through was serialized and written again when it unloaded, on the server thread: 15 500 such marks in two minutes of the load test against a few hundred real changes, a tenth of the tick. Real changes (blocks, block entities, attachments, light) still mark the chunk. `performance.cleanChunkLoads` in the config turns it off.

## 0.23.4

- `/kw admin dirty start|show|stop`: counts who marks chunks as changed, by the code that did it. Changed chunks are written again when they unload, which took a tenth of the tick in the load tests. Off, it costs one check per change.

## 0.23.3

- An Industrial Foregoing Infinity Nuke that was saved while exploding no longer goes off again when its chunk loads; it is dropped and its position goes to the log. Two such nukes in the season world blew 173 block craters during the load tests and stalled the server for seconds. Nukes placed and armed by players are not touched.

## 0.23.2

Mods that do work for every living entity every tick, found with a look at our spark profile by Kristi from BacoNetworks:
- Accessories (comes with the Aether) walks every mob's slots once a second instead of every tick. Players as before.
- Mahou Tsukai skips mobs without any effect; all its per entity checks are about its effects.
- Nuclear Radiation only looks at players as carriers of radioactive items, instead of every living entity within 64 blocks of every other one.

## 0.23.1

- Nuclear Radiation's scan of every loading chunk skips sections that cannot hold a radioactive block or fluid (the section palette says so). In the load test with players flying around, that scan was a fifth of the server tick. Sections with radioactive blocks are scanned as before.

## 0.23.0

- The start gate: until the season starts, only operators and the names on the gate list get onto the main server. Everyone else on the whitelist reads the start on the login screen, in German or English (`join.seasonStart` in the config, local time in Europe/Berlin). It opens by itself with `/kw admin season start`; `/kw admin gate beta on` lets everyone with a place of their own (streamers, Season 1 players) through for the beta, while the players they invited wait. `/kw admin gate on|off|allow|deny` for the rest. Never in singleplayer.
- Load test bots: `/kw admin loadtest start <standing> <flying> [radius] [blocks per tick]` adds players without a client around the spawn (Last01 and up). Standing ones stay put like players in their bases, flying ones cross the area at elytra speed and keep generating chunks. The server does everything it does for a player except writing to the network. `/kw admin loadtest stop` removes them with their player files.

## 0.22.0

- Hostile mobs grow with the stages: health plus 30, 70, 120 and 180 percent, damage plus 20, 45, 75 and 110 percent, armor plus 2 to 10 from stage 2 to 5. Every value is in the config.
- Mobs that only spawn naturally from a stage on (Eidolon's wraiths and brutes from 3, the strongest Born in Chaos mobs from 2 and 3, Iron's Spells' necromancer from 2, Mowzie's naga from 3), and Born in Chaos spawning at 55 percent so it no longer makes up half of all monsters.
- Side worlds learn the open stage from main.

## 0.21.0

Sophisticated's linked storage across servers.

- A group of linked backpacks and storage blocks (joined with the Ender Linker) is on exactly one server at a time, with everything in it. On every other server its backpacks and blocks hold nothing and let nothing in or out, so nothing put there could get lost when the group comes back.
- The group comes to where it is wanted: when a player opens it there (as soon as nobody has it open where it is; the player is told it is on its way and when it is there), when a player who carries it moves there, or when a player there carries it and it has lain unused for two minutes where it is.
- A side world sends a group home to main when nobody there carries it and it has not been used for a minute, and sends every group home before it stops or is reset.
- main keeps the copy a side world last sent of each group it holds (every ten seconds when it changed). If a side world is reset without having sent a group home, main takes the group back from that copy.
- A backpack or block linked on one server is a member of its group on every server; Sophisticated no longer fails on an endpoint it does not know.

## 0.20.0

More of the shared network.

- Functional Storage's Ender Drawers: a frequency linked on main and on a side world is one drawer whose contents live on main. The side world keeps a stack (or half the drawer) at hand and main tops it up when it runs low; what goes in there beyond half again as much goes home. Before the side world stops or is reset, everything goes home. Creative drawers never give across.
- Mekanism's QIO: a QIO frequency on a side world with the same name, owner and security as one on main sends everything in it home, as much as main has room for. Before the side world stops, all of it.
- Waystones: main's waystones are in a side world's list (the ones the player has found on main). Choosing one moves the player home, standing at that waystone, free like the portal. In the side world's list they carry a dimension of their own, so a jump there can never land inside the side world.
- Moves to a named place: a layer can tell main where an arriving player stands (used by the waystones).

## 0.19.0

The shared network: the mods' own wireless things work between the servers of the network (`sync.players` on both). Each mod has a layer that only loads when the mod is there.

- Mekanism's Quantum Entangloporter: a frequency with the same name, owner and security that has entangloporters on two servers is one frequency. Items, fluids, chemicals and energy flow to the side whose entangloporters empty the buffer and otherwise even out; heat evens out.
- AE2's Quantum Network Bridge: a ring with one singularity of a pair on main and one with the other on a side world links the networks. The side world sees main's ME storage as a drive of its own and can take out of it (fetched first, a stack ahead after that; unused things go back after a minute) and put into it (sent at once; what main has no room for stays usable on the side world for a while). Channels, autocrafting and each side's own storage stay where they are. Before a side world stops or is reset, everything it holds goes back to main.
- Flux Networks: main's networks are made on the side worlds with the same number, name, colour, owner, members and password, and follow main's changes. Plugs on one server feed points on the other that still want energy, storages give to the other side's points, and what plugs have left fills the other side's storages. Networks made on a side world get numbers from a million up.
- Powah's Ender Cells and Ender Gates: a player's channel with cells on two servers is one channel; energy flows to the side that draws from it and otherwise evens out.
- FTB Quests: a player's team progress travels with them, and what they do on a side world (tasks, completed quests, claimed rewards) comes back into their team on main. While they are away both sides exchange it every ten seconds, each taking the larger progress and every claimed reward of the other, so nothing can be claimed twice.
- Nothing doubles and nothing is lost on the way: what a server gives has already left its world and waits in a saved outbox until the other answers. Gives are numbered per start of the server and taken exactly once and in order; a world that was reset sends back everything it never took.
- `/kw share` (operators) shows each layer, the outbox and the other servers. `/kw move <players>` (operators) sends players to the portal's other side without the portal.

## 0.18.0

The way into the mining world, and players moving between the servers of the network (launcher 0.7.0 or later, `public.host` set, `transfers=true` and `sync.players=true` on both servers).

- The Grubenrahmen: dark slate bound in riveted iron with blue crystal veins, textures with labPBR maps for shader packs (normal, height, metal, glowing veins). In the pack, connected textures through Athena.
- The Minenportal: a frame of Grubenrahmen like the Nether's (inside 2 to 21 wide, 3 to 21 high), lit with a source gem (an amethyst shard without Ars Nouveau). Blue light, gold sparks, its own sound.
- Standing in the portal for two and a half seconds moves a player to the other server: the player file (inventory, ender chest, effects, every mod's attachments), advancements, statistics and Sophisticated Backpacks' contents are handed over, and only when the target has written them is the client sent there (Minecraft's transfer). From main the portal leads to the side world (`network.portalTarget`, default mining), from a side world home to main, in front of the portal the player went through.
- The way there is drawn: light streams up and a beam comes down while the portal charges, then stars rushing past toward the name of the target for as long as the reconnect takes, then a white flash that clears over the new world.
- A side world builds its arrival place once per world at its spawn: a platform with a portal home. Its spawn protection only covers that place.
- A side world lets in only the players it expects (operators may always). It sends a player's state home every 30 seconds, when they log out there and when it stops, so main always has the newest; main keeps its own waystones (`network.keepOnMain`).
- Items thrown into the portal come out on the other side: at the arrival place, or at home in front of the thrower's portal.
- A world reset by the launcher sends everyone home first. The tab list counts down to the next reset.
- Tiefgräber get Haste in the mining world.
- The advancement "Ab in die Minenwelt" for the quest book.
- Fix: the obelisk's effects of one server no longer show in another server's world after a move.

## 0.17.0

One network of servers through the launcher's bus (launcher 0.5.1 or later, `bus.port` set, the servers in one `network`). What is shared is set in the launcher's console.

- Chat travels to the other servers with the sender's server in front, in its colour, and the rank glyph. With `sync.chat=radius` only players within the radius hear a line.
- Joins and leaves show on the other servers, in each player's language.
- The tab list shows every player of the network: the others with their rank, skin, ping and their server's name. The footer counts the whole network and the players here.
- Roles: the launcher's `-Dlauncher.role`. `main` (or no launcher) owns season, goals, slots and the obelisk as before. Any other role is a side world: no obelisk, no season catch up, no goal tracking, `/kw` only says where things are, the slot menu points to main. main sends it the streamers and the running goal for its tab list.
- A side world sends away players who join it directly (operators may); `network.directJoin` opens it.

## 0.16.1

- `kw admin roster json`: every streamer and granted player with their slots, override, bonus and invited players, for the web console.
- Deposits in `kw admin goals json` carry the plain player name, without the rank in front.
- The rite lifts players more calmly: the vertical pull is damped and the wave is small, so the circling no longer bobs up and down.

## 0.16.0

- The rite is ninety seconds in five acts. Stillness: the hum stops, black bars close in, the picture darkens, a riser swells. The pull: the sky tears, the beam comes down out of the tear, blocks of the ground around the plinth are torn up and spiral round the beam faster and higher (the clients draw copies of the real blocks there; the ground itself stays), players within 28 blocks lift off and circle the beam, the air around the crystal bends like light round a heavy star (`shaders/post/lens`), the view is drawn in. The burst: everything is drawn in and stops, then the crystal bursts in slow motion, the obelisk breaks apart in the air, the spiral is flung out, the players are thrown outward and sink down slowly, the view is punched out. The return: the pieces of the obelisk fly back and join, the new tier is built, arcs of light leap from the pylons to the crystal, the players and the ground. The galaxy: the roll call, the fanfare, five volleys of fireworks; the torn sky stays open longer with every stage.
- The obelisk's own beam (`shaders/core/beam`) replaces the beacon's everywhere: a white core in a glow of its colour, threads of energy streaming up, a spiral and rings travelling along it, timed in real seconds so it stays smooth in slow motion.
- Three new sounds for the rite: the storm of the pull, the implosion before the burst, the burst itself.
- With an Iris shader pack in use the galaxy is drawn after the world, since the pack paints its own sky over anything drawn with the sky; the rite's post effects run after all of its geometry.
- `fewerFlashes` softens the flash, the shake, the lens, the arcs and the field of view punch.

## 0.15.6

- The clouds sit at 448 instead of 192, since the overworld builds up to 608 (`cloudHeight` in the client config). They are drawn with their own fog and far plane, so they spread across the whole sky instead of a small patch overhead.
- A client setting `fewerFlashes` for players sensitive to flashing light; the coming rite honours it.

## 0.15.5

- The champion of each pillar, the player who gave it the most, wears the crown on its pedestal: their head turns above the lines with their name under it, the skin fetched in the background.
- The gauge is a hollow column now, eight sheets on a ring around the item and the lines, so the pedestal's text stays readable through it.

## 0.15.4

- The gauges: above each pillar's pedestal stands a column of light in the pillar's colour, as tall as the pillar is full, so the balance of stone, tech and magic can be read at the obelisk itself. The pillar furthest behind flickers. The pedestal lines are a little larger.

## 0.15.3

- The sleeping stone has its own picture: after a day without a gift the lanterns, embers, pylons, arch stones, shards, the crown's glints and the paving's runes go out (every tier block carries `lit`), dust sifts down the trunk, one slow heartbeat sounds every thirty seconds, the hum is a murmur. The first gift after that is the awakening: the lights come back ring by ring from the plinth outward with a sound for each ring, runes run up the trunk, and everyone near reads "Der Stein erwacht".
- `/kw admin obelisk sleep` puts the stone to sleep for a preview; the next gift wakes it.
- The lantern's glass is dark in the base texture, so a lantern without its light looks out.

## 0.15.2

- The gift is a moment now. The item given flies from the giver's hand to the crystal (`GiftPayload` to everyone within eighty blocks), spinning, with a trail of light in its pillar's colour, and is taken in; the amount rises from the crystal in that colour, with the item's name for anything beyond a handful; a ring of light runs out over the pavement, wider for a bigger gift. Gifts from the intake or a feeder rise out of the plinth instead of a hand.

## 0.15.1

- The obelisk notices the players. Whoever looks straight at the crystal for two seconds from within thirty blocks is answered: the crystal flares towards them like a lens catching the light, runes drift their way and the stone whispers once (`obelisk.whisper`, synthesized like the other sounds).
- The crowd: the server tells the clients how many stand around the plinth. Three or more are greeted with a chord of chimes, one note per player, and a ring of runes; the shards, the ground rings and the signal grow livelier with the number.
- The whispers: when nothing has come in for ten minutes and someone is near, every two to four minutes runes drift down the trunk and the players nearby read which pillar is furthest behind.
- The arch stone drawn again: fitted stone with a sunk panel and a violet inclusion, instead of scribbled veins.

## 0.15.0

- Three blocks for the grounds, in place of the vanilla ones the tiers used: the paving, engraved slabs with a rune that glows faintly, for the inner ring of the pavement; the flagstone, two courses of fitted stone, for the outer ring and the third stage's ring; the shard, violet glass with cyan facets and a sliding light, on top of the arches. The shards shed a few motes.
- The masonry of the obelisk drawn again (`tools/textures/core.py`): the plinth's sides carry sunk panels under their brass crown and its top is laid in slabs, the trunk reads as fitted stone with corner pins and a cold seam, the tip, cap, band, intake mouth, pedestals and the board follow the same hand.

## 0.14.1

- The thin sky: from the second stage the veil above the obelisk is worn, and a faint patch of the galaxy shows through it day and night, growing with the stage and placed above the obelisk from wherever the player stands (the galaxy shader takes a `Center`).
- During the intake the four pylons fire their light into the crystal, brighter as the burst nears.
- At the burst, twelve cracks of light run out from the plinth across the ground, following the terrain, and fade while the obelisk reforms.
- The signal stands out more by day.

## 0.14.0

- The obelisk is seen from far away. The server tells every client where it stands and what state it is in (`StatePayload`), and the client draws the far effects from that: the signal, ribbons of the obelisk's colour that wind up from the crystal into the sky, higher and wider with every stage, faint by day and bright by night; the aurora; and during the rite the great beam, so a player on the other side of the map sees the column come down and the gold pillar rise.
- Rune rings on the pavement: two circles of glyphs and ticks turn against each other in the obelisk's colour, bright at night, and every gift makes them flare by its size.
- The torn sky has more to show whichever way one looks: two bands of dust and stars cross the whole sky, six planets hang around the viewer, two of them with rings that pass in front of the planet and hide behind it, and faint clouds fill the dark between.
- The fog of a high tier no longer turns the night sky to mud; the tint stays light after dark.

## 0.13.3

- Life on the plinth: ember stones breathe smoke and sparks, lanterns shed glowing motes, the crown sparkles, arch stones leak a little void, the brass glints now and then. Every three minutes a shard leaves its orbit, flies down to one of the pedestals, has a look and returns.
- `kw admin season json` carries `tier` and `slumbering` for the bot and the website.

## 0.13.2

- The rite in its final order: the sky tears open first, during the riser, the beam comes down out of the tear, and the burst runs in slow motion (the server drops to a quarter speed for ten of its ticks) with a white gold flash over the whole picture.
- The crystal notices who comes close: the shards hurry and the crystal leans towards the viewer.
- `bossBarRadius` in the config shows the goal's boss bar only near the obelisk; 0 (default) shows it everywhere.

## 0.13.1

- The obelisk has its own voice: a hum that loops and rises with the goal, a riser that carries the intake of the rite to the burst, the tear of the sky, and a fanfare for the roll call, all synthesized by `tools/sounds/synth.py`.
- Sneaking with an empty hand at the obelisk shows your ledger: what you gave per pillar and which item most, your rank among the hands, your daily offering streak.
- A hand deposit sends the item flying from the giver into the trunk. Lifting the hold before the event announces "Der Obelisk erwacht" to everyone with a flare, so the streams can turn to it.
- The third stage adds a third band of runes to the trunk. A preview tier left over from before a restart is taken back when the server starts.

## 0.13.0

- The sky tears open when a stage completes: every player in the obelisk's dimension sees a galaxy instead of the sky, drawn by the mod's own shader (a spiral with core, arms, dust lanes and star fields, three lit planets, one with a ring), opening from the zenith with a brass edge and closing again after twenty seconds per stage reached. While it is open the air darkens and the whole picture is graded cooler with a vignette (post shader `veil`). Late joiners get the open sky too.
- The rite's great beam: during the intake a column of light comes down from the sky into the crystal, after the burst a gold beam three blocks wide wraps the whole trunk and tightens back to the ordinary beam while the new tier is built. The burst and every huge gift send a shockwave over the screen (post shader `shockwave`: the picture is pushed outward in a ring with a brass glow) and shake the camera.
- The tiers are built from the obelisk's own blocks with glow layers: brass inlay for the paving lines, pylons with a cyan core and pulsing lanterns, ember stones with breathing crimson veins, arch stones with amethyst veins, a gilded crown with glinting glyphs. `tools/textures/tiers.py` draws them.
- Rune glyph particles rise from the rune bands, the pulse of a deposit and the intake of the rite.
- From the third stage the air near the obelisk takes the colour of its tier (amber, then violet, gold when done); from the fourth stage curtains of aurora hang over the obelisk at night, and players on the plinth weigh half.
- Shader packs (Iris or Oculus) may override the mod's shaders; the obelisk then falls back to what the pack allows.

## 0.12.0

- The obelisk grows with every completed stage: paving with brass lines, pylons with lanterns, an outer ring of blackstone with crying obsidian, buttresses of deepslate and amethyst climbing to the trunk, a crown of end rods under the cap. What stood there before is remembered and comes back on a rebuild. `/kw admin obelisk tier <n>` previews a tier, `tier auto` follows the goals again.
- When a goal completes the obelisk holds a rite, about forty seconds: everything freezes, the trunk lights segment by segment with a rising scale, the crystal bursts white with thunder and lightning on the tip and a title for everyone, a dome of light runs over the ground, the crystal reforms in gold while the new tier is built block by block, the wall is carved anew, the pedestals name the top three hands of each pillar, fireworks in the pillar colours, and a line about what the next stage brings. `/kw admin obelisk rite` rehearses it without completing anything.
- Deposits are answered by their size. Every item has its own note (the same item always sounds the same, more of it plays an arpeggio); a real delivery sends a pulse of light up the trunk; a large one gives the giver a title and tells everyone nearby; a huge one tells the server, with a ring of light over the ground. The crystal flares by the size of the gift.
- While the goal waits for the event the shards freeze, the crystal trembles and a heartbeat sounds every four seconds. The stone hums with a pitch and volume that rise with the goal. Every five to ten minutes a rune misfires. After a day without a gift the obelisk slumbers: the crystal sinks and slows, the boss bar says so, and the first gift wakes it with a flare.
- Daily offering: the first deposit of a player each day counts for a streak; seven days in a row light an ember that follows the player around spawn.
- Who gave what is kept per item, so pillar rankings and a personal ledger are possible.

## 0.11.0

- The crystal on the obelisk floats and turns above the tip with three shards circling it, and the beam rises from its point. Crystal, shards and beam take their colour from the goal: cyan while it runs and warming to gold as it fills, purple while it waits for the event, gold when it is done, a quiet blue-grey when nothing is active. A deposit makes the crystal flare. The server tells the top block the progress along with the pedestals.
- The rune bands are animated: the glyph pulses and a light runs through it. The crystal texture shimmers. Glowing motes rise from the runes, sparks drift from the crystal.
- `tools/textures/obelisk.py` draws the animated textures.

## 0.10.0

- Every screen sits on the same frame: a slate panel with a brass border, a header band with the name of the screen and a close cross, tooltips on every button, a short grow-in when it opens. The sprites come from `tools/textures/gui.py` and live under `textures/gui/sprites`, nine-sliced so they stay sharp at any size.
- The hub shows the five stages as a path of rings on the left, the running one breathing, and the selected stage on the right: its progress ring, its description and, while it runs, every item with icon, count and a shimmering bar, grouped by pillar. Hovering an item tells how much is missing. Clicking a stage shows it.
- The admin panel has the same frame with a tab rail, rings for the goals, player heads in the team and player lists, and a tooltip on every action.
- The whitelist screen shows the slots as a row of brass marks, the invited players in slots, and a styled name field. The language question is two cards.
- The hub payload carries each item's id and each goal's description for the icons and the text.

## 0.9.0

- The obelisk is nineteen blocks tall: a stepped 9x9 plinth, a 3x3 trunk with two glowing rune bands, a cap, the tip and the crystal. Four pedestals at the corners show the last item of the stone, tech and magic pillar and of any deposit, with the pillar's progress above it, and a trail of light runs from the pedestal to the trunk.
- The leaderboard wall carves the top contributors of the running goal into dark stone in gold letters; `/kw admin obelisk board` puts it up in front of you. The feeder zone grows to ten blocks.
- `/kw admin` opens a panel with five tabs: overview (season, test world, own bypass and game mode), goals, team, obelisk and players. Buttons run the matching `/kw` command as the player and show its answer; the ones that cannot be undone need a second click.
- The season is in preparation until `/kw admin season start` (or the panel) resets every goal, leaderboard and starter kit; players who were offline lose their goal stages on their next join. `/kw admin season json` for the bot.
- Text fits its column everywhere, the hub scrolls when the goals do not fit, and the screens no longer dim the background twice.

## 0.8.2

- Bosses on the list get more health and damage per player near them and, with two or more players, lightning, a shockwave and a rage every few seconds. The Chaos Guardian fight is explained once to a player who comes close.
- `/kw testworld` builds and enters the screenshot world; the rows come from `rows.json` in the pack, one row per tick. `/kw testworld rebuild` builds everything again, from the console as well.

## 0.8.1

- `/kw` opens the hub: the five goals with bars and the running goal's items, deposits from there. `/kw team` lists every streamer with slots, changes allowances, takes places away and moves players between streamers.

## 0.8.0

- The obelisk core builds a plinth, a step, the shaft segments and the crystal with a beacon style beam around itself; `/kw admin obelisk build` places it. Machines feed the obelisk through the intake block, credited to its owner; containers no longer become feeders.
- Inside the spawn protection, the zone around the obelisk (`feederRadius`) lets anyone place intakes, hoppers, pipes and belts and take back their own blocks.
- The client asks for the language after the first join. Bedrock, end portals, reinforced deepslate and the Cataclysm altars survive every explosion.

## 0.7.3

- `/kw menu` opens a screen with the slots, the invited players with heads and online dots, a remove button each and a field to invite the next one. `/kw` alone lists the commands with clickable lines; the slot messages are German.

## 0.7.2

- Owner, admin, streamer and member as scoreboard teams with the Nautical Ranks glyphs as prefix, so the badge shows in the tab list, above heads and in chat. The tab list header carries the season, the footer the running goal and the player count.

## 0.7.1

- A square around the overworld spawn (`spawn.radius`) where only operators build: no breaking or placing, no explosion damage, no mob griefing, no hostile spawns, no PvP. Containers next to the obelisk stay allowed.

## 0.7.0

- The obelisk gets a block of its own, unbreakable outside creative mode, registering itself when an operator places it. Every player receives a waystone and warp dust on the first join. Dimensions open with a stage (Nether with 2, End with 4). Player facing messages are German with translatable keys, and items in goals are shown by name instead of id.

## 0.6.2

- FTB Quests could fail to load a large quest book ("this.wrapped is null") when the entries of the reward tables pushed its object map over the fill limit while it was being read. Core makes FTB Quests read from a copy, so the size of the book no longer matters.

## 0.6.1

- The whitelist is only switched on for a dedicated server. In singleplayer the world kicked its own player as not whitelisted.
- Server list scanners that drop the socket during a status ping no longer fill the log with a sixty line stack trace about an unknown disconnect packet. Such a connection is closed quietly.

## 0.6.0

- Goal items can be `"fixed": true`: their amount stays the same whatever the player count. Meant for milestone items, where thirty and twelve players should both build the same eight.
- Goal items can have a `"weight"`: the points one item is worth on the bar (default 1). The bar, the hold point and the percentages count points, so eight milestone items can carry as much of a goal as a few thousand ingots. A deposit never pushes the bar past the hold point, which means milestones worth more than what is left before the hold wait for the event.
- `kw admin goals json` also gives each item's `weight` and a goal's `recent` deposits (the last twenty, newest first, one line per player and item within ten seconds) for the stream overlay on the website. They live in memory and start empty after a restart.
- Locked items are veiled: wherever items are drawn they get a dark cover with a question mark, and their tooltip says "???" and which stage opens them, like the unknown items of SevTech. The action bar messages do not name them either.
- JEI keeps the items of the next stage in its list, veiled, so everyone can see what is coming and look at the recipes. Later stages stay hidden until they are next.
- English names of the Kronwerke milestone items for the server, so the goals json names them.

## 0.5.0

- Locked items can be picked up again. Chapters dropped every item of a stage the player does not have out of the inventory once a second and refused to pick it up, so loot from chests and mobs lay on the ground until it despawned. Now, as in SevTech, a locked item can be carried and stored but not held, worn or used: one that lands in a hand or an armour slot is moved into the inventory, and only dropped when there is no room. The action bar says which stage it belongs to, and so does its tooltip.
- Using, placing or hitting with a locked item in hand is refused.
- German texts for these messages and for Chapters' crafting messages.
- `/kw test slots` and `/kw test audit` for checking this on a test server.

## 0.4.2

- Joining still froze the client for about eight minutes after 0.4.1. The rest was Chapters hiding every recipe that makes a locked item, fluid or chemical: it asks each of JEI's 400 recipe types, once for all items and once per fluid, and at every stage opening once per unlocked item. Those lookups are skipped. Locked things stay out of JEI's list and the server still refuses to make them; a recipe for one can show up under the uses of an open item.
- The log line after the stage locks now says how long they took: `Stage locks applied in ... ms`.

## 0.4.1

- Joining took ten minutes with this pack and ended in a timeout: Chapters hides every locked item in JEI with a call of its own, and each call rebuilds JEI's list of 25 000 ingredients. A client mixin batches those calls, so the stage locks reach JEI in one removal and one addition per ingredient type, and each item's stacks are looked up in an index instead of the whole list. Opening a stage had the same problem the other way round.
- Core is therefore installed on clients too. On the client it only does this; everything else stays on the server.

## 0.4.0

- `/kw admin bypass`: an admin gets every stage a goal grants, to test locked items, recipes and dimensions before the community gets there. `off` takes back the stages no completed goal grants. The state is saved with the goals, `bypass list` shows who has it on.
- RCON connections no longer log two lines each ("Thread RCON Client ... started" and "... shutting down"). The launcher and the bot connect every minute, which flooded the console. Warnings and errors from RCON still show.
- Rotated server logs (`logs/*.log.gz`) are deleted after `privacy.logDays` (30) days, checked at every start. They hold the names and addresses of everyone who joined.

## 0.3.0

- The obelisk: any block at spawn, set with `/kw admin obelisk set <pos>`. Right click hands in the held stack, sneak and right click everything that fits. No new block, clients need nothing.
- Feeders: a container placed next to the obelisk counts for the player who placed it. Every two seconds the mod empties what the active goal can take, so factories can pay into the goal. Radius, feeders per player and interval are in the config.
- `/kw admin obelisk info|clear|feeder|unfeeder|drain`.
- Deposits can be credited to a player who is not online.

## 0.2.0

- Goals have pillars (tech, magic, anything) and every item of every pillar has to fill.
- Goal amounts scale with the number of active players when the goal becomes active. Play sessions are recorded for that.
- Hold point: a goal stops taking deposits at a set fraction until an admin opens it for the event.
- Starter kits per goal, given once to every player after completion, late joiners included.
- `/kw goals` shows pillars and per item progress. New admin commands: `goal open`, `goal rescale`, `active`.
- Goal progress is set per item: `/kw admin goal progress <goal> "<item>" <n>`.
- Chapters stages per goal, granted on completion and on login.
- `/kw admin invite|revoke <streamer> <player>` and `/kw admin goals json` for the Discord bot over RCON. Answers start with `OK` or `ERR`.
- `/kw admin grant <player> [slots]` and `/kw admin ungrant <player>`: a place on the whitelist without a streamer's slot, with slots of the player's own (the config default when left out). For streamers and Season 1 players. Taking it back also frees every slot the player gave.
- `/kw test`: server side test players for exercising goals without a client. Off unless `testCommands` is set.

## 0.1.0

First version.

- Whitelist slots per streamer: `/kw invite`, `/kw revoke`, `/kw slots`. Admins set base and bonus slots.
- Community goals from `config/kronwerke/goals.json`: item or tag, amount, prerequisites, commands on completion.
- `/kw deposit`, `/kw goals`, `/kw top`, boss bar with the active goal.
- The vanilla whitelist is turned on at start when `enforceWhitelist` is set.
