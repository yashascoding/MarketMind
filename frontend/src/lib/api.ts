import type {
  DashboardBundle,
  DataStatus,
  ModelPerformance,
  PortfolioResponse,
  RegimeResponse,
  RiskResponse,
} from './types.ts'

export type ApiErrorCode =
  | 'auth_required'
  | 'auth_expired'
  | 'forbidden'
  | 'rate_limited'
  | 'unavailable'
  | 'offline'
  | 'timeout'
  | 'http_error'
  | 'invalid_response'

export class ApiError extends Error {
  readonly code: ApiErrorCode
  readonly status: number | undefined

  constructor(code: ApiErrorCode, message: string, status?: number) {
    super(message)
    this.name = 'ApiError'
    this.code = code
    this.status = status
  }
}

export type TokenProvider = (forceRefresh?: boolean) => Promise<string | null>

export type ApiClientOptions = {
  baseUrl?: string
  getToken: TokenProvider
  fetchImpl?: typeof fetch
  timeoutMs?: number
  isOnline?: () => boolean
}

function readDefaultBaseUrl(): string {
  const metaEnv = (import.meta as unknown as { env?: Record<string, string | undefined> }).env
  const raw = metaEnv?.VITE_API_BASE_URL?.trim()
  return (raw || '/api').replace(/\/+$/, '')
}

async function parseErrorDetail(response: Response): Promise<{ detail: string; code?: string }> {
  try {
    const body = (await response.json()) as {
      detail?: string | { message?: string; code?: string }
      code?: string
    }
    if (typeof body?.detail === 'string') {
      return { detail: body.detail, code: body.code }
    }
    if (body?.detail && typeof body.detail === 'object') {
      return {
        detail: body.detail.message ?? `API error (${response.status})`,
        code: body.detail.code ?? body.code,
      }
    }
  } catch {
    // Ignore non-JSON error bodies
  }
  return { detail: `API request failed with HTTP ${response.status}.` }
}

export function createApiClient(options: ApiClientOptions) {
  const baseUrl = (options.baseUrl ?? readDefaultBaseUrl()).replace(/\/+$/, '')
  const fetchImpl = options.fetchImpl ?? globalThis.fetch.bind(globalThis)
  const timeoutMs = options.timeoutMs ?? 15_000
  const isOnline = options.isOnline ?? (() => (typeof navigator !== 'undefined' ? navigator.onLine : true))

  async function requestJson<T>(
    path: string,
    init: { method?: 'GET' | 'POST'; body?: unknown; requireAuth?: boolean } = {},
  ): Promise<T> {
    if (!isOnline()) {
      throw new ApiError('offline', 'You appear to be offline. Reconnect to load market telemetry.')
    }

    const requireAuth = init.requireAuth ?? true

    const attemptFetch = async (
      forceRefresh: boolean,
      explicitToken?: string,
    ): Promise<Response> => {
      const headers: Record<string, string> = { Accept: 'application/json' }
      if (init.body !== undefined) {
        headers['Content-Type'] = 'application/json'
      }
      if (requireAuth) {
        const token = explicitToken ?? (await options.getToken(forceRefresh))
        if (!token) {
          throw new ApiError(
            'auth_required',
            'Sign in to access authenticated MarketMind risk endpoints.',
            401,
          )
        }
        headers.Authorization = `Bearer ${token}`
      }

      const controller = new AbortController()
      const timer = setTimeout(() => controller.abort(), timeoutMs)
      try {
        return await fetchImpl(`${baseUrl}${path}`, {
          method: init.method ?? 'GET',
          headers,
          body: init.body !== undefined ? JSON.stringify(init.body) : undefined,
          signal: controller.signal,
        })
      } catch (error) {
        if (error instanceof ApiError) throw error
        if (error instanceof DOMException && error.name === 'AbortError') {
          throw new ApiError('timeout', 'Backend request timed out. Please try again.')
        }
        throw new ApiError('offline', 'Could not reach the MarketMind backend service.')
      } finally {
        clearTimeout(timer)
      }
    }

    let response = await attemptFetch(false)
    if (response.status === 401 && requireAuth) {
      const refreshedToken = await options.getToken(true)
      if (!refreshedToken) {
        throw new ApiError('auth_expired', 'Your session has expired. Please sign in again.', 401)
      }
      response = await attemptFetch(true, refreshedToken)
    }

    if (!response.ok) {
      const { detail } = await parseErrorDetail(response)
      if (response.status === 401) {
        throw new ApiError('auth_expired', detail || 'Session expired. Please sign in again.', 401)
      }
      if (response.status === 403) {
        throw new ApiError('forbidden', detail || 'Account is not authorized for this resource.', 403)
      }
      if (response.status === 429) {
        throw new ApiError('rate_limited', detail || 'Too many requests. Wait briefly and retry.', 429)
      }
      if (response.status >= 500) {
        throw new ApiError('unavailable', detail || 'Market data or models are currently unavailable.', response.status)
      }
      throw new ApiError('http_error', detail, response.status)
    }

    try {
      return (await response.json()) as T
    } catch {
      throw new ApiError('invalid_response', 'Backend returned malformed JSON.')
    }
  }

  return {
    fetchDashboard(): Promise<DashboardBundle> {
      return Promise.all([
        requestJson<RiskResponse>('/predict-risk'),
        requestJson<RegimeResponse>('/market-regime'),
        requestJson<PortfolioResponse>('/portfolio-recommendation'),
        requestJson<DataStatus>('/data-status'),
        requestJson<ModelPerformance>('/model-performance'),
      ]).then(([risk, regime, portfolio, status, performance]) => ({
        risk,
        regime,
        portfolio,
        status,
        performance,
      }))
    },
    simulatePortfolio(holdings: { nifty50: number; gold: number; bonds: number }): Promise<PortfolioResponse> {
      return requestJson<PortfolioResponse>('/portfolio-recommendation', {
        method: 'POST',
        body: holdings,
      })
    },
  }
}
