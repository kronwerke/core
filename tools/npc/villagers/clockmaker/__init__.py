"""The clockmaker: he keeps the tower's clock, the days and the weeks, and knows what each one brings."""
from anim import Tracks

from .figure import FIGURE

NAME = "Uhrmacher"
NAMES = {"de_de": NAME, "en_us": "Clockmaker"}
# how he stands: bent over his key, which he leans on with his right hand, his watch held out in his left
STAND = {
    "head": (-2, 6, 0),
    "arm_r": (-13, 0, 10), "fore_r": (-14, 0, 0),
    "arm_l": (-18, 0, -4), "fore_l": (-66, -37, 0),
    "leg_r": (-4, 0, 3), "shin_r": (6, 0, 0),
    "leg_l": (-2, 0, -3), "shin_l": (4, 0, 0),
}
LINES = {}
ACTS = {}


def rest():
    """How he stands when nothing happens."""
    tr = Tracks(1.0)
    for bone, (x, y, z) in STAND.items():
        tr.key(bone, 0, x, y, z)
    return tr
