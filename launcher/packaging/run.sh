#!/bin/sh
# Starts the portable Phantom launcher. Prefers the unpacked application image next to this script
# (@NAME@/ or @NAME@.app, which brings its own Java runtime); otherwise runs phantom-launcher-*.jar
# with a Java 21+ found on this system (JAVA_HOME, PATH, then the usual install locations).
# Arguments are passed to the launcher (for example --version). Linux / macOS / Debian.
set -eu

DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)

if [ -x "$DIR/@NAME@/bin/@NAME@" ]; then
  exec "$DIR/@NAME@/bin/@NAME@" "$@"
fi
if [ -x "$DIR/@NAME@.app/Contents/MacOS/@NAME@" ]; then
  exec "$DIR/@NAME@.app/Contents/MacOS/@NAME@" "$@"
fi

JAR=$(ls "$DIR"/phantom-launcher-*.jar 2>/dev/null | head -n 1 || true)
if [ -z "$JAR" ]; then
  echo "No @NAME@ application image or phantom-launcher-*.jar was found next to run.sh." >&2
  exit 1
fi

# Major version of a java executable ("21.0.5" -> 21, "1.8.0_342" -> 8).
java_major() {
  "$1" -version 2>&1 | sed -n 's/.*version "\([^"]*\)".*/\1/p' | head -n 1 | sed 's/^1\.//' | cut -d. -f1
}

JAVA_BIN=""
for candidate in "${JAVA_HOME:+$JAVA_HOME/bin/java}" "$(command -v java 2>/dev/null || true)" \
    "$HOME"/.gradle/jdks/*/bin/java /usr/lib/jvm/*/bin/java /opt/*/bin/java \
    /Library/Java/JavaVirtualMachines/*/Contents/Home/bin/java; do
  [ -n "$candidate" ] && [ -x "$candidate" ] || continue
  MAJOR=$(java_major "$candidate" 2>/dev/null || true)
  case "$MAJOR" in
    ''|*[!0-9]*) continue ;;
  esac
  if [ "$MAJOR" -ge 21 ]; then
    JAVA_BIN="$candidate"
    break
  fi
done

if [ -z "$JAVA_BIN" ]; then
  echo "Java 21 or newer was not found. Install it (https://adoptium.net) or set JAVA_HOME, then run run.sh again." >&2
  exit 1
fi

exec "$JAVA_BIN" -jar "$JAR" "$@"
