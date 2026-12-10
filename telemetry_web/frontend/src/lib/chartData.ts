import type { Series, SeriesMetric } from '../api'

export const MAX_HOLD_MS = 60_000

export interface ChartPoint {
  x: number
  avg: number | null
  band: [number, number] | null
}

export function toChartPoints(series: Series): ChartPoint[] {
  const points: ChartPoint[] = []
  let previousX: number | null = null
  for (const p of series.points) {
    const x = series.axis === 'time' ? Date.parse(p.t ?? '') : (p.elapsedMs ?? NaN)
    if (Number.isNaN(x)) continue
    if (series.bucketMs === null && previousX !== null && x - previousX > MAX_HOLD_MS) {
      points.push({ x: previousX + MAX_HOLD_MS, avg: null, band: null })
    }
    points.push({ x, avg: p.avg, band: p.min !== null && p.max !== null ? [p.min, p.max] : null })
    previousX = x
  }
  return points
}

export interface MetricOption {
  metric: SeriesMetric
  label: string
  needsInterface: boolean
}

export const METRIC_OPTIONS: MetricOption[] = [
  { metric: 'cpuUsagePct', label: 'CPU utilisation', needsInterface: false },
  { metric: 'memoryUsedPct', label: 'Used memory (%)', needsInterface: false },
  { metric: 'memoryUsedBytes', label: 'Used memory (bytes)', needsInterface: false },
  { metric: 'memoryFreeBytes', label: 'Free memory', needsInterface: false },
  { metric: 'memoryAvailableBytes', label: 'Available memory', needsInterface: false },
  { metric: 'rxRate', label: 'Network received', needsInterface: true },
  { metric: 'txRate', label: 'Network sent', needsInterface: true },
]

export function seriesTitle(series: Series): string {
  const option = METRIC_OPTIONS.find((o) => o.metric === series.metric)
  let title = option?.label ?? series.metric
  if (series.memoryBasis === 'free') {
    title = title.replace('Used memory', 'Used memory (incl. cache/buffers)')
  }
  if (series.interface) title += ` · ${series.interface}`
  return title
}

export function resolutionNote(series: Series): string {
  if (series.bucketMs === null) return 'Raw samples at their measured times.'
  return `Each point is a ${formatSeconds(series.bucketMs)} bucket: time-weighted average, band shows min–max.`
}

function formatSeconds(ms: number): string {
  return ms % 1000 === 0 ? `${ms / 1000} s` : `${(ms / 1000).toFixed(1)} s`
}
