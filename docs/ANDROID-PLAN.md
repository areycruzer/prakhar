# Prakhar Field · the Android product plan

**Decision · 5 December 2026.** The primary deliverable is an installed Android app a coach can open on court with the network off. The first screen is a camera workspace. A browser is optional for institutional reporting. Phone acceptance requires a named physical device, a saved session and a reproducible live demonstration. A public URL, a browser viewport and an emulator each prove different things.

The previous build invested in the academy dashboard first. It made sport records easy to browse, but it left capture, sensor tracking and proof on a real phone unresolved. This document replaces that delivery order. Keep the working web ledgers, tests, source research, API and laptop worker. Port the coaching decisions to Android and retire duplicate logic only once the two implementations pass the same fixtures.

[Build the APK](../apps/android/README.md) · [Device and import evidence](qa/ANDROID.md) · [Android projects and licensing](research/ANDROID.md) · [16 sport sources](research/SPORTS.md) · [Browser clips](qa/CLIP-TESTS.md) · [Existing workflows](qa/REGRESSION.md)

The descriptions of the prototype below capture the starting point of the Android plan. The latest APK implements more of these stages. See the [0.2 implementation and test results](qa/ANDROID-V02.md) for what is ready and what still needs field validation.

## What should feel special on a phone

A coach puts a phone beside a badminton court. Asha steps out and recovers. The coach taps one late return, sees the exact ankle and the elapsed clock, moves the proposed return to the next frame, and hears the revised Hindi cue. Asha watches her first attempt beside the latest one. The coach saves the target for the next session. The complete story works with a single phone in airplane mode. A second screen can mirror it.

Start the next demo with a judge choosing where the recovery target belongs. Let the judge challenge a call. That makes the connection between the athlete, the evidence and the decision visible. A moving skeleton alone cannot answer that question.

### Two things to demonstrate separately today

* **Camera and local clips.** The native prototype opens CameraX or an Android document URI. It estimates poses on the handset, can draw a fixed circular region over a stationary image, and shows a sampled replay, pinned pose and local observation history. It has four footwork review presets, a squat cycle estimate and Samarth upper-body visibility review. The four presets share a 2D ankle-entry calculation. They do not yet calculate four different competitive results.
* **Court setup.** A separate optional ARCore activity checks service availability, looks for a tracked horizontal surface and can create a session-local anchor. It includes tracking-loss and reset states. The target in this view currently has no connection to pose scoring. Demonstrate placement and drift only after a physical-device check. The fixed target in the normal camera view is a separate feature.

Neither workflow needs a hosted results page. There are no real athlete profiles, approved measurements or official sports classifications in the APK. Use fictional records and consented footage. Current experimental limits and observed failures are in the [QA report](qa/ANDROID.md).

## The interaction model to ship

| Phone surface | What the coach does | What must remain visible |
|---|---|---|
| Field | Choose athlete, squad or anonymous trial, select sport and drill, then open live camera or a clip | Source, consent scope, available storage, camera readiness and offline state |
| Setup | Select the intended body region and view. Tap a fixed target, calibrate a known floor, or use AR court placement | Which coordinate system is active, last independent check, and a reset action |
| Capture | Use a countdown, a remote button or an on-screen marker. Review short takes without leaving the camera | Athlete in frame, tracking availability, recording status, latency warning, stop and discard |
| Replay | Scrub a frame strip, step one frame, pin a pose, toggle skeleton and original, then compare a prior take | Original timestamp for each clip, missed samples, proposed event and confidence explanation |
| Review | Accept, correct or leave unresolved. A changed event recomputes the relevant set only | Original value, revised value, reason, denominator and affected goal |
| Progress | Inspect comparable sessions, hear a bilingual cue, assign a drill and set a retest | Baseline, conditions, exposure, missing opportunities, follow-up owner and date |
| Squad | Review athlete and team records, accessible setups and resource requests | Pending reviews, last sync and local-only state. No camera footage in a district summary |

Use a graphite camera surface, lime athlete, cyan reference, amber uncertainty and labeled markers. Put every essential control within a 48 dp touch area. Keep the athlete unobstructed. Haptics mark start and stop. Include contrast, large type, Hindi text expansion, captions, TalkBack labels, vibration-off, left-handed controls and a seated framing guide. Support landscape for a full court and portrait for a single athlete. Current build is portrait only. Mirror the device for judges with Android screen casting or USB. A laptop may display the feed without performing the analysis.

