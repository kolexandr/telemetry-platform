package dev.telemetry.backend;

import dev.telemetry.backend.device.Device;
import dev.telemetry.backend.device.DeviceRepository;
import dev.telemetry.backend.security.ApiKeys;
import java.time.Instant;
import java.util.UUID;

public final class TestData {

	public record TestDevice(UUID id, String apiKey) {

		public String bearer() {
			return "Bearer " + apiKey;
		}
	}

	private TestData() {
	}

	public static TestDevice device(DeviceRepository devices) {
		String apiKey = ApiKeys.generate();
		Device device = devices.save(new Device("device", null, null, ApiKeys.hash(apiKey), Instant.now()));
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
}
