#!/usr/bin/env bash
# Пересоздаёт src/main/packaging/MacMusicTagger.icns из tools/IconGen.java.
set -euo pipefail
cd "$(dirname "$0")/.."

JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

"$JAVA" tools/IconGen.java "$WORK/icon_1024.png"

SET="$WORK/MacMusicTagger.iconset"
mkdir -p "$SET"
for size in 16 32 128 256 512; do
  sips -z $size $size "$WORK/icon_1024.png" --out "$SET/icon_${size}x${size}.png" >/dev/null
  double=$((size * 2))
  sips -z $double $double "$WORK/icon_1024.png" --out "$SET/icon_${size}x${size}@2x.png" >/dev/null
done

mkdir -p src/main/packaging
iconutil -c icns "$SET" -o src/main/packaging/MacMusicTagger.icns
cp "$WORK/icon_1024.png" src/main/packaging/MacMusicTagger.png
echo "Wrote src/main/packaging/MacMusicTagger.icns"
