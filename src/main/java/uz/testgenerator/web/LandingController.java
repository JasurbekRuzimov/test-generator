package uz.testgenerator.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Ochiq bosh sahifa: qidiruvdan kelgan foydalanuvchi shu yerga tushadi. */
@Controller
public class LandingController {

    @GetMapping("/")
    public String landing() {
        return "landing";
    }
}
