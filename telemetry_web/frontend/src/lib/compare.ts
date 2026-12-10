import type { Run, RunSummary } from '../api'

export interface ComparisonFacts {
  sampleReductionPct: number | null
  cpuAvgDifferencePp: number | null
  memoryAvgDifferencePp: number | null
  sameScenario: boolean
}

export function compareRuns(runs: [Run, Run], summaries: [RunSummary, RunSummary]): ComparisonFacts {
  const [a, b] = summaries
  const rateA = a.samplesPerHour
  const rateB = b.samplesPerHour
  return {
    sampleReductionPct: rateA && rateB !== null ? (100 * (rateA - rateB)) / rateA : null,
    cpuAvgDifferencePp: difference(b.cpuUsagePct.avg, a.cpuUsagePct.avg),
    memoryAvgDifferencePp:
      a.memoryUsedPct.basis === b.memoryUsedPct.basis ? difference(b.memoryUsedPct.avg, a.memoryUsedPct.avg) : null,
    sameScenario: runs[0].scenario !== null && runs[0].scenario === runs[1].scenario,
  }
}

function difference(b: number | null, a: number | null): number | null {
  return a === null || b === null ? null : b - a
}

export function orderFixedFirst<T extends { mode: string }>(pair: [T, T]): [T, T] {
  return pair[0].mode === 'adaptive' && pair[1].mode === 'fixed' ? [pair[1], pair[0]] : pair
}
