package dev.telemetry.backend.series;

import java.util.Arrays;
import java.util.Optional;

public enum SeriesMetric {

	CPU_USAGE_PCT("cpuUsagePct", "percent", false),
	MEMORY_USED_PCT("memoryUsedPct", "percent", false),
	MEMORY_USED_BYTES("memoryUsedBytes", "bytes", false),
	MEMORY_FREE_BYTES("memoryFreeBytes", "bytes", false),
	MEMORY_AVAILABLE_BYTES("memoryAvailableBytes", "bytes", false),
	RX_RATE("rxRate", "bytes/s", true),
	TX_RATE("txRate", "bytes/s", true);

	private final String apiName;

	private final String unit;

	private final boolean rate;

	SeriesMetric(String apiName, String unit, boolean rate) {
		this.apiName = apiName;
		this.unit = unit;
		this.rate = rate;
	}

	public static Optional<SeriesMetric> fromApiName(String name) {
		return Arrays.stream(values()).filter(m -> m.apiName.equals(name)).findFirst();
	}

	public String apiName() {
		return apiName;
	}

	public String unit() {
		return unit;
	}

	public boolean isRate() {
		return rate;
	}

	public boolean isUsedMemory() {
		return this == MEMORY_USED_PCT || this == MEMORY_USED_BYTES;
	}
}
