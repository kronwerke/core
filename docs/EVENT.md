# The scavenger hunt (event mode)

An evening of about 90 minutes for 20 to 30 players. Everybody follows a trail of their own.
At every station exactly two players meet (three when one would be left over) and solve a
riddle that needs both: each sees a different piece of it. After solving, each gets a new
clue to a different station, where somebody new waits. All trails end at the treasure, which
opens only when everybody has brought their last piece.

Nobody waits on a schedule. Whoever becomes free (at the start, or after a station) is paired
at once with somebody free they have not met, the one free longest first, and both are sent to
a free station about as far for one as for the other. Stations are taken in turn, so the
players stay spread over the world. The rules in detail are in `event/logic/Hunt.java`; the
tests in `src/test/java/de/kronwerke/core/event` play whole evenings through.

## How many stations

The evening is planned with 16 stations for 20 to 30 players: one pair per station at a time,
so at least half as many stations as players, and enough that nobody runs out of new ones. The
tests play the evening through (`HuntSimulationTest`): 30 players for 90 minutes with 16
stations meet on average 15.7 different people each (9 to 19), see 12.4 stations, nobody meets
the same person twice, a station is seen twice 5 times in the whole evening, and nobody stands
with nothing to do for more than the 20 seconds before a little task. With 12 stations a third
of the meetings become threes and players run out of new stations after about seventy minutes.

Snippet spots for the little tasks: three or four around every station, placed with
`/kw event snippet add` where they are hidden.

## Where the data lies

Everything is in `kronwerke/event/` in the server's folder. Its example is `event/` in this
repository (two stations written out). `/kw event reload` reads the folder again while the
evening runs; a file that does not read is named and left out, the rest goes on.

```
kronwerke/event/
  event.json            the rules of the evening (timings, title, items)
  stations/<id>.json    one file per station: where, the clues that lead there, its riddles
  snippets.json         spots of the little tasks for players nobody is free for
  treasure.json         where every trail ends, the words of the last pieces, what opening does
  state.json            written by the server: who met whom so far (survives a restart)
  bench/                written by the server: the measurement of the evening
```

Without `event.json` the server has no hunt: no boss bar, no `/jagd`, nothing runs.

Texts are a string or `{"de": "...", "en": "..."}`, picked by the language of the player's game
like the village's texts.

## event.json

All keys are optional; these are the defaults (times in seconds unless named otherwise).

| Key | Default | Meaning |
| --- | --- | --- |
| `title` | Winterjagd | name in the boss bar, the book and the lines |
| `minutes` | 90 | length of the evening |
| `finale_at` | 75 | minute of the evening at which the finale begins by itself (0: only by command) |
| `wait_for_partner` | 20 | how long somebody free waits for a partner before a little task |
| `trio_after` | 20 | how long before the odd one joins a pair on its way as the third |
| `trio_window` | 60 | a pair counts as "on its way" this long after it was sent, and while nobody arrived |
| `arrive_timeout` | 90 | a partner not there this long after the other (and after a fair walk) is let go |
| `open_wait` | 20 | the one left waits this long at the station for somebody new, then is back in the pool |
| `travel_timeout` | 360 | nobody of a pair arrived in this time: both get new clues |
| `hint_after` | 240 | the hint is offered after this long together at the station |
| `solution_after` | 480 | then the solution is shown and the station counts as solved with help |
| `solo_radius` | 40 | a snippet spot for a little task is at most this far away |
| `solo_max` | 180 | a little task not found in this time ends quietly |
| `repeat_after` | 180 | two who met before are sent together again only after both waited this long |
| `revisit_after` | 90 | a station somebody saw before only after this long, with another riddle |
| `afk_after` | 120 | a player who did not move or look around this long is not paired |
| `walk_speed` | 4 | blocks per second the hunt reckons a walk with (for the arrive timeout) |
| `station_radius` | 6 | how close to a station counts as there (a station can have its own `radius`) |
| `stations_planned` | 16 | how many stations the evening is planned with; status and reload say how many are there |
| `arrow_after` | 120 | seconds after a new clue before the arrow and the distance show; until then the corner says "Lies deinen Hinweis", so the place riddle matters. The partner's marker shows from the start |
| `piece_item` | minecraft:amethyst_shard | the last piece every player carries in the finale |
| `solo_reward` | minecraft:cookie | what finding a snippet gives |
| `lobby` | none | where the evening begins; its `dim` is the default dimension of every position |
| `exclude` | [] | names that do not play (the people running the evening, cameras) |
| `bench` | true | the measurement (below) |
| `on_start` | [] | console commands run at the start |

Positions are `{"dim": "minecraft:overworld", "x": 1.5, "y": 70, "z": -3.5}` or `[x, y, z]`.

## A station: stations/<id>.json

