# The scavenger hunt by train (event mode)

An evening of about 90 minutes for 20 to 30 players in a void world. The stations are boxes
(32 x 32 excerpts of real terrain) far apart, each with a puzzle and a train car. Everybody
meets somebody new at every station, two at a time (three when one would be left over), and
solves a puzzle each holds a piece of. Solving opens the car's door; the pair steps in, the car
"drives into a tunnel" (the view goes dark for a moment) and the players are in a travel car
somewhere else, built the same, with landscape sliding past the windows. While they ride, each
gets a new partner they have not met. The train arrives when everybody in it has one: each
steps out at their own next station, at the moment their new partner does. The finale brings
every train back to the lobby, where the treasure opens when everybody has brought their last
piece.

The rules in detail are in `event/logic/Hunt.java` (pure, without the game); the tests in
`src/test/java/de/kronwerke/core/event` play whole evenings through.

## The event world

The evening runs in `kronwerke:testworld`, the pack's void dimension; every position in the
event's files is in it unless it names another `dim`. Players join the server's own world and
are taken to the lobby of the event world at once, also when they come back after a
disconnect (and every player, admins in spectator and names in `exclude` apart, plays in
adventure mode until `/kw event stop`). Layout of the live world: lobby origin -31 77 -3
(spawn 0.5 80 0.5), 20 station boxes with origins x 200, 500, 800, 1100, 1400 and z -450,
-150, 150, 450 at y 64, the travel car yard x -1000..-200, z -600..600, the scenery strips at
z 1000..1300.

## The flow

1. **Lobby.** Everybody spawns at the lobby (`lobby` in event.json). Until the finale they stay
   in the `area` of lobby.json (the hall and the platforms, not the treasure). `/kw event start` pairs
   everybody and gives each pair a train at the lobby's platform: the entry doors of the lobby
   cars open, a pair's train leaves (tunnel, then the travel car) once both stand in a lobby car,
   or after `lobby_board_timeout` with whoever is not in taken along.
2. **Ride.** At least `min_ride` seconds. A rider gets out once they have a partner and
   everybody in their train has one too (or their partner already waits at the station, or
   `ride_max` is over). A ready rider waits in the train until their partner's train is ready
   as well (at most `hold_max`), so both step out at the same moment. Who has no partner yet
   rides on until somebody is free. The partner logic is the live pairing of before: the one
   free longest first, nobody met twice while somebody new can come (a repeat only after both
   waited `repeat_after`, and not while somebody new to them is at a puzzle and free soon).
