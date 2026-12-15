# MarketMind - MAD Mini Project Report Context

## Purpose of this file

This document is the verified project context for generating or updating a mini-project report based on `MAD_Template .pdf`.

Use this file with the PDF template and a document-writing model. The model must:

- Preserve the template's chapter structure, page numbering, headings, figure/table styles, and IEEE/LaTeX-style formatting.
- Use **only the facts stated here**.
- Mark truly unavailable personal/report details as `[TO BE PROVIDED]`; do not invent them.
- Do not fabricate screenshots, test executions, user surveys, accuracy claims, citations, or live performance results.
- Keep all financial claims research-oriented and include the disclaimer that the application is not investment advice.
- Replace every example, placeholder, or bracketed content that cannot be supported.
- Build the table of contents, list of figures, list of tables, and References as final consistent sections.

---

## 1. Academic and Report Identity

- Institution: BMS College of Engineering
- Institution type: Autonomous College under VTU
- Address: Bull Temple Road, Basavanagudi, Bangalore - 560019
- Department: Department of Computer Science and Engineering (Data Science)
- Degree: Bachelor of Engineering
- Programme: Computer Science and Engineering (Data Science)
- Course: Mobile Application Development
- Course code: `23DS5PWMAD`
- Academic year: 2026-27
- Project title: **MarketMind - AI-Based Market Risk and Portfolio Guidance System**
- Alternative title: **MarketMind: Android Market Risk Prediction and Portfolio Recommendation Application**
- Project type: Mobile application mini project
- Project status: Working Android and web research prototype
- Team member 1: `[TO BE PROVIDED - Name, USN]`
- Team member 2: `[TO BE PROVIDED - Name, USN]`
- Team member 3: `[TO BE PROVIDED - Name, USN]`
- Faculty guide: `[TO BE PROVIDED]`
- Faculty designation: `[TO BE PROVIDED]`
- HOD: Dr. Shyamala G
- HOD designation: Professor and HOD

---

## 2. Project Summary

MarketMind is a research-focused market-risk application that combines an Android client, a responsive web client, and a FastAPI backend. It uses historical and live market data to:

1. estimate the probability of elevated crisis risk in the next ten NIFTY 50 trading sessions;
2. classify the current market regime as Calm, Volatile, or Bearish;
3. recommend bounded portfolio allocations across NIFTY 50, gold, and Indian bonds; and
4. explain model, data, and security status through an authenticated dashboard.

The primary model uses an LSTM neural network for elevated-risk scoring. A three-state diagonal Gaussian Hidden Markov Model (HMM) classifies market regimes. A rule-based risk policy combines the LSTM score and HMM state into a two-level alert policy and one of three fixed allocations.

The app is explicitly a **research prototype**, not personalized financial advice or a guarantee of returns.

---

## 3. Problem and Motivation

### Problem

Retail investors, students, and other general users often receive disconnected market information but have limited tools that combine cross-asset data, risk labels, regime detection, and transparent portfolio policy. Live market dashboards can show prices and indicators without presenting whether market conditions are elevated-risk or which allocation constraint might be appropriate.

### Motivation

A mobile and web interface makes model-derived risk information accessible from portable devices. The application motivates an explainable decision-support workflow by:

- combining 15 market data sources;
- aligning observations on NIFTY 50 trading dates;
- avoiding look-ahead leakage through causal feature lags and chronological splits;
- showing model and HMM outputs separately;
- applying a conservative, bounded allocation policy;
- requiring authenticated API access;
- clearly displaying stale-data and research-prototype limitations.

### Scope

**In scope**

- Android application
- Responsive web application
- FastAPI backend
- Firebase Authentication
- Historical market-data pipeline
- Live Yahoo Finance market-data integration
- LSTM risk prediction
- Logistic Regression and Random Forest baselines
- Three-state HMM regime classification
- Fixed NIFTY/gold/bond portfolio policy
- Data-status, analytics, model-performance, and prospective-evaluation views
- Demo data mode
- Local, Docker, and basic production environment configuration

**Out of scope**

- Automated trade execution
- Brokerage integration
- Actual portfolio tracking across real investor accounts
- Guaranteed or personalized investment advice
- Tax, slippage, market-impact, or liquidity modeling in the historical backtest
- iOS application
- Independent forward paper-trading sample collection at present

---

## 4. Objectives

