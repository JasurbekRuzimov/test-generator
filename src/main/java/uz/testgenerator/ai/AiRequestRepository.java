package uz.testgenerator.ai;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;

public interface AiRequestRepository extends JpaRepository<AiRequestEntity, Long> {
    long countByOwnerIdAndKindInAndCreatedAtGreaterThanEqual(Long ownerId, Collection<AiRequestEntity.Kind> kinds, Instant from);
    long countByOwnerIdAndKindInAndDeepTrueAndCreatedAtGreaterThanEqual(Long ownerId, Collection<AiRequestEntity.Kind> kinds, Instant from);
}
