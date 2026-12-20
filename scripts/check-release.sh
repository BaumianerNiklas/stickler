#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
rm -f app/build/outputs/{SHA256SUMS,release-version.txt}
exec ./gradlew :app:verifyReleaseArtifacts
