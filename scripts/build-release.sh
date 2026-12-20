#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."

if [[ -z "${STICKLER_STORE_PASSWORD:-}" ]] && command -v security >/dev/null; then
    STICKLER_STORE_PASSWORD=$(security find-generic-password -s me.baumian.stickler.release -a stickler -w)
fi
: "${STICKLER_STORE_PASSWORD:?Provide the Stickler release keystore password}"
export STICKLER_STORE_PASSWORD

exec ./gradlew --no-configuration-cache --no-daemon assembleRelease bundleRelease
