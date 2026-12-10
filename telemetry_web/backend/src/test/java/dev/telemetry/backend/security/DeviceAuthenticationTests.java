package dev.telemetry.backend.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.telemetry.backend.IntegrationTest;
import dev.telemetry.backend.device.Device;
import dev.telemetry.backend.device.DeviceRepository;
import dev.telemetry.backend.run.CollectionRun;
import dev.telemetry.backend.run.CollectionRunRepository;
import dev.telemetry.backend.run.RunMode;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

class DeviceAuthenticationTests extends IntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	DeviceRepository devices;

	@Autowired
	CollectionRunRepository runs;

	String keyA;

	String keyB;

	UUID runOfA;

	@BeforeEach
	void setUp() {
		keyA = ApiKeys.generate();
		keyB = ApiKeys.generate();
		Instant now = Instant.parse("2026-12-10T08:00:00Z");
		Device a = devices.save(new Device(null, "a", null, null, ApiKeys.hash(keyA), now));
		devices.save(new Device(null, "b", null, null, ApiKeys.hash(keyB), now));
		runOfA = UUID.randomUUID();
		runs.save(new CollectionRun(runOfA, a.getId(), "run", RunMode.fixed, null, "{\"version\":1}", null, now, null));
	}

	@Test
	void ownerCanAccessItsRun() throws Exception {
		mvc.perform(get(probe()).header(HttpHeaders.AUTHORIZATION, "Bearer " + keyA))
			.andExpect(status().isOk())
			.andExpect(content().string(runOfA.toString()));
	}

	@Test
	void otherDeviceSeesNotFound() throws Exception {
		mvc.perform(get(probe()).header(HttpHeaders.AUTHORIZATION, "Bearer " + keyB))
			.andExpect(status().isNotFound());
	}

	@Test
	void missingOrUnknownKeyIsUnauthorized() throws Exception {
		mvc.perform(get(probe())).andExpect(status().isUnauthorized());
		mvc.perform(get(probe()).header(HttpHeaders.AUTHORIZATION, "Bearer " + ApiKeys.generate()))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void operatorCredentialsDoNotGrantIngestAccess() throws Exception {
		mvc.perform(get(probe()).with(httpBasic(OPERATOR_USERNAME, OPERATOR_PASSWORD)))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void deviceKeyDoesNotGrantOperatorAccess() throws Exception {
		mvc.perform(get("/api/v1/devices").header(HttpHeaders.AUTHORIZATION, "Bearer " + keyA))
			.andExpect(status().isUnauthorized());
	}

	private String probe() {
		return "/api/v1/ingest/test-probe/" + runOfA;
	}
}
