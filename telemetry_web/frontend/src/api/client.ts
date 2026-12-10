import type {
  CreateDeviceRequest,
  CreateDeviceResponse,
  Device,
  LatestSample,
  Page,
  ProblemDetail,
  Run,
  RunSummary,
  SamplePage,
  SamplesQuery,
  Series,
  SeriesQuery,
  User,
  Uuid,
} from './types'

export class ApiError extends Error {
  readonly status: number
  readonly problem: ProblemDetail | null

  constructor(status: number, problem: ProblemDetail | null) {
    super(problem?.detail ?? problem?.title ?? `Request failed with status ${status}`)
    this.name = 'ApiError'
    this.status = status
    this.problem = problem
  }
}

type Query = Record<string, string | number | undefined>

export interface ApiClient {
  me(): Promise<User>
  register(email: string, password: string): Promise<User>
  login(email: string, password: string): Promise<User>
  logout(): Promise<void>
  listDevices(page?: number, size?: number): Promise<Page<Device>>
  getDevice(deviceId: Uuid): Promise<Device>
  registerDevice(request: CreateDeviceRequest): Promise<CreateDeviceResponse>
  listRuns(deviceId: Uuid, page?: number, size?: number): Promise<Page<Run>>
  getLatest(deviceId: Uuid): Promise<LatestSample>
  getRun(runId: Uuid): Promise<Run>
  getSamples(runId: Uuid, query?: SamplesQuery): Promise<SamplePage>
  getSeries(runId: Uuid, query: SeriesQuery): Promise<Series>
  getSummary(runId: Uuid): Promise<RunSummary>
}

export interface ClientOptions {
  fetchImpl?: typeof fetch
  readCookie?: (name: string) => string | null
  onUnauthorized?: () => void
}

const CSRF_COOKIE = 'XSRF-TOKEN'

export function createApiClient(baseUrl: string, options: ClientOptions = {}): ApiClient {
  const root = baseUrl.replace(/\/+$/, '')
  const fetchImpl = options.fetchImpl ?? ((...args) => fetch(...args))
  const readCookie = options.readCookie ?? readDocumentCookie

  async function csrfToken(): Promise<string> {
    let token = readCookie(CSRF_COOKIE)
    if (!token) {
      await send('GET', '/api/v1/auth/csrf')
      token = readCookie(CSRF_COOKIE)
    }
    if (!token) throw new Error('The server did not provide a CSRF token')
    return token
  }

  async function send(method: 'GET' | 'POST', path: string, body?: BodyInit, contentType?: string) {
    const headers: Record<string, string> = { Accept: 'application/json' }
    if (contentType) headers['Content-Type'] = contentType
    if (method !== 'GET') headers['X-XSRF-TOKEN'] = await csrfToken()
    const response = await fetchImpl(root + path, { method, headers, body, credentials: 'include' })
    if (!response.ok) {
      if (response.status === 401) options.onUnauthorized?.()
      throw new ApiError(response.status, await readProblem(response))
    }
    return response
  }

  async function json<T>(method: 'GET' | 'POST', path: string, query?: Query, body?: unknown): Promise<T> {
    const response = await send(
      method,
      path + queryString(query),
      body === undefined ? undefined : JSON.stringify(body),
      body === undefined ? undefined : 'application/json',
    )
    return (await response.json()) as T
  }

  const id = encodeURIComponent

  return {
    me: () => json('GET', '/api/v1/auth/me'),
    register: (email, password) => json('POST', '/api/v1/auth/register', undefined, { email, password }),
    login: async (email, password) => {
      const form = new URLSearchParams({ email, password })
      const response = await send('POST', '/api/v1/auth/login', form.toString(), 'application/x-www-form-urlencoded')
      return (await response.json()) as User
    },
    logout: async () => {
      await send('POST', '/api/v1/auth/logout')
    },
    listDevices: (page = 0, size = 50) => json('GET', '/api/v1/devices', { page, size }),
    getDevice: (deviceId) => json('GET', `/api/v1/devices/${id(deviceId)}`),
    registerDevice: (body) => json('POST', '/api/v1/devices', undefined, body),
    listRuns: (deviceId, page = 0, size = 50) => json('GET', `/api/v1/devices/${id(deviceId)}/runs`, { page, size }),
    getLatest: (deviceId) => json('GET', `/api/v1/devices/${id(deviceId)}/latest`),
    getRun: (runId) => json('GET', `/api/v1/runs/${id(runId)}`),
    getSamples: (runId, query = {}) => json('GET', `/api/v1/runs/${id(runId)}/samples`, { ...query }),
    getSeries: (runId, query) => json('GET', `/api/v1/runs/${id(runId)}/series`, { ...query }),
    getSummary: (runId) => json('GET', `/api/v1/runs/${id(runId)}/summary`),
  }
}

function readDocumentCookie(name: string): string | null {
  for (const part of document.cookie.split(';')) {
    const [key, ...value] = part.trim().split('=')
    if (key === name) return decodeURIComponent(value.join('='))
  }
  return null
}

function queryString(query?: Query): string {
  if (!query) return ''
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== '') params.set(key, String(value))
  }
  const text = params.toString()
  return text ? `?${text}` : ''
}

async function readProblem(response: Response): Promise<ProblemDetail | null> {
  try {
    return (await response.json()) as ProblemDetail
  } catch {
    return null
  }
}
