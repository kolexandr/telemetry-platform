package dev.telemetry.backend.run;

import dev.telemetry.backend.common.FieldErrorDto;
import java.util.ArrayList;
import java.util.List;

final class RunConfigValidator {

	static final int MAX_BATCH_SAMPLES = 500;

	private RunConfigValidator() {
	}

	static List<FieldErrorDto> validate(RunMode mode, RunConfig config) {
		List<FieldErrorDto> errors = new ArrayList<>();
		if (config.version() != 1) {
			errors.add(new FieldErrorDto("config.version", "must be 1"));
		}
		if (config.uploadIntervalMs() <= 0) {
			errors.add(new FieldErrorDto("config.uploadIntervalMs", "must be greater than 0"));
		}
		if (config.maxBatchSamples() < 1 || config.maxBatchSamples() > MAX_BATCH_SAMPLES) {
			errors.add(new FieldErrorDto("config.maxBatchSamples", "must be between 1 and " + MAX_BATCH_SAMPLES));
		}
		if (mode == RunMode.fixed) {
			if (config.fixedIntervalMs() == null || config.fixedIntervalMs() <= 0) {
				errors.add(new FieldErrorDto("config.fixedIntervalMs", "must be greater than 0 for a fixed run"));
			}
			if (config.adaptive() != null) {
				errors.add(new FieldErrorDto("config.adaptive", "must be null for a fixed run"));
			}
		}
		else if (mode == RunMode.adaptive) {
			if (config.fixedIntervalMs() != null) {
				errors.add(new FieldErrorDto("config.fixedIntervalMs", "must be null for an adaptive run"));
			}
			if (config.adaptive() == null) {
				errors.add(new FieldErrorDto("config.adaptive", "is required for an adaptive run"));
			}
			else {
				validateAdaptive(config.adaptive(), errors);
			}
		}
		return errors;
	}

	private static void validateAdaptive(RunConfig.Adaptive adaptive, List<FieldErrorDto> errors) {
		List<Long> intervals = adaptive.intervalsMs();
		if (intervals.isEmpty()) {
			errors.add(new FieldErrorDto("config.adaptive.intervalsMs", "must not be empty"));
			return;
		}
		for (int i = 0; i < intervals.size(); i++) {
			Long value = intervals.get(i);
			if (value == null || value <= 0) {
				errors.add(new FieldErrorDto("config.adaptive.intervalsMs[" + i + "]", "must be greater than 0"));
			}
			else if (i > 0 && intervals.get(i - 1) != null && value >= intervals.get(i - 1)) {
				errors.add(new FieldErrorDto("config.adaptive.intervalsMs[" + i + "]", "must be in descending order"));
			}
		}
		if (!intervals.contains(adaptive.initialIntervalMs())) {
			errors.add(new FieldErrorDto("config.adaptive.initialIntervalMs", "must be one of intervalsMs"));
		}
		checkThreshold("cpuRiseThresholdPct", adaptive.cpuRiseThresholdPct(), errors);
		checkThreshold("memoryRiseThresholdPct", adaptive.memoryRiseThresholdPct(), errors);
	}

	private static void checkThreshold(String name, Double value, List<FieldErrorDto> errors) {
		if (value != null && (value <= 0 || value > 100)) {
			errors.add(new FieldErrorDto("config.adaptive." + name, "must be greater than 0 and at most 100"));
		}
	}
}
