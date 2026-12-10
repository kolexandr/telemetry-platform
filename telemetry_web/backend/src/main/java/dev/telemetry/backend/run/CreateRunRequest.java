package dev.telemetry.backend.run;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public record CreateRunRequest(@NotNull UUID id, @NotBlank @Size(max = 200) String name, @NotNull RunMode mode,
		@Size(max = 200) String scenario, @NotNull @Valid RunConfig config, @Size(max = 100) String agentVersion,
		@NotNull Instant startedAt, @Size(max = 2000) String notes) {
}
