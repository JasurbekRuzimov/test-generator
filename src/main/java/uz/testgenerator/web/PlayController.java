package uz.testgenerator.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import uz.testgenerator.domain.ExamEventType;
import uz.testgenerator.service.ExamService;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** Talaba tomoni: login yo'q, faqat kod va ism. Sessiya token orqali (URL'da). */
@Controller
public class PlayController {

    /** Kodni taxmin qilishning oldini olish: bir IP'dan 10 daqiqada ko'pi bilan 30 ta xato urinish. */
    private static final int MAX_FAILED = 30;
    private static final Duration WINDOW = Duration.ofMinutes(10);
    private final ConcurrentHashMap<String, Deque<Instant>> failures = new ConcurrentHashMap<>();

    private final ExamService examService;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    public PlayController(ExamService examService, com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        this.examService = examService;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/join")
    public String joinForm(@RequestParam(required = false) String code, Model model) {
        model.addAttribute("code", code);
        return "play/join";
    }

    @PostMapping("/join")
    public String join(@RequestParam String code, @RequestParam String name, Model model, HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        if (tooManyFailures(ip)) {
            model.addAttribute("error", "Juda ko'p noto'g'ri urinish. Bir necha daqiqadan keyin qayta urining.");
        } else {
            try {
                return "redirect:/play/" + examService.join(code, name).getToken();
            } catch (ExamService.JoinException ex) {
                failures.computeIfAbsent(ip, k -> new ArrayDeque<>()).addLast(Instant.now());
                model.addAttribute("error", ex.getMessage());
            }
        }
        model.addAttribute("code", code);
        model.addAttribute("name", name);
        return "play/join";
    }

    private boolean tooManyFailures(String ip) {
        Deque<Instant> q = failures.get(ip);
        if (q == null) return false;
        synchronized (q) {
            Instant limit = Instant.now().minus(WINDOW);
            while (!q.isEmpty() && q.peekFirst().isBefore(limit)) q.pollFirst();
            return q.size() >= MAX_FAILED;
        }
    }

    @GetMapping("/play/{token}")
    public String play(@PathVariable String token, Model model) throws com.fasterxml.jackson.core.JsonProcessingException {
        var state = examService.state(token);
        model.addAttribute("token", token);
        model.addAttribute("state", state);
        model.addAttribute("stateJson", objectMapper.writeValueAsString(state));
        return "play/play";
    }

    @GetMapping("/play/{token}/state")
    @ResponseBody
    public ExamService.StudentState state(@PathVariable String token) {
        return examService.state(token);
    }

    @GetMapping("/play/{token}/questions")
    @ResponseBody
    public List<ExamService.StudentQuestion> questions(@PathVariable String token) {
        return examService.questions(token);
    }

    @PostMapping("/play/{token}/answer")
    @ResponseBody
    public ExamService.StudentState answer(@PathVariable String token, @RequestParam long questionId, @RequestParam int option) {
        return examService.answer(token, questionId, option);
    }

    @PostMapping("/play/{token}/event")
    @ResponseBody
    public ResponseEntity<ExamService.StudentState> event(@PathVariable String token, @RequestParam String type) {
        ExamEventType t;
        try {
            t = ExamEventType.valueOf(type);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        return ResponseEntity.ok(examService.event(token, t));
    }

    @PostMapping("/play/{token}/submit")
    @ResponseBody
    public ExamService.StudentState submit(@PathVariable String token) {
        return examService.submit(token);
    }
}
