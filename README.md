<img src="assets/icon.svg" width="64" height="64" alt="">

# stickler

Created in [T3 Code](https://t3.codes).

## Milestone 0 · Stickler Lab

This is a local Android test app for the [prototype checks](docs/prototype.md). It uses the separate package ID `dev.stickler.prototype`. See [results](docs/prototype-results.md) for what has been verified.

Use JDK 21, the Android SDK with platform 37 and build tools 36.0.0, and Android 10 or later. Set ANDROID_HOME or configure sdk.dir in local.properties.

```sh
./gradlew assembleDebug lintDebug
./gradlew installDebug
```

Open **Stickler Lab**. Use **+ Still** and **+ Loop** for numbered test artwork, or **Photo** and **Video** to select media. Set the start and length in milliseconds before choosing a video. A successful conversion writes a local sticker. Scroll the row horizontally to see later additions.

Use **Add to WhatsApp** for each new pack. Check the tray after each subsequent change before trying the button again. Use **Remove last** to cross the three-sticker boundary. **Delete pack** removes the local pack. Use **Fill to 10**, then **Fill to 11** to test the pack limit. Use a disposable test environment for these experiments.

Run `./gradlew connectedDebugAndroidTest` on a clean emulator. These tests manage their own packs and require no existing library. They exercise Android's content resolver and codecs without WhatsApp. See [the roadmap](docs/roadmap.md) for later work.
