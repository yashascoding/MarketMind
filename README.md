# MarketMind research prototype

MarketMind now includes a Python training and inference service alongside the existing Android app. It trains from the local `backend/data/raw/*.csv` files; the source CSVs are not modified. The application is a research prototype, not investment advice or a guarantee of returns.

## Repository layout

- `android/` - Android application and Gradle configuration.
- `backend/marketmind/` - FastAPI service, Firebase Auth verification, security middleware, and model pipeline.
- `backend/data/raw/` - Local source market-data CSV files.
- `backend/models/` - Trained model artifacts.
- `backend/reports/` - Evaluation reports, plots, and prospective evaluation protocol outputs.
- `backend/scripts/` - Data download, inspection, and prospective evaluation utilities.
- `backend/tests/` - Python unit and security tests.
- `frontend/` - React/TypeScript web application with Firebase Authentication.

## What data is used

All 15 CSVs in `backend/data/raw/` contribute model features: Brent, DXY, LTGILTBEES, historical gilt-fund NAV, gold futures, GoldBeES, India VIX, NIFTY 50, NIFTY BeES, the 10-year GSec clean-price series, S&P 500, TLT, US 10-year yield, US VIX, and USD/INR. The dataset audit reports each file's schema, dtypes, row counts, date range, duplicates, missing values, and aligned coverage.

NIFTY 50 trading dates are the master calendar, spanning the official archive's available observations from 1990 through 2026. The 1990–1995 observations predate the live NIFTY 50 and are retrospective historical values; some early rows have closing values only. Other prices are aligned backward only when the latest quote is at most seven calendar days old. Pre-inception, stale, and unavailable prices remain missing; the pipeline never fabricates a common full history or drops an entire year to force an inner join. Foreign-market closes, USD/INR, and historical gilt-fund NAV features are lagged by one NIFTY session to avoid using information that was not available at the Indian close.

All source datasets are inputs, but they are not interchangeable investments. In particular, the 10-year GSec clean price is a feature, not a total-return bond investment. Historical backtesting uses NIFTY returns, GoldBeES where available (otherwise gold futures converted with USD/INR), and gilt ETF returns (otherwise the earlier gilt-fund NAV). Those proxy handoffs and their limitations are documented in the training report.

### Downloading earlier market history

The downloader gets NIFTY history from the official Nifty Indices historical-data archive and other available instruments from Yahoo Finance. It merges requested observations into existing CSVs and preserves local rows on overlapping dates. For example, to add data from 1990 through 2010 while retaining later observations:

```powershell
cd backend
python -m scripts.download_data --start 1990-01-01 --end 2011-01-01
```

The end date is exclusive. The official archive's pre-live NIFTY values should be treated as retrospective, not contemporaneously tradable observations. The downloader does not retrain the saved models; run the training command below to evaluate and fit models on the extended calendar. Inspect source coverage with `python -m scripts.check_data`.

## Reproduce training

Use Python 3.12 or newer:

```powershell
cd backend
python -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
python -m marketmind.train
python -m unittest discover -s tests
```

Training writes model files and feature/label/training metadata under `backend/models/`, and the inspection report, engineered feature/label table, metrics, out-of-sample predictions, backtest series, and plots under `backend/reports/`. Run the training command again after replacing/updating source CSVs. Existing model artifacts and evaluation reports reflect their previous training run until regenerated. No model is retrained when the API receives a request.

## Method

Features for all 15 sources include percentage and log returns, 7/30-session annualized volatility, 50/200-session moving-average ratios, drawdowns, and 30-session NIFTY cross-asset correlations. India VIX, US VIX, and US 10-year yield levels are included, along with cross-asset aggregate return and volatility for the HMM. Full rolling lookbacks are required. Missing feature values are median-imputed with explicit missingness indicators; the evaluation imputer and scaler are fit only on training dates and persisted for matching inference preprocessing.

