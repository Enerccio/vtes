#!/usr/bin/env python3
"""Mixes tables of five from the decks of data/decks so that no two decks at a table bring the same star vampire.

A star is a vampire a deck holds in two or more copies, or any with capacity 8 or more; two decks clash when a star of one is in the
other's crypt, too (they would contest it). Anarch Convert and New Blood don't count: they are
unique too, but they mostly leave play as they enter.

Usage: scripts/deck_tables.py [--precons] [--seed N] [--any]
Prints the clashing pairs, how many tables of five are possible, and a mix where every deck plays once (as few decks as
possible play twice to fill the last table). Exported decks without 60 to 90 library cards are left out (rulebook p. 3). --precons adds the precons, --any counts every shared vampire as a clash.
"""
import argparse
import csv
import itertools
import os
import random
import re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FREE = {"Anarch Convert", "New Blood"}


def crypts():
    names = {}
    with open(os.path.join(ROOT, "vtescrypt.csv"), encoding="utf-8-sig") as f:
        for r in csv.DictReader(f):
            names[int(r["Id"])] = (r["Name"], int(r["Capacity"]))
    return names


def deck(path, ids):
    """name -> [copies, capacity] of the crypt, and whether it is a VDB export (a deck of ours, not a precon)."""
    text = open(path, encoding="utf-8").read()
    out = {}
    if "Crypt (" in text:
        for m in re.finditer(r"^\s*(\d+)x\s+(.+?)\s{2,}(\d+)\s", text[text.index("Crypt ("):text.index("Library (")], re.M):
            out[m[2]] = [int(m[1]), int(m[3])]
        return out, True
    for line in text.splitlines():
        f = line.split("\t")
        if len(f) >= 3 and f[0].isdigit() and int(f[1]) in ids:
            out[ids[int(f[1])][0]] = [int(f[0]), ids[int(f[1])][1]]
    return out, False


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument("--precons", action="store_true")
    a.add_argument("--any", action="store_true")
    a.add_argument("--seed", type=int, default=1)
    a = a.parse_args()
    ids = crypts()
    decks = {}
    for line in open(os.path.join(ROOT, "data/decks/index.txt"), encoding="utf-8"):
        if line.strip():
            c, own = deck(os.path.join(ROOT, "data/decks", line.strip()), ids)
            size = re.search(r"Library \((\d+)", open(os.path.join(ROOT, "data/decks", line.strip()), encoding="utf-8").read())
            if (own and 60 <= int(size[1]) <= 90) or (a.precons and not own):
                decks[line.strip()[:-4]] = {k: v for k, v in c.items() if k not in FREE}
    names = sorted(decks)
    clash = {}
    for x, y in itertools.combinations(names, 2):
        shared = [v for v in decks[x] if v in decks[y]
                  and (a.any or max(decks[x][v][0], decks[y][v][0]) > 1 or decks[x][v][1] >= 8)]
        if shared:
            clash[x, y] = shared
    print(f"{len(names)} decks, {len(clash)} pairs that clash:")
    for (x, y), v in clash.items():
        print(f"  {x} / {y}: {', '.join(v)}")
    bad = set(clash) | {(y, x) for x, y in clash}
    free = lambda t: all(p not in bad for p in itertools.combinations(t, 2))
    count = sum(1 for t in itertools.combinations(names, 5) if free(t)) if len(names) <= 45 else None
    print(f"\npossible tables of five: {count}")
    rnd = random.Random(a.seed)
    size = -(-len(names) // 5)
    for _ in range(100_000):
        order = names[:]
        rnd.shuffle(order)
        order.sort(key=lambda d: -sum(d in p for p in clash))  # the decks with the most clashes sit first
        tables = [[] for _ in range(size)]
        for d in order:
            fit = [t for t in tables if len(t) < 5 and free(t + [d])]
            if not fit:
                break
            rnd.choice(fit).append(d)
        else:
            twice = []
            for t in tables:
                while len(t) < 5:
                    more = [d for d in names if d not in t and d not in twice and free(t + [d])]
                    if not more:
                        break
                    twice.append(rnd.choice(more))
                    t.append(twice[-1])
            if all(len(t) == 5 for t in tables):
                break
    else:
        raise SystemExit("no mix found")
    print(f"\na mix with every deck: {size} tables" + (f" (twice: {', '.join(twice)})" if twice else ""))
    for i, t in enumerate(tables, 1):
        rnd.shuffle(t)
        print(f"  {i}. {', '.join(t)}")


if __name__ == "__main__":
    main()
