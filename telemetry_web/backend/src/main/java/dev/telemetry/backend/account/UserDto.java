package dev.telemetry.backend.account;

import java.util.UUID;

public record UserDto(UUID id, String email) {
}
