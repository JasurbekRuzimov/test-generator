package uz.testgenerator.ai;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AiDraftRepository extends JpaRepository<AiDraftEntity, Long> {
    Optional<AiDraftEntity> findByIdAndOwnerId(Long id, Long ownerId);
    List<AiDraftEntity> findTop10ByOwnerIdOrderByCreatedAtDesc(Long ownerId);
}
