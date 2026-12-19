# Stickler implementation roadmap

The first usable version is milestone 2. A person shares an image, GIF or video from another app, confirms in Stickler and can send the resulting sticker in WhatsApp. Editing and manual pack management stay optional.

## Milestones

| Stage | Work | How to verify |
| --- | --- | --- |
| 0 · Prototype | Build reusable WhatsApp integration and conversion code in this repository behind a disposable test screen. | Run the [five prototype checks](prototype.md). Record failures and unknowns, then pause for review with the user before milestone 1. |
| 1 · Foundation | Establish the app structure, Room metadata, private files, settings and media engine around proven components. | Reopen saved stickers after a restart and cache clear. Validate output and record codec gaps across the fixture set. |
| 2 · Core experience | Support share intents, file selection, preview, automatic pack placement, consent for temporary stickers and basic trimming for long clips. | Complete the first usable flow for a still, a GIF and a video. Check repeated additions, cancellation and mixed batches with separate pack approvals. |
| 3 · Library | Add the adaptive grid, pack strip, custom packs, moves, reordering and bulk actions. | Exercise full packs, duplicates and removal across the minimum size. Check that declining a replacement leaves the original pack intact. |
| 4 · Editor | Add transformations, outlines, captions, animation controls and edit history. | Check undo, redo, save as new and editing from a finished sticker. Compare preview with saved output. |
| 5 · Background removal | Bundle an offline model for stills and provide manual refinement. | Test first use in airplane mode with people, pets and objects. Check erasing, restoring and undo. |
| 6 · Data ownership | Implement portable backups, merge and replace, WebP export and storage controls. | Round-trip a library, restore older manifests and verify an invalid archive leaves existing data intact. |
| 7 · Polish | Finish the mascot artwork, accessibility, motion, performance and error handling. | Check large text, screen reader controls, reduced motion, both themes, cancellation and low storage. Repeat the core flow on a real device. |

See the [foundation results](foundation-results.md) for milestone 1 verification and remaining codec gaps.

## Test strategy

Maintain a small reproducible set of real media with documented origins and expected properties. Cover transparent images, portrait videos, memes with small text, large GIFs, extreme aspect ratios, corrupt files and high-motion clips. Include a compatible WebP to check pass-through behavior.

Automate pack rules, output validation, conversion, backup integrity, migrations and critical UI journeys. Check WhatsApp behavior on a real device. Track failures by input, device and app version. Use scenario coverage instead of a numeric coverage quota.

## Initial performance goals

Benchmark on a representative mid-range device. Record the device, Android version, build type, input and repeated timings. Revisit these goals after measurement.

| Operation | Goal |
| --- | --- |
| Cold launch to usable screen | Under 1 second |
| Static image to finished sticker | Under 500 ms |
| Three-second clip to animated sticker | Under 3 seconds |
| Scrolling the library | Smooth at 60 fps |

Verify Stickler works offline from first launch. Evaluate sending through WhatsApp separately.

## Deferred work

Signal, iOS, sound, scheduled backups, URL downloads, animated background removal, specialized formats and distribution are outside these milestones. See the [product brief](product.md) for the full feature scope.

## Milestone 2 verification

The Samsung Android 17 share sheet listed the isolated build under More. Cancelling the temporary sticker prompt wrote no sticker. The mixed image/video batch showed separate destinations. After trimming a three-second video to about 1.5 seconds and confirming its two placeholders, WhatsApp accepted the pack and returned to the fixture sender. Both test packages were removed during the milestone 7 phone check. The disposable package IDs were `dev.stickler.prototype.checks` and `dev.stickler.prototype.checks.test`.

For manual reproduction, build with `./gradlew -PisolatedChecks -PfixtureSender assembleDebug assembleDebugAndroidTest` and install both debug APKs on a clean target. Run `adb shell am start -S -n dev.stickler.prototype.checks.test/dev.stickler.fixtures.SenderActivity --es mode mixed --ez chooser true`. Other modes are `still`, `gif` and `video`. The sender only shares bundled fixtures and is excluded from normal builds.

## Milestone 3 verification

Room version 2 records the automatic placement flag, whether the pack is exposed to WhatsApp, and the optional cover. Draft packs stay local. The Android 15 emulator passed 15 tests and both restart phases. Coverage includes rejecting an unconfirmed move, maintaining asset membership after a confirmed move, publishing a draft, changing the cover and order, excluding a pack from automatic placement, and redistribution. WhatsApp installation remains a separate user action.

## Milestone 4 verification

The emulator passed 18 tests plus the two restart phases. Editor checks covered reversal, boomerang order, timing, static extraction, compositing, source preservation, and replacement with the same pack position and icon. A manually shared transparent test image was rotated and saved to a draft through the editor. Animated WebP resizing now uses frame compositing. Variable frame durations are sampled onto a uniform timeline.

