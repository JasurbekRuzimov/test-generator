package uz.testgenerator.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import uz.testgenerator.domain.ExamEntity;
import uz.testgenerator.domain.ExamStatus;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ExamRepository extends JpaRepository<ExamEntity, Long> {

    @Query("select e from ExamEntity e join fetch e.test where e.id = :id and e.owner.id = :ownerId")
    Optional<ExamEntity> findByIdAndOwnerId(Long id, Long ownerId);

    @Query("select e from ExamEntity e join fetch e.test where e.owner.id = :ownerId order by e.createdAt desc")
    List<ExamEntity> findAllByOwner(Long ownerId);

    Optional<ExamEntity> findFirstByCodeAndStatusIn(String code, Collection<ExamStatus> statuses);

    boolean existsByCodeAndStatusIn(String code, Collection<ExamStatus> statuses);

    List<ExamEntity> findByStatus(ExamStatus status);
}
