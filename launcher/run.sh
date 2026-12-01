#!/bin/sh
set -eu

DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
cd "$DIR"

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
