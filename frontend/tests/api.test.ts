import assert from 'node:assert/strict'
import test from 'node:test'
import { ApiError, createApiClient } from '../src/lib/api.ts'

test('sends Firebase bearer token on protected dashboard calls', async () => {
  const seenAuthHeaders: string[] = []
  const client = createApiClient({
    baseUrl: 'http://localhost:8000',
    getToken: async () => 'token-123',
    isOnline: () => true,
    fetchImpl: async (_url, init) => {
      const headers = init?.headers as Record<string, string>
      seenAuthHeaders.push(headers.Authorization)
      return new Response(JSON.stringify({ ok: true }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      })
    },
  })

  await client.fetchDashboard()
  assert.equal(seenAuthHeaders.length, 5)
  assert.ok(seenAuthHeaders.every((h) => h === 'Bearer token-123'))
})

test('forces token refresh once after 401 and retries request', async () => {
  let refreshCalls = 0
  const seenAuthHeaders: string[] = []
  const client = createApiClient({
    baseUrl: 'http://localhost:8000',
    getToken: async (forceRefresh) => {
      if (forceRefresh) {
        refreshCalls += 1
        return 'fresh-token-456'
      }
      return 'stale-token-123'
    },
    isOnline: () => true,
    fetchImpl: async (_url, init) => {
      const headers = init?.headers as Record<string, string>
      seenAuthHeaders.push(headers.Authorization)
      if (headers.Authorization === 'Bearer stale-token-123') {
        return new Response(JSON.stringify({ detail: 'expired' }), { status: 401 })
      }
      return new Response(JSON.stringify({ strategy: 'Cautious' }), { status: 200 })
    },
  })

  const res = await client.simulatePortfolio({ nifty50: 60, gold: 20, bonds: 20 })
  assert.equal(res.strategy, 'Cautious')
  assert.equal(refreshCalls, 1)
  assert.deepEqual(seenAuthHeaders, [
    'Bearer stale-token-123',
    'Bearer fresh-token-456',
  ])
})

test('raises auth_expired when refreshed token still gets 401', async () => {
  const client = createApiClient({
    baseUrl: 'http://localhost:8000',
    getToken: async () => 'bad-token',
    isOnline: () => true,
    fetchImpl: async () =>
      new Response(JSON.stringify({ detail: 'Token expired.' }), { status: 401 }),
  })

  await assert.rejects(
    () => client.simulatePortfolio({ nifty50: 60, gold: 20, bonds: 20 }),
    (err: unknown) => err instanceof ApiError && err.code === 'auth_expired',
  )
})

test('raises offline error immediately without calling fetch when offline', async () => {
  let called = false
  const client = createApiClient({
    baseUrl: 'http://localhost:8000',
    getToken: async () => 'token-123',
    isOnline: () => false,
    fetchImpl: async () => {
      called = true
      return new Response('{}', { status: 200 })
    },
  })

  await assert.rejects(
    () => client.fetchDashboard(),
    (err: unknown) => err instanceof ApiError && err.code === 'offline',
  )
  assert.equal(called, false)
})

test('surfaces 503 market data error detail cleanly', async () => {
  const client = createApiClient({
    baseUrl: 'http://localhost:8000',
    getToken: async () => 'token-123',
    isOnline: () => true,
    fetchImpl: async () =>
      new Response(
        JSON.stringify({ detail: 'Yahoo Finance bars are stale beyond 7 days.' }),
        { status: 503 },
      ),
  })

  await assert.rejects(
    () => client.simulatePortfolio({ nifty50: 60, gold: 20, bonds: 20 }),
    (err: unknown) =>
      err instanceof ApiError &&
      err.code === 'unavailable' &&
      err.message.includes('stale beyond 7 days'),
  )
})
