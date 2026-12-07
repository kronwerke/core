"""The villagers, each a package of its own.

A villager's package holds its figure (`figure.py`: the description `FIGURE`, see kit.py and
body.py) and its movements, and names in its `__init__.py` what the tools ask for:

    FIGURE    the figure (kit.Figure)
    NAME      what it is called in the speech box
    NAMES     what the game calls it, per language of the game ("de_de", "en_us"): the name comes with its files
    rest()    how it stands when nothing happens (anim.Tracks)
    LINES     what it says: name -> a module with SECONDS, LEAD, TEXT, WORDS, PAGES, AUDIO and build()
    ACTS      what it does by itself: name -> (builder, "small" or "big", weight)
    GESTURES  what it does in a conversation, if it has anything of its own (optional):
              moment -> {name: builder}, the moments being
                  approach   a player comes near
                  greet      a conversation opens
                  talk       while it speaks a line: short, one after another, the mouth and eyes left to the line
                  give       it hands a quest over
                  done       a quest comes back finished
                  refuse     not yet: the items are missing, or it is locked
                  farewell   the conversation ends, or the player walks away
              Each starts and ends at rest, so any of them can follow any other.

A movement's name is its file's name (anim/<name>.json), so no name is in ACTS and GESTURES both,
nor under two moments. export.py writes a gesture like an idle and lists it in acts.json under
"gestures": {moment: [{"name", "seconds"}, ...]}; a villager without GESTURES has no such key.
"""
import importlib

KINDS = ("sorceress", "mechanic", "scientist", "smith", "clockmaker", "huntress", "innkeeper", "gardener", "cartographer")


def load(kind):
    return importlib.import_module("villagers." + kind)


def builder(villager, name):
    """What builds one of a villager's movements, an act or a gesture, by its name."""
    if name in villager.ACTS:
        return villager.ACTS[name][0]
    for moment in getattr(villager, "GESTURES", {}).values():
        if name in moment:
            return moment[name]
    raise KeyError(name)


def act(villager, name):
    """One of the things a villager does by itself or in a conversation, with every bone it leaves alone standing as it does at rest (the game does the same)."""
    tr = builder(villager, name)()
    for bone, keys in villager.rest().rots.items():
        if bone not in tr.rots:
            tr.key(bone, 0, *keys[0][1])
    return tr