1. To design an Android and web interface for presenting market risk, regime, portfolio, analytics, and model-status information.
2. To develop a reproducible backend pipeline that aligns 15 market datasets on the NIFTY 50 trading calendar and engineers causal features.
3. To train and compare an LSTM risk model with Logistic Regression and Random Forest baselines.
4. To implement a three-state Hidden Markov Model for Calm, Volatile, and Bearish market regimes.
5. To integrate a two-tier alert policy and a bounded three-asset allocation policy.
6. To secure dashboard and inference endpoints using Firebase ID-token authentication and backend security controls.
7. To evaluate the system with chronological train/validation/test partitions, test metrics, a backtest, and API/unit tests.
8. To document the limitations and preserve an independent forward-only evaluation protocol.

---

## 5. System Architecture

### 5.1 High-level architecture

```text
User
  |
  +--> Android App (Kotlin, Jetpack Compose/XML)
  |       - Firebase Authentication
  |       - Retrofit HTTP client
  |       - Local DataStore cache/settings
  |
  +--> Web App (React, TypeScript)
          - Firebase Authentication
          - Fetch API client

          |
          v
FastAPI Backend
  - Firebase ID-token verification
  - CORS, trusted-host, security headers, rate limiting
  - Market data service
  - LSTM risk inference
  - HMM regime inference
  - Risk policy and allocation policy
  - Optional Gemini Flash explanation

  |
  +--> Historical CSV data and trained model artifacts
  +--> Yahoo Finance live market feed
  +--> Firebase Admin SDK
  +--> Google Gemini API (optional)
```

### 5.2 Architecture style

- Android: repository and MVVM-style UI architecture
- Backend: service/container architecture with `AppContainer`, `ModelService`, FastAPI route handlers, and supporting modules
- Web: React component and API-client architecture
- Communication: REST/JSON over HTTP or HTTPS

### 5.3 Processing flow

1. The user authenticates with Firebase email/password or Google sign-in.
2. The Android or web client obtains a Firebase ID token.
3. The client calls protected FastAPI endpoints with `Authorization: Bearer <token>`.
4. The backend verifies the token and loads the latest model artifacts.
5. The backend obtains historical CSV context and, in live mode, fresh Yahoo Finance bars.
6. Features are engineered, imputed, and scaled.
7. The LSTM produces an uncalibrated elevated-risk score.
8. The HMM applies a causal forward filter and identifies the most probable regime.
9. The policy selects Normal, Cautious, or Defensive allocation.
10. The backend returns the result and optional Gemini explanation.
11. The client renders the dashboard, charts, portfolio comparison, and limitations.

---

## 6. Major Components and Screens

### Android screens

| Screen | Purpose | Major inputs/outputs |
|---|---|---|
| Authentication | Email/password and Google sign-in; account creation; Demo Mode | Inputs: email/password. Outputs: authenticated session or error. |
| Dashboard | Risk gauge, regime summary, posteriors, market overview, risk history | API-loaded or demo risk/regime/asset data |
| Portfolio | Current/suggested allocation and what-if portfolio simulation | NIFTY 50, gold, and bond percentages; sum must equal 100 |
| Analytics | Portfolio versus benchmark performance, periods, risk metrics | 1M, 3M, 6M, 1Y, All periods |
| Model Lab | Pipeline, test comparisons, backtest, hypothetical policy sandbox | Model-performance and test data |
| Regime Guide | Calm/Volatile/Bearish state descriptions and policy rules | Educational/regime information |
| Alerts | Critical, elevated, and advisory alert timeline | Alert severity and target destination |
| Settings | Backend URL, demo mode, refresh, theme, currency, capital, motion, biometric preference | Saved DataStore preferences and connection status |

### Android navigation

- Authentication is the start destination.
- Main tabs: Dashboard, Portfolio, Analytics, Model Lab.
- Overlay destinations: Settings, Regime Guide, Alerts.

### Web features

The web client includes:

- Firebase Authentication
- sign in and account creation
- Google popup sign-in
- Demo Mode
- authenticated dashboard API loading
- API retry after forced 401 token refresh
- network/offline handling
- portfolio what-if simulation
- authentication expiration handling

---

## 7. Tools and Technologies

### Technology table

