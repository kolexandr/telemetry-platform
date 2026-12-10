import type { Device, Page, Run, RunSummary, Series, User } from '../api'

type Handler = (url: URL, init: RequestInit) => { status: number; body: unknown }

export const device: Device = {
  id: 'd1',
  name: 'lab-pi',
  hostname: 'rpi4',
  description: null,
  createdAt: '2026-12-10T08:00:00Z',
  lastReceivedAt: '2026-12-10T09:00:00Z',
}

export const user: User = { id: 'u1', email: 'ada@example.com' }

export const csrfRoute = {
  'GET /api/v1/auth/csrf': () => {
    document.cookie = 'XSRF-TOKEN=token-1; path=/'
    return { status: 204, body: null }
  },
}

export function loggedIn(): Record<string, unknown> {
  return { ...csrfRoute, 'GET /api/v1/auth/me': user }
}

export function loggedOut(): Record<string, unknown> {
  return { ...csrfRoute, 'GET /api/v1/auth/me': () => ({ status: 401, body: { status: 401 } }) }
}

export function run(id: string, mode: 'fixed' | 'adaptive'): Run {
  return {
    id,
    deviceId: 'd1',
    name: `${mode} run`,
    mode,
    scenario: 'idle-stress-idle',
    config: {
      version: 1,
      fixedIntervalMs: mode === 'fixed' ? 15000 : null,
      adaptive:
        mode === 'adaptive'
          ? { intervalsMs: [20000, 10000, 5000], initialIntervalMs: 20000, cpuRiseThresholdPct: 20, memoryRiseThresholdPct: 20 }
          : null,
      uploadIntervalMs: 60000,
      maxBatchSamples: 500,
    },
    agentVersion: 'simulator',
    startedAt: '2026-12-10T08:00:00Z',
    endedAt: '2026-12-10T09:00:00Z',
    notes: null,
  }
}

export function summary(runId: string, mode: 'fixed' | 'adaptive', samplesPerHour: number, cpuAvg: number): RunSummary {
  return {
    runId,
    mode,
    sampleCount: samplesPerHour,
    firstMeasuredAt: '2026-12-10T08:00:00Z',
    lastMeasuredAt: '2026-12-10T09:00:00Z',
    durationMs: 3_600_000,
    samplesPerHour,
    intervalMs: { min: 5000, median: 15000, mean: 15000, max: 20000 },
    timeAtIntervalMs: [{ intervalMs: 15000, sampleCount: samplesPerHour, totalMs: 3_600_000 }],
    cpuUsagePct: { avg: cpuAvg, min: 1, max: 99 },
    memoryUsedPct: { avg: 40, min: 30, max: 60, basis: 'free' },
    network: [{ interface: 'eth0', rxBytes: 1048576, txBytes: 2048 }],
    uploadDelayMs: { median: 30000, max: 60000 },
  }
}

export function series(axis: 'time' | 'elapsed' = 'time'): Series {
  return {
    metric: 'cpuUsagePct',
    unit: 'percent',
    interface: null,
    axis,
    bucketMs: null,
    memoryBasis: null,
    points: [
      { t: axis === 'time' ? '2026-12-10T08:00:00Z' : null, elapsedMs: axis === 'time' ? null : 0, avg: 10, min: 10, max: 10, count: 1 },
      { t: axis === 'time' ? '2026-12-10T08:00:15Z' : null, elapsedMs: axis === 'time' ? null : 15000, avg: 20, min: 20, max: 20, count: 1 },
    ],
  }
}

export function page<T>(items: T[]): Page<T> {
  return { items, page: 0, size: 20, totalItems: items.length, totalPages: 1 }
}

export function fakeFetch(routes: Record<string, unknown | Handler>) {
  const calls: { url: URL; init: RequestInit }[] = []
  const impl = async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const url = new URL(String(input))
    calls.push({ url, init })
    const key = `${init.method ?? 'GET'} ${url.pathname}`
    const route = routes[key]
    if (route === undefined) {
      return new Response(JSON.stringify({ status: 404, detail: `No route ${key}` }), { status: 404 })
    }
    const { status, body } =
      typeof route === 'function' ? (route as Handler)(url, init) : { status: 200, body: route }
    if (status === 204) return new Response(null, { status })
    return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
  }
  return { impl: impl as typeof fetch, calls }
}
