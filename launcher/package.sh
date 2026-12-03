#!/bin/sh
# Builds the installable Phantom launcher with jpackage: a self-contained application image that
# bundles the JDK's Java runtime and the built mod jars (so no Java install is needed to run it),
# the platform installer(s), and a portable archive of the image. Needs a JDK (not a JRE) and the
# launcher classes, which are built first. The bundled runtime is the JDK used to package; use
# JDK 25+ so the installed app can launch Minecraft 26.3 (the app itself needs Java 21+, and the
# classes are compiled for Java 21). Linux / macOS / Debian.
#
#   bash package.sh                     # app image + this OS's installers (.deb/.rpm, .dmg/.pkg)
#   bash package.sh --version 1.2.0     # explicit app version (default: mod_version from gradle.properties)
#   bash package.sh --types app-image   # only the unpacked image and the portable archive
#   bash package.sh --mod-jars DIR      # bundle the Phantom mod jars found in DIR
#                                       # (default: the checkout's build/libs folders)
#   bash package.sh --require-mod-jars  # fail unless the NeoForge, Fabric and Forge jars are all bundled
#
# Installers whose build tool is missing are skipped with a warning (rpmbuild for .rpm, dpkg-deb for
# .deb); the app image and the portable archive are always produced. Output goes to dist/ (ignored by
# git) and is listed at the end. Everything runs through packaging/Packager.java; run it with --help
# for all options.
set -eu

# Relative --mod-jars/--dest paths belong to the caller's directory, not to launcher/.
PHANTOM_INVOCATION_DIR="${PHANTOM_INVOCATION_DIR:-$PWD}"
export PHANTOM_INVOCATION_DIR

cd "$(dirname "$0")"

sh build.sh --launcher-only

# The packager needs a JDK (javac to compile it, jpackage to run it): JAVA_HOME first, then the javac
# on PATH, falling back to the usual install locations exactly like build.sh.
JAVA_BIN=""
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
  JAVA_BIN="$JAVA_HOME/bin/java"
elif command -v java >/dev/null 2>&1 && command -v javac >/dev/null 2>&1; then
  JAVA_BIN="java"
else
  for candidate in "$HOME"/.gradle/jdks/*/bin/java /usr/lib/jvm/*/bin/java /opt/*/bin/java; do
    if [ -x "$candidate" ] && [ -x "$(dirname "$candidate")/javac" ]; then
      JAVA_BIN="$candidate"
      break
    fi
  done
fi

if [ -z "$JAVA_BIN" ]; then
  echo "A JDK (java and javac, for jpackage) was not found. Set JAVA_HOME and try again." >&2
  exit 1
fi

JAVAC="$(dirname "$JAVA_BIN")/javac"
if [ ! -x "$JAVAC" ]; then
  echo "$JAVA_BIN belongs to a JRE; packaging needs a JDK (set JAVA_HOME to it)." >&2
  exit 1
fi

mkdir -p build/tools
"$JAVAC" --release 21 -encoding UTF-8 -d build/tools packaging/Packager.java
exec "$JAVA_BIN" -cp build/tools Packager "$@"
