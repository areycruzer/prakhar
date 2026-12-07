# Android QA · Prakhar Field 0.1

**5 December 2026 · internal test build.** Environment was an isolated Pixel 6 profile using an Android 14 API 34 Google APIs ARM64 emulator with a synthetic rear camera, 1080 × 2400 display and airplane mode during the final clip runs. No physical phone was attached. Local APK SHA-256 was `c03ea364ec8477599507a5222a24f392de1a4590dd5fc0bc58434602a8512f83`. Debug signatures and build metadata can change this digest on another computer. Source of the Android app is revision [0a14bcd](https://github.com/areycruzer/prakhar/tree/0a14bcd/apps/android). [Linux Android build, browser and API checks](https://github.com/areycruzer/prakhar/actions/runs/47547608148) also succeeded after removing an obsolete SDK package from CI.

## Findings that changed the APK

1. First real video crashed while drawing a recycled bitmap. MPImage closed the same buffer that the UI was displaying. The detector now owns a separate copy. No repeat crash in the final runs.
2. Clock-based sampling visited a 65-frame source 87 times. Reading unique MediaExtractor presentation times yielded 65 sampled positions. The preview still uses [closest-frame retrieval](https://developer.android.com/reference/android/media/MediaMetadataRetriever). The requested sample time may differ from actual output. Full frame timing needs an independent decoder ledger.
3. Lite and Full each detected all 65 samples but the fixed 105-degree threshold counted zero completed bends. A visual inspection showed two complete movements and a third unfinished one. The replacement detects cycles relative to visible range, requires a sustained low and a return, and resets at missing joints or gaps over 500 ms. The result was two on this same fixture. That fixture influenced development and is unsuitable as independent validation. A cycle is a movement proposal. It cannot certify squat depth or correct technique.
4. A colour test pattern produced three spurious detections in 50 samples. Disable saving for fewer than five usable samples or less than half coverage. These are conservative prototype rules. Even a valid very short clip can fail. The test pattern now has no reviewable score.
5. Whole-frame pose inference chose a single subject on a side-by-side duplicate test, allowing an incorrect save. The revised wide-clip check also inspects independent halves at every twelfth sampled position. Three sampled positions flagged separate torsos, blocking the review. This heuristic can miss people in other layouts and can reject valid footage. The live path uses whole-frame detection only. Always verify the subject.
6. The outdoor Sports2D clip had insufficiently reliable subject isolation. The guard detected multiple subjects at four sampled positions and withheld review. Supporting real group clips needs explicit athlete selection, identity continuity and manual confirmation.

## Final clip matrix

The same APK ran all of these in airplane mode. The standard preset checks visibility of at least one ankle for its “seen” count. Counts below describe visibility, not joint accuracy, unique athlete identity or verified contacts. The 13 inputs include transformations of the same footage. They are not 13 independent athletes.

| Input | Usable / sampled | Observed outcome |
|---|---:|---|
| TensorFlow.js pose_squats, 720 × 1280, 13 s, 5 fps | 65/65 | 234 × 416 portrait preview. Two completed cycles. Tapping the count moved to 3.40 s and then 8.20 s. |
| TensorFlow.js pose_1, 576 × 576, 4 s | 90/90 | Capped at 90 samples out of 120 source frames. Square aspect preserved. The pinned reference, target and scrubber worked. |
| Sports2D outdoor demonstration | 50/90 | Multiple-subject warning. Saving withheld. |
| Two side-by-side subjects synthesized from pose_1 | 17/30 | Three multiple-person flags. Saving withheld. |
| Plain black H.264 | 0/45 | No angle, no eligible review. |
| Variable-rate synthetic colour pattern | 3/50 | False detections retained in the diagnostic count. Final score and save withheld. |
| 90-degree rotation metadata on a portrait source | 5/5 | Landscape 416 × 234, visibly sideways as encoded. Orientation respected. An analyst must still check the viewpoint. |
| HEVC MP4, one second from pose_1 | 30/30 | Decoded and eligible on this emulator. |
| VP9 WebM, one second from pose_1 | 30/30 | Decoded and eligible on this emulator. |
| Moving variable-rate MP4 from pose_1 | 80/80 | Irregular input timestamps selected without fixed-rate expansion. |
| Truncated MP4 | — | Rejected, no record. |
| Audio-only MP4 | — | Rejected, no record. |
| Zero-byte MP4 | — | Rejected, no record. |

## Interaction and lifecycle checks

* **System picker.** Selected both TensorFlow clips through the Android Files interface. Canceling a later selection returned to the previous review. The matrix also used read-granted MediaStore content URIs with the Android VIEW action. These share the same importer. Samarth switched the square clip to upper-body visibility without a lower-body score. This tests the interaction only.
* **Pose and replay.** Pin, play, pause, seek, move a 2D marker, change drill and tap a cycle to move between samples. The two event timestamps above are estimated return samples, not independently adjudicated timings.
* **Storage.** Saved a summary, force-stopped the app, relaunched and found the same result and selected time in History. Deleted an older test summary, restarted once more and verified that both unrelated rows remained. Only summary text persists. No restartable full replay, review revision or cloud backup was demonstrated.
* **Camera.** CameraX started with permission. The synthetic emulator feed showed a moving test scene. After stop, the rolling 90-sample replay stayed available, with zero usable athlete samples and saving disabled. Dismissing the camera permission dialog produced a visible decline message. File review continued without camera access. This does not demonstrate a live physical athlete.
* **AR.** Opened AR court, tapped Start AR with the emulator offline and saw an explicit support-unavailable message. Back restored ordinary review. No plane detection, anchor placement, drift, disturbance, occlusion or accuracy claim follows. Those require supported physical hardware and pre-provisioned services.
* **Tooling.** Eight Android unit tests passed, with zero lint errors and 22 warnings, including localization, locked orientation, drawing allocations and backup configuration. The [web and API regression report](REGRESSION.md) and [browser capture report](CLIP-TESTS.md) cover their separate test surfaces.

## Repeat the checks

Use a disposable emulator. Build and install per the [Android README](../../apps/android/README.md). Use the [fixture script](prepare-clip-fixtures.sh) in an empty temporary folder to fetch the three hash-checked upstream clips. Keep videos out of Git. The browser script creates similar negative controls. For the native variants, make a side-by-side duplicate using FFmpeg split and hstack at 960 × 480 for one second. Encode separate one-second VP9 and HEVC extracts from pose_1. Apply a 90-degree rotation tag for a one-second extract of pose_squats. For the moving variable-rate case retain every third frame before two seconds and every frame afterward. Negative controls should also include an empty scene and a geometric test pattern with no person.

```sh
adb -s EMULATOR_SERIAL push path/to/fixture.mp4 /sdcard/Movies/
adb -s EMULATOR_SERIAL shell content query --uri content://media/external/video/media --projection _id:_display_name
adb -s EMULATOR_SERIAL shell am force-stop org.prakhar.field
adb -s EMULATOR_SERIAL shell am start -W -n org.prakhar.field/.MainActivity -a android.intent.action.VIEW -d content://media/external/video/media/MEDIA_ID -t video/mp4 --grant-read-uri-permission
adb -s EMULATOR_SERIAL logcat -s FieldQA:I
```

Select the matching MediaStore ID on this test emulator. If a file is missing from the index, use the Files picker instead. Wait for processing to finish. Check the displayed result, disabled controls, aspect and playback, not just the log. The debug summary includes aggregate diagnostics and no file path or video content. Keep debug builds away from sensitive data.

## Required physical check

Run on one ordinary Android phone and one ARCore-capable handset. Capture a consenting subject in real time under indoor and outdoor light. Measure frame rate, p95 delay, thermal behavior and independent event error. Try a blocked ankle and moving tripod. Place a ring beside a real floor mark, move laterally, interrupt tracking and verify re-placement. Run a 15-minute session, cold start without connectivity and test TalkBack, large text, low storage, deletion and interruption. Record failures and sample denominators. The [Android product plan](../ANDROID-PLAN.md) spells out when a live performance claim becomes justified.
