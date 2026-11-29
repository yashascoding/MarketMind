# MarketMind contributor guide

## Project purpose

MarketMind is an academic market-risk research prototype with a Python model/API and an Android Kotlin/XML client. It is not investment advice and must not imply guaranteed crisis predictions or returns.

## Repository map

- `marketmind/`: data alignment, causal feature engineering, training, inference, HMM regimes, and allocation policy.
- `data/raw/`: local source CSVs. Do not silently alter or overwrite these files.
- `models/`: generated deployment artifacts and preprocessing metadata.
- `reports/`: generated audit, evaluation, and backtest outputs.
- `tests/`: Python unit tests.
- `app/src/main/`: Android app source, XML resources, Retrofit DTOs, cache, and UI.

## Important model constraints

- Keep time-series splits chronological and purge the forward-label horizon at split boundaries.
- Features must use information available at the prediction close. Foreign market closes and other lagged sources must remain lagged as defined in `marketmind/pipeline.py`.
- Fit imputers/scalers only on the relevant training period; persist matching preprocessing with the models.
- Historical regime inference must use the causal forward filter, not full-sequence smoothing.
- Preserve uncertainty and limitations in API/UI copy. Do not describe weighted sigmoid scores as calibrated probabilities.
- Allocation weights must be nonnegative and total 100%. Keep assumptions and transaction-cost limitations documented.

## Development workflow

- Python: use Python 3.12+ and install `requirements.txt` in a virtual environment.
- Retrain explicitly with `python -m marketmind.train`; API requests must not trigger training.
- Run Python checks with `python -m unittest discover -s tests` after relevant changes.
- Android: open the root project in Android Studio or use `./gradlew :app:assembleDebug` and `./gradlew :app:testDebugUnitTest` where the Android SDK and Gradle dependencies are installed.
- Do not add generated virtual environments, local SDK configuration, Firebase configuration, signing keys, or credentials to version control.

## API and Android integration

- FastAPI is defined in `marketmind/api.py`; keep endpoint response shapes synchronized with `app/src/main/java/com/example/marketmind/data/dto/` and `MarketMappers.kt`.
- `marketmind/live_data.py` performs best-effort delayed daily quote updates; retain local history on per-symbol failures and keep provider freshness/status visible to clients. Do not present this as exchange-grade real-time streaming.
- The default Android emulator backend URL is `http://10.0.2.2:8000/`. Physical devices need a reachable host URL; deployed hosts should use HTTPS.
- Demo data must remain an explicitly enabled demo mode and must not be represented as live model output.
- Firebase Authentication is optional for backend market data and currently gates only Android sign-in/signup.

## Change expectations

- Prefer focused changes that fit the existing Python package and Kotlin/XML architecture.
- Update `README.md` when setup, endpoints, project behavior, or demonstration steps change.
- Avoid committing secrets, private user portfolio data, or personally identifiable information.
