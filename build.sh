#!/usr/bin/env bash
# Builds DreadAC-1.0.0.jar with the JDK only (no Maven or Gradle needed).
# Main classes use the 1.8.8 API and Java 8 bytecode, so one jar runs on 1.8.x - 26.x.
set -euo pipefail
cd "$(dirname "$0")"

OLD_API="lib/spigot-api-1.8.8.jar"
NEW_API="lib/paper-api.jar"
OUT="build/classes"
OUT_MODERN="build/classes-modern"
JAR="build/DreadAC-1.0.0.jar"

if [ ! -f "$OLD_API" ]; then
  mkdir -p lib
  curl -sSL -o "$OLD_API" \
    "https://hub.spigotmc.org/nexus/content/repositories/snapshots/org/spigotmc/spigot-api/1.8.8-R0.1-SNAPSHOT/spigot-api-1.8.8-R0.1-20160221.082514-43-shaded.jar"
fi

if [ ! -f "$NEW_API" ]; then
  mkdir -p lib
  curl -sSL -o "$NEW_API" \
    "https://repo.papermc.io/repository/maven-public/io/papermc/paper/paper-api/1.21.4-R0.1-SNAPSHOT/paper-api-1.21.4-R0.1-20250925.065901-231.jar"
fi

rm -rf "$OUT" "$OUT_MODERN" "$JAR"
mkdir -p "$OUT" "$OUT_MODERN"

CP_SEP=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) CP_SEP=";" ;; esac

# 1) Main plugin: compiled against the 1.8.8 API, Java 8 bytecode.
find src/main/java -name '*.java' ! -path '*/checks/modern/*' > build/sources.txt
javac --release 8 -encoding UTF-8 -cp "$OLD_API${CP_SEP}lib/annotations.jar" -d "$OUT" @build/sources.txt

# 2) Optional listeners for events that exist only on newer server versions.
#    They also use Java 8 bytecode and are loaded with reflection when the version supports them.
find src/main/java/com/dreadac/checks/modern -name '*.java' > build/sources-modern.txt
javac -source 8 -target 8 -Xlint:-options -encoding UTF-8 -cp "$OUT${CP_SEP}$NEW_API${CP_SEP}lib/annotations.jar${CP_SEP}lib/deps/*" -d "$OUT_MODERN" @build/sources-modern.txt

cp src/main/resources/plugin.yml src/main/resources/config.yml "$OUT"/
cp -r "$OUT_MODERN"/. "$OUT"/
jar --create --file "$JAR" -C "$OUT" .
echo "Built $JAR"