| Category | Actual technology/version | Use |
|---|---|---|
| Android IDE | Android Studio-compatible Gradle project | Build and run Android app |
| Android language | Kotlin 2.4.21 | Android application logic and Compose/XML UI |
| Android SDK | compile/target SDK 37, minimum SDK 24 | Supported Android development/test target |
| Android UI | Jetpack Compose BOM 2026.08.00, Material 3, XML layouts | Mixed modern UI implementation |
| Android navigation | Android Navigation 2.10.2 | Fragment navigation |
| Android networking | Retrofit 3.0.0, OkHttp 5.5.1, Gson 2.15.0 | REST API communication |
| Android storage | DataStore Preferences 1.3.0 | Settings and preferences |
| Android auth | Firebase BOM 35.2.0, Firebase Auth, Credential Manager | Email/password and Google sign-in |
| Web framework | React 19, TypeScript 5.7.2 | Responsive web client |
| Web build tools | Vite 6.1.0 | Development and production build |
| Web styling/visualization | Tailwind CSS 4, D3 7.9.0, Framer Motion 12 | UI and visualizations |
| Web auth | Firebase JavaScript SDK 13.5.0 | Web authentication |
| Backend framework | FastAPI 0.165.1 | REST API |
| Backend runtime | Python 3.12 or newer | Training and API execution |
| Backend validation | Pydantic 2.14.4 | Request and response validation |
| Auth service | Firebase Admin 6.9.0 | Verify ID tokens |
| ML | TensorFlow/Keras 2.22.0 | LSTM |
| Classical ML | scikit-learn 1.9.1 | Logistic Regression and Random Forest |
| Regime model | hmmlearn 0.3.3 | Gaussian HMM |
| Data processing | pandas 3.1.2, NumPy 2.1.3 | Data alignment and feature engineering |
| Live data | yfinance 1.8.0 | Yahoo Finance market bars |
| Visualization | Matplotlib 3.11.2 | Training plots |
| Deployment | Docker, Docker Compose | Containerized backend |
| Version control | Git and GitHub | Source and team collaboration |

### Development/system requirements

- Development OS: use the operating system listed by the student team if tested.
- Android minimum SDK: API 24
- Android target/compile SDK: API 37
- Backend: Python 3.12+
- Web: Node.js/npm; exact local versions should be inserted only after verification.
- Test device/emulator: `[TO BE PROVIDED - model, API level, screen size]`

---

## 8. Data and Feature Engineering

### Sources

The pipeline uses 15 local CSV sources:

1. Brent crude
2. DXY dollar index
3. Gilt ETF
4. Historical gilt fund NAV
5. Gold futures
6. GoldBeES
7. India VIX
8. NIFTY 50
9. NIFTY BeES
10. 10-year NSE G-sec clean price
11. S&P 500
12. TLT
13. US 10-year yield
14. US VIX
15. USD/INR

NIFTY 50 trading dates are the master calendar. The source data is described as spanning 1990–2026 in the repository context. The report must distinguish historical source coverage from model availability and should not imply that all series exist from 1990.

### Alignment rules

- Cross-market prices are forward/backward aligned according to the implementation's as-of rule.
- Stale observations older than seven calendar days are not used to fill fresh market context.
- Missing and unavailable observations remain missing rather than being fabricated.
- Foreign-market closes, USD/INR, and historical gilt-fund NAV are lagged by one NIFTY session.
- NIFTY 50 determines the label and master output calendar.
- Source CSV files are never modified by API live-data operations.

### Engineered features

For each asset, the pipeline calculates:

- daily return;
- log return;
- 7-session annualized volatility;
- 30-session annualized volatility;
- 50-session moving-average ratio;
- 200-session moving-average ratio;
- rolling drawdown;
- 30-session correlation with NIFTY 50.

Additional features are India VIX level, US VIX level, US 10-year yield level, global mean log return, and global 7-day volatility. Full rolling lookbacks are required.

Missing values are median-imputed with explicit missingness indicators. The imputer and scaler are fit only on training dates and persisted for inference.

### Elevated-risk label

At close `t`, the risk label is elevated if the next ten NIFTY 50 sessions contain:

- a maximum drawdown of at least 5%, or
- annualized realized volatility of at least 30%.

This is a 10-session forward label. Labels are not based on future results visible in the app; features at close `t` are causal.

---

## 9. Model Methodology

### 9.1 Chronological evaluation

- Train: 1990-11-01 to 2016-02-08
- Validation: 2016-02-23 to 2021-06-23
- Unseen test: 2021-07-08 to 2026-11-12
- Chronological train/validation/test split: 70/15/15
- Ten labels are purged at partition boundaries.
- Validation chooses an LSTM sequence length and unit count.
- Validation chooses watch/action thresholds.
- The test set is evaluated once.

