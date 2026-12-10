package dev.telemetry.backend.security;

import dev.telemetry.backend.device.DeviceRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(OperatorProperties.class)
public class SecurityConfig {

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
	SecurityFilterChain operatorChain(HttpSecurity http, JsonMapper jsonMapper) throws Exception {
		ProblemAuthenticationEntryPoint entryPoint = new ProblemAuthenticationEntryPoint(jsonMapper);
		http.securityMatcher("/api/**")
			.authorizeHttpRequests(auth -> auth.anyRequest().hasRole("OPERATOR"))
			.httpBasic(basic -> basic.authenticationEntryPoint(entryPoint))
			.exceptionHandling(ex -> ex.authenticationEntryPoint(entryPoint))
			.csrf(csrf -> csrf.disable())
			.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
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
	UserDetailsService operators(OperatorProperties operator, PasswordEncoder encoder) {
		if (operator.username() == null || operator.username().isBlank() || operator.password() == null
				|| operator.password().isBlank()) {
			throw new IllegalStateException("Set OPERATOR_USERNAME and OPERATOR_PASSWORD");
		}
		return new InMemoryUserDetailsManager(User.withUsername(operator.username())
			.password(encoder.encode(operator.password()))
			.roles("OPERATOR")
			.build());
	}

	// Plain SHA-256 rather than BCrypt: stateless Basic auth checks the password on every request.
	@Bean
	PasswordEncoder passwordEncoder() {
		return new PasswordEncoder() {
			@Override
			public String encode(CharSequence raw) {
				return ApiKeys.hash(raw.toString());
			}

			@Override
			public boolean matches(CharSequence raw, String encoded) {
				return encoded != null && MessageDigest.isEqual(encode(raw).getBytes(StandardCharsets.US_ASCII),
						encoded.getBytes(StandardCharsets.US_ASCII));
			}
		};
	}
}
