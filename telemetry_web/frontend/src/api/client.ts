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
  Uuid,
} from './types'

export interface Credentials {
  username: string
  password: string
}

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

export function createApiClient(
  baseUrl: string,
  credentials: Credentials,
  fetchImpl: typeof fetch = (...args) => fetch(...args),
): ApiClient {
  const root = baseUrl.replace(/\/+$/, '')
  const authorization = 'Basic ' + encodeBase64(`${credentials.username}:${credentials.password}`)

  async function request<T>(method: 'GET' | 'POST', path: string, query?: Query, body?: unknown): Promise<T> {
    const response = await fetchImpl(root + path + queryString(query), {
      method,
      headers: {
        Accept: 'application/json',
        Authorization: authorization,
        ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
    if (!response.ok) {
      throw new ApiError(response.status, await readProblem(response))
    }
    return (await response.json()) as T
  }

  const id = encodeURIComponent

  return {
    listDevices: (page = 0, size = 50) => request('GET', '/api/v1/devices', { page, size }),
    getDevice: (deviceId) => request('GET', `/api/v1/devices/${id(deviceId)}`),
    registerDevice: (body) => request('POST', '/api/v1/devices', undefined, body),
    listRuns: (deviceId, page = 0, size = 50) =>
      request('GET', `/api/v1/devices/${id(deviceId)}/runs`, { page, size }),
    getLatest: (deviceId) => request('GET', `/api/v1/devices/${id(deviceId)}/latest`),
    getRun: (runId) => request('GET', `/api/v1/runs/${id(runId)}`),
    getSamples: (runId, query = {}) => request('GET', `/api/v1/runs/${id(runId)}/samples`, { ...query }),
    getSeries: (runId, query) => request('GET', `/api/v1/runs/${id(runId)}/series`, { ...query }),
    getSummary: (runId) => request('GET', `/api/v1/runs/${id(runId)}/summary`),
  }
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

function encodeBase64(text: string): string {
  const bytes = new TextEncoder().encode(text)
  let binary = ''
  for (const byte of bytes) binary += String.fromCharCode(byte)
  return btoa(binary)
}
