package dev.telemetry.backend.sample;

import dev.telemetry.backend.common.ApiValidationException;
import dev.telemetry.backend.common.FieldErrorDto;
import dev.telemetry.backend.run.RunAccess;
import java.sql.Array;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SampleIngestService {

	private static final String INSERT_SAMPLES_UNNEST = """
			insert into samples (run_id, sequence_number, measured_at, received_at, elapsed_ms, interval_ms,
			    cpu_usage_pct, memory_total_bytes, memory_free_bytes, memory_available_bytes, uptime_seconds)
			select ?, u.seq, u.measured_at, ?, u.elapsed, u.interval_ms, u.cpu, u.total, u.free, u.available, u.uptime
			from unnest(?::bigint[], ?::timestamptz[], ?::bigint[], ?::bigint[], ?::float8[], ?::bigint[],
			            ?::bigint[], ?::bigint[], ?::bigint[])
			     as u(seq, measured_at, elapsed, interval_ms, cpu, total, free, available, uptime)
			on conflict (run_id, sequence_number) do nothing
			returning id, sequence_number
			""";

	private static final String INSERT_INTERFACES = """
			insert into sample_interfaces (sample_id, interface_name, rx_bytes, tx_bytes)
			select * from unnest(?::bigint[], ?::text[], ?::bigint[], ?::bigint[])
			""";

	private final RunAccess runAccess;

	private final SampleBatchValidator validator;

	private final JdbcTemplate jdbc;

	private final Clock clock;

	public SampleIngestService(RunAccess runAccess, SampleBatchValidator validator, JdbcTemplate jdbc, Clock clock) {
		this.runAccess = runAccess;
		this.validator = validator;
		this.jdbc = jdbc;
		this.clock = clock;
	}

	@Transactional
	public SampleBatchResponse ingest(UUID deviceId, UUID runId, SampleBatchRequest batch) {
		runAccess.requireOwnedBy(deviceId, runId);
		List<FieldErrorDto> errors = validator.validate(batch);
		if (!errors.isEmpty()) {
			throw new ApiValidationException("Batch validation failed", errors);
		}
		Instant receivedAt = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
		Map<Long, Long> insertedIds = jdbc.execute((ConnectionCallback<Map<Long, Long>>) connection -> insertSamples(
				connection, runId, receivedAt, batch.samples()));
		jdbc.execute((ConnectionCallback<Void>) connection -> {
			insertInterfaces(connection, insertedIds, batch.samples());
			return null;
		});
		jdbc.update("""
				update devices set last_received_at = ?
				where id = ? and (last_received_at is null or last_received_at < ?)
				""", Timestamp.from(receivedAt), deviceId, Timestamp.from(receivedAt));
		int inserted = insertedIds.size();
		return new SampleBatchResponse(inserted, batch.samples().size() - inserted, receivedAt);
	}

	private static Map<Long, Long> insertSamples(Connection connection, UUID runId, Instant receivedAt,
			List<SampleInput> samples) throws SQLException {
		int n = samples.size();
		Long[] seq = new Long[n];
		Timestamp[] measuredAt = new Timestamp[n];
		Long[] elapsed = new Long[n];
		Long[] interval = new Long[n];
		Double[] cpu = new Double[n];
		Long[] total = new Long[n];
		Long[] free = new Long[n];
		Long[] available = new Long[n];
		Long[] uptime = new Long[n];
		for (int i = 0; i < n; i++) {
			SampleInput s = samples.get(i);
			seq[i] = s.sequenceNumber();
			measuredAt[i] = Timestamp.from(s.measuredAt().truncatedTo(ChronoUnit.MICROS));
			elapsed[i] = s.elapsedMs();
			interval[i] = s.intervalMs();
			cpu[i] = s.cpuUsagePct();
			total[i] = s.memoryTotalBytes();
			free[i] = s.memoryFreeBytes();
			available[i] = s.memoryAvailableBytes();
			uptime[i] = s.uptimeSeconds();
		}
		Map<Long, Long> ids = new HashMap<>();
		try (PreparedStatement ps = connection.prepareStatement(INSERT_SAMPLES_UNNEST)) {
			ps.setObject(1, runId);
			ps.setTimestamp(2, Timestamp.from(receivedAt));
			ps.setArray(3, connection.createArrayOf("bigint", seq));
			ps.setArray(4, connection.createArrayOf("timestamptz", measuredAt));
			ps.setArray(5, connection.createArrayOf("bigint", elapsed));
			ps.setArray(6, connection.createArrayOf("bigint", interval));
			ps.setArray(7, connection.createArrayOf("float8", cpu));
			ps.setArray(8, connection.createArrayOf("bigint", total));
			ps.setArray(9, connection.createArrayOf("bigint", free));
			ps.setArray(10, connection.createArrayOf("bigint", available));
			ps.setArray(11, connection.createArrayOf("bigint", uptime));
			try (ResultSet rs = ps.executeQuery()) {
				while (rs.next()) {
					ids.put(rs.getLong("sequence_number"), rs.getLong("id"));
				}
			}
		}
		return ids;
	}

	private static void insertInterfaces(Connection connection, Map<Long, Long> insertedIds, List<SampleInput> samples)
			throws SQLException {
		List<Long> sampleIds = new ArrayList<>();
		List<String> names = new ArrayList<>();
		List<Long> rx = new ArrayList<>();
		List<Long> tx = new ArrayList<>();
		for (SampleInput sample : samples) {
			Long sampleId = insertedIds.get(sample.sequenceNumber());
			if (sampleId == null) {
				continue;
			}
			for (SampleInput.InterfaceInput iface : sample.interfaces()) {
				sampleIds.add(sampleId);
				names.add(iface.name());
				rx.add(iface.rxBytes());
				tx.add(iface.txBytes());
			}
		}
		if (sampleIds.isEmpty()) {
			return;
		}
		try (PreparedStatement ps = connection.prepareStatement(INSERT_INTERFACES)) {
			ps.setArray(1, array(connection, "bigint", sampleIds.toArray()));
			ps.setArray(2, array(connection, "text", names.toArray()));
			ps.setArray(3, array(connection, "bigint", rx.toArray()));
			ps.setArray(4, array(connection, "bigint", tx.toArray()));
			ps.executeUpdate();
		}
	}

	private static Array array(Connection connection, String type, Object[] values) throws SQLException {
		return connection.createArrayOf(type, values);
	}
}
