#!/usr/bin/env bash
# Puts the complete source tree of the app together:
#   the pinned engine (engine/ENGINE.lock) + overlay/ + scripts/patch_engine.py
# Usage: scripts/prepare_engine.sh [target folder]   (default: build/engine)
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT="${1:-$ROOT/build/engine}"
URL="$(sed -n 's/^URL=//p' "$ROOT/engine/ENGINE.lock")"
COMMIT="$(sed -n 's/^COMMIT=//p' "$ROOT/engine/ENGINE.lock")"
[[ -n "$URL" && "$COMMIT" =~ ^[0-9a-f]{40}$ ]] || { echo "engine/ENGINE.lock is not valid" >&2; exit 1; }

if [[ -e "$OUT" ]]; then
	echo "$OUT already exists. Delete it first to prepare a clean tree." >&2
	exit 1
fi
mkdir -p "$OUT"
git -C "$OUT" init -q
git -C "$OUT" remote add origin "$URL"
git -C "$OUT" fetch -q --depth 1 origin "$COMMIT"
git -C "$OUT" checkout -q --detach FETCH_HEAD
[[ "$(git -C "$OUT" rev-parse HEAD)" == "$COMMIT" ]] || { echo "engine commit mismatch" >&2; exit 1; }

cp -a "$ROOT/overlay/." "$OUT/"
python3 "$ROOT/scripts/patch_engine.py" "$OUT"
echo "Ready: $OUT/platforms/android (engine $COMMIT)"