## Milestone 5 verification

The bundled [MagicTouch v1 model](https://storage.googleapis.com/mediapipe-models/interactive_segmenter/magic_touch/float32/1/magic_touch.tflite) takes a point prompt. Remove background defaults to the center. Tap a different subject to refine it. Offline brush tests check that restoring pixels retains original transparency. The emulator segmented the bundled flower input. Additional local checks used the [PyTorch dog](https://github.com/pytorch/hub/blob/master/images/dog.jpg) and [scikit-image astronaut and Chelsea cat](https://scikit-image.org/docs/stable/api/skimage.data.html) images. The three photos were excluded from the repository. The person required an off-center prompt. Fine fur and cropped edges may need manual brushing.

## Milestone 6 verification

The Android 15 emulator passed 21 tests and both restart phases. Backup tests exercised a round trip, merging, duplicate handling, replacement and rejection of truncated, damaged and future-version archives. Version 1 is the first backup format. There is no older released format to migrate yet.

## Milestone 7 verification

On 2026-12-19, the Android 15 (API 35) arm64 emulator ran the debug build in airplane mode, with 2 GB RAM and a 1080 × 1920 display. The opt-in suite passed 27 tests plus two restart checks. It exercised the Room 1 → 2 upgrade, a sender with temporary URI permission, cancellation at the three-sticker prompt, saving a draft, both mascot expressions, custom pack continuations, APNG playback data and malformed input. A simulated I/O failure during staging left the original library intact and removed staged files. Video cancellation was tested between decoded frames.

Manual checks covered light and dark themes, 160% and 200% font sizes, duplicate import and the move dialog. Android's accessibility tree exposed sticker positions and pack names. The UI test used accessibility actions. A GIF preview stayed still with animation scale zero, while the saved WebP remained animated. The system file picker saved a ZIP with three personal WebPs and a manifest. An independent ZIP integrity check passed. Merging it back added zero copies.

### Limits of these checks

- WhatsApp was absent on the emulator. See the [earlier phone findings](prototype-results.md) and the milestone 7 phone check below. Chat playback and automatic refresh remain unverified.
- Screen reader speech and gesture navigation still need a TalkBack session. Low storage was simulated by injecting an I/O failure. No device was filled to capacity.
- A universal debug APK includes four native architectures. Its size does not measure a per-device download. Check the 40 MB target, frame pacing on a populated grid and conversion speed on representative hardware before distribution.
- Animated still-image formats longer than ten seconds need external trimming. Re-encoding can reduce frame rate or smooth variable delays. Long videos support an explicit trim selection. Platform codec support varies.
- A validated restore commits library changes in Room and then writes preferences to DataStore separately. A device failure between the two can leave restored stickers with the previous preferences.

Three cold starts of the final debug APK with three stickers in two packs took 722, 597 and 657 ms according to Android's activity manager. These measure first display on the emulator. The signed universal APK was 56,027,802 bytes. Both the merged manifest and the packaged APK omitted INTERNET. Lint reported zero errors and 24 warnings.

## Milestone 7 phone check

On 2026-12-19, Samsung SM-S931B, Android 17 (API 37), WhatsApp 2.27.1.13, Stickler 0.1-prototype debug from commit 84ca9e7. All 27 isolated tests and both restart phases passed. Converting the three-second flower clip took 2,956 ms and the 2,569 ms portrait clip took 2,362 ms. These are single runs.

The isolated test sender shared a GIF. After consent to two temporary stickers, WhatsApp offered to add Stickler Animated. The previous pack was no longer installed. After addition, sharing the flower video replaced one mascot. WhatsApp offered Update. After confirming, reopening the pack showed Remove without a pending update. After explicit removal and confirmation, reopening showed Add to your stickers again. No messages were sent.

Both isolated packages were uninstalled. The normal app's empty library contained 24 unreferenced prototype placeholders in its private files. Those were removed. The installed normal APK matched the local debug APK by SHA-256. Android resolved the normal build for single-image and multiple-video shares.

## Peel design verification

On 2026-12-19, the Android 15 (API 35) arm64 emulator ran Stickler 0.1-prototype in airplane mode at 1080 × 2160 and 440 dpi. The isolated UI suite passed all 28 tests and both restart phases in light and dark mode. The two UI tests also passed consecutively on the same installation after switching themes. They exercise pack tabs, Settings, preview background changes, cancellation of temporary stickers and saving a draft.

Manual checks included a 24-sticker library in three packs, landscape layout, selection and import at 200% font size, and changing the destination after editing an outline. The sample library was disposable. The normal debug APK and merged manifest omitted INTERNET. WhatsApp was absent on this emulator.
