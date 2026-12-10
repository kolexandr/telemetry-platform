package dev.telemetry.backend.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("telemetry.operator")
public record OperatorProperties(String username, String password) {
}
