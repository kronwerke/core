"""The huntress: bounties and the big beasts, and the ones bigger than those."""
from anim import Tracks

from .figure import FIGURE

NAME = "Jägerin"
NAMES = {"de_de": NAME, "en_us": "Huntress"}
# how she stands: her weight on her right leg, the bow low in her left hand, her right hand on her knife
STAND = {
    "body": (0, -8, 3),
    "head": (2, 10, -4),
    "arm_r": (10, 0, 30), "fore_r": (-14, 0, -60),
    "arm_l": (-4, 0, -14), "fore_l": (-14, 0, 0),
    "leg_r": (0, 0, 2), "leg_l": (-6, 0, -9), "shin_l": (8, 0, 0),
}
LINES = {}
ACTS = {}


def rest():
    """How she stands when nothing happens."""
    tr = Tracks(1.0)
    for bone, (x, y, z) in STAND.items():
        tr.key(bone, 0, x, y, z)
    return tr
