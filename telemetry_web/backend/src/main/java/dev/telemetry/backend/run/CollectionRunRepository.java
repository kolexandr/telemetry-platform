package dev.telemetry.backend.run;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CollectionRunRepository extends JpaRepository<CollectionRun, UUID> {

	Optional<CollectionRun> findByIdAndDeviceId(UUID id, UUID deviceId);

	Page<CollectionRun> findByDeviceId(UUID deviceId, Pageable pageable);

	@Query("select r from CollectionRun r where r.id = :runId"
			+ " and exists (select 1 from Device d where d.id = r.deviceId and d.ownerId = :ownerId)")
	Optional<CollectionRun> findByIdAndOwnerId(UUID runId, UUID ownerId);
}
