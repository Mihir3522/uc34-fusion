# Build context: repository root (needs simulator/ for the shared data generator)
FROM python:3.13-slim AS base
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 PIP_NO_CACHE_DIR=1
RUN useradd -r -u 10001 app && mkdir -p /data/models && chown app /data/models
WORKDIR /app
COPY fusion-engine/requirements.txt .
RUN pip install -r requirements.txt
COPY simulator /opt/simulator
RUN pip install /opt/simulator
COPY fusion-engine/app ./app
USER app
EXPOSE 8000
HEALTHCHECK --interval=15s --timeout=3s --start-period=90s CMD python -c "import urllib.request;urllib.request.urlopen('http://localhost:8000/healthz')"
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000", "--workers", "1"]
