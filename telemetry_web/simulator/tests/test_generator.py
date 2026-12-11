import unittest
from datetime import datetime, timezone

from telemetry_sim.sampler import (ADAPTIVE_INTERVALS_MS, FIXED_INTERVAL_MS, default_start, generate_samples,
                                   next_adaptive_interval, used_memory_pct)
from telemetry_sim.workload import Workload, WorkloadSettings

START = datetime(2026, 12, 10, 8, 0, tzinfo=timezone.utc)


def samples(mode, **settings):
    workload = Workload(WorkloadSettings(**{"duration_s": 3600, **settings}))
    return list(generate_samples(mode, workload, START))


class WorkloadTest(unittest.TestCase):
    def test_same_seed_gives_same_workload(self):
        a = Workload(WorkloadSettings(duration_s=600, seed=7))
        b = Workload(WorkloadSettings(duration_s=600, seed=7))
        c = Workload(WorkloadSettings(duration_s=600, seed=8))
        self.assertEqual(a.cpu, b.cpu)
        self.assertNotEqual(a.cpu, c.cpu)

    def test_values_stay_in_range(self):
        workload = Workload(WorkloadSettings(duration_s=7200, seed=3, spikes_per_hour=30))
        for second in range(0, 7200, 7):
            reading = workload.reading(second)
            if reading["cpuUsagePct"] is not None:
                self.assertTrue(0 <= reading["cpuUsagePct"] <= 100)
            self.assertLessEqual(reading["memoryFreeBytes"], reading["memoryTotalBytes"])
            self.assertLessEqual(reading["memoryAvailableBytes"], reading["memoryTotalBytes"])
            self.assertGreaterEqual(reading["memoryAvailableBytes"], reading["memoryFreeBytes"])
        self.assertGreater(max(workload.cpu), 60, "spikes should occur")

    def test_counters_only_decrease_on_reset(self):
        workload = Workload(WorkloadSettings(duration_s=20000, seed=5, reset_rate=0.001))
        resets = 0
        for name, values in workload.counters.items():
            for (rx0, _), (rx1, _) in zip(values, values[1:]):
                if rx1 < rx0:
                    resets += 1
        self.assertGreater(resets, 0)
        self.assertLess(resets, 100)

    def test_missing_values_and_available_toggle(self):
        workload = Workload(WorkloadSettings(duration_s=5000, seed=2, missing_rate=0.05, with_available=False))
        readings = [workload.reading(s) for s in range(5000)]
        self.assertTrue(any(r["cpuUsagePct"] is None for r in readings))
        self.assertTrue(all(r["memoryAvailableBytes"] is None for r in readings))


class SamplerTest(unittest.TestCase):
    def test_fixed_run_samples_every_15_seconds(self):
        result = samples("fixed")
        self.assertIsNone(result[0]["intervalMs"])
        self.assertEqual([s["sequenceNumber"] for s in result], list(range(len(result))))
        for sample in result[1:]:
            self.assertTrue(FIXED_INTERVAL_MS <= sample["intervalMs"] <= FIXED_INTERVAL_MS + 8)
        self.assertEqual(result[1]["measuredAt"][:19], "2026-12-10T08:00:15")

    def test_adaptive_rule_matches_agent(self):
        self.assertEqual(next_adaptive_interval(20_000, None, (90.0, 10.0)), 20_000)
        self.assertEqual(next_adaptive_interval(20_000, (10.0, 10.0), (30.0, 10.0)), 10_000)
        self.assertEqual(next_adaptive_interval(10_000, (10.0, 10.0), (10.0, 30.0)), 5_000)
        self.assertEqual(next_adaptive_interval(5_000, (10.0, 10.0), (50.0, 10.0)), 5_000)
        self.assertEqual(next_adaptive_interval(5_000, (50.0, 10.0), (50.0, 10.0)), 5_000)
        self.assertEqual(next_adaptive_interval(5_000, (40.0, 10.0), (40.0, 10.0)), 10_000)
        self.assertEqual(next_adaptive_interval(5_000, (None, 10.0), (None, 10.0)), 10_000)
        self.assertEqual(next_adaptive_interval(20_000, (50.0, 10.0), (10.0, 10.0)), 20_000)
        self.assertEqual(next_adaptive_interval(20_000, (None, 10.0), (90.0, 10.0)), 20_000)

    def test_used_memory_prefers_available(self):
        reading = {"memoryTotalBytes": 1000, "memoryFreeBytes": 100, "memoryAvailableBytes": 600}
        self.assertEqual(used_memory_pct(reading), 40.0)
        self.assertEqual(used_memory_pct({**reading, "memoryAvailableBytes": None}), 90.0)

    def test_adaptive_run_uses_all_intervals_under_stress(self):
        result = samples("adaptive", scenario="idle-stress-idle")
        nominal = {round(s["intervalMs"], -3) for s in result[1:]}
        self.assertTrue(nominal >= set(ADAPTIVE_INTERVALS_MS))
        self.assertLess(len(result), len(samples("fixed", scenario="idle-stress-idle")))

    def test_time_compression_backdates_start(self):
        now = datetime(2026, 12, 10, 12, 0, tzinfo=timezone.utc)
        self.assertEqual(default_start(3600, 0, now), datetime(2026, 12, 10, 11, 0, tzinfo=timezone.utc))
        self.assertEqual(default_start(3600, 60, now), datetime(2026, 12, 10, 11, 1, tzinfo=timezone.utc))
        self.assertEqual(default_start(3600, 1, now), now)


if __name__ == "__main__":
    unittest.main()
