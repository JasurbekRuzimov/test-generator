package uz.testgenerator.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Ochiq bosh sahifa: qidiruvdan kelgan foydalanuvchi shu yerga tushadi. */
@Controller
public class LandingController {

    private final String contactEmail;

    public LandingController(@Value("${app.contact.email}") String contactEmail) {
        this.contactEmail = contactEmail;
    }

    @GetMapping("/")
    public String landing(Model model) {
        model.addAttribute("contactEmail", contactEmail);
        return "landing";
    }
}
