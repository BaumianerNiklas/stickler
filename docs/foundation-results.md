# Milestone 1 · Foundation

Tested on 2026-12-19 with a Samsung SM-S931B running Android 17 (API 37). The application still opens the Lab screen. The share sheet and automatic placement belong to milestone 2.

## Persistence

The library uses a versioned Room schema for pack IDs, names, media kind, versions and ordered sticker membership. The application and WhatsApp provider share one repository. Existing Lab index entries migrate in a transaction without renaming the original WebP and PNG files. Only a successful import clears the old index.

The repository validates an incoming output before saving it. It writes each file to a temporary path in the destination directory, syncs and renames it, then publishes the metadata in Room. Failed writes roll back new files. A process kill between file publication and the database transaction can still leave unreferenced files. The cache is never the source of a published sticker.

The isolated test imported a three-sticker legacy pack, added a GIF to a second pack and set the theme to dark. After force-stop and cache deletion, a fresh process read the same theme and verified a matching SHA-256 digest over pack metadata, ordered names, icons and all sticker bytes retrieved through the provider. The test also verified the old preferences index was cleared. Concurrent writes, invalid input, pack limits and provider access checks passed.

## Media evidence

| Input | Result on this device |
| --- | --- |
| JPEG, transparent PNG, BMP, HEIC and AVIF | Converted to still WebP |
| 4096 × 48 PNG | Preserved the full width and transparent padding |
| Compatible still and animated WebP | Returned byte-for-byte identical files |
| 800 × 360 and 2048 × 922 GIF | Both converted to 800 ms animations with eight frames |
| Landscape H.264 MP4 | 30 frames, 3,000 ms, 293,766 bytes |
| Portrait H.264 MP4 | 25 frames, 2,569 ms, 243,280 bytes |
| H.264 MOV and MKV, VP9 WebM | Each converted a 600 ms selection starting at 100 ms |
| APNG and animated WebP needing resizing | Explicitly rejected. These need frame decoders before first release. |
| Corrupt input or inconsistent output timing | Rejected |

The two MP4 debug runs took 2.84–2.93 seconds for landscape and 2.33–2.38 seconds for portrait. Sampling now targets ten frames per second with a 48-frame cap. This reduces peak frame storage at the expense of temporal detail, especially on long clips. GIFs use Android's legacy Movie decoder and uniform sampling. GIFs longer than ten seconds need a trim path. Performance and format support on other devices remain unverified.

The tests exercise the local provider. They do not prove any new WhatsApp behavior. See the [milestone 0 findings](prototype-results.md) for the actual messaging app tests.

## Later changes

Milestones 4 and 7 added frame compositing for animated WebP and PNG respectively. See [current checks](roadmap.md).

## Reproduction

Run [the isolated device checks](../scripts/check-device.sh) with one authorized device and adb on PATH. The script installs a separate application ID, runs the test suite, seeds data and verifies it in a second process after clearing only the test cache. It uninstalls the isolated APKs on exit. Run the normal Gradle build afterward for the Lab APK.

The checked-in image inputs come from [the image fixture script](../scripts/fixtures.py). [The video fixture script](../scripts/video-fixtures.sh) derives the MOV, MKV and WebM samples from the existing flower clip. No personal media is required.
