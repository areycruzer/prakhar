# Personal analytics verification

7 December 2026 · native Android 14 emulator · arm64 · isolated test data

The debug APK was built for evaluation and tested on an isolated Android 14 emulator. **64 JVM tests passed** with no failures or skips. Android lint reported zero errors and 56 warnings. The tests cover software behavior. They do not establish measurement accuracy on a physical phone.

- **Clean clip.** The 13-second [TensorFlow squat fixture](https://github.com/tensorflow/tfjs-models/tree/c731b9ebbd6f4c9e8bf99b0df76bbdbf9c25b07f/pose-detection/test_data) yielded 65/65 usable samples, all 14 traces and two complete cycle proposals. The chart ends at the last sample, 12.8 seconds.
- **Interrupted clip.** The same clip was repeated and obscured from 4 through 8 seconds. The 26-second clip yielded 109/130 usable samples, 84% coverage for each knee and an empty interval in both traces. These two related fixtures are the illustrative matched records in the screenshots. They do not represent two independent training days.
- **Blank and multi-person clips.** The blank clip yielded 0 usable samples out of 45. The two-person clip had 11 multi-person detections in 30 samples. Both blocked saving. The second also suppressed analytics.
- **Profile and history.** First launch, one sport, all 16, editing, persistence, hidden history, a matched trend, reopening evidence and a 4-second 800 m lap gap were exercised. The v1 database upgrade retained existing rows and left prior ownership unset.
- **Limits.** No field validation, physical-phone performance benchmark or ARCore hardware trial was performed for this revision. The companion is an interactive simulation with example records.

## Reproduce

Build with the [Android instructions](../../apps/android/README.md). Run the JVM suite with `./gradlew testDebugUnitTest`. Use [the fixture preparation script](prepare-clip-fixtures.sh) with an empty temporary directory. For the deliberate visibility gap, run the following within the fixture directory.

```sh
ffmpeg -stream_loop 1 -i pose_squats.mp4 -vf "drawbox=enable='between(t,4,8)':x=0:y=0:w=iw:h=ih:color=black:t=fill" -an -c:v libx264 -crf 18 -pix_fmt yuv420p interrupted.mp4
```

1. Create a local profile with only Badminton enabled. Open My progress and check the empty state. Import each clip, open Analytics, inspect the knee trace, scrub and return to the source frame. Save with personal linking checked and the same test setup tag. These are software fixtures. Choose the actual matching drill in field use.
2. Relaunch the app. Inspect the two records within a single series. Open either review and verify that the original sampled timestamps and missing observations survive without retaining the video. A source without saved images should show the skeleton only.
3. Edit the profile. Select all, save, confirm 16 sports, then select only Athletics. Check that the lab chooser contains Athletics, Squat check and Samarth. The two prior sport reviews should disappear from personal progress until Badminton is selected again.
4. Enter a personal 800 m session with a 75 s first lap and 154 s finish. Check that the reviewed session and the linked result both show a 4 s lap gap. Reopen the session from My progress. Restore all sports and verify that the previous reviews return.
5. Import the blank and two-person clips. Confirm the quality messages and disabled save action. Separately, test each joint during live capture on an actual phone, with a consenting athlete and a reference measurement, before making coaching claims.
