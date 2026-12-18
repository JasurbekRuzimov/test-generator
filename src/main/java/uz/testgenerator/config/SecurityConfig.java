package uz.testgenerator.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import uz.testgenerator.security.GoogleOidcUserService;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            ObjectProvider<ClientRegistrationRepository> clientRegistrations,
                                            GoogleOidcUserService googleOidcUserService,
                                            SecurityContextRepository securityContextRepository) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    "/", "/login", "/register", "/privacy", "/terms", "/pricing", "/error", "/join", "/play/**",
                    "/css/**", "/js/**", "/img/**", "/files/**", "/favicon.ico"
                ).permitAll()
                .requestMatchers("/h2-console/**").hasRole("ADMIN")
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated()
            )
            .securityContext(ctx -> ctx.securityContextRepository(securityContextRepository))
            .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
            .csrf(csrf -> csrf.ignoringRequestMatchers("/h2-console/**"))
            .formLogin(form -> form
                .loginPage("/login")
                .loginProcessingUrl("/login")
                .defaultSuccessUrl("/dashboard", true)
                .failureHandler(loginFailureHandler())
                .permitAll()
            )
            .logout(logout -> logout
                .logoutUrl("/logout")
                .logoutSuccessUrl("/login?logout=true")
                .permitAll()
            );

        // Google orqali kirish faqat Client ID/Secret berilganda yoqiladi (README'ga qarang).
        if (clientRegistrations.getIfAvailable() != null) {
            http.oauth2Login(oauth -> oauth
                .loginPage("/login")
                .userInfoEndpoint(userInfo -> userInfo.oidcUserService(googleOidcUserService))
                .defaultSuccessUrl("/dashboard", true)
                .failureHandler(loginFailureHandler())
            );
        }

        return http.build();
    }

    private AuthenticationFailureHandler loginFailureHandler() {
        return (request, response, ex) -> {
            boolean blocked = ex instanceof DisabledException
                || (ex instanceof OAuth2AuthenticationException oauth
                    && GoogleOidcUserService.ACCOUNT_DISABLED.equals(oauth.getError().getErrorCode()));
            String target = blocked ? "/login?blocked=true"
                : ex instanceof OAuth2AuthenticationException ? "/login?google_error=true"
                : "/login?error=true";
            response.sendRedirect(request.getContextPath() + target);
        };
    }

    /** Ro'yxatdan o'tgandan keyin userni avtomatik tizimga kiritish uchun ham ishlatiladi. */
    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
