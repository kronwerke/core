"""The skeleton every villager shares, and the builds of body that stand on it.

Every villager has the same bones by name and by what hangs on what, so a movement written
for one can be played by all: a key on a bone a figure does not have is left out, by the
previews and by the game alike. What differs between villagers is where the joints lie (the
build: woman or man, slim or stout, taller or shorter, upright or bent with age), what they
wear on the bones, and the bones a figure adds for its own tools and props.

A body hands out its own boxes (torso, waist, head, arms, legs) for the figure to paint, and
boxes laid round them (`over`) for what is worn. All measures are model units.
"""
from kit import box

# name, parent; in this order in every figure
SHARED = (
    ("root", None),                            # the whole figure: turns and steps
    ("skirt", "root"),                         # a skirt or the lower part of a robe, instead of legs
    ("leg_r", "root"), ("shin_r", "leg_r"),
    ("leg_l", "root"), ("shin_l", "leg_l"),
    ("body", "root"),                          # everything above the hips
    ("chest", "body"),
    ("cape", "body"),                          # what hangs down the back: a cape, a coat's tails
    ("head", "body"),
    ("hair", "head"),                          # hair that hangs free: a braid, a tail
    ("hat", "head"), ("hat_mid", "hat"), ("hat_tip", "hat_mid"),       # headwear, in up to three limbs
    ("arm_r", "body"), ("fore_r", "arm_r"),
    ("arm_l", "body"), ("fore_l", "arm_l"),
)
CORE = ("root", "body", "head", "arm_r", "fore_r", "arm_l", "fore_l")          # the bones every figure has
# what can lie over a face, by the names a movement calls them
EYES = ("eyes_shut", "eyes_happy", "eyes_half", "eyes_wide", "eyes_left", "eyes_right")
MOUTHS = ("mouth_open", "mouth_wide", "mouth_o", "mouth_grin", "mouth_pout", "mouth_chew", "mouth_chew2", "mouth_smile")

LEGS, WAIST, TORSO, HEAD = 12, 5, 7, 8         # heights at no change of height: legs, waist, torso, head
# (sex, girth): torso (width, depth), waist (width, depth, how far its front stands out), width of an arm, width of a leg
GIRTH = {
    ("female", "slim"): ((8, 4), (7, 3.5, 0), 3, 3.5),
    ("female", "stout"): ((9, 5), (9, 5.5, 0.5), 3.5, 4),
    ("male", "slim"): ((8, 4), (7.5, 4, 0), 3, 3.5),
    ("male", "stout"): ((10, 5), (10.5, 6, 1), 4, 4.5),
    ("male", "broad"): ((11, 5.5), (9, 5, 0), 4.5, 4.5),        # wide in the shoulders, narrow in the hips: built by work, not by food
}
# a woman's chest: (width, height, depth) of the box, which hangs tilted from its upper edge
CHEST = {"slim": (7, 3, 1), "stout": (8, 3.5, 1.5)}
# how a posture changes the joints at rest: bone -> (shift of the joint, rotation at rest)
POSTURE = {
    "upright": {},
    # bent with age: the back leans, the head is carried forward and looks up out of it, the arms hang straight down
    "aged": {"body": ((0, 0, 0), (8, 0, 0)), "head": ((0, -0.5, -1), (-6, 0, 0)), "arm_r": ((0, -0.5, -0.5), (-8, 0, 0)), "arm_l": ((0, -0.5, -0.5), (-8, 0, 0))},
}


def joint(upper, lower, rows=2):
    """A painter for the lower half of a limb that repeats, on its uppermost rows, the lowest rows of the upper half: where the two overlap."""
    def paint(face, w, h):
        px = lower(face, w, h)
        if face not in ('top', 'bottom'):
            px[:rows] = upper(face, w, h)[-rows:]
        return px
    return paint


def sides(paint):
    """A painter for the right and one for the left: the same one unless two are given."""
    return paint if isinstance(paint, tuple) else (paint, paint)


