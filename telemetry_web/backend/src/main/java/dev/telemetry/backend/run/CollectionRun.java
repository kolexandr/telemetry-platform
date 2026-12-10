package dev.telemetry.backend.run;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "collection_runs")
public class CollectionRun {

	@Id
	private UUID id;

	@Column(name = "device_id", nullable = false)
	private UUID deviceId;

	@Column(nullable = false)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private RunMode mode;

	private String scenario;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false)
	private String config;

	@Column(name = "agent_version")
	private String agentVersion;

	@Column(name = "started_at", nullable = false)
	private Instant startedAt;

	@Column(name = "ended_at")
	private Instant endedAt;

	private String notes;

	protected CollectionRun() {
	}

	public CollectionRun(UUID id, UUID deviceId, String name, RunMode mode, String scenario, String config,
			String agentVersion, Instant startedAt, String notes) {
		this.id = id;
		this.deviceId = deviceId;
		this.name = name;
		this.mode = mode;
		this.scenario = scenario;
		this.config = config;
		this.agentVersion = agentVersion;
		this.startedAt = startedAt;
		this.notes = notes;
	}

	public void finish(Instant endedAt) {
		this.endedAt = endedAt;
	}

	public UUID getId() {
		return id;
	}

	public UUID getDeviceId() {
		return deviceId;
	}

	public String getName() {
		return name;
	}

	public RunMode getMode() {
		return mode;
	}

	public String getScenario() {
		return scenario;
	}

	public String getConfig() {
		return config;
	}

	public String getAgentVersion() {
		return agentVersion;
	}

	public Instant getStartedAt() {
		return startedAt;
	}

	public Instant getEndedAt() {
		return endedAt;
	}

	public String getNotes() {
		return notes;
	}
}
