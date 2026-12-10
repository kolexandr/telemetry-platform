package dev.telemetry.backend.summary;

import dev.telemetry.backend.series.SeriesRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RunSummaryRepository {

	public record Totals(long count, Instant firstMeasuredAt, Instant lastMeasuredAt, Long durationMs,
			RunSummaryDto.IntervalStats interval, RunSummaryDto.GaugeStats cpu, RunSummaryDto.GaugeStats memoryUsedPct,
			RunSummaryDto.DelayStats uploadDelay) {
	}

	private final NamedParameterJdbcTemplate jdbc;

	public RunSummaryRepository(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public Totals totals(UUID runId, boolean availableBasis) {
		String basis = availableBasis ? "memory_available_bytes" : "memory_free_bytes";
		return jdbc.queryForObject("""
				with base as (
				    select measured_at, received_at, elapsed_ms, interval_ms, cpu_usage_pct as cpu,
				           100.0 * (memory_total_bytes - %s) / nullif(memory_total_bytes, 0) as mem,
				           least(greatest(coalesce(lead(elapsed_ms) over w - elapsed_ms, 0), 0), :maxHold) as hold,
				           extract(epoch from received_at - measured_at) * 1000 as delay
				    from samples where run_id = :run
				    window w as (order by elapsed_ms, sequence_number)
				)
				select count(*) as n, min(measured_at) as first_at, max(measured_at) as last_at,
				       max(elapsed_ms) - min(elapsed_ms) as duration,
				       min(interval_ms) as i_min, max(interval_ms) as i_max, avg(interval_ms)::float8 as i_mean,
				       percentile_cont(0.5) within group (order by interval_ms) as i_median,
				       (sum(cpu * hold) filter (where cpu is not null)
				           / nullif(sum(hold) filter (where cpu is not null), 0))::float8 as cpu_avg,
				       min(cpu) as cpu_min, max(cpu) as cpu_max,
				       (sum(mem * hold) filter (where mem is not null)
				           / nullif(sum(hold) filter (where mem is not null), 0))::float8 as mem_avg,
				       min(mem)::float8 as mem_min, max(mem)::float8 as mem_max,
				       percentile_cont(0.5) within group (order by delay) as d_median, max(delay)::float8 as d_max
				from base
				""".formatted(basis), new MapSqlParameterSource("run", runId).addValue("maxHold",
				SeriesRepository.MAX_HOLD_MS), (rs, i) -> mapTotals(rs));
	}

	public List<RunSummaryDto.IntervalShare> timeAtInterval(UUID runId, List<Long> nominalIntervals) {
		return jdbc.query("""
				select (select n from unnest(cast(:nominal as bigint[])) as n order by abs(n - s.interval_ms), n limit 1) as nominal,
				       count(*) as c, sum(s.interval_ms) as total
				from samples s
				where s.run_id = :run and s.interval_ms is not null
				group by 1
				order by 1 desc
				""", new MapSqlParameterSource("run", runId).addValue("nominal", nominalIntervals.toArray(Long[]::new)),
				(rs, i) -> new RunSummaryDto.IntervalShare(rs.getLong("nominal"), rs.getLong("c"),
						rs.getLong("total")));
	}

	public List<RunSummaryDto.NetworkTotal> networkTotals(UUID runId) {
		return jdbc.query("""
				select interface_name,
				       coalesce(sum(d_rx) filter (where d_rx > 0), 0) as rx,
				       coalesce(sum(d_tx) filter (where d_tx > 0), 0) as tx
				from (
				    select si.interface_name,
				           si.rx_bytes - lag(si.rx_bytes) over w as d_rx,
				           si.tx_bytes - lag(si.tx_bytes) over w as d_tx
				    from samples s join sample_interfaces si on si.sample_id = s.id
				    where s.run_id = :run
				    window w as (partition by si.interface_name order by s.elapsed_ms, s.sequence_number)
				) d
				group by interface_name
				order by interface_name
				""", new MapSqlParameterSource("run", runId),
				(rs, i) -> new RunSummaryDto.NetworkTotal(rs.getString("interface_name"), rs.getLong("rx"),
						rs.getLong("tx")));
	}

	private static Totals mapTotals(ResultSet rs) throws SQLException {
		return new Totals(rs.getLong("n"), instant(rs, "first_at"), instant(rs, "last_at"),
				rs.getObject("duration", Long.class),
				new RunSummaryDto.IntervalStats(rs.getObject("i_min", Long.class), rs.getObject("i_median", Double.class),
						rs.getObject("i_mean", Double.class), rs.getObject("i_max", Long.class)),
				new RunSummaryDto.GaugeStats(rs.getObject("cpu_avg", Double.class), rs.getObject("cpu_min", Double.class),
						rs.getObject("cpu_max", Double.class)),
				new RunSummaryDto.GaugeStats(rs.getObject("mem_avg", Double.class), rs.getObject("mem_min", Double.class),
						rs.getObject("mem_max", Double.class)),
				new RunSummaryDto.DelayStats(rs.getObject("d_median", Double.class), rs.getObject("d_max", Double.class)));
	}

	private static Instant instant(ResultSet rs, String column) throws SQLException {
		java.sql.Timestamp ts = rs.getTimestamp(column);
		return ts == null ? null : ts.toInstant();
	}
}
