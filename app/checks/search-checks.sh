#!/usr/bin/env bash
# Runs the host checks for the plain-Java search logic. Needs a JDK and nothing else; nothing is
# installed. With a server address, the checks also read that server once (GET requests only).
#
#   app/checks/search-checks.sh [http://server:8080]
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
# Temporary files go under $TMPDIR when it is set (a sandbox may allow nothing else), else /tmp/opencode.
scratch=${TMPDIR:-/tmp/opencode}
[ -d "$scratch" ] || scratch=/tmp
work=$(mktemp -d "$scratch/nomadus-search-checks.XXXXXX")
trap 'rm -rf "$work"' EXIT
javac -Xlint:all -Werror -d "$work" -sourcepath "$here/../src/main/java" "$here/SearchChecks.java"
java -cp "$work" io.github.zcat_app.nomadus.SearchChecks "$@"
