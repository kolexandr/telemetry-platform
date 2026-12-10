package dev.telemetry.backend.sample;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.telemetry.backend.IntegrationTest;
import dev.telemetry.backend.TestData;
import dev.telemetry.backend.TestData.TestDevice;
import dev.telemetry.backend.device.DeviceRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

class SampleIngestControllerTests extends IntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	DeviceRepository devices;

	@Autowired
	JdbcTemplate jdbc;

	TestDevice device;

	UUID runId;

	@BeforeEach
	void setUp() throws Exception {
		device = TestData.device(devices);
		runId = UUID.randomUUID();
		mvc.perform(post("/api/v1/ingest/runs").header(HttpHeaders.AUTHORIZATION, device.bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content(TestData.fixedRunJson(runId, "2026-12-10T08:00:00Z"))).andExpect(status().isCreated());
	}

	@Test
	void storesBatchWithInterfacesAndUpdatesDevice() throws Exception {
		upload(device, batch(0, 1, 2)).andExpect(status().isOk())
			.andExpect(jsonPath("$.inserted").value(3))
			.andExpect(jsonPath("$.duplicates").value(0))
			.andExpect(jsonPath("$.receivedAt").isNotEmpty());

		assertThat(count("samples")).isEqualTo(3);
		assertThat(jdbc.queryForObject("""
				select count(*) from sample_interfaces si join samples s on s.id = si.sample_id where s.run_id = ?
				""", Long.class, runId)).isEqualTo(6);
		assertThat(jdbc.queryForObject("select last_received_at from devices where id = ?", java.sql.Timestamp.class,
				device.id())).isNotNull();
	}

	@Test
	void retriedBatchReportsDuplicatesAndNeverOverwrites() throws Exception {
		upload(device, batch(0, 1)).andExpect(jsonPath("$.inserted").value(2));
		upload(device, batch(0, 1).replace("\"cpuUsagePct\":12.5", "\"cpuUsagePct\":99.0"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.inserted").value(0))
			.andExpect(jsonPath("$.duplicates").value(2));
		upload(device, batch(1, 2)).andExpect(jsonPath("$.inserted").value(1)).andExpect(jsonPath("$.duplicates").value(1));

		assertThat(jdbc.queryForList("select cpu_usage_pct from samples where run_id = ?", Double.class, runId))
			.containsOnly(12.5);
		assertThat(jdbc.queryForObject("""
				select count(*) from sample_interfaces si join samples s on s.id = si.sample_id where s.run_id = ?
				""", Long.class, runId)).isEqualTo(6);
	}

	@Test
	void concurrentDuplicateSubmissionsInsertOnce() throws Exception {
		String body = batch(LongStream.range(0, 50).toArray());
		int threads = 8;
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<MvcResult>> results = new ArrayList<>();
		try {
			for (int i = 0; i < threads; i++) {
				Callable<MvcResult> call = () -> {
					start.await();
					return upload(device, body).andReturn();
				};
				results.add(pool.submit(call));
			}
			start.countDown();
			int inserted = 0;
			for (Future<MvcResult> result : results) {
				MvcResult mvcResult = result.get();
				assertThat(mvcResult.getResponse().getStatus()).isEqualTo(200);
				inserted += com.jayway.jsonpath.JsonPath.<Integer>read(mvcResult.getResponse().getContentAsString(),
						"$.inserted");
			}
			assertThat(inserted).isEqualTo(50);
		}
		finally {
			pool.shutdownNow();
		}
		assertThat(count("samples")).isEqualTo(50);
	}

	@Test
	void acceptsOutOfOrderUploads() throws Exception {
		upload(device, batch(3, 4)).andExpect(jsonPath("$.inserted").value(2));
		upload(device, batch(0, 1, 2)).andExpect(jsonPath("$.inserted").value(3));
		assertThat(jdbc.queryForList("select sequence_number from samples where run_id = ? order by sequence_number",
				Long.class, runId)).containsExactly(0L, 1L, 2L, 3L, 4L);
	}

	@Test
	void missingMeasurementsAreStoredAsNull() throws Exception {
		String sample = """
				{"sequenceNumber":0,"measuredAt":"2026-12-10T08:00:00Z","elapsedMs":0,"intervalMs":null,
				 "cpuUsagePct":null,"memoryTotalBytes":1000,"memoryFreeBytes":100,"memoryAvailableBytes":null,
				 "uptimeSeconds":5,"interfaces":[]}""";
		upload(device, "{\"samples\":[" + sample + "]}").andExpect(jsonPath("$.inserted").value(1));
		Map<String, Object> row = jdbc.queryForMap(
				"select interval_ms, cpu_usage_pct, memory_available_bytes from samples where run_id = ?", runId);
		assertThat(row.values()).containsOnlyNulls();
	}

	@Test
	void invalidBatchIsRejectedWholeWithEveryError() throws Exception {
		String bad = batch(0, 1, 1).replaceFirst("\"cpuUsagePct\":12.5", "\"cpuUsagePct\":101")
			.replaceFirst("\"memoryFreeBytes\":500", "\"memoryFreeBytes\":5000");
		upload(device, bad).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[?(@.field == 'samples[0].cpuUsagePct')]").exists())
			.andExpect(jsonPath("$.errors[?(@.field == 'samples[0].memoryFreeBytes')]").exists())
			.andExpect(jsonPath("$.errors[?(@.field == 'samples[2].sequenceNumber')]").exists());
		assertThat(count("samples")).isZero();
	}

	@Test
	void intervalMayBeNullOnlyForFirstSample() throws Exception {
		upload(device, batch(5).replace("\"intervalMs\":15000", "\"intervalMs\":null"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("samples[0].intervalMs"));
	}

	@Test
	void rejectsOversizeBatchAndBody() throws Exception {
		upload(device, batch(LongStream.range(0, 501).toArray())).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("samples"));
		upload(device, "{\"samples\":[]}").andExpect(status().isBadRequest());

		String padding = "x".repeat(1024 * 1024);
		upload(device, "{\"samples\":[],\"padding\":\"" + padding + "\"}").andExpect(status().isContentTooLarge())
			.andExpect(jsonPath("$.status").value(413));
		assertThat(count("samples")).isZero();
	}

	@Test
	void otherDeviceCannotWriteOrSeeRun() throws Exception {
		upload(TestData.device(devices), batch(0)).andExpect(status().isNotFound());
		mvc.perform(post("/api/v1/ingest/runs/" + runId + "/samples").contentType(MediaType.APPLICATION_JSON)
			.content(batch(0))).andExpect(status().isUnauthorized());
		assertThat(count("samples")).isZero();
	}

	private ResultActions upload(TestDevice as, String body) throws Exception {
		return mvc.perform(post("/api/v1/ingest/runs/" + runId + "/samples")
			.header(HttpHeaders.AUTHORIZATION, as.bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private long count(String table) {
		return jdbc.queryForObject("select count(*) from " + table + " where run_id = ?", Long.class, runId);
	}

	static String batch(long... sequenceNumbers) {
		return LongStream.of(sequenceNumbers).mapToObj(SampleIngestControllerTests::sample)
			.collect(Collectors.joining(",", "{\"samples\":[", "]}"));
	}

	static String sample(long seq) {
		return """
				{"sequenceNumber":%d,"measuredAt":"2026-12-10T08:%02d:%02d.120Z","elapsedMs":%d,"intervalMs":15000,
				 "cpuUsagePct":12.5,"memoryTotalBytes":1000,"memoryFreeBytes":500,"memoryAvailableBytes":700,
				 "uptimeSeconds":100,"interfaces":[{"name":"eth0","rxBytes":%d,"txBytes":10},
				 {"name":"wlan0","rxBytes":5,"txBytes":5}]}"""
			.formatted(seq, (seq * 15) / 60 % 60, (seq * 15) % 60, seq * 15000, 1000 + seq * 100);
	}
}
