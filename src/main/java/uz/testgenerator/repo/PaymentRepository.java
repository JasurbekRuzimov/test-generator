package uz.testgenerator.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import uz.testgenerator.domain.PaymentEntity;

import java.util.List;

public interface PaymentRepository extends JpaRepository<PaymentEntity, Long> {

    List<PaymentEntity> findByUserIdOrderByCreatedAtDesc(Long userId);
}
