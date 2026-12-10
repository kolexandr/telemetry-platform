package dev.telemetry.backend.run;

import dev.telemetry.backend.common.ApiValidationException;
import dev.telemetry.backend.common.ConflictException;
import dev.telemetry.backend.common.FieldErrorDto;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RunIngestService {

	public record CreateResult(RunDto run, boolean created) {
	}

	private final CollectionRunRepository runs;

	private final RunAccess runAccess;

	private final RunMapper mapper;

	private final JdbcTemplate jdbc;

	private final EntityManager entityManager;

	public RunIngestService(CollectionRunRepository runs, RunAccess runAccess, RunMapper mapper, JdbcTemplate jdbc,
			EntityManager entityManager) {
		this.runs = runs;
		this.runAccess = runAccess;
		this.mapper = mapper;
		this.jdbc = jdbc;
		this.entityManager = entityManager;
	}

	@Transactional
	public CreateResult create(UUID deviceId, CreateRunRequest request) {
		List<FieldErrorDto> errors = RunConfigValidator.validate(request.mode(), request.config());
		if (!errors.isEmpty()) {
			throw new ApiValidationException("Invalid run config", errors);
		}
		Instant startedAt = toDatabasePrecision(request.startedAt());
		int inserted = jdbc.update("""
				insert into collection_runs (id, device_id, name, mode, scenario, config, agent_version, started_at, notes)
				values (?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?)
				on conflict (id) do nothing
				""", request.id(), deviceId, request.name(), request.mode().name(), request.scenario(),
				mapper.writeConfig(request.config()), request.agentVersion(), Timestamp.from(startedAt),
				request.notes());

		CollectionRun run = runs.findById(request.id()).orElseThrow();
		if (inserted == 1) {
			return new CreateResult(mapper.toDto(run), true);
		}
		boolean sameRun = run.getDeviceId().equals(deviceId) && run.getMode() == request.mode()
				&& run.getStartedAt().equals(startedAt) && mapper.readConfig(run).equals(request.config());
		if (!sameRun) {
			throw new ConflictException("A run with this id already exists with different mode, config or startedAt");
		}
		return new CreateResult(mapper.toDto(run), false);
	}

	@Transactional
	public RunDto finish(UUID deviceId, UUID runId, FinishRunRequest request) {
		CollectionRun run = runAccess.requireOwnedBy(deviceId, runId);
		Instant endedAt = toDatabasePrecision(request.endedAt());
		if (endedAt.isBefore(run.getStartedAt())) {
			throw new ApiValidationException("Invalid end time",
					List.of(new FieldErrorDto("endedAt", "must not be before startedAt")));
		}
		jdbc.update("update collection_runs set ended_at = ? where id = ? and ended_at is null",
				Timestamp.from(endedAt), runId);
		entityManager.refresh(run);
		if (!Objects.equals(run.getEndedAt(), endedAt)) {
			throw new ConflictException("Run is already finished with a different endedAt");
		}
		return mapper.toDto(run);
	}

	static Instant toDatabasePrecision(Instant instant) {
		return instant.truncatedTo(ChronoUnit.MICROS);
	}
}
