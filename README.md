# MarketMind research prototype

MarketMind now includes a Python training and inference service alongside the existing Android app. It trains from the local `data/raw/*.csv` files; the source CSVs are not modified. The application is a research prototype, not investment advice or a guarantee of returns.

## What data is used

All 15 CSVs in `data/raw/` contribute model features: Brent, DXY, LTGILTBEES, historical gilt-fund NAV, gold futures, GoldBeES, India VIX, NIFTY 50, NIFTY BeES, the 10-year GSec clean-price series, S&P 500, TLT, US 10-year yield, US VIX, and USD/INR. The dataset audit reports each file's schema, dtypes, row counts, date range, duplicates, missing values, and aligned coverage.

NIFTY 50 trading dates are the master calendar, spanning the available observations from 2007 through 2026. Other prices are aligned backward only when the latest quote is at most seven calendar days old. Pre-inception, stale, and unavailable prices remain missing; the pipeline never fabricates a common full history or drops an entire year to force an inner join. Foreign-market closes, USD/INR, and historical gilt-fund NAV features are lagged by one NIFTY session to avoid using information that was not available at the Indian close.

All source datasets are inputs, but they are not interchangeable investments. In particular, the 10-year GSec clean price is a feature, not a total-return bond investment. Historical backtesting uses NIFTY returns, GoldBeES where available (otherwise gold futures converted with USD/INR), and gilt ETF returns (otherwise the earlier gilt-fund NAV). Those proxy handoffs and their limitations are documented in the training report.

## Reproduce training

Use Python 3.12 or newer:

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
python -m marketmind.train
python -m unittest discover -s tests
```

Training writes model files and feature/label/training metadata under `models/`, and the inspection report, engineered feature/label table, metrics, out-of-sample predictions, backtest series, and plots under `reports/`. Run the training command again after replacing/updating source CSVs. No model is retrained when the API receives a request.

## Quick start and demonstration

The checked-in model artifacts and evaluation reports are already present. A fresh install can use them directly; retrain only if you update the source data or training code.

The API now attempts a best-effort refresh of daily quotes from Yahoo Finance through `yfinance` before model inference, merges successful observations into the local CSV history, and retains the previous local data when an individual symbol is unavailable. This is delayed/end-of-day data with provider-specific availability, not an exchange-grade streaming feed. `POST /refresh-data` triggers a manual refresh; `GET /data-status` describes the last attempt and per-symbol errors. Android's Auto-Refresh setting polls the API every minute while its Dashboard, Portfolio, or Analytics screen is open; it does not run as a background service after the app is closed.

1. Create/activate the Python 3.12+ virtual environment and install `requirements.txt` as above.
2. From the repository root, start the API with `python -m uvicorn marketmind.api:app --host 0.0.0.0 --port 8000`.
3. Open `http://127.0.0.1:8000/docs` in a browser. Try `/health`, `/predict-risk`, `/market-regime`, `/portfolio-recommend`, and `/analytics`. For a portfolio comparison, POST `{"nifty50": 60, "gold": 20, "bonds": 20}` to `/portfolio-recommendation`.
4. Build/install the Android debug app from Android Studio (or `./gradlew :app:assembleDebug`). In Settings, use `http://10.0.2.2:8000/` for the standard Android emulator when the API runs on the same computer. A physical phone needs the computer's LAN IP and both devices on the same network; allow the port through the computer firewall.
5. For a quick UI-only presentation without a running API, choose **Demo Mode** explicitly in app Settings or use the **Continue as guest/demo** entry on the sign-in screen. Demo values are sample values, not model predictions.

To present the project, show the API's Swagger workflow, then the Android dashboard risk score and regime, portfolio comparison, and historical analytics. Explain that these are research estimates, the risk score is uncalibrated, and the test-period model portfolio returned less than the fixed benchmark in the current report. Reports and charts are in `reports/`.

## Credentials and external setup

- **No market-data API key is currently required at runtime.** The model and API use the included CSVs and artifacts. The download scripts are optional and depend on their data sources staying available.
- **Firebase configuration is optional for the guest/demo and backend market screens.** To demonstrate email/password or Google sign-in, create a Firebase project, register package `com.example.marketmind`, enable those sign-in providers, add the debug/release SHA-1 as appropriate, then put the downloaded `google-services.json` in `app/`. Never commit this file if it contains project configuration you want private; it is ignored by git.
- No backend API key/authentication is implemented. Do not expose the API publicly with private data or assume Firebase login protects it. For a public deployment, add server-side authentication and HTTPS first.

## Current implementation status

Implemented locally: multi-source CSV alignment/audit and feature generation; future-risk labels and chronological evaluation; baseline, LSTM, and HMM training/inference artifacts; portfolio allocation policy; transaction-cost-aware test backtest and reports; FastAPI endpoints; Android dashboard, portfolio, analytics, settings, Retrofit integration, cache/error states, and optional Firebase sign-in.

