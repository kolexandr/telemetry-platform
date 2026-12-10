package dev.telemetry.backend.series;

import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.contains;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

class SeriesControllerTests extends IntegrationTest {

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
			.content(TestData.fixedRunJson(runId, T0.toString()))).andExpect(status().isCreated());
	}

	@Test
	void smallRangeReturnsRawPoints() throws Exception {
		upload(sample(0, 0, 10.0, null, 1000L), sample(1, 15000, null, null, 1000L), sample(2, 30000, 30.0, null, 1000L));
		series("metric=cpuUsagePct").andExpect(status().isOk())
			.andExpect(jsonPath("$.bucketMs").value(nullValue()))
			.andExpect(jsonPath("$.unit").value("percent"))
			.andExpect(jsonPath("$.points.length()").value(3))
			.andExpect(jsonPath("$.points[0].t").value("2026-12-10T08:00:00Z"))
			.andExpect(jsonPath("$.points[0].elapsedMs").value(nullValue()))
			.andExpect(jsonPath("$.points[1].avg").value(nullValue()))
			.andExpect(jsonPath("$.points[2].max").value(30.0))
			.andExpect(jsonPath("$.points[2].count").value(1));
	}

	@Test
	void bucketsAreTimeWeighted() throws Exception {
		List<String> samples = new ArrayList<>();
		for (int i = 0; i < 12; i++) {
			samples.add(sample(i, i * 10_000L, Math.min(i * 10.0, 100.0), null, 1000L));
		}
		upload(samples.toArray(String[]::new));
		series("metric=cpuUsagePct&axis=elapsed&from=0&to=120000&maxPoints=10").andExpect(status().isOk())
			.andExpect(jsonPath("$.bucketMs").value(12000))
			.andExpect(jsonPath("$.points.length()").value(10))
			.andExpect(jsonPath("$.points[0].elapsedMs").value(0))
			.andExpect(jsonPath("$.points[0].t").value(nullValue()))
			.andExpect(jsonPath("$.points[0].avg").value(closeTo(20000.0 / 12000, 1e-9)))
			.andExpect(jsonPath("$.points[0].min").value(0.0))
			.andExpect(jsonPath("$.points[0].max").value(10.0))
			.andExpect(jsonPath("$.points[0].count").value(2))
			.andExpect(jsonPath("$.points[9].elapsedMs").value(108000))
			.andExpect(jsonPath("$.points[9].avg").value(closeTo(100.0, 1e-9)));
	}

	@Test
	void longGapsAreNullNotZero() throws Exception {
		List<String> samples = new ArrayList<>();
		for (int i = 0; i <= 10; i++) {
			samples.add(sample(i, i * 1000L, 10.0, null, 1000L));
		}
		samples.add(sample(11, 200_000, 20.0, null, 1000L));
		upload(samples.toArray(String[]::new));
		series("metric=cpuUsagePct&axis=elapsed&maxPoints=10").andExpect(status().isOk())
			.andExpect(jsonPath("$.bucketMs").value(20001))
			.andExpect(jsonPath("$.points[3].avg").value(closeTo(10.0, 1e-9)))
			.andExpect(jsonPath("$.points[5].avg").value(nullValue()))
			.andExpect(jsonPath("$.points[5].min").value(nullValue()))
			.andExpect(jsonPath("$.points[5].count").value(0))
			.andExpect(jsonPath("$.points[9].avg").value(closeTo(20.0, 1e-9)));
	}

	@Test
	void ratesFollowCounterRules() throws Exception {
		upload(sample(0, 0, 1.0, null, 1000L), sample(1, 1000, 1.0, null, 3000L), sample(2, 2000, 1.0, null, 2000L),
				sample(3, 3000, 1.0, null, 2500L), sample(4, 4000, 1.0, null, null), sample(5, 5000, 1.0, null, 2600L));
		series("metric=rxRate&interface=eth0").andExpect(status().isOk())
			.andExpect(jsonPath("$.unit").value("bytes/s"))
			.andExpect(jsonPath("$.interface").value("eth0"))
			.andExpect(jsonPath("$.points[*].avg").value(contains(nullValue(), closeTo(2000.0, 1e-9), nullValue(),
					closeTo(500.0, 1e-9), nullValue(), nullValue())));
		series("metric=rxRate").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("interface"));
	}

	@Test
	void usedMemoryPrefersAvailable() throws Exception {
		upload(sample(0, 0, 1.0, 700L, 1L));
		series("metric=memoryUsedPct").andExpect(jsonPath("$.memoryBasis").value("available"))
			.andExpect(jsonPath("$.points[0].avg").value(closeTo(30.0, 1e-9)));
		series("metric=cpuUsagePct").andExpect(jsonPath("$.memoryBasis").value(nullValue()));
	}

	@Test
	void usedMemoryFallsBackToFree() throws Exception {
		upload(sample(0, 0, 1.0, null, 1L));
		series("metric=memoryUsedBytes").andExpect(jsonPath("$.memoryBasis").value("free"))
			.andExpect(jsonPath("$.points[0].avg").value(500.0));
	}

	@Test
	void emptyRunHasNoPoints() throws Exception {
		series("metric=cpuUsagePct").andExpect(status().isOk()).andExpect(jsonPath("$.points.length()").value(0));
	}

	@Test
	void validatesParameters() throws Exception {
		series("metric=nope").andExpect(status().isBadRequest());
		series("metric=cpuUsagePct&maxPoints=5").andExpect(status().isBadRequest());
		series("metric=cpuUsagePct&maxPoints=2001").andExpect(status().isBadRequest());
		series("metric=cpuUsagePct&axis=elapsed&from=10&to=5").andExpect(status().isBadRequest());
		series("metric=cpuUsagePct&from=2026-12-10").andExpect(status().isBadRequest());
		series("metric=cpuUsagePct&axis=sideways").andExpect(status().isBadRequest());
	}

	private ResultActions series(String query) throws Exception {
		return mvc.perform(get("/api/v1/runs/" + runId + "/series?" + query)
			.with(httpBasic(OPERATOR_USERNAME, OPERATOR_PASSWORD)));
	}

	private void upload(String... samples) throws Exception {
		mvc.perform(post("/api/v1/ingest/runs/" + runId + "/samples").header(HttpHeaders.AUTHORIZATION, device.bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"samples\":[" + String.join(",", samples) + "]}")).andExpect(status().isOk());
	}

	private static String sample(long seq, long elapsedMs, Double cpu, Long availableBytes, Long rxBytes) {
		String interfaces = rxBytes == null ? "[]" : "[{\"name\":\"eth0\",\"rxBytes\":" + rxBytes + ",\"txBytes\":0}]";
		return """
				{"sequenceNumber":%d,"measuredAt":"%s","elapsedMs":%d,"intervalMs":%s,"cpuUsagePct":%s,
				 "memoryTotalBytes":1000,"memoryFreeBytes":500,"memoryAvailableBytes":%s,"uptimeSeconds":1,
				 "interfaces":%s}""".formatted(seq, T0.plusMillis(elapsedMs), elapsedMs, seq == 0 ? "null" : "1000",
				cpu, availableBytes, interfaces);
	}
}
