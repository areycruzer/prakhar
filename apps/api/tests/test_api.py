import os
from concurrent.futures import ThreadPoolExecutor
from datetime import UTC, datetime
from types import SimpleNamespace
from uuid import uuid4

import jwt
import pytest
from cryptography.hazmat.primitives.asymmetric import rsa
from cryptography.hazmat.primitives.serialization import Encoding, PublicFormat
from fastapi import HTTPException
from fastapi.testclient import TestClient
from sqlalchemy.engine import make_url

from prakhar_api.main import create_app
from prakhar_api.security import Settings, principal

OFFICER = {"X-Demo-Role": "officer"}
FACILITY = {"X-Demo-Role": "facility"}
ATHLETE = {"X-Demo-Role": "athlete", "X-Demo-Athlete": "a1"}


@pytest.fixture
def client(tmp_path):
    dsn = os.getenv("PRAKHAR_TEST_DATABASE") or "sqlite:///" + str(tmp_path / "test.sqlite")
    if dsn.startswith("postgresql"):
        assert make_url(dsn).database == "prakhar_test"
    with TestClient(create_app(Settings(database=dsn))) as c:
        c.headers["X-Demo-Org"] = "org-" + uuid4().hex
        yield c


def mutation(n=1, base=0, record="r1", kind="record", subject="a1", **payload):
    return {
        "mutation_id": f"m{n}",
        "record_id": record,
        "kind": kind,
        "base_revision": base,
        "payload": {"athlete_id": subject, "sport": "cricket", **payload},
    }


def push(client, *items, headers=None):
    return client.post("/v1/sync", json={"mutations": list(items)}, headers=headers or {})


def result(client, *items, headers=None):
    resp = push(client, *items, headers=headers)
    assert resp.status_code == 200, resp.text
    return resp.json()["results"]


def test_replay_conflict_and_readback(client):
    assert client.get("/health").json()["status"] == "ok"
    original = mutation(hits=8, attempts=12)
    updated = mutation(2, 1, hits=7, attempts=12)
    stale = mutation(3, 1, hits=9, attempts=12)
    applied, duplicate, revision, conflict = result(client, original, original, updated, stale)
    assert [a["status"] for a in (applied, duplicate, revision, conflict)] == [
        "applied",
        "duplicate",
        "applied",
        "conflict",
    ]
    assert [a["cursor"] for a in (applied, duplicate, revision, conflict)] == [1, 1, 2, 2]
    assert result(client, stale)[0] == conflict
    assert result(client, original)[0]["revision"] == 1
    assert push(client, mutation(hits=11)).status_code == 409
    page = client.get("/v1/sync?limit=1").json()
    assert page["has_more"] and page["cursor"] == 1
    page = client.get("/v1/sync?after=1").json()
    assert page["changes"][0]["payload"]["hits"] == 7 and page["cursor"] == 2
    assert not client.get("/v1/sync?after=2").json()["changes"]
    assert len(client.get("/v1/records").json()["items"]) == 1


def test_batch_rollback_and_retry(client):
    assert push(client, mutation(), mutation(2, 1, subject="a2")).status_code == 422
    assert client.get("/v1/sync").json()["cursor"] == 0
    assert result(client, mutation())[0]["status"] == "applied"
    assert push(client, mutation(3, 1), mutation(3, 2)).status_code == 409
    assert client.get("/v1/sync").json()["cursor"] == 1


def test_concurrent_writers(client):
    result(client, mutation())
    with ThreadPoolExecutor(max_workers=4) as pool:
        statuses = list(
            pool.map(lambda n: result(client, mutation(n, 1))[0]["status"], range(2, 6))
        )
    assert statuses.count("applied") == 1 and statuses.count("conflict") == 3
    assert client.get("/v1/sync").json()["cursor"] == 2