3. **Arrival.** Each player is moved into the station's car at the same place in it, looking
   the same way, moving the same way. When the whole group is there, each member's own exit
   opens (the first member's on one side, the second's on the other, a third's is the entry)
   with their name over it, and closes again once they are out.
4. **Puzzle.** Every member sees their own piece in the book. Solving opens the entry door;
   the group steps in and rides on (step 2). Who does not step in within `board_timeout` is
   taken along. A partner who leaves the game: the other rides on and gets somebody else.
5. **Finale** (`finale_at`, or `/kw event finale`): pairs at a puzzle finish it, everybody
   else rides to the lobby (one of its cars) with their last piece. The treasure chest appears
   (`chest` in treasure.json); it opens when everybody stood within `radius` of the treasure,
   or at the end of the evening (`minutes`) whoever is still missing. A piece brought stays
   counted when its player leaves. `where` (a text) tells the players where the treasure
   stands, in the finale message and in the book. Five minutes before the finale everybody is
   told; in the last three minutes before it no new meeting is formed.

Voice chat (Simple Voice Chat, optional): everybody in a station's box or a train hears only
their own group (an isolated group of the voice chat, "Station 09" or "Zug 3 nach 09" in its
panel). Players neither leave it nor get into another one; operators go in and out of all of them
and travel along with the group they are in. In the lobby everybody talks as
usual. `"voice": false` in event.json turns this off. A commentator can listen to a group
(see "The commentator mode").

## The shapes the owner builds

- **The car** (`car.nbt`): 13 long, 5 high, 7 wide; floor at y=0; inside air x 1..11, y 1..3,
  z 1..5; three iron doors in the wall z=0 (the station's side), lower halves at x=2 (exit
  west), x=6 (entry), x=10 (exit east), y=1; a window band at y=2 on both long sides. Every car
  of the evening (lobby, stations, travel) is this file, turned any way. Another car: set
  `"car": {"half_width", "half_length", "height", "door_across", "entry", "exits"}` in
  event.json (blocks from the middle floor block; the defaults are the car above).
- **The lobby** (`lobby.nbt`, 63 x 19 x 32): spawn, the finale circle round the treasure's
  plinth, the platform with four car slots (car origins x=4, 18, 32, 46, y=2, z=23).
- **A station box**: 32 x 32 of terrain, the car at one edge with its door wall facing into the
  box (the ground of the box at the car's floor height, so the doors open onto it). Boxes,
  travel cars and the lobby at least 300 blocks apart (players must not see or hear each
  other; the voice chat groups are there as well).
- **Travel cars**: as many as trains can run at once, about half the players (10 for 20; the
  simulation used at most 9 of 10). Anywhere in the void, 300 blocks apart.

## Registering in game

All from where the admin stands or looks; each command writes the files and reads them again.

| Command | Does |
| --- | --- |
| `/kw event lobby here` | the lobby spawn: where everybody starts and comes back |
| `/kw event lobby place` | builds the lobby from `lobby_template` (kwevent:lobby) so its spawn is the lobby, puts `car_template` (kwevent:car) into its four car slots and registers them |
| `/kw event lobby car` (`clear`) | looking at a door of a lobby car (best the middle one): one more car at the platform |
| `/kw event car add` / `list` / `remove <n>` | looking at a door of a travel car: one more travel car; refused within 100 blocks of another |
| `/kw event car place <n> [structure]` | places n more travel cars (`car_template` of event.json, kwevent:car by default) on the yard of the event world, 100 blocks apart, and registers them |
| `/kw event station add <id>` | a new station (or its exit point moved here); writes a puzzle to fill in |
| `/kw event station car <id>` | looking at a door of the station's car |
| `/kw event station origin <id>` | standing on the block that is `~ ~ ~` of the station's commands and conditions |
| `/kw event station anchor <id> <name>` | looking at a block: a named spot of a puzzle (button, plate, chest, target) |
| `/kw event station door <id>` (`clear`) | looking at a block: an extra door block (a gate) that opens with the entry |
| `/kw event station check <id>` (or `all`) | what is registered, whether the car is built like the first one, the puzzles, whether every function it calls is loaded, whether the blocks its conditions look at stand, and which conditions hold right now |
| `/kw event station prove <id>` (or `all`) | plays every variant of the station by itself: checks on paper that every placeholder is filled, then loads the box, runs the setup, makes every condition true with the real blocks and waits for "solved", for two and for three players. Run it after every change and before the evening (not while the hunt runs). `prove result` shows the last result again |
| `/kw event try <station> <player> [<player>]` | two people at a station, without the evening and its train: with one name you and that player, with two names those two. Also for names in `exclude`, in creative or in spectator. `09.3` is the third variant; the first one named has part A. Solved, skipped or `try stop`: both are back where they were, with their own inventory and mode, and everything is put back. Only while no hunt runs; the others on the server wait in the lobby |
| `/kw event test run <stations> [every\|<n>]` | the evening played by players without a client: `all`, one station or several (`02+05`), one drawn variant each, `every` variant or the n-th. A pair walks from the lobby into the train, rides, gets out, does what the station's walkthrough says with its own feet and hands, and walks back into the train. It reports what a person would run into: a wall, a lever out of reach, a door without collision, a win that is not noticed, the line of the `area`. Only while nobody plays. `test run result`, `test run stop`; the results also in `kronwerke/event/test-run.txt` |
| `/kw event station compare <id>` (or `lobby`, `all`) | every block of the world against the structures the build function places, by kind and place, and the blocks in the files the game does not know (it places air for them); weather, grass and the train at the platform are left out. It also names the item frames that hang twice, in a block or on nothing. All differences in `kronwerke/event/compare-<id>.csv`. Repair with `station build <id>` |
| `/kw event station reach <id>` (or `lobby`, `all`) | every place a body gets to on foot from where the players are set down, within the `area`; names the places without a way back and the void. A map in `kronwerke/event/reach-<id>.csv` |
| `/kw event station build <id>` (or `lobby`, `all`) | runs the `build` function from its origin, one structure a second (a few minutes for `all`, the result comes in the chat and the log), then puts `car_template` where its car stands |
| `/kw event station place <id>` (or `all`, `lobby`, `cars`) | only the car (`lobby`: the cars at the lobby's platform, `cars`: the travel cars): `car_template` where the station's car stands, turned to its front |
| `/kw event scenery refresh` | reads every strip of scenery.json from the world again |
| `/kw event scenery capture <id> [length width height depth]` | standing on the track line of a piece of real terrain, looking along it: a landscape taken right there (default 96 x 48 x 32, 8 deep) |
| `/kw event scenery list` | the landscapes there are |
| `/kw event station walls <id>` | barrier walls round the box, only where there is air |
| `/kw event treasure here` | the treasure's place (the middle of the finale circle) |
| `/kw event tp lobby`, `tp car2`, `tp <station>` | into the middle of that car |

A car is found from the door looked at and the car's shape; every car is compared with the
first one registered, so a car built differently shows ("12 of 455 blocks differ").

Example, a station `brunnen` whose box is built and whose car stands at its south edge:

```
/kw event station add brunnen          (standing in the box where a player should land without a car)
/kw event station car brunnen          (looking at the middle door of the car)
/kw event station origin brunnen       (standing on the box's north-west ground corner)
/kw event station anchor brunnen fass  (looking at the barrel)
/kw event station check brunnen
```

Then write the puzzle into `kronwerke/event/stations/brunnen.json` and `/kw event reload`.

## Where the data lies

```
kronwerke/event/
  event.json            the rules of the evening (timings, title, items)
  stations/<id>.json    one file per station: exit point, origin, car, anchors, its puzzles
  trains.json           the lobby's cars and the travel cars (written by the commands)
  treasure.json         where every trail ends, the words of the last pieces, the chest
  lobby.json            the lobby's build function and origin, and the area before the finale
  scenery/<id>.nbt      the landscapes outside the windows (written by scenery capture)
  state.json            written by the server: who met whom so far (survives a restart)
  bench/                written by the server: the measurement of the evening
```

The example is `event/` in this repository. Texts are a string or `{"de": ..., "en": ...}`.

The same files can come from datapacks (the pack's `kubejs/data`): `data/<any
namespace>/kronwerke_event/stations/*.json`, `scenery.json`, `treasure.json`, `trains.json`. They
are merged with the folder, a file in the folder winning over the datapack's of the same name.
Only `kronwerke/event/event.json` in the server's folder makes a server run the hunt, so a
server that carries the pack without that file runs nothing. `/kw event reload` and `/reload`
both read everything again.

## event.json

All keys are optional; these are the defaults (seconds unless named otherwise).

| Key | Default | Meaning |
| --- | --- | --- |
| `title` | Winterjagd | name in the boss bar, the book and the lines |
| `minutes` / `finale_at` | 90 / 75 | length of the evening / minute of the finale (0: only by command) |
| `min_ride` | 30 | the shortest ride |
| `ride_max` | 120 | after this long a rider with a partner gets out even if somebody in the train has none |
| `hold_max` | 90 | a ready rider waits this long in the train for the partner's train, then waits in the car |
| `board_timeout` / `lobby_board_timeout` | 60 / 120 | after this long a waiting train leaves, taking along who did not step in |
| `trio_after` / `trio_window` | 20 / 60 | the odd one joins a pair (not there yet, made within the window) as the third |
| `arrive_timeout` | 90 | a partner not there this long after the other is let go; the other rides on |
| `travel_timeout` | 360 | nobody of a pair arrived in this time: both get somebody else |
| `hint1_after` / `hint2_after` / `solution_after` | 240 / 360 / 480 | the first and the second hint are offered; then the solution is shown and the station counts as solved with help |
| `skip_after` | 150 | this long at a station a group may ride on without the solution ("Weiterfahren" in the book, `/jagd weiter`; every member has to press it). It counts as solved with help. 0: never |
| `repeat_after` | 180 | two who met before are paired again only after both waited this long |
| `revisit_after` | 90 | a station somebody saw before only after this long, with another riddle |
| `afk_after` | 120 | a player who did not move or look around this long is not paired |
| `voice` / `scenery` | true / true | the voice chat groups; the landscape outside the windows |
| `scenery_speed` | 12 | blocks per second the landscape passes |
| `piece_item` | minecraft:amethyst_shard | the last piece every player carries in the finale |
| `car_template` / `lobby_template` | kwevent:car / kwevent:lobby | the structures `car place` and `lobby place` build |
| `lobby` | none | the lobby spawn; its `dim` is the default dimension of every position |
| `exclude`, `bench`, `on_start`, `stations_planned` | | as before |
| `opens` | | when the door opens, like `2026-12-18T19:30` (Berlin time): until then only operators and the names in `exclude` get in, everybody else on the whitelist reads when. Empty: open at once |

For a test with four to six players, `"repeat_after": 60` keeps the rides short (with five or
six everybody has met everybody after half an hour).

## A station: stations/&lt;id&gt;.json

```json
{
  "name": {"de": "Das Lampenhaus", "en": "The Lamp House"},
  "pos": [3000.5, 101, 10.5],
  "origin": [2984, 100, -16],
  "box": 18,
  "car": {"x": 3000, "y": 100, "z": 19, "facing": "east"},
  "anchors": {"fass": {"pos": [2986, 101, -14], "name": {"de": "das Fass", "en": "the barrel"}}},
  "riddles": [ ... ]
}
```

`pos` is the exit point (also where a player stands when the station has no car), `origin`
the block the commands and conditions count from (the box's north west corner at ground
level), `box` the half size of the box (for the status and to catch who falls off), `car` the
middle floor block of its car and which way it runs (written by `/kw event station car`).

Optional per station:

| Key | Meaning |
| --- | --- |
| `family`, `difficulty`, `minutes` | for the order: the pairing prefers, after "nobody met twice" and "nobody waits", a first station of difficulty 2 or less, never the same family twice in a row, no two of difficulty 3+ in a row, difficulty 4 not before the third station, and after minute 60 stations of 5 minutes |
| `spawns` | `{"A": [x, y, z, yaw], "B": [...], "C": [...]}` from `origin`: a box split in halves; each member steps out on their side (a third without a spawn goes with A) instead of through the car's exits |
| `area` | boxes the players may walk in, two corners each, from the origin: `[[[x, y, z], [x, y, z]], ...]`; whoever leaves them is put back where they last stood inside. Without it they may go everywhere |
| `take_back` | item ids taken from every player who leaves the box (presents' contents, snowballs, ingredients); the hunt's own items always are |
| `hint1_after`, `hint2_after`, `solution_after` | this station's times instead of event.json's |
| `build` | the function that builds the box (`kwevent:build/01`), run from `origin` by `/kw event station build` |
| `enabled` | `false`: a spare, written down and not played |
| `doors` | extra door blocks (a gate in a divider) that open whenever the train is boarded |

The car's own doors: when the group is together, each member's exit opens (A west, B east, C
the entry) with their name over it; on solve all three doors (and `doors`) open for boarding.
`/kw event station walls <id>` puts barrier walls round the box (only where there is air).

### Puzzles

`riddles` are two or three variants that go round, so a stream that showed one does not give
away the next group's. Each has `pieces` (one per member: A, B, and C for a third, who gets
the first piece where there are only two), `hints` (two: the first after `hint1_after`, the
second after `hint2_after`), `solution` (shown after `solution_after`, the station counts as
solved with help), `on_solve` (commands run once when it is solved, a celebration) and a `type`:

| type | Solved when | Keys |
| --- | --- | --- |
| `answer` | the answer is typed in the book (or `/jagd antwort`) | `answers` |
| `buttons` | every member's own button (or lever) is used within `window` seconds of the others | `buttons`: anchors; each member is given one at random per visit |
| `item` | the item hidden in the box (at a random `hide` anchor, into it where it holds items) is brought to `target` (put into it, or used on it) | `item`, `hide`, `target` |
| `plates` | `count` plates drawn per visit are down at the same time | `plates`, `count` |
| `all` | all `conditions` hold at once, for `hold` ticks | `conditions`, `hold` |

Conditions of `all` (positions from `origin`): `{"block": [x,y,z], "is": "minecraft:lever",
"state": {"powered": "true"}}`, `{"signal": [x,y,z], "min": 8}`, `{"container": [x,y,z], "item":
"minecraft:apple", "count": 2, "component": "..."}`, `{"player": "A", "area": [[x,y,z],[x,y,z]]}`
(A, B, C, "B|C" for B or a third, or any), `{"entity_item": "minecraft:apple", "area": [...], "count": 1}`, `{"gift": "lotte", "item": "minecraft:cookie"}` (one of the presents of `gifts` is packed, holds that and has that person's name on it), `{"dug": [[x,y,z],[x,y,z]]}` (somebody dug there with the item of `dig`).

Drawn anew for every visit and usable in pieces, hints, answers and conditions: `"code": 4`
gives `{code}` and its digits `{c1}` to `{c9}`; `{mine}` and `{partner}` are the anchors given
to the member and to the others (buttons, plates), `{hidden}` and `{target}` the item's places.
`variants` (each `{"vars": {...}, "setup": [...], "reset": [...]}`): one is drawn per visit,
its words (`{color1}`, any name) go into the texts and conditions, its `setup` commands run
from `origin` when the group is together (place blocks, fill chests, write signs) and its
`reset` commands when the visit ends. `setup`/`reset` on the riddle run for every visit. All
commands run with full rights, positioned at `origin` in the station's dimension, so a
datapack of the event world works from them (`function kwevent:...`, `place template
kronwerke:...`), and every placeholder is filled in commands as in texts.

What makes a puzzle easy to follow, on the riddle and all optional:

| Key | Meaning |
| --- | --- |
| `goal` | one line that says what to do ("Sechs Geschenke richtig packen"), in the corner of the screen the whole visit |
| `progress` | `true`: the corner counts the conditions that hold ("Geschafft: 2 von 4") |
| `line` (on a condition) | the name of one of the variant's `texts`: where that text stands in a piece as a line of its own (`- {r1}`), the book shows a box before it, ticks it and strikes the line through once the condition holds |
| `deposit` | blocks (from `origin`) that take a wanted item by a right click with it in hand and put it into the container the conditions look into; anything else is refused and said so |
| `gifts` | `{"places": [[x,y,z], ...], "names": {"lotte": {"de": "Lotte", "en": "Lotte", "also": ["Lotte"]}}}`: presents the players unpack (a right click, by anybody) and pack again with the present's own screen. Every packing is answered at once: right, wrong thing, unknown name, no name. A right one stays closed. Upper and lower case, words around the name ("for little Lotte") and small typos do not matter (one slip in a short name, two from six letters on); `also` lists everything that counts as the name. While such a riddle runs nobody can throw, drink or use up the things in hand |
| `dig` | an item: a right click on soft ground with it in hand digs. Wrong places answer "nothing here" and make the digger wait three seconds |

A piece is short: where, then what to do, at most 480 letters (a test holds the stations of the
pack to it). A present of Supplementaries in a box unpacks by a right click into the hand; its
screen for packing and naming opens only for the presents of a riddle with `gifts`.

A group is at its station only when the box is ready: it is held loaded from the moment the pair
is formed until the visit ends, the setup waits until its entities are there too, and markers an
earlier visit left twice are removed. The scoreboard switch of the datapack (`#on kw.t`) is set
when the hunt starts. When one of three leaves, the others take over the roles A and B.

Typed answers are compared without case, spaces and punctuation (so 19:52 is 1952), umlauts
written out ("Schlüssel" is "schluessel"); after a wrong answer the next one counts only five
seconds later.

### The puzzle drafts' form

A station may also be written as the puzzle drafts are (`event/stations/NN.json` of the
datapack job): it is read when it has `solve` and `pieces` per role. Every position counts from
the box's north west corner at ground level (`origin_abs`, or `box.origin`, in `box.dim`); `size`
gives the box; the car is car.nbt placed at `car.origin` with `car.rotation` (none, clockwise_90,
clockwise_180, counterclockwise_90; car.nbt lies along x with its doors on its north wall);
`spawns` are block positions per role; `solve.conditions` are `block_state` (pos, block,
properties), `players_in` (roles, area), `container` (pos, item, count), `item_in` (item, area)
or `answer` (answers), with `solve.hold_ticks`; `setup` is a macro function called with the
drawn variant's `args` as its compound, `reset` a function, `on_solve` commands, `cleanup_items`
the items taken back; `pieces` `{"A", "B", "C"}`, `hints`, `solution`; a variant's `text` holds
words per language for the pieces, hints and solution, its `args` the words for everything
(`{name}`). `tools/event/Convert.java` writes such drafts in the form above.

## Scenery

The landscapes are strips of real terrain standing as blocks in the event world, listed in
`kronwerke/event/scenery.json` (the example in `event/scenery.json` is the live layout):

```json
{"strip1": {"dim": "kronwerke:testworld", "min": [0, 64, 1000], "size": [160, 40, 24], "axis": "x", "train_eye_y": 73}}
```

`axis` is the way the track runs, the track runs along the middle of the strip, and
`train_eye_y` the height of the eye of a player standing in the car (so the car's floor block
is 3 below it); `floor` (height of the floor block above `min`) can stand instead, and without
either the ground under the middle line counts. The server reads each strip from the world
once (at its start when the strip changed, and with `/kw event scenery refresh`) into
`scenery/<id>.nbt`; every game fetches these from the server like the villagers' files and
draws the strip itself, baked once, sliding past the car's windows. The strip's ends do not fit
each other, so every second copy is mirrored (the strip runs there and back), end meeting end.
The car's own lane (above its floor, as wide as the car) is left out, and the land on either
side is moved 6 blocks away from the car, so its near edge stands at least 6 blocks from the
windows; the ground under the middle line fills the gap as the track's bed. The server holds no
entity and no block for it and sends nothing while the trains ride; trains take the landscapes
in turn.

## The version line

In the lower right of the title screen (over the copyright line), the lower left of the pause
menu and the lower right of the loading screen, small and grey: "Kronwerke 1.0.3 · Core 1.0.3 ·
1a2b3c4", the pack's version from `kronwerke/pack.json`, Core's version and the commit of the
Core build (written into the jar's manifest as `Kronwerke-Commit` by the build; "dev" when the
game runs from the sources). A button in the way pushes it up.

## Commands for the evening

| Command | Does |
| --- | --- |
| `/kw event` or `status` | phase, minute, how many are in the lobby, in a box, in a train, at a door; every busy station (who, since when) and every train (who, how long, where to) |
| `/kw event start`, `pause`, `resume`, `finale`, `stop`, `reset`, `reload` | as before |
| `/kw event players` | every player: state, where, partner, contacts, rides |
| `/kw event pair`, `pair <a> <b>`, `never <a> <b> [off]` | as before |
| `/kw event pair <a> <b> <station>` | pairs the two at this station: how a station is tried out with a friend |
| `/kw event solve <station or player>` | the safety net: the puzzle there counts as solved now, the doors open |
| `/kw event test bots <n>`, `test clear` | stand-in players who solve after a minute (only with `testing.testCommands`) |

The players have `/jagd` (`/hunt`): the book, `/jagd antwort <text>`, `/jagd tipp`, `/jagd
fertig` (looks at the puzzle now and says what is missing; the button "Prüfen" in the book) and
`/jagd weiter` (rides on without the solution, see `skip_after`).

While the hunt is on (`EventMode.here()`), no stage lock applies on this server: the stations hand
out what they need. `/kw admin bypass` is not needed here. The event server stands on its own:
neither of the two reaches the main server.

## Players played through text (/kw play)

For a test of the whole evening without games: each `/kw play` player is a server side player
(the load test's bot, `event/EventPlay`) that somebody steers through the console, one command
at a time, and reads the answer. It is a participant like anybody (adventure mode, the trains,
the doors, the timeouts, the finale and the treasure's radius); unlike `test bots` it solves
nothing by itself. It knows only what a player knows: the answers give the corner of the
screen, the boss bar, the book, every line, title and bar over the hotbar it was sent, what
others said near it, the map from above, the picture straight ahead and the things in sight
(line of sight from the eye; glass lets it through, walls do not; a chest or a mod's box shows
its contents only once opened; barriers are not seen). Only with `testing.testCommands` (or a
standalone server), op level 2. Every command counts as the player being there (`afk_after`).

| Command | Does |
| --- | --- |
| `/kw play join <name>` / `leave <name>` / `list` | a player of that exact name in the lobby; out again (also `<name> leave`); who plays |
| `/kw play <name> look` | short: where, which way, what to do now, the bar, every line since the last call, the things that changed, those within 6 blocks and those new in sight, the inventory (about 1200 letters plus the lines) |
| `look map` | the map from above (25 x 25 round the player, north up, rows nobody sees left out, with the legend of what it shows: walls, floor, steps, fences, doors, ladders, water, how deep it goes down, coloured blocks as letters, the partner and others) |
| `look front` | the picture straight ahead along the nearest of the four directions: each letter the first block seen there, up to 32 blocks (walls with lamps, wool, targets, levers) |
| `look all` | everything in sight up to 32 blocks: buttons, levers, plates, doors, signs with their text, lecterns, containers, lamps, ladders, item frames with item and turn, things on the ground, armour stands, players; a button or target with the coloured block it sits on; the inventory |
| `book` | both pages of the book |
| `walk <x> <z>`, `walk <x> <y> <z>` | walks there on foot (a way within 48 blocks over what the eye sees: jumps one block up, ladders, swimming, no closed doors, no invisible floor); answers at once, the walk takes its seconds |
| `go <n\|no\|o\|so\|s\|sw\|w\|nw> [blocks]` | straight that way without a plan, as one holds the key: over what holds (also an invisible bridge), into the water where nothing does |
| `turn <yaw> [pitch]`, `face <x> <y> <z>` | looks that way (yaw 0 south, 90 west, 180 north, -90 east) |
| `use <x> <y> <z>` | right click on the block (4.5 blocks, in reach of the aim; glass in front is clicked instead): buttons, levers, doors, chests, lecterns, presents |
| `use` | right click into the air with what is in the hand |
| `throw <x> <y> <z>` | throws what is in the hand (snowballs) at the block, aimed as one learns to aim |
| `take <slot> [count]`, `put <slot> [count]`, `close` | with a container open: take out of its slot, put in from the inventory's slot (1 to 9 the hotbar), close it |
| `frame <x> <y> <z>`, `frame-take <x> <y> <z>` | right click on the item frame there (put the held item in, or turn it), punch the item out |
| `hold <1-9>`, `drop [count]`, `pickup`, `stand`, `jump` | the hotbar slot in hand; drop from it; walk over what lies within 2 blocks; stop; jump |
| `answer <text>`, `hint`, `done`, `skip` | `/jagd antwort <text>`, `/jagd tipp`, `/jagd fertig`, `/jagd weiter` |
| `say <text>` | speech as the voice chat carries it: in a box or a train to the own group, in the lobby to everybody within 24 blocks; lands in the listeners' next answer |

Every action answers with what happened, where the player is now and what is new since the last
call; lines that do not fit wait for the next call. Block names other than Core's own come in
the server's language (English).

## What a player sees

- Titles in the event's font (Young Serif, SIL Open Font License, in Core's assets): "Steig
  ein!", "Neuer Partner" with the name, "Gefunden!", "Gelöst!"; lines in the chat.
- The book: where they are (train, station), the partner, the people met; at the station the
  piece only they see, the hint, the answer field for an answer puzzle.
- The corner of the screen: what to do now, the next stop, the partner and whether they are
  there, the contacts. No arrow.
- In a train: the landscape, the rolling of the wheels and the rail joints, a slight sway.
- Adventure mode in the lobby, the boxes and the trains (given back as survival at the stop).

## The commentator mode

For whoever comments the evening on a stream (`event/EventCast.java`, `client/event/Caster.java`).
A player on the event server who is in spectator mode and is an operator or a name in `exclude`
is a commentator. Leaving spectator mode (creative, survival) ends it at once: the own camera,
no overview, nobody's voice; going back to spectator starts it again, always with the own, free
camera. A commentator never plays: the hunt, the trains, the
doors (a spectator in a door does not keep it from closing), the treasure and the voice groups
count only its players, and a name in `exclude` stays out of it in every game mode. An operator
who is not in `exclude` plays again once out of spectator mode, as before.

A commentator is anonymous: while in the mode they are off the other players' tab list (also for
whoever joins later). Back in creative or survival they are listed and seen like anyone, and are
moved up out of the blocks the camera stood in (the wall of a car, a room), so they stand in the
open; with `event.casterOutToLobby` they go to the lobby's spawn instead.

- **The overview** (upper left, Up arrow): the title, the minute, how long until the finale
  (or the pieces at the treasure), and every group of the hunt with its names, each with
  contacts and solved stations, and where it is: Lobby, steigt ein, im Zug nach X, wartet an X,
  an Station X seit m:ss, Rätsel gelöst, im Zug und sucht Partner, Finale. Groups are sorted by
  the first name in them; the followed one is marked. The server sends it once a second.
- **Following**: the camera sits on a player as with `/spectate` and goes after them when the
  train takes them into another dimension. Any key to walk, jump or sneak lets go of them again.
  The mouse wheel sets how fast a spectator flies, also while following; it can no longer be
  turned down to a standstill. While following a rider the game shows the travel
  car as the rider sees it (snowstorm, snow, landscape, wheels, tunnel), and the line at the
  bottom says "Folgt: Anna (Partner: Ben)". The rider's piece of the riddle, hints and answers
  never reach the commentator's game; the corner of the hunt and its book are not shown. What
  of the view is passed on is listed in `EventCast.SHOWN`: whatever the stations' own view gets
  later (their snowstorm in the train's world) is added there to be seen by the commentator too.
- **Listening**: the voices of the followed player's voice group are passed on to the
  commentator alone (Simple Voice Chat). The commentator is in no group, so nobody sees them in
  a group list, and nobody of the group hears them. It moves with the camera to the next group.
  In the lobby (no groups) there is nothing to pass on.

| Command | Key (category "Kronwerke Kommentator") | Does |
| --- | --- | --- |
| `/kw cast next`, `prev` | Right, Left arrow | the next or previous player of the overview's order (only who is online) |
| `/kw cast follow <name>` | | that player |
| `/kw cast free` | Down arrow | the own camera again, a few steps behind the followed player (sneak leaves it in their place) |
| `/kw cast lobby` | | the own camera over the lobby |
| `/kw cast station <id>` | | the own camera over the station's box, looking at it |
| `/kw cast listen on`, `off` | none set | listening to the followed group |
| | Up arrow | the overview on or off |
| `/kw cast` | | whom the camera follows, whether listening, the commands |

Settings: `event.casterMode` (on), `event.casterAutoListen` (off: listening starts only by
command or key), `event.casterHidden` (on: off the tab list) and `event.casterOutToLobby` (off) in `kronwerke-common.toml` of the server; in `kronwerke-client.toml` of the
commentator's game, section `commentator`: `overview` (shown from the start, on), `thirdPerson`
(following starts behind the player instead of through their eyes, off), `followLine` (on).
F1 hides the overview and the line with the rest of the interface.

## The measurement

As before (every ten seconds into `bench/<date>.csv`, players into `-players.csv`, spark
profiles per phase, the summary at the stop), with the counts in the lobby, in the boxes, in
trains and at doors in every line. While the hunt runs a line is named `boxes` or `trains` by
where most players are, so the summary shows arrive, boxes, trains and finale apart.
