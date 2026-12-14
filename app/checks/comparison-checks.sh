#!/usr/bin/env bash
# Optional arguments are UTF-8 source fields for additional lossless formatting checks.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d "${TMPDIR:-/tmp}/nomadus-compare.XXXXXX")
trap 'rm -rf "$work"' EXIT
javac -Xlint:all -Werror -d "$work" -sourcepath "$here/../src/main/java" "$here/ComparisonChecks.java"
java -cp "$work" io.github.zcat_app.nomadus.ComparisonChecks "$@"
