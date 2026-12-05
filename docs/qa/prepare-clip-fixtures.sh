#!/bin/sh
# Local QA only. Download published test media into a private temporary directory.
set -eu
dir=${1:?Supply a new, empty directory for transient test fixtures}
mkdir -p "$dir"
cd "$dir"
[ -z "$(ls -A)" ] || { echo "Fixture directory must be empty" >&2; exit 1; }
base='https://raw.githubusercontent.com/tensorflow/tfjs-models/c731b9ebbd6f4c9e8bf99b0df76bbdbf9c25b07f/pose-detection/test_data'
for name in pose_squats pose_1; do
  curl -fsSL "$base/$name.mp4" -o "$name.mp4"
done
curl -fsSL 'https://raw.githubusercontent.com/davidpagnon/Sports2D/9d1a7526f36d57bf5326bfc027fc144750b0f8a3/Sports2D/Demo/demo.mp4' -o sports2d.mp4
shasum -a 256 -c <<'SUMS'
a581dd3c6495c4257a8f7756c6c59b445e8949eec0bc2637ba5283bfa7d71930  pose_1.mp4
ea9151e447b301985d5d65666551ef863b369a2e0f3a71ddd58abef2e722f96a  pose_squats.mp4
d9a66417185647b112304b57093f0c180f37a768e6a14daca75ca541f3b78039  sports2d.mp4
SUMS
ffmpeg -loglevel error -i pose_1.mp4 -an -c:v libvpx-vp9 -deadline realtime -cpu-used 7 -b:v 500k body.webm
ffmpeg -loglevel error -f lavfi -i 'color=c=black:s=640x360:r=24:d=2' -c:v libx264 blank.mp4
ffmpeg -loglevel error -f lavfi -i 'sine=frequency=440:duration=1' -c:a aac audio.mp4
ffmpeg -loglevel error -display_rotation 90 -i pose_squats.mp4 -t 2 -c copy rotated.mp4
ffmpeg -loglevel error -i pose_1.mp4 -vf 'select=if(lt(t\,2)\,not(mod(n\,3))\,1)' -fps_mode vfr -c:v libx264 vfr.mp4
head -c 64 pose_squats.mp4 > corrupt.mp4
: > empty.mp4
ffmpeg -loglevel error -i pose_squats.mp4 -vf 'fps=15,scale=360:640,format=yuv420p' -f yuv4mpegpipe fake.y4m
