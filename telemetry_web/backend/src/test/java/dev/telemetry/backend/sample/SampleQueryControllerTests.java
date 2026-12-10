package dev.telemetry.backend.sample;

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
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

class SampleQueryControllerTests extends IntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	DeviceRepository devices;

	UUID runId;

	@BeforeEach
	void setUp() throws Exception {
		TestDevice device = TestData.device(devices);
		runId = UUID.randomUUID();
		mvc.perform(post("/api/v1/ingest/runs").header(HttpHeaders.AUTHORIZATION, device.bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content(TestData.fixedRunJson(runId, "2026-12-10T08:00:00Z"))).andExpect(status().isCreated());
		for (String batch : new String[] { TestData.batch(3, 4), TestData.batch(0, 1, 2) }) {
			mvc.perform(post("/api/v1/ingest/runs/" + runId + "/samples")
				.header(HttpHeaders.AUTHORIZATION, device.bearer())
				.contentType(MediaType.APPLICATION_JSON)
				.content(batch)).andExpect(status().isOk());
		}
	}

	@Test
	void pagesInCollectionOrderWithCursor() throws Exception {
		page("limit=2").andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].sequenceNumber").value(0))
			.andExpect(jsonPath("$.items[1].sequenceNumber").value(1))
			.andExpect(jsonPath("$.items[0].interfaces.length()").value(2))
			.andExpect(jsonPath("$.nextAfterSequence").value(1));
		page("limit=2&afterSequence=1").andExpect(jsonPath("$.nextAfterSequence").value(3));
		page("limit=2&afterSequence=3").andExpect(jsonPath("$.items.length()").value(1))
			.andExpect(jsonPath("$.items[0].sequenceNumber").value(4))
			.andExpect(jsonPath("$.nextAfterSequence").value(nullValue()));
	}

	@Test
	void lastFullPageHasNoCursor() throws Exception {
		page("limit=5").andExpect(jsonPath("$.items.length()").value(5))
			.andExpect(jsonPath("$.nextAfterSequence").value(nullValue()));
	}

	@Test
	void filtersByMeasuredAtHalfOpenRange() throws Exception {
		page("from=2026-12-10T08:00:15.120Z&to=2026-12-10T08:00:45.120Z")
			.andExpect(jsonPath("$.items[*].sequenceNumber").value(org.hamcrest.Matchers.contains(1, 2)));
	}

	@Test
	void validatesParameters() throws Exception {
		page("limit=1001").andExpect(status().isBadRequest());
		page("limit=0").andExpect(status().isBadRequest());
		page("from=2026-12-10T09:00:00Z&to=2026-12-10T08:00:00Z").andExpect(status().isBadRequest());
		page("from=yesterday").andExpect(status().isBadRequest());
		mvc.perform(get("/api/v1/runs/" + UUID.randomUUID() + "/samples")
			.with(httpBasic(OPERATOR_USERNAME, OPERATOR_PASSWORD))).andExpect(status().isNotFound());
	}

	private ResultActions page(String query) throws Exception {
		return mvc.perform(get("/api/v1/runs/" + runId + "/samples?" + query)
			.with(httpBasic(OPERATOR_USERNAME, OPERATOR_PASSWORD)));
	}
}
