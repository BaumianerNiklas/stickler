# WhatsApp and media prototype

The first milestone tests whether a single import can reach WhatsApp and whether later edits reach the same installed pack. It also tests whether video conversion produces usable animated stickers within WhatsApp’s limits.

## Checks

| Scenario | Procedure and evidence |
| --- | --- |
| First sticker | Try both still and animated packs. Decline the temporary stickers first and verify nothing is installed. Accept on retry. Check that the personal sticker and two matching temporary stickers appear and can be sent. |
| Update | Add a second and third personal sticker, then a fourth. Verify temporary stickers disappear one at a time. Record refresh delay, any user action needed and whether the same pack updates without duplication. |
| Removal | Remove the fourth sticker. Then try removing the third with and without consent to a temporary replacement. Compare Stickler and WhatsApp after each action. Test whole-pack deletion separately. |
| Pack limit | With ten valid packs exposed, attempt to expose an eleventh in a test build. Check discovery, explicit installation and continued usability of earlier packs. Record each separately. |
| Video | Convert short real clips with fast motion, fine detail and different orientations. Verify animated WebP, 512 × 512 pixels, at most 500 KB, frame durations of at least 8 ms and total duration at most 10 seconds. Compare selected duration, speed, readability and looping in the preview and in WhatsApp. |

Record Android and WhatsApp versions, device, inputs, outcome and required workarounds. Distinguish local file validation from behavior observed in WhatsApp. Keep untested cases open. If a check fails, document the affected product promise before expanding the UI.

No publishing work is in scope.

## Review after milestone 0

Summarize each check as passed, failed or untested and attach the observations. Identify which promises in the [product brief](product.md) need revision. In particular, distinguish saving locally from installation and confirmed refresh. Review the findings with the user before continuing to [milestone 1](roadmap.md).

See the [milestone 0 results](prototype-results.md) for the emulator evidence and outstanding WhatsApp checks.
