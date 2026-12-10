package dev.telemetry.backend.run;

import java.time.Instant;
import java.util.UUID;

public record RunDto(UUID id, UUID deviceId, String name, RunMode mode, String scenario, RunConfig config,
		String agentVersion, Instant startedAt, Instant endedAt, String notes) {
}
