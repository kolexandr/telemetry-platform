package dev.telemetry.backend.series;

import dev.telemetry.backend.common.ApiValidationException;
import dev.telemetry.backend.common.FieldErrorDto;
import dev.telemetry.backend.run.RunQueryService;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SeriesService {

	public static final int MAX_POINTS = 2000;

	public static final int MIN_POINTS = 10;

	static final long MIN_BUCKET_MS = 1000;

	private final RunQueryService runs;

	private final SeriesRepository repository;

	public SeriesService(RunQueryService runs, SeriesRepository repository) {
		this.runs = runs;
		this.repository = repository;
	}

	@Transactional(readOnly = true)
	public SeriesDto series(UUID ownerId, UUID runId, String metricName, String interfaceName, String axis, String from, String to,
			int maxPoints) {
		runs.requireRun(ownerId, runId);
		List<FieldErrorDto> errors = new ArrayList<>();
		SeriesMetric metric = SeriesMetric.fromApiName(metricName).orElse(null);
		if (metric == null) {
			errors.add(new FieldErrorDto("metric", "must be one of cpuUsagePct, memoryUsedPct, memoryUsedBytes, "
					+ "memoryFreeBytes, memoryAvailableBytes, rxRate, txRate"));
		}
		else if (metric.isRate() && (interfaceName == null || interfaceName.isBlank())) {
			errors.add(new FieldErrorDto("interface", "is required for " + metric.apiName()));
		}
		boolean timeAxis = "time".equals(axis);
		if (!timeAxis && !"elapsed".equals(axis)) {
			errors.add(new FieldErrorDto("axis", "must be time or elapsed"));
		}
		if (maxPoints < MIN_POINTS || maxPoints > MAX_POINTS) {
			errors.add(new FieldErrorDto("maxPoints", "must be between " + MIN_POINTS + " and " + MAX_POINTS));
		}
		Double start = parsePosition("from", from, timeAxis, errors);
		Double end = parsePosition("to", to, timeAxis, errors);
		if (start != null && end != null && start >= end) {
			errors.add(new FieldErrorDto("to", "must be after from"));
		}
		if (!errors.isEmpty()) {
			throw new ApiValidationException("Invalid series request", errors);
		}

		String iface = metric.isRate() ? interfaceName : null;
		boolean availableBasis = metric.isUsedMemory() && repository.hasAvailableMemory(runId);
		String memoryBasis = metric.isUsedMemory() ? (availableBasis ? "available" : "free") : null;
		SeriesRepository.Query query = new SeriesRepository.Query(runId, metric, iface, timeAxis, availableBasis);

		SeriesRepository.Extent extent = repository.extent(query, start, end);
		if (start == null) {
			start = extent.minPos();
		}
		if (end == null) {
			end = extent.maxPos() == null ? null : extent.maxPos() + 1;
		}
		List<SeriesDto.Point> points = new ArrayList<>();
		Long bucketMs = null;
		if (start != null && end != null && start < end) {
			if (extent.count() <= maxPoints) {
				for (SeriesRepository.RawPoint p : repository.raw(query, start, end)) {
					points.add(new SeriesDto.Point(timeAxis ? p.measuredAt() : null, timeAxis ? null : p.elapsedMs(),
							p.value(), p.value(), p.value(), 1));
				}
			}
			else {
				double range = end - start;
				bucketMs = Math.max(MIN_BUCKET_MS, (long) Math.ceil(range / maxPoints));
				int bucketCount = (int) Math.ceil(range / bucketMs);
				for (SeriesRepository.Bucket b : repository.buckets(query, start, end, bucketMs, bucketCount)) {
					double bucketStart = start + b.index() * bucketMs;
					points.add(new SeriesDto.Point(timeAxis ? Instant.ofEpochMilli(Math.round(bucketStart)) : null,
							timeAxis ? null : Math.round(bucketStart), b.avg(), b.min(), b.max(), b.count()));
				}
			}
		}
		return new SeriesDto(metric.apiName(), metric.unit(), iface, axis, bucketMs, memoryBasis, points);
	}

	private static Double parsePosition(String field, String value, boolean timeAxis, List<FieldErrorDto> errors) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			if (timeAxis) {
				return (double) OffsetDateTime.parse(value.strip()).toInstant().toEpochMilli();
			}
			long ms = Long.parseLong(value.strip());
			if (ms < 0) {
				errors.add(new FieldErrorDto(field, "must not be negative"));
				return null;
			}
			return (double) ms;
		}
		catch (DateTimeParseException | NumberFormatException ex) {
			errors.add(new FieldErrorDto(field, timeAxis ? "must be an ISO 8601 timestamp with offset"
					: "must be milliseconds since the run started"));
			return null;
		}
	}
}
