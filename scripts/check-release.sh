#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
rm -f app/build/outputs/SHA256SUMS
exec ./gradlew :app:verifyReleaseArtifacts
