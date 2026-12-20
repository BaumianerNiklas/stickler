# Stickler

Turn personal media into WhatsApp stickers from the Android share sheet. Stickler is free and open source, with no ads, subscriptions, paid features, tracking, pack catalog or pack sharing.

## Everyday use

Share one or more files to Stickler or select them inside the app. Preserve the full frame, aspect ratio and transparency by default. Cropping, background removal and video trimming are optional.

Stickler fills separate automatic packs for still and animated stickers and starts a new pack when one fills up. Users can also create and manage individual packs in the app. Nobody needs to choose a pack to get started.

A single-sticker preview puts **Edit** in the header and a split circle below the artwork to switch preview backgrounds. Show the destination with its pack icon and **Change pack** when another destination is available. Put **Add to WhatsApp** above the local save option. Default to automatic placement. No naming step is required.

When opened from the share sheet, show a lightweight overlay over the originating app. Return there after successful addition. Show the source immediately while conversion runs, then switch to the compressed preview. Show progress for noticeable waits and per-item progress and cancellation for batches.

## Design and navigation

Stickler uses the Peel design. The light theme pairs cobalt actions with warm dotted paper and pastel divider tabs. The dark theme uses deep blue-gray paper and lighter blue actions. Follow the system theme by default and offer light, dark and optional system colors. Keep paper textures and curled corners in the interface. Never add them to imported media. Use subtle transitions and haptics for selection and confirmation. Avoid artificial delays and splash animations.

Use an original sticker character with a peeling corner for the app icon, empty states and temporary stickers. The empty library shows the character, a short explanation and an import button. Skip onboarding and explain restrictions when encountered.

Opening Stickler directly shows one screen with no bottom navigation.

- Put the peeling smiley, Stickler wordmark and settings gear in the top bar. Below it, show a scrollable row of tabs for All and each named pack, followed by New pack. Selecting a pack reveals its count, type, management and WhatsApp actions.
- Show personal stickers newest first in an adaptive grid, typically four columns. Omit cards, borders, filenames and labels. Play visible animations unless reduced motion is enabled.
- Tap a sticker to open a bottom sheet with a large preview and actions to edit, move, save to device or delete. Long-press for bulk selection.
- Center a peeled + button below the grid to import media. In short windows, move it to the side.

Omit search, text recognition, emoji associations and a separate favorites list.

## Pack management

Settings lets people choose one WhatsApp publisher name for all packs (up to 128 characters). Clearing the name and saving restores Stickler. Explain that recipients can see the name and installed packs may need an update.

Each Stickler pack corresponds to one WhatsApp pack. Each sticker belongs to one pack. Users can move stickers between compatible packs. When an exact duplicate is imported, show the existing sticker and offer to move it or create a differently edited version.

WhatsApp requires 3–30 stickers of the same kind per pack. Before adding an undersized pack, explain the minimum in a small dialog and offer to fill the gap with one or two original mascot stickers of the matching kind. Only add them with consent. Replace them automatically as personal stickers arrive.