## How to make the target stay put

| Environment | Correct technique | What may be measured |
|---|---|---|
| Ordinary fixed phone, unknown scale | CameraX and a normalized image target. Use the same letterbox transform for pixels, joints and taps. Watch static background landmarks for displacement. | Entry proposals at observed frame times. An ankle projection is not proof of ground contact. |
| Fixed court, known dimensions | Identify four non-collinear floor marks or ArUco IDs, correct lens distortion, fit a homography and check an independent fifth mark. Recheck on any lens, crop, stabilization or tripod change. | Ground points in physical units after the independent check. Keep the manual tape or event time alongside the estimate. |
| Supported phone moving around a small drill | Let ARCore own the camera. Scan in motion, hit-test a tracked upward-facing surface, check polygon containment and place a local anchor. Render the ring in the anchor frame. Hide uncertain geometry immediately on tracking loss. | A world-locked cue. Quantitative scoring waits for separate validation against marked ground and time. Depth is an optional additional signal. |
| Ordinary imported video | Read orientation, sample times and source pixels. Verify the view manually. Use visible court marks for planar calibration when available. | Image-space timing and movement review, with calibrated floor measurements only when independent checks pass. |
| Previously recorded AR session | Use an authorized ARCore recording with its camera and sensor tracks. Detect missing data and interrupted playback. | Replay tracked context with explicit uncertainty. A gallery MP4 alone cannot recover the original phone sensors. |

Use separate camera owners. For integrated world-space coaching, obtain CPU camera images directly from the active ARCore frame, associate the same timestamp and intrinsics with MediaPipe results, transform image coordinates through the display mapping, and intersect the selected ground-contact ray with the verified plane in anchor coordinates. Reject stale frames, steep or near-parallel rays, lost tracking, ambiguous feet and excessive error. Never copy normalized screen coordinates between camera sessions. A previously placed ring cannot silently carry over when CameraX resumes. Keep cloud anchors and geospatial mode off.

