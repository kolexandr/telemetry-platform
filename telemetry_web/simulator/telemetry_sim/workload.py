import random
from dataclasses import dataclass

GIB = 1024 ** 3

INTERFACES = ("eth0", "wlan0")


@dataclass(frozen=True)
class WorkloadSettings:
    duration_s: int
    seed: int = 1
    scenario: str = "random"
    spikes_per_hour: float = 6.0
    memory_total_bytes: int = 2 * GIB
    with_available: bool = True
    missing_rate: float = 0.005
    reset_rate: float = 0.0005
    uptime_start_s: int = 3600


class Workload:
    """Deterministic host behaviour per simulated second, shared by fixed and adaptive runs with the same seed."""

    def __init__(self, settings):
        self.settings = settings
        rng = random.Random(settings.seed)
        seconds = settings.duration_s + 1
        self.cpu = self._cpu(rng, seconds)
        self.used_fraction, self.cache_fraction = self._memory(rng, seconds)
        self.cpu_missing = [rng.random() < settings.missing_rate for _ in range(seconds)]
        self.counters = {name: self._counters(rng, name, seconds) for name in INTERFACES}

    def _cpu(self, rng, seconds):
        s = self.settings
        base, spike_left, spike_height, values = 8.0, 0, 0.0, []
        stress = (seconds // 3, 2 * seconds // 3) if s.scenario == "idle-stress-idle" else None
        for second in range(seconds):
            base = min(35.0, max(0.5, base + 0.05 * (8.0 - base) + rng.gauss(0, 1.2)))
            if stress:
                extra = 80.0 * min(1.0, (second - stress[0]) / 32) if stress[0] <= second < stress[1] else 0.0
            else:
                if spike_left == 0 and rng.random() < s.spikes_per_hour / 3600:
                    spike_left, spike_height = rng.randint(30, 180), rng.uniform(40, 85)
                extra = spike_height if spike_left > 0 else 0.0
                spike_left = max(0, spike_left - 1)
            values.append(round(min(100.0, base + extra), 2))
        return values

    def _memory(self, rng, seconds):
        used, cache, load, used_values, cache_values = 0.30, 0.25, 0.0, [], []
        for second in range(seconds):
            load += 0.02 * (self.cpu[second] / 100 - load)
            used = min(0.45, max(0.20, used + rng.gauss(0, 0.002)))
            cache = min(0.35, max(0.10, cache + rng.gauss(0, 0.002)))
            used_values.append(min(0.85, used + 0.35 * load))
            cache_values.append(cache)
        return used_values, cache_values

    def _counters(self, rng, name, seconds):
        busy = name == "eth0"
        rx = tx = 0
        values = []
        for second in range(seconds):
            if second > 0 and rng.random() < self.settings.reset_rate:
                rx = tx = 0
            load = self.cpu[second] / 100
            rx += int((20_000 + 2_000_000 * load if busy else 1_000) * rng.uniform(0.8, 1.2))
            tx += int((5_000 + 300_000 * load if busy else 500) * rng.uniform(0.8, 1.2))
            values.append((rx, tx))
        return values

    def reading(self, second):
        second = min(second, self.settings.duration_s)
        total = self.settings.memory_total_bytes
        used = int(total * self.used_fraction[second])
        cache = int(total * self.cache_fraction[second])
        free = max(int(total * 0.02), total - used - cache)
        available = min(total, free + int(cache * 0.8)) if self.settings.with_available else None
        return {
            "cpuUsagePct": None if self.cpu_missing[second] else self.cpu[second],
            "memoryTotalBytes": total,
            "memoryFreeBytes": free,
            "memoryAvailableBytes": available,
            "uptimeSeconds": self.settings.uptime_start_s + second,
            "interfaces": [
                {"name": name, "rxBytes": self.counters[name][second][0], "txBytes": self.counters[name][second][1]}
                for name in INTERFACES
            ],
        }
