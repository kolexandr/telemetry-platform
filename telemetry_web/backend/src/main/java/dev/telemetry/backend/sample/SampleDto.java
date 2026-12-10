package dev.telemetry.backend.sample;

import java.time.Instant;
import java.util.List;

public record SampleDto(long sequenceNumber, Instant measuredAt, Instant receivedAt, long elapsedMs, Long intervalMs,
		Double cpuUsagePct, long memoryTotalBytes, long memoryFreeBytes, Long memoryAvailableBytes, long uptimeSeconds,
		List<InterfaceDto> interfaces) {

	public record InterfaceDto(String name, long rxBytes, long txBytes) {
	}
}
