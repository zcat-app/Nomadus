#!/usr/bin/env bash
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
sourcepath="$here/../src/main/java"
javac -Xlint:all -Werror -d "$work" -sourcepath "$sourcepath" "$here/LocalizationChecks.java"
java -cp "$work" io.github.zcat_app.nomadus.LocalizationChecks "$sourcepath/io/github/zcat_app/nomadus"