The latest report's current LSTM sequence length is 20 sessions. It used 32/64 unit search values according to the repository method, and the observed result uses 20 sessions.

### 9.2 LSTM

The LSTM predicts the elevated-risk label using sequence lengths and class weighting. It uses dropout, L2 regularization, early stopping, a learning-rate scheduler, and class weights.

The output is a class-weighted sigmoid score. It is not calibrated probability. The app should describe it as a relative stress/risk score.

### 9.3 HMM

A 3-state diagonal Gaussian HMM is fit on:

- NIFTY log return;
- NIFTY 7-session volatility;
- NIFTY drawdown;
- global mean log return;
- global 7-session volatility.

States are mapped using observed training characteristics, not state number. A causal forward filter is used, not full-sequence smoothing.

Learned states:

| State | Observations | Mean NIFTY daily log return | Mean annualized 7-day volatility |
|---|---:|---:|---:|
| Calm | 1880 | 0.00125 | 0.155 |
| Volatile | 2628 | 0.00048 | 0.177 |
| Bearish | 1635 | -0.00024 | 0.381 |

### 9.4 Alert policy

The repository uses two thresholds:

- Watch threshold: `0.1902`
- Action threshold: `0.2268`
- Action requires the action threshold to be exceeded for two consecutive sessions.

Watch is F1-oriented and balances precision/recall. Action is F0.5-oriented and favors precision.

### 9.5 Portfolio policy

| State/alert | NIFTY 50 | Gold | Bonds |
|---|---:|---:|---:|
| Normal | 60% | 20% | 20% |
| Cautious | 40% | 25% | 35% |
| Defensive | 25% | 25% | 50% |

Rule precedence:

1. Missing model signal or low regime confidence below 55% -> Cautious.
2. Confirmed action alert for two sessions -> Defensive.
3. Risk watch threshold reached -> Cautious.
4. Bearish regime -> Defensive.
5. Volatile regime -> Cautious.
6. Calm regime and score below watch threshold -> Normal.

The 60/20/20 allocation is also used as a disclosed benchmark.

---

## 10. Authentication and Security

### Authentication

- Android: email/password and Google sign-in through Credential Manager
- Web: email/password and Google popup sign-in
- Backend: Firebase Admin SDK verifies Firebase ID tokens
- Protected endpoints require a bearer token
- The backend can validate revocation and disabled accounts
- Optional verified-email enforcement is supported
- Expired or revoked sessions prompt re-authentication
- On HTTP 401, both clients retry once with a forced token refresh

### Android setup

- Package name: `com.example.marketmind`
- Firebase configuration file: `android/app/google-services.json`
- This file is git-ignored.
- Without Firebase configuration, sign-in reports setup is missing.

### Security controls

- CORS allow-list
- Trusted-host validation
- security headers
- sliding-window rate limiting
- request-body size limit
- request timeout
- bearer token redaction in logs
- structured JSON logs
- secret management instructions
- no backend secrets in `VITE_*` variables
- read-only source CSV use
- live data does not mutate source files

### Permissions

The Android app uses:

- Internet
- Network state
- Biometric authentication (optional feature)

Do not report Camera or Location as permissions unless they are actually needed and declared. They are not core requirements in the current project.

---

## 11. API Interface

| Endpoint | Authentication | Purpose |
|---|---|---|
| `GET /health` | Public | Minimal liveness probe |
| `GET /ready`, `GET /health/ready` | Public | Auth, model, and data readiness |
| `GET /data-status` | Firebase bearer token | Source/live data freshness |
| `GET /predict-risk` | Firebase bearer token | Elevated-risk score and watch/action state |
| `GET /market-regime` | Firebase bearer token | HMM regime and state posterior |
| `GET /portfolio-recommendation` | Firebase bearer token | Suggested allocation |
| `POST /portfolio-recommendation` | Firebase bearer token | Allocation comparison for supplied 100%-total holdings |
| `GET /analytics` | Firebase bearer token | Historical performance and risk analytics |
| `GET /model-performance` | Firebase bearer token | Test metrics, backtest, and provenance |
| `GET /market-overview` | Firebase bearer token | Cross-asset overview |
| `GET /prospective-evaluation` | Firebase bearer token | Frozen forward-evaluation ledger status |

The API version is `1.2.0`.

---

## 12. Live Data and Failure Behavior

