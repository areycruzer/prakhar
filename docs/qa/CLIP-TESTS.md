# Clip import and camera evidence

5 December 2026 · browser baseline [68929e7](https://github.com/areycruzer/prakhar/tree/68929e7630667b732f93eef18bde9088cda52cc9) · local production preview · Playwright driving desktop Chrome 158.0.8127.108 on Apple silicon. Touch and a 390 × 844 viewport emulate layout. The camera input was a file presented by Chromium as a video device. This run establishes browser behavior only. It provides no evidence of Android camera throughput, sensor accuracy, ARCore tracking, battery use or a physical-device trial.

## Post-fix results

All four local probe runs completed. The production web build and 31 unit tests passed in the same checkout. This is a sample of real-time processing. The number of observations varies with scheduling and device load.

| Input or workflow | Outcome on the revised web build |
| --- | --- |
| Portrait H.264, 720 × 1280, 13 s, 5 FPS, Full | 62 distinct pose samples from 65 source frames in the final run. A separate run produced 64. All 62 contained 33 image points and 33 world points. Two proposed squats matched a visual check of two complete cycles and an incomplete final movement. This is one example, without a labeled accuracy benchmark. |
| Scrub backward from the end to 1.37 s | The decoder returned the 1.200 s source frame, correct for the 0.2 s interval. Sample count stayed at 62. The mobile and desktop stage both measured 309.375 × 550, preserving the portrait aspect ratio. |
| Square H.264, 576 × 576, 4 s, Lite | 39 ordered pose samples. The incompatible portrait Ghost reference was blocked. Three.js created the estimated replay canvas. |
| Sports2D, outdoor landscape VP9 in MP4 with AAC, 1768 × 994, Full | 60 pose-bearing samples among 65 observations. The baseline proposed a squat for unrelated outdoor activity. Squat proposals now require explicit drill selection. This source contains multiple people and cannot establish identity continuity for a single-person model. |
| Derived VP9 WebM and variable-rate H.264 MP4, Lite | All 39 and 38 observations respectively carried 33 image and world landmarks. VFR inference ran offline after Lite had loaded. |
| Rotation metadata | A 90-degree display matrix on the 720 × 1280 source yielded 1280 × 720 presentation dimensions. This checks orientation handling at import only. |
| Zero-byte, 64-byte truncated and audio-only MP4 | All three showed an error and disabled pose analysis. |
| Two seconds of black frames | 22 observations, no knee angle. The app warned about missing pose and refused to save. IndexedDB contained zero records. |
| Simulated 360 × 640 camera, approximately 4 s | Stop released the camera. 31 observations from inside the recording survived and saved immediately. A second analysis used decoded timestamps and produced 31 samples without adding the approximate live timeline to it. |
| Offline persistence and traffic | Both saved positive tracks tested reopened offline with the counter advancing and stayed deleted across reload. No uncaught page error, off-origin HTTP(S) request or upload was observed in the four runs. |

The revised studio uses video presentation callbacks where available. Older browser fallback sampling uses the playback clock. Real-time sampling may skip frames and does not examine every frame. Live observations align approximately to recording start. Reanalysis from the recorded source replaces the live estimates, so save the live track first if needed. The offline web model still needs one successful online load per model. The revised UI explains this and retry succeeded. A physical-device run must separately establish latency, thermal behavior, interruptions, precision and long-take recovery.

## Defects reproduced on the original baseline

1. **Stopping recording lost the live analysis.** The simulated camera showed a knee estimate and 44 observations while recording. Stop released the camera and produced a playable 4.07 s local clip. The counter dropped to zero and immediate save failed. Re-enabling pose and replaying produced 42 observations and a successful save. Archive observations and source time together inside the same take. Keep a recoverable draft when recording ends or the activity is interrupted.
2. **A black video could become a saved pose track.** Two seconds produced 21 samples, zero poses, zero world landmarks, no angle and a successful save. The empty-before-analysis check correctly rejected a save. Require usable joint coverage for the specific metric. A missing measurement needs its own status and must stay out of aggregate scores.
3. **The frame counter counted inferred samples.** A 65-frame source generated 131 observations at normal playback speed on two runs. Timing depends on display refresh and CPU load. The studio sampled the playback clock repeatedly while the same decoded video frame was present. Use decoded presentation timestamps as evidence keys, preserve gaps and report processed versus eligible frames separately.
4. **Portrait geometry was distorted.** A 720 × 1280 source displayed at 364 × 550 in the phone viewport and about 794 × 550 in a 1440 × 900 window. The mobile image was about 18% wider than its source aspect. Fit with letterboxing, then apply the identical crop, rotation and mirror transform to the overlay and touch mapping. A display distortion alone does not establish a numerical angle error.
5. **Ghost allowed an inappropriate comparison.** After selecting the portrait squat reference, the square movement was automatically phase matched to it with A at 4.00 s and B at 13.00 s. Each needs its own dimensions, movement and view checks, and a confidence gate before a deviation can be interpreted.
6. **Offline readiness was partial.** The app shell was available and Full had run. The first attempt to start uncached Lite offline failed with a visible fetch error. An online retry worked. Bundle one verified Android model and test first launch in airplane mode.
7. **The UI accepted a one-second audio-only MP4** as a loaded clip with 0 × 0 geometry. Natural video completion left the control labeled Pause. Preview from the live simulated camera showed Play while running. Check for a decodable video track and derive controls from the actual playback state.

## How to reproduce the post-fix checks

Run these opt-in probes from the repository root. The fixture script downloads the upstream [TensorFlow.js pose test clips](https://github.com/tensorflow/tfjs-models/tree/c731b9ebbd6f4c9e8bf99b0df76bbdbf9c25b07f/pose-detection/test_data) and [Sports2D demo](https://github.com/davidpagnon/Sports2D/blob/9d1a7526f36d57bf5326bfc027fc144750b0f8a3/Sports2D/Demo/demo.mp4), checks three SHA-256 digests and constructs controlled variants. These are independent QA inputs. Keep the temporary source videos and derivatives outside the repository. FFmpeg with libx264, libvpx, YUV4MPEG and display rotation support, curl and shasum must be available.

Start the local production preview in one terminal.

```sh
pnpm install --frozen-lockfile
pnpm --filter @prakhar/web vision:prepare
pnpm build
pnpm --filter @prakhar/web exec vite preview --host 127.0.0.1 --port 4287 --strictPort
```

Use a second terminal for the tests. Set PRAKHAR_CHROME to your installed Chrome executable if Playwright's Chromium is unavailable or lacks H.264. The camera script forces a fake input device.

```sh
clips=$(mktemp -d)
sh docs/qa/prepare-clip-fixtures.sh "$clips"
node apps/web/e2e/import-probe.mjs "$clips" invalid
node apps/web/e2e/import-probe.mjs "$clips" motion
node apps/web/e2e/import-probe.mjs "$clips" formats
node apps/web/e2e/camera-probe.mjs "$clips"
```

Each probe emits JSON lines containing summary data and starts in a fresh browser profile. The motion and formats suites re-open the saved track after offline reload, play it, delete it and check the database again after a second reload. Both network checks flag HTTP(S) requests with bodies, methods other than GET and destinations off the test origin. This observes test traffic only. It cannot establish all possible privacy properties. No model output for individuals is included in this report.
