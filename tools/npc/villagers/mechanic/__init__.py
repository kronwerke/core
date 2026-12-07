"""The mechanic: machines are his field, and the heavy ones his pride."""
from . import idles, routines
from .figure import FIGURE
from .moves import STAND, rest  # noqa: F401  (STAND: how he stands, for whoever builds on him)

NAME = "Mechaniker"
NAMES = {"de_de": NAME, "en_us": "Mechanic"}
LINES = {}
# what he does by itself: name -> (builder, "small" or "big", weight)
ACTS = {
    "twirl": (idles.twirl, "small", 2),
    "polish": (idles.polish, "small", 3),
    "knock_pipe": (idles.knock_pipe, "small", 3),
    "neck_crack": (idles.neck_crack, "small", 2),
    "goggles": (idles.goggles, "small", 2),
    "stamp": (idles.stamp, "small", 3),
    "back_scratch": (idles.back_scratch, "small", 2),
    "warm_back": (idles.warm_back, "small", 3),
    "nose_streak": (idles.nose_streak, "small", 2),
    "little_gear": (idles.little_gear, "small", 2),
    "stretch_back": (idles.stretch_back, "small", 2),
    "hum": (idles.hum, "small", 2),
    "hiccup": (idles.hiccup, "small", 1),
    "hiss": (idles.hiss, "small", 2),
    "cap_steam": (idles.cap_steam, "small", 2),
    "oil_neck": (idles.oil_neck, "small", 2),
    "measure": (idles.measure, "small", 2),
    "proud": (idles.proud, "small", 3),
    "survey": (idles.survey, "small", 3),
    "sneeze": (idles.sneeze, "small", 1),
    "watch": (idles.watch, "small", 2),
    "drop_bolt": (idles.drop_bolt, "small", 2),
    "bird": (routines.bird, "big", 3),
    "juggle": (routines.juggle, "big", 2),
    "sandwich": (routines.sandwich, "big", 3),
    "jammed": (routines.jammed, "big", 3),
    "spring": (routines.spring, "big", 2),
    "weld": (routines.weld, "big", 2),
    "nod_off": (routines.nod_off, "big", 2),
    "snowball": (routines.snowball, "big", 2),
    "lost_spanner": (routines.lost_spanner, "big", 3),
}
