"""The command line of the crafting trees. See README.md for the questions it answers."""
import argparse
import json
import os
import sys

from . import report, structfiles
from .model import NEVER, Pack, render_tree

DEFAULT_DUMP = os.environ.get("KW_FACTS", "")


def moves_of(args):
    out = {}
    for m in args.move or []:
        item, _, stage = m.partition("=")
        if not stage.isdigit():
            raise SystemExit("--move takes item=stage, not %s" % m)
        out[item] = int(stage)
    return out


def load(args):
    if not args.dump:
        raise SystemExit("name the dump's folder with --dump or in the environment variable KW_FACTS")
    return Pack.load(args.dump, args.stages, moves_of(args), cache=not args.no_cache)


def cmd_tree(args):
    pack = load(args)
    t = pack.tree(args.item, args.stage, args.depth, args.ways)
    if args.json:
        print(json.dumps(t, indent=1))
    else:
        print("\n".join(render_tree(t)))


def cmd_can(args):
    pack = load(args)
    a = pack.needs(args.item, args.stage)
    if args.json:
        print(json.dumps(a, indent=1))
        return
    first, assumed, carried = a["first_stage"], a["assumed_first_stage"], a["carried_first_stage"]
    print("%s%s: stage %d; %s" % (a["item"], "  \"%s\"" % a["name"] if a["name"] else "", a["item_stage"],
                                  "can first be had at stage %d" % first if first else "no way to it is confirmed by the dump"))
    if assumed and (not first or assumed < first):
        print("  with the sources the tool only assumes (loot and structures it cannot place) it can be had from stage %d" % assumed)
    if carried and (not first or carried < first):
        print("  with locked items carried into recipes it can be had from stage %d" % carried)
    print("at stage %d: %s" % (a["stage"], "YES" if a["possible"] else "NO"))
    if not a["possible"]:
        for b in a["blockers"]:
            if b["what"] in ("own stage", "no way", "held", "empty"):
                print("  in the way: " + b["why"])
            else:
                print("  in the way: %s %s of %s: %s %s" % (b["what"], ("(" + b["label"] + ")") if b.get("label") else "", b["rule"], b["node"], b["why"]))
    shown = 0
    for w in a["ways"]:
        if shown >= args.ways:
            print("  ... and %d more way(s)" % (len(a["ways"]) - shown))
            break
        shown += 1
        first = w["first_stage"]
        print("  way: %s (%s)%s -- %s" % (w["rule"], w["type"], " " + w["note"] if w["note"] else "",
                                         "usable now" if w["possible"] else "from stage %d" % first if first else "never usable"))
        if w["held_until"]:
            print("      held back until stage %d" % w["held_until"])
        for p in w["parts"]:
            count = "%sx " % p["count"] if p["count"] != 1 else ""
            label = " of %s" % p["label"] if p["label"] else ""
            if p["ok"]:
                more = " (or %d others)" % (p["any_of"] - 1) if p["any_of"] > 1 else ""
                print("      %s: %s%s%s%s" % (p["role"], count, p["chosen"], label, more))
            elif p["empty"]:
                print("      %s: %s NOTHING FITS%s" % (p["role"], count, label))
            else:
                print("      %s: %sMISSING%s" % (p["role"], count, label))
                for b in p["blocked_by"][:5]:
                    print("          %s %s" % (b["node"], b["why"]))


def cmd_plan(args):
    pack = load(args)
    a = pack.plan(args.item, args.stage, args.count)
    if args.json:
        print(json.dumps(a, indent=1))
        return
    if not a["possible"]:
        print("%s cannot be had at stage %d; see: can %s %d" % (a["item"], a["stage"], a["item"], a["stage"]))
        return
    print("%dx %s at stage %d, one way (short, not the cheapest):" % (a["count"], a["item"], a["stage"]))
    print("  found (world, farming, mining, mobs):")
    for n, k in a["raw"].items():
        print("    %s %s" % (fmt_amount(n, k), n))
    if a["luck"]:
        print("  only from loot, structures or trades:")
        for n, k in a["luck"].items():
            print("    %s %s" % (fmt_amount(n, k), n))
    print("  stations: %s" % (", ".join(a["stations"]) or "none"))
    print("  steps:")
    for rid, times in a["steps"]:
        print("    %sx %s" % (times, rid))


def fmt_amount(node, k):
    return "%s mB" % k if node.startswith(("fluid:", "chem:")) else "%sx" % k


