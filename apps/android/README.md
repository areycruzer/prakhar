# Prakhar Field for Android

This is an internal evaluation build. It runs without a browser or a server. The minimum Android version is 9 (API 28). The target and compile SDK are 34. Use an ARM64 phone for the planned hardware evaluation. An emulator can check the UI, inference on test media and unsupported-service states.

## Install a debug build

Use JDK 17 and the Android SDK with platform 34 and Build Tools 34.0.0. Point ANDROID_HOME or an untracked local.properties file at the SDK. Start in this directory.

```sh
./prepare-model.sh
./gradlew testDebugUnitTest lintDebug assembleDebug
adb devices -l
adb -s DEVICE_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
```

The build script verifies the official Lite and Full pose packages with SHA-256. A local web-model cache is optional. A fresh build downloads the models and Gradle dependencies. Both models are packaged into the resulting APK. No API keys, account, web server or laptop inference process are needed to use the normal camera or local video. The AR view depends on compatible hardware and provisioned Google Play Services for AR. See [Google's device list](https://developers.google.com/ar/devices).

## Run one review

1. Select a field preset. Badminton, Athletics, Football and Cricket share a fixed-image footwork review in this version. Choose Squat check for projected knee cycles or Samarth for upper-body visibility. Individual sport scoring rules are in the [Android plan](../../docs/ANDROID-PLAN.md).
2. Tap **Live camera** for a rear-camera preview. Put the phone on a stable support, use one consenting subject and keep the selected joints visible. Tap **Stop & review**. The last 90 analyzed frames remain available in memory. This is a rolling observation buffer. It does not create a full video recording.
3. Or tap **Import clip** and choose a local video with Android Files. Wait for sampling to finish. Up to 90 thumbnail frames within the first 15 seconds are reviewed. Portrait video stays proportional. The sample time comes from the encoded index, while a closest-frame decoder retrieves the preview. Do not use this build for timing certification.
4. Tap inside the picture for a 2D ankle zone. The radius is relative to the image. It has no physical scale. It will move with the camera. Tap a nonzero count to step through proposed entry or cycle events. **Pin pose** holds one pose in blue. Drag the scrubber for comparison in the same take. **Play** replays the sampled sequence without audio.
5. Select a usable sample and tap **Save review** to confirm the displayed summary. **History** survives restart. Tap a row to delete. Only the summary is saved. Changing input clears the buffered frames. Earlier footage cannot be reopened from History.
6. **AR court** opens a separate, optional camera owner. Read the disclosure, tap Start AR and allow the system check. Aim at a textured floor, move slowly sideways and wait for a valid plane. Place a target, move sideways and verify alignment against a real mark. Reset if tracking fails. Back returns to ordinary review. A floor anchor lasts for this session and does not transfer into the pose view.

## Important limits

A debug signature is for local evaluation. Use public test fixtures, fictional records or properly authorized demonstrations. The app has no production sign-in, athlete isolation, institutional sync, encrypted media vault or validated performance model. The merged manifest includes network permissions contributed by libraries. Camera frames and imports are processed locally in this implementation. Optional Google services have independent privacy terms. No raw test video, personal athlete record, signing key or APK belongs in the public source tree.

For exact test evidence see [Android QA](../../docs/qa/ANDROID.md). For the native APIs, upstream examples, licensing and product comparisons see [Android research](../../docs/research/ANDROID.md).
