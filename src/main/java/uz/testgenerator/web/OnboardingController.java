package uz.testgenerator.web;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import uz.testgenerator.security.AppUserPrincipal;
import uz.testgenerator.service.OnboardingService;

/** Tanishuv turi va yo'riqnomalar holatini saqlaydi (sahifadagi JS fetch orqali chaqiradi). */
@Controller
@RequestMapping("/onboarding")
public class OnboardingController {

    private final OnboardingService onboardingService;

    public OnboardingController(OnboardingService onboardingService) {
        this.onboardingService = onboardingService;
    }

    @PostMapping("/tour/done")
    @ResponseBody
    public ResponseEntity<Void> finishTour(@AuthenticationPrincipal AppUserPrincipal me) {
        onboardingService.finishTour(me.getId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/hints/{key}/dismiss")
    @ResponseBody
    public ResponseEntity<Void> dismissHint(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable String key) {
        onboardingService.dismissHint(me.getId(), key);
        return ResponseEntity.noContent().build();
    }

    /** "?" menyusidagi "Tanishuvni qayta boshlash". */
    @PostMapping("/restart")
    public String restart(@AuthenticationPrincipal AppUserPrincipal me) {
        onboardingService.restart(me.getId());
        return "redirect:/dashboard";
    }
}
