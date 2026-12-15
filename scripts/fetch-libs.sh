#!/usr/bin/env bash
# Extracts the compile-time dependencies from a Lavalink v3 jar (e.g. Red's Lavalink.jar) into ./lib.
set -euo pipefail
LAVALINK_JAR="${1:?usage: scripts/fetch-libs.sh /path/to/Lavalink.jar}"
cd "$(dirname "$0")/.."
mkdir -p lib
unzip -o -q -j "$LAVALINK_JAR" \
  "BOOT-INF/lib/plugin-api-*.jar" \
  "BOOT-INF/lib/lavaplayer-*.jar" \
  "BOOT-INF/lib/lava-common-*.jar" \
  "BOOT-INF/lib/lavaplayer-natives-*.jar" \
  "BOOT-INF/lib/jackson-*.jar" \
  "BOOT-INF/lib/httpclient-*.jar" \
  "BOOT-INF/lib/httpcore-*.jar" \
  "BOOT-INF/lib/commons-io-*.jar" \
  "BOOT-INF/lib/commons-codec-*.jar" \
  "BOOT-INF/lib/commons-logging-*.jar" \
  "BOOT-INF/lib/spring-context-*.jar" \
  "BOOT-INF/lib/spring-beans-*.jar" \
  "BOOT-INF/lib/spring-core-*.jar" \
  "BOOT-INF/lib/spring-boot-2*.jar" \
  "BOOT-INF/lib/slf4j-api-*.jar" \
  "BOOT-INF/lib/netty-*.jar" \
  "BOOT-INF/lib/simpleclient_common-*.jar" \
  "BOOT-INF/lib/wildfly-common-*.jar"
echo "lib contains $(ls lib | wc -l) jars"
ls lib
