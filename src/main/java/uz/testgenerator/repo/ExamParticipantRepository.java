package uz.testgenerator.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import uz.testgenerator.domain.ExamParticipantEntity;

import java.util.List;
import java.util.Optional;

public interface ExamParticipantRepository extends JpaRepository<ExamParticipantEntity, Long> {

    @Query("select p from ExamParticipantEntity p join fetch p.exam where p.token = :token")
    Optional<ExamParticipantEntity> findByToken(String token);

    List<ExamParticipantEntity> findByExamIdOrderByJoinedAtAsc(Long examId);

    long countByExamId(Long examId);

    @Query("select p.exam.id, count(p) from ExamParticipantEntity p where p.exam.id in :examIds group by p.exam.id")
    List<Object[]> countByExamIds(List<Long> examIds);
}
