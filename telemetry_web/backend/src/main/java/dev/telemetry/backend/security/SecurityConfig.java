package dev.telemetry.backend.security;

import dev.telemetry.backend.account.UserDto;
import dev.telemetry.backend.device.DeviceRepository;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

	static final String LOGIN_URL = "/api/v1/auth/login";

	@Bean
	@Order(1)
	SecurityFilterChain deviceChain(HttpSecurity http, DeviceRepository devices, JsonMapper jsonMapper)
			throws Exception {
		http.securityMatcher("/api/v1/ingest/**")
			.authorizeHttpRequests(auth -> auth.anyRequest().hasRole("DEVICE"))
			.addFilterBefore(new ApiKeyAuthenticationFilter(devices), BasicAuthenticationFilter.class)
			.exceptionHandling(ex -> ex.authenticationEntryPoint(new ProblemAuthenticationEntryPoint(jsonMapper)))
			.csrf(csrf -> csrf.disable())
			.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
		return http.build();
	}

	@Bean
	@Order(2)
	SecurityFilterChain userChain(HttpSecurity http, JsonMapper jsonMapper, CorsConfigurationSource corsSource)
			throws Exception {
		ProblemAuthenticationEntryPoint entryPoint = new ProblemAuthenticationEntryPoint(jsonMapper);
		http.securityMatcher("/api/**")
			.cors(cors -> cors.configurationSource(corsSource))
			.authorizeHttpRequests(auth -> auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/register")
				.permitAll()
				.requestMatchers(HttpMethod.GET, "/api/v1/auth/csrf")
				.permitAll()
				.anyRequest()
				.hasRole("USER"))
			.formLogin(form -> form.loginPage(LOGIN_URL)
				.loginProcessingUrl(LOGIN_URL)
				.usernameParameter("email")
				.passwordParameter("password")
				.successHandler((request, response, authentication) -> {
					// Login rotates the CSRF token; send the new cookie with this response.
					CsrfToken csrf = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
					if (csrf != null) {
						csrf.getToken();
					}
					AccountPrincipal principal = (AccountPrincipal) authentication.getPrincipal();
					response.setContentType(MediaType.APPLICATION_JSON_VALUE);
					jsonMapper.writeValue(response.getOutputStream(),
							new UserDto(principal.id(), principal.email()));
				})
				.failureHandler((request, response, exception) -> ProblemResponses.write(jsonMapper, request,
						response, HttpStatus.UNAUTHORIZED, "Invalid email or password"))
				.permitAll())
			.logout(logout -> logout.logoutUrl("/api/v1/auth/logout")
				.logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
			.exceptionHandling(ex -> ex.authenticationEntryPoint(entryPoint)
				.accessDeniedHandler((request, response, denied) -> ProblemResponses.write(jsonMapper, request,
						response, HttpStatus.FORBIDDEN, "Missing or invalid CSRF token")))
			.requestCache(cache -> cache.disable())
			.csrf(csrf -> csrf.spa());
		return http.build();
	}

	@Bean
	@Order(3)
	SecurityFilterChain publicChain(HttpSecurity http) throws Exception {
		http.authorizeHttpRequests(auth -> auth.requestMatchers("/actuator/health/**", "/actuator/info",
				"/swagger-ui", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**")
			.permitAll()
			.anyRequest()
			.denyAll())
			.csrf(csrf -> csrf.disable())
			.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
		return http.build();
	}

	@Bean
	CorsConfigurationSource corsSource(@Value("${telemetry.cors.allowed-origins}") List<String> allowedOrigins) {
		CorsConfiguration config = new CorsConfiguration();
		config.setAllowedOrigins(allowedOrigins.stream().map(String::strip).filter(o -> !o.isEmpty()).toList());
		config.setAllowedMethods(List.of("GET", "POST"));
		config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-XSRF-TOKEN"));
		config.setAllowCredentials(true);
		config.setExposedHeaders(List.of("Location"));
		config.setMaxAge(3600L);
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/v1/**", config);
		return source;
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}
}
