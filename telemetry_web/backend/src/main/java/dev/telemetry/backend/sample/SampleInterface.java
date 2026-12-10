package dev.telemetry.backend.sample;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class SampleInterface {

	@Column(name = "interface_name", nullable = false)
	private String interfaceName;

	@Column(name = "rx_bytes", nullable = false)
	private long rxBytes;

	@Column(name = "tx_bytes", nullable = false)
	private long txBytes;

	protected SampleInterface() {
	}

	public SampleInterface(String interfaceName, long rxBytes, long txBytes) {
		this.interfaceName = interfaceName;
		this.rxBytes = rxBytes;
		this.txBytes = txBytes;
	}

	public String getInterfaceName() {
		return interfaceName;
	}

	public long getRxBytes() {
		return rxBytes;
	}

	public long getTxBytes() {
		return txBytes;
	}
}
