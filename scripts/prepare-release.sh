#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ $# != 0 ]]; then
    echo "Usage: scripts/prepare-release.sh" >&2
    exit 1
fi

commit=$(git rev-parse HEAD)
check_source() {
    local changes
    changes=$(git status --porcelain --untracked-files=normal)
    if [[ -n "$changes" || $(git rev-parse HEAD) != "$commit" ]]; then
        echo "Commit or stash changes and keep HEAD unchanged while preparing a release." >&2
        exit 1
    fi
}

check_source
# Invalidate the previous selection even if this build fails.
rm -f build/releases/current
scripts/build-release.sh
scripts/check-release.sh
check_source
version=$(python3 scripts/release-assets.py prepare "$commit")
echo "Prepared $commit. Test build/releases/v$version/stickler-$version.apk before publishing."
