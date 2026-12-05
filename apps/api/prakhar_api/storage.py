"""Append-only, tenant-local revision ledger and idempotency receipts."""

import json
from collections import defaultdict
from contextlib import contextmanager
from datetime import UTC, datetime
from hashlib import sha256
from threading import Lock

from fastapi import HTTPException
from sqlalchemy import (
    JSON,
    Column,
    Integer,
    MetaData,
    String,
    Table,
    UniqueConstraint,
    create_engine,
    event,
    func,
    select,
    text,
)
from sqlalchemy.pool import StaticPool

from .contracts import COUNTS, STEPS, Mutation
from .security import Principal

metadata = MetaData()
history = Table(
    "revisions",
    metadata,
    Column("org", String(96), primary_key=True),
    Column("cursor", Integer, primary_key=True),
    Column("kind", String(24), nullable=False),
    Column("record_id", String(96), nullable=False),
    Column("revision", Integer, nullable=False),
    Column("mutation_id", String(96), nullable=False),
    Column("actor_id", String(96), nullable=False),
    Column("subject", String(96), nullable=False),
    Column("payload", JSON, nullable=False),
    Column("created_at", String(40), nullable=False),
    UniqueConstraint("org", "kind", "record_id", "revision"),
    UniqueConstraint("org", "mutation_id"),
)
receipts = Table(
    "receipts",
    metadata,
    Column("org", String(96), primary_key=True),
    Column("mutation_id", String(96), primary_key=True),
    Column("fingerprint", String(64), nullable=False),
    Column("result", JSON, nullable=False),
)
h = history.c
r = receipts.c


def engine_for(url):
    if url.startswith("sqlite:"):
        kwargs = {"poolclass": StaticPool} if url.endswith(":memory:") else {}
        engine = create_engine(
            url, connect_args={"check_same_thread": False, "timeout": 15}, **kwargs
        )

        @event.listens_for(engine, "connect")
        def configure(dbapi, _):
            dbapi.execute("PRAGMA busy_timeout = 15000")
            dbapi.execute("PRAGMA foreign_keys = ON")
    else:
        engine = create_engine(url, pool_pre_ping=True)
    return engine


_memory_lock = Lock()


@contextmanager
def write_transaction(engine, org):
    """Reserve a cursor under the same lock as the head check until commit.

    Sequence values alone can be committed out of order and lose a change on pull.
    """
    from contextlib import nullcontext

    guard = _memory_lock if isinstance(engine.pool, StaticPool) else nullcontext()
    with guard, engine.begin() as conn:
        if conn.dialect.name == "sqlite":
            conn.exec_driver_sql("BEGIN IMMEDIATE")
        else:
            conn.execute(
                text("SELECT pg_advisory_xact_lock(hashtextextended(:org,0))"), {"org": org}
            )
        yield conn


def visible(user: Principal):
    scope = h.org == user.org
    if user.subjects is not None:
        scope &= h.subject.in_(user.subjects)
    if user.role == "facility":
        scope &= h.kind == "access_request"
    return scope


def current(user, kind=None, subject=None):
    scope = visible(user)
    if subject is not None:
        scope &= h.subject == subject
    if kind is not None:
        scope &= h.kind == kind
    heads = select(func.max(h.cursor)).where(scope).group_by(h.kind, h.record_id)
    return select(history).where(h.org == user.org, h.cursor.in_(heads)).order_by(h.cursor)


def public(row):
    return {k: v for k, v in row.items() if k not in ("org", "subject")}


