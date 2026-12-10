package dev.telemetry.backend.sample;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SampleRepository extends JpaRepository<Sample, Long> {

	long countByRunId(UUID runId);
}