Default live mode is:

- market data mode: `live`
- authentication: enabled
- live quote cache: 15 minutes
- maximum live quote age: 7 calendar days

In live mode, Yahoo Finance supplies the latest 13 model inputs. If a required symbol is missing, stale, or unavailable:

- the API fails safely;
- HTTP 503 is returned;
- stale data is not silently used.

Local mode is available for offline research. It marks local snapshot freshness explicitly and must not be presented as current live evidence.

---

## 13. Evaluation Results

### Chronological test metrics

The latest report values are:

| Model | Accuracy | Precision | Recall | F1 | ROC-AUC | PR-AUC | Brier |
|---|---:|---:|---:|---:|---:|---:|---:|
| LSTM | 0.637 | 0.153 | 0.736 | 0.253 | 0.704 | 0.239 | 0.083 |
| Logistic Regression | 0.547 | 0.127 | 0.755 | 0.217 | 0.666 | 0.135 | 0.081 |
| Random Forest | 0.200 | 0.080 | 0.818 | 0.146 | 0.512 | 0.096 | 0.114 |

Positive target rate: train 35.3%, validation 9.9%, test 8.3%.

### Two-level alert results

| Tier | Test precision | Test recall | False episodes/year | False alert sessions/year |
|---|---:|---:|---:|---:|
| Watch | 0.153 | 0.736 | 5.61 | 84.16 |
| Action | 0.194 | 0.491 | 2.81 | 42.08 |

Rolling-validation action-tier precision was 0.392 and recall was 0.611.

### Test backtest

| Strategy | Cumulative return | Maximum drawdown | Sharpe | Annualized volatility |
|---|---:|---:|---:|---:|
| Model strategy | 62.81% | -9.82% | 1.187 | 8.11% |
| Fixed 60/20/20 | 74.84% | -11.78% | 1.169 | 9.50% |

The backtest applies close-`t` signals to the next close-to-close return and charges 10 bps per unit of one-way turnover. It does not model taxes, market impact, liquidity, tracking error, or instrument-specific implementation costs.

### Accuracy limitation

- The two-tier policy was selected after reviewing earlier results on the same test period.
- The updated test metrics are post-hoc historical evidence, not independent out-of-sample confirmation.
- The final deployment models were refit on all labeled observations after test evaluation.
- Independent prospective or paper-trading evaluation is required before user-facing deployment.
- The LSTM PR-AUC dropped materially from validation 0.486 to unseen-test 0.239.
- The watch policy produced 450 false elevated-risk alerts in the unseen test period.
- The model-adjusted strategy had lower cumulative return than the 60/20/20 benchmark in the reported test period.
- No performance percentage should be presented as a guaranteed future return.

---

## 14. Testing

### Backend tests

The backend test suite has 43 named test methods across:

- API security
- Firebase token mapping
- live data caching/failure behavior
- pipeline alignment and leakage safeguards
- risk-threshold policy
- Gemini explanation behavior
- inference and current allocation
- prospective ledger behavior

The report may say tests cover these areas only if the test run was actually executed for the submitted build. Do not report a pass count unless you have run `python -m unittest discover -s tests`.

### Web tests

Five named Node tests cover:

- Firebase bearer-token attachment
- forced refresh once after 401
- auth-expired handling
- offline behavior
- HTTP 503 market-data error handling

Run `npm test` and report results only after execution.

### Android tests

The project declares JUnit and Espresso dependencies. Android unit and instrumentation test directories exist, but the source snapshot has not been verified to contain a substantial submitted test suite. Do not claim a pass count for Android tests until `[TO BE PROVIDED - command and result]`.

### Suggested test table for the report

| ID | Area | Scenario | Input/condition | Expected result | Status |
|---|---|---|---|---|---|
| TC01 | Authentication | Valid email/password | Configured Firebase account | Navigate to Dashboard | `[RUN RESULT]` |
| TC02 | Authentication | Empty login fields | Empty email/password | Validation error | `[RUN RESULT]` |
| TC03 | Authentication | Invalid credentials | Wrong password | Authentication error | `[RUN RESULT]` |
| TC04 | API security | Protected endpoint without token | No Authorization header | 401/403 rejection | `[RUN RESULT]` |
| TC05 | Live data | Missing live source | Required Yahoo symbol unavailable | HTTP 503, no stale fallback | `[RUN RESULT]` |
| TC06 | Live data | Stale live bars | Bar older than configured age | HTTP 503 | `[RUN RESULT]` |
| TC07 | Portfolio | Invalid holdings total | NIFTY + Gold + Bonds != 100 | HTTP 422 | `[RUN RESULT]` |
| TC08 | Offline | API unavailable | No network | Offline/error state | `[RUN RESULT]` |
| TC09 | Demo | Demo Mode selected | Explicit Demo toggle | Demo dashboard displayed | `[RUN RESULT]` |
| TC10 | Firebase setup | Missing `google-services.json` | File absent | Setup-required message | `[RUN RESULT]` |

