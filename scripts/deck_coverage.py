#!/usr/bin/env python3
"""Deck coverage report for scripting planning.

Parses deck files in data/decks/ (VDB text export, or our "count<TAB>id<TAB>name" precon format),
resolves cards against the VEKN CSVs, and reports per deck: unresolved names, distinct cards, rulings
(card + group), which design-doc "hard cases" it triggers, and what is new versus a baseline set of decks.

Usage: scripts/deck_coverage.py [--baseline FILE ...] [DECK ...]
Without DECK arguments, every deck named in data/decks/index.txt is reported. Baseline decks default to Milestone 1.
"""
import argparse
import csv
import os
import re
import sys
import unicodedata
from collections import Counter, defaultdict

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DEFAULT_BASELINE = ["data/decks/v5-toreador.txt", "data/decks/v5-tremere.txt"]

# Hard cases named in docs/design.md: card name -> label.
HARD_CARDS = {
    "Rötschreck": "combat abort (Rötschreck)",
    "Sudden Reversal": "master cancel chain",
    "Wash": "master cancel / out-of-turn trifle",
    "Rewind Time": "reaction with no action, master cancel",
    "Bleeding the Vine": "master cancel",
    "Power of All": "cancel 'lock to' cost, no action",
    "Direct Intervention": "cancel as played",
    "Life Boon": "boon: keep in game, VP redirection",
    "Extremis Boon": "boon: auction",
    "Major Boon": "boon: bleed replacement",
    "Minor Boon": "boon: torpor replacement",
    "Lesser Boon": "boon: block replacement",
    "Blood Trade": "global boon ban (event)",
    "Madness Network": "off-turn actions",
    "Enkil Cog": "off-turn actions",
    "Malkavian Dementia": "temporary control",
    "Puppet Master": "temporary control",
    "Puppeteer": "temporary control",
    "Spirit Marionette": "temporary control",
    "Temptation": "temporary control",
    "The Art of Love": "temporary control",
    "Fall of the Camarilla": "global sect rewrite",
    "Fall of the Sabbat": "global sect rewrite",
    "Treaty of Laibach": "linked attributes",
    "Reversal of Fortunes": "play direction",
    "Last Stand": "turn order jump",
    "Monocle of Clarity": "natural-language question",
    "Lay Low": "blood hunt replacement",
    "Anarch Convert": "as-enters-play vs contest",
    "Agaitas, The Scholar of Antiquities": "draw from prey's library",
    "Learjet": "additional replacement draw",
    "Visit from the Capuchin": "replacement 'instead'",
    "Steely Tenacity": "alternative replacement",
    "Concealed Weapon": "two-card play, replacement count",
    "Eagle's Sight": "blocker restriction lift",
    "Telepathic Tracking": "combat end replacement",
    "Pocket Out of Time": "after-combat new combat",
    "Karl Schrekt": "requirement grant",
    "Vlad Tepes": "requirement grant",
    "Mata Hari": "requirement grant",
    "Kemintiri": "requirement grant",
    "Spell of Life": "name-unique created vampires",
    "Graverobbing": "steal from ash heap (cross-group merge)",
}

# Text patterns that imply kernel features: label -> regex on card text.
HARD_PATTERNS = {
    "cancel as played": r"cancel[^.]*as (it is|it's|they are) played",
    "out-of-turn master": r"out-of-turn",
    "do not replace (delayed)": r"do not replace",
    "replacement from elsewhere": r"draw (its|the) replacement|instead of your own",
    "take control": r"take control|takes control|gain control",
    "event (Gehenna)": r"^Gehenna\.",
    "boon trait": r"\bBoon\.",
    "wake": r"as though (it|he|she|they) (were|was) unlocked|wake|even if locked|by a locked",
    "unlock out of turn / extra actions": r"(any|another|other) Methuselah'?s (minion phase|turn)",
    "referendum / votes": r"referendum|votes?\b",
    "combat ends / press": r"combat ends|press",
    "aggravated damage": r"aggravated",
    "diablerie / blood hunt": r"diabler|blood hunt",
    "library search": r"search your (library|crypt)",
    "contest / unique interplay": r"contest",
    "merged / advanced": r"\[MERGED\]|merged",
    "hand size change": r"hand size",
    "pool gain restriction": r"cannot gain pool",
    "random": r"at random|random ",
    "title change": r"\btitle\b",
}


def norm(name):
    n = unicodedata.normalize("NFKD", name).encode("ascii", "ignore").decode().lower()
    return re.sub(r"[^a-z0-9]", "", n)


def article_variants(name):
    """'The Slaughterhouse' <-> 'Slaughterhouse, The'."""
    out = {name}
    m = re.match(r"^(.*), (The|A|An)$", name)
    if m:
        out.add(f"{m.group(2)} {m.group(1)}")
    m = re.match(r"^(The|A|An) (.*)$", name)
    if m:
        out.add(f"{m.group(2)}, {m.group(1)}")
    return out


