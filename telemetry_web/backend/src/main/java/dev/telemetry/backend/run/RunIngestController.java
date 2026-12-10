package dev.telemetry.backend.run;

import dev.telemetry.backend.security.AuthenticatedDevice;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ingest/runs")
public class RunIngestController {

	private final RunIngestService service;

	public RunIngestController(RunIngestService service) {
		this.service = service;
	}

	@PostMapping
	public ResponseEntity<RunDto> create(@AuthenticationPrincipal AuthenticatedDevice device,
			@Valid @RequestBody CreateRunRequest request) {
		RunIngestService.CreateResult result = service.create(device.id(), request);
		if (result.created()) {
			return ResponseEntity.created(URI.create("/api/v1/runs/" + result.run().id())).body(result.run());
		}
		return ResponseEntity.ok(result.run());
	}

	@PostMapping("/{runId}/finish")
	public RunDto finish(@AuthenticationPrincipal AuthenticatedDevice device, @PathVariable UUID runId,
			@Valid @RequestBody FinishRunRequest request) {
		return service.finish(device.id(), runId, request);
	}
}
