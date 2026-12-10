package dev.telemetry.backend.sample;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.telemetry.backend.TestcontainersConfiguration;
import dev.telemetry.backend.device.Device;
import dev.telemetry.backend.device.DeviceRepository;
import dev.telemetry.backend.run.CollectionRun;
import dev.telemetry.backend.run.CollectionRunRepository;
import dev.telemetry.backend.run.RunMode;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class SchemaConstraintsTests {

	private static final Instant T0 = Instant.parse("2026-12-10T08:00:00Z");

	@Autowired
	DeviceRepository devices;

	@Autowired
	CollectionRunRepository runs;

	@Autowired
	SampleRepository samples;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	EntityManager em;

	UUID runId;

	@BeforeEach
	void createRun() {
		Device device = devices.save(new Device("dev", null, null, UUID.randomUUID().toString(), T0));
		runId = UUID.randomUUID();
		runs.saveAndFlush(new CollectionRun(runId, device.getId(), "run", RunMode.fixed, null,
				"{\"version\": 1, \"fixedIntervalMs\": 15000}", null, T0, null));
	}

	@Test
	void nullMeasurementsRoundTripAsNull() {
		Sample saved = samples.saveAndFlush(new Sample(runId, 0, T0, T0, 0, null, null, 1000, 500, null, 10,
				List.of(new SampleInterface("eth0", 1, 2))));
		em.clear();

		Sample loaded = samples.findById(saved.getId()).orElseThrow();
		assertThat(loaded.getIntervalMs()).isNull();
		assertThat(loaded.getCpuUsagePct()).isNull();
		assertThat(loaded.getMemoryAvailableBytes()).isNull();
		assertThat(loaded.getMeasuredAt()).isEqualTo(T0);
		assertThat(loaded.getInterfaces()).singleElement()
			.satisfies(i -> assertThat(i.getInterfaceName()).isEqualTo("eth0"));
	}

	@Test
	void configJsonRoundTrips() {
		em.clear();
		String config = runs.findById(runId).orElseThrow().getConfig();
		assertThat(config).contains("\"fixedIntervalMs\": 15000");
	}

	@Test
	void sequenceNumberIsUniquePerRun() {
		samples.saveAndFlush(sample(0));
		assertThatThrownBy(() -> samples.saveAndFlush(sample(0)))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = { "sequence_number = -1", "elapsed_ms = -1", "interval_ms = 0", "cpu_usage_pct = 100.1",
			"cpu_usage_pct = -0.1", "memory_free_bytes = 2000", "memory_available_bytes = 2000",
			"memory_total_bytes = -1", "uptime_seconds = -1" })
	void sampleChecksRejectBadValues(String assignment) {
		Long id = samples.saveAndFlush(sample(0)).getId();
		assertThatThrownBy(() -> jdbc.update("update samples set " + assignment + " where id = ?", id))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = { "rx_bytes = -1", "tx_bytes = -1", "interface_name = ''" })
	void interfaceChecksRejectBadValues(String assignment) {
		Long id = samples.saveAndFlush(sample(0)).getId();
		assertThatThrownBy(() -> jdbc.update("update sample_interfaces set " + assignment + " where sample_id = ?", id))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = { "mode = 'other'", "ended_at = started_at - interval '1 second'", "config = '[]'" })
	void runChecksRejectBadValues(String assignment) {
		assertThatThrownBy(() -> jdbc.update("update collection_runs set " + assignment + " where id = ?", runId))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	private Sample sample(long sequenceNumber) {
		return new Sample(runId, sequenceNumber, T0, T0, 0, 1000L, 10.0, 1000, 500, 600L, 10,
				List.of(new SampleInterface("eth0", 1, 2)));
	}
}
