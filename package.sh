#!/bin/sh
# Builds the installable Phantom launcher (self-contained app image with a bundled Java runtime plus
# the OS installers). Linux / macOS / Debian. Needs a JDK 21+; pass --help for the options.
set -eu
PHANTOM_INVOCATION_DIR="${PHANTOM_INVOCATION_DIR:-$PWD}"
export PHANTOM_INVOCATION_DIR
cd "$(dirname "$0")"
exec sh launcher/package.sh "$@"
