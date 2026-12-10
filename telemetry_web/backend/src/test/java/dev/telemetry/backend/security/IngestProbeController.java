package dev.telemetry.backend.security;

import dev.telemetry.backend.run.RunAccess;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class IngestProbeController {

	private final RunAccess runAccess;

	IngestProbeController(RunAccess runAccess) {
		this.runAccess = runAccess;
	}

	@GetMapping("/api/v1/ingest/test-probe/{runId}")
	String probe(@AuthenticationPrincipal AuthenticatedDevice device, @PathVariable UUID runId) {
		return runAccess.requireOwnedBy(device.id(), runId).getId().toString();
	}
}
