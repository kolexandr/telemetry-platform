package dev.telemetry.backend.sample;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "samples")
public class Sample {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "run_id", nullable = false)
	private UUID runId;

	@Column(name = "sequence_number", nullable = false)
	private long sequenceNumber;

	@Column(name = "measured_at", nullable = false)
	private Instant measuredAt;

	@Column(name = "received_at", nullable = false)
	private Instant receivedAt;

	@Column(name = "elapsed_ms", nullable = false)
	private long elapsedMs;

	@Column(name = "interval_ms")
	private Long intervalMs;

	@Column(name = "cpu_usage_pct")
	private Double cpuUsagePct;

	@Column(name = "memory_total_bytes", nullable = false)
	private long memoryTotalBytes;

	@Column(name = "memory_free_bytes", nullable = false)
	private long memoryFreeBytes;

	@Column(name = "memory_available_bytes")
	private Long memoryAvailableBytes;

	@Column(name = "uptime_seconds", nullable = false)
	private long uptimeSeconds;

	@ElementCollection
	@CollectionTable(name = "sample_interfaces", joinColumns = @JoinColumn(name = "sample_id"))
	@OrderBy("interfaceName")
	private List<SampleInterface> interfaces = new ArrayList<>();

	protected Sample() {
	}

	public Sample(UUID runId, long sequenceNumber, Instant measuredAt, Instant receivedAt, long elapsedMs,
			Long intervalMs, Double cpuUsagePct, long memoryTotalBytes, long memoryFreeBytes,
			Long memoryAvailableBytes, long uptimeSeconds, List<SampleInterface> interfaces) {
		this.runId = runId;
		this.sequenceNumber = sequenceNumber;
		this.measuredAt = measuredAt;
		this.receivedAt = receivedAt;
		this.elapsedMs = elapsedMs;
		this.intervalMs = intervalMs;
		this.cpuUsagePct = cpuUsagePct;
		this.memoryTotalBytes = memoryTotalBytes;
		this.memoryFreeBytes = memoryFreeBytes;
		this.memoryAvailableBytes = memoryAvailableBytes;
		this.uptimeSeconds = uptimeSeconds;
		this.interfaces = new ArrayList<>(interfaces);
	}

	public Long getId() {
		return id;
	}

	public UUID getRunId() {
		return runId;
	}

	public long getSequenceNumber() {
		return sequenceNumber;
	}

	public Instant getMeasuredAt() {
		return measuredAt;
	}

	public Instant getReceivedAt() {
		return receivedAt;
	}

	public long getElapsedMs() {
		return elapsedMs;
	}

	public Long getIntervalMs() {
		return intervalMs;
	}

	public Double getCpuUsagePct() {
		return cpuUsagePct;
	}

	public long getMemoryTotalBytes() {
		return memoryTotalBytes;
	}

	public long getMemoryFreeBytes() {
		return memoryFreeBytes;
	}

	public Long getMemoryAvailableBytes() {
		return memoryAvailableBytes;
	}

	public long getUptimeSeconds() {
		return uptimeSeconds;
	}

	public List<SampleInterface> getInterfaces() {
		return interfaces;
	}
}
