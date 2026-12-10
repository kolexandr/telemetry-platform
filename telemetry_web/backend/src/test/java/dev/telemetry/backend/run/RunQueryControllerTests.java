package dev.telemetry.backend.run;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class RunQueryControllerTests extends IntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	DeviceRepository devices;

	TestDevice device;

	UUID older = UUID.randomUUID();

	UUID newer = UUID.randomUUID();

	@BeforeEach
	void setUp() throws Exception {
		device = TestData.device(devices);
		createRun(older, "2026-12-10T08:00:00Z");
		createRun(newer, "2026-12-10T09:00:00Z");
	}

	@Test
	void listsRunsNewestFirst() throws Exception {
		operator(get("/api/v1/devices/" + device.id() + "/runs")).andExpect(status().isOk())
			.andExpect(jsonPath("$.totalItems").value(2))
			.andExpect(jsonPath("$.items[0].id").value(newer.toString()))
			.andExpect(jsonPath("$.items[1].id").value(older.toString()))
			.andExpect(jsonPath("$.items[0].config.version").value(1));
		operator(get("/api/v1/devices/" + device.id() + "/runs?size=1&page=1"))
			.andExpect(jsonPath("$.items[0].id").value(older.toString()))
			.andExpect(jsonPath("$.totalPages").value(2));
		operator(get("/api/v1/devices/" + UUID.randomUUID() + "/runs")).andExpect(status().isNotFound());
	}

	@Test
	void getsRun() throws Exception {
		operator(get("/api/v1/runs/" + older)).andExpect(status().isOk())
			.andExpect(jsonPath("$.mode").value("fixed"))
			.andExpect(jsonPath("$.notes").value(org.hamcrest.Matchers.nullValue()));
		operator(get("/api/v1/runs/" + UUID.randomUUID())).andExpect(status().isNotFound());
	}

	@Test
	void latestIsNullWithoutSamplesThenGreatestMeasuredAt() throws Exception {
		operator(get("/api/v1/devices/" + device.id() + "/latest")).andExpect(status().isOk())
			.andExpect(jsonPath("$.runId").value(org.hamcrest.Matchers.nullValue()))
			.andExpect(jsonPath("$.sample").value(org.hamcrest.Matchers.nullValue()));

		upload(older, TestData.batch(0, 1, 2));
		upload(newer, TestData.batch(0));
		operator(get("/api/v1/devices/" + device.id() + "/latest")).andExpect(status().isOk())
			.andExpect(jsonPath("$.runId").value(older.toString()))
			.andExpect(jsonPath("$.sample.sequenceNumber").value(2))
			.andExpect(jsonPath("$.sample.interfaces[0].name").value("eth0"))
			.andExpect(jsonPath("$.sample.receivedAt").isNotEmpty());
	}

	private void createRun(UUID id, String startedAt) throws Exception {
		mvc.perform(post("/api/v1/ingest/runs").header(HttpHeaders.AUTHORIZATION, device.bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content(TestData.fixedRunJson(id, startedAt))).andExpect(status().isCreated());
	}

	private void upload(UUID runId, String body) throws Exception {
		mvc.perform(post("/api/v1/ingest/runs/" + runId + "/samples").header(HttpHeaders.AUTHORIZATION, device.bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)).andExpect(status().isOk());
	}

	private ResultActions operator(MockHttpServletRequestBuilder request) throws Exception {
		return mvc.perform(request.with(httpBasic(OPERATOR_USERNAME, OPERATOR_PASSWORD)));
	}
}
