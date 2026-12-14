export type DataFreshness = {
  mode?: string
  state?: string
  freshness_status?: string
  is_stale?: boolean
  age_days?: number | null
  source_status?: string
  failure_reason?: string | null
}

export type RiskResponse = {
  model_version?: string
  training_date_utc?: string
  data_as_of?: string
  data_freshness?: DataFreshness
  calibration_status?: string
  evaluation_status?: string
  risk_probability?: number
  risk_threshold?: number
  risk_watch_threshold?: number
  risk_action_threshold?: number
  risk_level?: string
  risk_tier?: string
  risk_action_confirmed?: boolean
  sequence_length?: number
  action_persistence_sessions?: number
  explanation?: string
  timestamp?: string
  ai_explanation_status?: string
  ai_explanation?: string | null
  ai_explanation_error?: string | null
  history?: Array<{
    timestamp: number
    probability: number
    source?: string
  }>
  history_provenance?: string
  disclaimer?: string
}

export type RegimeResponse = {
  model_version?: string
  data_as_of?: string
  data_freshness?: DataFreshness
  regime?: string
  confidence?: number
  description?: string
  timestamp?: string
  probabilities?: Record<string, number>
  disclaimer?: string
}

export type PortfolioResponse = {
  model_version?: string
  data_as_of?: string
  data_freshness?: DataFreshness
  strategy?: string
  explanation?: string
  risk_exposure?: string
  regime?: string
  regime_confidence?: number
  current_allocation_source?: string
  timestamp?: string
  allocations?: Array<{
    asset_id: string
    asset_name?: string
    current_pct?: number
    suggested_pct: number
    difference_pct?: number
  }>
  disclaimer?: string
}

export type DataStatus = {
  mode?: string
  provider?: string
  state?: string
  freshness_status?: string
  is_stale?: boolean
  age_days?: number | null
  max_age_days?: number
  updated_at_utc?: string
  provider_as_of?: string
  model_as_of?: string
  model_version?: string
  local_only_assets?: string[]
  local_only_as_of?: Record<string, string | null>
  stale_local_only_assets?: string[]
  failure_reason?: string | null
  persistence?: string
}

export type ModelMetrics = {
  accuracy?: number
  precision?: number
  recall?: number
  f1?: number
  roc_auc?: number
  pr_auc?: number
  brier_score?: number
}

export type ModelPerformance = {
  model_version?: string
  training_date_utc?: string
  evaluation_status?: string
  calibration_status?: string
  evaluation_provenance?: {
    evaluation_kind?: string
    is_independent_out_of_sample?: boolean
    prospective_evaluation_completed?: boolean
    prospective_status?: string
    prospective_matured_observations?: number
    reason?: string
  }
  prospective_evaluation?: {
    status?: string
    matured_observations?: number
    pending_observations?: number
    sufficient_sample?: boolean
    note?: string
  }
  calibration?: {
    is_calibrated?: boolean
    calibration_method?: string
    brier_score?: number | null
    sample_count?: number
    bins?: Array<{
      mean_predicted_score: number
      observed_event_rate: number
    }>
    note?: string
  }
  lstm?: {
    sequence_length?: number
    units?: number
    watch_threshold?: number
    action_threshold?: number
    action_persistence_sessions?: number
  }
  date_ranges?: {
    train_start?: string
    train_end?: string
    validation_start?: string
    validation_end?: string
    test_start?: string
    test_end?: string
  }
  model_comparison?: Record<
    string,
    {
      validation?: ModelMetrics
      test?: ModelMetrics
    }
  >
  backtest?: {
    transaction_cost_bps_one_way?: number
    strategy?: {
      cumulative_return?: number
      max_drawdown?: number
      sharpe_ratio?: number
      annualized_volatility?: number
      observations?: number
    }
    fixed_60_20_20_benchmark?: {
      cumulative_return?: number
      max_drawdown?: number
      sharpe_ratio?: number
      annualized_volatility?: number
      observations?: number
    }
  }
  warnings?: string[]
}

export type DashboardBundle = {
  risk: RiskResponse
  regime: RegimeResponse
  portfolio: PortfolioResponse
  status: DataStatus
  performance: ModelPerformance
}
