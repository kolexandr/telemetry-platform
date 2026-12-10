package dev.telemetry.backend.sample;

import dev.telemetry.backend.security.AuthenticatedDevice;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SampleIngestController {

	private final SampleIngestService service;

	public SampleIngestController(SampleIngestService service) {
		this.service = service;
	}

	@PostMapping("/api/v1/ingest/runs/{runId}/samples")
	public SampleBatchResponse upload(@AuthenticationPrincipal AuthenticatedDevice device, @PathVariable UUID runId,
			@RequestBody SampleBatchRequest batch) {
		return service.ingest(device.id(), runId, batch);
	}
}
