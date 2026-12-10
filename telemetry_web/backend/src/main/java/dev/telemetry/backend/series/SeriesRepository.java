package dev.telemetry.backend.series;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SeriesRepository {

	public static final long MAX_HOLD_MS = 60_000;

	public record Query(UUID runId, SeriesMetric metric, String interfaceName, boolean timeAxis, boolean availableBasis) {
	}

	public record Extent(long count, Double minPos, Double maxPos) {
	}

	public record RawPoint(double pos, Instant measuredAt, long elapsedMs, Double value) {
	}

	public record Bucket(long index, Double avg, Double min, Double max, long count) {
	}

	private final NamedParameterJdbcTemplate jdbc;

	public SeriesRepository(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public boolean hasAvailableMemory(UUID runId) {
		return Boolean.TRUE.equals(jdbc.queryForObject(
				"select exists (select 1 from samples where run_id = :run and memory_available_bytes is not null)",
				new MapSqlParameterSource("run", runId), Boolean.class));
	}

	public Extent extent(Query query, Double start, Double end) {
		return jdbc.queryForObject(valuesCte(query) + """
				select count(*) as n, min(pos) as min_pos, max(pos) as max_pos from vals
				where (cast(:start as float8) is null or pos >= :start) and (cast(:end as float8) is null or pos < :end)
				""", params(query).addValue("start", start).addValue("end", end),
				(rs, i) -> new Extent(rs.getLong("n"), rs.getObject("min_pos", Double.class),
						rs.getObject("max_pos", Double.class)));
	}

	public List<RawPoint> raw(Query query, double start, double end) {
		return jdbc.query(valuesCte(query) + """
				select pos, measured_at, elapsed_ms, v from vals
				where pos >= :start and pos < :end
				order by elapsed_ms, seq
				""", params(query).addValue("start", start).addValue("end", end),
				(rs, i) -> new RawPoint(rs.getDouble("pos"), rs.getTimestamp("measured_at").toInstant(),
						rs.getLong("elapsed_ms"), rs.getObject("v", Double.class)));
	}

	public List<Bucket> buckets(Query query, double start, double end, long bucketMs, int bucketCount) {
		return jdbc.query(valuesCte(query) + """
				, segs as (
				    select v, greatest(seg_start, :start) as a, least(seg_end, :end) as b
				    from vals
				    where v is not null and seg_end > seg_start and seg_end > :start and seg_start < :end
				), pieces as (
				    select g.k, segs.v,
				           least(segs.b, :start + (g.k + 1) * :bucket) - greatest(segs.a, :start + g.k * :bucket) as w
				    from segs
				    cross join lateral generate_series(
				        floor((segs.a - :start) / :bucket)::bigint,
				        least(floor((segs.b - :start) / :bucket)::bigint, :bucketCount - 1)) as g(k)
				), agg as (
				    select k, sum(v * w) / nullif(sum(w), 0) as avg, min(v) as mn, max(v) as mx
				    from pieces where w > 0 group by k
				), counts as (
				    select floor((pos - :start) / :bucket)::bigint as k, count(*) as c
				    from vals where pos >= :start and pos < :end group by 1
				)
				select b.k, agg.avg, agg.mn, agg.mx, coalesce(counts.c, 0) as c
				from generate_series(0, :bucketCount - 1) as b(k)
				left join agg on agg.k = b.k
				left join counts on counts.k = b.k
				order by b.k
				""",
				params(query).addValue("start", start)
					.addValue("end", end)
					.addValue("bucket", (double) bucketMs)
					.addValue("bucketCount", bucketCount),
				(rs, i) -> new Bucket(rs.getLong("k"), rs.getObject("avg", Double.class),
						rs.getObject("mn", Double.class), rs.getObject("mx", Double.class), rs.getLong("c")));
	}

	private static MapSqlParameterSource params(Query query) {
		return new MapSqlParameterSource("run", query.runId()).addValue("iface", query.interfaceName())
			.addValue("maxHold", (double) MAX_HOLD_MS);
	}

	private static String valuesCte(Query query) {
		String pos = query.timeAxis() ? "extract(epoch from s.measured_at)::float8 * 1000" : "s.elapsed_ms::float8";
		String join = query.metric().isRate()
				? "left join sample_interfaces si on si.sample_id = s.id and si.interface_name = :iface" : "";
		String value;
		String segment;
		if (query.metric().isRate()) {
			String counter = query.metric() == SeriesMetric.RX_RATE ? "si.rx_bytes" : "si.tx_bytes";
			value = """
					case when prev_raw is null or raw_v is null or raw_v < prev_raw or elapsed_ms - prev_elapsed <= 0
					     then null else (raw_v - prev_raw) / ((elapsed_ms - prev_elapsed) / 1000.0) end""";
			segment = "pos - least(greatest(coalesce(elapsed_ms - prev_elapsed, 0), 0), :maxHold) as seg_start, pos as seg_end";
			return base(pos, join, counter) + vals(value, segment);
		}
		String basis = query.availableBasis() ? "s.memory_available_bytes" : "s.memory_free_bytes";
		String raw = switch (query.metric()) {
			case CPU_USAGE_PCT -> "s.cpu_usage_pct";
			case MEMORY_FREE_BYTES -> "s.memory_free_bytes";
			case MEMORY_AVAILABLE_BYTES -> "s.memory_available_bytes";
			case MEMORY_USED_BYTES -> "s.memory_total_bytes - " + basis;
			case MEMORY_USED_PCT -> "100.0 * (s.memory_total_bytes - " + basis + ") / nullif(s.memory_total_bytes, 0)";
			default -> throw new IllegalArgumentException(query.metric().name());
		};
		segment = "pos as seg_start, pos + least(greatest(coalesce(next_elapsed - elapsed_ms, :maxHold), 0), :maxHold) as seg_end";
		return base(pos, join, raw) + vals("raw_v", segment);
	}

	private static String base(String pos, String join, String raw) {
		return """
				with base as (
				    select s.sequence_number as seq, s.measured_at, s.elapsed_ms, %s as pos,
				           (%s)::float8 as raw_v,
				           lag((%s)::float8) over w as prev_raw,
				           lag(s.elapsed_ms) over w as prev_elapsed,
				           lead(s.elapsed_ms) over w as next_elapsed
				    from samples s %s
				    where s.run_id = :run
				    window w as (order by s.elapsed_ms, s.sequence_number)
				)
				""".formatted(pos, raw, raw, join);
	}

	private static String vals(String value, String segment) {
		return """
				, vals as (
				    select seq, measured_at, elapsed_ms, pos, (%s)::float8 as v, %s
				    from base
				)
				""".formatted(value, segment);
	}
}
