FROM python:3.13-slim
ENV PYTHONUNBUFFERED=1 PIP_NO_CACHE_DIR=1
RUN useradd -r -u 10001 app
WORKDIR /app
COPY simulator /app
RUN pip install /app
USER app
EXPOSE 8090
CMD ["python", "-m", "uc34sim.live"]
