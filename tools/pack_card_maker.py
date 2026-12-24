#!/usr/bin/env python3
"""Packs the files of the card maker (pyvtesmaker) into a zip that the card designer of this app imports.

    tools/pack_card_maker.py <the maker's folder> <zip to write> [--scripts <folder>] [<file>.json ...]

Without names it takes every JSON file of the folder that has cards in it, each with its folder "<name> Arts". The
folder of scripts may have, all of them optional:

    scripts/<uuid>.vtes           scripts of the cards, by the maker's ids
    scripts-partial/<uuid>.vtes   scripts that don't do everything yet: these cards come as drafts
    triage.csv                    columns uuid, group and piece/reason: for the groups C, D and E the reason is what
                                  still has to be done with the card

Nothing but the zip is written. Pictures the app can't read (WebP), or that are too large for it, are converted with sips, which
macOS has; the part of a picture that a card shows is converted along.
"""
import argparse
import csv
import json
import pathlib
import struct
import subprocess
import sys
import tempfile
import unicodedata
import zipfile

MOST_BYTES = 9_000_000  # the app takes 10 MB
MOST_SIDE = 4000


def cards(file):
    """The cards of a JSON file of the maker's by their keys, none when it is another file."""
    try:
        data = json.loads(file.read_text(encoding="utf-8"))
    except (ValueError, OSError):
        return {}
    if not isinstance(data, dict):
        return {}
    return {k: v for k, v in data.items() if isinstance(v, dict) and "card_type" in v and "name" in v and v.get("uuid")}


def find(folder, file, named):
    """The picture that a card names: as it says, or in the folder of the file's pictures, whatever its type is now."""
    if not named or named.endswith("Dummy.png"):
        return None
    path = pathlib.PurePosixPath(named.replace("\\", "/"))
    arts = folder / (file.stem + " Arts")
    for p in [folder / path, arts / path.name]:
        if p.is_file():
            return p
    for p in sorted(arts.glob("*")) if arts.is_dir() else []:
        if p.stem == path.name or p.stem == path.stem:
            return p
    return None


def png_or_jpeg(data):
    return data[:8] == b"\x89PNG\r\n\x1a\n" or data[:3] == b"\xff\xd8\xff"


def sides(path):
    out = subprocess.run(["sips", "-g", "pixelWidth", "-g", "pixelHeight", str(path)], capture_output=True, text=True, check=True).stdout
    values = [int(line.split(":")[1]) for line in out.splitlines() if "pixel" in line]
    return values[0], values[1]


def png_sides(data):
    return struct.unpack(">II", data[16:24]) if data[:8] == b"\x89PNG\r\n\x1a\n" else None


def picture(path):
    """The picture as the app can read it, its file type, and by how much it was made smaller."""
    data = path.read_bytes()
    size = png_sides(data)
    if png_or_jpeg(data) and len(data) <= MOST_BYTES and (size is None or max(size) <= MOST_SIDE):
        return data, ".png" if data[0] == 0x89 else ".jpg", 1
    with tempfile.TemporaryDirectory() as tmp:
        out = pathlib.Path(tmp) / "picture.jpg"
        width, height = sides(path)
        command = ["sips", "-s", "format", "jpeg", "-s", "formatOptions", "92"]
        if max(width, height) > MOST_SIDE:
            command += ["-Z", str(MOST_SIDE)]
        subprocess.run(command + [str(path), "--out", str(out)], capture_output=True, check=True)
        return out.read_bytes(), ".jpg", min(1, MOST_SIDE / max(width, height))


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("folder", type=pathlib.Path)
    parser.add_argument("zip", type=pathlib.Path)
    parser.add_argument("files", nargs="*", help="names of JSON files in the folder; without any: all that have cards")
    parser.add_argument("--scripts", type=pathlib.Path, help="the folder with scripts/, scripts-partial/ and triage.csv")
    a = parser.parse_intermixed_args()
    files = [a.folder / f for f in a.files] or sorted(a.folder.glob("*.json"))
    found = [(f, cards(f)) for f in files]
    found = [(f, c) for f, c in found if c]
    if not found:
        sys.exit("There are no cards in " + str(a.folder))
    # a card that is in two files belongs to the larger one, as in the app
    found.sort(key=lambda x: (-len(x[1]), x[0].name))
    ids = set()
    missing = 0
    with zipfile.ZipFile(a.zip, "w", zipfile.ZIP_DEFLATED) as z:
        def write(name, data):
            z.writestr(unicodedata.normalize("NFC", name), data)

        for file, saved in found:
            pictures = 0
            twice = 0
            for card in saved.values():
                if card["uuid"] in ids:
                    twice += 1
                    continue
                ids.add(card["uuid"])
                for field, end in (("art_path", ""), ("set_image", "_set"), ("custom_clan", "_clan")):
                    named = card.get(field)
                    path = find(a.folder, file, named) if isinstance(named, str) else None
                    if path is None:
                        missing += field == "art_path" and bool(named) and not named.endswith("Dummy.png")
                        continue
                    try:
                        data, kind, smaller = picture(path)
                    except (OSError, subprocess.CalledProcessError):
                        print("A picture can't be converted and is left out:", path.name)
                        continue
                    name = file.stem + " Arts/" + card["uuid"] + end + kind
                    write(name, data)
                    card[field] = name
                    if field == "art_path" and smaller < 1 and card.get("art_box"):
                        card["art_box"] = [v * smaller for v in card["art_box"]]
                    pictures += 1
            write(file.name, json.dumps(saved, ensure_ascii=False, indent=1))
            print(f"{file.name}: {len(saved) - twice} cards" + (f" ({twice} more are in another file too)" if twice else "") + f", {pictures} pictures")
        if a.scripts:
            count = {}
            for sub in ("scripts", "scripts-partial"):
                for script in sorted((a.scripts / sub).glob("*.vtes")):
                    if script.stem in ids:
                        write(f"{sub}/{script.name}", script.read_bytes())
                        count[sub] = count.get(sub, 0) + 1
            triage = a.scripts / "triage.csv"
            if triage.is_file():
                with triage.open(encoding="utf-8", newline="") as f:
                    for row in csv.DictReader(f):
                        if row.get("uuid") in ids and row.get("group") in ("C", "D", "E") and row.get("piece/reason"):
                            write(f"unfinished/{row['uuid']}.txt", row["piece/reason"])
            print("Scripts:", count.get("scripts", 0), "whole,", count.get("scripts-partial", 0), "that don't do everything yet")
    if missing:
        print(missing, "cards name a picture that is not there")
    print(f"{a.zip}: {a.zip.stat().st_size / 1e6:.1f} MB")


if __name__ == "__main__":
    main()