Request updates to installed packs after changes. Offer an explicit WhatsApp update action. Temporary stickers worked on the [test phone](verification.md#whatsapp-observations), but automatic refresh timing remains unverified.

### WhatsApp constraints

The [Android guide](https://github.com/WhatsApp/stickers/blob/main/Android/README.md#sticker-art-and-app-requirements) documents a maximum of 10 packs per app and requires a separate add action for each pack. Verify the cap with dynamically created packs before relying on further rollover.

### Placement and overflow

Route each import to the newest compatible automatic pack with space, counting dummy stickers as replaceable slots. When none has room, create the next numbered pack in the appropriate series (Stickler, Stickler 2 or Stickler Animated, Stickler Animated 2). For a full custom pack, ask whether to create a numbered continuation or choose another compatible pack.

Show mixed batches in one preview with counts per destination. Separate compact thumbnail rows with subtle dividers and place **Edit** and **Remove** side by side. Keep trimming under **Edit** → **Motion** except when selecting an excerpt from a video longer than 10 seconds. Each new pack requires its own explicit Add to WhatsApp action.

### Editing and removal

Allow incomplete packs locally. **Save in Stickler only** creates a draft or extends an existing draft. Emptying a pack returns it to draft status after a warning. Only offer dummy stickers when exporting or when a move or deletion would leave an installed pack below three stickers. Cancel the move or deletion if the user declines the replacements.

Users can rename automatic packs, reorder or remove stickers, change icons and turn off automatic additions per pack. Renaming preserves the automatic placement setting. Default the icon to the first personal sticker and allow choosing another sticker from the pack. Use a still frame for animated stickers.

When deleting a pack, offer to move its personal stickers into compatible automatic packs, delete the pack and its contents, or cancel. Explain that deleting a pack locally can leave it installed in WhatsApp. Offer the WhatsApp removal dialog while the pack is still available.

## Media conversion

Fit the entire frame on a transparent 512 × 512 canvas. Preserve aspect ratio and transparency. Offer manual crop and zoom. Outlines start off, with adjustable thickness and color.

Keep GIFs, animated WebP, APNG and videos animated by default. Allow selecting a frame for a still sticker. Keep clips up to 10 seconds intact. For longer videos, open a timeline with the first three seconds selected and let the user choose up to 10 seconds. Never discard time without showing the selection.

Follow the [WhatsApp Android requirements](https://github.com/WhatsApp/stickers/blob/main/Android/README.md#sticker-art-and-app-requirements). Encode WebP up to 100 KB for stills or 500 KB for animations, with frames lasting at least 8 ms. Balance frame rate and quality while preserving playback speed and selected duration. Suggest trimming when quality suffers. Preserve compatible unedited WebP image data wherever possible.

Preview the actual compressed result against a choice of light or dark backgrounds. If an item fails, explain why and offer retry or removal while the rest of the batch continues.

## Editor

Keep editing optional and inside the preview. A compact toolbar reveals controls for the selected tool. Start each import with the defaults explicitly chosen in settings. Changes made to one sticker stay with that sticker unless the user applies them to a batch.

- For stills and animations, support cropping, pinch to zoom, repositioning, quarter turns, horizontal and vertical flipping, and resetting the framing.
- For stills, offer reversible one-tap background removal on the device. Provide adjustable eraser and restore brushes with zoom and undo.
- Allow multiple text elements with bundled fonts, color and outline controls. Users can drag, resize and rotate text. Text stays fixed during animation.
- For animations, offer trimming, speed adjustment, reverse, boomerang playback, frame extraction and play/pause. Manage frame rate and compression automatically.
- Let users apply outlines, framing preferences and background removal to compatible items in a batch. Keep precise crops, captions and trimming per item.

Support undo and redo throughout the session. Render from the session’s source and accumulated edits to avoid repeated compression. When editing an existing sticker, default to **Save changes** and offer **Save as new sticker**. Explain when the original media is needed.

Defer animated background removal, drawing, filters, decorative elements and emoji overlays.

## Storage

Retain the finished sticker by default and discard temporary source copies when the editing session ends. Never delete the user’s original. Later edits can use the finished sticker. Changes requiring the source need a fresh import.

Offer brief undo after deleting a single sticker. Require confirmation for bulk and pack deletions. Keep no trash folder. Show sticker and pack counts, storage usage and temporary cache size in settings. Allow clearing the cache.

Allow saving individual stickers to the device as WebP files. Exclude social sharing, public links and pack publishing.

## Backup and restore

Export the whole library as a ZIP with finished WebP stickers and a versioned JSON manifest. Preserve pack names, icons, ordering, membership and app preferences. Exclude original media and temporary files.

Validate the entire backup before modifying the library. Default to merging, keeping existing stickers and skipping exact duplicates. Require explicit confirmation to replace the entire library. Merging into a populated library keeps the current settings. Restoring to an empty library or replacing it restores the saved settings. Restored packs with fewer than three personal stickers stay drafts until the user approves temporary stickers.

Defer scheduled backups. When available, leave them off by default and let the user choose a destination folder through the Android system picker.

## Scope

Start with native Android and WhatsApp. First-release import targets include JPEG, PNG, BMP, HEIC, AVIF, still and animated WebP (including existing stickers), GIF, APNG and videos in MP4, MOV, WebM and MKV containers. Video support depends on the codecs used.

Keep stickers silent by default. Defer optional sounds, SVG, Telegram TGS, Live Photos and downloading media from links.

Keep conversion reusable across messaging apps. Investigate Signal export separately and revisit iOS after validating the Android experience.

See the [architecture](architecture.md), [verification guide](verification.md) and [implementation roadmap](roadmap.md).
