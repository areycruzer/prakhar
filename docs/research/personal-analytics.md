# Measuring a training session with one phone

**Prakhar · Android research and implementation notes · 7 December 2026**

The useful question for a coach is “Which movement changed, and can I see the evidence?” Choose a drill, keep the phone fixed, watch a joint during the attempt, inspect both sides against elapsed time, then reopen a specific sample. Confirm a sport result separately. Repeat the setup on another day to see whether the change persists.

## What runs on Android

| Evidence | Available now | What it can establish |
|---|---|---|
| Rear camera | CameraX takes the newest available frame. Pose Landmarker Lite processes each accepted frame. Switch **Live joint** during a drill. The rolling review keeps the latest 360 samples. | Current projected angles, visibility, visible movement cycles or manually defined image-zone entries where supported. Processing speed varies by device. A busy phone can miss events. |
| Silent take or imported video | Pose Landmarker Full processes up to 360 distinct video timestamps within the first 60 seconds. Short clips under this cap can keep every distinct decoded presentation time. Retained evidence is optional. | Bilateral motion curves, visible sample counts, timing gaps, angle summaries and frame selection. A 60-second clip sampled at the cap averages about 6 observations/s, too coarse for frame-accurate fast contacts. |
| Reviewed sport session | All 16 sport screens use their own event definitions. My progress recomputes from the current observations, including revisions and exclusions. | An outcome, a timing, or record completeness depending on the drill. A pose by itself cannot show who retained possession or what an official awarded. |
| Personal profile | A nickname, optional goal and one or more sports. Select all to keep the full library. Edit choices later. Two general-purpose modes remain available, Squat check and Samarth. | Local, single-owner history on this installation. A display name is insufficient to claim another record. Older history and examples remain separate. |
| Repeat sessions | Filter to 7 days, 30 days or all time. Select a setup and measurement, then open a source record. A history card can select a different comparison series. | First-to-latest difference in the chosen window. Percentage changes use percentage points. A change in an angle has no universal good or bad direction. |

**How to read the coverage.** A clip can have a clear elbow and an obscured knee. The top-level seen count uses the drill’s framing check. Each line in Analytics requires its own landmarks. A value of 84% means that 84% of the sampled frames supplied that measurement. It does not indicate 84% accuracy.

## Measurement dictionary

