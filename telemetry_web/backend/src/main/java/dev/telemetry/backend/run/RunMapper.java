package dev.telemetry.backend.run;

import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class RunMapper {

	private final JsonMapper jsonMapper;

	public RunMapper(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	public RunDto toDto(CollectionRun run) {
		return new RunDto(run.getId(), run.getDeviceId(), run.getName(), run.getMode(), run.getScenario(),
				readConfig(run), run.getAgentVersion(), run.getStartedAt(), run.getEndedAt(), run.getNotes());
	}

	RunConfig readConfig(CollectionRun run) {
		return jsonMapper.readValue(run.getConfig(), RunConfig.class);
	}

	String writeConfig(RunConfig config) {
		return jsonMapper.writeValueAsString(config);
	}
}
