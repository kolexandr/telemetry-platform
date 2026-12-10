package dev.telemetry.backend.device;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateDeviceRequest(@NotBlank @Size(max = 100) String name, @Size(max = 255) String hostname,
		@Size(max = 1000) String description) {
}
