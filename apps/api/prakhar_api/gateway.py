"""Small, opt-in cue selector. The HTTP boundary has no access to source records."""

import json
import os
import re
from collections import deque
from dataclasses import dataclass, field
from threading import Lock
from time import monotonic
from urllib.parse import urlsplit

import httpx2 as httpx
from fastapi import HTTPException

PHRASES = {
    "en": {
        "review": "Review this attempt with your coach.",
        "retest": "Agree a comparable retest with your coach.",
    },
    "hi": {
        "review": "इस प्रयास को अपने कोच के साथ देखें।",
        "retest": "अपने कोच के साथ समान परिस्थितियों में दोबारा जाँच की योजना बनाएँ।",
    },
}


@dataclass(frozen=True)
class Endpoint:
    url: str
    model: str
    key: str = field(default="", repr=False)

    @classmethod
    def from_env(cls, provider):
        prefix = f"PRAKHAR_{provider.upper()}_"
        enabled = os.getenv(prefix + "ENABLED", "0")
        if enabled not in {"0", "1"}:
            raise ValueError(f"{prefix}ENABLED must be 0 or 1")
        if enabled == "0":
            return None
        return cls(
            os.getenv(prefix + "URL", ""),
            os.getenv(prefix + "MODEL", ""),
            os.getenv(prefix + "API_KEY", ""),
        )

    def validate(self, provider):
        url = urlsplit(self.url)
        host = url.hostname or ""
        if (
            not host
            or url.username is not None
            or url.password is not None
            or url.query
            or url.fragment
            or url.port == 0
            or url.path != "/v1/chat/completions"
            or any(ord(c) <= 32 or ord(c) > 126 or c in "\\%?#" for c in self.url)
        ):
            raise ValueError("Use a direct fixed /v1/chat/completions URL")
        if provider == "local":
            if host not in {"127.0.0.1", "::1"} or url.scheme not in {"http", "https"}:
                raise ValueError("Local inference must use a numeric loopback address")
        else:
            if (
                url.scheme != "https"
                or not self.key
                or "." not in host
                or host.endswith((".local", ".internal", ".localhost", ".arpa"))
                or not re.fullmatch(r"[a-z0-9-]+(?:\.[a-z0-9-]+)*\.[a-z]{2,63}", host)
            ):
                raise ValueError("Cloud inference requires a trusted HTTPS DNS name and key")
        if not re.fullmatch(r"[A-Za-z0-9_.:/-]{1,128}", self.model):
            raise ValueError("Invalid model identifier")
        if self.key and not re.fullmatch(r"[!-~]{1,2048}", self.key):
            raise ValueError("Invalid server-side credential")


def measured_fields(payload):
    hits, attempts = payload.get("hits"), payload.get("attempts")
    if type(hits) is int and type(attempts) is int and 0 <= hits <= attempts <= 1000 and attempts:
        return {"hits": hits, "attempts": attempts}
    laps = payload.get("lap_seconds")
    if (
        isinstance(laps, list)
        and len(laps) == 2
        and all(type(t) is int and 1 <= t <= 3600 for t in laps)
    ):
        return {"lap_gap_seconds": abs(laps[1] - laps[0])}
    return {}


def format_text(measures, language, cue):
    prefix = ""
    if "hits" in measures:
        label = "Confirmed hits" if language == "en" else "पुष्ट सफल प्रयास"
        prefix = f"{label} {measures['hits']}/{measures['attempts']}. "
    if "lap_gap_seconds" in measures:
        gap = measures["lap_gap_seconds"]
        prefix = f"Lap gap {gap} s. " if language == "en" else f"दो लैप का अंतर {gap} सेकंड। "
    return prefix + PHRASES[language][cue]


class Gateway:
    """One bounded process-wide window plus a smaller per-principal limit."""

    def __init__(self, local=None, cloud=None):
        self.endpoints = {"local": local, "cloud": cloud}
        for provider, endpoint in self.endpoints.items():
            if endpoint:
                endpoint.validate(provider)
        self.calls = deque()
        self.lock = Lock()
        self.transport = None

    def reserve(self, principal):
        with self.lock:
            now = monotonic()
            while self.calls and self.calls[0][0] <= now - 60:
                self.calls.popleft()
            if len(self.calls) >= 30 or sum(who == principal for _, who in self.calls) >= 6:
                raise HTTPException(
                    429, "Model request limit reached", headers={"Retry-After": "60"}
                )
            self.calls.append((now, principal))

    def select(self, provider, opt_in, principal, measures):
        endpoint = self.endpoints[provider]
        if not endpoint:
            raise HTTPException(503, "Requested provider disabled")
        if provider == "cloud" and not opt_in:
            raise HTTPException(403, "Explicit cloud opt-in required for this request")
        if not measures:
            raise HTTPException(422, "No supported measurements in this reviewed revision")
        self.reserve(principal)
        data = {
            "model": endpoint.model,
            "max_tokens": 8,
            "temperature": 0,
            "stream": False,
            "messages": [
                {
                    "role": "system",
                    "content": "Choose one cue ID. Reply only review to inspect the result or retest to repeat under comparable conditions.",
                },
                {"role": "user", "content": json.dumps(measures, separators=(",", ":"))},
            ],
        }
        headers = {"Accept-Encoding": "identity"}
        if endpoint.key:
            headers["Authorization"] = "Bearer " + endpoint.key
        try:
            with (
                httpx.Client(
                    timeout=httpx.Timeout(8.0, connect=2.0),
                    follow_redirects=False,
                    trust_env=False,
                    transport=self.transport,
                ) as client,
                client.stream("POST", endpoint.url, json=data, headers=headers) as response,
            ):
                if (
                    response.status_code != 200
                    or response.headers.get("content-encoding", "identity") != "identity"
                ):
                    return None
                buf = bytearray()
                deadline = monotonic() + 10
                for chunk in response.iter_bytes():
                    if len(buf) + len(chunk) > 8192 or monotonic() > deadline:
                        return None
                    buf.extend(chunk)
            choice = json.loads(buf)["choices"][0]["message"]["content"]
            if isinstance(choice, str) and choice.strip() in PHRASES["en"]:
                return choice.strip()
        except (httpx.HTTPError, ValueError, KeyError, IndexError, TypeError, RecursionError):
            return None
        return None
