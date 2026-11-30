#!/bin/sh
set -eu

cd "$(dirname "$0")"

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
