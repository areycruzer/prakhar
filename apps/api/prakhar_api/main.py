from contextlib import asynccontextmanager
from datetime import UTC, datetime
from typing import Annotated

from fastapi import Depends, FastAPI, HTTPException, Query, Request
from fastapi.exceptions import RequestValidationError
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from sqlalchemy import select, text

from .contracts import ROUTES, Batch, CoachRequest, Identifier
from .gateway import Gateway, format_text, measured_fields
from .security import Principal, Settings, principal
from .storage import (
    aggregate,
    apply,
    current,
    engine_for,
    h,
    history,
    metadata,
    public,
    visible,
    write_transaction,
)

User = Annotated[Principal, Depends(principal)]


def create_app(config: Settings | None = None):
    settings = config or Settings.from_env()
    settings.validate()
    engine = engine_for(settings.database)

    @asynccontextmanager
    async def lifespan(app):
        if settings.mode == "demo":
            metadata.create_all(engine)
        else:
            with engine.connect() as conn:
                conn.execute(select(history).limit(0))
                conn.execute(text("SELECT 1 FROM receipts LIMIT 0"))
        try:
            yield
        finally:
            engine.dispose()

    app = FastAPI(
        title="Prakhar",
        version="0.1.0",
        lifespan=lifespan,
        docs_url="/docs" if settings.mode == "demo" else None,
        redoc_url=None,
    )
    app.state.settings = settings
    app.state.engine = engine
    app.state.gateway = Gateway(settings.local, settings.cloud)
    app.add_middleware(
        CORSMiddleware,
        allow_origins=list(settings.origins),
        allow_origin_regex=r"^https?://(localhost|127\.0\.0\.1)(:\d+)?$"
        if settings.mode == "demo"
        else None,
        allow_methods=["GET", "POST"],
        allow_headers=[
            "Authorization",
            "Content-Type",
            "X-Demo-Role",
            "X-Demo-Org",
            "X-Demo-Actor",
            "X-Demo-Athlete",
        ],
    )

    @app.exception_handler(RequestValidationError)
    async def validation_error(request: Request, exc: RequestValidationError):
        # Never echo Pydantic's raw input or an untrusted model prompt.
        return JSONResponse(
            status_code=422,
            content={
                "detail": [
                    {"loc": list(e["loc"]), "type": e["type"], "msg": e["msg"]}
                    for e in exc.errors()[:10]
                ]
            },
        )

    @app.middleware("http")
    async def safety(request: Request, call_next):
        if request.method == "POST":
            length = request.headers.get("content-length", "")
            limit = 2048 if request.url.path.rstrip("/") == "/v1/coach-text" else 4 * 1024 * 1024
            if not length.isdigit() or len(length) > 9 or int(length) > limit:
                return JSONResponse({"detail": "Expected bounded JSON request"}, status_code=413)
            if request.headers.get("content-type", "").split(";")[0] != "application/json":
                return JSONResponse({"detail": "Expected application/json"}, status_code=415)
        response = await call_next(request)
        response.headers["Cache-Control"] = "no-store"
        response.headers["X-Content-Type-Options"] = "nosniff"
        return response

    @app.get("/health")
    def health():
        with engine.connect() as conn:
            conn.execute(text("SELECT 1"))
        return {"status": "ok", "mode": settings.mode, "database": engine.dialect.name}

    @app.post("/v1/sync")
    def push(batch: Batch, user: User):
        with write_transaction(engine, user.org) as conn:
            return {"results": [apply(conn, user, m) for m in batch.mutations]}

    @app.get("/v1/sync")
    def pull(user: User, after: int = Query(0, ge=0), limit: int = Query(100, ge=1, le=500)):
        user.allow("athlete", "coach", "facility")
        with engine.connect() as conn:
            query = (
                select(history)
                .where(visible(user), h.cursor > after)
                .order_by(h.cursor)
                .limit(limit + 1)
            )
            rows = list(conn.execute(query).mappings())
        page = rows[:limit]
        return {
            "cursor": page[-1]["cursor"] if page else after,
            "has_more": len(rows) > limit,
            "changes": [public(row) for row in page],
        }

    @app.get("/v1/aggregate")
    def report(user: User):
        user.allow("officer")
        with engine.connect() as conn:
            return aggregate(conn, user)

    @app.get("/v1/timeline/{athlete_id}")
    def timeline(athlete_id: Identifier, user: User):
        user.allow("coach", "athlete")
        user.check_subject(athlete_id)
        with engine.connect() as conn:
            items = [
                public(row) for row in conn.execute(current(user, subject=athlete_id)).mappings()
            ]

        def event_time(item):
            when = datetime.fromisoformat(item["payload"].get("occurred_at") or item["created_at"])
            return (when if when.tzinfo else when.replace(tzinfo=UTC), item["cursor"])

        return {"items": sorted(items, key=event_time)}

    @app.post("/v1/coach-text")
    def feedback(body: CoachRequest, user: User):
        user.allow("coach", "athlete")

        def reviewed():
            with engine.connect() as conn:
                row = (
                    conn.execute(current(user, "record").where(h.record_id == body.record_id))
                    .mappings()
                    .first()
                )
            if not row:
                raise HTTPException(404, "Unknown record")
            if row["revision"] != body.revision or row["payload"].get("reviewed") is not True:
                raise HTTPException(409, "Requires the current reviewed revision")
            return row["payload"]

        measures = measured_fields(reviewed())
        selected = None
        if body.provider != "template":
            user.allow("coach")
            selected = app.state.gateway.select(
                body.provider, body.cloud_opt_in, (user.org, user.actor), measures
            )
            # A correction may have arrived while the model was running.
            reviewed()
        cue = selected or body.cue
        return {
            **body.model_dump(exclude={"cloud_opt_in"}),
            "cue": cue,
            "used_provider": body.provider if selected else "template",
            "text": format_text(measures, body.language, cue),
            "requires_approval": True,
        }

    def collection(kind):
        def list_items(
            user: User,
            athlete_id: Identifier | None = None,
            after: int = Query(0, ge=0),
            limit: int = Query(100, ge=1, le=500),
        ):
            user.allow("coach", "athlete", *(["facility"] if kind == "access_request" else []))
            if athlete_id:
                user.check_subject(athlete_id)
            query = current(user, kind, athlete_id).where(h.cursor > after).limit(limit + 1)
            with engine.connect() as conn:
                rows = list(conn.execute(query).mappings())
            page = rows[:limit]
            return {
                "items": [public(row) for row in page],
                "has_more": len(rows) > limit,
                "cursor": page[-1]["cursor"] if page else after,
            }

        return list_items

    for path, kind in ROUTES.items():
        app.add_api_route("/v1/" + path, collection(kind), methods=["GET"], name="list_" + kind)
    return app


app = create_app()
