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
