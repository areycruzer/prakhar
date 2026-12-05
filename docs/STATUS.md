# Prototype implementation status

| Area | Working in this implementation | Remaining validation or expansion |
|---|---|---|
| Native Android | [APK and setup](../apps/android/README.md), CameraX, offline Lite and Full models, sampled review, fixed 2D zones, pinned pose, history, optional ARCore activity and [emulator checks](qa/ANDROID.md) | Real phone and AR anchor tests, sustained capture, recoverable video, on-device athlete records, spatially verified events and [native sport workflows](ANDROID-PLAN.md). |
| Sixteen sports in the browser | Sport-specific events, metrics, review history, local sessions and discipline-specific interfaces | Tracking and model-assisted scoring for sports that currently use manual observations. |
| Vision and measurement | Local recording, imported video, MediaPipe Full and Lite, sampled landmarks, visible-joint angle, rep proposals, sampled replay, Mediabunny source-frame inspection and manual floor checks | Reliable frame-time comparison on real devices, performance benchmark, independent physical agreement and per-sport model validation. A local detector worker and review screen support person and ball proposals. We ran the pinned CPU checkpoint on six synthetic video frames. |
| Replay | Synthetic and captured movement tracks, constrained alignment, separate times, local track storage and estimated 3D | Sport-specific multi-view validation, richer interventions tied directly to video assets and athlete-authorized shared clips. |
| Coach and athlete | Season records, plans, manual comparison, competition entries, review queue, athlete timelines, assessment stations, structured bilingual cues | Real longitudinal pilot and a validated contextual model. |
| Department and Samarth | Fictional coverage and support views, reviewable adaptive setup, request ownership and closure | Specialist field validation and institutional permissions or integrations. |
| Local services | FastAPI, revisions, idempotent updates, aggregate authorization, SQLite, PostgreSQL and configurable cue gateway | Whole-app production identity integration, real cloud provider checks and synchronization across all sport workspaces. |
| Public showcase | Browser-local records, source-local camera and an app cache | Cross-device deployment and production operation under a participating institution. |

The feature branches and pull requests record the implemented increments. This status describes the prototype that can be run today.
