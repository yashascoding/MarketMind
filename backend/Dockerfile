FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    TF_CPP_MIN_LOG_LEVEL=2 \
    PIP_NO_CACHE_DIR=1 \
    PORT=8000

WORKDIR /app

RUN groupadd --system marketmind && useradd --system --gid marketmind --create-home marketmind

COPY requirements.lock ./
RUN python -m pip install --upgrade pip \
    && python -m pip install --no-cache-dir -r requirements.lock

COPY marketmind ./marketmind
COPY models ./models
COPY data ./data
COPY reports ./reports
COPY scripts ./scripts

RUN chown -R marketmind:marketmind /app

USER marketmind

EXPOSE 8000

HEALTHCHECK --interval=30s --timeout=5s --start-period=25s --retries=3 \
  CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health', timeout=4).read()" || exit 1

CMD ["sh", "-c", "python -m uvicorn marketmind.api:app --host 0.0.0.0 --port ${PORT} --workers 1 --timeout-graceful-shutdown 15 --no-access-log"]
