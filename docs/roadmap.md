# Stickler roadmap

## Open work

- Check the WhatsApp chat tray after adding, editing and deleting stickers. Measure automatic refresh delays before using **Update**. Verify sending, looping and playback with a consenting test recipient.
- Test more than ten simultaneous installations. The [phone checks](verification.md#whatsapp-observations) covered eleven exposed packs with only three installed at once.
- Run a TalkBack session with speech and gesture navigation. Repeat import and restore under real storage pressure.
- Compare high-motion footage and variable frame delays across devices. Evaluate trimming animated images longer than ten seconds inside Stickler.
- Measure the 40 MB download target per device and benchmark a populated library against the goals below.

## Test strategy

Use the [verification guide](verification.md) to reproduce checks and record results. Maintain a small reproducible set of real media with documented origins and expected properties. Cover transparent images, portrait videos, memes with small text, large GIFs, extreme aspect ratios, corrupt files and high-motion clips. Include a compatible WebP to check pass-through behavior.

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

Signal, iOS, sound, scheduled backups, URL downloads, animated background removal, specialized formats and distribution are out of scope. See the [product brief](product.md) for the full feature scope.
