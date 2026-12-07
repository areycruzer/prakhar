# Prakhar · Khel Pratibha Lab

Prakhar connects sport-specific observations with athlete development, coaching and access to training. Choose a sport to see its own measurements, event review and coaching decisions.

[Browse the sixteen sport integrations and sources](docs/research/SPORTS.md)

## Android field app

[Personal profiles and movement analytics](docs/research/personal-analytics.md) · [What to measure in each sport](docs/research/movement-sports.md)

[Build and install the native APK](apps/android/README.md) · [Read the Android product plan](docs/ANDROID-PLAN.md) · [Inspect the device and clip results](docs/qa/ANDROID.md) · [Compare mobile projects](docs/research/ANDROID.md)

The Android app includes live CameraX capture, local video review, all sixteen sport workflows, athlete development, Samarth, Assessment Day and optional ARCore with simultaneous athlete tracking. It can attach a saved motion review to a sport observation or athlete measurement. The browser remains a companion for research, replay and programme reporting. [Verification, device coverage and release limits](docs/qa/ANDROID-V02.md)

## Run the web companion locally

Use Node 24 or newer and pnpm 12.11.2.

```sh
pnpm install --frozen-lockfile
pnpm --filter @prakhar/web vision:prepare
pnpm dev
```

Open [the local web app](http://localhost:5173/). The preparation step copies the pinned MediaPipe runtime from the installed package and checks the two model files against their recorded SHA-256 digests. Run it once while connected. The camera works on localhost or through a trusted HTTPS origin. A compatible local clip also works. Use the illustration to rehearse a replay without granting camera access.

Start the API in another terminal for the live local synchronization demonstration.

```sh
cd apps/api
uv sync --frozen --python 3.12
uv run --frozen uvicorn prakhar_api.main:app --host 127.0.0.1 --port 8000
```

[API and optional PostgreSQL setup](apps/api/README.md) · [Optional model-provider configuration](apps/api/MODEL_GATEWAY.md)

## Walk through the prototype

Open **Presentation** for the eight-scene guide, or use the individual workspaces below.

1. Open **Athletics** and reveal Meera’s two lap splits. The total stays at 2:40 and her pacing gap changes from 12 to 4 seconds.
2. Open **Badminton** and step through the return-to-base trials and retest. Use **Gati Lab** to run pose inference on a local source, compare a captured reference, review timings or rotate the estimated 3D view.
3. Open **Review sync** on localhost. Initialize the fictional cricket cohort and refresh the officer snapshot. In **Cricket**, flag the selected delivery and confirm that it landed outside. The count changes from 8 of 12 to 7 of 12. Publish the review, refresh the officer snapshot and inspect the updated 13 of 20 goals met. Generate reviewed feedback from the accepted revision.
4. Open **Football** to review a controlled reception belonging to the playing unit. Choose any other sport to create a session and record discipline-specific observations.
5. Open **Samarth** for specialist-approved setup and access review. Follow Noor’s replacement session through athlete confirmation.
6. Open **Assessment day** for the five UP stations and additional drills. Open **Floor calibration** to measure a schematic or local photo using four known corners, a held-out check and manually verified ground points.

The static showcase runs with synthetic examples. Local sports records, workflow data and saved pose tracks stay in browser storage. The API integration currently publishes the fictional cricket example. Keep the demo API on loopback and use fictional records with it. See the server guide for deployment requirements and supported authorization configuration.

## Laptop tracking

The optional laptop worker creates time-stamped person and ball proposals. Import its JSON under **Tracking review**. See the [worker setup](apps/inference/README.md).

## Build and verify

```sh
pnpm check
pnpm test
pnpm build
cd apps/api
uv run --frozen python -m pytest -q
```

The production web build emits an installable app and a service worker. After the first successful load, the app and its sport screens can open offline. The browser caches a model pack when its files are requested successfully. Browser storage and media support vary by device.

Verified browser flows use fictional sports observations and simulated camera input. See [implementation status](docs/STATUS.md) for the scope of the current build.
