package dev.telemetry.backend.common;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.telemetry.backend.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

class ErrorAndOpenApiTests extends IntegrationTest {

	@Autowired
	MockMvc mvc;

	@Test
	void malformedJsonIsProblemDetail() throws Exception {
		mvc.perform(post("/api/v1/devices").with(httpBasic(OPERATOR_USERNAME, OPERATOR_PASSWORD))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{not json")).andExpect(status().isBadRequest())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.status").value(400))
			.andExpect(content().string(not(containsString("Exception"))));
	}

	@Test
	void invalidPathVariableIsBadRequest() throws Exception {
		mvc.perform(get("/api/v1/devices/not-a-uuid").with(httpBasic(OPERATOR_USERNAME, OPERATOR_PASSWORD)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("deviceId"));
	}

	@Test
	void queryParameterViolationsListFields() throws Exception {
		mvc.perform(get("/api/v1/devices?size=0").with(httpBasic(OPERATOR_USERNAME, OPERATOR_PASSWORD)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("size"));
	}

	@Test
	void unknownRouteIsNotFoundProblem() throws Exception {
		mvc.perform(get("/api/v1/nothing-here").with(httpBasic(OPERATOR_USERNAME, OPERATOR_PASSWORD)))
			.andExpect(status().isNotFound())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
	}

	@Test
	void openApiAndSwaggerUiArePublic() throws Exception {
		mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
			.andExpect(jsonPath("$.paths['/api/v1/ingest/runs/{runId}/samples']").exists())
			.andExpect(jsonPath("$.components.securitySchemes.device.scheme").value("bearer"));
		mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
	}
}
