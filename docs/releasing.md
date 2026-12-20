# Releasing Stickler

## Release versioning

Set both fields in [app/build.gradle.kts](../app/build.gradle.kts) before building a release.

- Use semantic versioning for `versionName`. For example, `0.1.0-beta.1` → `0.1.0-beta.2` → `0.1.0` → `0.1.1`.
- Increment `versionCode` for every new build distributed to users, including betas. The signed prototype used code `1`. The first beta uses `2`. Keep counting across releases and distribution channels.
- Use the same version name and code for the APK and app bundle from one release. When publishing, tag the exact commit with `v` followed by the version name, such as `v0.1.0-beta.1`.

## Release signing

From the repository root, run [`scripts/build-release.sh`](../scripts/build-release.sh) to build a signed APK and Android App Bundle under `app/build/outputs/` locally. The script stops if credentials are missing. Ordinary Gradle builds without signing credentials produce unsigned release artifacts.

The script uses the PKCS#12 keystore at `~/.android/stickler/release.p12`, alias `stickler`. On macOS it reads the shared store and key password from the login Keychain entry with service `me.baumian.stickler.release` and account `stickler`. On another machine, restore the original keystore, set `STICKLER_KEYSTORE` to its absolute path if different, and provide `STICKLER_STORE_PASSWORD` through a secret manager.

Back up the keystore and its password separately before distributing the first build. Keep both out of Git. Verify the restored key against the release certificate SHA-256 fingerprint with `apksigner verify --print-certs` on a signed APK.

```text
625e7fcc22fa69327e0ae40bbdd7649e65922a5f0da3edd87a45853dd2b007fc
```

## Verify a release

From a clean checkout of the intended release commit, build and then check the signed files.

```sh
scripts/build-release.sh
scripts/check-release.sh
```

The check uses JDK 21, the Android SDK build tools and the Android Gradle plugin's verification libraries. It runs release lint and inspects the existing APK and AAB without rebuilding them or requiring signing credentials. Rebuild after source changes because matching versions alone cannot establish which commit produced a file.

- Both files must have the release certificate pinned in [VerifyRelease.java](../scripts/VerifyRelease.java). Every bundle payload entry must be signed.
- The package, version name and code must match the Gradle release configuration. Both manifests must omit INTERNET and have debugging disabled.
- The APK must pass 16 KB ZIP alignment checks. The arm64 and x86_64 libraries in both files must have at least 16 KB ELF load segment alignment.

The script removes the previous checksum list before checking. On success it writes `app/build/outputs/SHA256SUMS`. Verify the files again with `(cd app/build/outputs && shasum -a 256 -c SHA256SUMS)`. The paths are relative to that directory.

These checks do not exercise a 16 KB device, upgrades or WhatsApp. Follow the [device verification guide](verification.md) separately.

## Prepare and test the GitHub APK

Commit the intended changes first. From a clean checkout, run the following with Python 3 and the signing setup above.

```sh
scripts/prepare-release.sh
```

Preparation builds and signs the APK and AAB, runs release verification and prints the APK path to test. It does not push a tag or contact GitHub for a release. For version `0.1.0-beta.1`, the prepared directory is `build/releases/v0.1.0-beta.1/`.

- `stickler-0.1.0-beta.1.apk` is the signed download. Install this file for the [manual device and WhatsApp checks](verification.md).
- `SHA256SUMS` covers the renamed APK. Run `shasum -a 256 -c SHA256SUMS` inside the directory to verify it.
- `release.json` records the commit, version and APK digest. This file and the AAB stay local.

Keep the prepared directory and `build/releases/current` together. Starting another preparation invalidates the previous selection. If you prepare again, test the new APK before proceeding. The isolated debug suite remains separate from testing the signed APK.

## Create the GitHub draft

```sh
scripts/publish-release.sh --dry-run
scripts/publish-release.sh
```

Both commands require a clean checkout at the prepared commit. They check the metadata, APK and checksum file locally without Gradle or signing credentials. The dry run stops there. Neither command records or enforces manual test completion.

For the second command, push the tested commit to `main` first and use an authenticated GitHub CLI account with write access to `BaumianerNiklas/stickler`. The script checks `origin` and the remote main branch, **pushes a visible annotated Git tag** and creates an unpublished GitHub draft with generated notes. It uploads only verified copies of the prepared APK and checksum file. Versions with a suffix such as `-beta.1` are marked as prereleases. Review the notes, prerelease setting and assets before manually publishing.

If draft creation fails after the tag push, retry publication with the same prepared files and local tag. If a draft already exists, inspect it for missing assets on GitHub. The script refuses to overwrite an existing release or move a tag.

Run `scripts/test-release.sh` to test the handoff with simulated builds and GitHub uploads in a disposable local repository.
