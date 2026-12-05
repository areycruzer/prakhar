#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p app/src/main/assets
tmp="$(mktemp)"
trap 'rm -f "$tmp"' EXIT
fetch() {
  name=pose_landmarker_$1.task
  if [ -f "../web/public/vision/$name" ]; then
    cp "../web/public/vision/$name" "$tmp"
  else
    curl -fLsS --retry 3 "https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_$1/float16/1/$name" -o "$tmp"
  fi
  echo "$2  $tmp" | shasum -a 256 -c -
  cp "$tmp" "app/src/main/assets/$name"
}
fetch lite 59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a
fetch full 5134a3aad27a58b93da0088d431f366da362b44e3ccfbe3462b3827a839011b1
