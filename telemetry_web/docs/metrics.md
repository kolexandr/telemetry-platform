# Telemetry metric semantics

This document defines what every stored and displayed metric means. The
backend, frontend, simulator and agent must all follow it. Storage and API
units are bytes, milliseconds and UTC timestamps; convert only for display.

## Time

| Field | Meaning | Source |
|---|---|---|
| `measured_at` | Device wall-clock time when the sample was taken (UTC). May jump if the device clock is adjusted. | Device |
| `received_at` | Backend time when the batch containing the sample was accepted. Never sent by the device. | Server |
| `elapsed_ms` | Monotonic time since the run began (for example from `CLOCK_MONOTONIC`). Never decreases within a run. | Device |
| `interval_ms` | Actual time since the previous sample in the same run, measured on the monotonic clock. Null for the first sample. This is the collection interval, not the upload interval. | Device |
| `uptime_seconds` | Host uptime (`sysinfo().uptime`). | Device |
| `sequence_number` | Position of the sample within its run, starting at 0 and increasing by 1. Retry identity together with `run_id`. | Device |

Rules:

- Durations and rates are calculated from `elapsed_ms`, never from
  `measured_at`, because wall-clock time can jump.
- Charts place points at `measured_at` (or at `elapsed_ms` when two runs are
  aligned from their start).
- Samples are not evenly spaced. Adaptive runs deliberately change the
  interval (20 → 10 → 5 s and back), and fixed runs drift slightly.
- Upload delay is `received_at - measured_at`. It includes batching, so it
  is not a measure of network latency.

All API timestamps are ISO 8601 with an explicit offset, for example
`2026-12-10T08:15:30.250Z`.

## CPU utilisation — `cpu_usage_pct`

Total system utilisation across all cores, normalised to 0–100 (not a
per-core sum that can exceed 100).

Calculated from two readings of the aggregate `cpu` line in `/proc/stat`:

```
total = user + nice + system + idle + iowait + irq + softirq + steal
idle  = idle + iowait
cpu_usage_pct = 100 × (Δtotal − Δidle) / Δtotal
```

The current agent takes the two readings 1 second apart, so the value
describes that 1-second window, not the whole sampling interval. Null when
the reading fails or `Δtotal` is not positive.

## Memory

| Field | Meaning |
|---|---|
| `memory_total_bytes` | Total usable RAM (`MemTotal`, or `sysinfo().totalram × mem_unit`). |
| `memory_free_bytes` | Completely unused RAM (`MemFree`, or `sysinfo().freeram × mem_unit`). Excludes page cache and buffers, so it is usually small on a healthy system. |
| `memory_available_bytes` | Kernel estimate of memory available for new work without swapping (`MemAvailable` in `/proc/meminfo`). Null when not reported. |

Free and available memory are different metrics and must never be
substituted for each other.

Used memory is derived, not stored:

- If `memory_available_bytes` is present:
  `used = total − available`, labelled **"Used memory"**.
- Otherwise: `used = total − free`, labelled
  **"Used memory (incl. cache/buffers)"**, because it counts reclaimable
  cache as used and overstates memory pressure.

Used-memory percentage is `100 × used / total`.

The current agent reads only `sysinfo()`, so it has no available-memory
value and its adaptive rule uses `total − free`.

## Network interfaces — `sample_interfaces`

| Field | Meaning |
|---|---|
| `interface_name` | Kernel interface name, for example `eth0`. Loopback is excluded. |
| `rx_bytes` | Cumulative received bytes (`/sys/class/net/<if>/statistics/rx_bytes`). |
| `tx_bytes` | Cumulative transmitted bytes (`…/tx_bytes`). |

Counters are stored as cumulative values, as read. One reading per interface
per sample. (The current agent produces one entry per IP address, so an
interface with both IPv4 and IPv6 appears twice; it must be de-duplicated by
name before upload.)

### Rates

Bytes per second between two consecutive samples of the same run and the
same interface:

```
rate = (current_counter − previous_counter)
       / ((current_elapsed_ms − previous_elapsed_ms) / 1000.0)
```

The rate is **null** when:

- it is the first reading of that interface in the run,
- the counter decreased (counter reset, interface re-created or wrap-around),
- the elapsed-time difference is zero or negative,
- either counter is missing.

Rates are never calculated across runs. The rate describes the interval
`(previous_elapsed_ms, current_elapsed_ms]` and is plotted at the current
sample.

## Missing values

A value that was not measured is null. It is never stored or returned as
0, and charts show it as a gap, not as a drop to zero. Required columns
(memory total/free, uptime, elapsed time, interface counters) must be
present for a sample to be accepted.

## Aggregation of irregular samples

Raw samples are irregular, so averages are time-weighted rather than plain
averages over sample count. Otherwise an adaptive run, which samples more
often during spikes, would over-represent spikes.

### Interpolation model

Gauges (CPU percentage, memory) use **step interpolation (sample and hold)**:
a sample's value is assumed to hold from its `elapsed_ms` until the next
sample's `elapsed_ms`.

- The weight of a sample is the time it holds: `next_elapsed_ms − elapsed_ms`.
- **Gap limit:** a value holds for at most `max_hold_ms` (default 60,000 ms,
  three times the longest adaptive interval). Time beyond that is a gap and
  carries no weight.
- The last sample in a range holds until the end of the range or
  `max_hold_ms`, whichever comes first.
- Samples with a null value carry no weight, and their hold time is a gap.

Network rates already describe an interval, so each rate is weighted by its
own interval length (`current_elapsed_ms − previous_elapsed_ms`, capped at
`max_hold_ms`).

### Time-weighted average

```
avg = Σ(value_i × weight_i) / Σ(weight_i)
```

Null when `Σ weight_i = 0`.

### Chart buckets (`/series`)

- The requested range is split into equal time buckets so that a series has
  at most 2,000 points (`bucket_ms = ceil(range_ms / max_points)`, never
  smaller than 1,000 ms).
- Each bucket returns `avg` (time-weighted, using only the portion of each
  hold interval that falls inside the bucket), `min` and `max` (over the
  values whose hold or rate interval overlaps the bucket, so a value held
  from an earlier sample counts) and `count` (raw samples whose position is
  inside the bucket).
- On the `time` axis a hold interval starts at `measured_at` and lasts the
  monotonic `elapsed_ms` difference, so wall-clock jumps do not stretch it.
- A bucket with no weighted time returns null values (a gap), never 0.
- When the range is small enough, raw points are returned instead of
  buckets.
- Aggregation runs in the database; the backend never loads a whole run
  into memory.

## Comparing fixed and adaptive runs

Comparison metrics per run:

- sample count, samples per hour, and estimated uploaded payload bytes;
- interval distribution (min, median, mean and max of `interval_ms`);
- time-weighted average, min and max for CPU and used memory;
- time spent at each adaptive interval.

Runs are aligned by `elapsed_ms` from their start. Comparing the shape of
two series (for example, reconstruction error of the adaptive series against
the fixed one) is only meaningful when both runs observed the same workload,
such as simulator runs from the same seed or concurrent runs on one host.
The scenario must be recorded in `collection_runs.scenario`.

What these metrics cannot show: the agent's own CPU or memory overhead,
and how well it detects events. Host CPU includes every process, so those
need separate measurements (for example per-process `/proc/<pid>/stat`
readings or controlled injected events) and must not be inferred from host
metrics alone.
