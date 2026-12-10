package dev.telemetry.backend;

import dev.telemetry.backend.device.Device;
import dev.telemetry.backend.device.DeviceRepository;
import dev.telemetry.backend.security.ApiKeys;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

public final class TestData {

	public record TestDevice(UUID id, String apiKey) {

		public String bearer() {
			return "Bearer " + apiKey;
		}
	}

	private TestData() {
	}

	public static TestDevice device(DeviceRepository devices) {
		return device(devices, null);
	}

	public static TestDevice device(DeviceRepository devices, UUID ownerId) {
		String apiKey = ApiKeys.generate();
		Device device = devices.save(new Device(ownerId, "device", null, null, ApiKeys.hash(apiKey), Instant.now()));
		return new TestDevice(device.getId(), apiKey);
	}

	public static String fixedRunJson(UUID id, String startedAt) {
		return """
				{"id":"%s","name":"fixed run","mode":"fixed","scenario":"idle","agentVersion":"0.3.0",
				 "startedAt":"%s","notes":null,
				 "config":{"version":1,"fixedIntervalMs":15000,"adaptive":null,"uploadIntervalMs":60000,"maxBatchSamples":500}}
				""".formatted(id, startedAt);
	}

	public static String adaptiveRunJson(UUID id, String startedAt) {
		return """
				{"id":"%s","name":"adaptive run","mode":"adaptive","startedAt":"%s",
				 "config":{"version":1,"fixedIntervalMs":null,"uploadIntervalMs":60000,"maxBatchSamples":500,
				  "adaptive":{"intervalsMs":[20000,10000,5000],"initialIntervalMs":20000,
				   "cpuRiseThresholdPct":20.0,"memoryRiseThresholdPct":20.0}}}
				""".formatted(id, startedAt);
	}

	public static String batch(long... sequenceNumbers) {
		return LongStream.of(sequenceNumbers).mapToObj(TestData::sample)
			.collect(Collectors.joining(",", "{\"samples\":[", "]}"));
	}

	public static String sample(long seq) {
		return """
				{"sequenceNumber":%d,"measuredAt":"2026-12-10T08:%02d:%02d.120Z","elapsedMs":%d,"intervalMs":15000,
				 "cpuUsagePct":12.5,"memoryTotalBytes":1000,"memoryFreeBytes":500,"memoryAvailableBytes":700,
				 "uptimeSeconds":100,"interfaces":[{"name":"eth0","rxBytes":%d,"txBytes":10},
				 {"name":"wlan0","rxBytes":5,"txBytes":5}]}"""
			.formatted(seq, (seq * 15) / 60 % 60, (seq * 15) % 60, seq * 15000, 1000 + seq * 100);
	}
}
