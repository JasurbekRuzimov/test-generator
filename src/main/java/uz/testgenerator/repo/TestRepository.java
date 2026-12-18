package uz.testgenerator.repo;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uz.testgenerator.domain.TestEntity;
import uz.testgenerator.domain.UserEntity;

public interface TestRepository extends JpaRepository<TestEntity, Long> {

  /** Foydalanuvchining testlari: id, title, createdAt, savollar soni. */
  @Query("""
      select t.id, t.title, t.createdAt, count(q.id)
      from TestEntity t
      left join QuestionEntity q on q.test = t
      where t.owner.id = :ownerId
      group by t.id, t.title, t.createdAt
      order by t.id desc
    """)
  List<Object[]> findAllWithQuestionCount(@Param("ownerId") Long ownerId);

  long countByOwnerId(Long ownerId);

  Optional<TestEntity> findByIdAndOwnerId(Long id, Long ownerId);

  /** Egasiz (foydalanuvchilar paydo bo'lishidan oldingi) testlarni berilgan userga biriktiradi. */
  @Modifying
  @Query("update TestEntity t set t.owner = :owner where t.owner is null")
  int assignOrphansTo(@Param("owner") UserEntity owner);
}
