"""Reads what stands in the structures, from the structure files of a server's mods and data packs.

This is the one part of the facts that does not come out of the running game: a server with
the whole pack has no memory left to read ten thousand structure files, and no script
changes them. For every file: the blocks it is built of, the loot tables of its chests, the
mobs of its spawners, the mobs and items that stand or lie in it, and the pools its jigsaw
blocks draw from. Written as structures.jsonl into the dump's folder.

The files are not parsed whole (a large dungeon is a million small tags): the palette, the
data of block entities and the list of entities are looked up in the unpacked bytes, and only
those are read as NBT.
"""
import glob
import gzip
import io
import json
import os
import re
import struct
import zipfile

STRUCTURE = re.compile(r"data/([^/]+)/structures?/(.+)\.nbt$")
PALETTE = re.compile(rb"\x09\x00(?:\x07palette|\x08palettes)")
BLOCK_DATA = re.compile(rb"\x0a\x00\x03nbt")
ENTITIES = re.compile(rb"\x09\x00\x08entities")
ITEM_HOLDERS = {"Items", "Item", "item", "items", "HandItems", "ArmorItems"}


class Reader:
    """Just enough NBT to read one compound or list out of the middle of a file."""

    def __init__(self, buf):
        self.b = buf

    def string(self, off):
        n = struct.unpack_from(">H", self.b, off)[0]
        return self.b[off + 2:off + 2 + n].decode("utf-8", "replace"), off + 2 + n

    def payload(self, kind, off):
        b = self.b
        if kind == 1:
            return None, off + 1
        if kind == 2:
            return None, off + 2
        if kind in (3, 5):
            return None, off + 4
        if kind in (4, 6):
            return None, off + 8
        if kind == 7:
            return None, off + 4 + struct.unpack_from(">i", b, off)[0]
        if kind == 8:
            return self.string(off)
        if kind == 9:
            inner = b[off]
            n = struct.unpack_from(">i", b, off + 1)[0]
            off += 5
            out = []
            if inner in (1, 2, 3, 4, 5, 6):
                return out, off + n * {1: 1, 2: 2, 3: 4, 4: 8, 5: 4, 6: 8}[inner]
            for _ in range(n):
                v, off = self.payload(inner, off)
                out.append(v)
            return out, off
        if kind == 10:
            out = {}
            while True:
                t = b[off]
                off += 1
                if t == 0:
                    return out, off
                name, off = self.string(off)
                out[name], off = self.payload(t, off)
        if kind == 11:
            return None, off + 4 + 4 * struct.unpack_from(">i", b, off)[0]
        if kind == 12:
            return None, off + 4 + 8 * struct.unpack_from(">i", b, off)[0]
        raise ValueError("unknown tag %d" % kind)


class Found:
    def __init__(self):
        self.blocks, self.loot, self.spawners = set(), set(), set()
        self.entities, self.items, self.pools = set(), set(), set()

    def palette(self, tag):
        """The block states a file is built of; a file with several palettes holds a list of lists."""
        for x in tag or []:
            if isinstance(x, list):
                self.palette(x)
            elif isinstance(x, dict) and isinstance(x.get("Name"), str):
                self.blocks.add(x["Name"])

    def read(self, tag, under=""):
        """A block's or a mob's data: loot tables, a spawner's mobs, what lies in it, the pool of a jigsaw block."""
        if isinstance(tag, list):
            for x in tag:
                self.read(x, under)
            return
        if not isinstance(tag, dict):
            return
        for key, v in tag.items():
            if isinstance(v, str):
                if key in ("LootTable", "loot_table", "DeathLootTable"):
                    if v:
                        self.loot.add(v)
                elif key == "pool":
                    if ":" in v:
                        self.pools.add(v)
                elif key == "final_state":
                    if v:
                        self.blocks.add(v.split("[")[0])
                elif key == "id":
                    if under == "entity":
                        self.spawners.add(v)
                    elif under in ITEM_HOLDERS:
                        self.items.add(v)
            elif isinstance(v, (dict, list)):
                self.read(v, key)

    def line(self, sid):
        o = {"id": sid}
        for name in ("blocks", "loot", "spawners", "entities", "items", "pools"):
            if getattr(self, name):
                o[name] = sorted(getattr(self, name))
        return o


def read_structure(data):
    buf = gzip.decompress(data)
    found = Found()
    r = Reader(buf)
    for m in PALETTE.finditer(buf):
        try:
            palette, _ = r.payload(9, m.end())
        except (ValueError, IndexError, struct.error):
            continue
        found.palette(palette)
    end = 0
    for m in BLOCK_DATA.finditer(buf):
        if m.start() < end:
            continue   # inside a compound that was read already
        try:
            tag, end = r.payload(10, m.end())
        except (ValueError, IndexError, struct.error):
            continue
        found.read(tag)
    for m in ENTITIES.finditer(buf):
        try:
            entities, _ = r.payload(9, m.end())
        except (ValueError, IndexError, struct.error):
            continue
        for e in entities or []:
            nbt = e.get("nbt") if isinstance(e, dict) else None
            if isinstance(nbt, dict):
                if isinstance(nbt.get("id"), str):
                    found.entities.add(nbt["id"])
                found.read(nbt)
    return found


def jar_structures(z, depth=0):
    for name in z.namelist():
        m = STRUCTURE.search(name)
        if m and name.startswith("data/"):
            yield m.group(1) + ":" + m.group(2), z.read(name)
        elif depth < 2 and name.startswith("META-INF/jarjar/") and name.endswith(".jar"):
            try:
                yield from jar_structures(zipfile.ZipFile(io.BytesIO(z.read(name))), depth + 1)
            except zipfile.BadZipFile:
                pass


def dir_structures(folder):
    for path in glob.glob(os.path.join(folder, "**", "*.nbt"), recursive=True):
        m = STRUCTURE.search(path.replace(os.sep, "/"))
        if m:
            with open(path, "rb") as f:
                yield m.group(1) + ":" + m.group(2), f.read()


def sources(server):
    """The places a server reads structure files from, the ones read last first... in the order they override."""
    jars = sorted(glob.glob(os.path.join(server, "libraries", "net", "minecraft", "**", "*.jar"), recursive=True))
    jars += sorted(glob.glob(os.path.join(server, "mods", "*.jar")))
    packs = sorted(glob.glob(os.path.join(server, "*", "datapacks", "*")))
    packs += sorted(glob.glob(os.path.join(server, "*datapacks*", "*")))
    packs.append(os.path.join(server, "kubejs"))
    return jars, packs


def write(server, out):
    jars, packs = sources(server)
    all_found = {}
    unreadable = 0

    def take(pairs):
        nonlocal unreadable
        for sid, data in pairs:
            try:
                all_found[sid] = read_structure(data)
            except (OSError, EOFError, ValueError, struct.error):
                unreadable += 1

    for jar in jars:
        try:
            with zipfile.ZipFile(jar) as z:
                take(jar_structures(z))
        except (zipfile.BadZipFile, OSError):
            pass
    for pack in packs:
        if os.path.isdir(pack):
            take(dir_structures(pack))
        elif zipfile.is_zipfile(pack):
            with zipfile.ZipFile(pack) as z:
                take(jar_structures(z))
    with open(out, "w", encoding="utf-8") as f:
        for sid in sorted(all_found):
            f.write(json.dumps(all_found[sid].line(sid)) + "\n")
    return len(all_found), unreadable
