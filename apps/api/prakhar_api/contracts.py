"""The API stores bounded observations, never media, tokens or model prompts."""

import json
import re
from datetime import date, datetime
from typing import Annotated, Literal, Self

from pydantic import BaseModel, ConfigDict, Field, JsonValue, StringConstraints, model_validator

ID_PATTERN = r"^[A-Za-z0-9][A-Za-z0-9_.:-]{0,95}$"
Identifier = Annotated[str, StringConstraints(pattern=ID_PATTERN)]
Kind = Literal["record", "goal", "competition", "access_request", "training"]
ROUTES = {
    "records": "record",
    "goals": "goal",
    "competitions": "competition",
    "access-requests": "access_request",
    "training": "training",
}
STEPS = {
    "reported": {"assigned"},
    "assigned": {"scheduled"},
    "scheduled": {"delivered", "reported"},
    "delivered": {"confirmed", "reported"},
    "confirmed": set(),
}
COUNTS = ("planned", "accessible", "attended")
ACCESS_KEYS = {
    "athlete_id",
    "sport",
    "status",
    *COUNTS,
    "category",
    "owner_id",
    "due_date",
    "appointment",
    "reason",
    "facility_id",
    "occurred_at",
}


def validate_tree(node: JsonValue, depth: int = 0) -> None:
    if depth > 8:
        raise ValueError("Payload exceeds the nesting limit")
    if isinstance(node, dict):
        for key, value in node.items():
            if len(key) > 80 or key.lower() in {
                "password",
                "token",
                "raw_video",
                "video_base64",
                "prompt",
                "api_key",
                "diagnosis",
                "access_token",
                "private_key",
            }:
                raise ValueError("Unsupported payload key")
            validate_tree(value, depth + 1)
    elif isinstance(node, list):
        for value in node:
            validate_tree(value, depth + 1)
    elif isinstance(node, str) and (len(node) > 2048 or node.startswith("data:") or "\x00" in node):
        raise ValueError("Expected bounded text or a media reference")
    elif isinstance(node, int) and abs(node) > 2**53 - 1:
        raise ValueError("Integer outside the interoperable JSON range")


class Closed(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True, allow_inf_nan=False)


class Mutation(Closed):
    mutation_id: Identifier
    kind: Kind
    record_id: Identifier
    base_revision: int = Field(ge=0, le=2**31 - 2)
    payload: dict[str, JsonValue]

    @model_validator(mode="after")
    def check(self) -> Self:
        p = self.payload
        validate_tree(p)
        if len(json.dumps(p, allow_nan=False).encode()) > 65536:
            raise ValueError("Payload exceeds 64 KiB")
        for key in ("athlete_id", "sport"):
            if not isinstance(p.get(key), str) or not re.fullmatch(ID_PATTERN, p[key]):
                raise ValueError(f"Expected a stable {key} identifier")
        for key in ("protocol", "metric"):
            if key in p and (not isinstance(p[key], str) or not re.fullmatch(ID_PATTERN, p[key])):
                raise ValueError(f"Invalid {key} identifier")
        for field in ("occurred_at", "appointment", "due_date"):
            if field not in p:
                continue
            value = p[field]
            if not isinstance(value, str) or not value:
                raise ValueError("Expected an ISO date or timestamp")
            if re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}", value):
                date.fromisoformat(value)
            elif "T" not in value or datetime.fromisoformat(value).tzinfo is None:
                raise ValueError("Include an offset or Z on timestamps")
        if self.kind == "goal":
            if "met" in p and type(p["met"]) is not bool:
                raise ValueError("met must be boolean")
            if "period" in p and (
                not isinstance(p["period"], str)
                or not re.fullmatch(r"[0-9]{4}-(0[1-9]|1[0-2])", p["period"])
            ):
                raise ValueError("Reporting period must be YYYY-MM")
        if self.kind == "access_request":
            if (
                p.keys() - ACCESS_KEYS
                or not isinstance(p.get("status"), str)
                or p["status"] not in STEPS
            ):
                raise ValueError("Unsupported access request fields or status")
            if any(type(v) is not str or not v.strip() for k, v in p.items() if k not in COUNTS):
                raise ValueError("Access request fields must be non-empty text")
        if (
            self.kind in ("access_request", "training")
            and any(key in p for key in COUNTS)
            and (
                any(type(p.get(k)) is not int for k in COUNTS)
                or not (0 <= p["attended"] <= p["accessible"] <= p["planned"] <= 100000)
            )
        ):
            raise ValueError("Expected 0 ≤ attended ≤ accessible ≤ planned")
        if (
            "hits" in p
            and "attempts" in p
            and (
                type(p["hits"]) is not int
                or type(p["attempts"]) is not int
                or not 0 <= p["hits"] <= p["attempts"]
            )
        ):
            raise ValueError("Expected valid hit and attempt counts")
        return self


class Batch(Closed):
    mutations: list[Mutation] = Field(min_length=1, max_length=50)


class CoachRequest(Closed):
    record_id: Identifier
    revision: int = Field(ge=1)
    language: Literal["en", "hi"] = "en"
    provider: Literal["template", "local", "cloud"] = "template"
    cue: Literal["review", "retest"] = "review"
    cloud_opt_in: bool = False
