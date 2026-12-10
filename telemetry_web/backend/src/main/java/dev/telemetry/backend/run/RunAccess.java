package dev.telemetry.backend.run;

import dev.telemetry.backend.common.NotFoundException;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class RunAccess {

	private final CollectionRunRepository runs;

	public RunAccess(CollectionRunRepository runs) {
		this.runs = runs;
	}

	@Transactional(readOnly = true)
	public CollectionRun requireOwnedBy(UUID deviceId, UUID runId) {
		return runs.findByIdAndDeviceId(runId, deviceId).orElseThrow(() -> new NotFoundException("Run not found"));
	}
}
