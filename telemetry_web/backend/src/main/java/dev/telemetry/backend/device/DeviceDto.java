package dev.telemetry.backend.device;

import java.time.Instant;
import java.util.UUID;

public record DeviceDto(UUID id, String name, String hostname, String description, Instant createdAt,
		Instant lastReceivedAt) {

	static DeviceDto from(Device device) {
		return new DeviceDto(device.getId(), device.getName(), device.getHostname(), device.getDescription(),
				device.getCreatedAt(), device.getLastReceivedAt());
	}
}
