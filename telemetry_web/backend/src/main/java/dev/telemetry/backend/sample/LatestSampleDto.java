package dev.telemetry.backend.sample;

import java.util.UUID;

public record LatestSampleDto(UUID runId, SampleDto sample) {
}
