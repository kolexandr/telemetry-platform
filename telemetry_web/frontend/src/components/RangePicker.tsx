import { fromLocalInput, presetRange, toLocalInput, type TimeRange } from '../lib/timeRange'

interface Props {
  start: string
  end: string | null
  value: TimeRange
  onChange(range: TimeRange): void
}

const PRESETS: [string, number | null][] = [
  ['Whole run', null],
  ['First 15 min', 15],
  ['First hour', 60],
  ['Last 15 min', -15],
  ['Last hour', -60],
]

export function RangePicker({ start, end, value, onChange }: Props) {
  return (
    <div className="controls">
      {PRESETS.map(([label, minutes]) => (
        <button key={label} type="button" onClick={() => onChange(presetRange(start, end, minutes))}>
          {label}
        </button>
      ))}
      <label>
        From
        <input
          type="datetime-local"
          step={1}
          value={toLocalInput(value.from)}
          onChange={(e) => onChange({ ...value, from: fromLocalInput(e.target.value) })}
        />
      </label>
      <label>
        To
        <input
          type="datetime-local"
          step={1}
          value={toLocalInput(value.to)}
          onChange={(e) => onChange({ ...value, to: fromLocalInput(e.target.value) })}
        />
      </label>
    </div>
  )
}