class Body:
    """One build of the shared skeleton.

    sex       "female" or "male": a woman has a waist, narrower arms and a chest
    girth     "slim" or "stout", for a man also "broad"
    height    model units taller (or, below zero, shorter) than the plain build; legs and torso share it
    posture   "upright" or "aged"
    """
    SHARED, CORE, EYES, MOUTHS = SHARED, CORE, EYES, MOUTHS

    def __init__(self, sex, girth="slim", height=0, posture="upright"):
        self.sex, self.girth = sex, girth
        (tw, td), (ww, wd, belly), aw, lw = GIRTH[sex, girth]
        legs = LEGS + int((height + (height > 0) - (height < 0)) / 2)
        torso = TORSO + height - (legs - LEGS)
        self.hip, self.belt, self.neck = legs, legs + WAIST, legs + WAIST + torso
        self.top = self.neck + HEAD
        self.knee = round(legs) / 2
        reach = self.neck - self.hip                           # an arm is as long as the trunk is high
        self.elbow = self.neck - reach / 2
        self.hand = self.neck - reach
        sx = tw / 2 + aw / 2
        lx = lw / 2
        leg_d = min(4, wd)
        # the body's own boxes: bone, low corner and size in the model
        self.own = {
            "torso": ("body", (-tw / 2, self.belt, -td / 2), (tw, torso, td)),
            "waist": ("body", (-ww / 2, self.hip, -wd / 2 - belly / 2), (ww, WAIST, wd)),
            "head": ("head", (-4, self.neck, -4), (8, HEAD, 8)),
            "arm_r": ("arm_r", (-sx - aw / 2, self.elbow - 0.5, -2), (aw, reach / 2 + 0.5, 4)),
            "fore_r": ("fore_r", (-sx - aw / 2, self.hand, -2), (aw, reach / 2 + 0.5, 4)),
            "arm_l": ("arm_l", (sx - aw / 2, self.elbow - 0.5, -2), (aw, reach / 2 + 0.5, 4)),
            "fore_l": ("fore_l", (sx - aw / 2, self.hand, -2), (aw, reach / 2 + 0.5, 4)),
            "leg_r": ("leg_r", (-lw, self.knee - 0.5, -leg_d / 2), (lw, self.hip - self.knee + 0.5, leg_d)),
            "shin_r": ("shin_r", (-lw, 0, -leg_d / 2), (lw, self.knee + 0.5, leg_d)),
            "leg_l": ("leg_l", (0, self.knee - 0.5, -leg_d / 2), (lw, self.hip - self.knee + 0.5, leg_d)),
            "shin_l": ("shin_l", (0, 0, -leg_d / 2), (lw, self.knee + 0.5, leg_d)),
        }
        # the joints: where each shared bone hinges, and how it stands at rest
        self.joints = {
            "root": ((0, 0, 0), None),
            "skirt": ((0, self.hip, 0), None),
            "leg_r": ((-lx, self.hip, 0), None), "shin_r": ((-lx, self.knee, 0), None),
            "leg_l": ((lx, self.hip, 0), None), "shin_l": ((lx, self.knee, 0), None),
            "body": ((0, self.hip, 0), None),
            "cape": ((0, self.neck - 1, td / 2 + 0.5), None),
            "head": ((0, self.neck, 0), None),
            "hair": ((0, self.neck, 5), None),
            "hat": ((0, self.top, 0), None),
            "arm_r": ((-sx, self.neck - 1.5, 0), None), "fore_r": ((-sx, self.elbow, 0), None),
            "arm_l": ((sx, self.neck - 1.5, 0), None), "fore_l": ((sx, self.elbow, 0), None),
        }
        if sex == "female":
            cw, ch, cd = CHEST[girth]
            self.joints["chest"] = ((0, self.neck - 3.4, -td / 2), (-18, 0, 0))
            self.own["chest"] = ("chest", (-cw / 2, self.neck - 3.4 - ch, -td / 2 - cd), (cw, ch, cd))
        moved = {}
        for bone, (shift, rest) in POSTURE[posture].items():
            pivot = self.joints[bone][0]
            self.joints[bone] = (tuple(a + b for a, b in zip(pivot, shift)), rest)
            moved[bone] = shift
        for name, (bone, corner, size) in self.own.items():                # what hangs on a moved joint moves with it
            for up in {bone, bone.replace("fore", "arm")}:
                if up in moved:
                    corner = tuple(a + b for a, b in zip(corner, moved[up]))
            self.own[name] = (bone, corner, size)
        for side in "rl":
            if "arm_" + side in moved:
                pivot, rest = self.joints["fore_" + side]
                self.joints["fore_" + side] = (tuple(a + b for a, b in zip(pivot, moved["arm_" + side])), rest)
        # breathing: the trunk rocks a little, a chest rises with it
        self.breath = {"body": {"x": (0, 1.5, 1.9, 0), "z": (0, 0.9, 0.95, 0)}, "chest": {"x": (0, 0.8, 1.9, 0.5)}}

    def _box(self, own, name, paint, low=(0, 0, 0), high=(0, 0, 0), rows=None, glow=0):
        """One of the body's own boxes, grown by `low` at its low and `high` at its high sides, as a part on its bone."""
        bone, (x, y, z), (w, h, d) = self.own[own]
        if rows is not None:                               # from where to where, measured down from the box's upper end
            y, h = y + h - rows[1], rows[1] - rows[0]
        px, py, pz = self.joints[bone][0]
        return box(bone, name, (x - low[0] - px, y - low[1] - py, z - low[2] - pz), (w + low[0] + high[0], h + low[1] + high[1], d + low[2] + high[2]), paint, glow)

    def torso(self, paint):
        return self._box("torso", "torso", paint)

    def waist(self, paint):
        return self._box("waist", "waist", paint)

    def chest(self, paint):
        return self._box("chest", "chest", paint)

    def head(self, paint):
        return self._box("head", "head", paint)

    def arms(self, upper, fore, joined=True):
        """Both arms: `upper` paints the upper arm, `fore` the forearm with the hand at its lower end. Either can be
        two painters, (right, left), for a figure whose sides differ.

        The two halves of a limb lie in each other for half a unit either way at the joint, so no gap opens
        when it bends. `joined` gives the lower half the upper one's pixels there, so the two never show
        through each other; the sorceress, painted before this was done, is the one figure without it.
        """
        return [self._box(part + side, part + side, joint(u, f) if joined and part == "fore" else f if part == "fore" else u)
                for side, u, f in zip(("_r", "_l"), sides(upper), sides(fore)) for part in ("arm", "fore")]

    def legs(self, thigh, shin):
        """Both legs: `thigh` paints the upper leg, `shin` the lower with the foot at its lower end, or two painters each as
        for the arms; joined at the knee as the arms are at the elbow."""
        return [self._box(part + side, part + side, joint(t, s) if part == "shin" else t)
                for side, t, s in zip(("_r", "_l"), sides(thigh), sides(shin)) for part in ("leg", "shin")]

    def over(self, own, name, paint, out, rows=None, glow=0):
        """A box laid round one of the body's own: a collar, a cuff, a boot's shaft.

        own    "torso", "waist", "head", or a limb's "arm", "fore", "leg", "shin" (then one box on either side, name_r and name_l)
        out    how far it stands out all round: one number, or (to the sides, to front and back); on a limb the
               sides can be two numbers, (away from the body, towards it)
        rows   from where to where it reaches, measured down from the upper end of the body's box; the whole of it if left out
        """
        side, depth = out if isinstance(out, tuple) else (out, out)
        away, towards = side if isinstance(side, tuple) else (side, side)
        if own in self.own:
            return self._box(own, name, paint, (away, 0, depth), (towards, 0, depth), rows, glow)
        return [self._box(own + "_r", name + "_r", paint, (away, 0, depth), (towards, 0, depth), rows, glow),
                self._box(own + "_l", name + "_l", paint, (towards, 0, depth), (away, 0, depth), rows, glow)]