def validate_transition(user, m, before):
    p = m.payload
    if before and (p["athlete_id"], p["sport"]) != (before["athlete_id"], before["sport"]):
        raise HTTPException(422, "Subject and sport cannot change across revisions")
    if m.kind != "access_request":
        return
    status = p["status"]
    if not before:
        if status != "reported":
            raise HTTPException(422, "A request must start as reported")
        if user.role == "facility":
            raise HTTPException(403, "Only an athlete or coach may report a request")
        return
    if status not in STEPS[before["status"]]:
        raise HTTPException(422, "Invalid request transition")
    if any(p.get(k) != before.get(k) for k in (*COUNTS, "category", "occurred_at")):
        raise HTTPException(422, "Preserve the original access evidence")
    if status == "confirmed":
        user.allow("athlete")
        if {**before, "status": status} != p:
            raise HTTPException(422, "Confirmation cannot change the offered service")
    elif status == "reported":
        if user.role == "athlete" and {**before, "status": status, "reason": p.get("reason")} != p:
            raise HTTPException(422, "Retain the original assignment when reopening")
        if not p.get("reason"):
            raise HTTPException(422, "Reopening requires a reason")
    else:
        user.allow("coach", "facility")
        if not p.get("owner_id"):
            raise HTTPException(422, "Assign a service owner")
        if status in {"scheduled", "delivered"} and not p.get("appointment"):
            raise HTTPException(422, "Supply an appointment")


def apply(conn, user: Principal, m: Mutation):
    user.allow("coach", "athlete", "facility")
    if user.role != "coach" and m.kind != "access_request":
        raise HTTPException(403, "This role can only update access requests")
    user.check_subject(m.payload["athlete_id"])
    digest = sha256(
        json.dumps(
            [user.actor, user.role, m.model_dump()], sort_keys=True, separators=(",", ":")
        ).encode()
    ).hexdigest()
    receipt = (
        conn.execute(select(receipts).where(r.org == user.org, r.mutation_id == m.mutation_id))
        .mappings()
        .first()
    )
    if receipt:
        if digest != receipt["fingerprint"]:
            raise HTTPException(409, "Mutation ID reused with different content or actor")
        previous = receipt["result"]
        return {
            **previous,
            "status": "duplicate" if previous["status"] == "applied" else "conflict",
        }
    head = (
        conn.execute(
            select(history)
            .where(h.org == user.org, h.kind == m.kind, h.record_id == m.record_id)
            .order_by(h.revision.desc())
            .limit(1)
        )
        .mappings()
        .first()
    )
    if head:
        user.check_subject(head["subject"])
    rev = head["revision"] if head else 0
    result = {
        "record_id": m.record_id,
        "mutation_id": m.mutation_id,
        "kind": m.kind,
        "revision": rev,
        "cursor": head["cursor"] if head else 0,
    }
    if m.base_revision != rev:
        result["status"] = "conflict"
    else:
        validate_transition(user, m, head["payload"] if head else None)
        cursor = (conn.scalar(select(func.max(h.cursor)).where(h.org == user.org)) or 0) + 1
        result.update(revision=rev + 1, cursor=cursor, status="applied")
        conn.execute(
            history.insert().values(
                org=user.org,
                cursor=cursor,
                kind=m.kind,
                record_id=m.record_id,
                revision=rev + 1,
                mutation_id=m.mutation_id,
                actor_id=user.actor,
                subject=m.payload["athlete_id"],
                payload=m.payload,
                created_at=datetime.now(UTC).isoformat(),
            )
        )
    conn.execute(
        receipts.insert().values(
            org=user.org, mutation_id=m.mutation_id, fingerprint=digest, result=result
        )
    )
    return result


def aggregate(conn, user):
    """Fixed groups, one latest goal per subject and comparable definition."""
    groups = defaultdict(dict)
    for row in conn.execute(current(user, "goal")).mappings():
        p = row["payload"]
        if not all(k in p for k in ("metric", "protocol", "period")):
            continue
        cohort = tuple(p[k] for k in ("sport", "metric", "protocol", "period"))
        groups[cohort][row["subject"]] = p.get("met")
    result = []
    for key, values in sorted(groups.items()):
        outcomes = [val for val in values.values() if type(val) is bool]
        if len(outcomes) < 5:
            continue
        result.append(
            {
                **dict(zip(("sport", "metric", "protocol", "period"), key)),
                "assessed": len(outcomes),
                "met": sum(outcomes),
            }
        )
    return {"groups": result, "minimum_group_size": 5, "as_of": datetime.now(UTC).isoformat()}
