import random
from datetime import datetime, timedelta, timezone

FIXED_INTERVAL_MS = 15_000
ADAPTIVE_INTERVALS_MS = (20_000, 10_000, 5_000)
RISE_THRESHOLD_PCT = 20.0
CPU_BUSY_PCT = 50.0


def run_config(mode, upload_interval_ms, max_batch_samples):
    adaptive = None
    if mode == "adaptive":
        adaptive = {
            "intervalsMs": list(ADAPTIVE_INTERVALS_MS),
            "initialIntervalMs": ADAPTIVE_INTERVALS_MS[0],
            "cpuRiseThresholdPct": RISE_THRESHOLD_PCT,
            "memoryRiseThresholdPct": RISE_THRESHOLD_PCT,
        }
    return {
        "version": 1,
        "fixedIntervalMs": FIXED_INTERVAL_MS if mode == "fixed" else None,
        "adaptive": adaptive,
        "uploadIntervalMs": upload_interval_ms,
        "maxBatchSamples": max_batch_samples,
    }


def next_adaptive_interval(interval_ms, previous, current):
    """Mirrors telemetry_agent/src/adaptive.c: a 20 pp rise speeds up one step, busy CPU holds, otherwise slow down."""
    steps = ADAPTIVE_INTERVALS_MS
    index = steps.index(interval_ms)
    if previous is None:
        return interval_ms
    rose = any(
        now is not None and before is not None and now - before >= RISE_THRESHOLD_PCT
        for before, now in zip(previous, current)
    )
    if rose:
        return steps[min(index + 1, len(steps) - 1)]
    if current[0] is not None and current[0] >= CPU_BUSY_PCT:
        return interval_ms
    return steps[max(index - 1, 0)]


def used_memory_pct(reading):
    total = reading["memoryTotalBytes"]
    available = reading["memoryAvailableBytes"]
    unused = reading["memoryFreeBytes"] if available is None else available
    return 0.0 if total == 0 else 100.0 * (total - unused) / total


def format_time(instant):
    return instant.astimezone(timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z")


def generate_samples(mode, workload, started_at, seed=1):
    """Yields samples in collection order until the workload duration is used up."""
    jitter = random.Random(f"{seed}-{mode}")
    duration_ms = workload.settings.duration_s * 1000
    interval_ms = FIXED_INTERVAL_MS if mode == "fixed" else ADAPTIVE_INTERVALS_MS[0]
    elapsed_ms, previous_elapsed, previous_levels, sequence = 0, None, None, 0
    while elapsed_ms <= duration_ms:
        reading = workload.reading(elapsed_ms // 1000)
        yield {
            "sequenceNumber": sequence,
            "measuredAt": format_time(started_at + timedelta(milliseconds=elapsed_ms)),
            "elapsedMs": elapsed_ms,
            "intervalMs": None if previous_elapsed is None else elapsed_ms - previous_elapsed,
            **reading,
        }
        if mode == "adaptive":
            levels = (reading["cpuUsagePct"], used_memory_pct(reading))
            interval_ms = next_adaptive_interval(interval_ms, previous_levels, levels)
            previous_levels = levels
        previous_elapsed = elapsed_ms
        elapsed_ms += interval_ms + jitter.randint(0, 8)
        sequence += 1


def default_start(duration_s, time_scale, now=None):
    """Backdates the run so that compressed samples are never measured after they are uploaded."""
    now = now or datetime.now(timezone.utc)
    compressed = duration_s if time_scale <= 0 else duration_s * (1 - 1 / time_scale)
    start = now - timedelta(seconds=max(0.0, compressed))
    return start.replace(microsecond=start.microsecond // 1000 * 1000)
