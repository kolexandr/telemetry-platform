import { describe, expect, it, vi } from 'vitest'
import { csrfRoute, fakeFetch, page, user } from '../test/fakeBackend'
import { ApiError, createApiClient } from './client'

const headers = (init: RequestInit) => init.headers as Record<string, string>

describe('createApiClient', () => {
  it('sends cookies and query parameters, skipping undefined ones, without an Authorization header', async () => {
    const backend = fakeFetch({ 'GET /api/v1/runs/r1/series': { points: [] } })
    const client = createApiClient('http://api.test/', { fetchImpl: backend.impl })

    await client.getSeries('r1', { metric: 'rxRate', interface: 'eth0', axis: 'elapsed', from: undefined, maxPoints: 500 })

    const { url, init } = backend.calls[0]
    expect(url.origin).toBe('http://api.test')
    expect(Object.fromEntries(url.searchParams)).toEqual({
      metric: 'rxRate',
      interface: 'eth0',
      axis: 'elapsed',
      maxPoints: '500',
    })
    expect(init.credentials).toBe('include')
    expect(headers(init).Authorization).toBeUndefined()
    expect(headers(init)['X-XSRF-TOKEN']).toBeUndefined()
  })

  it('fetches a CSRF token once and sends it with JSON posts', async () => {
    const backend = fakeFetch({
      ...csrfRoute,
      'POST /api/v1/devices': () => ({ status: 201, body: { apiKey: 'tlm_x' } }),
    })
    const client = createApiClient('http://api.test', { fetchImpl: backend.impl })
    await client.registerDevice({ name: 'pi', hostname: null, description: null })
    await client.registerDevice({ name: 'pi2', hostname: null, description: null })

    const paths = backend.calls.map((c) => `${c.init.method} ${c.url.pathname}`)
    expect(paths).toEqual(['GET /api/v1/auth/csrf', 'POST /api/v1/devices', 'POST /api/v1/devices'])
    const post = backend.calls[1].init
    expect(JSON.parse(String(post.body))).toEqual({ name: 'pi', hostname: null, description: null })
    expect(headers(post)['Content-Type']).toBe('application/json')
    expect(headers(post)['X-XSRF-TOKEN']).toBe('token-1')
  })

  it('logs in with a form post and returns the user', async () => {
    const backend = fakeFetch({ ...csrfRoute, 'POST /api/v1/auth/login': user })
    const client = createApiClient('http://api.test', { fetchImpl: backend.impl })
    await expect(client.login('ada@example.com', 'p&ss=word')).resolves.toEqual(user)
    const { init } = backend.calls[1]
    expect(headers(init)['Content-Type']).toBe('application/x-www-form-urlencoded')
    expect(Object.fromEntries(new URLSearchParams(String(init.body)))).toEqual({
      email: 'ada@example.com',
      password: 'p&ss=word',
    })
  })

  it('reports 401 responses to onUnauthorized', async () => {
    const onUnauthorized = vi.fn()
    const backend = fakeFetch({ 'GET /api/v1/devices': () => ({ status: 401, body: { status: 401 } }) })
    const client = createApiClient('http://api.test', { fetchImpl: backend.impl, onUnauthorized })
    await expect(client.listDevices()).rejects.toBeInstanceOf(ApiError)
    expect(onUnauthorized).toHaveBeenCalledOnce()
  })

  it('turns problem details into ApiError with field errors', async () => {
    const backend = fakeFetch({
      'GET /api/v1/devices': () => ({
        status: 400,
        body: { status: 400, detail: 'Request validation failed', errors: [{ field: 'size', message: 'too big' }] },
      }),
    })
    const client = createApiClient('http://api.test', { fetchImpl: backend.impl })
    const error = await client.listDevices(0, 500).catch((e: unknown) => e)
    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).status).toBe(400)
    expect((error as ApiError).message).toBe('Request validation failed')
    expect((error as ApiError).problem?.errors?.[0].field).toBe('size')
  })

  it('encodes path segments', async () => {
    const backend = fakeFetch({ 'GET /api/v1/devices': page([]) })
    const client = createApiClient('http://api.test', { fetchImpl: backend.impl })
    await client.getRun('a/b').catch(() => undefined)
    expect(backend.calls[0].url.pathname).toBe('/api/v1/runs/a%2Fb')
  })
})
