import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import type { CreateDeviceResponse } from '../api'
import { useClient } from '../auth/authContext'
import { Pager } from '../components/Pager'
import { ErrorMessage, Loading } from '../components/Status'
import { formatTime } from '../lib/format'
import { useAsync } from '../lib/useAsync'

export function DevicesPage() {
  const client = useClient()
  const [page, setPage] = useState(0)
  const devices = useAsync(() => client.listDevices(page, 20), [client, page])

  return (
    <>
      <h1>Devices</h1>
      {devices.error && <ErrorMessage error={devices.error} />}
      {devices.loading && !devices.data && <Loading />}
      {devices.data && (
        <>
          {devices.data.items.length === 0 ? (
            <p className="muted">No devices yet. Register one below.</p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Name</th>
                  <th>Hostname</th>
                  <th>Registered</th>
                  <th>Last data received</th>
                </tr>
              </thead>
              <tbody>
                {devices.data.items.map((device) => (
                  <tr key={device.id}>
                    <td>
                      <Link to={`/devices/${device.id}`}>{device.name}</Link>
                    </td>
                    <td>{device.hostname ?? '—'}</td>
                    <td>{formatTime(device.createdAt)}</td>
                    <td>{formatTime(device.lastReceivedAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
          <Pager page={page} totalPages={devices.data.totalPages} onChange={setPage} />
        </>
      )}
      <RegisterDevice onRegistered={devices.reload} />
    </>
  )
}

function RegisterDevice({ onRegistered }: { onRegistered(): void }) {
  const client = useClient()
  const [name, setName] = useState('')
  const [hostname, setHostname] = useState('')
  const [created, setCreated] = useState<CreateDeviceResponse | null>(null)
  const [error, setError] = useState<Error | null>(null)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setError(null)
    try {
      const response = await client.registerDevice({ name, hostname: hostname || null, description: null })
      setCreated(response)
      setName('')
      setHostname('')
      onRegistered()
    } catch (e) {
      setError(e as Error)
    }
  }

  return (
    <section className="card">
      <h2>Register a device</h2>
      <form onSubmit={submit} className="inline-form">
        <label>
          Name
          <input value={name} onChange={(e) => setName(e.target.value)} maxLength={100} required />
        </label>
        <label>
          Hostname
          <input value={hostname} onChange={(e) => setHostname(e.target.value)} />
        </label>
        <button type="submit">Register</button>
      </form>
      {error && <ErrorMessage error={error} />}
      {created && (
        <div className="notice" role="status">
          <p>
            API key for <strong>{created.device.name}</strong>. It is shown only once; store it on the device now.
          </p>
          <code className="key">{created.apiKey}</code>
        </div>
      )}
    </section>
  )
}
