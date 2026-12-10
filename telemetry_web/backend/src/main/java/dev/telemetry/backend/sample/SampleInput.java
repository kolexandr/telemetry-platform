package dev.telemetry.backend.sample;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public record SampleInput(@NotNull @Min(0) Long sequenceNumber, @NotNull Instant measuredAt,
		@NotNull @Min(0) Long elapsedMs, @Positive Long intervalMs,
		@DecimalMin("0") @DecimalMax("100") Double cpuUsagePct, @NotNull @Min(0) Long memoryTotalBytes,
		@NotNull @Min(0) Long memoryFreeBytes, @Min(0) Long memoryAvailableBytes, @NotNull @Min(0) Long uptimeSeconds,
		@NotNull @Size(max = 64) List<@NotNull @Valid InterfaceInput> interfaces) {

	public record InterfaceInput(@NotNull @Size(min = 1, max = 64) String name, @NotNull @Min(0) Long rxBytes,
			@NotNull @Min(0) Long txBytes) {
	}
}
