import { Link, useParams } from 'react-router'
import type { Run } from '../api'
import { useClient } from '../auth/authContext'
import { RunCharts } from '../components/RunCharts'
import { ErrorMessage, Loading } from '../components/Status'
import { SummaryTable } from '../components/SummaryTable'
import { formatDuration, formatTime } from '../lib/format'
import { useAsync } from '../lib/useAsync'

export function RunPage() {
  const { runId = '' } = useParams()
  const client = useClient()
  const run = useAsync(() => client.getRun(runId), [client, runId])
  const summary = useAsync(() => client.getSummary(runId), [client, runId])

  if (run.error) return <ErrorMessage error={run.error} />
  if (!run.data) return <Loading />

  return (
    <>
      <p>
        <Link to={`/devices/${run.data.deviceId}`}>← Device</Link>
      </p>
      <h1>
        {run.data.name} <span className={`badge ${run.data.mode}`}>{run.data.mode}</span>
      </h1>
      <p className="muted">
        {formatTime(run.data.startedAt)} – {run.data.endedAt ? formatTime(run.data.endedAt) : 'running'}
        {run.data.scenario && ` · scenario ${run.data.scenario}`}
        {run.data.agentVersion && ` · agent ${run.data.agentVersion}`}
      </p>
      <ConfigView run={run.data} />
      {summary.data && <RunCharts run={run.data} interfaces={summary.data.network.map((n) => n.interface)} />}
      <section className="card">
        <h2>Summary</h2>
        {summary.error && <ErrorMessage error={summary.error} />}
        {summary.data && <SummaryTable summaries={[summary.data]} labels={[run.data.name]} />}
      </section>
    </>
  )
}

function ConfigView({ run }: { run: Run }) {
  const c = run.config
  return (
    <section className="card">
      <h2>Sampling configuration</h2>
      <dl className="stats">
        {c.fixedIntervalMs !== null && (
          <div>
            <dt>Fixed interval</dt>
            <dd>{formatDuration(c.fixedIntervalMs)}</dd>
          </div>
        )}
        {c.adaptive && (
          <>
            <div>
              <dt>Adaptive intervals</dt>
              <dd>{c.adaptive.intervalsMs.map(formatDuration).join(' → ')}</dd>
            </div>
            <div>
              <dt>Rise thresholds (CPU / memory)</dt>
              <dd>
                {c.adaptive.cpuRiseThresholdPct ?? '—'} / {c.adaptive.memoryRiseThresholdPct ?? '—'} pp
              </dd>
            </div>
          </>
        )}
        <div>
          <dt>Upload interval</dt>
          <dd>{formatDuration(c.uploadIntervalMs)}</dd>
        </div>
        <div>
          <dt>Max batch</dt>
          <dd>{c.maxBatchSamples} samples</dd>
        </div>
      </dl>
      {run.notes && <p className="muted">{run.notes}</p>}
    </section>
  )
}
