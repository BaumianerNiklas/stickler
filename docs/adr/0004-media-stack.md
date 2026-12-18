# Combine Android decoding with native WebP encoding

Use Android decoders where available and libwebp through JNI for control over animated output and compression. This keeps the initial native dependency footprint smaller than bundling a full FFmpeg distribution, at the cost of device-dependent input support. Test real files and add targeted fallback decoders where gaps appear.
