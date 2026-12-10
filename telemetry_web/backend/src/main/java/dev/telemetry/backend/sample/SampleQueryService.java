package dev.telemetry.backend.sample;

import dev.telemetry.backend.common.ApiValidationException;
import dev.telemetry.backend.common.FieldErrorDto;
import dev.telemetry.backend.run.RunQueryService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SampleQueryService {

	private final RunQueryService runs;

	private final SampleQueryRepository samples;

	public SampleQueryService(RunQueryService runs, SampleQueryRepository samples) {
		this.runs = runs;
		this.samples = samples;
	}

	@Transactional(readOnly = true)
	public SamplePageDto page(UUID ownerId, UUID runId, Long afterSequence, Instant from, Instant to, int limit) {
		runs.requireRun(ownerId, runId);
		if (from != null && to != null && !from.isBefore(to)) {
			throw new ApiValidationException("Invalid range", List.of(new FieldErrorDto("to", "must be after from")));
		}
		List<SampleQueryRepository.SampleRow> rows = samples.findPage(runId, afterSequence, from, to, limit + 1);
		boolean more = rows.size() > limit;
		List<SampleDto> items = rows.stream().limit(limit).map(SampleQueryRepository.SampleRow::sample).toList();
		return new SamplePageDto(items, more ? items.getLast().sequenceNumber() : null);
	}
}
