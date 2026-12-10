import { Area, CartesianGrid, ComposedChart, Legend, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import type { Series } from '../api'
import { toChartPoints } from '../lib/chartData'
import { formatBytes, formatDuration } from '../lib/format'

export interface ChartLine {
  key: string
  label: string
  color: string
  series: Series
}

export function MetricChart({ lines, height = 320 }: { lines: ChartLine[]; height?: number }) {
  if (lines.length === 0) return null
  const { axis, unit } = lines[0].series
  const data = lines.map((line) => ({ line, points: toChartPoints(line.series) }))
  const empty = data.every((d) => d.points.length === 0)
  if (empty) return <p className="muted">No samples in this range.</p>

  const formatX = (value: number) =>
    axis === 'time' ? new Date(value).toLocaleTimeString(undefined, { hour12: false }) : formatDuration(value)
  const formatY = (value: number) =>
    unit === 'percent' ? `${value.toFixed(0)} %` : formatBytes(value, unit === 'bytes/s' ? '/s' : '')

  return (
    <div className="chart" data-testid="metric-chart">
      <ResponsiveContainer width="100%" height={height}>
        <ComposedChart margin={{ top: 8, right: 16, bottom: 8, left: 16 }}>
          <CartesianGrid stroke="#eaeef2" />
          <XAxis
            dataKey="x"
            type="number"
            scale={axis === 'time' ? 'time' : 'linear'}
            domain={['dataMin', 'dataMax']}
            tickFormatter={formatX}
            allowDuplicatedCategory={false}
          />
          <YAxis
            tickFormatter={formatY}
            domain={unit === 'percent' ? [0, 100] : ['auto', 'auto']}
            width={90}
          />
          <Tooltip
            labelFormatter={(value) =>
              axis === 'time' ? new Date(Number(value)).toLocaleString(undefined, { hour12: false }) : formatDuration(Number(value))
            }
            formatter={(value) =>
              Array.isArray(value) ? value.map((v) => formatY(Number(v))).join(' – ') : formatY(Number(value))
            }
          />
          {lines.length > 1 && <Legend />}
          {data.map(({ line, points }) =>
            line.series.bucketMs !== null ? (
              <Area
                key={`${line.key}-band`}
                data={points}
                dataKey="band"
                name={`${line.label} min–max`}
                stroke="none"
                fill={line.color}
                fillOpacity={0.15}
                connectNulls={false}
                isAnimationActive={false}
                legendType="none"
              />
            ) : null,
          )}
          {data.map(({ line, points }) => (
            <Line
              key={line.key}
              data={points}
              dataKey="avg"
              name={line.label}
              stroke={line.color}
              dot={line.series.bucketMs === null && points.length < 200 ? { r: 2 } : false}
              connectNulls={false}
              isAnimationActive={false}
              strokeWidth={1.5}
            />
          ))}
        </ComposedChart>
      </ResponsiveContainer>
    </div>
  )
}
