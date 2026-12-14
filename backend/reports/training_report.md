# Market crisis model evaluation

- Model version: `1.2.0`
- Training date (UTC): 2026-12-09T17:29:14.335587+00:00
- Source datasets used: 15 (all local CSVs)
- Labeled years used for final deployment refit: 1990 to 2026
- Final deployment LSTM label range: 1990-11-01 to 2026-11-12
- Final deployment HMM feature range ends: 2026-11-27
- Train: 1990-11-01 to 2016-02-08
- Validation: 2016-02-23 to 2021-06-23
- Unseen test: 2021-07-08 to 2026-11-12
- Test metrics and backtest are computed before the post-evaluation full-history deployment refit.
- Positive target rate: train 35.3%; validation 9.9%; test 8.3%
- LSTM sequence length: 20 trading sessions
- Risk-watch threshold: 0.1902
- Action threshold: 0.2268, sustained for 2 consecutive sessions
- Thresholds: Median of three expanding chronological validation folds; watch uses F1 and action uses F0.5, constrained to be no lower than watch.

## Chronological test metrics

The LSTM row uses the risk-watch threshold; sustained action-tier results are shown separately below. Baselines use their validation-selected F2 thresholds.

| Model | Accuracy | Precision | Recall | F1 | ROC-AUC | PR-AUC | Brier |
|---|---:|---:|---:|---:|---:|---:|---:|
| LSTM | 0.637 | 0.153 | 0.736 | 0.253 | 0.704 | 0.239 | 0.083 |
| Logistic Regression | 0.547 | 0.127 | 0.755 | 0.217 | 0.666 | 0.135 | 0.081 |
| Random Forest | 0.200 | 0.080 | 0.818 | 0.146 | 0.512 | 0.096 | 0.114 |

## Two-level alert policy

Validation thresholds were selected by expanding chronological folds. The watch tier uses F1 to balance precision and recall; the action tier uses F0.5 to favor precision and requires consecutive-session confirmation.

| Tier | Threshold | Test precision | Test recall | False episodes/year | False alert sessions/year |
|---|---:|---:|---:|---:|---:|
| Watch | 0.1902 | 0.153 | 0.736 | 5.61 | 84.16 |
| Action | 0.2268 | 0.194 | 0.491 | 2.81 | 42.08 |

Rolling-validation action-tier precision: 0.392; recall: 0.611; false alert episodes/year: 1.12.

## Test-period backtest

| Strategy | Cumulative return | Max drawdown | Sharpe | Annualized volatility |
|---|---:|---:|---:|---:|
| Model strategy | 62.81% | -9.82% | 1.187 | 8.11% |
| Fixed 60/20/20 | 74.84% | -11.78% | 1.169 | 9.50% |

Transaction cost: 10 bps per unit of one-way turnover.

## HMM states

| Regime | Observations | Mean daily NIFTY log return | Mean annualized 7-day volatility |
|---|---:|---:|---:|
| Calm | 1880 | 0.00125 | 0.155 |
| Volatile | 2628 | 0.00048 | 0.177 |
| Bearish | 1635 | -0.00024 | 0.381 |

## Bearish-regime test days

| Portfolio | Conditional cumulative return | Conditional max drawdown |
|---|---:|---:|
| Model strategy | 10.30% | -6.78% |
| Fixed 60/20/20 | 18.30% | -8.02% |

These conditional summaries compound only returns on dates whose close-time HMM signal was Bearish; they are not a contiguous holding-period return.

Confusion matrices use row order actual [Normal, Elevated] and column order predicted [Normal, Elevated].
The `confusion_matrices.png` artifact plots each unseen-test confusion matrix; numeric counts are included in `model_evaluation.json`.
The `calibration_curve.png` artifact and Brier score summarize the class-weighted sigmoid score's test-set calibration; probabilities are not calibrated.

## Limitations observed from this run

- Research prototype; historical results do not guarantee future performance.
- The three-asset backtest uses NIFTY returns, GoldBeES when available (otherwise gold futures converted with USD/INR), and gilt ETF returns (otherwise historical gilt-fund NAV); proxy changes and source-specific tracking differences limit comparability.
- Backtest uses daily close observations and a fixed 10 bps one-way turnover cost; taxes, liquidity, slippage, and fund tracking error are not modeled.
- The backtest starts with a 60/20/20 portfolio and uses close-t signals for the next close-to-close return.
- The class-weighted sigmoid output is an uncalibrated risk score; Brier score and a test calibration curve are reported.
- The final deployment artifacts are refit on all labeled observations through the latest available year after the untouched test evaluation. Reported test metrics are from the pre-refit model; in-sample historical scores from the full-data artifact are not independent performance evidence.
- The precision-oriented threshold policy was adopted after reviewing earlier results on this same test period; updated test metrics are a post-hoc iteration, not independent confirmation. Collect a new forward or paper-trading evaluation period before any user-facing deployment.
- The preprocessing audit marked isolated extreme reversal records as unavailable without changing source files: {'goldbees.csv': 2, 'niftybees.csv': 2}.
- LSTM validation PR-AUC (0.486) and unseen-test PR-AUC (0.239) differ materially; the test-period result may reflect market-regime distribution shift and requires rolling validation.
- At the validation-selected F1 watch threshold, the LSTM produced 450 false elevated-risk alerts on the unseen test period; precision is limited.
- The model-adjusted strategy had lower cumulative return than the fixed 60/20/20 benchmark on this unseen test period.

This is a research prototype, not investment advice. It does not guarantee returns.
