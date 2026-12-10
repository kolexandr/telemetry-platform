package dev.telemetry.backend;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.telemetry.backend.account.UserAccount;
import dev.telemetry.backend.account.UserAccountRepository;
import dev.telemetry.backend.security.AccountPrincipal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTest {

	@Autowired
	protected UserAccountRepository userAccounts;

	private AccountPrincipal currentUser;

	protected AccountPrincipal newUser() {
		UserAccount account = userAccounts.saveAndFlush(
				new UserAccount("user-" + UUID.randomUUID() + "@example.com", "{noop}unused", Instant.now()));
		return AccountPrincipal.from(account);
	}

	protected AccountPrincipal currentUser() {
		if (currentUser == null) {
			currentUser = newUser();
		}
		return currentUser;
	}

	protected RequestPostProcessor operator() {
		return as(currentUser());
	}

	protected static MockHttpSession loginSession(MockMvc mvc) throws Exception {
		String email = "login-" + UUID.randomUUID() + "@example.com";
		mvc.perform(post("/api/v1/auth/register").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"%s\",\"password\":\"password-123\"}".formatted(email)))
			.andExpect(status().isCreated());
		return (MockHttpSession) mvc
			.perform(post("/api/v1/auth/login").with(csrf()).param("email", email).param("password", "password-123"))
			.andExpect(status().isOk())
			.andReturn()
			.getRequest()
			.getSession(false);
	}

	protected static RequestPostProcessor as(AccountPrincipal principal) {
		return request -> csrf().postProcessRequest(user(principal).postProcessRequest(request));
	}
}
