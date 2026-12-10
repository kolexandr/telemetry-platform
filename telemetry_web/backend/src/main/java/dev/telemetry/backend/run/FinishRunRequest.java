package dev.telemetry.backend.run;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;

public record FinishRunRequest(@NotNull Instant endedAt) {
}
