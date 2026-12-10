package dev.telemetry.backend.device;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "devices")
public class Device {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(name = "owner_id")
	private UUID ownerId;

	@Column(nullable = false)
	private String name;

	private String hostname;

	private String description;

	@Column(name = "api_key_hash", nullable = false)
	private String apiKeyHash;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "last_received_at")
	private Instant lastReceivedAt;

	protected Device() {
	}

	public Device(UUID ownerId, String name, String hostname, String description, String apiKeyHash,
			Instant createdAt) {
		this.ownerId = ownerId;
		this.name = name;
		this.hostname = hostname;
		this.description = description;
		this.apiKeyHash = apiKeyHash;
		this.createdAt = createdAt;
	}

	public UUID getId() {
		return id;
	}

	public UUID getOwnerId() {
		return ownerId;
	}

	public String getName() {
		return name;
	}

	public String getHostname() {
		return hostname;
	}

	public String getDescription() {
		return description;
	}

	public String getApiKeyHash() {
		return apiKeyHash;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getLastReceivedAt() {
		return lastReceivedAt;
	}
}
