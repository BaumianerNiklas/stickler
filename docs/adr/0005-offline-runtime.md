# Use Android WebP encoding and a bundled point-guided cutout model

This supersedes the proposed JNI encoder in decision 0004 for the current Android build. Android compresses each frame. Kotlin writes the animated WebP container and composites PNG and WebP frame patches when decoding. This avoids shipping a second codec runtime. Re-encoded animation uses uniform timing and up to 48 sampled frames. Decoder availability and speed depend on Android.

Bundle the unmodified MagicTouch v1 model and LiteRT for still-image cutouts. A center prompt handles common subjects, and a tap can change the target. Manual erase and restore handle imperfect edges. This adds native libraries and model size in exchange for first use without network access or a Play Services download. See the [model notice](../../app/src/main/assets/NOTICE.txt).
