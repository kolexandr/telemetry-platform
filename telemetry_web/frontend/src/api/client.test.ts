import { describe, expect, it } from 'vitest'
import { fakeFetch, page } from '../test/fakeBackend'
import { ApiError, createApiClient } from './client'

describe('createApiClient', () => {
  it('sends basic auth and query parameters, skipping undefined ones', async () => {
    const backend = fakeFetch({ 'GET /api/v1/runs/r1/series': { points: [] } })
    const client = createApiClient('http://api.test/', { username: 'op', password: 'pä:ss' }, backend.impl)

    await client.getSeries('r1', { metric: 'rxRate', interface: 'eth0', axis: 'elapsed', from: undefined, maxPoints: 500 })

    const { url, init } = backend.calls[0]
    expect(url.origin).toBe('http://api.test')
    expect(Object.fromEntries(url.searchParams)).toEqual({
      metric: 'rxRate',
      interface: 'eth0',
      axis: 'elapsed',
      maxPoints: '500',
    })
    const header = (init.headers as Record<string, string>).Authorization
    const decoded = new TextDecoder().decode(Uint8Array.from(atob(header.slice(6)), (c) => c.charCodeAt(0)))
    expect(decoded).toBe('op:pä:ss')
  })

  it('posts JSON bodies', async () => {
    const backend = fakeFetch({ 'POST /api/v1/devices': () => ({ status: 201, body: { apiKey: 'tlm_x' } }) })
    const client = createApiClient('http://api.test', { username: 'a', password: 'b' }, backend.impl)
    await client.registerDevice({ name: 'pi', hostname: null, description: null })
    expect(JSON.parse(String(backend.calls[0].init.body))).toEqual({ name: 'pi', hostname: null, description: null })
    expect((backend.calls[0].init.headers as Record<string, string>)['Content-Type']).toBe('application/json')
  })

  it('turns problem details into ApiError with field errors', async () => {
    const backend = fakeFetch({
      'GET /api/v1/devices': () => ({
        status: 400,
        body: { status: 400, detail: 'Request validation failed', errors: [{ field: 'size', message: 'too big' }] },
      }),
    })
    const client = createApiClient('http://api.test', { username: 'a', password: 'b' }, backend.impl)
    const error = await client.listDevices(0, 500).catch((e: unknown) => e)
    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).status).toBe(400)
    expect((error as ApiError).message).toBe('Request validation failed')
    expect((error as ApiError).problem?.errors?.[0].field).toBe('size')
  })

  it('encodes path segments', async () => {
    const backend = fakeFetch({ 'GET /api/v1/devices': page([]) })
    const client = createApiClient('http://api.test', { username: 'a', password: 'b' }, backend.impl)
    await client.getRun('a/b').catch(() => undefined)
    expect(backend.calls[0].url.pathname).toBe('/api/v1/runs/a%2Fb')
  })
})
