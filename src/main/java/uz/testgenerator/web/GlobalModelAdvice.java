package uz.testgenerator.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import uz.testgenerator.security.AppUserPrincipal;

/** Barcha sahifalarga kerak bo'ladigan qiymatlar: joriy user, menyu holati, Google yoqilganmi. */
@ControllerAdvice
public class GlobalModelAdvice {

    private final boolean googleEnabled;

    public GlobalModelAdvice(ObjectProvider<ClientRegistrationRepository> clientRegistrations) {
        this.googleEnabled = clientRegistrations.getIfAvailable() != null;
    }

    @ModelAttribute("me")
    public AppUserPrincipal me(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof AppUserPrincipal p ? p : null;
    }

    @ModelAttribute("currentPath")
    public String currentPath(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    @ModelAttribute("googleEnabled")
    public boolean googleEnabled() {
        return googleEnabled;
    }
}