The target at close *t* is elevated when the next ten trading sessions contain a maximum NIFTY drawdown of at least 5% or realize annualized volatility of at least 30%. Chronological train/validation/test partitions are 70/15/15 with ten labels purged at boundaries. Validation chooses among 20/30/60-day LSTM inputs and 32/64 units, and selects an F1 Watch threshold to balance precision and recall plus a precision-oriented F0.5 Action threshold with persistence. The current two-tier policy was adopted after reviewing earlier results on the same test period, so updated test metrics are a post-hoc iteration, not an independent confirmation; new forward or paper-trading evaluation is required before user-facing deployment. Logistic Regression and Random Forest baselines use class weighting. LSTM training uses dropout, L2 regularization, early stopping, a learning-rate scheduler, and class weights. After evaluation, deployment artifacts are refit on all labeled years in the available 2007–2026 history. Reported test metrics remain from pre-refit models; historical scores from the full-history deployment model are not independent performance evidence. Because class weighting affects score calibration, sigmoid outputs are treated as uncalibrated risk scores; Brier scores and a test calibration plot are produced.

The 3-state diagonal Gaussian HMM is fit on standardized NIFTY return, trailing volatility, VIX, and drawdown features from the training window. Learned states are mapped by observed training characteristics, not state number. State transition probabilities and three-seed initialization agreement are recorded. Historical HMM probabilities use a causal forward filter rather than full-sequence smoothing.

The portfolio policy maps model outputs to fixed Normal (60/20/20), Cautious (40/25/35), and Defensive (25/25/50) NIFTY/Gold/Bonds weights. Missing or low-confidence signals select Cautious; elevated risk or a Bearish state selects Defensive. The test backtest applies close-*t* signals to the next close-to-close return and charges 10 bps per unit of one-way turnover against a fixed 60/20/20 benchmark. Taxes, market impact, liquidity, tracking error, and instrument-specific implementation costs are not modeled.

## Run the API

Train models first, then configure environment variables (see `.env.example` at the repository root). From `backend/`:

```powershell
$env:FIREBASE_PROJECT_ID = "your-firebase-project-id"
python -m uvicorn marketmind.api:app --host 0.0.0.0 --port 8000
```

The API defaults to live mode (`MARKETMIND_DATA_MODE=live`) and enforces Firebase ID-token authentication (`MARKETMIND_AUTH_ENABLED=true`) on all prediction, portfolio, analytics, model-performance, market-overview, data-status, and prospective-evaluation endpoints. In live mode it fetches the latest Yahoo Finance daily bars for 13 model inputs, normalizes bar dates, enforces a maximum quote age (`MARKETMIND_LIVE_DATA_MAX_AGE_DAYS`, default 7 calendar days), overlays them in memory on the historical CSV context, and caches the result for 15 minutes (`MARKETMIND_LIVE_CACHE_SECONDS=900`). It never updates or mutates source CSV files. If Yahoo Finance is unavailable, any required live symbol is missing, or live quotes are stale, endpoints fail safely with HTTP 503 rather than falling back to stale data.

To run without an external data connection, set `$env:MARKETMIND_DATA_MODE = "local"` before starting Uvicorn. Local mode flags stale snapshots explicitly in `data_freshness` (`is_stale`, `age_days`, `mode: "local"`).

Risk responses can optionally include a Gemini Flash explanation of the existing risk and regime model outputs. In the PowerShell window where you start Uvicorn, set `GEMINI_API_KEY` first; the key is sent only from the backend to Google and is never placed in the Android/frontend apps, logs, or source files:

```powershell
$secureKey = Read-Host "Gemini API key" -AsSecureString
$env:GEMINI_API_KEY = [System.Net.NetworkCredential]::new("", $secureKey).Password
Remove-Variable secureKey
python -m uvicorn marketmind.api:app --host 0.0.0.0 --port 8000
```

The model defaults to `gemini-3.8-flash`; override it with `GEMINI_MODEL` if needed. Without a key, predictions continue normally and report `ai_explanation_status: "not_configured"`. Gemini errors are reported as `ai_explanation_status: "unavailable"` without suppressing the underlying prediction.

Endpoints:

- `GET /health` (public liveness probe; returns minimal status only)
- `GET /ready`, `GET /health/ready` (public readiness probe; verifies auth verifier, model artifacts, and data availability)
- `GET /data-status` (authenticated)
- `GET /predict-risk` (authenticated)
- `GET /market-regime` (authenticated)
- `GET /portfolio-recommendation` (also `GET /portfolio/recommend` for Android; authenticated)
- `POST /portfolio-recommendation` with `{"nifty50": 60, "gold": 20, "bonds": 20}` (authenticated; weights must sum to 100)
- `GET /analytics` (authenticated)
- `GET /model-performance` (authenticated)
- `GET /market-overview` (authenticated)
- `GET /prospective-evaluation` (authenticated; reports frozen forward-only evaluation ledger status)

