"""The gardener: crops, seeds and bees, and in the middle of winter something always in flower."""
from anim import Tracks

from .figure import FIGURE

NAME = "Gärtnerin"
NAMES = {"de_de": NAME, "en_us": "Gardener"}
# how she stands: her weight on her right leg, the left knee bent and turned in, the bell held out on
# her left palm to be admired, the right fist on her hip, her head cocked
STAND = {
    "body": (0, 6, -3),
    "head": (2, -10, 8),
    "arm_l": (-32, 0, -24), "fore_l": (-33, 0, 0),
    "arm_r": (10, 0, 36), "fore_r": (-14, 0, -98),
    "leg_r": (0, 0, 3),
    "leg_l": (-10, -10, -2), "shin_l": (16, 0, 0),
}
LINES = {}
ACTS = {}


def rest():
    """How she stands when nothing happens."""
    tr = Tracks(1.0)
    for bone, (x, y, z) in STAND.items():
        tr.key(bone, 0, x, y, z)
    return tr
