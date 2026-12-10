import type { MemoryBasis, Sample } from '../api'

const BYTE_UNITS = ['B', 'KiB', 'MiB', 'GiB', 'TiB']

export function formatBytes(bytes: number | null | undefined, suffix = ''): string {
  if (bytes === null || bytes === undefined) return '—'
  let value = bytes
  let unit = 0
  while (Math.abs(value) >= 1024 && unit < BYTE_UNITS.length - 1) {
    value /= 1024
    unit++
  }
  return `${value.toFixed(unit === 0 ? 0 : 1)} ${BYTE_UNITS[unit]}${suffix}`
}

export function formatPct(value: number | null | undefined): string {
  return value === null || value === undefined ? '—' : `${value.toFixed(1)} %`
}

export function formatNumber(value: number | null | undefined, digits = 0): string {
  return value === null || value === undefined ? '—' : value.toFixed(digits)
}

export function formatDuration(ms: number | null | undefined): string {
  if (ms === null || ms === undefined) return '—'
  if (ms < 1000) return `${Math.round(ms)} ms`
  const totalSeconds = ms / 1000
  if (totalSeconds < 60) {
    if (Number.isInteger(totalSeconds)) return `${totalSeconds} s`
    return `${totalSeconds.toFixed(totalSeconds < 10 ? 2 : 1)} s`
  }
  const hours = Math.floor(totalSeconds / 3600)
  const minutes = Math.floor((totalSeconds % 3600) / 60)
  const seconds = Math.floor(totalSeconds % 60)
  if (hours > 0) return `${hours} h ${minutes} min`
  return seconds === 0 ? `${minutes} min` : `${minutes} min ${seconds} s`
}

export function formatTime(iso: string | null | undefined): string {
  if (!iso) return '—'
  return new Date(iso).toLocaleString(undefined, { hour12: false })
}

export function usedMemoryLabel(basis: MemoryBasis | null): string {
  return basis === 'free' ? 'Used memory (incl. cache/buffers)' : 'Used memory'
}

export function usedMemory(sample: Sample): { bytes: number; pct: number | null; basis: MemoryBasis } {
  const basis: MemoryBasis = sample.memoryAvailableBytes === null ? 'free' : 'available'
  const bytes = sample.memoryTotalBytes - (sample.memoryAvailableBytes ?? sample.memoryFreeBytes)
  const pct = sample.memoryTotalBytes === 0 ? null : (100 * bytes) / sample.memoryTotalBytes
  return { bytes, pct, basis }
}
