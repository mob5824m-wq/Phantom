#!/bin/sh
# Builds everything: the Phantom launcher classes plus the NeoForge, Fabric and Forge mod jars.
# Linux / macOS / Debian. Pass --launcher-only to build just the launcher (fast, dependency-free).
set -eu
cd "$(dirname "$0")"
exec sh launcher/build.sh "$@"
