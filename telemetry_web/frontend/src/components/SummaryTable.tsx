import type { RunSummary } from '../api'
import { formatBytes, formatDuration, formatNumber, formatPct, formatTime, usedMemoryLabel } from '../lib/format'

export function SummaryTable({ summaries, labels }: { summaries: RunSummary[]; labels: string[] }) {
  const rows: [string, (s: RunSummary) => string][] = [
    ['Mode', (s) => s.mode],
    ['Samples', (s) => String(s.sampleCount)],
    ['First sample', (s) => formatTime(s.firstMeasuredAt)],
    ['Duration', (s) => formatDuration(s.durationMs)],
    ['Samples per hour', (s) => formatNumber(s.samplesPerHour, 1)],
    ['Interval min / median / max', (s) => intervalRange(s)],
    ['Interval mean', (s) => formatDuration(s.intervalMs.mean)],
    ['Time at each interval', (s) => timeAtIntervals(s)],
    ['CPU avg (time-weighted)', (s) => formatPct(s.cpuUsagePct.avg)],
    ['CPU min / max', (s) => `${formatPct(s.cpuUsagePct.min)} / ${formatPct(s.cpuUsagePct.max)}`],
    [
      'Used memory avg (time-weighted)',
      (s) => `${formatPct(s.memoryUsedPct.avg)}${s.memoryUsedPct.basis === 'free' ? ' *' : ''}`,
    ],
    ['Used memory min / max', (s) => `${formatPct(s.memoryUsedPct.min)} / ${formatPct(s.memoryUsedPct.max)}`],
    [
      'Network received / sent',
      (s) => s.network.map((n) => `${n.interface}: ${formatBytes(n.rxBytes)} / ${formatBytes(n.txBytes)}`).join(', ') || '—',
    ],
    [
      'Upload delay median / max',
      (s) => `${formatDuration(s.uploadDelayMs.median)} / ${formatDuration(s.uploadDelayMs.max)}`,
    ],
  ]
  const freeBasis = summaries.some((s) => s.memoryUsedPct.basis === 'free')
  return (
    <>
      <table className="summary">
        <thead>
          <tr>
            <th />
            {labels.map((label) => (
              <th key={label}>{label}</th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map(([name, value]) => (
            <tr key={name}>
              <th scope="row">{name}</th>
              {summaries.map((s) => (
                <td key={s.runId}>{value(s)}</td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
      {freeBasis && <p className="muted small">* {usedMemoryLabel('free')}: total − free, the device reported no available memory.</p>}
    </>
  )
}

function intervalRange(s: RunSummary): string {
  const i = s.intervalMs
  return `${formatDuration(i.min)} / ${formatDuration(i.median)} / ${formatDuration(i.max)}`
}

function timeAtIntervals(s: RunSummary): string {
  const total = s.timeAtIntervalMs.reduce((sum, x) => sum + x.totalMs, 0)
  if (total === 0) return '—'
  return s.timeAtIntervalMs
    .map((x) => `${formatDuration(x.intervalMs)}: ${((100 * x.totalMs) / total).toFixed(0)} %`)
    .join(', ')
}
