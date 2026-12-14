#!/usr/bin/env bash
# No network or Android runtime. An optional Kiwix origin adds live, read-only checks.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d "${TMPDIR:-/tmp}/nomadus-wiki.XXXXXX")
trap 'rm -rf "$work"' EXIT
javac -Xlint:all -Werror -d "$work" -sourcepath "$here/../src/main/java" "$here/WikiChecks.java"
java -cp "$work" io.github.zcat_app.nomadus.WikiChecks "$work" "$@"
