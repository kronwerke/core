"""The smith: weapons, armour and tools, and every piece better than the one before."""
from anim import Tracks

from .figure import FIGURE

NAME = "Schmied"
NAMES = {"de_de": NAME, "en_us": "Smith"}
# how he stands: feet planted wide, the sledge on his right shoulder, the tongs low in his left hand
STAND = {
    "body": (-2, 4, 0),
    "head": (2, -6, 0),
    "arm_r": (-8, 0, 4), "fore_r": (-112, 0, 0),
    "arm_l": (-14, 0, -9), "fore_l": (-12, 0, 4),
    "leg_r": (0, 6, 5), "leg_l": (0, -6, -5),
}
LINES = {}
ACTS = {}


def rest():
    """How he stands when nothing happens."""
    tr = Tracks(1.0)
    for bone, (x, y, z) in STAND.items():
        tr.key(bone, 0, x, y, z)
    return tr