def load_cards():
    cards, by_name = {}, defaultdict(list)
    for fn, kind in (("vtescrypt.csv", "crypt"), ("vteslib.csv", "library")):
        with open(os.path.join(ROOT, fn), encoding="utf-8") as f:
            for r in csv.DictReader(f):
                r["_kind"] = kind
                cards[r["Id"]] = r
                for v in article_variants(r["Name"]):
                    by_name[norm(v)].append(r["Id"])
    return cards, by_name


def load_rulings():
    import yaml
    with open(os.path.join(ROOT, "data/rulings/rulings.yaml"), encoding="utf-8") as f:
        rs = yaml.safe_load(f)
    with open(os.path.join(ROOT, "data/rulings/groups.yaml"), encoding="utf-8") as f:
        gs = yaml.safe_load(f)
    n = Counter()
    for k, v in rs.items():
        if not k.startswith("G"):
            n[k.split("|")[0]] += len(v)
    for g, members in gs.items():
        for m in members:
            n[m.split("|")[0]] += len(rs.get(g, []))
    return n


def resolve(name, group, cards, by_name):
    ids = by_name.get(norm(name), [])
    adv = "(ADV)" in name or "adv" in name.lower().split()
    if not ids and adv:
        ids = by_name.get(norm(name.replace("(ADV)", "")), [])
    if len(ids) > 1 and group:
        g = [i for i in ids if cards[i].get("Group") in (group, "ANY") or group == "ANY"]
        ids = g or ids
    if len(ids) > 1:
        a = [i for i in ids if bool(cards[i].get("Adv")) == adv]
        ids = a or ids
    return ids[0] if ids else None


def parse_deck(path, cards, by_name):
    """Returns (title, Counter{id: count}, [unresolved lines])."""
    title = os.path.splitext(os.path.basename(path))[0]
    deck, bad = Counter(), []
    with open(path, encoding="utf-8") as f:
        lines = f.read().splitlines()
    for line in lines:
        s = line.strip()
        if not s or s.startswith(("#", "=", "-", "[")):
            continue
        if s.lower().startswith("deck name:"):
            title = s.split(":", 1)[1].strip()
            continue
        m = re.match(r"^(\d+)\t(\d+)\t(.+)$", s)  # precon format
        if m:
            deck[m.group(2)] += int(m.group(1))
            continue
        m = re.match(r"^(\d+)\s*x\s+(.+)$", s)  # VDB: "4x Name   cap discs  title  Clan:G"
        if not m:
            continue
        count, rest = int(m.group(1)), m.group(2)
        name = re.split(r"\s{2,}", rest)[0].strip()
        gm = re.search(r":(\d+|ANY)\s*$", rest)
        cid = resolve(name, gm.group(1) if gm else None, cards, by_name)
        if cid:
            deck[cid] += count
        else:
            bad.append(s)
    return title, deck, bad


def hard_cases(cid, cards):
    r = cards[cid]
    hits = []
    for n, label in HARD_CARDS.items():
        if any(norm(v) == norm(r["Name"]) for v in article_variants(n)):
            hits.append(label)
    for label, pat in HARD_PATTERNS.items():
        if re.search(pat, r["Card Text"], re.I | re.M):
            hits.append(label)
    return hits


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--baseline", nargs="*", default=DEFAULT_BASELINE)
    ap.add_argument("decks", nargs="*")
    a = ap.parse_args()
    cards, by_name = load_cards()
    nrul = load_rulings()
    deckdir = os.path.join(ROOT, "data/decks")
    if a.decks:
        paths = a.decks
    else:  # the deck lists named in data/decks/index.txt, one file per line
        with open(os.path.join(deckdir, "index.txt"), encoding="utf-8") as f:
            paths = [os.path.join(deckdir, l.strip()) for l in f if l.strip()]
    base = set()
    for b in a.baseline:
        base |= set(parse_deck(os.path.join(ROOT, b), cards, by_name)[1])
    print(f"Baseline: {len(base)} distinct cards from {', '.join(os.path.basename(b) for b in a.baseline)}\n")
    union_new = set()
    for p in paths:
        title, deck, bad = parse_deck(p, cards, by_name)
        crypt = sum(c for i, c in deck.items() if cards[i]["_kind"] == "crypt")
        lib = sum(c for i, c in deck.items() if cards[i]["_kind"] == "library")
        new = [i for i in deck if i not in base]
        union_new |= set(new)
        print(f"=== {title}  ({os.path.basename(p)})")
        print(f"  crypt {crypt}, library {lib}, distinct {len(deck)}, new vs baseline {len(new)}, "
              f"rulings on new cards {sum(nrul[i] for i in new)}")
        if bad:
            print(f"  UNRESOLVED: {bad}")
        labels = defaultdict(list)
        for i in deck:
            for h in hard_cases(i, cards):
                labels[h].append(cards[i]["Name"])
        for h in sorted(labels, key=lambda h: (h not in HARD_CARDS.values(), h)):
            print(f"  - {h}: {', '.join(sorted(set(labels[h])))}")
        print()
    print(f"All decks together add {len(union_new)} distinct cards beyond the baseline, "
          f"with {sum(nrul[i] for i in union_new)} rulings.")


if __name__ == "__main__":
    sys.exit(main())
