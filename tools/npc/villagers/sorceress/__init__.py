"""The sorceress, the village's main figure: night blue and gold, a staff with a crystal of ice."""
from . import greeting, idles
from .figure import FIGURE

NAME = greeting.NAME
NAMES = {"de_de": NAME, "en_us": "Sorceress"}
rest = greeting.rest
LINES = {"greeting": greeting}
ACTS = idles.ACTS
