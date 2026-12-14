#!/usr/bin/env bash
# Optional argument is a saved GET /docs/faq response. The checks never contact a server.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d "${TMPDIR:-/tmp}/nomadus-help.XXXXXX")
trap 'rm -rf "$work"' EXIT
javac -Xlint:all -Werror -d "$work" -sourcepath "$here/../src/main/java" "$here/HelpChecks.java"
java -cp "$work" io.github.zcat_app.nomadus.HelpChecks "$@"
