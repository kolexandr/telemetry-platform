package dev.telemetry.backend.account;

import dev.telemetry.backend.common.ApiValidationException;
import dev.telemetry.backend.common.ConflictException;
import dev.telemetry.backend.common.FieldErrorDto;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

	private static final int BCRYPT_MAX_BYTES = 72;

	private final UserAccountRepository users;

	private final PasswordEncoder passwordEncoder;

	private final JdbcTemplate jdbc;

	private final Clock clock;

	public AccountService(UserAccountRepository users, PasswordEncoder passwordEncoder, JdbcTemplate jdbc,
			Clock clock) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.jdbc = jdbc;
		this.clock = clock;
	}

	@Transactional
	public UserDto register(RegisterRequest request) {
		if (request.password().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
			throw new ApiValidationException("Validation failed",
					List.of(new FieldErrorDto("password", "must be at most 72 bytes in UTF-8")));
		}
		String email = Emails.normalize(request.email());
		if (users.existsByEmail(email)) {
			throw new ConflictException("Email is already registered");
		}
		UserAccount account;
		try {
			account = users.saveAndFlush(
					new UserAccount(email, passwordEncoder.encode(request.password()), Instant.now(clock)));
		}
		catch (DataIntegrityViolationException ex) {
			throw new ConflictException("Email is already registered");
		}
		if (users.count() == 1) {
			jdbc.update("update devices set owner_id = ? where owner_id is null", account.getId());
		}
		return new UserDto(account.getId(), account.getEmail());
	}
}
