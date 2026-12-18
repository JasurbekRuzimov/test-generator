package uz.testgenerator.repo;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uz.testgenerator.domain.QuestionEntity;

public interface QuestionRepository extends JpaRepository<QuestionEntity, Long> {
  List<QuestionEntity> findByTestId(Long testId);

  /** Foydalanuvchining barcha savollari matni va test nomi: [text, title]. AI o'xshash savolni topishi uchun. */
  @Query("select q.text, t.title from QuestionEntity q join q.test t where t.owner.id = :ownerId")
  List<Object[]> findTextsWithTestTitleByOwnerId(@Param("ownerId") Long ownerId);
}
