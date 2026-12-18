package uz.testgenerator.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.testgenerator.domain.UserEntity;
import uz.testgenerator.repo.UserRepository;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Yangi foydalanuvchilar uchun yo'riqnomalar holati: tanishuv turi, sahifadagi maslahatlar
 * va "Boshlash ro'yxati". Hammasi bazada saqlanadi, shuning uchun boshqa qurilmadan
 * kirganda ham qayta chiqmaydi.
 */
@Service
public class OnboardingService {

    public static final String IMPORT_GUIDE = "import-guide";
    public static final String GENERATE_HINTS = "generate-hints";
    public static final String CHECKLIST = "checklist";
    public static final Set<String> HINT_KEYS = Set.of(IMPORT_GUIDE, GENERATE_HINTS, CHECKLIST);

    private final UserRepository userRepository;

    public OnboardingService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public OnboardingState state(Long userId) {
        return userRepository.findById(userId)
            .map(u -> new OnboardingState(u.isOnboardingTourDone(), parse(u.getDismissedHints()), u.isPdfDownloaded()))
            .orElse(OnboardingState.DONE);
    }

    @Transactional
    public void finishTour(Long userId) {
        user(userId).setOnboardingTourDone(true);
    }

    /** "?" menyusidan: tur va barcha yo'riqnomalar qaytadan ko'rsatiladi. */
    @Transactional
    public void restart(Long userId) {
        UserEntity u = user(userId);
        u.setOnboardingTourDone(false);
        u.setDismissedHints("");
    }

    @Transactional
    public void dismissHint(Long userId, String key) {
        if (!HINT_KEYS.contains(key)) {
            throw new NotFoundException("Noma'lum yo'riqnoma: " + key);
        }
        UserEntity u = user(userId);
        Set<String> keys = parse(u.getDismissedHints());
        if (keys.add(key)) {
            u.setDismissedHints(String.join(",", keys));
        }
    }

    @Transactional
    public void markPdfDownloaded(Long userId) {
        UserEntity u = user(userId);
        if (!u.isPdfDownloaded()) {
            u.setPdfDownloaded(true);
        }
    }

    private UserEntity user(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> new NotFoundException("Foydalanuvchi topilmadi"));
    }

    private static Set<String> parse(String csv) {
        if (csv == null || csv.isBlank()) return new LinkedHashSet<>();
        return Arrays.stream(csv.split(",")).map(String::trim).filter(s -> !s.isEmpty())
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Sahifalarda {@code ${onboarding}} sifatida ishlatiladi. */
    public record OnboardingState(boolean tourDone, Set<String> dismissedHints, boolean pdfDownloaded) {

        public static final OnboardingState DONE = new OnboardingState(true, HINT_KEYS, true);

        /** Shu yo'riqnoma hali ko'rsatilishi kerakmi. */
        public boolean show(String key) {
            return !dismissedHints.contains(key);
        }
    }
}