---

## 15. Project Structure

```text
MarketMind/
  android/
    app/src/main/java/com/example/marketmind/
      data/       # API, cache, DTOs, repository
      domain/     # models, mapping, simulator
      ui/         # auth, dashboard, portfolio, analytics, settings
  backend/
    marketmind/  # API, auth, inference, pipeline, policy, HMM
    data/raw/    # 15 source market CSVs
    models/      # trained model artifacts
    reports/     # evaluation reports and plots
    scripts/     # data/download/evaluation utilities
    tests/       # backend unit and security tests
  frontend/
    src/         # React web application
    tests/       # web API tests
  docker-compose.yml
  README.md
```

---

## 16. Deployment and Operations

- Backend container built by `backend/Dockerfile`
- Docker Compose exposes the backend on port 8000
- Staging/production requires authentication
- Production requires HTTPS CORS origins and trusted-host configuration
- OpenAPI documentation is disabled outside development
- Source data and models should be backed up as versioned artifacts
- Prospective ledger is stored separately and must not be manually modified
- Readiness endpoint verifies auth, models, and data
- Liveness endpoint does not make external calls
- Upstream market-data outages fail closed
- Credentials must be rotated if compromised

---

## 17. Figures and Screenshots Needed

The PDF should include only genuine artifacts. Suggested sections:

### Chapter 3

- System architecture diagram: create from the architecture section
- Use case diagram: actors = authenticated User and external systems; use cases = sign in, view dashboard, view regime, simulate portfolio, view analytics, configure settings
- Sequence or DFD: authentication → API token verification → model inference → allocation response
- Database design: only if an application database is described; in this project, the primary data stores are local source CSVs, model artifacts, DataStore preferences, Firebase Auth, and the prospective ledger

### Chapter 4

- Navigation flow: Authentication → Dashboard → Portfolio/Analytics/Model Lab
- Wireframes or design screenshots for Authentication, Dashboard, Portfolio, and Settings
- State no fabricated input or personal data

### Chapter 6

Use real screenshots only:

1. Splash/login
2. Invalid login validation
3. Dashboard after successful login
4. Portfolio with current/suggested allocations
5. What-if portfolio simulation
6. Analytics/performance view
7. Model Lab
8. Offline/live-data error state

For each figure, include:

- figure number;
- descriptive caption;
- 2-4 lines explaining what is shown;
- which objective it satisfies.

Do not use IDE screenshots or mockups in Chapter 6.

---

## 18. Literature Survey Guidance

The report requires 6-10 authoritative sources. This file does not claim a set of verified literature entries.

Before writing the literature section:

1. Search IEEE Xplore, Springer, ACM, Elsevier, or an institutional library.
2. Use sources from approximately the last five years where relevant.
3. Prefer peer-reviewed work on LSTM for financial time series, HMM market regimes, portfolio/risk management, or mobile financial decision-support apps.
4. Include the official Firebase, Android, FastAPI, TensorFlow, scikit-learn, hmmlearn, and Yahoo Finance documentation as technical references if cited.
5. Do not cite blogs, YouTube, ChatGPT, Wikipedia, or Medium as literature.
6. Use IEEE citation style and cite every reference at least once in the report.

Suggested search themes:

- LSTM for stock market crisis prediction
- HMM-based financial market regime detection
- machine-learning risk scoring and calibration
- cross-asset portfolio allocation
- mobile financial decision-support systems
- cybersecurity in Firebase-backed mobile applications

---

## 19. UN Sustainable Development Goals

A strong report mapping is:

- **SDG 8: Decent Work and Economic Growth**
- Relevant target: **Target 8.10 - Strengthen domestic financial institutions and encourage access to financial services**

Justification:

- MarketMind exposes market-risk and cross-asset allocation information through a mobile/web decision-support interface.
- It can improve financial awareness and help users understand risk.
- It is not a substitute for licensed financial advice and must not be represented as a guaranteed investment outcome.

