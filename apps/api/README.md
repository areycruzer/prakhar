# Prakhar API

This is a local FastAPI service for fictional sports records. It starts empty. It accepts batches of reviewed changes, keeps previous revisions, separates individual and team histories, and restricts reporting by role. No model, remote identity service or paid account is needed for the demo.

**Use synthetic data only.** Demo roles are client-selectable. Anyone who can reach this service can impersonate a demo user. Keep the listener on loopback. SQLite files and PostgreSQL volumes contain plaintext observations.

## Start with SQLite

From the repository root, use Python 3.12 and uv.

```sh
cd apps/api
uv sync --frozen --python 3.12
uv run --frozen uvicorn prakhar_api.main:app --host 127.0.0.1 --port 8000 --no-access-log
```

Open [health](http://127.0.0.1:8000/health) and [interactive API documentation](http://127.0.0.1:8000/docs). The process creates `prakhar.db` in its working directory. Set `DATABASE_URL=sqlite:////absolute/path/to/demo.db` to choose another location. Demo CORS accepts localhost and 127.0.0.1 origins. Browser clients should send JSON with a content length. The request limit is 4 MiB, with at most 50 changes and 64 KiB of JSON per payload.

## Start with PostgreSQL

Run these commands from the repository root instead of starting the host API.

```sh
docker compose -f infrastructure/compose.yaml up --build --wait
curl -fsS http://127.0.0.1:8000/health
docker compose -f infrastructure/compose.yaml down
```

Only the API publishes a port. PostgreSQL 16 keeps data in a named volume across restarts. Use `PRAKHAR_API_PORT` for an alternate loopback port. The Compose defaults are local demo credentials. If overriding `PRAKHAR_DB_PASSWORD`, use URL-safe characters because the value enters a connection URL.

For an optional local Keycloak sandbox, run `docker compose -f infrastructure/compose.yaml --profile identity up --build -d`. The [admin console](http://127.0.0.1:8081/admin/) uses `local-admin` and the value of `PRAKHAR_KC_PASSWORD`, defaulting to `local-admin-demo-only`. The imported realm defines four roles and a PKCE browser client with audience `prakhar-api`. It has no users or signed assignment mappings. Starting it alone leaves the API in demo mode. Its identity state is disposable. Stop it with the same profile and `down`.

## Write, correct and pull

Use the same mutation ID when retrying the same operation. A new edit requires a new mutation ID and the last accepted revision. Each payload is a complete replacement. This example sends an initial cricket observation and a correction together.

```sh
curl -fsS http://127.0.0.1:8000/v1/sync -H 'Content-Type: application/json' -d '{
  "mutations": [
    {"mutation_id":"phone-a-1","record_id":"drill-001","kind":"record","base_revision":0,
     "payload":{"athlete_id":"player-01","sport":"cricket","hits":8,"attempts":12,"reviewed":true}},
    {"mutation_id":"phone-a-2","record_id":"drill-001","kind":"record","base_revision":1,
     "payload":{"athlete_id":"player-01","sport":"cricket","hits":7,"attempts":12,"reviewed":true,"reason":"One target-zone tag corrected"}}
  ]
}'
curl -fsS 'http://127.0.0.1:8000/v1/sync?after=0&limit=100'
curl -fsS http://127.0.0.1:8000/v1/timeline/player-01
```

- A push returns `results` in request order. Each result has `status`, `mutation_id`, `kind`, `record_id`, `revision` and `cursor`. An exact retry of an accepted change returns `duplicate` and the original receipt. Reusing the ID for a different actor or change rejects the batch with HTTP 409.
- A stale base revision yields `conflict` with the server head observed at that point. Other valid items can commit. Replaying that conflict gives its original receipt. Pull the latest evidence, keep the local proposal, let a reviewer resolve it, then submit a fresh ID at the correct base. Invalid state transitions, authorization errors and malformed requests roll back the entire batch.
- A pull returns `changes`, `cursor` and `has_more`. Save the returned cursor only after applying the page locally. Never move the pull cursor forward from a push receipt. Keep a separate cursor per organization, identity and grant set. Start again at zero when assignments change and remove revoked local data. An empty page preserves its input cursor.
- SQLite uses `BEGIN IMMEDIATE`. PostgreSQL holds a transaction-scoped advisory lock per organization. The revision and receipt commit together. Cursor allocation under the same lock prevents late commits from falling behind a successful pull. This design prioritizes ordering over peak write throughput.

## What each view reads

Every mutation needs a stable `athlete_id` and `sport`. For a team drill, use a stable unit ID in the subject field with an explicitly scoped coach grant. Keep dated membership in the observation. Treat unit IDs as separate from individual identities. Subject and sport stay fixed across revisions. Optional `occurred_at` accepts an ISO date or timestamp with an explicit offset.

| Kind | Current view | Meaning |
|---|---|---|
| `record` | `GET /v1/records` | Attempts, counts, protocol identifiers and review status |
| `goal` | `GET /v1/goals` | A personal or unit objective and its accepted outcome |
| `competition` | `GET /v1/competitions` | Event, result and verification evidence |
| `training` | `GET /v1/training` | Exposure and optional planned, accessible and attended counts |
| `access_request` | `GET /v1/access-requests` | Service delivery and confirmation |

Lists return `items`, `cursor` and `has_more` with optional `athlete_id`, `after` and `limit` parameters. The timeline returns current items sorted by occurrence time, falling back to server acceptance time. Use sync history to inspect superseded revisions. The API validates the envelope and selected counts. Each sport still owns its scoring rules. Saving an observation does not infer or rewrite a goal. Send the corresponding goal revision explicitly.

### Access requests

The sequence is `reported → assigned → scheduled → delivered → confirmed`. A coach or athlete reports the problem. A coach or facility user supplies `owner_id` when assigning and `appointment` when scheduling and delivering. Only the athlete can confirm the unchanged service. A missed scheduled or delivered appointment can return to `reported` with a reason. Preserve the original counts, category and occurrence date. Use operational codes and keep medical details outside the service.

### Permissions and reporting

The default demo actor is a coach in organization `demo`. Switch with the headers `X-Demo-Role`, `X-Demo-Actor`, `X-Demo-Org` and `X-Demo-Athlete`. The athlete role sees its own subject. The facility role sees access requests. The officer role sees only `GET /v1/aggregate`. Coaches can read and update records within their assignment. Demo coach and facility assignments cover their demo organization.

Only goals containing `sport`, `metric`, `protocol`, monthly `period` such as `2026-06` and boolean `met` contribute resolved outcomes. The most recently accepted goal for each subject and definition wins. Leave `met` absent for unresolved goals. Groups with fewer than five resolved subjects are omitted. The route has no individual filters or raw notes. A minimum group size alone cannot prevent disclosure through repeated comparisons over time.

### Coach feedback

`POST /v1/coach-text` accepts an existing `record_id`, current `revision`, language `en` or `hi`, and cue `review` or `retest`. Only the current revision with `reviewed: true` is eligible. The default template renders reviewed measurements and an approved phrase for human review. A coach can optionally request a local or cloud model to choose between two approved cues. Both providers default to disabled. Each cloud request also requires explicit opt-in. See [model gateway configuration and limits](MODEL_GATEWAY.md) for server settings, supported fields and failure handling.

## Production authentication boundary

The bundled Compose file is exclusively for a local demo. A separately configured service with `PRAKHAR_MODE=production` fails startup unless it has all of the following.

- `DATABASE_URL` beginning with `postgresql+psycopg://`. Initialize a fresh database once with a schema-owner account using `uv run --frozen python -m prakhar_api.init_db`. Give the runtime account only schema usage and SELECT and INSERT on `revisions` and `receipts`.
- `PRAKHAR_ISSUER` with the exact HTTPS issuer URL, `PRAKHAR_AUDIENCE`, `PRAKHAR_PUBLIC_KEY_FILE` pointing to a PEM RSA verification key of at least 2048 bits, and comma-separated exact HTTPS `PRAKHAR_ORIGINS`.
- An identity provider issuing short-lived RS256 bearer tokens with signed `iss`, `aud`, `exp`, `iat`, `sub`, `org_id` and `prakhar_role`. A coach or facility user needs a signed non-empty `athlete_ids` array, with up to 500 grants. An athlete needs `athlete_id`. Provision these values from trusted administrative assignments. Signing-key rotation requires replacing the mounted public key and restarting the service.

Production mode ignores demo headers. Authorization is enforced in the application. Before using real records, add independent database row policies, migration and backup procedures, explicit retention and erasure handling, encrypted storage, short-lived grant revocation, structured consent, review of aggregate disclosure risks and an authenticated TLS gateway with limits. This foundation does not implement those operational controls.

## Verify

Run from `apps/api`. SQLite tests use temporary files. To repeat the suite on PostgreSQL, provide `PRAKHAR_TEST_DATABASE` pointing to a disposable database named `prakhar_test`. Tests create tables and write randomly scoped synthetic organizations.

```sh
uv run --frozen python -m pytest -q
uv run --frozen ruff check prakhar_api tests
uv run --frozen ruff format --check prakhar_api tests
```
