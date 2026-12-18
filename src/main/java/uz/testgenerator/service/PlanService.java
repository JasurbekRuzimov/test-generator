package uz.testgenerator.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.testgenerator.domain.Plan;
import uz.testgenerator.domain.UserEntity;
import uz.testgenerator.repo.UserRepository;

/** Tarif tekshiruvlari: qaysi imkoniyat qaysi tarifda. */
@Service
public class PlanService {

    private final UserRepository userRepository;

    public PlanService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public boolean isPro(Long userId) {
        return userRepository.findById(userId).map(PlanService::isPro).orElse(false);
    }

    public static boolean isPro(UserEntity u) {
        return u.isAdmin() || u.getPlan() == Plan.PRO;
    }

    /** Onlayn imtihon faqat Pro tarifda. */
    public void requirePro(Long userId) {
        if (!isPro(userId)) {
            throw new ProRequiredException();
        }
    }

    public static class ProRequiredException extends RuntimeException {
        public ProRequiredException() {
            super("Bu imkoniyat faqat Pro tarifda mavjud.");
        }
    }
}
