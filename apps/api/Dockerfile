FROM python:3.12-slim-bookworm
WORKDIR /app
ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 UV_NO_CACHE=1 UV_PYTHON_DOWNLOADS=never
RUN pip install --no-cache-dir uv==0.13.1 && useradd --system --uid 10001 --create-home prakhar
COPY pyproject.toml uv.lock ./
RUN uv sync --frozen --no-dev --no-install-project
COPY prakhar_api/ ./prakhar_api/
USER 10001
EXPOSE 8000
CMD ["/app/.venv/bin/uvicorn", "prakhar_api.main:app", "--host", "0.0.0.0", "--port", "8000", "--no-access-log"]
