"""Strict separation between local demo roles and signed production grants."""

import os
import re
from dataclasses import dataclass
from pathlib import Path

import jwt
from cryptography.hazmat.primitives.asymmetric.rsa import RSAPublicKey
from cryptography.hazmat.primitives.serialization import load_pem_public_key
from fastapi import HTTPException, Request

from .contracts import ID_PATTERN
from .gateway import Endpoint

ROLES = {"athlete", "coach", "facility", "officer"}


@dataclass(frozen=True)
class Settings:
    database: str = "sqlite:///./prakhar.db"
    mode: str = "demo"
    issuer: str = ""
    audience: str = ""
    public_key: str = ""
    origins: tuple[str, ...] = ()
    local: Endpoint | None = None
    cloud: Endpoint | None = None

    @classmethod
    def from_env(cls):
        key = os.getenv("PRAKHAR_PUBLIC_KEY_FILE")
        return cls(
            database=os.getenv("DATABASE_URL", cls.database),
            local=Endpoint.from_env("local"),
            cloud=Endpoint.from_env("cloud"),
            mode=os.getenv("PRAKHAR_MODE", "demo"),
            issuer=os.getenv("PRAKHAR_ISSUER", ""),
            audience=os.getenv("PRAKHAR_AUDIENCE", ""),
            public_key=Path(key).read_text() if key else "",
            origins=tuple(
                x.strip() for x in os.getenv("PRAKHAR_ORIGINS", "").split(",") if x.strip()
            ),
        )

    def validate(self):
        if self.mode not in ("demo", "production"):
            raise ValueError("PRAKHAR_MODE must be demo or production")
        if not self.database.startswith(("sqlite:///", "postgresql+psycopg://")):
            raise ValueError("Expected a SQLite or postgresql+psycopg URL")
        if self.mode == "production":
            if not (
                self.database.startswith("postgresql+psycopg://")
                and self.issuer.startswith("https://")
                and self.audience
                and self.public_key
                and self.origins
                and all(o.startswith("https://") and "*" not in o for o in self.origins)
            ):
                raise ValueError(
                    "Production requires PostgreSQL, HTTPS issuer and origins, audience and public key"
                )
            key = load_pem_public_key(self.public_key.encode())
            if not isinstance(key, RSAPublicKey) or key.key_size < 2048:
                raise ValueError("Expected an RSA public key of at least 2048 bits")


@dataclass(frozen=True)
class Principal:
    org: str
    actor: str
    role: str
    subjects: tuple[str, ...] | None

    def allow(self, *roles):
        if self.role not in roles:
            raise HTTPException(403, "Role is outside this operation")

    def check_subject(self, subject):
        if self.subjects is not None and subject not in self.subjects:
            raise HTTPException(403, "Outside assigned subjects")


def identifier(v):
    if not isinstance(v, str) or not re.fullmatch(ID_PATTERN, v):
        raise HTTPException(401, "Missing or malformed identity claim")
    return v


def principal(request: Request) -> Principal:
    settings = request.app.state.settings
    headers = request.headers
    if settings.mode == "demo":
        role = headers.get("X-Demo-Role", "coach")
        actor = identifier(headers.get("X-Demo-Actor", "demo-" + role))
        org = identifier(headers.get("X-Demo-Org", "demo"))
        subjects = (
            (identifier(headers.get("X-Demo-Athlete", actor)),) if role == "athlete" else None
        )
    else:
        scheme, _, token = headers.get("authorization", "").partition(" ")
        if scheme.lower() != "bearer" or not token:
            raise HTTPException(401, "Bearer token required")
        try:
            claims = jwt.decode(
                token,
                settings.public_key,
                algorithms=["RS256"],
                issuer=settings.issuer,
                audience=settings.audience,
                options={"require": ["iss", "aud", "exp", "iat", "sub", "org_id", "prakhar_role"]},
            )
        except jwt.PyJWTError:
            raise HTTPException(401, "Invalid access token") from None
        role = claims["prakhar_role"]
        org, actor = identifier(claims["org_id"]), identifier(claims["sub"])
        subjects = None
        if role == "athlete":
            subjects = (identifier(claims.get("athlete_id")),)
        if role in ("coach", "facility"):
            grants = claims.get("athlete_ids")
            if not isinstance(grants, list) or not 1 <= len(grants) <= 500:
                raise HTTPException(403, "Explicit subject grants required")
            subjects = tuple(identifier(a) for a in grants)
    if not isinstance(role, str) or role not in ROLES:
        raise HTTPException(403, "Invalid role")
    return Principal(org, actor, role, subjects)
