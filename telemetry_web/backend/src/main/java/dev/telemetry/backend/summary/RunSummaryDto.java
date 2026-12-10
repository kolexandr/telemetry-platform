package dev.telemetry.backend.summary;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.telemetry.backend.run.RunMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RunSummaryDto(UUID runId, RunMode mode, long sampleCount, Instant firstMeasuredAt,
		Instant lastMeasuredAt, Long durationMs, Double samplesPerHour, IntervalStats intervalMs,
		List<IntervalShare> timeAtIntervalMs, GaugeStats cpuUsagePct, MemoryStats memoryUsedPct,
		List<NetworkTotal> network, DelayStats uploadDelayMs) {

	public record IntervalStats(Long min, Double median, Double mean, Long max) {
	}

	public record IntervalShare(long intervalMs, long sampleCount, long totalMs) {
	}

	public record GaugeStats(Double avg, Double min, Double max) {
	}

	public record MemoryStats(Double avg, Double min, Double max, String basis) {
	}

	public record NetworkTotal(@JsonProperty("interface") String interfaceName, long rxBytes, long txBytes) {
	}

	public record DelayStats(Double median, Double max) {
	}
}
