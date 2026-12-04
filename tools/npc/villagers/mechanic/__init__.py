"""The mechanic: machines are his field, and the heavy ones his pride."""
from anim import Tracks

from .figure import FIGURE

NAME = "Mechaniker"
NAMES = {"de_de": NAME, "en_us": "Mechanic"}
# how he stands: feet apart, the belly forward, the spanner up in his right fist, the left fist on his hip
STAND = {
    "body": (-3, 0, 0),
    "head": (-1, -8, 3),
    "arm_r": (-18, 0, 10), "fore_r": (-78, 0, 0),
    "arm_l": (12, 0, -38), "fore_l": (-12, 0, 100),
    "leg_r": (0, 0, 4), "leg_l": (0, 0, -4),
}
LINES = {}
ACTS = {}


def rest():
    """How he stands when nothing happens."""
    tr = Tracks(1.0)
    for bone, (x, y, z) in STAND.items():
        tr.key(bone, 0, x, y, z)
    return tr
