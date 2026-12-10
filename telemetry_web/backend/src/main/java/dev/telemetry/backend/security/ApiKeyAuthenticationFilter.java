package dev.telemetry.backend.security;

import dev.telemetry.backend.device.DeviceRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

	private static final String BEARER = "Bearer ";

	private final DeviceRepository devices;

	ApiKeyAuthenticationFilter(DeviceRepository devices) {
		this.devices = devices;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header != null && header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
			String hash = ApiKeys.hash(header.substring(BEARER.length()).strip());
			devices.findByApiKeyHash(hash)
				.filter(device -> ApiKeys.hashesEqual(device.getApiKeyHash(), hash))
				.ifPresent(device -> SecurityContextHolder.getContext()
					.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
							new AuthenticatedDevice(device.getId()), null,
							List.of(new SimpleGrantedAuthority("ROLE_DEVICE")))));
		}
		chain.doFilter(request, response);
	}
}
