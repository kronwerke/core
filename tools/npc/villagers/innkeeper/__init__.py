"""The innkeeper: the inn is the village's meeting place, and it is her house."""
from anim import Tracks

from .figure import FIGURE

NAME = "Wirtin"
NAMES = {"de_de": NAME, "en_us": "Innkeeper"}
# how she stands: square on her feet, the tray up on her left hand, the ladle in her right
STAND = {
    "head": (-3, 6, -3),
    "arm_l": (-3, 0, -39), "fore_l": (-167, 0, 65),
    "arm_r": (-12, 0, 12), "fore_r": (-56, 0, 0),
}
LINES = {}
ACTS = {}


def rest():
    """How she stands when nothing happens."""
    tr = Tracks(1.0)
    for bone, (x, y, z) in STAND.items():
        tr.key(bone, 0, x, y, z)
    return tr