```json
{
  "name": {"de": "Der gefrorene Brunnen", "en": "The Frozen Well"},
  "pos": {"dim": "minecraft:overworld", "x": 40.5, "y": 70, "z": -20.5},
  "radius": 6,
  "clues": [ {"de": "Im Sommer plätschert es hier, jetzt schweigt es unter Eis. ..."}, "..." ],
  "riddles": [
    {
      "pieces": [ {"de": "Was der erste sieht"}, {"text": {"de": "Was der zweite sieht"}, "give": "minecraft:spyglass"} ],
      "answers": ["Frost"],
      "hint": {"de": "..."},
      "solution": {"de": "FROST"}
    }
  ]
}
```

- `clues`: place riddles that lead here. Each player of a pair gets a different one where there
  are several.
- `riddles`: two or three variants, so a stream that showed one does not give away the next
  pair's. They go round; a player who comes a second time gets one they have not seen.
- `pieces`: one per player, in order; a third player gets the third piece, or the first one's
  where there are only two. A piece with `give` hands that item over while the pair is at the
  station (an item as in docs/VILLAGE.md, with `count`); it is taken back when the station is
  done.
- `answers`: compared without case, spaces and punctuation, umlauts written out ("Schlüssel"
  is "schluessel"). Wrong answers cost nothing.

`/kw event station add <id>` writes a station where the admin stands: a new one with words that
say what goes where, or an existing one moved there.

## snippets.json and treasure.json

```json
{"spots": [ {"id": "brunnen_laterne", "pos": {...}, "text": {"de": "Ein Zettel unter der Laterne: ..."}} ]}
```

A little task sends the player to the nearest spot within `solo_radius` they have not had; it is
found within three blocks, shown by a little whirl of snow only that player sees once near.
Players become free at the stations, so three or four spots around every station are what is
needed. Where none is near, a spot is made up 15 to 35 blocks away. `/kw event snippet add <id>`
puts one where the admin stands.

```json
{"pos": {...}, "radius": 8, "clues": [...], "pieces": [{"de": "Wer", "en": "Who"}, ...],
 "opened": {"de": "Die Truhe springt auf. ..."}, "reward": "minecraft:cake", "on_open": ["..."]}
```

`pieces` are the words the players carry, one each in the order they reach the finale (words
repeat when there are more players than words); opening shows the whole sentence. `/kw event
treasure here` moves the treasure where the admin stands.

## Commands

| Command | Does |
| --- | --- |
| `/kw event` or `status` | phase, minute, how many do what, the stations, the measurement |
| `/kw event start` | the evening begins: everybody present is paired |
| `/kw event pause`, `resume` | the clock stands, nobody is paired, nothing runs out |
| `/kw event finale` | everybody heads for the treasure; pairs that are together finish first. A second time opens the treasure at once, also when somebody is missing |
| `/kw event stop` | ends the evening, takes back the hunt's items, writes the measurement's summary |
| `/kw event reset` | back to before the start: nobody met anybody |
| `/kw event reload` | reads the files again |
| `/kw event players` | every player: state, station, partner, contacts |
| `/kw event pair` | one round of pairing now, repeats and seen stations allowed |
| `/kw event pair <a> <b>` | these two, now |
| `/kw event never <a> <b> [off]` | never send these two to each other (kept in state.json) |
| `/kw event station add <id>`, `snippet add <id>`, `treasure here` | place where the admin stands |
| `/kw event test bots <n>`, `test clear` | stand-in players that walk and answer (only with `testing.testCommands`) |

The players have `/jagd` (`/hunt`): `/jagd` opens the book, `/jagd antwort <text>` answers,
`/jagd tipp` shows the hint once it is there. The journal's key opens the book while the hunt
is on, and the book has a field for the answer.

## What a player sees

- Lines in the chat with the clue when a new trail begins, titles when the partner is found and
  the station is solved, sounds.
- The book: the clue, the partner, the people met; at the station the piece of the riddle only
  this player sees, the hint when it is there, the answer field.
- In the corner of the screen (where the followed quest is otherwise): what to do now, an arrow
  to the station with its distance, the partner with an arrow of their own, the contacts; during
  a little task how warm the search is instead of an arrow.
- A boss bar with the phase and the minutes to the finale; in the finale how many pieces are at
  the treasure.

## The measurement

While the hunt is on (from the server's start until `/kw event stop`) the server writes every
ten seconds, without anybody noticing:

- `bench/<date>.csv`: time, phase (arrive, spread, pause, finale, done), players, players in the
  hunt, ticks per second, milliseconds per tick (mean, 95th percentile, longest), heap used and
  maximum, loaded chunks and entities per dimension, the number of separate groups (players in
  the same dimension within view distance of each other, and everybody connected that way) and
  the biggest group.
- `bench/<date>-players.csv`: per player and line where they are and what they do in the hunt.
- `bench/<date>/NN-<phase>.sparkprofile`: one spark profile per phase when spark is installed
  (run through spark's commands, saved to file, nothing uploaded). Open at spark.lucko.me.
- `bench/<date>-summary.txt` at `/kw event stop`: the figures per phase.

`/kw event stop` and a server stop both end the running profile (saved to file, waited for when
the server stops) and write the summary. A restart on the same day goes on in the same files;
the summary covers the time since the last start, the profiles are numbered on.
