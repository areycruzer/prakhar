"""Explicit initial schema bootstrap. Run with a schema owner, never from a request."""

import os

from .storage import engine_for, metadata

if __name__ == "__main__":
    url = os.environ["DATABASE_URL"]
    if not url.startswith("postgresql+psycopg://"):
        raise SystemExit("The bootstrap command is for PostgreSQL only.")
    engine = engine_for(url)
    try:
        with engine.begin() as conn:
            metadata.create_all(conn)
    finally:
        engine.dispose()
