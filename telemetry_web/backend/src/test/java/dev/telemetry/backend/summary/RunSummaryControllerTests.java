package dev.telemetry.backend.summary;

import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.telemetry.backend.IntegrationTest;
import dev.telemetry.backend.TestData;
import dev.telemetry.backend.TestData.TestDevice;
import dev.telemetry.backend.device.DeviceRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

class RunSummaryControllerTests extends IntegrationTest {

	private static final Instant T0 = Instant.parse("2026-12-10T08:00:00Z");

	@Autowired
	MockMvc mvc;

	@Autowired
	DeviceRepository devices;

	TestDevice device;

	UUID runId;

	@BeforeEach
	void setUp() throws Exception {
		device = TestData.device(devices);
		runId = UUID.randomUUID();
		mvc.perform(post("/api/v1/ingest/runs").header(HttpHeaders.AUTHORIZATION, device.bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content(TestData.adaptiveRunJson(runId, T0.toString()))).andExpect(status().isCreated());
	}

	@Test
	void summarisesIrregularAdaptiveRun() throws Exception {
		upload(sample(0, 0, null, 10.0, 1000), sample(1, 20000, 20000L, 50.0, 3000),
				sample(2, 30000, 10000L, 90.0, 2000), sample(3, 35000, 5000L, 90.0, 2500),
				sample(4, 40000, 5000L, 10.0, 2600));
		summary().andExpect(status().isOk())
			.andExpect(jsonPath("$.mode").value("adaptive"))
			.andExpect(jsonPath("$.sampleCount").value(5))
			.andExpect(jsonPath("$.firstMeasuredAt").value("2026-12-10T08:00:00Z"))
			.andExpect(jsonPath("$.lastMeasuredAt").value("2026-12-10T08:00:40Z"))
			.andExpect(jsonPath("$.durationMs").value(40000))
			.andExpect(jsonPath("$.samplesPerHour").value(closeTo(450.0, 1e-9)))
			.andExpect(jsonPath("$.intervalMs.min").value(5000))
			.andExpect(jsonPath("$.intervalMs.median").value(closeTo(7500.0, 1e-9)))
			.andExpect(jsonPath("$.intervalMs.mean").value(closeTo(10000.0, 1e-9)))
			.andExpect(jsonPath("$.intervalMs.max").value(20000))
			.andExpect(jsonPath("$.timeAtIntervalMs[0].intervalMs").value(20000))
			.andExpect(jsonPath("$.timeAtIntervalMs[2].intervalMs").value(5000))
			.andExpect(jsonPath("$.timeAtIntervalMs[2].sampleCount").value(2))
			.andExpect(jsonPath("$.timeAtIntervalMs[2].totalMs").value(10000))
			.andExpect(jsonPath("$.cpuUsagePct.avg").value(closeTo(40.0, 1e-9)))
			.andExpect(jsonPath("$.cpuUsagePct.min").value(10.0))
			.andExpect(jsonPath("$.cpuUsagePct.max").value(90.0))
			.andExpect(jsonPath("$.memoryUsedPct.avg").value(closeTo(50.0, 1e-9)))
			.andExpect(jsonPath("$.memoryUsedPct.basis").value("free"))
			.andExpect(jsonPath("$.network[0].interface").value("eth0"))
			.andExpect(jsonPath("$.network[0].rxBytes").value(2600))
			.andExpect(jsonPath("$.uploadDelayMs.max").value(greaterThan(0.0)));
	}

	@Test
	void emptyRunHasNullStatistics() throws Exception {
		summary().andExpect(status().isOk())
			.andExpect(jsonPath("$.sampleCount").value(0))
			.andExpect(jsonPath("$.durationMs").value(nullValue()))
			.andExpect(jsonPath("$.samplesPerHour").value(nullValue()))
			.andExpect(jsonPath("$.cpuUsagePct.avg").value(nullValue()))
			.andExpect(jsonPath("$.memoryUsedPct.basis").value(nullValue()))
			.andExpect(jsonPath("$.network.length()").value(0));
	}

	@Test
	void unknownRunIsNotFound() throws Exception {
		mvc.perform(get("/api/v1/runs/" + UUID.randomUUID() + "/summary")
			.with(httpBasic(OPERATOR_USERNAME, OPERATOR_PASSWORD))).andExpect(status().isNotFound());
	}

	private ResultActions summary() throws Exception {
		return mvc.perform(
				get("/api/v1/runs/" + runId + "/summary").with(httpBasic(OPERATOR_USERNAME, OPERATOR_PASSWORD)));
	}

	private void upload(String... samples) throws Exception {
		mvc.perform(post("/api/v1/ingest/runs/" + runId + "/samples").header(HttpHeaders.AUTHORIZATION, device.bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"samples\":[" + String.join(",", samples) + "]}")).andExpect(status().isOk());
	}

	private static String sample(long seq, long elapsedMs, Long intervalMs, double cpu, long rxBytes) {
		return """
				{"sequenceNumber":%d,"measuredAt":"%s","elapsedMs":%d,"intervalMs":%s,"cpuUsagePct":%s,
				 "memoryTotalBytes":1000,"memoryFreeBytes":500,"memoryAvailableBytes":null,"uptimeSeconds":1,
				 "interfaces":[{"name":"eth0","rxBytes":%d,"txBytes":0}]}"""
			.formatted(seq, T0.plusMillis(elapsedMs), elapsedMs, intervalMs, cpu, rxBytes);
	}
}
