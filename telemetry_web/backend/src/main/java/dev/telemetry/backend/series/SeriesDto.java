package dev.telemetry.backend.series;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;

public record SeriesDto(String metric, String unit, @JsonProperty("interface") String interfaceName, String axis, Long bucketMs,
		String memoryBasis, List<Point> points) {

	public record Point(Instant t, Long elapsedMs, Double avg, Double min, Double max, long count) {
	}
}
