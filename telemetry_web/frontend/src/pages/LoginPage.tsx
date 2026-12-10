import { useState, type FormEvent } from 'react'
import { ApiError } from '../api'
import { useAuth } from '../auth/authContext'

export function LoginPage() {
  const { login } = useAuth()
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await login({ username, password })
    } catch (e) {
      setError(e instanceof ApiError && e.status === 401 ? 'Wrong username or password' : String((e as Error).message))
    } finally {
      setBusy(false)
    }
  }

  return (
    <main className="login">
      <h1>Telemetry</h1>
      <form onSubmit={submit} className="card">
        <label>
          Operator
          <input value={username} onChange={(e) => setUsername(e.target.value)} autoComplete="username" required />
        </label>
        <label>
          Password
          <input
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            autoComplete="current-password"
            required
          />
        </label>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        <button type="submit" disabled={busy}>
          Log in
        </button>
        <p className="muted small">Credentials stay in memory and are forgotten when the page is reloaded.</p>
      </form>
    </main>
  )
}
