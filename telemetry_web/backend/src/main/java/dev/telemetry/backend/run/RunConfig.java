package dev.telemetry.backend.run;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record RunConfig(@NotNull Integer version, Long fixedIntervalMs, @Valid Adaptive adaptive,
		@NotNull Long uploadIntervalMs, @NotNull Integer maxBatchSamples) {

	public record Adaptive(@NotNull List<Long> intervalsMs, @NotNull Long initialIntervalMs, Double cpuRiseThresholdPct,
			Double memoryRiseThresholdPct) {
	}
}