The GET portfolio endpoint uses a disclosed 60/20/20 benchmark as its comparison baseline, not a claim about a user's actual holdings. Both the Android and web clients attach Firebase ID bearer tokens (`Authorization: Bearer <token>`), retry once with a forced token refresh on `401`, and prompt re-authentication on expired or revoked sessions. Sample data is shown only when Demo Mode is explicitly selected. Set the backend URL in Android Settings (emulator default: `http://10.0.2.2:8000/`, HTTPS required in release builds).

For a physical Android phone connected to this development computer by USB, keep the API running and enable ADB port forwarding:

```powershell
adb reverse tcp:8000 tcp:8000
```

Debug builds on physical devices translate the untouched emulator default to `http://127.0.0.1:8000/` for this USB-forwarded setup. Emulators continue to use `http://10.0.2.2:8000/`. If you choose a custom URL in Settings, it is used as entered.

## Web frontend setup

From `frontend/`:

```powershell
copy .env.example .env
# Populate VITE_FIREBASE_API_KEY, VITE_FIREBASE_AUTH_DOMAIN, VITE_FIREBASE_PROJECT_ID, VITE_FIREBASE_APP_ID
npm ci
npm run lint
npm test
npm run build
npm run dev
```

Never commit `.env` files or place backend secrets (`GEMINI_API_KEY`, service account credentials) in `VITE_*` variables.

## Android authentication setup

The Android sign-in and account-creation forms use Firebase Authentication with email/password and Google sign-in through Android Credential Manager. In the Firebase console:

1. Register an Android app with package name `com.example.marketmind`.
2. Enable **Authentication > Sign-in method > Email/Password** and **Google**.
3. Add the app's SHA-1 signing-certificate fingerprint under **Project settings > General > Your apps**. For the local debug certificate, run `.\android\gradlew.bat -p android signingReport` from the repository root and use the debug variant's SHA-1.
4. Download `google-services.json` (see `android/app/google-services.example.json` for expected structure) and place it at `android/app/google-services.json`. This file is git-ignored so project API keys and OAuth metadata are not committed to source control.

The Google Services Gradle plugin processes this file during the Android build. Without the Firebase config, the project still builds, but sign-in reports that Firebase or Google sign-in setup is missing.

Both Android and web clients send verified Firebase ID tokens to FastAPI, which validates signatures, expiry, revocation (configurable via `MARKETMIND_FIREBASE_CHECK_REVOKED`), disabled accounts, and optional verified-email requirements (`MARKETMIND_REQUIRE_EMAIL_VERIFIED`) via `firebase-admin`.

## Frozen forward-only evaluation protocol

Because the current two-tier alert policy (`F1` Watch / `F0.5` Action) was chosen after reviewing earlier results on the 2021–2026 test window and deployed weights were subsequently refit on 1990–2026, historical metrics are reported explicitly as post-hoc research evidence (`evaluation_provenance.is_independent_out_of_sample = false`), never independent confirmation.

To collect an independent prospective evaluation without leakage:

1. Freeze the deployed artifacts (`backend/models/*`); `prospective.py` computes a SHA-256 `artifact_fingerprint` across all model weights, scalers, and metadata.
2. Record each new daily prediction **before** its 10-session evaluation horizon closes (`recorded_at_utc` date `<= signal_date`):
   ```powershell
   cd backend
   python -m scripts.prospective_eval --record-current
   ```
3. Evaluate matured forward predictions (where 10 subsequent NIFTY sessions have closed) without modifying thresholds or overwriting past entries:
   ```powershell
   python -m scripts.prospective_eval
   ```
4. `GET /prospective-evaluation` surfaces `not_yet_collected` until real forward-stamped observations mature and requires at least 60 matured observations with at least 5 positive elevated-risk episodes before marking `sufficient_sample = true`.

## Production deployment & operations

### Container build & environment configuration

Backend dependencies are pinned in `backend/requirements.txt` and `backend/requirements.lock`. Build and run with `backend/Dockerfile` or `docker-compose.yml`:

