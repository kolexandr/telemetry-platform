package dev.telemetry.backend.run;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.telemetry.backend.IntegrationTest;
import dev.telemetry.backend.TestData;
import dev.telemetry.backend.TestData.TestDevice;
import dev.telemetry.backend.device.DeviceRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

class RunIngestControllerTests extends IntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	DeviceRepository devices;

	TestDevice device;

	UUID runId;

	@BeforeEach
	void setUp() {
		device = TestData.device(devices);
		runId = UUID.randomUUID();
	}

	@Test
	void createsRunAndTreatsIdenticalRetryAsSuccess() throws Exception {
		String body = TestData.fixedRunJson(runId, "2026-12-10T10:00:05.123456789+02:00");
		create(device, body).andExpect(status().isCreated())
			.andExpect(header().string("Location", "/api/v1/runs/" + runId))
			.andExpect(jsonPath("$.deviceId").value(device.id().toString()))
			.andExpect(jsonPath("$.startedAt").value("2026-12-10T08:00:05.123456Z"))
			.andExpect(jsonPath("$.config.fixedIntervalMs").value(15000))
			.andExpect(jsonPath("$.endedAt").isEmpty());
		create(device, body).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(runId.toString()));
	}

	@Test
	void createsAdaptiveRun() throws Exception {
		create(device, TestData.adaptiveRunJson(runId, "2026-12-10T08:00:00Z")).andExpect(status().isCreated())
			.andExpect(jsonPath("$.config.adaptive.intervalsMs[2]").value(5000));
	}

	@Test
	void retryWithDifferentConfigConflicts() throws Exception {
		create(device, TestData.fixedRunJson(runId, "2026-12-10T08:00:00Z")).andExpect(status().isCreated());
		create(device, TestData.fixedRunJson(runId, "2026-12-10T08:00:00Z").replace("15000", "10000"))
			.andExpect(status().isConflict());
		create(device, TestData.adaptiveRunJson(runId, "2026-12-10T08:00:00Z")).andExpect(status().isConflict());
	}

	@Test
	void runIdOfAnotherDeviceConflicts() throws Exception {
		create(device, TestData.fixedRunJson(runId, "2026-12-10T08:00:00Z")).andExpect(status().isCreated());
		create(TestData.device(devices), TestData.fixedRunJson(runId, "2026-12-10T08:00:00Z"))
			.andExpect(status().isConflict());
	}

	@Test
	void rejectsInvalidConfig() throws Exception {
		String fixedWithAdaptive = TestData.adaptiveRunJson(runId, "2026-12-10T08:00:00Z")
			.replace("\"mode\":\"adaptive\"", "\"mode\":\"fixed\"");
		create(device, fixedWithAdaptive).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[?(@.field == 'config.fixedIntervalMs')]").exists())
			.andExpect(jsonPath("$.errors[?(@.field == 'config.adaptive')]").exists());

		String ascending = TestData.adaptiveRunJson(runId, "2026-12-10T08:00:00Z")
			.replace("[20000,10000,5000]", "[5000,10000,20000]");
		create(device, ascending).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[?(@.field == 'config.adaptive.intervalsMs[1]')]").exists());

		create(device, "{\"id\":\"" + runId + "\"}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[?(@.field == 'name')]").exists());
	}

	@Test
	void finishIsIdempotentForSameEndTime() throws Exception {
		create(device, TestData.fixedRunJson(runId, "2026-12-10T08:00:00Z")).andExpect(status().isCreated());
		finish(device, "2026-12-10T09:00:00Z").andExpect(status().isOk())
			.andExpect(jsonPath("$.endedAt").value("2026-12-10T09:00:00Z"));
		finish(device, "2026-12-10T09:00:00Z").andExpect(status().isOk());
		finish(device, "2026-12-10T09:30:00Z").andExpect(status().isConflict());
	}

	@Test
	void finishRejectsEndBeforeStartAndForeignRuns() throws Exception {
		create(device, TestData.fixedRunJson(runId, "2026-12-10T08:00:00Z")).andExpect(status().isCreated());
		finish(device, "2026-12-10T07:00:00Z").andExpect(status().isBadRequest());
		finish(TestData.device(devices), "2026-12-10T09:00:00Z").andExpect(status().isNotFound());
	}

	private ResultActions create(TestDevice as, String body) throws Exception {
		return mvc.perform(post("/api/v1/ingest/runs").header(HttpHeaders.AUTHORIZATION, as.bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private ResultActions finish(TestDevice as, String endedAt) throws Exception {
		return mvc.perform(post("/api/v1/ingest/runs/" + runId + "/finish").header(HttpHeaders.AUTHORIZATION, as.bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"endedAt\":\"" + endedAt + "\"}"));
	}
}
