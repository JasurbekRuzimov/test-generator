package uz.testgenerator.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.testgenerator.domain.Plan;
import uz.testgenerator.domain.UserEntity;
import uz.testgenerator.repo.GenerationRepository;
import uz.testgenerator.repo.UserRepository;

import java.time.*;
import java.time.format.DateTimeFormatter;

/**
 * Tariflar: Free (oyiga {@code app.plans.free-generations-per-month} ta generatsiya) va
 * Pro (cheksiz generatsiya, onlayn imtihon). Pro muddati {@code users.pro_until} da,
 * null bo'lsa muddatsiz. Admin har doim Pro.
 */
@Service
public class PlanService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final UserRepository userRepository;
    private final GenerationRepository generationRepository;
    private final int freeGenerationsPerMonth;
    private final long proPriceUzs;
    private final ZoneId zone = ZoneId.systemDefault();

    public PlanService(UserRepository userRepository,
                       GenerationRepository generationRepository,
                       @Value("${app.plans.free-generations-per-month:15}") int freeGenerationsPerMonth,
                       @Value("${app.plans.pro-price-uzs:49000}") long proPriceUzs) {
        this.userRepository = userRepository;
        this.generationRepository = generationRepository;
        this.freeGenerationsPerMonth = freeGenerationsPerMonth;
        this.proPriceUzs = proPriceUzs;
    }

    public int freeGenerationsPerMonth() { return freeGenerationsPerMonth; }
    public long proPriceUzs() { return proPriceUzs; }

    /** "49 000" ko'rinishida. */
    public String proPriceText() {
        return String.format("%,d", proPriceUzs).replace(',', ' ');
    }

    @Transactional(readOnly = true)
    public boolean isPro(Long userId) {
        return userRepository.findById(userId).map(PlanService::isPro).orElse(false);
    }

    public static boolean isPro(UserEntity u) {
        if (u.isAdmin()) return true;
        return u.getPlan() == Plan.PRO && (u.getProUntil() == null || u.getProUntil().isAfter(Instant.now()));
    }

    /** Onlayn imtihon faqat Pro tarifda. */
    public void requirePro(Long userId) {
        if (!isPro(userId)) throw new ProRequiredException();
    }

    public Instant startOfMonth() {
        return LocalDate.now(zone).withDayOfMonth(1).atStartOfDay(zone).toInstant();
    }

    public record PlanInfo(boolean pro, String proUntil, long used, int limit, long remaining) {
        public boolean limitReached() { return !pro && remaining <= 0; }
        public int usedPercent() { return pro || limit == 0 ? 0 : (int) Math.min(100, used * 100 / limit); }
    }

    @Transactional(readOnly = true)
    public PlanInfo info(Long userId) {
        UserEntity u = userRepository.findById(userId).orElseThrow(() -> new NotFoundException("Foydalanuvchi topilmadi"));
        boolean pro = isPro(u);
        long used = generationRepository.countByTestOwnerIdAndCreatedAtGreaterThanEqual(userId, startOfMonth());
        String until = pro && !u.isAdmin() && u.getProUntil() != null ? DATE.format(u.getProUntil().atZone(zone)) : null;
        return new PlanInfo(pro, until, used, freeGenerationsPerMonth, Math.max(0, freeGenerationsPerMonth - used));
    }

    /** Free tarifda oylik limit tugagan bo'lsa, generatsiyaga ruxsat bermaydi. */
    public void checkGenerationAllowed(Long userId) {
        PlanInfo info = info(userId);
        if (info.limitReached()) throw new GenerationLimitException(info.limit());
    }

    /**
     * Pro beradi yoki uzaytiradi. {@code months <= 0}: muddatsiz.
     * Amaldagi Pro tugamagan bo'lsa, muddat uning oxiridan qo'shiladi.
     */
    @Transactional
    public void grantPro(Long userId, int months) {
        UserEntity u = userRepository.findById(userId).orElseThrow(() -> new NotFoundException("Foydalanuvchi topilmadi"));
        if (months <= 0) {
            u.setProUntil(null);
        } else {
            Instant now = Instant.now();
            Instant base = (u.getPlan() == Plan.PRO && u.getProUntil() != null && u.getProUntil().isAfter(now))
                ? u.getProUntil() : now;
            u.setProUntil(base.atZone(zone).plusMonths(months).toInstant());
        }
        u.setPlan(Plan.PRO);
    }

    @Transactional
    public void revokePro(Long userId) {
        UserEntity u = userRepository.findById(userId).orElseThrow(() -> new NotFoundException("Foydalanuvchi topilmadi"));
        u.setPlan(Plan.FREE);
        u.setProUntil(null);
    }

    public static class ProRequiredException extends RuntimeException {
        public ProRequiredException() {
            super("Bu imkoniyat faqat Pro tarifda mavjud.");
        }
    }

    public static class GenerationLimitException extends RuntimeException {
        public GenerationLimitException(int limit) {
            super("Free tarifda oyiga " + limit + " ta generatsiya mumkin. Bu oylik limit tugadi: Pro tarifga o'ting yoki keyingi oyni kuting.");
        }
    }
}
