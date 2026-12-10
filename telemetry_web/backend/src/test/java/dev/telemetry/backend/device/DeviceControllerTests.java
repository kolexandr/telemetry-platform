package dev.telemetry.backend.device;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.telemetry.backend.IntegrationTest;
import dev.telemetry.backend.security.ApiKeys;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

class DeviceControllerTests extends IntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	DeviceRepository devices;

	@Test
	void registerReturnsKeyOnceAndStoresOnlyItsHash() throws Exception {
		String body = mvc
			.perform(post("/api/v1/devices").with(operator())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"rpi\",\"hostname\":\"rpi4\",\"description\":null}"))
			.andExpect(status().isCreated())
			.andExpect(header().string("Location", matchesPattern("/api/v1/devices/[0-9a-f-]{36}")))
			.andExpect(jsonPath("$.apiKey").value(matchesPattern("tlm_[A-Za-z0-9_-]{43}")))
			.andExpect(jsonPath("$.device.name").value("rpi"))
			.andExpect(jsonPath("$.device.lastReceivedAt").value(nullValue()))
			.andReturn()
			.getResponse()
			.getContentAsString();

		String apiKey = JsonPath.read(body, "$.apiKey");
		UUID id = UUID.fromString(JsonPath.read(body, "$.device.id"));
		Device stored = devices.findById(id).orElseThrow();
		assertThat(stored.getApiKeyHash()).isEqualTo(ApiKeys.hash(apiKey)).doesNotContain(apiKey);

		mvc.perform(get("/api/v1/devices/" + id).with(operator()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.hostname").value("rpi4"))
			.andExpect(jsonPath("$.apiKey").doesNotExist());
	}

	@Test
	void rejectsInvalidRegistration() throws Exception {
		mvc.perform(post("/api/v1/devices").with(operator())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"  \"}")).andExpect(status().isBadRequest());
	}

	@Test
	void listIsPagedAndBounded() throws Exception {
		mvc.perform(get("/api/v1/devices?page=0&size=1").with(operator()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.size").value(1))
			.andExpect(jsonPath("$.items.length()").value(org.hamcrest.Matchers.lessThanOrEqualTo(1)));
		mvc.perform(get("/api/v1/devices?size=101").with(operator())).andExpect(status().isBadRequest());
	}

	@Test
	void unknownDeviceIsNotFound() throws Exception {
		mvc.perform(get("/api/v1/devices/" + UUID.randomUUID()).with(operator()))
			.andExpect(status().isNotFound())
			.andExpect(header().string("Content-Type", "application/problem+json"));
	}

	@Test
	void operatorEndpointsRequireCredentials() throws Exception {
		mvc.perform(get("/api/v1/devices")).andExpect(status().isUnauthorized())
			.andExpect(header().doesNotExist("WWW-Authenticate"));
		mvc.perform(get("/api/v1/devices").with(httpBasic(OPERATOR_USERNAME, "wrong")))
			.andExpect(status().isUnauthorized());
	}

	private static org.springframework.test.web.servlet.request.RequestPostProcessor operator() {
		return httpBasic(OPERATOR_USERNAME, OPERATOR_PASSWORD);
	}
}
