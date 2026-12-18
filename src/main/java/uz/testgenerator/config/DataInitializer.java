package uz.testgenerator.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uz.testgenerator.domain.AuthProvider;
import uz.testgenerator.domain.Role;
import uz.testgenerator.domain.UserEntity;
import uz.testgenerator.repo.TestRepository;
import uz.testgenerator.repo.UserRepository;

/**
 * Ishga tushganda admin akkauntini yaratadi (agar yo'q bo'lsa) va
 * userlar paydo bo'lishidan oldin import qilingan testlarni adminga biriktiradi.
 */
@Component
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final UserRepository userRepository;
    private final TestRepository testRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminUsername;
    private final String adminPassword;

    public DataInitializer(UserRepository userRepository,
                           TestRepository testRepository,
                           PasswordEncoder passwordEncoder,
                           @Value("${app.admin.username:admin}") String adminUsername,
                           @Value("${app.admin.password:admin123}") String adminPassword) {
        this.userRepository = userRepository;
        this.testRepository = testRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        UserEntity admin = userRepository.findByUsernameIgnoreCase(adminUsername).orElseGet(() -> {
            log.info("Admin akkaunti yaratildi: {}", adminUsername);
            return userRepository.save(new UserEntity(adminUsername, null, "Administrator",
                passwordEncoder.encode(adminPassword), Role.ADMIN, AuthProvider.LOCAL));
        });

        int moved = testRepository.assignOrphansTo(admin);
        if (moved > 0) {
            log.info("{} ta eski test '{}' akkauntiga biriktirildi", moved, adminUsername);
        }
    }
}
