import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { ApiError } from '../api'
import { useAuth } from '../auth/authContext'

export function LoginPage() {
  const { login } = useAuth()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await login(email, password)
    } catch (e) {
      setError(e instanceof ApiError && e.status === 401 ? 'Wrong email or password' : (e as Error).message)
      setBusy(false)
    }
  }

  return (
    <main className="login">
      <h1>Telemetry</h1>
      <form onSubmit={submit} className="card">
        <h2>Log in</h2>
        <label>
          Email
          <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" required />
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
        <p className="muted small">
          No account yet? <Link to="/register">Create one</Link>
        </p>
      </form>
    </main>
  )
}
