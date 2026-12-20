# Stickler verification

## Run local checks

Connect one authorized Android device with adb on PATH. The [device script](../scripts/check-device.sh) uses a separate application ID, runs instrumentation, force-stops the seeded app, clears its cache and checks persistence in a fresh process. It removes the test packages on exit.

```sh
scripts/check-device.sh
scripts/check-device.sh --ui
```

The second command includes the fixture sender. Rebuild with `./gradlew assembleDebug` afterward for the normal APK. Check both the merged manifest and packaged APK for accidental INTERNET permission.

The checked-in image inputs come from [the image fixture script](../scripts/fixtures.py). No personal media is required.

### Video fixtures

All five test videos derive from [MDN’s flower clip](https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4), which [MDN lists](https://github.com/mdn/interactive-examples/tree/main/live-examples/media/cc0-videos) under [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/).

Run [`scripts/video-fixtures.sh`](../scripts/video-fixtures.sh) with curl, shasum and FFmpeg on PATH, or set `FFMPEG` to the FFmpeg executable. The script downloads and verifies the source, then overwrites the five fixtures in `app/src/androidTest/assets`. It trims and scales `flower.mp4`, rotates and speeds up the original for `fast.mp4`, and uses the first second of `flower.mp4` for the MOV, MKV and WebM samples. MKV and WebM container metadata can vary between runs.

### Manual sharing

Build with `./gradlew -PisolatedChecks -PfixtureSender assembleDebug assembleDebugAndroidTest` and install both debug APKs on a clean target. Run `adb shell am start -S -n me.baumian.stickler.checks.test/me.baumian.stickler.fixtures.SenderActivity --es mode mixed --ez chooser true`. Other modes are `still`, `gif` and `video`. The sender only shares bundled fixtures and is excluded from normal builds.

Remove the isolated packages after manual testing with `adb uninstall me.baumian.stickler.checks.test` and `adb uninstall me.baumian.stickler.checks`.

## Regression scenarios

- **Foundation** — Reopen saved stickers after a restart and cache clear. Validate output and record codec gaps across the fixture set.
- **Core experience** — Complete the first usable flow for a still, a GIF and a video. Check repeated additions, cancellation and mixed batches with separate pack approvals.
- **Library** — Exercise full packs, duplicates and removal across the minimum size. Check that declining a replacement leaves the original pack intact.
- **Editor** — Check undo, redo, save as new and editing from a finished sticker. Compare preview with saved output.
- **Background removal** — Test first use in airplane mode with people, pets and objects. Check erasing, restoring and undo.
- **Data ownership** — Round-trip a library, restore older manifests and verify an invalid archive leaves existing data intact.
- **Polish** — Check large text, screen reader controls, reduced motion, both themes, cancellation and low storage. Repeat the core flow on a real device.

## WhatsApp checks

| Scenario | Procedure and evidence |
| --- | --- |
| First sticker | Try both still and animated packs. Decline the temporary stickers first and verify nothing is installed. Accept on retry. Check that the personal sticker and two matching temporary stickers appear and can be sent. |
| Update | Add a second and third personal sticker, then a fourth. Verify temporary stickers disappear one at a time. Record refresh delay, any user action needed and whether the same pack updates without duplication. |
| Removal | Remove the fourth sticker. Then try removing the third with and without consent to a temporary replacement. Compare Stickler and WhatsApp after each action. Test whole-pack deletion separately. |
| Pack limit | With ten valid packs exposed, attempt to expose an eleventh in a test build. Check discovery, explicit installation and continued usability of earlier packs. Record each separately. |
| Video | Convert short real clips with fast motion, fine detail and different orientations. Verify animated WebP, 512 × 512 pixels, at most 500 KB, frame durations of at least 8 ms and total duration at most 10 seconds. Compare selected duration, speed, readability and looping in the preview and in WhatsApp. |

Record Android and WhatsApp versions, device, inputs, outcome and required workarounds. Distinguish local file validation from behavior observed in WhatsApp. Keep untested cases open. If a check fails, document the affected product promise before expanding the UI.

## WhatsApp observations

2026-12-19 · Samsung SM-S931B, Android 17 (API 37), WhatsApp 2.27.1.13, Stickler Lab debug build targeting API 37. All four instrumentation tests passed. Additional device checks used the actual WhatsApp pack dialog and its installation status provider. No stickers were sent.

| Check | Observation |
| --- | --- |
| First sticker | Passed for still and animated packs. Cancelling left the pack uncreated. On retry WhatsApp accepted one numbered sample and two temporary stickers of the same kind. |
| Update | The WhatsApp dialog showed 1, 2, T1 then 1, 2, 3 and then four stickers. Each change offered **Update** on the existing pack. Explicit updates worked. The chat tray was not inspected independently, so automatic refresh and its latency remain unknown. |
| Removal | The fourth sticker disappeared from the preview. Cancelling removal of the third preserved all three. Confirming replaced it with T1. After deleting the entire local pack, WhatsApp still reported it installed immediately and five seconds later. The same ID was restored for cleanup. Explicit removal in WhatsApp worked. |
| Pack count | With ten packs exposed WhatsApp previewed test8. With eleven exposed it accepted test9, the eleventh pack. The previously installed motion pack could still be updated. Only three packs were installed at once. This does not establish a simultaneous installation limit. |
| Video | Landscape took 3,166 ms and portrait took 2,820 ms. WhatsApp rendered both in the animated pack preview and accepted the update. Playback in a conversation remains untested. |

WhatsApp returned a non-success activity result after successful removal. Check installation status independently.

On the same phone, WhatsApp accepted a trimmed video from a mixed share after consent to two temporary stickers. Cancelling the temporary sticker prompt saved nothing.

On 2026-12-19, Samsung SM-S931B, Android 17 (API 37), WhatsApp 2.27.1.13, Stickler 0.1-prototype debug from commit f9722c1.

The isolated test sender shared a GIF. After consent to two temporary stickers, WhatsApp offered to add Stickler Animated. The previous pack was no longer installed. After addition, sharing the flower video replaced one mascot. WhatsApp offered Update. After confirming, reopening the pack showed Remove without a pending update. After explicit removal and confirmation, reopening showed Add to your stickers again. No messages were sent.

## Local results

### Samsung SM-S931B · Android 17 (API 37) · 2026-12-19

The isolated test imported a three-sticker legacy pack, added a GIF to a second pack and set the theme to dark. After force-stop and cache deletion, a fresh process read the same theme and verified a matching SHA-256 digest over pack metadata, ordered names, icons and all sticker bytes retrieved through the provider. The test also verified the old preferences index was cleared. Concurrent writes, invalid input, pack limits and provider access checks passed.

| Input | Result on this device |
| --- | --- |
| JPEG, transparent PNG, BMP, HEIC and AVIF | Converted to still WebP |
| 4096 × 48 PNG | Preserved the full width and transparent padding |
| Compatible still and animated WebP | Returned byte-for-byte identical files |
| 800 × 360 and 2048 × 922 GIF | Both converted to 800 ms animations with eight frames |
| Landscape H.264 MP4 | 30 frames, 3,000 ms, 293,766 bytes |
| Portrait H.264 MP4 | 25 frames, 2,569 ms, 243,280 bytes |
| H.264 MOV and MKV, VP9 WebM | Each converted a 600 ms selection starting at 100 ms |
| Corrupt input or inconsistent output timing | Rejected |

Later builds added frame compositing for APNG and resized animated WebP. Platform codecs vary. Uniform sampling can smooth variable delays, and animated images over ten seconds require external trimming.

At commit `f9722c1`, all 27 isolated tests and both restart phases passed. Single debug conversions took 2,956 ms for the three-second flower clip and 2,362 ms for the 2,569 ms portrait clip. See the [roadmap](roadmap.md) for benchmark goals.

### Emulator

On 2026-12-19, the Android 15 (API 35) arm64 emulator ran Stickler 0.1-prototype in airplane mode at 1080 × 2160 and 440 dpi. The isolated UI suite passed all 28 tests and both restart phases in light and dark mode. The two UI tests also passed consecutively on the same installation after switching themes. They exercise pack tabs, Settings, preview background changes, cancellation of temporary stickers and saving a draft.

Manual checks included a 24-sticker library in three packs, landscape layout, selection and import at 200% font size, and changing the destination after editing an outline. The sample library was disposable. The normal debug APK and merged manifest omitted INTERNET. WhatsApp was absent on this emulator.

Earlier Android 15 checks covered Room 1 → 2 migration, APNG playback data, backup round trips, duplicate merges and rejection of damaged or future-version archives. With animation scale zero the preview stayed still and the exported WebP remained animated. Offline segmentation worked on the flower fixture. Off-center subjects may need a tap and fine fur may need brush refinement.

### Recovery limits

- A simulated staging failure preserved the library and removed staged files. A process kill after publishing files but before committing Room metadata can leave unreferenced files.
- Restore writes DataStore preferences after the Room transaction. An interruption can leave restored stickers with the previous preferences.

Track remaining [device and integration checks](roadmap.md#open-work) separately.
