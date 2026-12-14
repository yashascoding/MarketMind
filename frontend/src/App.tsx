import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react'
import type { User } from 'firebase/auth'
import {
  Activity,
  AlertTriangle,
  Database,
  LogIn,
  LogOut,
  RefreshCw,
  ShieldAlert,
  SlidersHorizontal,
  TrendingUp,
  WifiOff,
} from 'lucide-react'
import { ApiError, createApiClient } from './lib/api'
import { DEMO_DASHBOARD } from './lib/demoData'
import {
  formatFirebaseAuthError,
  getFirebaseIdToken,
  isFirebaseConfigured,
  registerWithEmail,
  signInWithEmail,
  signInWithGooglePopup,
  signOutFirebase,
  subscribeAuth,
} from './lib/firebase'
import type { DashboardBundle, PortfolioResponse } from './lib/types'

export default function App() {
  const firebaseConfigured = isFirebaseConfigured()
  const [user, setUser] = useState<User | null>(null)
  const [authReady, setAuthReady] = useState(!firebaseConfigured)
  const [demoMode, setDemoMode] = useState(false)
  const [online, setOnline] = useState(() =>
    typeof navigator !== 'undefined' ? navigator.onLine : true,
  )

  // Auth form state
  const [isSignUp, setIsSignUp] = useState(false)
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [authError, setAuthError] = useState('')
  const [authBusy, setAuthBusy] = useState(false)

  // Dashboard telemetry state
  const [bundle, setBundle] = useState<DashboardBundle | null>(null)
  const [loading, setLoading] = useState(false)
  const [apiError, setApiError] = useState<ApiError | null>(null)

  // Interactive holdings simulation
  const [simNifty, setSimNifty] = useState(60)
  const [simGold, setSimGold] = useState(20)
  const [simBonds, setSimBonds] = useState(20)
  const [simResult, setSimResult] = useState<PortfolioResponse | null>(null)
  const [simError, setSimError] = useState('')
  const [simBusy, setSimBusy] = useState(false)

  const apiClient = useMemo(
    () =>
      createApiClient({
        getToken: getFirebaseIdToken,
        isOnline: () => (typeof navigator !== 'undefined' ? navigator.onLine : true),
      }),
    [],
  )

  useEffect(() => {
    const onOnline = () => setOnline(true)
    const onOffline = () => setOnline(false)
    window.addEventListener('online', onOnline)
    window.addEventListener('offline', onOffline)
    return () => {
      window.removeEventListener('online', onOnline)
      window.removeEventListener('offline', onOffline)
    }
  }, [])

  useEffect(() => {
    const unsubscribe = subscribeAuth((nextUser) => {
      setUser(nextUser)
      setAuthReady(true)
      if (!nextUser) {
        setBundle((current) => (demoMode ? current : null))
        setSimResult(null)
      }
    })
    return unsubscribe
  }, [demoMode])

  const enableDemoMode = useCallback(() => {
    setDemoMode(true)
    setBundle(DEMO_DASHBOARD)
    setApiError(null)
    setSimResult(null)
    setLoading(false)
  }, [])

  const loadDashboard = useCallback(async () => {
    if (demoMode) {
      setBundle(DEMO_DASHBOARD)
      setApiError(null)
      setLoading(false)
      return
    }
    if (!user) {
      setBundle(null)
      setLoading(false)
      return
    }

    setLoading(true)
    setApiError(null)
    try {
      const next = await apiClient.fetchDashboard()
      setBundle(next)
      setSimResult(null)
    } catch (cause) {
      setBundle(null)
      if (cause instanceof ApiError) {
        setApiError(cause)
      } else {
        setApiError(
          new ApiError(
            'unavailable',
            cause instanceof Error ? cause.message : 'Could not reach the API.',
          ),
        )
      }
    } finally {
      setLoading(false)
    }
  }, [apiClient, demoMode, user])

  useEffect(() => {
    if (!authReady) return
    if (demoMode || !user) return
    let active = true
    Promise.resolve()
      .then(() => {
        if (!active) return
        setLoading(true)
        setApiError(null)
        return apiClient.fetchDashboard()
      })
      .then((next) => {
        if (!active || !next) return
        setBundle(next)
        setSimResult(null)
      })
      .catch((cause: unknown) => {
        if (!active) return
        setBundle(null)
        if (cause instanceof ApiError) {
          setApiError(cause)
        } else {
          setApiError(
            new ApiError(
              'unavailable',
              cause instanceof Error ? cause.message : 'Could not reach the API.',
            ),
          )
        }
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [apiClient, authReady, demoMode, user])

  async function handleAuthSubmit(event: FormEvent) {
    event.preventDefault()
    setAuthError('')
    setAuthBusy(true)
    try {
      if (isSignUp) {
        await registerWithEmail(email, password)
      } else {
        await signInWithEmail(email, password)
      }
      setDemoMode(false)
      setPassword('')
    } catch (cause) {
      setAuthError(formatFirebaseAuthError(cause))
    } finally {
      setAuthBusy(false)
    }
  }

  async function handleGoogleSignIn() {
    setAuthError('')
    setAuthBusy(true)
    try {
      await signInWithGooglePopup()
      setDemoMode(false)
    } catch (cause) {
      setAuthError(formatFirebaseAuthError(cause))
    } finally {
      setAuthBusy(false)
    }
  }

  async function handleSignOut() {
    await signOutFirebase()
    setDemoMode(false)
    setBundle(null)
    setSimResult(null)
    setApiError(null)
  }

  async function handleSimulatePortfolio(event: FormEvent) {
    event.preventDefault()
    setSimError('')
    const sum = simNifty + simGold + simBonds
    if (Math.abs(sum - 100) > 1e-6) {
      setSimError(`Weights must sum to 100% (currently ${sum.toFixed(1)}%).`)
      return
    }
    if (demoMode) {
      const regime = (bundle?.regime.regime ?? 'Volatile').toLowerCase()
      const target =
        regime === 'bearish'
          ? { nifty50: 25, gold: 25, bonds: 50, strategy: 'Defensive' }
          : regime === 'calm'
            ? { nifty50: 60, gold: 20, bonds: 20, strategy: 'Normal' }
            : { nifty50: 40, gold: 25, bonds: 35, strategy: 'Cautious' }
      setSimResult({
        strategy: target.strategy,
        current_allocation_source: 'demo_user_supplied',
        explanation: `Demo simulation against ${bundle?.regime.regime ?? 'Volatile'} regime.`,
        allocations: [
          { asset_id: 'nifty50', asset_name: 'NIFTY 50', current_pct: simNifty, suggested_pct: target.nifty50, difference_pct: target.nifty50 - simNifty },
          { asset_id: 'gold', asset_name: 'Gold (GoldBeES)', current_pct: simGold, suggested_pct: target.gold, difference_pct: target.gold - simGold },
          { asset_id: 'bonds', asset_name: 'Indian gilt ETF', current_pct: simBonds, suggested_pct: target.bonds, difference_pct: target.bonds - simBonds },
        ],
      })
      return
    }

    setSimBusy(true)
    try {
      const result = await apiClient.simulatePortfolio({
        nifty50: simNifty,
        gold: simGold,
        bonds: simBonds,
      })
      setSimResult(result)
    } catch (cause) {
      setSimError(
        cause instanceof Error ? cause.message : 'Could not run portfolio simulation.',
      )
    } finally {
      setSimBusy(false)
    }
  }

  const activePortfolio = simResult ?? bundle?.portfolio
  const risk = bundle?.risk
  const regime = bundle?.regime
  const status = bundle?.status
  const performance = bundle?.performance

  const isStaleOrLocal = Boolean(
    status?.is_stale ||
      status?.freshness_status === 'degraded_local_only' ||
      status?.mode === 'local',
  )

  const modeBadgeLabel = demoMode
    ? 'DEMO SAMPLE DATA'
    : !online
      ? 'OFFLINE'
      : apiError
        ? 'API UNAVAILABLE'
        : status?.mode === 'local'
          ? 'LOCAL SNAPSHOT'
          : status?.mode === 'live'
            ? 'LIVE TELEMETRY'
            : user
              ? 'AUTHENTICATED'
              : 'SIGN IN REQUIRED'

  return (
    <main className="shell">
      <nav aria-label="Primary navigation">
        <div className="brand">
          <span className="brandMark" aria-hidden="true">M</span>
          <span>MarketMind</span>
          <span className="versionTag">
            v{performance?.model_version ?? risk?.model_version ?? '1.2.0'}
          </span>
        </div>
        <div className="navActions">
          {(user || demoMode) && (
            <button
              className="refresh"
              onClick={() => void loadDashboard()}
              disabled={loading}
              aria-label="Refresh market telemetry"
            >
              <RefreshCw size={16} className={loading ? 'spin' : ''} />
              {loading ? 'Loading...' : 'Refresh'}
            </button>
          )}
          {user ? (
            <button
              className="secondaryBtn"
              onClick={() => void handleSignOut()}
              aria-label="Sign out"
            >
              <LogOut size={15} />
              Sign out
            </button>
          ) : demoMode ? (
            <button
              className="secondaryBtn"
              onClick={() => {
                setDemoMode(false)
                setBundle(null)
              }}
            >
              Exit Demo
            </button>
          ) : null}
        </div>
      </nav>

      <header className="hero">
        <div>
          <p className="eyebrow">RESEARCH MARKET-RISK INTELLIGENCE</p>
          <h1>Quantitative drawdown &amp; regime telemetry.</h1>
          <p className="subtitle">
            Research prototype combining cross-asset LSTM stress scores, causal HMM regimes, and
            bounded allocation rules. Not personalized financial advice or a return guarantee.
          </p>
        </div>
        <div className="statusPill" role="status" aria-live="polite">
          <span className={apiError || !online || demoMode ? 'dot warn' : 'dot'} />
          {modeBadgeLabel}
        </div>
      </header>

      {!online && (
        <div className="banner warnBanner" role="alert">
          <WifiOff size={18} aria-hidden="true" />
          <div>
            <strong>Network offline.</strong> Live market telemetry cannot be fetched while offline.
            MarketMind never fabricates live predictions from disconnected sessions.
          </div>
        </div>
      )}

      {demoMode && (
        <div className="banner infoBanner" role="status">
          <AlertTriangle size={18} aria-hidden="true" />
          <div>
            <strong>Demo Sample Mode active.</strong> Displaying representative sample outputs for UI
            review only—not live market prices or authenticated API responses.
          </div>
        </div>
      )}

      {!demoMode && !user && authReady && (
        <section className="authSection" aria-label="Authentication">
          <article className="card authCard">
            <header>
              <span>
                <LogIn size={18} aria-hidden="true" />
                {isSignUp ? 'Create MarketMind Account' : 'Sign in to Live Telemetry'}
              </span>
              <b>Firebase Auth</b>
            </header>

            {!firebaseConfigured ? (
              <div className="stack">
                <p className="muted">
                  Firebase Web SDK environment variables (<code>VITE_FIREBASE_API_KEY</code>,{' '}
                  <code>VITE_FIREBASE_AUTH_DOMAIN</code>, <code>VITE_FIREBASE_PROJECT_ID</code>,{' '}
                  <code>VITE_FIREBASE_APP_ID</code>) are not configured in this build. Live API
                  routes require a verified Firebase ID token.
                </p>
                <button
                  type="button"
                  className="primaryBtn"
                  onClick={enableDemoMode}
                >
                  Open Sample Demo Mode
                </button>
              </div>
            ) : (
              <form className="stack" onSubmit={(e) => void handleAuthSubmit(e)}>
                <label className="field">
                  <span>Email address</span>
                  <input
                    type="email"
                    required
                    autoComplete="email"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    disabled={authBusy}
                    placeholder="researcher@example.com"
                  />
                </label>
                <label className="field">
                  <span>Password</span>
                  <input
                    type="password"
                    required
                    minLength={8}
                    autoComplete={isSignUp ? 'new-password' : 'current-password'}
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    disabled={authBusy}
                    placeholder="At least 8 characters"
                  />
                </label>

                {authError && (
                  <div className="error" role="alert">
                    <ShieldAlert size={16} aria-hidden="true" />
                    <span>{authError}</span>
                  </div>
                )}

                <div className="buttonRow">
                  <button type="submit" className="primaryBtn" disabled={authBusy}>
                    {authBusy
                      ? 'Authenticating...'
                      : isSignUp
                        ? 'Create Account'
                        : 'Sign In'}
                  </button>
                  <button
                    type="button"
                    className="secondaryBtn"
                    disabled={authBusy}
                    onClick={() => void handleGoogleSignIn()}
                  >
                    Continue with Google
                  </button>
                  <button
                    type="button"
                    className="ghostBtn"
                    disabled={authBusy}
                    onClick={enableDemoMode}
                  >
                    Explore Demo Mode
                  </button>
                </div>

                <button
                  type="button"
                  className="linkBtn"
                  onClick={() => {
                    setIsSignUp((prev) => !prev)
                    setAuthError('')
                  }}
                >
                  {isSignUp
                    ? 'Already have an account? Sign in'
                    : 'Need an account? Create one'}
                </button>
              </form>
            )}
          </article>
        </section>
      )}

      {!demoMode && user && apiError && (
        <div className="errorCard" role="alert">
          <div className="errorHeader">
            <ShieldAlert size={20} aria-hidden="true" />
            <strong>
              {apiError.code === 'auth_expired'
                ? 'Session Expired'
                : apiError.code === 'forbidden'
                  ? 'Access Denied'
                  : apiError.code === 'offline'
                    ? 'Connection Offline'
                    : 'Telemetry Unavailable'}
            </strong>
          </div>
          <p>{apiError.message}</p>
          <div className="buttonRow">
            {apiError.code === 'auth_expired' || apiError.code === 'auth_required' ? (
              <button
                type="button"
                className="primaryBtn"
                onClick={() => void handleSignOut()}
              >
                Sign In Again
              </button>
            ) : (
              <button
                type="button"
                className="primaryBtn"
                onClick={() => void loadDashboard()}
              >
                Retry Connection
              </button>
            )}
            <button
              type="button"
              className="secondaryBtn"
              onClick={enableDemoMode}
            >
              Switch to Sample Demo
            </button>
          </div>
        </div>
      )}

      {loading && (user || demoMode) && (
        <section className="grid" aria-busy="true" aria-label="Loading market telemetry">
          <div className="card skeletonCard" />
          <div className="card skeletonCard" />
          <div className="card portfolio skeletonCard" />
        </section>
      )}

      {!loading && !apiError && bundle && (
        <>
          {isStaleOrLocal && (
            <div className="banner warnBanner" role="status">
              <Database size={18} aria-hidden="true" />
              <div>
                <strong>
                  {status?.mode === 'local'
                    ? 'Static Local CSV Mode'
                    : 'Degraded / Stale Input Notice'}
                  :
                </strong>{' '}
                Data as of <code>{status?.model_as_of ?? risk?.data_as_of ?? '--'}</code>
                {typeof status?.age_days === 'number' ? ` (${status.age_days}d old)` : ''}.{' '}
                {status?.stale_local_only_assets && status.stale_local_only_assets.length > 0
                  ? `Local-only inputs unavailable past 7d alignment tolerance: ${status.stale_local_only_assets.join(', ')}.`
                  : 'Verify live Yahoo Finance bars before evaluating recent sessions.'}
              </div>
            </div>
          )}

          <section className="grid" aria-label="Live risk and allocation telemetry">
            <article className="card riskCard">
              <header>
                <span>
                  <Activity size={18} aria-hidden="true" /> Uncalibrated Stress Score
                </span>
                <b>{risk?.risk_tier ?? 'Unavailable'}</b>
              </header>
              <div className="gauge">
                <div className="gaugeValue">
                  {risk?.risk_probability !== undefined
                    ? `${risk.risk_probability.toFixed(1)}%`
                    : '--'}
                </div>
                <div className="track" role="progressbar" aria-valuenow={risk?.risk_probability ?? 0} aria-valuemin={0} aria-valuemax={100}>
                  <div
                    style={{
                      width: `${Math.min(Math.max(risk?.risk_probability ?? 0, 0), 100)}%`,
                    }}
                  />
                </div>
              </div>
              <p className="thresholdMeta">
                Watch (F1): {risk?.risk_watch_threshold?.toFixed(1) ?? '--'}% · Action (F0.5,{' '}
                {risk?.action_persistence_sessions ?? 2}d):{' '}
                {risk?.risk_action_threshold?.toFixed(1) ?? '--'}% · Confirmed:{' '}
                {risk?.risk_action_confirmed ? 'Yes' : 'No'}
              </p>
              <p>
                {risk?.ai_explanation ??
                  risk?.explanation ??
                  'No explanation was returned for this signal.'}
              </p>
              <p className="muted small">
                AI narrative status: <code>{risk?.ai_explanation_status ?? 'unavailable'}</code>
                {risk?.ai_explanation_error ? ` (${risk.ai_explanation_error})` : ''}
              </p>
            </article>

            <article className="card">
              <header>
                <span>
                  <TrendingUp size={18} aria-hidden="true" /> Causal HMM Regime
                </span>
                <b>{regime?.data_as_of ?? risk?.data_as_of ?? '--'}</b>
              </header>
              <div className="regime">{regime?.regime ?? 'Unavailable'}</div>
              <p>
                Filtered posterior share:{' '}
                {regime?.confidence !== undefined ? `${regime.confidence.toFixed(1)}%` : '--'}
              </p>
              {regime?.probabilities && (
                <ul className="probList">
                  {Object.entries(regime.probabilities).map(([name, val]) => (
                    <li key={name}>
                      <span>{name}</span>
                      <b>{val.toFixed(1)}%</b>
                    </li>
                  ))}
                </ul>
              )}
            </article>

            <article className="card portfolio">
              <header>
                <span>Policy Allocation Suggestion</span>
                <b>{activePortfolio?.strategy ?? 'Unavailable'}</b>
              </header>
              {activePortfolio?.allocations && activePortfolio.allocations.length > 0 ? (
                <div className="allocation">
                  {activePortfolio.allocations.map((item) => (
                    <Allocation
                      key={item.asset_id}
                      label={item.asset_name ?? item.asset_id}
                      current={item.current_pct}
                      value={item.suggested_pct}
                      className={
                        item.asset_id === 'nifty50'
                          ? 'nifty'
                          : item.asset_id === 'gold'
                            ? 'gold'
                            : 'bonds'
                      }
                    />
                  ))}
                </div>
              ) : (
                <p className="muted">No allocation weights returned.</p>
              )}
              <p>{activePortfolio?.explanation ?? ''}</p>
              <p className="muted small">
                Baseline: <code>{activePortfolio?.current_allocation_source ?? '--'}</code>
              </p>

              <form className="simForm" onSubmit={(e) => void handleSimulatePortfolio(e)}>
                <div className="simHeader">
                  <SlidersHorizontal size={15} aria-hidden="true" />
                  <span>Compare Against Your Current Weights (must total 100%)</span>
                </div>
                <div className="simInputs">
                  <label>
                    <span>NIFTY 50 (%)</span>
                    <input
                      type="number"
                      min={0}
                      max={100}
                      step={1}
                      value={simNifty}
                      onChange={(e) => setSimNifty(Number(e.target.value))}
                    />
                  </label>
                  <label>
                    <span>Gold (%)</span>
                    <input
                      type="number"
                      min={0}
                      max={100}
                      step={1}
                      value={simGold}
                      onChange={(e) => setSimGold(Number(e.target.value))}
                    />
                  </label>
                  <label>
                    <span>Bonds (%)</span>
                    <input
                      type="number"
                      min={0}
                      max={100}
                      step={1}
                      value={simBonds}
                      onChange={(e) => setSimBonds(Number(e.target.value))}
                    />
                  </label>
                  <button type="submit" className="primaryBtn" disabled={simBusy}>
                    {simBusy ? 'Computing...' : 'Compare Weights'}
                  </button>
                </div>
                {simError && <p className="errorInline">{simError}</p>}
              </form>
            </article>

            <article className="card performance">
              <header>
                <span>Historical Post-Hoc Evaluation &amp; Calibration · LSTM</span>
                <b>
                  {performance?.lstm?.sequence_length ?? '--'} sessions ×{' '}
                  {performance?.lstm?.units ?? '--'} units
                </b>
              </header>
              <div className="metrics">
                <Metric
                  label="ROC-AUC"
                  value={performance?.model_comparison?.LSTM?.test?.roc_auc}
                />
                <Metric
                  label="PR-AUC"
                  value={performance?.model_comparison?.LSTM?.test?.pr_auc}
                />
                <Metric
                  label="Watch Recall"
                  value={performance?.model_comparison?.LSTM?.test?.recall}
                  percent
                />
                <Metric
                  label="Brier (Uncalibrated)"
                  value={
                    performance?.calibration?.brier_score ??
                    performance?.model_comparison?.LSTM?.test?.brier_score
                  }
                />
              </div>
              <p>
                Historical window: {performance?.date_ranges?.test_start ?? '--'} to{' '}
                {performance?.date_ranges?.test_end ?? '--'}.{' '}
                {performance?.evaluation_provenance?.reason ??
                  'Updated policy metrics reflect a post-hoc iteration, not independent prospective confirmation.'}
              </p>
              <div className="prospectiveBox">
                <strong>Frozen Forward-Only Evaluation Status:</strong>{' '}
                <code>{performance?.prospective_evaluation?.status ?? 'not_yet_collected'}</code>{' '}
                ({performance?.prospective_evaluation?.matured_observations ?? 0} matured,{' '}
                {performance?.prospective_evaluation?.pending_observations ?? 0} pending).{' '}
                {performance?.prospective_evaluation?.note ?? ''}
              </div>
            </article>
          </section>
        </>
      )}

      <footer>
        <span>
          {status?.provider ?? 'MarketMind Risk Service'} · Model v
          {performance?.model_version ?? risk?.model_version ?? '1.2.0'}
        </span>
        <span>
          Data as of: {status?.model_as_of ?? risk?.data_as_of ?? '--'} · Research prototype only — not financial advice
        </span>
      </footer>
    </main>
  )
}

function Metric({
  label,
  value,
  percent = false,
}: {
  label: string
  value?: number | null
  percent?: boolean
}) {
  return (
    <div className="metric">
      <span>{label}</span>
      <b>
        {value === undefined || value === null
          ? '--'
          : percent
            ? `${(value * 100).toFixed(1)}%`
            : value.toFixed(3)}
      </b>
    </div>
  )
}

function Allocation({
  label,
  current,
  value,
  className,
}: {
  label: string
  current?: number
  value: number
  className: string
}) {
  return (
    <div className="allocationRow">
      <div>
        <span className={`assetDot ${className}`} />
        {label}
      </div>
      <b>
        {current !== undefined ? `${current.toFixed(0)}% → ` : ''}
        {value.toFixed(0)}%
      </b>
    </div>
  )
}
