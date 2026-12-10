package dev.telemetry.backend.sample;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import dev.telemetry.backend.security.AccountPrincipal;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SampleQueryController {

	private final SampleQueryService service;

	public SampleQueryController(SampleQueryService service) {
		this.service = service;
	}

	@GetMapping("/api/v1/runs/{runId}/samples")
	public SamplePageDto samples(@AuthenticationPrincipal AccountPrincipal user, @PathVariable UUID runId, @RequestParam(required = false) Long afterSequence,
			@RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
			@RequestParam(defaultValue = "500") @Min(1) @Max(1000) int limit) {
		return service.page(user.id(), runId, afterSequence, from, to, limit);
	}
}
