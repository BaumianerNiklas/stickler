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

## Screenshots

<p align="center">
  <a href="assets/screenshots/library.png"><img src="assets/screenshots/library.png" width="30%" alt="Sticker library with Pets, Moods and Snacks packs"></a>
  <a href="assets/screenshots/new-sticker.png"><img src="assets/screenshots/new-sticker.png" width="30%" alt="Preview of a new cat sticker before adding it to WhatsApp"></a>
  <a href="assets/screenshots/editor.png"><img src="assets/screenshots/editor.png" width="30%" alt="Adding a caption to the cat sticker"></a>
  <br>
  <a href="assets/screenshots/motion.png"><img src="assets/screenshots/motion.png" width="30%" alt="Trimming a video and adjusting playback speed in dark mode"></a>
  <a href="assets/screenshots/sticker-actions.png"><img src="assets/screenshots/sticker-actions.png" width="30%" alt="Sticker actions for editing, exporting and managing a sticker in dark mode"></a>
</p>

## Install on Android

Stickler runs on **Android 10 or later**. You can make and save stickers offline. You'll need WhatsApp to use them in a chat.

1. Open [GitHub Releases](https://github.com/BaumianerNiklas/stickler/releases). Betas are marked **Pre-release**.
2. Under **Assets**, download `stickler-<version>.apk`.
3. Open the APK. If Android asks, allow your browser or file manager to install apps from this source, then tap **Install**.

**To update**, install the newer APK over the existing app. Uninstalling first deletes your local library.

**Using [Obtainium](https://wiki.obtainium.imranr.dev/sources/)?** In **Add App**, paste `https://github.com/BaumianerNiklas/stickler` and enable pre-releases to receive betas.

## Make your first sticker

1. Share a photo, GIF or video to **Stickler**, or open Stickler and choose files. If Stickler is missing from the share sheet, look under **More**.
2. Check the preview. Tap **Edit** if you want to crop, add text, remove a photo's background or trim an animation. For videos longer than ten seconds, Stickler starts with a three-second selection you can adjust.
3. Tap **Add to WhatsApp** and confirm in WhatsApp. To keep a draft instead, choose **Save in Stickler only**.

### Why are there extra stickers?

WhatsApp requires at least three stickers per pack. If you start with one sticker, Stickler asks before adding two temporary mascots. Your next two stickers of the same kind replace them one at a time. You can decline and save a draft until you have three of your own.

Still and animated stickers go into separate packs. Each holds up to 30 stickers. If you import both kinds together, WhatsApp asks you to approve each pack separately.

### Managing packs

Tap a sticker to edit, move, export or delete it. Long-press to select several. If a change hasn't appeared in WhatsApp, select the pack in Stickler, tap **WhatsApp** and choose **Update** if prompted. To delete a pack from both apps, remove it in WhatsApp first. Deleting it in Stickler can leave it installed in WhatsApp.

Video support depends on your phone's codecs. If a long GIF won't import, try shortening it to ten seconds or less first.

## Privacy and backups

Stickler has no Internet permission, accounts, ads or tracking. Conversion and background removal run on your phone. Stickler keeps the finished stickers and leaves your original files untouched. Keep the originals if you might want to undo a crop or restore an erased background later.

Before switching phones or uninstalling, use **Settings → Save backup**. The ZIP contains finished WebP stickers, pack information and preferences. Anyone with the ZIP can view your stickers, so keep it somewhere private.

Use **Settings → Restore backup** to merge a backup into your library. Merging skips exact duplicates. Replacing the whole library requires confirmation.

## Build and test

Use JDK 21, Android SDK platform 37 and build tools 36.0.0. Set `ANDROID_HOME` or configure `sdk.dir` in `local.properties`.

```sh
./gradlew assembleDebug lintDebug
./gradlew installDebug
```

The debug build (`me.baumian.stickler.debug`) installs alongside the release (`me.baumian.stickler`).

For the device suite, put `adb` on your `PATH` and select a disposable, unlocked emulator with `ANDROID_SERIAL`. The script installs isolated test packages, runs restart and cache-clear checks, then removes the packages. The UI tests use bundled media and stop before WhatsApp opens.

```sh
scripts/check-device.sh --ui
./gradlew assembleDebug
```

Omit `--ui` to skip the fixture sender. Rebuild afterward because the isolated build uses the same APK output directory.

See the [verification guide](docs/verification.md) for device checks and WhatsApp observations, the [release guide](docs/releasing.md) for signing and publication, and the [roadmap](docs/roadmap.md) for open work.

## License

Stickler is licensed under [GPL-3.0-or-later](LICENSE). The bundled MagicTouch model has its own [notice](app/src/main/assets/NOTICE.txt) and [Apache 2.0 license](app/src/main/assets/Apache-2.0.txt).
