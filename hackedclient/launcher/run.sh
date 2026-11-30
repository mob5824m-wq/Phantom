#!/bin/sh
set -eu
cd "$(dirname "$0")"
CP="build/classes"
for jar in lib/*.jar; do
  if [ -f "$jar" ]; then
    CP="$CP:$jar"
  fi
done
exec java -cp "$CP" phantom.launcher.LauncherApp "$@"
