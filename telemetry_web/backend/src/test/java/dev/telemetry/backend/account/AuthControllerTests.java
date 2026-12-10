package dev.telemetry.backend.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.telemetry.backend.IntegrationTest;
import dev.telemetry.backend.device.Device;
import dev.telemetry.backend.device.DeviceRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class AuthControllerTests extends IntegrationTest {

	private static final String PASSWORD = "correct horse battery";

	@Autowired
	MockMvc mvc;

	@Autowired
	DeviceRepository devices;

	@Autowired
	JdbcTemplate jdbc;

	String email;

	@BeforeEach
	void uniqueEmail() {
		email = "Person-" + UUID.randomUUID() + "@Example.com";
	}

	@Test
	void registersWithNormalisedEmailAndHashedPassword() throws Exception {
		register(email, PASSWORD).andExpect(status().isCreated())
			.andExpect(jsonPath("$.email").value(email.toLowerCase()))
			.andExpect(jsonPath("$.id").isNotEmpty())
			.andExpect(jsonPath("$.password").doesNotExist());

		String hash = userAccounts.findByEmail(email.toLowerCase()).orElseThrow().getPasswordHash();
		assertThat(hash).startsWith("{bcrypt}").doesNotContain(PASSWORD);
	}

	@Test
	void rejectsDuplicateEmailIgnoringCase() throws Exception {
		register(email, PASSWORD).andExpect(status().isCreated());
		register(email.toUpperCase(), PASSWORD).andExpect(status().isConflict());
	}

	@Test
	void rejectsInvalidInput() throws Exception {
		register("not-an-email", PASSWORD).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("email"));
		register(email, "short").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("password"));
		register(email, "ж".repeat(40)).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("password"));
	}

	@Test
	void registerRequiresCsrfToken() throws Exception {
		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
			.content(body(email, PASSWORD))).andExpect(status().isForbidden());
	}

	@Test
	void loginStartsSessionThatLogoutEnds() throws Exception {
		register(email, PASSWORD).andExpect(status().isCreated());

		MvcResult login = mvc
			.perform(post("/api/v1/auth/login").with(csrf())
				.param("email", email.toUpperCase())
				.param("password", PASSWORD))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(email.toLowerCase()))
			.andReturn();
		MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

		mvc.perform(get("/api/v1/auth/me").session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(email.toLowerCase()));
		mvc.perform(get("/api/v1/devices").session(session)).andExpect(status().isOk());

		mvc.perform(post("/api/v1/auth/logout").session(session).with(csrf())).andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/auth/me").session(session)).andExpect(status().isUnauthorized());
	}

	@Test
	void wrongPasswordAndUnknownEmailGetTheSameAnswer() throws Exception {
		register(email, PASSWORD).andExpect(status().isCreated());
		mvc.perform(post("/api/v1/auth/login").with(csrf()).param("email", email).param("password", "wrong-password"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.detail").value("Invalid email or password"));
		mvc.perform(post("/api/v1/auth/login").with(csrf()).param("email", "nobody@example.com")
			.param("password", PASSWORD))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.detail").value("Invalid email or password"));
	}

	@Test
	void loginRequiresCsrfToken() throws Exception {
		register(email, PASSWORD).andExpect(status().isCreated());
		mvc.perform(post("/api/v1/auth/login").param("email", email).param("password", PASSWORD))
			.andExpect(status().isForbidden());
	}

	@Test
	void meRequiresLogin() throws Exception {
		mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
	}

	@Test
	void firstUserClaimsDevicesWithoutOwner() throws Exception {
		jdbc.execute("truncate table users, devices cascade");
		UUID legacy = devices.save(new Device(null, "legacy", null, null, "hash-" + UUID.randomUUID(),
				Instant.now())).getId();

		register(email, PASSWORD).andExpect(status().isCreated());
		register("second-" + email, PASSWORD).andExpect(status().isCreated());

		UUID first = userAccounts.findByEmail(email.toLowerCase()).orElseThrow().getId();
		assertThat(devices.findById(legacy).orElseThrow().getOwnerId()).isEqualTo(first);
	}

	private org.springframework.test.web.servlet.ResultActions register(String email, String password)
			throws Exception {
		return mvc.perform(post("/api/v1/auth/register").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body(email, password)));
	}

	private static String body(String email, String password) {
		return "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password);
	}
}
