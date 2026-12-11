#!/usr/bin/env bash
# Re-copies the Church Drive UI kit sources verbatim from a church-drive-cards checkout.
# Usage: scripts/sync-uikit.sh /path/to/church-drive-cards
set -euo pipefail
src="${1:?path to a church-drive-cards checkout}/companion/android/uikit/src"
[ -d "$src" ] || { echo "no $src" >&2; exit 1; }
here="$(cd "$(dirname "$0")/.." && pwd)"
rm -rf "$here/uikit/src"
cp -r "$src" "$here/uikit/src"
echo "uikit/src now matches $(git -C "$1" rev-parse --short HEAD) of church-drive-cards"
