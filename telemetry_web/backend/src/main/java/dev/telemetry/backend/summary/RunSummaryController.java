package dev.telemetry.backend.summary;

import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RunSummaryController {

	private final RunSummaryService service;

	public RunSummaryController(RunSummaryService service) {
		this.service = service;
	}

	@GetMapping("/api/v1/runs/{runId}/summary")
	public RunSummaryDto summary(@PathVariable UUID runId) {
		return service.summary(runId);
	}
}
