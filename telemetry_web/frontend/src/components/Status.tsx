import { ApiError } from '../api'

export function Loading() {
  return <p className="muted">Loading…</p>
}

export function ErrorMessage({ error }: { error: Error }) {
  const fields = error instanceof ApiError ? (error.problem?.errors ?? []) : []
  return (
    <div className="error" role="alert">
      <p>{error.message}</p>
      {fields.length > 0 && (
        <ul>
          {fields.map((f) => (
            <li key={f.field}>
              <code>{f.field}</code> {f.message}
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
