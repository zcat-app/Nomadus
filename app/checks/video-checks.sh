#!/usr/bin/env bash
# No network or Android runtime. Optional real TED and Urban metadata adds live, read-only checks.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d "${TMPDIR:-/tmp}/nomadus-video.XXXXXX")
trap 'rm -rf "$work"' EXIT
javac -Xlint:all -Werror -d "$work" -sourcepath "$here/../src/main/java" "$here/VideoChecks.java"
java -cp "$work" io.github.zcat_app.nomadus.VideoChecks "$work" "$@"
