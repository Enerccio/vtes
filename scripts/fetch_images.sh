#!/usr/bin/env bash
# Download the default card image for every card from KRCG into data/images/<card_id>.jpg.
# Also refreshes data/krcg/vtes.json (KRCG card data, which holds the image URLs).
# Resumable: images already on disk are skipped. Usage: scripts/fetch_images.sh [parallelism]
set -euo pipefail
cd "$(dirname "$0")/.."
PAR="${1:-4}"
mkdir -p data/krcg data/images
curl -sSfL -o data/krcg/vtes.json.tmp https://static.krcg.org/data/vtes.json
mv data/krcg/vtes.json.tmp data/krcg/vtes.json

list_missing() {
  python3 -I - <<'EOF'
import json, os
for c in json.load(open("data/krcg/vtes.json")):
    dst = "data/images/%s.jpg" % c["id"]
    if c.get("url") and not os.path.exists(dst):
        print(c["url"], dst)
EOF
}

list_missing | xargs -r -n2 -P"$PAR" sh -c 'curl -sSfL --retry 3 -o "$1.part" "$0" && mv "$1.part" "$1" || echo "FAILED $0" >&2'
echo "Images on disk: $(ls data/images | grep -c '\.jpg$')"
echo "Still missing: $(list_missing | wc -l)"