The [Android reference](https://ai.google.dev/edge/mediapipe/solutions/vision/pose_landmarker/android) and [Pose Landmarker overview](https://ai.google.dev/edge/mediapipe/solutions/vision/pose_landmarker) describe the model inputs and outputs. The app uses the two-dimensional landmark projections. Even though world landmarks can also be stored, their inferred depth is unsuitable as a calibrated measure of travel across a court.

| Trace, measured separately on each side | Landmarks and definition | Interpretation and failure cases |
|---|---|---|
| Knee | Hip – knee – ankle | Near 180° corresponds to near alignment in the image. Oblique views and overlap can change the visible bend. |
| Hip | Shoulder – hip – knee | A trunk-to-thigh proxy. Torso rotation or a hidden hip can alter it. |
| Ankle | Knee – ankle – foot index | Shin-to-forefoot projection. Shoes, floor occlusion and short projected segments make this especially sensitive. No claim of anatomical dorsiflexion. |
| Elbow | Shoulder – elbow – wrist | Projected bend through a movement. Fast hands and motion blur can remove observations. |
| Shoulder | Hip – shoulder – elbow | Upper arm relative to the trunk in the camera plane. It requires a usable hip. |
| Upper arm tilt | Shoulder to elbow against the screen’s downward vertical | Angle magnitude from 0° to 180°. Phone roll changes the reference. Leftward and rightward tilts can share a value. |
| Forearm tilt | Elbow to wrist against that same axis | Useful when the hips are unavailable. The sign of lateral movement is lost. |

**The calculation.** Multiply normalized horizontal displacement by image width divided by height. For vectors u and v pointing from the joint to its neighbours, use atan2 of the absolute 2D cross product and the dot product, converted to degrees. A projected segment under 1% of image height is rejected. Each required landmark must be inside the frame with the smaller of presence and visibility at least 0.60. The thresholds in this prototype are engineering choices. They still require testing by sport, camera view and device.

- **14 simultaneous traces** are possible for a full-body review. Samarth uses six traces covering elbows and both segment tilts, with no lower-body requirement for these calculations. Live joint selection changes the readout. The other eligible traces remain available on replay.
- **Range and centre.** A summary needs at least five usable samples covering at least half of the window. Sort the valid angles, discard the outer floor of 10% at each end with at least one sample removed on each side, then subtract low from high. The median uses all valid angles. The span intentionally reduces sensitivity to isolated spikes. A brief real extreme may also be discarded.
- **Rate.** Use the absolute angle change between neighbours of a valid centre sample, divided by their true elapsed seconds. Require three consecutive visible observations, no adjacent gap above 500 ms and at least 40 ms across the window. Display the median if at least five qualifying windows cover half the possible centres. This describes typical projected change. A fast reversal may cancel inside the window.
- **Cycles.** A squat cycle requires a visible return after two lower samples, with a projected movement span of at least 35° between the 10th and 90th percentiles. The review count can choose the more visible knee each frame. The interval trace uses a fixed knee, and any missing observation or gap above 500 ms breaks that interval. An incomplete final bend contributes no completed return. Intervals describe tempo, not depth quality.
- **Scope and rejection.** A detected second person suppresses the report. A backwards or repeated millisecond timestamp, invalid aspect ratio or change of aspect above 1% blocks a time-series summary. Live processing can drop frames. Two overlapping people can still escape detection. Reframe to a single athlete. An unobserved interval stays empty.
- **Court or zone.** An image circle tracks apparent ankle entry after two outside and two inside observations. A camera move invalidates it. A manually marked badminton departure and return can yield elapsed time. The [ARCore hit-test guide](https://developers.google.com/ar/develop/java/hit-test/developer-guide) describes rays and surfaces. A plane hit alone cannot show when a foot made contact. Use surveyed marks and independent distance checks before reporting ground displacement.

## What a progress comparison actually matches

Link a review or a sport session using **Add to my progress**. Use a short setup tag that captures the drill variant, viewing side, camera position and equipment, such as “Squat · left · tripod A”. Save the same tag only when the setup is reproducible. If you film someone else, uncheck the personal link. A profile is a local preference, not an authenticated identity.

1. Reviews match the selected profile, movement mode, source, normalized setup tag, image orientation and aspect rounded to two decimals. The camera and imported-clip pipelines stay separate. Saves of the same open take count once, with the latest linked version shown. Importing the same file again starts another take. Dates are save times, which can differ from filming dates.
2. Sport sessions match the sport, normalized setup and available protocol fields. For example, badminton includes base and deadline. Swimming includes stroke, pool length, start and preceding rest. The 800 m uses timing method. Mixed protocol or missing setup prevents a multi-record comparison. For sports with no structured protocol fields, details such as opponent and drill difficulty depend on the setup description.
3. For time-based drills inspect the components. A 75 s first lap and a 154 s total imply a 79 s second lap and a 4 s absolute gap. Faster performance and more even pacing are different questions. Badminton exposes mean time and available corner means alongside the reviewed ratio. A ratio of 1/1 has much less evidence than 20/20.
4. The first and last comparable values determine the displayed change. No interpolation fills missing sessions. There is no automatic coach ranking, talent grade, impairment inference, clinical diagnosis or injury prediction. A qualified reviewer should examine the actual attempt and the coverage before acting.

**Privacy.** The Android app stores profile settings in private preferences and sport sessions in a local SQLite database. The review archive writes authenticated encrypted metadata, landmarks and any retained images or video using Android Keystore. A review saved without media can be reopened as a skeleton. Original imported files remain wherever the user stored them. The progress screen runs on the phone. Changing selected sports hides records from the personal view without deleting them. Use History to delete a saved movement review. Separate institutional features are outside this personal workflow.

## Research findings that changed the design

| Evidence | Finding and decision |
|---|---|
| [Camera-view study using OpenPose](https://pmc.ncbi.nlm.nih.gov/articles/PMC11819822/) and [2D frontal and sagittal study](https://pmc.ncbi.nlm.nih.gov/articles/PMC10635560/) | View choice and which side is visible affect error. Compare matched camera setups and expose each side separately. A preferred angle for one task should not be generalized to every drill or to MediaPipe. |
| [Single-camera running study](https://pmc.ncbi.nlm.nih.gov/articles/PMC9866353/) | The authors reported a cadence ICC of 0.981 for their running protocol against a reference system. This motivates a future cadence test. It supplies no accuracy figure for Prakhar, jumping, or a ball-contact event. |
| [505 change-of-direction timing study](https://pubmed.ncbi.nlm.nih.gov/34630164/) | In 62 youth basketball players, the tested phone timer’s agreement limits with gates were approximately −0.08 to +0.06 s. Stopwatch comparisons differed. Separate timing methods, retain timestamps and independently test each drill. |
| [Swimming field validation](https://pubmed.ncbi.nlm.nih.gov/39598962/) | The study used an overwater camera and a moving underwater camera. A deck-side phone cannot establish all submerged phases. Prakhar keeps confirmed wall times and a dryland review mode. |
| [OpenCap study](https://journals.plos.org/ploscompbiol/article?id=10.1371/journal.pcbi.1011462) and [source](https://github.com/opencap-org/opencap-core) | Multiple synchronized views and downstream modelling are a distinct measurement setup. Use this as a potential reference for richer kinematics. Avoid reporting single-camera force, joint load, true three-dimensional motion or precise acceleration. |
| [WheelPose paper](https://arxiv.org/abs/2404.17063) and [code](https://github.com/hilab-open-source/wheelpose) | Representation gaps affect pose detection for wheelchair users. Test Samarth with consenting athletes and specialist coaches across chair, equipment and occlusion conditions. Removing lower-body metrics alone cannot establish equivalent tracking quality. |
| [Review of reliability indices](https://pmc.ncbi.nlm.nih.gov/articles/PMC12174282/) | High correlations can coexist with consequential errors. Report bias, within-person variation and limits of agreement in the actual units. Treat differences as descriptive until repeatability is known. |

## Models, repositories and reuse decisions

Only the current MediaPipe path is packaged for these motion estimates. The alternatives below are research leads. Licensing tags apply to the cited code or card. Check the exact weights, upstream data, dependencies, redistribution conditions and notices before shipping another model.

| Candidate | How it could fit and what to test |
|---|---|
| [MediaPipe Android helper](https://github.com/google-ai-edge/mediapipe-samples/blob/main/examples/pose_landmarker/android/app/src/main/java/com/google/mediapipe/examples/poselandmarker/PoseLandmarkerHelper.kt) | Current integration uses independent IMAGE detections, up to two poses, with timestamps from CameraX or the decoder. Benchmark VIDEO or LIVE_STREAM as alternatives. Reset tracking at seeks and use a monotonically increasing clock. Compare latency, dropped observations and identity errors. |
| [Sports2D](https://github.com/davidpagnon/Sports2D) · BSD-3-Clause and [Kinovea](https://github.com/Kinovea/Kinovea) · GPL-2.0 | Run separately on the same consented clip on desktop. Reconcile landmark and angle conventions before comparing outputs. Use Kinovea annotations for independent event labels. Neither tool supplies anatomical ground truth. |
| [MoveNet Android sample](https://github.com/tensorflow/examples/blob/master/lite/examples/pose_estimation/android/README.md) | Test Lightning and Thunder as low-power alternatives behind the same timestamped sample interface. Map the 17 points explicitly. Disable the forefoot-based angle when that landmark is unavailable. |
| [MMPose](https://github.com/open-mmlab/mmpose) · Apache-2.0, [RTMPose whole body](https://github.com/open-mmlab/mmpose/blob/main/configs/wholebody_2d_keypoint/rtmpose/README.md), [Hugging Face ONNX collection](https://huggingface.co/datasets/DavidPagnon/rtmlib_models) | Evaluate offline on difficult foot, wrist and seated footage. Pin detector, keypoint schema and export together. Run an Android ONNX trial only after measuring model size, frame time, thermal limits and per-joint error. Check each weights origin separately. |
| [ViTPose Base on Hugging Face](https://huggingface.co/usyd-community/vitpose-base) · Apache-2.0 card | A top-down comparison model requiring person boxes. Use a detector, invert crop transforms and map COCO points to common joints. Compare missing-side rates on held-out athletes. It cannot replace foot indices without a new model. |
| [Qualcomm MediaPipe Pose on Hugging Face](https://huggingface.co/qualcomm/MediaPipe-Pose-Estimation) · Apache-2.0 card | Consider only for supported device runtimes. Benchmark the same frames against CPU inference and include preprocessing and memory copies in timing. Do not infer acceleration from a brand name. |
| [TAPIR / TAPNet](https://github.com/google-deepmind/tapnet) · Apache-2.0 | Seed a point on a visible court mark in an offline clip. Treat occluded output as unknown. Test drift and reacquisition before proposing any automatic tracking of a marked target. |
| [TrackNetV3](https://github.com/qaz812345/TrackNetV3) and [TTNet](https://github.com/bomlinh/TTNet-Realtime-for-Table-Tennis-Pytorch) | Specialized trajectories and event spotting can shortlist shuttle or table-tennis moments in original-rate video. Store predicted, interpolated and reviewed points separately. Never count inpainted contact as observed. Distribution rights need checking. |
| [SoccerNet game state](https://github.com/SoccerNet/sn-gamestate) · GPL-3.0, [tracking](https://github.com/SoccerNet/sn-tracking), [Roboflow soccer example](https://github.com/roboflow/sports/blob/main/examples/soccer/README.md) | For team play, a separate multi-person workflow needs calibration, identities, ball visibility and possession labels. Measure identity switches and event agreement. The single-athlete camera should continue to reject ambiguous groups. |
| [PoseC3D](https://github.com/open-mmlab/mmaction2/blob/main/configs/skeleton/posec3d/README.md) | Build a privately annotated drill-phase dataset before experimenting with sequence classification. Return intervals with abstention and a review link. Generic action labels do not certify good form. |

## Recommended validation sequence

**First, collect repeats.** Use consenting participants, consistent phone height and distance, a known movement plane, and matched repeated drills. Record model, device, frame times, viewpoint, equipment, lighting and any coverage failures. Include people whose movement or equipment differs from the development set. Hold out entire athletes and venues.

**Second, verify each outcome.** For projected angles use independent annotations with the same landmark definitions. For true three-dimensional claims use a calibrated reference system. For timing use gates or original-rate video with independent reviewers. For reviewed scores use an official sheet or independent adjudication. Report mean signed error, median and high-percentile absolute error, limits of agreement, sample size, and exclusions. Event proposals also need precision, recall, false alarms per minute and a predeclared timing tolerance.

**Third, test failure and recovery.** Deliberately include empty frames, occlusion, extra people, camera rotation, incompatible views, variable timestamps and a held static pose. Check that missing measurements stay missing and that consent, deletion, profile edits and repeated saves behave correctly. Set acceptable error with coaches before assessing results. Do not transfer a paper’s accuracy claim to a different recording pipeline.

The [16-sport measurement matrix](movement-sports.md) gives the scoring rules, evidence and validation checks for each discipline. The earlier [Android source register](ANDROID.md) and [sport project register](SPORTS.md) cover additional field workflows and licensing questions.
