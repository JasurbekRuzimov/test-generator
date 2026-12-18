package uz.testgenerator.web;

import uz.testgenerator.ai.AiService;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import uz.testgenerator.security.AppUserPrincipal;
import uz.testgenerator.service.OnboardingService;
import uz.testgenerator.service.PlanService;
import uz.testgenerator.service.OnboardingService.OnboardingState;

import java.util.LinkedHashMap;
import java.util.Map;

/** Barcha sahifalarga kerak bo'ladigan qiymatlar: joriy user, menyu holati, Google yoqilganmi. */
@ControllerAdvice
public class GlobalModelAdvice {

    private final boolean googleEnabled;
    private final OnboardingService onboardingService;
    private final PlanService planService;
    private final AiService aiService;
    private final Map<String, String> helpLinks = new LinkedHashMap<>();

    public GlobalModelAdvice(ObjectProvider<ClientRegistrationRepository> clientRegistrations,
                             OnboardingService onboardingService,
                             PlanService planService,
                             AiService aiService,
                             @Value("${app.help.video-url:}") String videoUrl,
                             @Value("${app.help.telegram-url:}") String telegramUrl) {
        this.googleEnabled = clientRegistrations.getIfAvailable() != null;
        this.onboardingService = onboardingService;
        this.planService = planService;
        this.aiService = aiService;
        if (!videoUrl.isBlank()) helpLinks.put("video", videoUrl);
        if (!telegramUrl.isBlank()) helpLinks.put("telegram", telegramUrl);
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

    /** Yangi foydalanuvchi yo'riqnomalari holati. Tizimga kirmaganlar uchun hammasi "ko'rilgan". */
    @ModelAttribute("onboarding")
    public OnboardingState onboarding(Authentication authentication) {
        AppUserPrincipal me = me(authentication);
        return me != null ? onboardingService.state(me.getId()) : OnboardingState.DONE;
    }

    /** "?" menyusidagi video va Telegram havolalari: sozlanmagan bo'lsa ko'rsatilmaydi. */
    @ModelAttribute("helpLinks")
    public Map<String, String> helpLinks() {
        return helpLinks;
    }

    /** Joriy foydalanuvchi tarifi (sidebar, generatsiya sahifasi). */
    @ModelAttribute("planInfo")
    public PlanService.PlanInfo planInfo(Authentication authentication) {
        AppUserPrincipal me = me(authentication);
        return me != null ? planService.info(me.getId()) : null;
    }

    /** AI so'rovlar limiti (sidebar va AI sahifalari). */
    @ModelAttribute("aiQuota")
    public AiService.AiQuota aiQuota(Authentication authentication) {
        AppUserPrincipal me = me(authentication);
        return me != null ? aiService.quota(me.getId()) : null;
    }

    /** Tariflar kartalari uchun: Free limiti va Pro narxi. */
    @ModelAttribute("pricing")
    public Map<String, Object> pricing() {
        var ai = aiService.properties();
        return Map.of("freeLimit", planService.freeGenerationsPerMonth(), "proPrice", planService.proPriceText(),
            "aiFree", ai.freeRequestsPerMonth(), "aiFreeQuestions", ai.freeMaxQuestions(),
            "aiPro", ai.proRequestsPerMonth(), "aiProQuestions", ai.proMaxQuestions(),
            "aiDeep", ai.proDeepPerMonth(), "aiPdfPages", ai.maxPdfPages());
    }
}
