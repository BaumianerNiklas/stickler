#!/bin/bash
set -eu
ffmpeg=${FFMPEG:-ffmpeg}
source_clip=$(mktemp)
trap 'rm -f "$source_clip"' EXIT

# MDN CC0 flower clip. Verify the input before replacing any fixtures.
curl -fsSL https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4 -o "$source_clip"
echo "0cd83d944a6ca7822b4a8306cecc60a36e859b041f6702c6a1ad9ead78924451  $source_clip" | shasum -a 256 -c -

cd "$(dirname "$0")/../app/src/androidTest/assets"
"$ffmpeg" -loglevel error -y -i "$source_clip" -t 3 -vf scale=480:-2 -an -crf 24 flower.mp4
"$ffmpeg" -loglevel error -y -i "$source_clip" -vf 'transpose=1,scale=-2:480,setpts=0.5*PTS' -an -crf 24 fast.mp4

for ext in mov mkv; do
    "$ffmpeg" -loglevel error -y -i flower.mp4 -t 1 -c copy "sample.$ext"
done
"$ffmpeg" -loglevel error -y -i flower.mp4 -t 1 -c:v libvpx-vp9 -crf 35 -b:v 0 sample.webm
