# Field workflow regression report

**5 December 2026.** Baseline [68929e7](https://github.com/areycruzer/prakhar/tree/68929e7). The follow-up run used local source with the fixes below. Production Vite build on macOS ARM64, desktop Chrome 158.0.8127.108 with Playwright, temporary browser contexts, fictional training data and isolated loopback SQLite databases. The first device check returned no attached Android hardware. [Clip and simulated camera evidence](CLIP-TESTS.md) is tracked separately.

**Final result.** Chrome for Testing 156.0.8078.4 headless passed all 31 browser tests in 35.1 s on the rebuilt application with no retries. The system Chrome results and interrupted runs below describe the earlier checks.

## What broke and what changed

| Finding | Reproduction before | Result after |
|---|---|---|
| Lost review history in two tabs | Open the fictional cricket example twice at 8/12. In the first tab mark delivery 8 outside. In the second, without refreshing, mark delivery 1 outside. Reloading showed 7/12 and just the latter change. | On Chrome, simultaneous decisions on independent deliveries persisted as **6/12 with two history entries**. Competing calls on one delivery kept the first saved outcome. The second tab retained its proposed change in memory and warned the reviewer before discarding it. |
| Stale logs in another sport | Other sport workspaces used the same whole-record overwrite path. | A stale 162 s edit could not overwrite an accepted 161 s run. Two tabs creating football sessions kept both names and the example. |
| Feedback changed languages without translating | Generate English feedback for Kabir and switch to Hindi. The English cue remained visible marked as Hindi. | The first cue disappeared on switch. Generating again returned Hindi with the original 7/12. Mocked provider and revision changes also hid incompatible text. |
| Rapid input during a save | The first asynchronous locking pass could reset the badminton editor during a second input. | Local form data now advances immediately. The saved label waits for the pending writes. The boundary test records 1.01 then 1.00 s and expects 1/1 on reload. |
| Reload while a lock was pending | A separate headless run reloaded immediately after the import tap, before the write was acknowledged. The previous TCX time reappeared. | A pending write now registers a temporary unload warning and the test waits for an explicit save receipt before reloading. A dedicated contention probe checks that a blocked write requests a warning, releases it after acknowledgment and preserves the update. Mobile OS process death can still bypass unload events. |

Web Locks serialize writes per sport record and session list across participating same-origin tabs. The current snapshot is read again before saving. Only independent cricket deliveries merge automatically. For other conflicting records, copy the proposal from the review history before explicitly reloading the saved version. The proposal is volatile. Browsers without Web Locks retain a stale snapshot check, which cannot guarantee mutual exclusion during simultaneous writes. These changes do not add a durable device-wide outbox, resolve edits to the separate season register, or reconcile multiple devices.

## Checks and observed results

- **Web.** TypeScript checking, production build and unit tests passed. The original run had 27 unit tests. A subsequent run with the studio changes had 31. The acceptance suite includes [22 field tests](../../apps/web/e2e/field.spec.ts), [six concurrency and feedback cases](../../apps/web/e2e/field-concurrency.spec.ts) and [three original navigation and offline cases](../../apps/web/e2e/prototype.spec.ts).
- **Sixteen sports.** At 360 × 800 with touch emulation, seed the app cache, go offline, create a new manual session, enter a result, amend it, reload offline, check the expected metric and two history entries, switch to the clean synthetic example and back. Every sport completed this cycle. The four dedicated workflows cover athletics, badminton, cricket and football. The other twelve use their individual event forms.
- **Timing files.** The browser rejected empty, malformed, entity-declaring, single-lap, short-distance, zero-time and wrong-sport TCX inputs without saving. A synthetic 79 + 84 s file previewed 163 s, persisted as 2:43 only after review and excluded a test marker in the XML notes from local storage.
- **Assessments and calibration.** All 12 manual stations saved offline. An inconsistent 800 m split was rejected. The corrected footwork entry and its previous version survived reload. The synthetic floor fixture withheld distance on disputed heel contact, a failed independent scale check and a cleared camera position. An invalid PNG raised a warning.
- **Athlete and coach.** Registered a fictional badminton athlete, logged 6/10, set a target of 8, retested at 9, closed the goal, rejected place 4 in a field of 3, verified a corrected competition and found both observations and the competition on the coach timeline after reload.
- **Samarth.** A future offer could not be confirmed early. Reopening after a barrier, recording a new offer, confirming use and separately verifying the repair all worked. The original 8/8 participation and 8/12 exposure remained visible when the athlete was reselected.
- **Storage faults.** A damaged JSON record triggered an explicit warning and survived attempted edits unchanged. A simulated quota exception showed a memory-only 7/12 correction. Reload restored the durable 8/12.
- **Local API.** All 35 API tests plus Ruff lint and format checks passed. In two separate browser-to-API runs, Playwright routed the client's fixed loopback URL to disposable FastAPI instances. The initial publish gave 14 of 20 goals met, then the reviewed correction changed it to 13 of 20. The timeline held revision 2. The cue went from 8/12 to 7/12, the duplicate retry added nothing and the cloud option required consent. No cloud request ran. This covers the example cohort only.
- **Laptop worker.** All five adapter tests passed. With the prepared RT-DETR R18 checkpoint and Norfair, the local worker processed two eight-frame synthetic illustrations in MP4 and WebM at threshold 0.5. Each frame returned one observation with ID 1 within its clip. Timestamps ran from 0 to 583.333 ms and 0 to 583 ms respectively. This tests decoding and the inference path on the same illustration, with no moving-subject accuracy claim.

## Phone presentation findings

The baseline loaded all 29 top-level and sport routes offline at 320 × 640, 360 × 800, 412 × 915 and 800 × 360 across two completed viewport sweeps. No document exceeded the viewport width in these checks. An earlier sweep exited partway through the 412 px pass, which was repeated with landscape in a fresh browser. A first navigation test timed out and passed on two consecutive reruns. The post-fix system Chrome run reported 29 passes and one retry after a browser process exited during the manual assessment check. That check passed on retry.

At 360 px width, 385 of 560 visible button, link, input and select boxes sampled across the main and header regions were smaller than 44 CSS px in at least one dimension. This count includes repeated controls and native fields. A full accessibility audit would also test the effective tap area, spacing, focus and alternatives. The cricket markers measured 22 × 22, menu and search controls 32 × 32, and the confirmation buttons 40 px high. The numbered delivery buttons provided a larger alternative at 47 × 46. For Android, test the real touch bounds, large text, landscape camera controls, TalkBack focus and sunlight readability. A browser resized to a phone viewport provides no physical-device performance evidence.

The browser API client uses a loopback address and the public showcase disables this sync path. On a phone, loopback points to the phone. Use explicit development transport or a configured authenticated endpoint and keep offline capture independent of a laptop.

## Repeat the automated checks

Run from the repository root after installing dependencies and preparing the web vision assets as described in the [setup guide](../../README.md).

```sh
pnpm check
pnpm test
pnpm build
pnpm --filter @prakhar/web exec playwright install chromium
pnpm test:e2e
(cd apps/api && uv run --frozen --python 3.12 python -m pytest -q)
(cd apps/api && uv run --frozen ruff check prakhar_api tests && uv run --frozen ruff format --check prakhar_api tests)
(cd apps/inference && python3 -B -m unittest -v test_worker)
```

The viewport sweep, dual-format worker runs and disposable live API runs are additional probes. The committed browser feedback test mocks API responses so routine CI cannot write to an existing local service. For live repetition, use a fresh local [demo API](../../apps/api/README.md), open Review sync, initialize once, refresh the report, correct delivery 8 in Cricket, publish the reviewed result and refresh the report again.
