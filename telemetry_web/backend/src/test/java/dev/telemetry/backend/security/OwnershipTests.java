package dev.telemetry.backend.security;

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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

class OwnershipTests extends IntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	DeviceRepository devices;

	AccountPrincipal owner;

	AccountPrincipal stranger;

	TestDevice device;

	UUID runId;

	@BeforeEach
	void ownerHasDeviceWithRun() throws Exception {
		owner = newUser();
		stranger = newUser();
		device = TestData.device(devices, owner.id());
		runId = UUID.randomUUID();
		mvc.perform(post("/api/v1/ingest/runs").header(HttpHeaders.AUTHORIZATION, device.bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content(TestData.fixedRunJson(runId, "2026-12-10T08:00:00Z"))).andExpect(status().isCreated());
		mvc.perform(post("/api/v1/ingest/runs/" + runId + "/samples").header(HttpHeaders.AUTHORIZATION, device.bearer())
			.contentType(MediaType.APPLICATION_JSON)
			.content(TestData.batch(0, 1, 2))).andExpect(status().isOk());
	}

	@ParameterizedTest
	@ValueSource(strings = { "/api/v1/devices/{device}", "/api/v1/devices/{device}/runs",
			"/api/v1/devices/{device}/latest", "/api/v1/runs/{run}", "/api/v1/runs/{run}/samples",
			"/api/v1/runs/{run}/series?metric=cpuUsagePct", "/api/v1/runs/{run}/summary" })
	void onlyTheOwnerSeesDeviceData(String template) throws Exception {
		String path = template.replace("{device}", device.id().toString()).replace("{run}", runId.toString());
		mvc.perform(get(path).with(as(owner))).andExpect(status().isOk());
		mvc.perform(get(path).with(as(stranger))).andExpect(status().isNotFound());
	}

	@Test
	void deviceListShowsOnlyOwnDevices() throws Exception {
		mvc.perform(get("/api/v1/devices").with(as(owner)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalItems").value(1))
			.andExpect(jsonPath("$.items[0].id").value(device.id().toString()));
		mvc.perform(get("/api/v1/devices").with(as(stranger)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalItems").value(0));
	}

	@Test
	void registeredDeviceBelongsToCaller() throws Exception {
		String body = mvc.perform(post("/api/v1/devices").with(as(stranger))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"stranger-pi\"}"))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		String id = body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
		mvc.perform(get("/api/v1/devices/" + id).with(as(stranger))).andExpect(status().isOk());
		mvc.perform(get("/api/v1/devices/" + id).with(as(owner))).andExpect(status().isNotFound());
	}
}
