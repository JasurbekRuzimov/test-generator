package uz.testgenerator.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uz.testgenerator.domain.GenerationEntity;

import java.util.List;

public interface GenerationRepository extends JpaRepository<GenerationEntity, Long> {

    List<GenerationEntity> findTop10ByTestOwnerIdOrderByCreatedAtDesc(Long ownerId);

    long countByTestOwnerId(Long ownerId);

    @Query("select coalesce(sum(g.variantCount), 0) from GenerationEntity g where g.test.owner.id = :ownerId")
    long sumVariantsByOwnerId(@Param("ownerId") Long ownerId);
}
