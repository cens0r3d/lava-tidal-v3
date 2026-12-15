#!/usr/bin/env bash
# Builds the Lavalink v3 TikTok source plugin (no Gradle needed).
set -euo pipefail
cd "$(dirname "$0")"

VERSION="${VERSION:-1.0.0}"
rm -rf out
mkdir -p out

javac -encoding UTF-8 --release 17 -Xlint:-options \
  -cp "lib/*" \
  -d out \
  $(find src -name '*.java')

jar --create --file "tidal-plugin-${VERSION}.jar" -C out . -C res .

echo "built: $(pwd)/tidal-plugin-${VERSION}.jar"
jar --list --file "tidal-plugin-${VERSION}.jar" | head -20
