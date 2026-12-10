package dev.telemetry.backend.account;

import static org.assertj.core.api.Assertions.assertThat;

import dev.telemetry.backend.TestcontainersConfiguration;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class AuthHttpFlowTests {

	@LocalServerPort
	int port;

	private final CookieManager cookies = new CookieManager();

	private final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();

	@Test
	void browserStyleRegisterLoginLogout() throws Exception {
		String email = "flow-" + UUID.randomUUID() + "@example.com";
		String password = "long enough password";

		assertThat(send("GET", "/api/v1/auth/csrf", null, null).statusCode()).isEqualTo(204);
		assertThat(cookie("XSRF-TOKEN")).isNotNull();
		assertThat(cookie("JSESSIONID")).isNull();

		HttpResponse<String> noToken = http.send(HttpRequest.newBuilder(uri("/api/v1/auth/register"))
			.header("Content-Type", "application/json")
			.POST(BodyPublishers.ofString(json(email, password)))
			.build(), BodyHandlers.ofString());
		assertThat(noToken.statusCode()).isEqualTo(403);

		assertThat(send("POST", "/api/v1/auth/register", "application/json", json(email, password)).statusCode())
			.isEqualTo(201);
		assertThat(send("GET", "/api/v1/auth/me", null, null).statusCode()).isEqualTo(401);
		assertThat(cookie("JSESSIONID")).isNull();

		HttpResponse<String> login = send("POST", "/api/v1/auth/login", "application/x-www-form-urlencoded",
				form(email, password));
		assertThat(login.statusCode()).isEqualTo(200);
		assertThat(login.body()).contains(email).doesNotContain(password);
		HttpCookie session = cookie("JSESSIONID");
		assertThat(session).isNotNull();
		assertThat(session.isHttpOnly()).isTrue();
		assertThat(login.headers().allValues("Set-Cookie")).anyMatch(c -> c.startsWith("JSESSIONID")
				&& c.contains("SameSite=Lax"));

		assertThat(send("GET", "/api/v1/auth/me", null, null).body()).contains(email);
		assertThat(send("POST", "/api/v1/devices", "application/json", "{\"name\":\"pi\"}").statusCode())
			.isEqualTo(201);

		String firstSession = session.getValue();
		assertThat(send("POST", "/api/v1/auth/login", "application/x-www-form-urlencoded", form(email, password))
			.statusCode()).isEqualTo(200);
		assertThat(cookie("JSESSIONID").getValue()).isNotEqualTo(firstSession);

		assertThat(send("POST", "/api/v1/auth/logout", null, "").statusCode()).isEqualTo(204);
		assertThat(send("GET", "/api/v1/auth/me", null, null).statusCode()).isEqualTo(401);
	}

	private HttpResponse<String> send(String method, String path, String contentType, String body) throws Exception {
		HttpRequest.Builder request = HttpRequest.newBuilder(uri(path));
		if (contentType != null) {
			request.header("Content-Type", contentType);
		}
		if (!"GET".equals(method)) {
			if (cookie("XSRF-TOKEN") == null) {
				send("GET", "/api/v1/auth/csrf", null, null);
			}
			request.header("X-XSRF-TOKEN", cookie("XSRF-TOKEN").getValue());
		}
		request.method(method, body == null ? BodyPublishers.noBody() : BodyPublishers.ofString(body));
		return http.send(request.build(), BodyHandlers.ofString());
	}

	private HttpCookie cookie(String name) {
		return cookies.getCookieStore().getCookies().stream().filter(c -> c.getName().equals(name)).findFirst()
			.orElse(null);
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}

	private static String json(String email, String password) {
		return "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password);
	}

	private static String form(String email, String password) {
		return "email=" + URLEncoder.encode(email, StandardCharsets.UTF_8) + "&password="
				+ URLEncoder.encode(password, StandardCharsets.UTF_8);
	}
}
