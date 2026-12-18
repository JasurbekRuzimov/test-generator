package uz.testgenerator.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.testgenerator.domain.AuthProvider;
import uz.testgenerator.domain.Role;
import uz.testgenerator.domain.UserEntity;
import uz.testgenerator.repo.UserRepository;

import java.util.Locale;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    public boolean emailTaken(String email) {
        String e = normalizeEmail(email);
        return userRepository.existsByEmailIgnoreCase(e) || userRepository.existsByUsernameIgnoreCase(e);
    }

    /** Email va parol bilan ro'yxatdan o'tish. Username sifatida email ishlatiladi. */
    @Transactional
    public UserEntity register(String fullName, String email, String rawPassword) {
        String e = normalizeEmail(email);
        if (emailTaken(e)) {
            throw new IllegalArgumentException("Bu email bilan akkaunt allaqachon bor.");
        }
        UserEntity user = new UserEntity(e, e, fullName.trim(), passwordEncoder.encode(rawPassword), Role.USER, AuthProvider.LOCAL);
        return userRepository.save(user);
    }

    @Transactional
    public UserEntity findOrCreateGoogleUser(String sub, String email, String fullName) {
        var bySub = userRepository.findByGoogleSub(sub);
        if (bySub.isPresent()) {
            return bySub.get();
        }

        String e = normalizeEmail(email);
        var byEmail = userRepository.findByEmailIgnoreCase(e);
        if (byEmail.isPresent()) {
            // Shu email bilan oldin ro'yxatdan o'tgan: Google'ni o'sha akkauntga ulaymiz.
            UserEntity existing = byEmail.get();
            existing.setGoogleSub(sub);
            return existing;
        }

        String name = (fullName == null || fullName.isBlank()) ? e.substring(0, e.indexOf('@')) : fullName.trim();
        UserEntity user = new UserEntity(e, e, name, null, Role.USER, AuthProvider.GOOGLE);
        user.setGoogleSub(sub);
        return userRepository.save(user);
    }

    @Transactional
    public void setEnabled(Long userId, boolean enabled) {
        UserEntity user = userRepository.findById(userId)
            .orElseThrow(() -> new NotFoundException("Foydalanuvchi topilmadi"));
        if (user.isAdmin()) {
            throw new IllegalArgumentException("Adminni bloklab bo'lmaydi.");
        }
        user.setEnabled(enabled);
    }
}
