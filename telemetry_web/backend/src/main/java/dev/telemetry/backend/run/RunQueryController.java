package dev.telemetry.backend.run;

import dev.telemetry.backend.common.PageResponse;
import dev.telemetry.backend.sample.LatestSampleDto;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class RunQueryController {

	private final RunQueryService service;

	public RunQueryController(RunQueryService service) {
		this.service = service;
	}

	@GetMapping("/devices/{deviceId}/runs")
	public PageResponse<RunDto> runsForDevice(@PathVariable UUID deviceId,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "50") @Min(1) @Max(100) int size) {
		return service.listForDevice(deviceId, page, size);
	}

	@GetMapping("/devices/{deviceId}/latest")
	public LatestSampleDto latest(@PathVariable UUID deviceId) {
		return service.latestForDevice(deviceId);
	}

	@GetMapping("/runs/{runId}")
	public RunDto run(@PathVariable UUID runId) {
		return service.get(runId);
	}
}