def test_distinct_subject_and_org(client):
    result(client, mutation(), mutation(2, 0, "r2", subject="a2"))
    assert len(client.get("/v1/sync", headers=ATHLETE).json()["changes"]) == 1
    assert client.get("/v1/timeline/a2", headers=ATHLETE).status_code == 403
    assert push(client, mutation(3, 1), headers=ATHLETE).status_code == 403
    assert client.get("/v1/records", headers=FACILITY).status_code == 403
    assert not client.get("/v1/sync", headers=FACILITY).json()["changes"]
    assert not client.get("/v1/sync", headers={"X-Demo-Org": "org-" + uuid4().hex}).json()[
        "changes"
    ]
    assert client.get("/v1/sync", headers=OFFICER).status_code == 403
    assert client.get("/v1/aggregate").status_code == 403


def test_current_timeline(client):
    result(
        client,
        mutation(1, 0, "c", "competition", occurred_at="2026-06-02"),
        mutation(2, 0, "t", "training", occurred_at="2026-06-01"),
        mutation(3, 1, "c", "competition", occurred_at="2026-06-03"),
    )
    items = client.get("/v1/timeline/a1").json()["items"]
    assert [(r["record_id"], r["revision"]) for r in items] == [("t", 1), ("c", 2)]
    assert len(client.get("/v1/competitions").json()["items"]) == 1


def test_officer_aggregate_correction(client):
    def goal(n, rev=0):
        return mutation(
            n + 100 * rev,
            rev,
            f"g{n}",
            "goal",
            f"p{n}",
            metric="hits",
            protocol="zone-v1",
            period="2026-06",
            met=n <= 14 and not rev,
        )

    result(client, *map(goal, range(1, 5)))

    def groups():
        return client.get("/v1/aggregate", headers=OFFICER).json()["groups"]

    assert groups() == []
    result(client, *map(goal, range(5, 21)))
    assert (groups()[0]["assessed"], groups()[0]["met"]) == (20, 14)
    result(client, goal(1, 1))
    assert groups() == [
        {
            "sport": "cricket",
            "protocol": "zone-v1",
            "metric": "hits",
            "period": "2026-06",
            "assessed": 20,
            "met": 13,
        }
    ]
    result(
        client,
        mutation(
            201,
            0,
            "also-a1",
            "goal",
            "p1",
            metric="hits",
            protocol="zone-v1",
            period="2026-06",
            met=False,
        ),
    )
    assert groups()[0]["assessed"] == 20


def test_access_request(client):
    def step(n, status, **extra):
        return mutation(
            n,
            n - 1,
            "x",
            "access_request",
            status=status,
            planned=12,
            accessible=8,
            attended=8,
            **extra,
        )

    result(client, step(1, "reported"), headers=ATHLETE)
    assert push(client, step(2, "confirmed"), headers=ATHLETE).status_code == 422
    result(client, step(2, "assigned", owner_id="office"), headers=FACILITY)
    args = {"owner_id": "office", "appointment": "2026-07-12T11:00:00+05:30"}
    result(client, step(3, "scheduled", **args), step(4, "delivered", **args), headers=FACILITY)
    assert push(client, step(5, "confirmed", **args), headers=FACILITY).status_code == 403
    result(client, step(5, "confirmed", **args), headers=ATHLETE)
    record = client.get("/v1/access-requests", headers=FACILITY).json()["items"][0]
    assert record["revision"] == 5 and record["payload"]["planned"] == 12


@pytest.mark.parametrize(
    "item",
    [
        mutation(hits=13, attempts=12),
        mutation(hits=-1, attempts=12),
        mutation(kind="training", planned=12, accessible=8, attended=9),
        mutation(kind="goal", met="false"),
        mutation(base=-1),
        mutation(details={"token": "hidden"}),
        mutation(kind="access_request", status="reported", note="hidden"),
    ],
)
def test_invalid_payload(client, item):
    response = push(client, item)
    assert response.status_code == 422 and "hidden" not in response.text


