"""Stage verified GitHub assets and validate a private upload copy."""
import hashlib
import json
from pathlib import Path
import re
import shutil
import sys

OUTPUTS = Path("app/build/outputs")
RELEASES = Path("build/releases")
CURRENT = RELEASES / "current"


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def digest(path):
    sha = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            sha.update(chunk)
    return sha.hexdigest()


def release_paths(version):
    require(re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+(?:-[0-9A-Za-z.-]+)?", version),
            "Invalid release version.")
    directory = RELEASES / f"v{version}"
    return directory, f"stickler-{version}.apk"


def prepare(commit):
    version = (OUTPUTS / "release-version.txt").read_text().strip()
    directory, apk = release_paths(version)
    source = "apk/release/app-release.apk"
    sums = (OUTPUTS / "SHA256SUMS").read_text().splitlines()
    expected, = [line.split()[0] for line in sums if line.endswith("  " + source)]
    directory.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(OUTPUTS / source, directory / apk)
    require(digest(directory / apk) == expected, "APK changed after release verification.")
    (directory / "SHA256SUMS").write_text(f"{expected}  {apk}\n")
    metadata = directory / "release.json"
    metadata.write_text(json.dumps(dict(commit=commit, version=version, sha256=expected), indent=2) + "\n")
    # Select this version only after all assets are ready. Pin the metadata as well.
    CURRENT.write_text(f"{version} {digest(metadata)}\n")
    return version


def stage(commit, destination):
    require(CURRENT.is_file(), "No prepared release. Run scripts/prepare-release.sh first.")
    version, fingerprint = CURRENT.read_text().split()
    directory, apk = release_paths(version)
    metadata = (directory / "release.json").read_bytes()
    require(hashlib.sha256(metadata).hexdigest() == fingerprint, "Release metadata changed.")
    recorded = json.loads(metadata)
    require(recorded["commit"] == commit, "HEAD differs from the prepared commit.")
    require(recorded["version"] == version, "Prepared version mismatch.")
    # Upload only these copies, so another preparation cannot replace files under gh.
    for name in (apk, "SHA256SUMS"):
        shutil.copyfile(directory / name, destination / name)
    actual = digest(destination / apk)
    require(actual == recorded["sha256"], "Prepared APK changed.")
    require((destination / "SHA256SUMS").read_bytes() == f"{actual}  {apk}\n".encode(),
            "Prepared SHA256SUMS changed.")
    return version


if __name__ == "__main__":
    try:
        if sys.argv[1] == "prepare":
            print(prepare(sys.argv[2]))
        elif sys.argv[1] == "stage":
            print(stage(sys.argv[2], Path(sys.argv[3])))
        else:
            raise SystemExit("Expected prepare or stage.")
    except (OSError, KeyError, ValueError) as error:
        raise SystemExit(f"Invalid release files: {error}")
