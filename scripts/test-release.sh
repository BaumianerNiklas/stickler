#!/bin/bash
# Exercise the release handoff using a local Git remote and stand-ins for signing and gh.
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
export REAL_GIT=$(command -v git)
git init -q --bare "$tmp/remote"
git init -q -b main "$tmp/work"
mkdir "$tmp/work/scripts" "$tmp/bin"
cp scripts/{prepare-release.sh,release-assets.py,publish-release.sh} "$tmp/work/scripts/"
cd "$tmp/work"
git config user.name Test
git config user.email test@example.com
git config commit.gpgsign false
git config tag.gpgsign false
git remote add origin "$tmp/remote"
echo build/ > .gitignore
cat > scripts/build-release.sh <<'BUILD'
#!/bin/bash
set -eu
mkdir -p app/build/outputs/apk/release
echo "test apk" > app/build/outputs/apk/release/app-release.apk
echo build >> ../builds
BUILD
cat > scripts/check-release.sh <<'CHECK'
#!/bin/bash
set -eu
cd app/build/outputs
echo "${VERSION:-0.1.0-beta.1}" > release-version.txt
shasum -a 256 apk/release/app-release.apk > SHA256SUMS
CHECK
cat > "$tmp/bin/gh" <<'GH'
#!/bin/bash
set -eu
case "$1 $2" in
    "auth status"|"release list") ;;
    "release create")
        cmp "$4" ../tested.apk
        (cd "$(dirname "$5")" && shasum -a 256 -c SHA256SUMS)
        echo "$*" >> ../uploads
        ;;
    *) exit 1 ;;
esac
GH
cat > "$tmp/bin/git" <<'GIT'
#!/bin/bash
if [[ $1 == remote && $2 == get-url ]]; then
    echo git@github.com:BaumianerNiklas/stickler.git
else
    exec "$REAL_GIT" "$@"
fi
GIT
chmod +x scripts/*.sh "$tmp/bin/"*
git add .
git commit -qm initial
git push -q origin main
export PATH="$tmp/bin:$PATH"

reject() {
    if "$@"; then echo "Unexpected success: $*" >&2; exit 1; fi
}
publish=scripts/publish-release.sh
reject "$publish" --dry-run
touch dirty
reject scripts/prepare-release.sh
rm dirty
scripts/prepare-release.sh
dir=build/releases/v0.1.0-beta.1
apk=stickler-0.1.0-beta.1.apk
cp "$dir/$apk" ../tested.apk
rm -rf app/build
"$publish" --dry-run
for file in "$apk" SHA256SUMS release.json; do
    cp "$dir/$file" ../original
    echo changed >> "$dir/$file"
    reject "$publish"
    mv ../original "$dir/$file"
done
test -z "$(git tag)"
"$publish"
grep -q 'create v0.1.0-beta.1 .*--draft .*--prerelease' ../uploads
test "$(wc -l < ../builds)" -eq 1
git commit -qm next --allow-empty
git push -q origin main
reject "$publish" --dry-run
VERSION=0.1.0 scripts/prepare-release.sh
"$publish"
test "$(wc -l < ../uploads)" -eq 2
if tail -1 ../uploads | grep -q prerelease; then exit 1; fi
echo "Release handoff tests passed."
