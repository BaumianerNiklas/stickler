<img src="assets/icon.svg" width="64" height="64" alt="">

# Stickler

A simple sticker app for adding stickers to WhatsApp on Android.
I built this because I couldn't find an app to do this that didn't suck in some way.

Goals of Stickler:

- manage your stickers on WhatsApp and nothing else (no ads, no browsing, no sharing)
- get out of your way as much as possible
- support pretty much anything you throw at it

My typical workflow is like this:

- see some funny image/GIF/video on the internet
- think "this would make a great sticker"
- hit "Share", select Stickler in the Share Sheet
- Hit confirm and the stickers are ready

---

# The slop line

everything above the slop line is human written, everything that follows now comes from the agents.

# Stickler

Turn a photo, GIF or video into a WhatsApp sticker on Android 10 or later. Conversion, editing and background removal run offline. No ads, accounts, catalog, tracking or pack sharing.

## Make a sticker

1. Share media to **Stickler** from another app, or open Stickler and choose files. Look under **More** if your phone shows only a few share targets.
2. Check the compressed preview. Editing and changing the destination are optional. Videos over ten seconds start with a visible three-second selection.
3. Tap **Add to WhatsApp** for each destination. If you have fewer than three stickers, you can approve temporary mascots or cancel. Personal stickers replace mascots automatically. Use **Save in Stickler only** to start a local draft.

Stickler separates still and animated packs, filling each to 30. Tap a sticker to edit, move, export or delete it. Long-press for bulk actions. Tap a pack to manage it or request a WhatsApp update. WhatsApp can retain a pack after local deletion. Remove it there first.

**Settings** includes appearance, import defaults, storage and ZIP backups. A backup contains finished WebP files, pack information and preferences. Anyone with the ZIP can view the stickers. Merge skips exact duplicates. Replacement requires confirmation. Keep original media if you may want to undo a crop or restore erased areas later.

## Build and test

Use JDK 21, Android SDK platform 37 and build tools 36.0.0. Set ANDROID_HOME or configure sdk.dir in local.properties.

Release (`me.baumian.stickler`) and debug (`me.baumian.stickler.debug`) builds install separately alongside the old prototype (`dev.stickler.prototype`). Export a backup from the prototype and restore it in Stickler before uninstalling the prototype.

```sh
./gradlew assembleDebug lintDebug
./gradlew installDebug
```

With adb on PATH, select one test target with ANDROID_SERIAL. Use a disposable unlocked emulator for UI checks. The test script uses a separate application ID, refuses an existing test install, runs restart and cache-clear checks and removes its test packages on exit. The optional sender shares only bundled fixtures. The UI test cancels before WhatsApp opens.

```sh
scripts/check-device.sh --ui
# Omit --ui for checks without a foreground sender.
./gradlew assembleDebug
```

Rebuild after testing because the isolated build uses the same APK output directory.

## Release signing

Run `scripts/build-release.sh` to build a signed APK and Android App Bundle under `app/build/outputs/` locally. The script stops if credentials are missing. Ordinary Gradle builds without signing credentials produce unsigned release artifacts.

The script uses the PKCS#12 keystore at `~/.android/stickler/release.p12`, alias `stickler`. On macOS it reads the shared store and key password from the login Keychain entry with service `me.baumian.stickler.release` and account `stickler`. On another machine, restore the original keystore, set `STICKLER_KEYSTORE` to its absolute path if different, and provide `STICKLER_STORE_PASSWORD` through a secret manager.

Back up the keystore and its password separately before distributing the first build. Keep both out of Git. Verify the restored key against the release certificate SHA-256 fingerprint with `apksigner verify --print-certs` on a signed APK.

```text
625e7fcc22fa69327e0ae40bbdd7649e65922a5f0da3edd87a45853dd2b007fc
```

## Status

See [verification and WhatsApp observations](docs/verification.md), [open work](docs/roadmap.md) and [the product brief](docs/product.md). Codec support depends on the device. Long animated images may need shortening before import. Signal and publishing are deferred.

Stickler is licensed under [GPL-3.0-or-later](LICENSE). The bundled MagicTouch model has its own [notice](app/src/main/assets/NOTICE.txt) and [Apache 2.0 license](app/src/main/assets/Apache-2.0.txt).
