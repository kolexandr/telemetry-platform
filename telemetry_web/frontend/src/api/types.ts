export type Uuid = string
export type IsoInstant = string

export type RunMode = 'fixed' | 'adaptive'

export interface Page<T> {
  items: T[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

export interface User {
  id: Uuid
  email: string
}

export interface Device {
  id: Uuid
  name: string
  hostname: string | null
  description: string | null
  createdAt: IsoInstant
  lastReceivedAt: IsoInstant | null
}

export interface CreateDeviceRequest {
  name: string
  hostname: string | null
  description: string | null
}

export interface CreateDeviceResponse {
  device: Device
  apiKey: string
}

export interface AdaptiveConfig {
  intervalsMs: number[]
  initialIntervalMs: number
  cpuRiseThresholdPct: number | null
  memoryRiseThresholdPct: number | null
}

export interface RunConfig {
  version: 1
  fixedIntervalMs: number | null
  adaptive: AdaptiveConfig | null
  uploadIntervalMs: number
  maxBatchSamples: number
}

export interface Run {
  id: Uuid
  deviceId: Uuid
  name: string
  mode: RunMode
  scenario: string | null
  config: RunConfig
  agentVersion: string | null
  startedAt: IsoInstant
  endedAt: IsoInstant | null
  notes: string | null
}

export interface InterfaceReading {
  name: string
  rxBytes: number
  txBytes: number
}

export interface Sample {
  sequenceNumber: number
  measuredAt: IsoInstant
  receivedAt: IsoInstant
  elapsedMs: number
  intervalMs: number | null
  cpuUsagePct: number | null
  memoryTotalBytes: number
  memoryFreeBytes: number
  memoryAvailableBytes: number | null
  uptimeSeconds: number
  interfaces: InterfaceReading[]
}

export interface LatestSample {
  runId: Uuid | null
  sample: Sample | null
}

export interface SamplePage {
  items: Sample[]
  nextAfterSequence: number | null
}

export interface SamplesQuery {
  afterSequence?: number
  limit?: number
  from?: IsoInstant
  to?: IsoInstant
}

export type SeriesMetric =
  | 'cpuUsagePct'
  | 'memoryUsedPct'
  | 'memoryUsedBytes'
  | 'memoryFreeBytes'
  | 'memoryAvailableBytes'
  | 'rxRate'
  | 'txRate'

export type SeriesAxis = 'time' | 'elapsed'

export type MemoryBasis = 'available' | 'free'

export interface SeriesQuery {
  metric: SeriesMetric
  interface?: string
  axis?: SeriesAxis
  from?: IsoInstant | number
  to?: IsoInstant | number
  maxPoints?: number
}

export interface SeriesPoint {
  t: IsoInstant | null
  elapsedMs: number | null
  avg: number | null
  min: number | null
  max: number | null
  count: number
}

export interface Series {
  metric: SeriesMetric
  unit: 'percent' | 'bytes' | 'bytes/s'
  interface: string | null
  axis: SeriesAxis
  bucketMs: number | null
  memoryBasis: MemoryBasis | null
  points: SeriesPoint[]
}

export interface RunSummary {
  runId: Uuid
  mode: RunMode
  sampleCount: number
  firstMeasuredAt: IsoInstant | null
  lastMeasuredAt: IsoInstant | null
  durationMs: number | null
  samplesPerHour: number | null
  intervalMs: { min: number | null; median: number | null; mean: number | null; max: number | null }
  timeAtIntervalMs: { intervalMs: number; sampleCount: number; totalMs: number }[]
  cpuUsagePct: { avg: number | null; min: number | null; max: number | null }
  memoryUsedPct: { avg: number | null; min: number | null; max: number | null; basis: MemoryBasis | null }
  network: { interface: string; rxBytes: number; txBytes: number }[]
  uploadDelayMs: { median: number | null; max: number | null }
}

export interface FieldError {
  field: string
  message: string
}

export interface ProblemDetail {
  type?: string
  title?: string
  status: number
  detail?: string
  instance?: string
  errors?: FieldError[]
}