```powershell
copy .env.example .env
# Edit .env for staging/production (HTTPS origins, Firebase credentials, limits)
docker compose up --build -d
```

Environment profiles (`MARKETMIND_ENV`):
- `development`: enables `/docs` and `/redoc`, defaults CORS to local Vite dev origins (`localhost:5173`, `localhost:4173`), allows explicit `MARKETMIND_AUTH_ENABLED=false` only for offline test harnesses.
- `staging`: disables OpenAPI docs, requires `MARKETMIND_AUTH_ENABLED=true`, requires explicit `MARKETMIND_CORS_ORIGINS` (no `*`), requires Firebase credentials/project ID, enables HSTS and token revocation checks by default.
- `production`: enforces all staging controls plus requires `https://` CORS origins and strict `MARKETMIND_TRUSTED_HOSTS` validation (rejecting `*`).

### Secrets management
- Store `FIREBASE_SERVICE_ACCOUNT_JSON` (or mount `GOOGLE_APPLICATION_CREDENTIALS` read-only), `GEMINI_API_KEY`, and `VITE_FIREBASE_*` build config in your cloud secret manager (e.g., GCP Secret Manager, AWS Secrets Manager, or GitHub Encrypted Secrets).
- Never commit `.env*`, `android/app/google-services.json`, `*.pem`, `*.key`, or service account JSON files.
- Structured JSON logs (`marketmind.logging_utils`) automatically redact `Bearer` tokens, JWTs, `AIza...` keys, and API key headers; Android HTTP logs are disabled in release builds and redact `Authorization` headers in debug builds.
- If `android/app/google-services.json` was previously committed to git history (`13a55b5`, `198922d9`, `b4c26884`), restrict/rotate the API key in Google Cloud Console and rewrite git history (`git filter-repo`) before making the repository public.

### Backup & recovery
- **Source data & models**: Version `backend/data/raw/*.csv` and `backend/models/` in immutable object storage / DVC / artifact registry tagged by `model_version` and `artifact_fingerprint`.
- **Prospective ledger**: Back up `backend/reports/prospective_ledger.jsonl` (mounted on persistent volume `prospective_reports` in `docker-compose.yml`) daily to durable object storage with versioning enabled; never manually edit historical lines.

### Monitoring & alerting
- Configure container orchestrator **liveness** probe on `GET /health` (returns HTTP 200 without external calls) and **readiness** probe on `GET /ready` (returns HTTP 503 if Firebase Auth verifier, model artifacts, or market data fail checks).
- Aggregate JSON logs on stdout and alert on:
  - Sustained `503` responses (`market_data_unavailable` / `auth_unavailable`) or `504` (`request_timeout`).
  - Spikes in `401`/`403`/`429` status codes (`rate_limited` / auth failures).
  - Elevated `data_freshness.is_stale` or `age_days > MARKETMIND_LIVE_DATA_MAX_AGE_DAYS`.

### Rollback & incident response
1. **Model or data regression**: Pin container image tag to the previous verified SHA-256 digest and restore the matching `backend/models/` bundle; verify `GET /ready` returns HTTP 200 and `artifact_fingerprint` matches the rollback version.
2. **Credential compromise** (`GEMINI_API_KEY`, Firebase service account, or Firebase Web/Android API key): Immediately revoke/rotate the compromised key in Google Cloud / Firebase Console, redeploy with the new secret (`MARKETMIND_FIREBASE_CHECK_REVOKED=true` to reject revoked user sessions), and audit redacted access logs by `request_id` and `uid`.
3. **Upstream market-feed outage**: Yahoo Finance outages automatically fail closed with HTTP 503 (`LiveMarketDataError`) without serving stale forecasts. Switch temporarily to `MARKETMIND_DATA_MODE=local` only for offline research inspection (clients will display the explicit local-snapshot staleness notice).

## Evaluation outputs

`backend/reports/training_report.md` and `backend/reports/model_evaluation.json` contain validation and post-hoc historical test metrics, confusion matrices, regime statistics, and backtest results. `backend/reports/test_period_evaluation.png` and `backend/reports/calibration_curve.png` visualize historical returns, risk score, calibration, regimes, and outcomes. Results are generated from local data when training runs; no performance value is hardcoded into the reports or API.
