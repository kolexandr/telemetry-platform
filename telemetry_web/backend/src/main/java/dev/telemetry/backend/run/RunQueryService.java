package dev.telemetry.backend.run;

import dev.telemetry.backend.common.NotFoundException;
import dev.telemetry.backend.common.PageResponse;
import dev.telemetry.backend.device.DeviceRepository;
import dev.telemetry.backend.sample.LatestSampleDto;
import dev.telemetry.backend.sample.SampleQueryRepository;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RunQueryService {

	private final DeviceRepository devices;

	private final CollectionRunRepository runs;

	private final SampleQueryRepository samples;

	private final RunMapper mapper;

	public RunQueryService(DeviceRepository devices, CollectionRunRepository runs, SampleQueryRepository samples,
			RunMapper mapper) {
		this.devices = devices;
		this.runs = runs;
		this.samples = samples;
		this.mapper = mapper;
	}

	@Transactional(readOnly = true)
	public PageResponse<RunDto> listForDevice(UUID ownerId, UUID deviceId, int page, int size) {
		requireDevice(ownerId, deviceId);
		PageRequest request = PageRequest.of(page, size, Sort.by(Sort.Order.desc("startedAt"), Sort.Order.asc("id")));
		return PageResponse.of(runs.findByDeviceId(deviceId, request), mapper::toDto);
	}

	@Transactional(readOnly = true)
	public RunDto get(UUID ownerId, UUID runId) {
		return mapper.toDto(requireRun(ownerId, runId));
	}

	@Transactional(readOnly = true)
	public LatestSampleDto latestForDevice(UUID ownerId, UUID deviceId) {
		requireDevice(ownerId, deviceId);
		SampleQueryRepository.SampleRow row = samples.findLatestForDevice(deviceId);
		return row == null ? new LatestSampleDto(null, null) : new LatestSampleDto(row.runId(), row.sample());
	}

	@Transactional(readOnly = true)
	public CollectionRun requireRun(UUID ownerId, UUID runId) {
		return runs.findByIdAndOwnerId(runId, ownerId).orElseThrow(() -> new NotFoundException("Run not found"));
	}

	private void requireDevice(UUID ownerId, UUID deviceId) {
		if (!devices.existsByIdAndOwnerId(deviceId, ownerId)) {
			throw new NotFoundException("Device not found");
		}
	}
}
