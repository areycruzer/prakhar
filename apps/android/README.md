# Prakhar Field for Android

Prakhar runs natively on Android 9 and newer. On the home screen, choose **Start session** for Gati Lab or **Import clip** for a local video. Shortcuts also open AR court, Squat check, Samarth, History and Assessments. The Sports library contains sixteen separate event workflows. Athletes opens Pragati Darpan, Samarth and local programme coverage.

[Delivery and test report](../../docs/qa/ANDROID-V02.md) · [Spatial and assessment checks](../../docs/qa/ANDROID-V02-SPATIAL.md) · [Product plan](../../docs/ANDROID-PLAN.md)

## Personal training

Set up a local nickname, an optional goal, and one or more sports. **Select all** enables the full library. **Edit profile** changes the selection without erasing saved work. The independent coach roster stays available in Athletes.

Use **Live joint** to switch the bilateral readout. Stop capture or import a clip, then select **Analytics** to check a joint, review coverage, and scrub to a frame. **Save review → Add to my progress** links the review to the profile. Enter a consistent setup tag to compare attempts. A new sport session can also be linked through **Add to my progress**. Uncheck this when reviewing another athlete.

Open **My progress** to change the time window, setup or metric and reopen the original evidence. Camera and clip series stay separate. Unassigned legacy records and examples never become personal by matching a name. See the [measurement guide](../../docs/research/personal-analytics.md) and [16-sport matrix](../../docs/research/movement-sports.md) for formulas, research and limitations.

## Build and install

Use JDK 17 and an Android SDK with Platform 34 and Build Tools 34.0.0. Set ANDROID_HOME or create a local.properties file with the SDK path. Run inside this directory.

```sh
./prepare-model.sh
./gradlew testDebugUnitTest lintDebug assembleDebug
adb devices -l
adb -s DEVICE_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
```

The Lite and Full pose packages are verified with SHA-256 and included in the APK. Gati Lab, sport records, progress, local cues and assessment forms can open offline from a fresh install. The AR view uses provisioned Google Play Services for AR on a [supported device](https://developers.google.com/ar/devices). The debug build is for evaluation.

## Camera, analysis and replay

1. In Gati Lab, choose a movement review. The setup checkboxes are optional reminders. The step indicator follows capture, review and saving. Start a camera session or use **Import clip** to choose a local video. CameraX live inference uses Lite. Gallery analysis uses Full and reads actual decoder-reported times. Up to 360 samples are analysed from the first 60 seconds. The live buffer retains the latest 360 samples.
2. Tap **Record video** on a supported camera configuration. A consent prompt precedes capture. A silent recording lasts up to 60 seconds and opens for analysis. If the capture finalized before an interruption, **Tools → Recover previous camera take** reopens the available temporary file.
3. Tap inside the image to mark a fixed 2D zone. Review an entry proposal, or select a supported movement check. In badminton, choose **Tools** to mark the corner and a confirmed return. A controlled floor plan can be calibrated using four measured corners and an independent centre check.
4. Pin a pose or choose a saved comparable session under **Tools**. The comparison shows both original times. For badminton, mark corner and base on both clips to compare the confirmed phase. Squat comparison uses the knee trace. Open the estimated 3D pose at any suitable frame and drag it or tap **Rotate**.
5. Use **Save review** to store landmarks and the selected frame index. Keeping sampled images or the original video is optional. Reopen in **History**. A retained original opens in Media3, and sport and athlete evidence can reference the saved review. App-private archives use authenticated encryption via Android Keystore. If an archived original is played, it is temporarily decrypted in app-private cache and cleaned when playback closes.

## Spatial and sport workflows

- **AR court.** Scan a textured floor, place a base, then verify a separately measured 50 cm witness on the same surface. One ARCore session owns the camera and the coordinate transform for the MediaPipe skeleton and floor anchor. The app withholds new proposals when the surface, athlete or camera observation becomes unreliable. Confirmed review can open badminton with a proposed evidence note. Review an actual completed drill before accepting its time. Physical alignment remains to be measured.
- **Sports.** Open an explicitly fictional example or create a local session. Choose the observation, evidence source and comparable settings. A correction saves the reason and earlier version together with the replacement. Sport-specific scoring uses reviewed observations. View open calls and their denominators. Athletics also accepts compatible TCX data.
- **Athletes.** Create a local profile, choose how evidence may be retained, compare training readings and retests, set a goal, and track intervention, attendance or competition. A saved motion estimate can prefill a measurement for explicit review. Samarth records an adaptive setup and the access request through athlete confirmation. English and Hindi cues are visible even when no local voice is available.
- **Assessment day.** Choose **Tools → Assessment stations**. Use the registered athlete code and measured conditions. The five programme stations and seven training drills enforce their own fields and rules. Review or correct a station attempt and set a retest.
- **Institution sync.** An approved ratio or goal can enter the local outbox from the sport session. Choose an authorized athlete ID and HTTPS origin with an appropriate staff token. Retry is explicit and preserves its mutation ID. If a conflicting remote revision exists, the app keeps the proposal. A separate officer token can refresh authorized aggregates. For development only, `adb reverse` can connect the debug app to a loopback FastAPI sandbox using the fictional session. The scope is reviewed summaries and goal outcomes.

The APK still needs physical phone testing for AR tracking, capture latency, thermal behavior and battery. Archive, sport ledgers and development are local stores, and institution sync has no production sign-in or automatic background delivery. The report documents trial scope and unverified features.
