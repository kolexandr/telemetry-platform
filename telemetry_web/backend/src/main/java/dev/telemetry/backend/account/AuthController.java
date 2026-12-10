package dev.telemetry.backend.account;

import dev.telemetry.backend.security.AccountPrincipal;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

	private final AccountService accounts;

	public AuthController(AccountService accounts) {
		this.accounts = accounts;
	}

	@PostMapping("/register")
	public ResponseEntity<UserDto> register(@Valid @RequestBody RegisterRequest request) {
		return ResponseEntity.created(URI.create("/api/v1/auth/me")).body(accounts.register(request));
	}

	@GetMapping("/me")
	public UserDto me(@AuthenticationPrincipal AccountPrincipal principal) {
		return new UserDto(principal.id(), principal.email());
	}

	@GetMapping("/csrf")
	public ResponseEntity<Void> csrf(CsrfToken token) {
		// Reading the deferred token makes the repository write the XSRF-TOKEN cookie.
		token.getToken();
		return ResponseEntity.noContent().build();
	}
}
