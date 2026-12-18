package uz.testgenerator.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import uz.testgenerator.domain.ExamAnswerEntity;

import java.util.List;
import java.util.Optional;

public interface ExamAnswerRepository extends JpaRepository<ExamAnswerEntity, Long> {

    Optional<ExamAnswerEntity> findByParticipantIdAndQuestionId(Long participantId, Long questionId);

    List<ExamAnswerEntity> findByParticipantId(Long participantId);

    @Query("select a from ExamAnswerEntity a where a.participant.exam.id = :examId")
    List<ExamAnswerEntity> findByExamId(Long examId);
}
