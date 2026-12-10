import { describe, expect, it } from 'vitest'
import type { Series } from '../api'
import { run, summary } from '../test/fakeBackend'
import { resolutionNote, seriesTitle, toChartPoints } from './chartData'
import { compareRuns, orderFixedFirst } from './compare'
import { formatBytes, formatDuration, usedMemory } from './format'
import { presetRange } from './timeRange'

function rawSeries(points: [string, number | null][]): Series {
  return {
    metric: 'cpuUsagePct',
    unit: 'percent',
    interface: null,
    axis: 'time',
    bucketMs: null,
    memoryBasis: null,
    points: points.map(([t, avg]) => ({ t, elapsedMs: null, avg, min: avg, max: avg, count: 1 })),
  }
}

describe('toChartPoints', () => {
  it('places points at real timestamps and keeps null values as gaps', () => {
    const points = toChartPoints(
      rawSeries([
        ['2026-12-10T08:00:00Z', 10],
        ['2026-12-10T08:00:05Z', null],
        ['2026-12-10T08:00:20Z', 30],
      ]),
    )
    expect(points.map((p) => p.x - points[0].x)).toEqual([0, 5000, 20000])
    expect(points[1].avg).toBeNull()
  })

  it('breaks the line when raw samples are more than 60 s apart', () => {
    const points = toChartPoints(
      rawSeries([
        ['2026-12-10T08:00:00Z', 10],
        ['2026-12-10T08:05:00Z', 20],
      ]),
    )
    expect(points).toHaveLength(3)
    expect(points[1]).toEqual({ x: Date.parse('2026-12-10T08:01:00Z'), avg: null, band: null })
  })

  it('uses elapsed milliseconds on the elapsed axis and keeps bucket bands', () => {
    const series: Series = {
      ...rawSeries([]),
      axis: 'elapsed',
      bucketMs: 30000,
      points: [
        { t: null, elapsedMs: 0, avg: 5, min: 1, max: 9, count: 3 },
        { t: null, elapsedMs: 300000, avg: null, min: null, max: null, count: 0 },
      ],
    }
    expect(toChartPoints(series)).toEqual([
      { x: 0, avg: 5, band: [1, 9] },
      { x: 300000, avg: null, band: null },
    ])
    expect(resolutionNote(series)).toContain('30 s bucket')
  })

  it('labels used memory computed from free memory', () => {
    expect(seriesTitle({ ...rawSeries([]), metric: 'memoryUsedPct', memoryBasis: 'free' })).toBe(
      'Used memory (incl. cache/buffers) (%)',
    )
    expect(seriesTitle({ ...rawSeries([]), metric: 'memoryUsedPct', memoryBasis: 'available' })).toBe(
      'Used memory (%)',
    )
  })
})

describe('format', () => {
  it('derives used memory from available when present, otherwise from free', () => {
    const base = {
      sequenceNumber: 0,
      measuredAt: '',
      receivedAt: '',
      elapsedMs: 0,
      intervalMs: null,
      cpuUsagePct: null,
      memoryTotalBytes: 1000,
      memoryFreeBytes: 200,
      uptimeSeconds: 0,
      interfaces: [],
    }
    expect(usedMemory({ ...base, memoryAvailableBytes: 600 })).toEqual({ bytes: 400, pct: 40, basis: 'available' })
    expect(usedMemory({ ...base, memoryAvailableBytes: null })).toEqual({ bytes: 800, pct: 80, basis: 'free' })
  })

  it('formats bytes and durations', () => {
    expect(formatBytes(1536)).toBe('1.5 KiB')
    expect(formatBytes(null)).toBe('—')
    expect(formatDuration(5001)).toBe('5.00 s')
    expect(formatDuration(20000)).toBe('20 s')
    expect(formatDuration(900_000)).toBe('15 min')
    expect(formatDuration(905_000)).toBe('15 min 5 s')
    expect(formatDuration(3_660_000)).toBe('1 h 1 min')
  })
})

describe('comparison', () => {
  it('reports sample reduction and time-weighted differences', () => {
    const facts = compareRuns(
      [run('a', 'fixed'), run('b', 'adaptive')],
      [summary('a', 'fixed', 240, 34.6), summary('b', 'adaptive', 180, 35.1)],
    )
    expect(facts.sampleReductionPct).toBeCloseTo(25)
    expect(facts.cpuAvgDifferencePp).toBeCloseTo(0.5)
    expect(facts.sameScenario).toBe(true)
  })

  it('puts the fixed run first', () => {
    expect(orderFixedFirst([{ mode: 'adaptive' }, { mode: 'fixed' }]).map((x) => x.mode)).toEqual(['fixed', 'adaptive'])
  })

  it('builds preset ranges inside the run', () => {
    expect(presetRange('2026-12-10T08:00:00Z', '2026-12-10T09:00:00Z', -15)).toEqual({
      from: '2026-12-10T08:45:00.000Z',
      to: '2026-12-10T09:00:00.000Z',
    })
    expect(presetRange('2026-12-10T08:00:00Z', '2026-12-10T08:10:00Z', 60).to).toBe('2026-12-10T08:10:00.000Z')
  })
})
