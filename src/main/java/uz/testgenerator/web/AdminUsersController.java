package uz.testgenerator.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import uz.testgenerator.domain.UserEntity;
import uz.testgenerator.repo.UserRepository;
import uz.testgenerator.payment.PaymentService;
import uz.testgenerator.service.PlanService;
import uz.testgenerator.service.UserService;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Map;

/** Faqat admin uchun: ro'yxatdan o'tgan foydalanuvchilar. */
@Controller
@RequestMapping("/admin/users")
public class AdminUsersController {

    private static final DateTimeFormatter DATE =
        DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault());

    private final UserRepository userRepository;
    private final UserService userService;
    private final PaymentService paymentService;
    private final PlanService planService;

    public AdminUsersController(UserRepository userRepository, UserService userService,
                                PaymentService paymentService, PlanService planService) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.paymentService = paymentService;
        this.planService = planService;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("pageTitle", "Foydalanuvchilar");
        model.addAttribute("pageSubtitle", "Ro'yxatdan o'tgan foydalanuvchilar");

        Instant dayAgo = Instant.now().minus(1, ChronoUnit.DAYS);
        long totalTests = 0;
        long totalGenerations = 0;
        long newToday = 0;
        long proUsers = 0;

        var rows = new java.util.ArrayList<Map<String, Object>>();
        for (Object[] row : userRepository.findAllWithStats()) {
            UserEntity u = (UserEntity) row[0];
            long tests = (Long) row[1];
            long generations = (Long) row[2];
            totalTests += tests;
            totalGenerations += generations;
            if (u.getCreatedAt().isAfter(dayAgo)) newToday++;
            boolean pro = PlanService.isPro(u);
            if (pro && !u.isAdmin()) proUsers++;

            var row0 = new java.util.HashMap<String, Object>();
            row0.put("pro", pro);
            row0.put("proUntil", pro && !u.isAdmin() && u.getProUntil() != null ? DATE.format(u.getProUntil()) : null);
            row0.putAll(Map.of(
                "id", u.getId(),
                "fullName", u.getFullName(),
                "login", u.getEmail() != null ? u.getEmail() : u.getUsername(),
                "provider", u.getProvider().name(),
                "admin", u.isAdmin(),
                "enabled", u.isEnabled(),
                "tests", tests,
                "generations", generations,
                "createdAt", DATE.format(u.getCreatedAt())
            ));
            rows.add(row0);
        }

        model.addAttribute("users", rows);
        model.addAttribute("stats", Map.of(
            "users", rows.size(),
            "pro", proUsers,
            "newToday", newToday,
            "tests", totalTests,
            "generations", totalGenerations
        ));
        return "admin/users";
    }

    @PostMapping("/{id}/block")
    public String block(@PathVariable Long id, RedirectAttributes ra) {
        userService.setEnabled(id, false);
        ra.addFlashAttribute("toastSuccess", "Foydalanuvchi bloklandi.");
        return "redirect:/admin/users";
    }

    @PostMapping("/{id}/unblock")
    public String unblock(@PathVariable Long id, RedirectAttributes ra) {
        userService.setEnabled(id, true);
        ra.addFlashAttribute("toastSuccess", "Foydalanuvchi qayta faollashtirildi.");
        return "redirect:/admin/users";
    }

    /** Pro berish yoki uzaytirish (to'lov tizimi ulanguncha qo'lda). {@code months = 0}: muddatsiz. */
    @PostMapping("/{id}/pro")
    public String grantPro(@PathVariable Long id, @org.springframework.web.bind.annotation.RequestParam int months,
                           RedirectAttributes ra) {
        paymentService.grantManually(id, months, "Administrator tomonidan berildi");
        ra.addFlashAttribute("toastSuccess", months > 0 ? "Pro " + months + " oyga berildi." : "Muddatsiz Pro berildi.");
        return "redirect:/admin/users";
    }

    @PostMapping("/{id}/pro/revoke")
    public String revokePro(@PathVariable Long id, RedirectAttributes ra) {
        planService.revokePro(id);
        ra.addFlashAttribute("toastSuccess", "Pro tarif o'chirildi, foydalanuvchi Free'ga o'tdi.");
        return "redirect:/admin/users";
    }
}
