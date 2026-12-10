package dev.telemetry.backend.run;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CollectionRunRepository extends JpaRepository<CollectionRun, UUID> {

	Optional<CollectionRun> findByIdAndDeviceId(UUID id, UUID deviceId);

	Page<CollectionRun> findByDeviceId(UUID deviceId, Pageable pageable);
}
