package dev.telemetry.backend.sample;

import dev.telemetry.backend.common.FieldErrorDto;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
class SampleBatchValidator {

	private final Validator validator;

	SampleBatchValidator(Validator validator) {
		this.validator = validator;
	}

	List<FieldErrorDto> validate(SampleBatchRequest batch) {
		List<FieldErrorDto> errors = new ArrayList<>();
		for (ConstraintViolation<SampleBatchRequest> violation : validator.validate(batch)) {
			errors.add(new FieldErrorDto(violation.getPropertyPath().toString(), violation.getMessage()));
		}
		if (batch.samples() == null) {
			return errors;
		}
		Set<Long> sequenceNumbers = new HashSet<>();
		for (int i = 0; i < batch.samples().size(); i++) {
			SampleInput sample = batch.samples().get(i);
			if (sample != null) {
				validateSample("samples[" + i + "]", sample, sequenceNumbers, errors);
			}
		}
		errors.sort(Comparator.comparing(FieldErrorDto::field));
		return errors;
	}

	private static void validateSample(String path, SampleInput sample, Set<Long> sequenceNumbers,
			List<FieldErrorDto> errors) {
		if (sample.sequenceNumber() != null && !sequenceNumbers.add(sample.sequenceNumber())) {
			errors.add(new FieldErrorDto(path + ".sequenceNumber", "is duplicated within the batch"));
		}
		if (sample.intervalMs() == null && sample.sequenceNumber() != null && sample.sequenceNumber() != 0) {
			errors.add(new FieldErrorDto(path + ".intervalMs", "may be null only for the first sample"));
		}
		Long total = sample.memoryTotalBytes();
		if (total != null && sample.memoryFreeBytes() != null && sample.memoryFreeBytes() > total) {
			errors.add(new FieldErrorDto(path + ".memoryFreeBytes", "must not exceed memoryTotalBytes"));
		}
		if (total != null && sample.memoryAvailableBytes() != null && sample.memoryAvailableBytes() > total) {
			errors.add(new FieldErrorDto(path + ".memoryAvailableBytes", "must not exceed memoryTotalBytes"));
		}
		if (sample.interfaces() != null) {
			Set<String> names = new HashSet<>();
			for (int j = 0; j < sample.interfaces().size(); j++) {
				SampleInput.InterfaceInput iface = sample.interfaces().get(j);
				if (iface != null && iface.name() != null && !names.add(iface.name())) {
					errors.add(new FieldErrorDto(path + ".interfaces[" + j + "].name", "is duplicated within the sample"));
				}
			}
		}
	}
}
