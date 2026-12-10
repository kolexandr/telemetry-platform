package dev.telemetry.backend.common;

import java.util.List;

public class ApiValidationException extends RuntimeException {

	private final List<FieldErrorDto> errors;

	public ApiValidationException(String detail, List<FieldErrorDto> errors) {
		super(detail);
		this.errors = List.copyOf(errors);
	}

	public List<FieldErrorDto> getErrors() {
		return errors;
	}
}
