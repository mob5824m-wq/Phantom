#!/bin/sh
set -eu

DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
cd "$DIR"

# The launcher is compiled with --release 21; run it on Java 21+ so the error is readable.
if command -v java >/dev/null 2>&1; then
  JAVA_MAJOR=$(java -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p' | head -n1)
  case "${JAVA_MAJOR:-0}" in
    ''|*[!0-9]*) JAVA_MAJOR=0 ;;
  esac
  if [ "$JAVA_MAJOR" -lt 21 ]; then
    echo "Phantom Launcher needs Java 21 or newer (found: $(java -version 2>&1 | head -n1))."
    exit 1
  fi
fi

if [ ! -f "$DIR/build/classes/phantom/launcher/LauncherApp.class" ]; then
  echo "Launcher classes are missing. Building first..."
  # Launcher classes only: running should not force a full Gradle jar build.
  # Build the mod jars explicitly with launcher/build.sh (or the root build script).
  sh "$DIR/build.sh" --launcher-only
fi

CP="$DIR/build/classes"
for jar in "$DIR"/lib/*.jar; do
  if [ -f "$jar" ]; then
    CP="$CP:$jar"
  fi
done

exec java -cp "$CP" phantom.launcher.LauncherApp "$@"