def cmd_first(args):
    pack = load(args)
    for item in args.items:
        node = pack.resolve(item)
        first = pack.first_stage(node)
        print("%s\tstage %d\t%s" % (node, pack.stage(node), "first at stage %d" % first if first else "never"))


def cmd_uses(args):
    pack = load(args)
    node = pack.resolve(args.item)
    rules = sorted({ri for ri in pack.users.get(node, ())}, key=lambda ri: (pack.rule_first(ri) or NEVER, pack.rules[ri].id))
    print("%s is asked for by %d rule(s)" % (node, len(rules)))
    for ri in rules[:args.limit]:
        r = pack.rules[ri]
        first = pack.rule_first(ri)
        print("  %s (%s) -> %s%s" % (r.id, r.type, ", ".join(o.node for o in r.outs[:4]), "  [from stage %d]" % first if first else "  [never usable]"))


def cmd_report(args):
    pack = load(args)
    text = report.write(pack, args.out, args.lists)
    if not args.out:
        print(text)
    else:
        print("report written to %s" % args.out)


def cmd_coverage(args):
    pack = load(args)
    print(report.coverage_text(pack, full=args.full))


def cmd_structures(args):
    if not args.dump:
        raise SystemExit("name the dump's folder with --dump or in the environment variable KW_FACTS")
    n, bad = structfiles.write(args.server, os.path.join(args.dump, "structures.jsonl"))
    print("%d structure files read from %s, %d could not be read" % (n, args.server, bad))


def main(argv=None):
    p = argparse.ArgumentParser(prog="trees", description="Crafting trees of the pack, from a facts dump of a running server.")
    p.add_argument("--dump", default=DEFAULT_DUMP, help="the folder of the facts dump (or set KW_FACTS)")
    p.add_argument("--stages", help="a folder with stageN.json files to use instead of the dump's stages")
    p.add_argument("--move", action="append", metavar="ITEM=STAGE", help="try an item in another stage (1 unlocks it); may be given more than once")
    p.add_argument("--no-cache", action="store_true", help="work everything out again")
    sub = p.add_subparsers(dest="cmd", required=True)

    s = sub.add_parser("tree", help="every way to make a thing, down to what is not made")
    s.add_argument("item")
    s.add_argument("--stage", type=int, help="follow only what is usable at this stage")
    s.add_argument("--depth", type=int, default=4)
    s.add_argument("--ways", type=int, default=3, help="ways shown per thing below the top")
    s.add_argument("--json", action="store_true")
    s.set_defaults(func=cmd_tree)

    s = sub.add_parser("can", help="can a thing be made at a stage, and what stands in the way")
    s.add_argument("item")
    s.add_argument("stage", type=int)
    s.add_argument("--ways", type=int, default=6)
    s.add_argument("--json", action="store_true")
    s.set_defaults(func=cmd_can)

    s = sub.add_parser("plan", help="one way to have a thing at a stage, down to what is found, with amounts")
    s.add_argument("item")
    s.add_argument("stage", type=int)
    s.add_argument("--count", type=int, default=1)
    s.add_argument("--json", action="store_true")
    s.set_defaults(func=cmd_plan)

    s = sub.add_parser("first", help="the first stage at which things can be had")
    s.add_argument("items", nargs="+")
    s.set_defaults(func=cmd_first)

    s = sub.add_parser("uses", help="what asks for a thing")
    s.add_argument("item")
    s.add_argument("--limit", type=int, default=40)
    s.set_defaults(func=cmd_uses)

    s = sub.add_parser("report", help="everything that is wrong in the whole pack")
    s.add_argument("--out", help="write the report here instead of printing it")
    s.add_argument("--lists", help="a folder for the full lists as tab separated files")
    s.set_defaults(func=cmd_report)

    s = sub.add_parser("coverage", help="which recipe types were read, partly read, not read")
    s.add_argument("--full", action="store_true", help="with the reasons and the open ends of every type")
    s.set_defaults(func=cmd_coverage)

    s = sub.add_parser("structures", help="read the structure files of a server's mods into the dump")
    s.add_argument("server", help="the server's folder (with mods/, libraries/, kubejs/)")
    s.set_defaults(func=cmd_structures)

    args = p.parse_args(argv)
    try:
        args.func(args)
    except BrokenPipeError:
        sys.exit(0)
