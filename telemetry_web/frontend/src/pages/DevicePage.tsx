import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import type { LatestSample } from '../api'
import { useClient } from '../auth/authContext'
import { Pager } from '../components/Pager'
import { ErrorMessage, Loading } from '../components/Status'
import { formatBytes, formatPct, formatTime, usedMemory, usedMemoryLabel } from '../lib/format'
import { useAsync } from '../lib/useAsync'

export function DevicePage() {
  const { deviceId = '' } = useParams()
  const client = useClient()
  const navigate = useNavigate()
  const [page, setPage] = useState(0)
  const [selected, setSelected] = useState<string[]>([])
  const device = useAsync(() => client.getDevice(deviceId), [client, deviceId])
  const latest = useAsync(() => client.getLatest(deviceId), [client, deviceId])
  const runs = useAsync(() => client.listRuns(deviceId, page, 20), [client, deviceId, page])

  function toggle(runId: string) {
    setSelected((current) =>
      current.includes(runId) ? current.filter((id) => id !== runId) : [...current, runId].slice(-2),
    )
  }

  if (device.error) return <ErrorMessage error={device.error} />
  if (!device.data) return <Loading />

  return (
    <>
      <p>
        <Link to="/devices">← Devices</Link>
      </p>
      <h1>{device.data.name}</h1>
      <p className="muted">
        {device.data.hostname ?? 'no hostname'} · registered {formatTime(device.data.createdAt)} · last data{' '}
        {formatTime(device.data.lastReceivedAt)}
      </p>

      <section className="card">
        <h2>Latest sample</h2>
        {latest.error && <ErrorMessage error={latest.error} />}
        {latest.data && <LatestSampleView latest={latest.data} />}
      </section>

      <section className="card">
        <h2>Runs</h2>
        {runs.error && <ErrorMessage error={runs.error} />}
        {runs.loading && !runs.data && <Loading />}
        {runs.data && runs.data.items.length === 0 && <p className="muted">No runs yet.</p>}
        {runs.data && runs.data.items.length > 0 && (
          <>
            <table>
              <thead>
                <tr>
                  <th aria-label="Compare" />
                  <th>Name</th>
                  <th>Mode</th>
                  <th>Scenario</th>
                  <th>Started</th>
                  <th>Ended</th>
                </tr>
              </thead>
              <tbody>
                {runs.data.items.map((run) => (
                  <tr key={run.id}>
                    <td>
                      <input
                        type="checkbox"
                        aria-label={`Select ${run.name} for comparison`}
                        checked={selected.includes(run.id)}
                        onChange={() => toggle(run.id)}
                      />
                    </td>
                    <td>
                      <Link to={`/runs/${run.id}`}>{run.name}</Link>
                    </td>
                    <td>
                      <span className={`badge ${run.mode}`}>{run.mode}</span>
                    </td>
                    <td>{run.scenario ?? '—'}</td>
                    <td>{formatTime(run.startedAt)}</td>
                    <td>{run.endedAt ? formatTime(run.endedAt) : 'running'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            <Pager page={page} totalPages={runs.data.totalPages} onChange={setPage} />
            <button
              type="button"
              disabled={selected.length !== 2}
              onClick={() => navigate(`/compare?a=${selected[0]}&b=${selected[1]}`)}
            >
              Compare selected runs
            </button>
          </>
        )}
      </section>
    </>
  )
}

function LatestSampleView({ latest }: { latest: LatestSample }) {
  if (!latest.sample || !latest.runId) return <p className="muted">No samples received yet.</p>
  const sample = latest.sample
  const memory = usedMemory(sample)
  return (
    <dl className="stats">
      <div>
        <dt>Measured</dt>
        <dd>
          {formatTime(sample.measuredAt)} (<Link to={`/runs/${latest.runId}`}>run</Link>)
        </dd>
      </div>
      <div>
        <dt>CPU</dt>
        <dd>{formatPct(sample.cpuUsagePct)}</dd>
      </div>
      <div>
        <dt>{usedMemoryLabel(memory.basis)}</dt>
        <dd>
          {formatBytes(memory.bytes)} of {formatBytes(sample.memoryTotalBytes)} ({formatPct(memory.pct)})
        </dd>
      </div>
      <div>
        <dt>Interfaces</dt>
        <dd>{sample.interfaces.map((i) => i.name).join(', ') || '—'}</dd>
      </div>
    </dl>
  )
}
