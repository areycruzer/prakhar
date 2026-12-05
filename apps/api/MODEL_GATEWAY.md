# Optional coaching model gateway

The API works without a model. Its default `template` path uses the reviewed revision, a server-side English or Hindi phrase and deterministic number formatting. With explicit configuration, a coach can ask an OpenAI-compatible chat completions server to select one approved cue. A model cannot author displayed text, change a score, save a record or approve a draft.

## Configuration for a local laptop

Run the API and your chosen local model server in the same network namespace. Set these variables in the API process before startup. Replace the example model name with one served by your runtime.

```sh
export PRAKHAR_LOCAL_ENABLED=1
export PRAKHAR_LOCAL_URL=http://127.0.0.1:11434/v1/chat/completions
export PRAKHAR_LOCAL_MODEL=your-installed-model
uv run --frozen uvicorn prakhar_api.main:app --host 127.0.0.1 --port 8000 --no-access-log
```

A local endpoint must use numeric loopback `127.0.0.1` or `[::1]` with HTTP or HTTPS. If it expects a bearer token, inject `PRAKHAR_LOCAL_API_KEY` into the API process. Loopback inside Docker refers to the container. Run both services on the host for the laptop setup. No model, weights or server is installed by these settings.

## Configuration for a trusted cloud server

Both providers start disabled. Set these variables in the API service environment only after approving the endpoint, network policy, costs and data handling. Never place a provider key in the browser, app configuration bundle, repository, screenshots or logs.

| Server setting | Required value |
|---|---|
| `PRAKHAR_CLOUD_ENABLED` | `1` enables the provider. Omit it or use `0` to disable. |
| `PRAKHAR_CLOUD_URL` | Exact HTTPS URL on a trusted DNS host ending in `/v1/chat/completions` |
| `PRAKHAR_CLOUD_MODEL` | Provider model identifier with at most 128 characters |
| `PRAKHAR_CLOUD_API_KEY` | Server-side bearer credential from a secret manager |

Each enabled URL is fixed at startup. Credentials in URLs, query parameters, fragments and redirects are rejected. The client ignores environment proxies. Cloud host checks do not establish who controls DNS or where a name resolves. Restrict outbound connections to the approved destination at the network boundary. Use authenticated production mode for a paid endpoint. A demo role is selectable by the caller. The bundled demo Compose configuration does not forward these variables automatically.

To disable a provider, set its enabled flag to `0` and restart the service. No request can supply its own provider URL, model identifier, access key, prompt or measurement values.

## Request and response

Submit a JSON POST to `/v1/coach-text` for an existing reviewed record. This example uses a laptop model.

```json
{
  "record_id": "drill-001",
  "revision": 2,
  "language": "en",
  "provider": "local",
  "cue": "review"
}
```

For a cloud request, set `provider` to `cloud` and include `"cloud_opt_in": true` on that request. A user interface should ask the coach before each send. The request flag records a caller choice for this invocation. An institution must separately establish authority to process athlete information.

The server verifies role, organization, subject grant and current reviewed revision before any model call. Only a coach can invoke a provider. Athletes can request a template for their own records. The service checks the source revision again after the call and rejects a superseded draft with HTTP 409.

The only record-derived values sent to the provider are integer `hits` and `attempts` with 0 ≤ hits ≤ attempts ≤ 1,000 and at least one attempt, or the absolute difference computed from two `lap_seconds` integers between 1 and 3,600. Counts take precedence. The model sees a fixed instruction and these values. Subject and record identifiers, sport, notes, images, video, raw laps, organization and access details stay out of the model request.

Only `review` or `retest` is accepted as a cue ID. The API returns the selected `cue`, requested `provider`, actual `used_provider`, source record ID and revision, language, deterministic `text` and `requires_approval: true`. Always use the returned text. A template fallback uses the requested cue and reports `used_provider: "template"`.

## Limits and failures

- Maximum inbound request size is 2 KiB. Each accepted model request allows one outbound call with up to eight completion tokens and an 8 KiB response cap. The connection timeout is two seconds. The per-operation timeout is eight seconds, with an additional ten-second response-body check.
- The rolling 60-second window allows six provider attempts per organization and actor, with 30 total per API process. HTTP 429 indicates exhaustion. Use a shared gateway limit and provider budget controls across workers or replicas.
- Disabled providers return HTTP 503. Missing cloud opt-in returns 403 for a configured cloud provider. Unsupported measurements return 422. Invalid replies, timeouts and upstream failures fall back to the approved template. There is no automatic retry or transfer between providers.
- Run `uv run --frozen python -m pytest -q tests/test_gateway.py` for the mocked contract checks. These tests intercept all inference calls. Live provider compatibility, throughput, billing and inference quality need separate validation.