Remaining for a complete real-device submission: configure Firebase only if showing account sign-in; build and install the APK in the intended environment; run the Python and Android test suites in an environment with the required dependencies/SDK; capture screenshots and prepare a presentation. Android app identity still uses the placeholder package `com.example.marketmind`. The quote provider may limit or omit symbols, and the app must show its data timestamp/status; a production real-time feed would require a licensed provider. The API has no user authentication, and model performance is weak for precision (12.3% on the reported test period) with many false alerts, so present it as a research prototype rather than a dependable crisis warning service.

## Method

Features for all 15 sources include percentage and log returns, 7/30-session annualized volatility, 50/200-session moving-average ratios, drawdowns, and 30-session NIFTY cross-asset correlations. India VIX, US VIX, and US 10-year yield levels are included, along with cross-asset aggregate return and volatility for the HMM. Full rolling lookbacks are required. Missing feature values are median-imputed with explicit missingness indicators; the evaluation imputer and scaler are fit only on training dates and persisted for matching inference preprocessing.

The target at close *t* is elevated when the next ten trading sessions contain a maximum NIFTY drawdown of at least 5% or realize annualized volatility of at least 30%. Chronological train/validation/test partitions are 70/15/15 with ten labels purged at boundaries. Validation chooses among 20/30/60-day LSTM inputs and 32/64 units, and selects an F2 risk threshold; the test partition is used once for reported metrics and backtesting. Logistic Regression and Random Forest baselines use class weighting. LSTM training uses dropout, L2 regularization, early stopping, a learning-rate scheduler, and class weights. After this holdout evaluation is complete, deployment artifacts are refit on all labeled years in the available 2007–2026 history. Reported test metrics remain from the pre-refit models; historical scores from the full-history deployment model are not independent performance evidence. Because class weighting affects score calibration, sigmoid outputs are treated as uncalibrated risk scores; Brier scores and a test calibration plot are produced.

The 3-state diagonal Gaussian HMM is fit on standardized NIFTY return, trailing volatility, VIX, and drawdown features from the training window. Learned states are mapped by observed training characteristics, not state number. State transition probabilities and three-seed initialization agreement are recorded. Historical HMM probabilities use a causal forward filter rather than full-sequence smoothing.

The portfolio policy maps model outputs to fixed Normal (60/20/20), Cautious (40/25/35), and Defensive (25/25/50) NIFTY/Gold/Bonds weights. Missing or low-confidence signals select Cautious; elevated risk or a Bearish state selects Defensive. The test backtest applies close-*t* signals to the next close-to-close return and charges 10 bps per unit of one-way turnover against a fixed 60/20/20 benchmark. Taxes, market impact, liquidity, tracking error, and instrument-specific implementation costs are not modeled.

## Run the API

Train models first, then from the repository root:

```powershell
python -m uvicorn marketmind.api:app --host 0.0.0.0 --port 8000
```

Endpoints:

- `GET /health`
- `GET /predict-risk`
- `GET /market-regime`
- `GET /portfolio-recommendation` (also `GET /portfolio/recommend` for the Android client)
- `POST /portfolio-recommendation` with `{"nifty50": 60, "gold": 20, "bonds": 20}` to compare against supplied holdings; weights must sum to 100.
- `GET /analytics`
- `GET /model-performance`
- `GET /market-overview`
- `GET /data-status`
- `POST /refresh-data`

The GET portfolio endpoint uses a disclosed 60/20/20 benchmark as its comparison baseline, not a claim about a user's actual holdings. The Android app defaults to live backend mode; sample data is available only when Demo Mode is explicitly enabled. Set the backend URL in Settings (Android emulator default: `http://10.0.2.2:8000/`).

## Android authentication setup

The Android sign-in and account-creation forms use Firebase Authentication with email/password and Google sign-in through Android Credential Manager. In the Firebase console:

1. Register an Android app with package name `com.example.marketmind`.
2. Enable **Authentication > Sign-in method > Email/Password** and **Google**.
3. Add the app's SHA-1 signing-certificate fingerprint under **Project settings > General > Your apps**. For the local debug certificate, run `.\gradlew.bat signingReport` from the repository root and use the debug variant's SHA-1.
4. Download the updated `google-services.json` and place it at `app/google-services.json`. The Google sign-in flow requires the generated Web client ID in this file.

The Google Services Gradle plugin processes this file during the Android build. Without the Firebase config, the project still builds, but sign-in reports that Firebase or Google sign-in setup is missing.

Firebase Authentication currently gates Android sign-in and signup only. The FastAPI market-data endpoints are not protected by Firebase ID-token verification; do not treat app sign-in as API authorization.

## Evaluation outputs

`reports/training_report.md` and `reports/model_evaluation.json` contain validation and unseen-test metrics, confusion matrices, regime statistics, and backtest results. `reports/test_period_evaluation.png` visualizes unseen test-period returns, risk probability, regimes, and outcomes. Results are generated from local data when training runs; no performance value is hardcoded into the reports or API.