References include [AR Optional](https://developers.google.com/ar/develop/java/enable-arcore), [ARCore camera sharing](https://developers.google.com/ar/develop/java/camera-sharing), [recorded sensor tracks](https://developers.google.com/ar/develop/java/recording-and-playback/developer-guide), [Depth support](https://developers.google.com/ar/develop/java/depth/developer-guide) and the [pinned reuse audit](research/ANDROID.md). ARCore tracks the environment. MediaPipe estimates the person. A coach decides whether an event counts.

## Engineering order and release gates

### A · Android capture and local proof

The current Kotlin build uses native Views, Canvas, CameraX, MediaPipe Lite for live input and Full for gallery imports, MediaExtractor for the sample index, MediaMetadataRetriever for scaled frame requests and OpenGL ES for the optional AR view. Both models are verified at build time. MediaPipe IMAGE mode makes each inference independent of earlier clips. Keep it as a baseline while benchmarking VIDEO and LIVE_STREAM, CPU and GPU on actual phones. Always close image proxies. Measure analysis rate separately from display rate.

Next, separate the smooth CameraX preview from the inference stream. Introduce a lifecycle-aware capture state holder, foreground recording indicator and CameraX VideoCapture. Preserve a recoverable draft if permission is revoked, storage fills or another app interrupts. Carry clip identity and actual source presentation times through every operation. Use MediaCodec output timestamps and Media3 for playback. The current 90-sample thumbnail review cannot establish exact frame contact. Add start/end trim, full take handling, backward seeking, frame stepping, speed and an explicit save-or-delete decision. Preserve original footage only with permission.

**Exit test.** Install from a clean signed internal build. Run offline on at least a modest non-AR handset and a supported AR phone. Grant and decline camera access, import via Files, stop live recording, interrupt and restore, play, save, restart, delete and verify no unexpected upload. Attach the original evidence ledger and device details.

### B · One complete drill before adding more automation

Use badminton return-to-base. Mark base and corner. Use explicit feed, corner contact and return events with source timestamps. The state sequence is ready, outward, corner confirmed, returning, base confirmed or unresolved. Require stable transitions, debounce, retain gaps and allow manual marking of each event. A late return needs a coach-defined deadline. The denominator covers eligible feeds, with incomplete and disputed ones visible. The current single target counter has no corner or deadline.

Have two independent reviewers label the same consented trials before tuning. Reserve different athletes and venues for evaluation. Measure event precision, recall, absolute timing error, missingness, disagreement, manual edits and time saved. Do not tune acceptance on the demonstration clip. For a floor test, compare residuals at independent known points before and after a pan and a long hold. Set acceptable error with the coach before testing.

**Exit test.** A live return can be challenged, corrected and reopened offline. A dropped frame produces a visible uncertainty state. Moving the camera suspends fixed-camera scoring. The AR version independently survives a deliberate loss and recovery or requests a new scan.

### C · Chhaya Guru, Motion Twin and Pragati Darpan

Build two independent time rulers. Use the accepted outer contact and return events as anchors for constrained DTW inside each phase. Preserve raw time. Match only equivalent sport, viewpoint, equipment and functional setup. Normalize subject scale and position separately for each source while retaining the original transforms. Ghost opacity and line style distinguish reference from athlete. A pinned single pose in the APK is the first step. Extend to two recordings, joint masks, trails, phase navigation and blind coach review.

The estimated 3D viewer should rotate a selected pose and return to the underlying frame on tap. Hip-relative pose coordinates do not establish absolute position on a court. Use a visual estimate label. Save interventions, exposure and conditions, then compare baseline, latest and the next retest. Keep the coach-approved drill version. Maintain competition records separately from practice. Avoid forecasts or coach rankings on synthetic data.

**Exit test.** The same movement performed more slowly aligns by phase while both original durations remain unchanged. A mismatched setup blocks comparison. A coach can reopen a corrected result, see why a previous personal best changed and assign a retest.

### D · The sixteen disciplines

The browser has sixteen editable workspaces. Its data fixtures and rules are the porting references. The phone has four shared field presets today. Each row below defines the distinct native workflow still required. Start with the first four, then add the remaining twelve in parallel with evidence review. Manual, imported and automated sources stay labeled.

| Sport | Evidence to collect on Android | Decision and regression check |
|---|---|---|
| Badminton | Feed, corner, return, base target and deadline | Recheck one late feed. Keep first set, retest and subsequent set distinct. |
| Athletics | Trackside lap button, timing import, manual elapsed values | Show 74 + 86 and 78 + 82 both equal 160 seconds. Lap gap drops from 12 to 4. |
| Cricket | Reviewed first-bounce frame, zone polygon and uncertainty | An overturned hit moves 8/12 to 7/12. A pose alone cannot certify a bounce. |
| Football | Wide clip, unit, forward pass, line and reception | Require controlled reception for the same possession. Keep the result with the unit. |
| Hockey | Circle entry sector, possession and control | Reassign a possession and flag the broken reception link. |
| Swimming | Pool length, wall-touch marks, stroke, start and rest | Show matched length splits. Suppress unmatched comparisons and underwater pose claims. |
| Volleyball | Rotation, reception and setting-area outcome | Reassign a reception to exactly one rotation. |
| Gymnastics | Routine segment, planned hold, interruption and coach mark | Recalculate transitions without treating a planned hold as a delay. |
| Table tennis | Intended and reviewed placement, uncertain contact | Open the relevant rally and keep unobserved landings unresolved. |
| Basketball | Miss, lineup and next controlled possession | Count one rebound per opportunity. Changing the lineup updates the correct group. |
| Kabaddi | Period, raid ID, elapsed mark and official scoring entry | Reconcile period totals and retain amendments. |
| Handball | Regain, elapsed transition, attempt result or lost possession | Show time and outcome separately. Preserve unsuccessful transitions. |
| Wrestling | Period totals and official amendments | Review changes against the published result. |
| Boxing | Planned and completed supervised round durations, scheduled rest | Keep scheduled rest separate from missed attendance. |
| Judo | Official match and penalty records | Preserve original records and subsequent corrections. |
| Archery | Meet, published results and attendance | Reconcile season coverage with official records. |

Gati Lab also keeps the five proposed assessment stations for standing broad jump, shuttle, 100 m, medicine-ball throw and 800 m. Extra drills include balance, squats, push-ups, short sprint, vertical jump, badminton and cricket. Every station has a versioned protocol, equipment, attempt order, view, manual reference, missing-data rules and reviewer. Validate each numerical claim independently. One floor distance cannot validate other sports.

### E · Samarth, coaching and operations

* **Samarth.** Let the athlete and specialist choose the seated or adaptive setup, relevant joints, assistive equipment and an appropriate comparison. Add seated arm review and wheelchair push events after specialist validation. Track requested access, ownership, rescheduling, delivery and athlete confirmation separately. A blocked session never becomes a poor performance. No automatic disability classification.
* **Pramaan.** Write a review event with event ID, parent revision, author, protocol, evidence pointer, observed value, proposed value, decision, reason and time. Keep reversals auditable. A stale write opens a choice. A second independent edit must survive. Recompute dependent summaries in one Room transaction.
* **Guru Sahyog.** Show opportunity, delivered sessions, comparable baselines, follow-up, missingness and resources. A mixed-effects study waits for matched longitudinal data, expert review and uncertainty reporting. No attribution of causal coach effectiveness or automated punitive decision.
* **Language.** Ship Hindi and English resources, locally reviewed drills, metric-bound numbers and local Android speech with a text fallback. Start with templates. Optional retrieval may select approved content and must never alter a score. Ask for microphone access only if voice marking is enabled. Keep all core controls usable silently.
* **Storage and sync.** Move summaries to Room with versioned migrations, app-private media, Keystore-managed keys, retention and deletion. Record guardian or participant authority separately for capture, personal review, sharing and research. Keep athlete identifiers out of logs and backups. A durable outbox with WorkManager retries publishes authorized events to the existing FastAPI service. Use idempotency IDs and compare revisions. Preserve HTTP 409 conflicts. Enable signed identity, roster assignments, key rotation and deletion tests before institutional use.
* **Officials.** Only approved aggregates cross into the companion dashboard. Include cohort denominator, missingness, last successful sync, pending corrections and access tickets. Suppress small groups. A synthetic cricket example may show 14/20 becoming 13/20 after sync. Today that example lives in the browser and local API only. Keep athlete video and opt-in laptop tracking off the critical path.

**Exit test.** Save a corrected record offline, close the app, reopen, sync twice, challenge a stale edit from another device and verify an authorized aggregate once. Demonstrate revoked access, deletion, role separation and recovery. Compare app outputs with existing sport fixtures.

## Live demonstration to build towards

| Time | What the judge sees on the mirrored Android screen | Recovery |
|---|---|---|
| 0:00–0:20 | Show installed app and airplane mode. Choose badminton. Ask a judge to choose a base location. | Open the Android file picker if the venue lacks safe space. |
| 0:20–0:50 | On a rehearsed supported phone, place the AR ring and move sideways to demonstrate stability. Deliberately obscure tracking. | Show the explicit unavailable state. Switch to fixed framing and mark a fresh target. Never imply the anchor transferred. |
| 0:50–1:35 | A consenting demonstrator performs a return. Review visible joints, event clock and evidence. Tap a disputed return and correct it. | Import a consented local take with its source badge visible. |
| 1:35–2:05 | Pin the athlete’s earlier stance, open the aligned replay and toggle real time. Hear the measured Hindi cue. | Show the local text if the voice pack is absent. |
| 2:05–2:50 | Equal 800 m totals reveal different pacing. Switch to a cricket bounce and correct 8/12 to 7/12. | Use explicitly marked fictional exercise records. |
| 2:50–3:25 | A football reception belongs to the unit. Samarth switches the relevant joint set and opens an access follow-up. | Use a specialist-approved clip or clearly identified illustration. |
| 3:25–4:00 | Save a retest, close and reopen offline. Show the queued correction, then optionally synchronize a consented aggregate. | The main demo ends on the phone. Leave a failed sync visibly queued. |

**What to show with this APK now.** Begin with the camera or a local clip. Mark a fixed target, pin a visible pose and move the scrubber. Tap an available count to inspect the sampled return, save a summary and reopen History. Show AR availability as a second independent screen. Skip any unimplemented scene in the table. An administrator page cannot substitute for a missed field test.

## Acceptance record

For each release retain the source commit, APK digest, handset and Android version, lens, actual preview and analysis dimensions, compute delegate, model digest, sensor availability, storage, light and view. Test fresh installation and an airplane-mode restart. Include a 15-minute run, interruption and recovery, low battery and thermal behavior, sustained preview and inference rates, p50/p95 latency, lost frames, battery change and peak memory. Publish distributions with the number of trials and devices. A proposed interaction target is a responsive preview with p95 overlay delay below 250 ms on the chosen demo phone. Treat this as a target until measured.

Test accessibility with the intended users. Test negative controls with an empty court, two people crossing, an unseen foot, camera movement, cropped clips and a failed floor check. Require no scored result on the negative-control set before public demonstration. Keep a signed internal build and approved offline examples. Store permissions, raw clips and device diagnostics outside the public repository.
