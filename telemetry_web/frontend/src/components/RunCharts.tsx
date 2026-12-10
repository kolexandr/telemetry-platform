import { useState } from 'react'
import type { Run, SeriesMetric } from '../api'
import { useClient } from '../auth/authContext'
import { METRIC_OPTIONS, resolutionNote, seriesTitle } from '../lib/chartData'
import { useAsync } from '../lib/useAsync'
import { MetricChart } from './MetricChart'
import type { TimeRange } from '../lib/timeRange'
import { RangePicker } from './RangePicker'
import { ErrorMessage, Loading } from './Status'

const MAX_POINTS = 1000

export function RunCharts({ run, interfaces }: { run: Run; interfaces: string[] }) {
  const client = useClient()
  const [metric, setMetric] = useState<SeriesMetric>('cpuUsagePct')
  const [iface, setIface] = useState<string>('')
  const [range, setRange] = useState<TimeRange>({})
  const option = METRIC_OPTIONS.find((o) => o.metric === metric)!
  const selectedInterface = iface || interfaces[0] || ''
  const ready = !option.needsInterface || selectedInterface !== ''

  const series = useAsync(
    () =>
      ready
        ? client.getSeries(run.id, {
            metric,
            interface: option.needsInterface ? selectedInterface : undefined,
            axis: 'time',
            from: range.from,
            to: range.to,
            maxPoints: MAX_POINTS,
          })
        : Promise.resolve(undefined),
    [client, run.id, metric, selectedInterface, range.from, range.to, ready],
  )

  return (
    <section className="card">
      <h2>History</h2>
      <div className="controls">
        <label>
          Metric
          <select value={metric} onChange={(e) => setMetric(e.target.value as SeriesMetric)}>
            {METRIC_OPTIONS.map((o) => (
              <option key={o.metric} value={o.metric}>
                {o.label}
              </option>
            ))}
          </select>
        </label>
        {option.needsInterface && (
          <label>
            Interface
            <select value={selectedInterface} onChange={(e) => setIface(e.target.value)}>
              {interfaces.map((name) => (
                <option key={name}>{name}</option>
              ))}
            </select>
          </label>
        )}
      </div>
      <RangePicker start={run.startedAt} end={run.endedAt} value={range} onChange={setRange} />
      {!ready && <p className="muted">This run has no network interfaces.</p>}
      {series.error && <ErrorMessage error={series.error} />}
      {series.loading && !series.data && ready && <Loading />}
      {series.data && (
        <>
          <h3>{seriesTitle(series.data)}</h3>
          <MetricChart lines={[{ key: run.id, label: run.name, color: '#0969da', series: series.data }]} />
          <p className="muted small">
            {resolutionNote(series.data)} Gaps mark missing measurements or breaks longer than 60 s.
            {series.data.memoryBasis === 'free' &&
              ' The device reported no available memory, so used memory is total − free and counts reclaimable cache.'}
          </p>
        </>
      )}
    </section>
  )
}
