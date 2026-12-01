#!/bin/sh
# Builds the Phantom launcher classes and (by default) the NeoForge, Fabric and Forge mod jars so
# the launcher's auto-injection can find them. Works on Linux, macOS and Debian with a JDK 21.
#
#   bash build.sh                 # launcher classes + all three mod jars (needs network for Gradle)
#   bash build.sh --launcher-only # just the launcher classes (fast, dependency-free)
#
# Mod jars are built with the Gradle wrapper. If Gradle or the network is unavailable the launcher
# is still built and a warning is printed; auto-injection then reports the missing jar until built.
set -eu

cd "$(dirname "$0")"

WITH_JARS=1
for arg in "$@"; do
  case "$arg" in
    --launcher-only|--no-jars) WITH_JARS=0 ;;
    --with-jars|--jars) WITH_JARS=1 ;;
    -h|--help)
      echo "Usage: build.sh [--launcher-only|--with-jars]"
      exit 0
      ;;
    *)
      echo "Unknown option: $arg (use --launcher-only or --with-jars)" >&2
      exit 1
      ;;
  esac
done

rm -rf build/classes
mkdir -p build/classes
find src -type f -name '*.java' -print > build/sources.txt

COMPILER=""
if [ -n "${JAVAC:-}" ] && [ -x "$JAVAC" ]; then
  COMPILER="$JAVAC"
elif command -v javac >/dev/null 2>&1; then
  COMPILER="javac"
elif [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
  COMPILER="$JAVA_HOME/bin/javac"
else
  for candidate in "$HOME"/.gradle/jdks/*/bin/javac /usr/lib/jvm/*/bin/javac /opt/*/bin/javac; do
    if [ -x "$candidate" ]; then
      COMPILER="$candidate"
      break
    fi
  done
fi

if [ -z "$COMPILER" ]; then
  echo "javac (JDK 21) was not found. Set JAVA_HOME or JAVAC and try again." >&2
  exit 1
fi

CP="build/classes"
for jar in lib/*.jar; do
  if [ -f "$jar" ]; then
    CP="$CP:$jar"
  fi
done

"$COMPILER" --release 21 -encoding UTF-8 -cp "$CP" -d build/classes @build/sources.txt
echo "Built launcher classes into build/classes"

if [ "$WITH_JARS" -eq 0 ]; then
  exit 0
fi

# Build the mod jars used by auto-injection. Each loader is independent: a failure (offline, missing
# JDK, etc.) warns and continues so the others — and the launcher — still build.
ROOT=$(CDPATH= cd -- ".." && pwd)
GRADLEW="$ROOT/gradlew"
if [ ! -f "$GRADLEW" ]; then
  echo "WARNING: Gradle wrapper not found at $GRADLEW; skipping mod jars." >&2
  exit 0
fi
FORGE_GRADLEW="$ROOT/forge/gradlew"
chmod +x "$GRADLEW" "$FORGE_GRADLEW" 2>/dev/null || true

build_jar() {
  label=$1
  wrapper=$2
  shift 2
  echo "Building $label mod jar..."
  if (cd "$ROOT" && "$wrapper" "$@" --console=plain); then
    echo "Built $label mod jar."
  else
    echo "WARNING: $label mod jar build failed (needs JDK 21 + network access)." >&2
    echo "         The launcher still works; auto-injection reports the jar as missing until built." >&2
  fi
}

build_jar "NeoForge" "$GRADLEW" build
build_jar "Fabric" "$GRADLEW" -p fabric build
# Free idle Gradle 8 daemons before a first-time Forge decompile (which runs Gradle 9 + Mavenizer).
if ! ls "$ROOT"/forge/build/libs/phantom-forge-*.jar >/dev/null 2>&1; then
  (cd "$ROOT" && "$GRADLEW" --stop >/dev/null 2>&1) || true
fi
build_jar "Forge" "$FORGE_GRADLEW" -p forge build

echo "Mod jars (when built): build/libs/, fabric/build/libs/, forge/build/libs/"
