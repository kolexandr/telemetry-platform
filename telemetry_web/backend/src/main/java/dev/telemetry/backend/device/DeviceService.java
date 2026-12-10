package dev.telemetry.backend.device;

import dev.telemetry.backend.common.NotFoundException;
import dev.telemetry.backend.common.PageResponse;
import dev.telemetry.backend.security.ApiKeys;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeviceService {

	private final DeviceRepository devices;

	private final Clock clock;

	public DeviceService(DeviceRepository devices, Clock clock) {
		this.devices = devices;
		this.clock = clock;
	}

	@Transactional
	public CreateDeviceResponse register(UUID ownerId, CreateDeviceRequest request) {
		String apiKey = ApiKeys.generate();
		Device device = devices.save(new Device(ownerId, request.name().strip(), request.hostname(), request.description(),
				ApiKeys.hash(apiKey), Instant.now(clock)));
		return new CreateDeviceResponse(DeviceDto.from(device), apiKey);
	}

	@Transactional(readOnly = true)
	public PageResponse<DeviceDto> list(UUID ownerId, int page, int size) {
		PageRequest request = PageRequest.of(page, size, Sort.by("name", "id"));
		return PageResponse.of(devices.findByOwnerId(ownerId, request), DeviceDto::from);
	}

	@Transactional(readOnly = true)
	public DeviceDto get(UUID ownerId, UUID id) {
		return devices.findByIdAndOwnerId(id, ownerId).map(DeviceDto::from).orElseThrow(() -> new NotFoundException("Device not found"));
	}
}
