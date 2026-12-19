#!/bin/bash
set -eu
cd "$(dirname "$0")/../app/src/androidTest/assets"
for ext in mov mkv; do
    "${FFMPEG:-ffmpeg}" -loglevel error -y -i flower.mp4 -t 1 -c copy "sample.$ext"
done
"${FFMPEG:-ffmpeg}" -loglevel error -y -i flower.mp4 -t 1 -c:v libvpx-vp9 -crf 35 -b:v 0 sample.webm
