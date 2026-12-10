export interface TimeRange {
  from?: string
  to?: string
}

export function presetRange(start: string, end: string | null, minutes: number | null, now = Date.now()): TimeRange {
  if (minutes === null) return {}
  const startMs = Date.parse(start)
  const endMs = end ? Date.parse(end) : now
  if (minutes > 0) return { from: iso(startMs), to: iso(Math.min(endMs, startMs + minutes * 60_000)) }
  return { from: iso(Math.max(startMs, endMs + minutes * 60_000)), to: iso(endMs) }
}

export function toLocalInput(value?: string): string {
  if (!value) return ''
  const date = new Date(value)
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60_000)
  return local.toISOString().slice(0, 19)
}

export function fromLocalInput(value: string): string | undefined {
  return value ? new Date(value).toISOString() : undefined
}

function iso(ms: number): string {
  return new Date(ms).toISOString()
}
