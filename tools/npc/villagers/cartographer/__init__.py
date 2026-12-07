"""The cartographer: she maps the world, and wants it walked for her to its ends, the Nether's and the End's too."""
from anim import Tracks

from .figure import FIGURE

NAME = "Kartografin"
NAMES = {"de_de": NAME, "en_us": "Cartographer"}
# how she stands: in mid stride, turned to go, the spyglass pointing ahead, her head turned back to whoever is there
STAND = {
    "body": (0, 14, 0),
    "skirt": (0, 7, 0),
    "head": (-4, -22, 0),
    "arm_l": (-76, 0, -10), "fore_l": (-12, 0, 0),
    "arm_r": (-18, 0, 6), "fore_r": (-40, 0, 0),
    "leg_l": (-14, 0, -2), "shin_l": (6, 0, 0),
    "leg_r": (12, 0, 2), "shin_r": (16, 0, 0),
}
LINES = {}
ACTS = {}


def rest():
    """How she stands when nothing happens."""
    tr = Tracks(1.0)
    for bone, (x, y, z) in STAND.items():
        tr.key(bone, 0, x, y, z)
    return tr
