import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { ApiError } from '../api'
import { useAuth } from '../auth/authContext'

const MIN_PASSWORD = 8
const MAX_PASSWORD_BYTES = 72

export function RegisterPage() {
  const { register } = useAuth()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    const problem = validate(password, confirm)
    if (problem) {
      setError(problem)
      return
    }
    setBusy(true)
    setError(null)
    try {
      await register(email, password)
    } catch (e) {
      setError(describe(e))
      setBusy(false)
    }
  }

  return (
    <main className="login">
      <h1>Telemetry</h1>
      <form onSubmit={submit} className="card">
        <h2>Create an account</h2>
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
            autoComplete="new-password"
            minLength={MIN_PASSWORD}
            required
          />
        </label>
        <label>
          Repeat password
          <input
            type="password"
            value={confirm}
            onChange={(e) => setConfirm(e.target.value)}
            autoComplete="new-password"
            required
          />
        </label>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        <button type="submit" disabled={busy}>
          Create account
        </button>
        <p className="muted small">
          At least {MIN_PASSWORD} characters. Already registered? <Link to="/login">Log in</Link>
        </p>
      </form>
    </main>
  )
}

function validate(password: string, confirm: string): string | null {
  if (password.length < MIN_PASSWORD) return `Password must be at least ${MIN_PASSWORD} characters`
  if (new TextEncoder().encode(password).length > MAX_PASSWORD_BYTES) return 'Password is too long'
  if (password !== confirm) return 'Passwords do not match'
  return null
}

function describe(e: unknown): string {
  if (e instanceof ApiError) {
    if (e.status === 409) return 'An account with this email already exists'
    const fields = e.problem?.errors?.map((f) => `${f.field} ${f.message}`)
    if (fields?.length) return fields.join('; ')
  }
  return (e as Error).message
}
