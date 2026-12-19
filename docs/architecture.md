# Stickler architecture

Build a native Android app in Kotlin with Jetpack Compose, coroutines and Flow. The Peel design uses custom Compose drawing for paper, tabs and curled corners. Material 3 supplies underlying controls, dialogs and theme support. Support Android 10 (API 29) and later. Target the latest stable SDK at implementation time. The project license is GPL-3.0-or-later.

## Application boundaries

Start with one app organized by responsibility. Use constructor injection and a small application-level container.

| Area | Owns |
| --- | --- |
| Library | Sticker and pack metadata, membership, ordering and placement |
| Import | Share intents, picker input and temporary source access |
| Media | Decoding, transformations, compression and output validation |
| Editor | Edit history, preview and controls |
| WhatsApp | Pack exposure, installation and updates |
| Backup | Portable archive validation, export and restore |
| Settings | Preferences and storage management |
| Design | Theme and shared UI components |

The media engine accepts source data, edits and output constraints. Keep it independent of Compose and WhatsApp. Implement only the WhatsApp integration for now. Signal remains a possible later destination.

## Persistence and offline operation

Store metadata in Room, finished media in app-private files, preferences in DataStore and temporary working files in cache. Keep finished stickers usable after source access expires or the cache is cleared.

Omit the INTERNET permission from the merged manifest. Avoid Google Play services, Firebase and network dependencies. Bundle a redistributable segmentation model for offline first use. Load the bundled MagicTouch model lazily through LiteRT. See the [model and codec decision](adr/0005-offline-runtime.md).

## Media stack

The app uses ImageDecoder, Movie, MediaMetadataRetriever, Android graphics and a Kotlin WebP animation writer. It preserves compatible WebP inputs. Kotlin readers composite animated PNG and WebP patches before editing or resizing. It checks container lengths, dimensions, byte limits, animation type and frame timing before publishing outputs. The planned Media3 and native libwebp pipeline remains a candidate for improving memory use, timing and codec coverage. Benchmark it against the current fixtures before switching.

Prefer broad compatibility. Measure per-device download size against a soft 40 MB target, including native libraries and the bundled model.

See the [verification guide](verification.md) for device checks and known limits.