One or two SDGs are sufficient.

---

## 20. Complex Engineering Problem Mapping

Use the Washington Accord/NBA WP attributes only where supported.

| WP | Attribute | Project evidence |
|---|---|---|
| WP1 | Depth of knowledge required | Time-series engineering, LSTM, HMMs, authentication, REST, mobile development, and portfolio policy |
| WP2 | Conflicting requirements | Real-time updates versus low data usage and battery use; precision versus recall; security versus usability |
| WP3 | Depth of analysis required | Chronological partitions, rolling thresholds, feature leakage checks, test/backtest comparison |
| WP4 | Familiarity of issues | Intermittent connectivity, stale live feeds, missing market data, wrong API credentials, revoked sessions |
| WP5 | Applicable codes and standards | Material Design/accessibility concepts, Android security practices, HTTP/HTTPS, Firebase security, privacy controls |
| WP6 | Stakeholder involvement | Students/users, project team, faculty guide, app/deployment administrator, Firebase/market-data providers |
| WP7 | Interdependence | Authentication, live data, model artifacts, LSTM/HMM outputs, policy, UI, and analytics are dependent on each other |

Do not claim all seven without justification. WP1 is the minimum mandatory attribute in the template.

The problem is complex because no single obvious solution satisfies conflicting accuracy, refresh, security, usability, privacy, and financial-risk constraints. The design uses bounded policies, explicit failure states, leakage safeguards, and transparent limitations rather than presenting model output as guaranteed truth.

---

## 21. Limitations and Future Enhancements

### Current limitations

- Historical test evidence is post-hoc and not independent forward confirmation.
- The final deployment model is refit after test evaluation.
- Sigmoid outputs are uncalibrated risk scores.
- Precision is limited in the watch tier.
- Backtest does not model taxes, slippage, liquidity, or fund tracking error.
- The app is Android plus web rather than iOS.
- Current implementation is a research prototype.
- Gilt, gold, and NIFTY proxies may not exactly represent a user's real funds.
- The report must not claim guaranteed return or autonomous trading.

### Realistic future enhancements

1. Add an independent forward-only/paper-trading evaluation period.
2. Improve probability calibration and calibrate only on untouched validation data.
3. Add iOS support or an adaptive shared mobile experience.
4. Add offline caching with stronger freshness labels and retry controls.
5. Add multilingual support for Indian users.
6. Add explainable feature contribution summaries.
7. Add instrument-specific fund proxies, taxes, liquidity, and tracking costs.
8. Add alert preferences and notification controls.
9. Improve prospective monitoring, model drift detection, and automated rollback.
10. Add a formal privacy policy and app-store deployment compliance checklist.

---

## 22. Abstract Draft Context

Use approximately 150-250 words.

Draft structure:

1. Problem: investors lack a mobile system that combines cross-asset risk and regime signals.
2. Objective: develop a secure mobile/web decision-support application.
3. Technologies: Android/Kotlin/Jetpack Compose, React/TypeScript, FastAPI, Firebase, TensorFlow/Keras, hmmlearn.
4. Method: align 15 market datasets, engineer causal features, train LSTM and HMM models, apply a bounded portfolio policy, and expose results through authenticated clients.
5. Key result: report only verified test/build outcomes. Example metrics may be included as historical post-hoc evidence, not future guarantees.
6. Limitation and SDG: research-only, no independent forward confirmation, SDG 8/Target 8.10 if justified.

Keywords: Mobile Application, Market Risk, LSTM, Hidden Markov Model, Firebase, FastAPI, Portfolio Allocation

---

## 23. Report Generation Instructions

When producing the PDF content, use the following chapter sequence:

1. Introduction
2. Literature Survey and Tools and Technologies
3. System Architecture
4. User Interface Design
5. Implementation
6. Results
7. Conclusion and Future Enhancement
8. References

Do not include made-up:

- student names;
- USNs;
- faculty name;
- student survey count;
- test pass count;
- Android device model;
- response-time measurements;
- app size;
- screenshots;
- citations.

Before final delivery, verify:

- every chapter starts on the template's intended page style;
- all figures and tables are numbered consistently;
- no table or figure is referenced before it appears;
- every citation is in the References section;
- every claim is supported by this file or the actual repository;
- the abstract is in past tense and 150-250 words;
- the report explicitly says the system is research-only;
- live performance and historical backtest results are not confused.
