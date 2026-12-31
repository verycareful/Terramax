#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-only
# Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

# Each mod's jar holds its own mod, the terrain maths and the licence, and
# nothing else: nothing of the other mod, of the simulator or of a test.
#
# Run after a build. Fails when a jar is missing, when it lacks something it has
# to hold, and when it holds anything that is not listed here.

set -euo pipefail

cd "$(dirname "$0")/.."

property() {
    sed -n "s/^$1=//p" gradle.properties
}

VERSION=$(property mod_version)
MODERN=$(property minecraft_version)
LEGACY=$(property legacy_minecraft_version)

# What every jar holds, as extended regular expressions on whole entry names.
SHARED='META-INF/|META-INF/MANIFEST\.MF|LICENSE_terramax|LICENSE_EXCEPTION_terramax|(com/(fury/(terramax/)?)?)'

status=0

# check <folder> <Minecraft version> <entries it must hold> <entries it may hold> <entries it must not>
check() {
    local jar="$1/build/libs/terramax-$VERSION+mc$2.jar" required=$3 allowed=$4 banned=$5
    local entries wrong entry
    if [[ ! -f $jar ]]; then
        echo "error: $jar is missing" >&2
        status=1
        return
    fi
    entries=$(unzip -Z1 -- "$jar")
    for entry in LICENSE_terramax LICENSE_EXCEPTION_terramax $required; do
        if ! grep -qxF -- "$entry" <<<"$entries"; then
            echo "error: $jar lacks $entry" >&2
            status=1
        fi
    done
    wrong=$(grep -vxE -- "$SHARED|$allowed" <<<"$entries" || true)
    wrong+=$(grep -xE -- "$banned" <<<"$entries" || true)
    if [[ -n $wrong ]]; then
        echo "error: $jar holds what it should not:" >&2
        head -n 20 <<<"$wrong" >&2
        status=1
    fi
    echo "$jar: $(wc -l <<<"$entries") entries"
}

check "mod-$MODERN" "$MODERN" \
    "fabric.mod.json META-INF/jars/core-$VERSION.jar" \
    "fabric\.mod\.json|terramax(\.client)?\.mixins\.json|META-INF/jars/(core-$VERSION\.jar)?|com/fury/terramax/.*|(assets|data)/(terramax|minecraft)?/?.*" \
    'com/fury/terramax/(sim|height)/.*'

check "mod-$LEGACY" "$LEGACY" \
    'mcmod.info com/fury/terramax/Terramax.class' \
    'mcmod\.info|pack\.mcmeta|com/fury/terramax/.*' \
    'com/fury/terramax/sim/.*|.*Steps.*'

exit "$status"
