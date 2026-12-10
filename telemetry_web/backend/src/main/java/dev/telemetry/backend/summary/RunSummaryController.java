package dev.telemetry.backend.summary;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import dev.telemetry.backend.security.AccountPrincipal;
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
	public RunSummaryDto summary(@AuthenticationPrincipal AccountPrincipal user, @PathVariable UUID runId) {
		return service.summary(user.id(), runId);
	}
}
