"""The scientist: he lives a little apart, and wants to see everything there is, once, up close."""
from anim import Tracks

from .figure import FIGURE

NAME = "Scientist"
NAMES = {"de_de": NAME, "en_us": "Scientist"}
# how he stands: bent forward to look, his hands behind his back, his knees not quite straight
STAND = {
    "head": (2, -8, 5),
    "arm_r": (22, 0, 4), "fore_r": (26, 0, -44),
    "arm_l": (22, 0, -4), "fore_l": (30, 0, 46),
    "leg_r": (-9, 0, 3), "shin_r": (15, 0, 0),
    "leg_l": (-7, 0, -3), "shin_l": (13, 0, 0),
}
LINES = {}
ACTS = {}


def rest():
    """How he stands when nothing happens."""
    tr = Tracks(1.0)
    for bone, (x, y, z) in STAND.items():
        tr.key(bone, 0, x, y, z)
    return tr
