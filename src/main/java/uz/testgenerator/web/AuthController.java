package uz.testgenerator.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import uz.testgenerator.security.AppUserPrincipal;
import uz.testgenerator.service.UserService;

@Controller
public class AuthController {

    private final UserService userService;
    private final SecurityContextRepository securityContextRepository;

    public AuthController(UserService userService, SecurityContextRepository securityContextRepository) {
        this.userService = userService;
        this.securityContextRepository = securityContextRepository;
    }

    @GetMapping("/login")
    public String login(@AuthenticationPrincipal AppUserPrincipal me) {
        return me != null ? "redirect:/dashboard" : "auth/login";
    }

    @GetMapping("/register")
    public String registerForm(@AuthenticationPrincipal AppUserPrincipal me, @ModelAttribute("form") RegisterForm form) {
        return me != null ? "redirect:/dashboard" : "auth/register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterForm form,
                           BindingResult binding,
                           HttpServletRequest request,
                           HttpServletResponse response) {

        if (!binding.hasFieldErrors("email") && userService.emailTaken(form.getEmail())) {
            binding.rejectValue("email", "taken", "Bu email bilan akkaunt allaqachon bor. Kirish sahifasidan foydalaning.");
        }
        if (binding.hasErrors()) {
            form.setPassword(null);
            return "auth/register";
        }

        var user = userService.register(form.getFullName(), form.getEmail(), form.getPassword());

        // Ro'yxatdan o'tgan userni darhol tizimga kiritamiz.
        AppUserPrincipal principal = AppUserPrincipal.of(user);
        var auth = UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);

        return "redirect:/dashboard?welcome=true";
    }
}
