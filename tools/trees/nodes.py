"""The names of things and the small pieces rules are made of.

Nodes are plain strings:
    ns:path                 an item
    ns:path[variant]        an item told apart by a component (only Productive Bees' bee kinds)
    fluid:ns:path           a fluid (the flowing half counts as its source)
    chem:ns:path            a Mekanism chemical
    block:ns:path           a block standing in the world
    mob:ns:path             a living mob
    bee:ns:path             a Productive Bees bee kind
    dim:ns:path             being in a dimension
    quest:id                a finished quest of the quest book
"""
import collections

FLUID, CHEM, BLOCK, MOB, BEE, DIM, QUEST = "fluid:", "chem:", "block:", "mob:", "bee:", "dim:", "quest:"
PREFIXES = (FLUID, CHEM, BLOCK, MOB, BEE, DIM, QUEST)

# A group is satisfied by any one of its nodes.
Group = collections.namedtuple("Group", "nodes count label")
Out = collections.namedtuple("Out", "node count chance")


def is_item(node):
    return not node.startswith(PREFIXES)


def base_of(node):
    """The registry id a node stands for, without prefix and variant."""
    for p in PREFIXES:
        if node.startswith(p):
            node = node[len(p):]
            break
    i = node.find("[")
    return node if i < 0 else node[:i]


class Rule:
    """One way to get things: inputs are used up, tools must be there, outputs come out."""
    __slots__ = ("id", "type", "kind", "ins", "tools", "outs", "hold", "soft", "note", "primary", "lock_ids", "dims")

    def __init__(self, rid, rtype, kind="recipe", ins=(), tools=(), outs=(), hold=0, soft=False, note=""):
        self.id, self.type, self.kind = rid, rtype, kind
        self.ins, self.tools, self.outs = list(ins), list(tools), list(outs)
        self.hold = hold          # the stage that holds the rule back; 0 for none
        self.soft = soft          # rests on an assumption, not on data (see sources.py)
        self.note = note
        self.primary = None       # the item result the stage locks go by
        self.lock_ids = None      # without one: the ids the recipe file names as results

    def needs(self):
        return self.ins + self.tools

    def __repr__(self):
        return "Rule(%s %s)" % (self.kind, self.id)
