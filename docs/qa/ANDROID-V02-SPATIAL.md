# Android 0.2 · Spatial and assessment QA

## Evidence recorded on 5 December 2026

| Layer | Check | Scope |
|---|---|---|
| AR geometry | Eight JVM tests passed | Four image orientations with crop, camera ray construction, near-parallel and distant rays, independently measured witness offsets, stale frame gating, stable entry proposals, continuity breaks and abrupt subject movement. |
| Fixed-camera geometry and replay | Three JVM tests passed | Independent centre residual, out-of-bounds points, invalid rectangles and phase alignment. |
| Assessment protocols | Six JVM tests passed | Positive form data for all 12 stations with invalid inputs that exercise missing evidence, missing attempts, timing order, comparability, pseudonyms and correction reasons. |
| Backend | 35 FastAPI tests passed | Existing API behavior and revision handling. |
| Inference worker | Five adapter tests passed | Existing optional worker utilities, relative presentation times, and input or model checks. |
| Physical AR | Pending | Run on a supported handset to assess alignment across viewpoint changes, recovery, contact agreement and latency. |

The JVM tests simulate image coordinates, floor geometry and sequences. A supported physical phone is needed to observe the AR camera, world tracking, anchors and latency together. Google documents a separate virtual AR environment with a supported x86 Android image. An ARM64 emulator can exercise startup and fallback behavior. [Supported devices](https://developers.google.com/ar/devices) · [Google's AR emulator requirements](https://developers.google.com/ar/develop/java/emulator)

## Stage the APK and fixtures

Run from the repository root with JDK 17, an Android SDK with Platform 34 and Build Tools 34.0.0, FFmpeg, curl, shasum and an explicitly selected ADB device. Set `PRAKHAR_SERIAL` to that device's serial before running. The optional fixture directory is a new temporary location outside the repository.

```sh
set -eu
: "${PRAKHAR_SERIAL:?Set PRAKHAR_SERIAL from adb devices -l}"
app=apps/android
stage="$(mktemp -d "${TMPDIR:-/tmp}/prakhar-android-v02.XXXXXX")"

(cd "$app" && ./prepare-model.sh &&
    ./gradlew testDebugUnitTest lintDebug assembleDebug)
apk="$app/app/build/outputs/apk/debug/app-debug.apk"
shasum -a 256 "$apk"
sh docs/qa/prepare-clip-fixtures.sh "$stage"
ffmpeg -loglevel error -f lavfi -i 'color=c=darkgray:s=1000x800:r=10:d=2' \
  -vf 'drawbox=x=193:y=153:w=14:h=14:c=yellow:t=fill,drawbox=x=793:y=153:w=14:h=14:c=yellow:t=fill,drawbox=x=793:y=633:w=14:h=14:c=yellow:t=fill,drawbox=x=193:y=633:w=14:h=14:c=yellow:t=fill,drawbox=x=493:y=393:w=14:h=14:c=cyan:t=fill,drawbox=x=343:y=393:w=14:h=14:c=white:t=fill,drawbox=x=643:y=393:w=14:h=14:c=white:t=fill' \
  -c:v libx264 -pix_fmt yuv420p "$stage/floor-check.mp4"
adb -s "$PRAKHAR_SERIAL" shell getprop ro.product.model
adb -s "$PRAKHAR_SERIAL" shell getprop ro.build.version.release
adb -s "$PRAKHAR_SERIAL" install -r "$apk"
adb -s "$PRAKHAR_SERIAL" shell mkdir -p /sdcard/Movies/PrakharQA
for fixture in "$stage"/*.mp4 "$stage"/*.webm; do
  adb -s "$PRAKHAR_SERIAL" push "$fixture" /sdcard/Movies/PrakharQA/
done
adb -s "$PRAKHAR_SERIAL" shell am start -W -n org.prakhar.field/.MainActivity
```

Open **Import clip** and use Android Files to select a clip under Movies/PrakharQA. The fixtures are software test inputs. The capture folder and any demonstration recordings stay out of source control.

For a focused repeat without installation, start in `apps/android`.

```sh
./gradlew :app:testDebugUnitTest \
  --tests 'org.prakhar.field.ar.*' \
  --tests 'org.prakhar.field.assessment.*' \
  --tests 'org.prakhar.field.ReviewMathTest'
```

## ARCore with live pose

The AR screen owns its camera session. Each accepted camera image must match the current ARCore frame timestamp and camera-image dimensions. The code copies YUV data before returning the image, applies the frame's image-to-screen transform, and runs MediaPipe Lite on a single worker. Busy workers skip incoming frames. Independent image, texture, camera and plane coordinates preserve their association with the original frame. Old, moved, cropped, low-visibility and ambiguous observations are withheld. World-space proposals use the two visible foot rays intersected with the checked floor. [ARCore Frame reference](https://developers.google.com/ar/reference/java/com/google/ar/core/Frame) · [ARCore camera and intrinsics](https://developers.google.com/ar/reference/java/com/google/ar/core/Camera)

### Set up the physical check

1. On a supported Android device, provision Google Play Services for AR. Open **AR court** and tap **Start AR**. Enable camera access. Record the phone model, Android version, app commit and APK checksum.
2. On a textured, flat floor, mark a target centre and a second mark exactly **50 cm** away using a tape measure. Have someone else check the two points. Move the phone slowly while looking at the floor and aim the centre reticle at the target mark. Place the target once an upward horizontal plane is found.
3. Keep both marks visible. Aim the reticle at the second mark and tap **Check 50 cm mark**. Verification requires both marks and the target radius to fall within the same tracked floor plane. The configured tolerance is **8 cm** horizontally around 50 cm and **3.5 cm** vertically. An invalid result should keep the app in a check or reset state.
4. Repeat with a wrong distance and with the witness on a different surface. Pan sideways and judge the ring against the original mark. Cover the camera briefly, then uncover it. Check that scoring pauses and that a lost check requires a fresh witness. Record ring drift independently in centimetres.
5. Frame one athlete with shoulders, hips, heels and toes visible. Ask the athlete to step from outside the ring, into it and out again. Each proposal requires two usable samples outside and two inside. A projection near the ring boundary, a stale sample or a tracking gap should withhold the proposal. Try a second person crossing, a hidden foot and a quick camera move. The maximum accepted age is 280 ms and motion between sample and display is also gated.
6. Tap **Review proposed entries** and inspect the count and recent event offsets. **Return proposals** opens Badminton with an ARCore evidence reference. Enter a separate coach-observed feed and confirm its outer contact, base return, elapsed time and outcome. Compare the resulting training log with the accepted review. Count and timeline extras travel with the handoff. The Badminton screen shows the reference in the evidence field and awaits coach scoring. AR projection can show where a foot ray meets the plane, including when the foot is above the surface.

Measure repeatability on a stable camera and after controlled changes in viewpoint. Preserve denominators for missing contacts and false positives. Use an independent video or human annotation for true contact and clock reference. An on-screen ring check supplies a local feasibility gate. Field accuracy and coach or athlete approval need their own evidence.

## Fixed-camera distance with a separate centre mark

This mode uses four touch points on a paused source image to fit a homography, then an independently measured fifth point to check it. The fifth point does not enter the fit.

1. For a UI check, import the synthetic `floor-check.mp4` staged above. Open **Review tools** and choose **Calibrate a visible floor**.
2. For a physical check, record a still view of a flat, measured rectangle with four visible corner marks and a fifth centre mark measured separately. Use a level, fixed camera and a single view. Tap the four corners clockwise, starting at top left, and enter width and depth in metres. The fixture uses **3 m** width and **2 m** depth.
3. Tap the cyan centre mark. A centre residual above **5 cm** blocks the distance. Test this deliberately by tapping away from the mark, then reset and repeat.
4. Tap two independent ground points inside the rectangle. The two white marks on the synthetic input are separated by **150 cm** in the fitted rectangle. Record displayed distance and centre residual. For a real run, use a taped ground-truth distance and compare both readings. An out-of-bounds test should fail.
5. Change the camera position, lens or zoom and repeat calibration. Use ground points on the measured plane and report residuals for each setup.

[Floor geometry tests](../../apps/android/app/src/test/java/org/prakhar/field/ReviewMathTest.kt)

## Assessment register

Open **Tools → Assessment stations**. Add a pseudonym such as `ATH-14` to the local queue. Programme stations include broad jump, 6 × 10 m shuttle, 100 m, medicine-ball throw and 800 m. Training drills include squat, balance, push-ups, 10 m sprint, vertical jump, bowling-contact timing and badminton footwork. The entry form collects protocol version, venue or surface, assessor code, dated measurement method, units, status and evidence. Station rules validate these inputs before scoring. Attempts with unconfirmed status stay visible in history.

A repeatable end-to-end exercise uses 800 m. Record a confirmed 160 s time with lap splits 74 and 86, the same runner code and measured course, a timing source, and a note about the evidence. Try changing the second split to 85 with the total held at 160. Verify that saving is blocked. Correct the total to 161 and the second split to 87, and supply the correction reason. Open **Review** and check the earlier value, current value, recorded contexts and correction. Relaunch and check that the matched best uses the accepted revision. A stopwatch and an electronic timing record form different comparison groups. Create a retest target, change the baseline revision and verify that the target is flagged for review.

The register stores values and evidence as encrypted records in local SQLite. Athlete codes and record lookup columns remain in the app-private database. Compare and delete operate on that local register. The station validation tests are independent of those persistence and device checks. [Assessment protocol tests](../../apps/android/app/src/test/java/org/prakhar/field/assessment/AssessmentProtocolTest.kt)
