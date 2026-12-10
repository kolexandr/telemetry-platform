package dev.telemetry.backend.sample;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record SampleBatchRequest(
		@NotNull @Size(min = 1, max = SampleBatchRequest.MAX_SAMPLES) List<@NotNull @Valid SampleInput> samples) {

	public static final int MAX_SAMPLES = 500;
}
