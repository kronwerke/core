"""The sorceress, the village's main figure: night blue and gold, a staff with a crystal of ice."""
from . import greeting, idles, small, magic, big
from .figure import FIGURE

NAME = greeting.NAME
NAMES = {"de_de": NAME, "en_us": "Sorceress"}
rest = greeting.rest
LINES = {"greeting": greeting}
ACTS = {**idles.ACTS, **small.ACTS, **magic.ACTS, **big.ACTS}
