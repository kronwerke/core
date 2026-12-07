"""The villagers, each a package of its own.

A villager's package holds its figure (`figure.py`: the description `FIGURE`, see kit.py and
body.py) and its movements, and names in its `__init__.py` what the tools ask for:

    FIGURE    the figure (kit.Figure)
    NAME      what it is called in the speech box
    NAMES     what the game calls it, per language of the game ("de_de", "en_us"): the name comes with its files
    rest()    how it stands when nothing happens (anim.Tracks)
    LINES     what it says: name -> a module with SECONDS, LEAD, TEXT, WORDS, PAGES, AUDIO and build()
    ACTS      what it does by itself: name -> (builder, "small" or "big", weight)
"""
import importlib

KINDS = ("sorceress", "mechanic", "scientist", "smith", "clockmaker", "huntress", "innkeeper", "gardener", "cartographer")


def load(kind):
    return importlib.import_module("villagers." + kind)


def act(villager, name):
    """One of the things a villager does by itself, with every bone it leaves alone standing as it does at rest (the game does the same)."""
    tr = villager.ACTS[name][0]()
    for bone, keys in villager.rest().rots.items():
        if bone not in tr.rots:
            tr.key(bone, 0, *keys[0][1])
    return tr
