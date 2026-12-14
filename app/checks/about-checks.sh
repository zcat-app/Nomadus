#!/usr/bin/env bash
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d "${TMPDIR:-/tmp}/nomadus-about.XXXXXX")
trap 'rm -rf "$work"' EXIT
javac -Xlint:all -Werror -d "$work" -sourcepath "$here/../src/main/java" "$here/AboutChecks.java"
java -cp "$work" io.github.zcat_app.nomadus.AboutChecks
