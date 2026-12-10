package dev.telemetry.backend.common;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class ConflictException extends ResponseStatusException {

	public ConflictException(String detail) {
		super(HttpStatus.CONFLICT, detail);
	}
}