def test_coach_text(client):
    result(client, mutation(reviewed=True))
    req = {"record_id": "r1", "revision": 1, "language": "hi"}
    path = "/v1/coach-text"
    assert "कोच" in client.post(path, json=req).json()["text"]
    assert client.post(path, json={**req, "provider": "cloud"}).status_code == 503
    assert client.post(path, json={**req, "prompt": "arbitrary"}).status_code == 422
    result(client, mutation(2, 1, reviewed=False))
    assert client.post(path, json=req).status_code == 409
    assert client.post(path, json={**req, "revision": 2}).status_code == 409


def test_production_secure_defaults():
    with pytest.raises(ValueError):
        create_app(Settings(mode="production"))
    key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    settings = Settings(
        mode="production",
        database="postgresql+psycopg://localhost/example",
        issuer="https://id.example/realms/academy",
        audience="prakhar",
        public_key=key.public_key()
        .public_bytes(Encoding.PEM, PublicFormat.SubjectPublicKeyInfo)
        .decode(),
        origins=("https://app.example",),
    )
    settings.validate()
    request = SimpleNamespace(
        app=SimpleNamespace(state=SimpleNamespace(settings=settings)),
        headers={"X-Demo-Role": "officer"},
    )
    with pytest.raises(HTTPException) as err:
        principal(request)
    assert err.value.status_code == 401
    now = int(datetime.now(UTC).timestamp())
    claims = {
        "sub": "test-coach",
        "iss": settings.issuer,
        "aud": "prakhar",
        "iat": now,
        "exp": now + 180,
        "org_id": "a",
        "prakhar_role": "coach",
        "athlete_ids": ["a1"],
    }
    request.headers["authorization"] = "Bearer " + jwt.encode(claims, key, algorithm="RS256")
    user = principal(request)
    assert user.role == "coach" and user.subjects == ("a1",)
    with pytest.raises(HTTPException):
        user.check_subject("a2")
    for invalid in ({"aud": "wrong"}, {"exp": now - 60}, {"athlete_ids": []}):
        request.headers["authorization"] = "Bearer " + jwt.encode(
            {**claims, **invalid}, key, algorithm="RS256"
        )
        with pytest.raises(HTTPException):
            principal(request)


def test_request_reopens_and_preserves_evidence(client):
    def change(n, status, **fields):
        return mutation(
            n,
            n - 1,
            "x",
            "access_request",
            status=status,
            planned=12,
            accessible=8,
            attended=8,
            **fields,
        )

    plan = {"owner_id": "office", "appointment": "2026-06-01T10:45:00+05:30"}
    result(
        client,
        change(1, "reported"),
        change(2, "assigned", owner_id="office"),
        change(3, "scheduled", **plan),
    )
    assert push(client, change(4, "reported", **plan), headers=ATHLETE).status_code == 422
    result(
        client,
        change(5, "reported", reason="Closure", **plan) | {"base_revision": 3},
        headers=ATHLETE,
    )
    assert client.get("/v1/access-requests").json()["items"][0]["payload"]["reason"] == "Closure"


def test_timeline_uses_offsets(client):
    result(
        client,
        mutation(1, 0, "local", occurred_at="2026-06-01T09:00:00+05:30"),
        mutation(2, 0, "utc", occurred_at="2026-06-01T04:00:00Z"),
    )
    rows = client.get("/v1/timeline/a1").json()["items"]
    assert [x["record_id"] for x in rows] == ["local", "utc"]
    assert push(client, mutation(3, 1, "utc", occurred_at="2026-02-30")).status_code == 422


def test_cors_limits_browser_origin(client):
    headers = {"Origin": "http://localhost:5173", "Access-Control-Request-Method": "POST"}
    assert client.options("/v1/sync", headers=headers).status_code == 200
    headers["Origin"] = "https://untrusted.test"
    assert client.options("/v1/sync", headers=headers).status_code == 400
