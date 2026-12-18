package uz.testgenerator.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import uz.testgenerator.domain.UserEntity;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, Long> {

    Optional<UserEntity> findByUsernameIgnoreCase(String username);

    Optional<UserEntity> findByEmailIgnoreCase(String email);

    Optional<UserEntity> findByGoogleSub(String googleSub);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByUsernameIgnoreCase(String username);

    /** Har bir foydalanuvchi uchun: user, testlar soni, generatsiyalar soni. */
    @Query("""
        select u,
               (select count(t.id) from TestEntity t where t.owner = u),
               (select count(g.id) from GenerationEntity g where g.test.owner = u)
        from UserEntity u
        order by u.createdAt desc
        """)
    List<Object[]> findAllWithStats();
}
