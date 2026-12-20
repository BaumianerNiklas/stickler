#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."

fail() { echo "$*" >&2; exit 1; }

[[ $# -le 1 ]] || fail "Usage: scripts/publish-release.sh [--dry-run]"
case "${1-}" in
    "") dry_run=false ;;
    --dry-run) dry_run=true ;;
    -h|--help) echo "Usage: scripts/publish-release.sh [--dry-run] (creates a draft only)"; exit 0 ;;
    *) fail "Usage: scripts/publish-release.sh [--dry-run]" ;;
esac

repo=BaumianerNiklas/stickler
commit=$(git rev-parse HEAD)
check_checkout() {
    local changes remote
    changes=$(git status --porcelain --untracked-files=normal)
    [[ -z "$changes" ]] || fail "Commit or stash local changes before creating a release."
    [[ $(git branch --show-current) == main && $(git rev-parse HEAD) == "$commit" ]] ||
        fail "Run from main and keep the checkout unchanged during the build."
    remote=$(git ls-remote --exit-code origin refs/heads/main)
    [[ ${remote%%[[:space:]]*} == "$commit" ]] || fail "Synchronize main with origin/main first."
}

if ! "$dry_run"; then
    for url in "$(git remote get-url origin)" "$(git remote get-url --push --all origin)"; do
        case "${url%.git}" in
            "git@github.com:$repo"|"https://github.com/$repo"|"ssh://git@github.com/$repo") ;;
            *) fail "Expected origin to point to github.com/$repo." ;;
        esac
    done
    check_checkout
    gh auth status --hostname github.com >/dev/null
fi

scripts/build-release.sh
scripts/check-release.sh

outputs=app/build/outputs
version=$(cat "$outputs/release-version.txt")
[[ $version =~ ^[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z.-]+)?$ ]] || fail "Unexpected version: $version"
tag=v$version
dir=build/releases/$tag
apk=stickler-$version.apk
mkdir -p "$dir"
cp "$outputs/apk/release/app-release.apk" "$dir/$apk"
# Carry forward the verified digest, changing only the filename for GitHub.
awk -v apk="$apk" '$2 == "apk/release/app-release.apk" { print $1 "  " apk }' \
    "$outputs/SHA256SUMS" > "$dir/SHA256SUMS"
(cd "$dir" && shasum -a 256 -c SHA256SUMS)

args=(--repo "$repo" --draft --verify-tag --title "Stickler $version" --generate-notes)
if [[ $version == *-* ]]; then args+=(--prerelease); fi
echo "Prepared $tag at $commit in $dir"
if "$dry_run"; then
    echo "Dry run complete. No tag or release created."
    exit 0
fi

check_checkout
releases=$(gh release list --repo "$repo" --limit 1000 --json tagName --jq '.[].tagName')
if grep -Fxq "$tag" <<<"$releases"; then fail "A release or draft already exists for $tag."; fi

# Allow a retry after the tag was pushed but draft creation failed.
if git show-ref --verify --quiet "refs/tags/$tag"; then
    [[ $(git rev-parse "$tag^{commit}") == "$commit" ]] || fail "$tag points to a different commit."
else
    git tag -a "$tag" "$commit" -m "Stickler $version"
fi
git push origin "refs/tags/$tag"
gh release create "$tag" "$dir/$apk" "$dir/SHA256SUMS" "${args[@]}"
