package dev.telemetry.backend.sample;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SampleQueryRepository {

	public record SampleRow(long id, UUID runId, SampleDto sample) {
	}

	private static final String COLUMNS = """
			s.id, s.run_id, s.sequence_number, s.measured_at, s.received_at, s.elapsed_ms, s.interval_ms,
			s.cpu_usage_pct, s.memory_total_bytes, s.memory_free_bytes, s.memory_available_bytes, s.uptime_seconds
			""";

	private final JdbcTemplate jdbc;

	public SampleQueryRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public SampleRow findLatestForDevice(UUID deviceId) {
		List<SampleRow> rows = jdbc.query("select " + COLUMNS + """
				from samples s join collection_runs r on r.id = s.run_id
				where r.device_id = ?
				order by s.measured_at desc, s.received_at desc, s.id desc
				limit 1
				""", (rs, i) -> mapRow(rs), deviceId);
		return rows.isEmpty() ? null : withInterfaces(rows).getFirst();
	}

	public List<SampleRow> findPage(UUID runId, Long afterSequence, Instant from, Instant to, int limit) {
		StringBuilder sql = new StringBuilder("select " + COLUMNS + " from samples s where s.run_id = ?");
		List<Object> args = new ArrayList<>(List.of(runId));
		if (afterSequence != null) {
			sql.append(" and s.sequence_number > ?");
			args.add(afterSequence);
		}
		if (from != null) {
			sql.append(" and s.measured_at >= ?");
			args.add(Timestamp.from(from));
		}
		if (to != null) {
			sql.append(" and s.measured_at < ?");
			args.add(Timestamp.from(to));
		}
		sql.append(" order by s.sequence_number limit ?");
		args.add(limit);
		return withInterfaces(jdbc.query(sql.toString(), (rs, i) -> mapRow(rs), args.toArray()));
	}

	private List<SampleRow> withInterfaces(List<SampleRow> rows) {
		if (rows.isEmpty()) {
			return rows;
		}
		Map<Long, List<SampleDto.InterfaceDto>> byId = new HashMap<>();
		Long[] ids = rows.stream().map(SampleRow::id).toArray(Long[]::new);
		jdbc.query("""
				select sample_id, interface_name, rx_bytes, tx_bytes from sample_interfaces
				where sample_id = any(?) order by sample_id, interface_name
				""", rs -> {
			byId.computeIfAbsent(rs.getLong("sample_id"), k -> new ArrayList<>())
				.add(new SampleDto.InterfaceDto(rs.getString("interface_name"), rs.getLong("rx_bytes"),
						rs.getLong("tx_bytes")));
		}, (Object) ids);
		return rows.stream().map(row -> {
			SampleDto s = row.sample();
			return new SampleRow(row.id(), row.runId(),
					new SampleDto(s.sequenceNumber(), s.measuredAt(), s.receivedAt(), s.elapsedMs(), s.intervalMs(),
							s.cpuUsagePct(), s.memoryTotalBytes(), s.memoryFreeBytes(), s.memoryAvailableBytes(),
							s.uptimeSeconds(), byId.getOrDefault(row.id(), List.of())));
		}).toList();
	}

	private static SampleRow mapRow(ResultSet rs) throws SQLException {
		return new SampleRow(rs.getLong("id"), rs.getObject("run_id", UUID.class),
				new SampleDto(rs.getLong("sequence_number"), rs.getTimestamp("measured_at").toInstant(),
						rs.getTimestamp("received_at").toInstant(), rs.getLong("elapsed_ms"),
						rs.getObject("interval_ms", Long.class), rs.getObject("cpu_usage_pct", Double.class),
						rs.getLong("memory_total_bytes"), rs.getLong("memory_free_bytes"),
						rs.getObject("memory_available_bytes", Long.class), rs.getLong("uptime_seconds"), List.of()));
	}
}
