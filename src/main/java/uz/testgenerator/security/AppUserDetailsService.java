package uz.testgenerator.security;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import uz.testgenerator.repo.UserRepository;

/** Login formasi: email yoki username bilan kirish mumkin. */
@Service
public class AppUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public AppUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String login) {
        String value = login == null ? "" : login.trim();
        return userRepository.findByUsernameIgnoreCase(value)
            .or(() -> userRepository.findByEmailIgnoreCase(value))
            .map(AppUserPrincipal::of)
            .orElseThrow(() -> new UsernameNotFoundException("User topilmadi"));
    }
}
