package uz.testgenerator.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Ochiq huquqiy sahifalar. Google OAuth "Branding" sozlamalarida shu manzillar ko'rsatilgan. */
@Controller
public class LegalController {

    private final String contactEmail;

    public LegalController(@Value("${app.contact.email}") String contactEmail) {
        this.contactEmail = contactEmail;
    }

    @GetMapping("/privacy")
    public String privacy(Model model) {
        model.addAttribute("contactEmail", contactEmail);
        return "legal/privacy";
    }

    @GetMapping("/terms")
    public String terms(Model model) {
        model.addAttribute("contactEmail", contactEmail);
        return "legal/terms";
    }
}
