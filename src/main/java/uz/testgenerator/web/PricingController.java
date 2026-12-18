package uz.testgenerator.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import uz.testgenerator.payment.PaymentService;
import uz.testgenerator.security.AppUserPrincipal;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/** Tariflar: joriy tarif, Pro'ga o'tish yo'llari va to'lovlar tarixi. */
@Controller
public class PricingController {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZoneId.systemDefault());

    private final PaymentService paymentService;
    private final String contactEmail;

    public PricingController(PaymentService paymentService, @Value("${app.contact.email}") String contactEmail) {
        this.paymentService = paymentService;
        this.contactEmail = contactEmail;
    }

    @GetMapping("/pricing")
    public String pricing(@AuthenticationPrincipal AppUserPrincipal me, Model model) {
        if (me == null) return "redirect:/#tariflar";
        model.addAttribute("pageTitle", "Tariflar");
        model.addAttribute("pageSubtitle", "Joriy tarifingiz va Pro'ga o'tish");
        model.addAttribute("gateways", paymentService.enabledGateways());
        model.addAttribute("contactEmail", contactEmail);
        model.addAttribute("payments", paymentService.history(me.getId()).stream().map(p -> Map.of(
            "date", DATE.format(p.getCreatedAt()),
            "provider", p.getProvider() == uz.testgenerator.domain.PaymentEntity.Provider.MANUAL ? "Administrator" : p.getProvider().name(),
            "months", p.getMonths() == 0 ? "Muddatsiz" : p.getMonths() + " oy",
            "status", p.getStatus().name()
        )).toList());
        return "pricing";
    }
}
