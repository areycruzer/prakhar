#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p app/src/main/assets
out=app/src/main/assets/pose_landmarker_lite.task
tmp="$(mktemp)"
trap 'rm -f "$tmp"' EXIT
if [ -f ../web/public/vision/pose_landmarker_lite.task ]; then
  cp ../web/public/vision/pose_landmarker_lite.task "$tmp"
else
  curl -fLsS --retry 3 'https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task' -o "$tmp"
fi
echo "59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a  $tmp" | shasum -a 256 -c -
cp "$tmp" "$out"
