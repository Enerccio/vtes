#!/usr/bin/env bash
# Fetch the official VTES rulings database (vtes-biased/vtes-rulings, MIT, used by KRCG)
# into data/rulings/, pinned to a commit. Usage: scripts/fetch_rulings.sh [commit-sha]
# Without an argument, the latest commit on main is used.
set -euo pipefail
cd "$(dirname "$0")/.."
REPO=vtes-biased/vtes-rulings
SHA="${1:-$(curl -sSf "https://api.github.com/repos/$REPO/commits/main" | python3 -I -c 'import json,sys; print(json.load(sys.stdin)["sha"])')}"
OUT=data/rulings
mkdir -p "$OUT"
for f in rulings/rulings.yaml rulings/groups.yaml rulings/references.yaml LICENSE README.md; do
  curl -sSfL -o "$OUT/$(basename "$f")" "https://raw.githubusercontent.com/$REPO/$SHA/$f"
done
echo "$SHA" > "$OUT/SOURCE_COMMIT"
echo "Fetched $REPO@$SHA into $OUT"
