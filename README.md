# MarketMind research prototype

MarketMind now includes a Python training and inference service alongside the existing Android app. It trains from the local `backend/data/raw/*.csv` files; the source CSVs are not modified. The application is a research prototype, not investment advice or a guarantee of returns.

## Repository layout

- `android/` - Android application and Gradle configuration.
- `backend/marketmind/` - FastAPI service and model pipeline.
- `backend/data/raw/` - Local source market-data CSV files.
- `backend/models/` - Trained model artifacts.
- `backend/reports/` - Evaluation reports and charts.
- `backend/scripts/` - Data download and inspection utilities.
- `backend/tests/` - Python tests.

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

The target at close *t* is elevated when the next ten trading sessions contain a maximum NIFTY drawdown of at least 5% or realize annualized volatility of at least 30%. Chronological train/validation/test partitions are 70/15/15 with ten labels purged at boundaries. Validation chooses among 20/30/60-day LSTM inputs and 32/64 units, and selects an F2 risk threshold; the test partition is used once for reported metrics and backtesting. Logistic Regression and Random Forest baselines use class weighting. LSTM training uses dropout, L2 regularization, early stopping, a learning-rate scheduler, and class weights. After this holdout evaluation is complete, deployment artifacts are refit on all labeled years in the available 2007–2026 history. Reported test metrics remain from the pre-refit models; historical scores from the full-history deployment model are not independent performance evidence. Because class weighting affects score calibration, sigmoid outputs are treated as uncalibrated risk scores; Brier scores and a test calibration plot are produced.

The 3-state diagonal Gaussian HMM is fit on standardized NIFTY return, trailing volatility, VIX, and drawdown features from the training window. Learned states are mapped by observed training characteristics, not state number. State transition probabilities and three-seed initialization agreement are recorded. Historical HMM probabilities use a causal forward filter rather than full-sequence smoothing.

The portfolio policy maps model outputs to fixed Normal (60/20/20), Cautious (40/25/35), and Defensive (25/25/50) NIFTY/Gold/Bonds weights. Missing or low-confidence signals select Cautious; elevated risk or a Bearish state selects Defensive. The test backtest applies close-*t* signals to the next close-to-close return and charges 10 bps per unit of one-way turnover against a fixed 60/20/20 benchmark. Taxes, market impact, liquidity, tracking error, and instrument-specific implementation costs are not modeled.

## Run the API

Train models first, then from `backend/`:

```powershell
python -m uvicorn marketmind.api:app --host 0.0.0.0 --port 8000
```

The API defaults to live mode for the local demo. It fetches the latest available Yahoo Finance daily bars for 13 model inputs, overlays them in memory on the historical CSV context, and caches the result for 15 minutes. It does not update or create CSV files. `GET /data-status` reports the feed and source dates. `gilt_fund` and `nse_gsec_10y` currently remain local-only inputs; this feed is not tick-by-tick or guaranteed real-time. If Yahoo Finance is unavailable or a required live symbol is missing, prediction endpoints return HTTP 503 rather than silently using stale data.

To run without an external data connection, set `$env:MARKETMIND_DATA_MODE = "local"` before starting Uvicorn. Live mode is the default when this variable is unset.

Risk responses can optionally include a Gemini Flash explanation of the existing risk and regime model outputs. In the PowerShell window where you start Uvicorn, set `GEMINI_API_KEY` first; the key is sent only from the backend to Google and is never placed in the Android app or source files:

```powershell
$secureKey = Read-Host "Gemini API key" -AsSecureString
$env:GEMINI_API_KEY = [System.Net.NetworkCredential]::new("", $secureKey).Password
Remove-Variable secureKey
python -m uvicorn marketmind.api:app --host 0.0.0.0 --port 8000
```

The model defaults to `gemini-3.8-flash`; override it with `GEMINI_MODEL` if needed. Without a key, predictions continue normally and report `ai_explanation_status: "not_configured"`. Gemini errors are reported as `ai_explanation_status: "unavailable"` without suppressing the underlying prediction.

Endpoints:

- `GET /health`
- `GET /data-status`
- `GET /predict-risk`
- `GET /market-regime`
- `GET /portfolio-recommendation` (also `GET /portfolio/recommend` for the Android client)
- `POST /portfolio-recommendation` with `{"nifty50": 60, "gold": 20, "bonds": 20}` to compare against supplied holdings; weights must sum to 100.
- `GET /analytics`
- `GET /model-performance`
- `GET /market-overview`

The GET portfolio endpoint uses a disclosed 60/20/20 benchmark as its comparison baseline, not a claim about a user's actual holdings. The Android app defaults to live backend mode; sample data is available only when Demo Mode is explicitly enabled. Set the backend URL in Settings (Android emulator default: `http://10.0.2.2:8000/`).

For a physical Android phone connected to this development computer by USB, keep the API running and enable ADB port forwarding:

```powershell
adb reverse tcp:8000 tcp:8000
```

Debug builds on physical devices translate the untouched emulator default to `http://127.0.0.1:8000/` for this USB-forwarded setup. Emulators continue to use `http://10.0.2.2:8000/`. If you choose a custom URL in Settings, it is used as entered.

## Android authentication setup

The Android sign-in and account-creation forms use Firebase Authentication with email/password and Google sign-in through Android Credential Manager. In the Firebase console:

1. Register an Android app with package name `com.example.marketmind`.
2. Enable **Authentication > Sign-in method > Email/Password** and **Google**.
3. Add the app's SHA-1 signing-certificate fingerprint under **Project settings > General > Your apps**. For the local debug certificate, run `.\android\gradlew.bat -p android signingReport` from the repository root and use the debug variant's SHA-1.
4. Download the updated `google-services.json` and place it at `android/app/google-services.json`. The Google sign-in flow requires the generated Web client ID in this file.

The Google Services Gradle plugin processes this file during the Android build. Without the Firebase config, the project still builds, but sign-in reports that Firebase or Google sign-in setup is missing.

Firebase Authentication currently gates Android sign-in and signup only. The FastAPI market-data endpoints are not protected by Firebase ID-token verification; do not treat app sign-in as API authorization.

## Evaluation outputs

`backend/reports/training_report.md` and `backend/reports/model_evaluation.json` contain validation and unseen-test metrics, confusion matrices, regime statistics, and backtest results. `backend/reports/test_period_evaluation.png` visualizes unseen test-period returns, risk probability, regimes, and outcomes. Results are generated from local data when training runs; no performance value is hardcoded into the reports or API.
