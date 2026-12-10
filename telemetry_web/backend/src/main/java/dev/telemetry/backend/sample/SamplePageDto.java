package dev.telemetry.backend.sample;

import java.util.List;

public record SamplePageDto(List<SampleDto> items, Long nextAfterSequence) {
}
