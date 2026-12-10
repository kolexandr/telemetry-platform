package dev.telemetry.backend.series;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import dev.telemetry.backend.security.AccountPrincipal;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SeriesController {

	private final SeriesService service;

	public SeriesController(SeriesService service) {
		this.service = service;
	}

	@GetMapping("/api/v1/runs/{runId}/series")
	public SeriesDto series(@AuthenticationPrincipal AccountPrincipal user, @PathVariable UUID runId, @RequestParam String metric,
			@RequestParam(name = "interface", required = false) String interfaceName,
			@RequestParam(defaultValue = "time") String axis, @RequestParam(required = false) String from,
			@RequestParam(required = false) String to,
			@RequestParam(defaultValue = "" + SeriesService.MAX_POINTS) int maxPoints) {
		return service.series(user.id(), runId, metric, interfaceName, axis, from, to, maxPoints);
	}
}
