# Milestone 0 review

Tested on 2026-12-19 with the Lab ARM64 AOSP emulator running Android 15 (API 35), using a debug build targeting API 37. No physical phone was connected. WhatsApp was absent, so its version, pack acceptance and refresh behavior are unknown.

## Findings

| Check | Local result | Still to verify in WhatsApp |
| --- | --- | --- |
| First sticker | Passed. Declining left no pack. Accepting exposed one personal sticker and two matching temporary stickers for both media types. The screen also handled a missing WhatsApp installation. | Installation, tray rendering and sending |
| Update | Passed. One through four personal stickers produced 2, 1, 0 and 0 temporary stickers with increasing versions under the same ID. | Whether the tray refreshes automatically, how long it takes and whether the same pack remains installed |
| Removal | Passed. Removing the fourth sticker left three. Declining temporary replacement preserved the pack. Accepting produced two personal stickers and one temporary sticker. Deleted assets became unavailable. Deleting the pack removed its metadata. | Cached stickers, tray contents and whole-pack deletion |
| Pack limit | Passed locally. Android's content resolver returned ten and then eleven packs. Each exposed its icon and decodable stickers. | Discovery, explicit installation of pack eleven and continued usability of earlier packs |
| Video | Passed format checks. The three-second clip exceeded the conversion time goal on this emulator. | Visual quality, speed and looping in chat on a physical device |

The build and all four instrumentation tests passed. Lint reported 0 errors and 11 warnings. The merged debug manifest and packaged APK request no INTERNET permission. Tests also rejected a 31st sticker, mixed media and requests for unlisted assets. The provider tests ran under the app identity and cannot prove external access by WhatsApp.

## Video evidence

| Input | Output | Frames | Duration | Two debug conversion runs |
| --- | --- | ---: | ---: | --- |
| Landscape flower | 352,728 bytes | 36 | 3,000 ms | 3,183 ms and 6,471 ms |
| Rotated, accelerated flower | 291,896 bytes | 30 | 2,569 ms | 2,413 ms and 3,498 ms |

Android decoded both as 512 × 512 animated WebP. Parsed frame timings totaled the selected duration with every frame at least 8 ms. An independent Pillow decode found all frames distinct and transparent margins on the correct axes. The second run overlapped lint. These timings do not establish mid-range phone performance.

Both test inputs derive from the same [MDN CC0 flower clip](https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4). Reproduce them with FFmpeg from the androidTest assets directory after downloading the source outside the repository.

```sh
ffmpeg -i "$SOURCE" -t 3 -vf scale=480:-2 -an -crf 24 flower.mp4
ffmpeg -i "$SOURCE" -vf 'transpose=1,scale=-2:480,setpts=0.5*PTS' -an -crf 24 fast.mp4
```

## Decisions for review

Keep the product promises about automatic refresh and rollover beyond ten packs provisional. Run the [device checks](prototype.md) with WhatsApp before relying on them. Test additional fast-motion footage and a physical phone before choosing the production encoder.

The lab uses MediaMetadataRetriever, Android's WebP encoder and a Kotlin WebP animation writer to test feasibility without a native toolchain. It samples up to 60 frames into memory and retries compression. This can consume about 60 MiB for frame pixels alone. Compare sequential decoding and native encoding against this baseline before adopting the pipeline. The disposable screen uses numbered badges and a simple private file index. It does not implement the final mascot, library, editor or share sheet.
