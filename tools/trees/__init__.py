"""Crafting trees of the pack, from a facts dump of a running server. See README.md.

    from trees import Pack
    pack = Pack.load("/path/to/dump")
    pack.needs("create:brass_ingot", 2)     # what is needed, what stands in the way
    pack.first_stage("minecraft:elytra")    # the first stage it can be had, None for never
"""
from .model import Pack, render_tree  # noqa: F401
