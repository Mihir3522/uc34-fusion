# Build context: repository root
FROM python:3.13-slim-bookworm
ENV PYTHONUNBUFFERED=1 PIP_NO_CACHE_DIR=1 PIP_DEFAULT_TIMEOUT=120 PIP_RETRIES=8
RUN useradd -r -u 10001 app
WORKDIR /app
RUN pip install "numpy==2.5.5" "httpx==0.29.0"
COPY simulator/uc34sim /app/uc34sim
USER app
EXPOSE 8090
CMD ["python", "-m", "uc34sim.live"]
