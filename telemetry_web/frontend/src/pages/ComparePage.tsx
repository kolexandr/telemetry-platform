import { useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import type { Run, RunSummary, SeriesMetric } from '../api'
import { useClient } from '../auth/authContext'
import { MetricChart } from '../components/MetricChart'
import { ErrorMessage, Loading } from '../components/Status'
import { SummaryTable } from '../components/SummaryTable'
import { METRIC_OPTIONS, resolutionNote, seriesTitle } from '../lib/chartData'
import { compareRuns, orderFixedFirst } from '../lib/compare'
import { formatNumber, formatPct } from '../lib/format'
import { useAsync } from '../lib/useAsync'

const COLORS = { fixed: '#8250df', adaptive: '#1a7f37' }

export function ComparePage() {
  const [params, setParams] = useSearchParams()
  const a = params.get('a')
  const b = params.get('b')
  if (!a || !b) return <RunSelector onSelect={(x, y) => setParams({ a: x, b: y })} />
  return <Comparison key={`${a}-${b}`} runIds={[a, b]} />
}

function Comparison({ runIds }: { runIds: [string, string] }) {
  const client = useClient()
  const data = useAsync(async () => {
    const [runA, runB, sumA, sumB] = await Promise.all([
      client.getRun(runIds[0]),
      client.getRun(runIds[1]),
      client.getSummary(runIds[0]),
      client.getSummary(runIds[1]),
    ])
    const ordered = orderFixedFirst([
      { mode: runA.mode, run: runA, summary: sumA },
      { mode: runB.mode, run: runB, summary: sumB },
    ])
    return {
      runs: [ordered[0].run, ordered[1].run] as [Run, Run],
      summaries: [ordered[0].summary, ordered[1].summary] as [RunSummary, RunSummary],
    }
  }, [client, runIds[0], runIds[1]])

  if (data.error) return <ErrorMessage error={data.error} />
  if (!data.data) return <Loading />
  const { runs, summaries } = data.data
  const facts = compareRuns(runs, summaries)
  const labels = runs.map((r) => `${r.name} (${r.mode})`)

  return (
    <>
      <p>
        <Link to="/compare">← Choose other runs</Link>
      </p>
      <h1>Compare runs</h1>
      {!facts.sameScenario && (
        <p className="notice">
          The runs have different or unknown scenarios. Differences may come from the workload, not from the sampling
          strategy.
        </p>
      )}
      <section className="card">
        <h2>Headline</h2>
        <dl className="stats">
          <div>
            <dt>Fewer samples per hour ({runs[1].mode} vs {runs[0].mode})</dt>
            <dd>{formatPct(facts.sampleReductionPct)}</dd>
          </div>
          <div>
            <dt>CPU average difference</dt>
            <dd>{signed(facts.cpuAvgDifferencePp)} pp</dd>
          </div>
          <div>
            <dt>Used memory average difference</dt>
            <dd>{signed(facts.memoryAvgDifferencePp)} pp</dd>
          </div>
        </dl>
        <p className="muted small">
          Averages are time-weighted, so the adaptive run's extra samples during spikes do not inflate them. Host metrics
          cannot show the agent's own overhead or how well it detects events.
        </p>
      </section>
      <section className="card">
        <h2>Summaries</h2>
        <SummaryTable summaries={summaries} labels={labels} />
      </section>
      <OverlayChart runs={runs} interfaces={summaries[0].network.map((n) => n.interface)} />
    </>
  )
}

function OverlayChart({ runs, interfaces }: { runs: [Run, Run]; interfaces: string[] }) {
  const client = useClient()
  const [metric, setMetric] = useState<SeriesMetric>('cpuUsagePct')
  const option = METRIC_OPTIONS.find((o) => o.metric === metric)!
  const iface = option.needsInterface ? interfaces[0] : undefined
  const ready = !option.needsInterface || iface !== undefined
  const series = useAsync(
    () =>
      ready
        ? Promise.all(
            runs.map((run) =>
              client.getSeries(run.id, { metric, interface: iface, axis: 'elapsed', maxPoints: 1000 }),
            ),
          )
        : Promise.resolve(undefined),
    [client, runs[0].id, runs[1].id, metric, iface, ready],
  )

  return (
    <section className="card">
      <h2>Aligned from run start</h2>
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
      </div>
      {!ready && <p className="muted">These runs have no network interfaces.</p>}
      {series.error && <ErrorMessage error={series.error} />}
      {series.loading && !series.data && ready && <Loading />}
      {series.data && (
        <>
          <h3>{seriesTitle(series.data[0])}</h3>
          <MetricChart
            lines={series.data.map((s, i) => ({
              key: runs[i].id,
              label: `${runs[i].name} (${runs[i].mode})`,
              color: COLORS[runs[i].mode],
              series: s,
            }))}
          />
          <p className="muted small">
            X axis: time since each run started. {runs.map((r, i) => `${r.mode}: ${resolutionNote(series.data![i])}`).join(' ')}
          </p>
        </>
      )}
    </section>
  )
}

function RunSelector({ onSelect }: { onSelect(a: string, b: string): void }) {
  const client = useClient()
  const [deviceId, setDeviceId] = useState('')
  const [a, setA] = useState('')
  const [b, setB] = useState('')
  const devices = useAsync(() => client.listDevices(0, 100), [client])
  const runs = useAsync(
    () => (deviceId ? client.listRuns(deviceId, 0, 100) : Promise.resolve(undefined)),
    [client, deviceId],
  )

  return (
    <>
      <h1>Compare runs</h1>
      <section className="card">
        <p className="muted">Pick a fixed and an adaptive run that observed the same workload.</p>
        {devices.error && <ErrorMessage error={devices.error} />}
        <div className="controls">
          <label>
            Device
            <select value={deviceId} onChange={(e) => setDeviceId(e.target.value)}>
              <option value="">Choose…</option>
              {devices.data?.items.map((d) => (
                <option key={d.id} value={d.id}>
                  {d.name}
                </option>
              ))}
            </select>
          </label>
          <RunSelect label="First run" value={a} runs={runs.data?.items ?? []} onChange={setA} />
          <RunSelect label="Second run" value={b} runs={runs.data?.items ?? []} onChange={setB} />
          <button type="button" disabled={!a || !b || a === b} onClick={() => onSelect(a, b)}>
            Compare
          </button>
        </div>
      </section>
    </>
  )
}

function RunSelect({ label, value, runs, onChange }: { label: string; value: string; runs: Run[]; onChange(id: string): void }) {
  return (
    <label>
      {label}
      <select value={value} onChange={(e) => onChange(e.target.value)}>
        <option value="">Choose…</option>
        {runs.map((r) => (
          <option key={r.id} value={r.id}>
            {r.name} ({r.mode})
          </option>
        ))}
      </select>
    </label>
  )
}

function signed(value: number | null): string {
  if (value === null) return '—'
  const rounded = Math.round(value * 10) / 10
  return `${rounded > 0 ? '+' : ''}${formatNumber(rounded === 0 ? 0 : rounded, 1)}`
}
