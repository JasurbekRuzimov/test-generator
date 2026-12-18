package uz.testgenerator.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import uz.testgenerator.domain.ExamEventEntity;

import java.util.List;

public interface ExamEventRepository extends JpaRepository<ExamEventEntity, Long> {

    @Query("select e from ExamEventEntity e join fetch e.participant p where p.exam.id = :examId order by e.createdAt desc")
    List<ExamEventEntity> findByExamId(Long examId);
}
