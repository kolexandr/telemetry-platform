package dev.telemetry.backend.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.telemetry.backend.IntegrationTest;
import dev.telemetry.backend.device.Device;
import dev.telemetry.backend.device.DeviceRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class UserAccountSchemaTests extends IntegrationTest {

	private static final Instant T0 = Instant.parse("2026-12-10T08:00:00Z");

	@Autowired
	UserAccountRepository users;

	@Autowired
	DeviceRepository devices;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void findsUserByEmail() {
		UserAccount saved = users.saveAndFlush(new UserAccount("a@example.com", "hash", T0));
		assertThat(users.findByEmail("a@example.com")).get().extracting(UserAccount::getId).isEqualTo(saved.getId());
		assertThat(users.existsByEmail("b@example.com")).isFalse();
	}

	@Test
	void emailIsUnique() {
		users.saveAndFlush(new UserAccount("a@example.com", "hash", T0));
		assertThatThrownBy(() -> users.saveAndFlush(new UserAccount("a@example.com", "other", T0)))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = { "email = 'A@example.com'", "email = 'ab'", "password_hash = ''" })
	void userChecksRejectBadValues(String assignment) {
		UUID id = users.saveAndFlush(new UserAccount("a@example.com", "hash", T0)).getId();
		assertThatThrownBy(() -> jdbc.update("update users set " + assignment + " where id = ?", id))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void deletingUserDeletesTheirDevices() {
		UUID owner = users.saveAndFlush(new UserAccount("a@example.com", "hash", T0)).getId();
		UUID device = devices.saveAndFlush(new Device(owner, "dev", null, null, "key-hash", T0)).getId();
		jdbc.update("delete from users where id = ?", owner);
		assertThat(jdbc.queryForObject("select count(*) from devices where id = ?", Long.class, device)).isZero();
	}

	@Test
	void ownerMustExist() {
		assertThatThrownBy(() -> devices.saveAndFlush(new Device(UUID.randomUUID(), "dev", null, null, "k", T0)))
			.isInstanceOf(DataIntegrityViolationException.class);
	}
}
