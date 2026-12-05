# Prakhar Android 0.2 · device and implementation report

5 December 2026. Android 14 Google APIs ARM64 emulators in isolated test profiles. Local sample clips use TensorFlow.js test media and a Sports2D fixture. No athlete identities, consent forms, user media or signing keys are included in the public repository. Example metrics use fictional records. [Sources and fixture preparation](CLIP-TESTS.md)

## Implemented

| Area | Delivery |
|---|---|
| Gati Lab | Rear-camera MediaPipe Lite tracking. Consent-led CameraX recording with usable camera profile selection and recovery of finalized temporary takes. Gallery import with sequential MediaCodec decoding, decoder presentation times, pose quality gates, portrait orientation, sampled scrub and frame steps. |
| Chhaya Guru | Pin one visible pose or choose an earlier saved take. Compare original elapsed times. Compare badminton with coach-confirmed corner and return times or compare squat cycles by visible knee traces. Rotate the selected estimated 3D shape and return to its source frame. |
| Pramaan | Save derived tracks, with a separate choice to keep images and source video. Authenticated encryption for motion evidence. Reopen in History. Play the retained original with Media3 and attach it to sport and athlete records. |
| AR and calibration | ARCore owns the active camera. The CPU frame, view transform, pose sample, ray and anchor share one session. Independently measured witness check controls proposed floor entries. The standard camera keeps a separate 2D zone and four-corner calibration with an independent centre check. |
| Sixteen sports | Individual data fields, calculators, comparable settings and correction history. Includes badminton returns, athletics laps and TCX, cricket bounce map, football possessions, hockey, swimming, volleyball, gymnastics, table tennis, basketball, kabaddi, handball, wrestling, boxing, judo and archery. |
| Athlete development | Baseline and retest chart, approved measurements, goals, interventions, training exposure and competition records. Hindi and English cues with optional local text-to-speech. Samarth supports adaptive setup and tracks access requests through confirmation. |
| Assessment and officials | Five programme stations and seven additional drills. Local coverage with cohort suppression. Staff can explicitly publish reviewed ratios and goal outcomes, then retry a queued change or refresh an authorized aggregate. |

## Tests

| Check | Result |
|---|---|
| Android unit tests | 52 passed. Six suites cover sport rules and fixtures, pose math, AR geometry, assessment rules, athlete development and review math. Android lint completed with zero errors and 47 warnings, primarily localization and Android ergonomics. |
| Native sport screens | Android instrumentation rendered all 16 expected fixture results with visible source labels. The tap-driven cricket test changed 8/12 to 7/12, reopened the result after restart, showed the original call and its 65%, 51% coordinates, and restored the example with a second revision. |
| Athlete development | Offline comparison, Hindi cue text, adaptive setup, request through confirmation, local 6/10 revised to 7/10, 9/10 retest against a goal of 8, correction history, restart and profile deletion. Speech request exercised. Audible output remains unverified. |
| Field and archive | CameraX recorded the emulator's moving synthetic feed, then decoded 82 samples. Tests drove the source chooser, playback, pose pin, cycle seek, 3D rotation, encrypted save, restart, Media3 playback of the retained original, AR unavailable fallback and Assessment Day navigation. The 800 m form rejected inconsistent splits, then preserved 160 s and a corrected 161 s in revision history. The synthetic floor check measured 149.7 cm against 150 cm, with a 0.3 cm centre residual. A deliberately misplaced centre was rejected. |
| Clip matrix | Thirteen inputs. Portrait H.264, square H.264, rotation metadata, HEVC, VP9 and moving VFR decoded. Blank, geometric colour pattern and multiple-subject inputs withheld review. Audio-only, truncated and zero-byte input showed a rejection. The 65-frame squat fixture yielded 65 unique decoder samples and two complete movement proposals. |
| Service | A debug APK queued a fictional 8/12 cricket record against a disconnected localhost sandbox. Reconnecting delivered it once and retrying preserved one remote record. A reviewed fictional goal plus four seeded records produced a 5/5 authorized aggregate in the Android UI. API 35 and optional worker 5 unit tests passed. |
| Browser companion | 31 Vitest and 31 Playwright scenarios in the existing check workflow also passed. |

Use the [field QA script](../../apps/android/scripts/qa-field.py), [sport instrumentation harness](../../apps/android/scripts/sports-instrument/README.md) and [athlete UI script](../../apps/android/scripts/qa-development.py) on a disposable emulator. The [spatial and assessment procedure](ANDROID-V02-SPATIAL.md) provides fixture and handset instructions.

## Failures found and handled

- The emulator has an HD recording profile and lacks an SD profile. Requesting the lowest supported quality allowed CameraX to record. The app keeps live pose review available when the combined configuration fails.
- Setting SQLite secure deletion through a statement that expected no rows prevented the athlete database from opening. The development and assessment stores now evaluate the returned setting.
- An archived source URI used an Android storage alias. Canonicalizing the path before checking the private directory allowed Media3 to open the original. The check still confines file URIs to app-private storage.
- The first CI attempt hit Maven Central HTTP 429 on the runner. The Android check can use the Google Cloud hosted Central mirror. [Mirror documentation](https://docs.cloud.google.com/docs/buildpacks/java#google_cloud_hosted_maven_central_mirror)

## Remaining verification

Physical ARCore floor placement, drift, same-frame overlay accuracy, field timing, battery, sustained throughput, real device codec compatibility, full accessibility with intended users and voice availability need device or venue testing. Google describes a supported x86 virtual AR environment. The ARM64 test profiles exercised fallback. [ARCore emulator setup](https://developers.google.com/ar/develop/java/emulator)

Ball contacts and team decisions use human-reviewed events. Independent sport vision benchmarks and accuracy claims remain future work. The present APK scopes analysis to 90 samples in the first 15 seconds. The athlete chart uses observed baselines and retests. Adjustment for opportunity and causal coaching conclusions require longitudinal data. The Android outbox sends explicitly approved summaries and goals. Institution-issued enrollment, automatic background sync, shared roster reconciliation and production sign-in remain open. Hindi and English coach cues are implemented, and broader app localization is still pending.
