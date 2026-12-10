package dev.telemetry.backend.sample;

import java.time.Instant;

public record SampleBatchResponse(int inserted, int duplicates, Instant receivedAt) {
}
