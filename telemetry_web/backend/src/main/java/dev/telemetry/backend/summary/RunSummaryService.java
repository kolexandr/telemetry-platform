package dev.telemetry.backend.summary;

import dev.telemetry.backend.run.CollectionRun;
import dev.telemetry.backend.run.RunConfig;
import dev.telemetry.backend.run.RunDto;
import dev.telemetry.backend.run.RunMapper;
import dev.telemetry.backend.run.RunQueryService;
import dev.telemetry.backend.series.SeriesRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RunSummaryService {

	private final RunQueryService runs;

	private final RunMapper mapper;

	private final SeriesRepository series;

	private final RunSummaryRepository summaries;

	public RunSummaryService(RunQueryService runs, RunMapper mapper, SeriesRepository series,
			RunSummaryRepository summaries) {
		this.runs = runs;
		this.mapper = mapper;
		this.series = series;
		this.summaries = summaries;
	}

	@Transactional(readOnly = true)
	public RunSummaryDto summary(UUID ownerId, UUID runId) {
		CollectionRun run = runs.requireRun(ownerId, runId);
		RunDto dto = mapper.toDto(run);
		boolean availableBasis = series.hasAvailableMemory(runId);
		RunSummaryRepository.Totals totals = summaries.totals(runId, availableBasis);

		Double samplesPerHour = totals.durationMs() == null || totals.durationMs() <= 0 ? null
				: totals.count() / (totals.durationMs() / 3_600_000.0);
		RunSummaryDto.GaugeStats mem = totals.memoryUsedPct();
		RunSummaryDto.MemoryStats memory = new RunSummaryDto.MemoryStats(mem.avg(), mem.min(), mem.max(),
				totals.count() == 0 ? null : availableBasis ? "available" : "free");

		return new RunSummaryDto(runId, dto.mode(), totals.count(), totals.firstMeasuredAt(), totals.lastMeasuredAt(),
				totals.durationMs(), samplesPerHour, totals.interval(),
				summaries.timeAtInterval(runId, nominalIntervals(dto.config())), totals.cpu(), memory,
				summaries.networkTotals(runId), totals.uploadDelay());
	}

	private static List<Long> nominalIntervals(RunConfig config) {
		if (config.adaptive() != null) {
			return config.adaptive().intervalsMs();
		}
		return config.fixedIntervalMs() == null ? List.of() : List.of(config.fixedIntervalMs());
	}
}
