<img src="assets/icon.svg" width="64" height="64" alt="">

# stickler

Created in [T3 Code](https://t3.codes).

## Milestone 1 · Stickler Lab

A local Android test app for creating WhatsApp stickers. It keeps the original Lab application ID `dev.stickler.prototype` so prototype packs migrate in place. See the [foundation results](docs/foundation-results.md) and [WhatsApp checks](docs/prototype-results.md).

Use JDK 21, the Android SDK with platform 37 and build tools 36.0.0, and Android 10 or later. Set ANDROID_HOME or configure sdk.dir in local.properties.

```sh
./gradlew assembleDebug lintDebug
./gradlew installDebug
```

Open **Stickler Lab**. Use **+ Still** and **+ Loop** for numbered test artwork, or **Image** and **Video** to select media. Set the start and length in milliseconds before choosing a video. A successful conversion writes a local sticker. Scroll the row horizontally to see later additions.

Use **Add to WhatsApp** for each new pack. Check the tray after each subsequent change before trying the button again. Use **Remove last** to cross the three-sticker boundary. **Delete pack** removes the local pack. Use **Fill to 10**, then **Fill to 11** to test the pack limit. Use a disposable test environment for these experiments.

Run `scripts/check-device.sh` with adb on PATH to test against a separate app ID without touching the Lab library. The script exercises persistence, codecs and provider access without WhatsApp. See [the roadmap](docs/roadmap.md) for later work.
