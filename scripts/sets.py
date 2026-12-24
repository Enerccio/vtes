#!/usr/bin/env python3
"""Writes vtes-engine/src/main/resources/sets.txt from the VEKN CSVs: the sets, the preconstructed decks with their cards, and
every official card with its name and the sets it is in, with its rarity there. Run after a refresh of the CSVs (CardSearchTest compares the two)."""
import collections
import csv
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parent.parent
# precons that are not called by the clan of their crypt
NAMES = {("Anarchs", "AB"): "Anarch Barons", ("Anarchs", "AG"): "Anarch Gang", ("KMW", "Al"): "Alastors", ("KMW", "An"): "Anathema",
         ("KMW", "B"): "Baali", ("HttB", "Gar"): "Gargoyles", ("HttB", "Kia"): "Kiasyd", ("HttB", "Sal"): "Salubri antitribu",
         ("HttB", "Sam"): "Samedi", ("SP", "DoF"): "Den of Fiends", ("SP", "LB"): "Libertine Ball", ("SP", "PoS"): "Parliament of Shadows",
         ("SP", "PwN"): "Pact with Nephandi", ("SV5", "Caine"): "Path of Caine", ("SV5", "Cathari"): "Path of Cathari",
         ("SV5", "Death"): "Path of Death and the Soul", ("SV5", "Power"): "Path of Power and the Inner Voice"}
# common, uncommon, rare, vampire, and how often the card is on its sheet; the other codes are precons and boxes
RARITY = re.compile(r"[CURV](?:\d+½?|½)?")
CLANS = {"Assamite": "Banu Haqim", "Follower of Set": "Ministry"}  # today's names, for the V5 sets


def rows(name):
    return list(csv.DictReader(open(ROOT / name, encoding="utf-8-sig")))


sets = {r["Abbrev"]: (r["Full Name"], r["Release Date"][:4]) for r in rows("vtessets.csv")}
sets.update({"POD": ("Print on demand", ""), "Promo": ("Promos", "")})
cards, precons, clans = [], collections.defaultdict(dict), {}
for file in ("vtescrypt.csv", "vteslib.csv"):
    for r in rows(file):
        if file == "vtescrypt.csv":
            clans[r["Id"]] = r["Clan"]
        codes = {}
        for part in filter(None, (s.strip() for s in r["Set"].split(","))):
            code, _, how = part.partition(":")
            code = "Promo" if code.lower().startswith("promo") else code
            codes.setdefault(code, []).extend(q.strip() for q in how.split("/") if RARITY.fullmatch(q.strip()))
            for q in how.split("/"):
                m = re.fullmatch(r"(DoF|LB|PoS|PwN)(\d*)", q) if code == "SP" else re.fullmatch(r"P([A-Za-z]+)(\d*)", q)
                if m:
                    of = precons[code, m[1]]
                    of[r["Id"]] = of.get(r["Id"], 0) + int(m[2] or 1)
        cards.append((r["Id"], [c + (":" + "/".join(q) if q else "") for c, q in codes.items()], r["Type"], r.get("Group") or "", r["Name"] + (" (ADV)" if r.get("Adv") else "")))
used = {c for card in cards for c in (s.partition(":")[0] for s in card[1])}
out = ["# Written by scripts/sets.py from the VEKN CSVs. S: a set (code, name, year); P: a preconstructed deck (set, name, cards); "
       "C: a card (its sets with its rarity on their sheets, type, group and name)."]
out += [f"S\t{c}\t{n}\t{y}" for c, (n, y) in sets.items() if c in used]
order = list(sets)
for (code, short), of in sorted(precons.items(), key=lambda e: (order.index(e[0][0]), e[0][1])):
    crypt = collections.Counter()
    for card, n in of.items():
        if card in clans:
            crypt[clans[card]] += n
    clan = crypt.most_common(1)[0][0]
    name = NAMES.get((code, short)) or (CLANS.get(clan, clan) if code in ("V5", "V5A", "V5C", "NB2", "NB3") else clan)
    out.append(f"P\t{code}\t{name}\t" + ",".join(f"{c}:{n}" for c, n in of.items()))
out += [f"C\t{card}\t{','.join(codes)}\t{kind}\t{group}\t{name}" for card, codes, kind, group, name in cards]
(ROOT / "vtes-engine/src/main/resources/sets.txt").write_text("\n".join(out) + "\n", encoding="utf-8")
