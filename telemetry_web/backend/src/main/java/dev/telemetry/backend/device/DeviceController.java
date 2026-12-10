package dev.telemetry.backend.device;

import dev.telemetry.backend.common.PageResponse;
import dev.telemetry.backend.security.AccountPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/devices")
public class DeviceController {

	private final DeviceService devices;

	public DeviceController(DeviceService devices) {
		this.devices = devices;
	}

	@PostMapping
	public ResponseEntity<CreateDeviceResponse> register(@AuthenticationPrincipal AccountPrincipal user,
			@Valid @RequestBody CreateDeviceRequest request) {
		CreateDeviceResponse response = devices.register(user.id(), request);
		return ResponseEntity.created(URI.create("/api/v1/devices/" + response.device().id())).body(response);
	}

	@GetMapping
	public PageResponse<DeviceDto> list(@AuthenticationPrincipal AccountPrincipal user, @RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "50") @Min(1) @Max(100) int size) {
		return devices.list(user.id(), page, size);
	}

	@GetMapping("/{deviceId}")
	public DeviceDto get(@AuthenticationPrincipal AccountPrincipal user, @PathVariable UUID deviceId) {
		return devices.get(user.id(), deviceId);
	}
}
