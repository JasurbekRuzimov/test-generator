package uz.testgenerator.ai;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import uz.testgenerator.domain.TestEntity;
import uz.testgenerator.repo.TestRepository;
import uz.testgenerator.security.AppUserPrincipal;

import java.io.IOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** "AI bilan yaratish" sahifalari: forma, qoralamani tekshirish va testga saqlash. */
@Controller
@RequestMapping("/ai")
public class AiController {

    private static final DateTimeFormatter DATE_TIME =
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());

    private final AiService aiService;
    private final TestRepository testRepository;

    public AiController(AiService aiService, TestRepository testRepository) {
        this.aiService = aiService;
        this.testRepository = testRepository;
    }

    @GetMapping
    public String form(@AuthenticationPrincipal AppUserPrincipal me, Model model) {
        if (!model.containsAttribute("form")) model.addAttribute("form", defaults());
        fillForm(me, model);
        return "ai/form";
    }

    @PostMapping("/generate")
    public String generate(@AuthenticationPrincipal AppUserPrincipal me,
                           @RequestParam(defaultValue = "TOPIC") AiSource source,
                           @RequestParam(required = false) String subject,
                           @RequestParam(required = false) String topic,
                           @RequestParam(required = false) String text,
                           @RequestParam(required = false) MultipartFile file,
                           @RequestParam(required = false) String pages,
                           @RequestParam(required = false) String grade,
                           @RequestParam(defaultValue = "10") int count,
                           @RequestParam(defaultValue = "MIXED") AiDifficulty difficulty,
                           @RequestParam(defaultValue = "UZ_LATN") AiLanguage language,
                           @RequestParam(defaultValue = "false") boolean deep,
                           Model model) throws IOException {
        try {
            var draft = aiService.generate(me.getId(), new AiService.GenerateCommand(
                source, subject, topic, text, file, pages, grade, count, difficulty, language, deep));
            return "redirect:/ai/drafts/" + draft.getId();
        } catch (AiGenerationException e) {
            Map<String, Object> form = new LinkedHashMap<>();
            form.put("source", source.name());
            form.put("subject", subject);
            form.put("topic", topic);
            form.put("text", text);
            form.put("pages", pages);
            form.put("grade", grade);
            form.put("count", count);
            form.put("difficulty", difficulty.name());
            form.put("language", language.name());
            form.put("deep", deep);
            model.addAttribute("form", form);
            model.addAttribute("errorMessage", e.getMessage());
            fillForm(me, model);
            return "ai/form";
        }
    }

    @GetMapping("/drafts/{id}")
    public String review(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id, Model model) {
        AiDraftEntity draft = aiService.draft(me.getId(), id);
        if (draft.getStatus() == AiDraftEntity.Status.SAVED && draft.getSavedTest() != null) {
            return "redirect:/tests";
        }
        model.addAttribute("pageTitle", "Savollarni tekshiring");
        model.addAttribute("pageSubtitle", "AI tuzgan savollarni ko'rib chiqing: tahrirlang, keraksizini olib tashlang, keyin saqlang.");
        model.addAttribute("draft", draft);
        model.addAttribute("questions", aiService.questions(draft));
        model.addAttribute("aiQuota", aiService.quota(me.getId()));
        model.addAttribute("tests", testRepository.findAllWithQuestionCount(me.getId()).stream().map(row -> Map.of(
            "id", (Long) row[0], "title", (String) row[1], "questionCount", (Long) row[3])).toList());
        model.addAttribute("defaultTitle", draft.getTitle() + (draft.getGrade() != null ? " · " + draft.getGrade() : ""));
        return "ai/review";
    }

    @PostMapping(value = "/drafts/{id}/more", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<?> more(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) {
        try {
            List<AiQuestion> added = aiService.more(me.getId(), id);
            return ResponseEntity.ok(Map.of("questions", added, "quota", aiService.quota(me.getId())));
        } catch (AiGenerationException e) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(Map.of("error", e.getMessage()));
        }
    }

    public record RegenerateBody(String text, String hint) {}

    @PostMapping(value = "/drafts/{id}/regenerate", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<?> regenerate(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id,
                                        @RequestBody RegenerateBody body) {
        try {
            return ResponseEntity.ok(Map.of("question", aiService.regenerate(me.getId(), id, body.text(), body.hint())));
        } catch (AiGenerationException e) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/drafts/{id}/save")
    public String save(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id,
                       @RequestParam String payload,
                       @RequestParam(defaultValue = "new") String mode,
                       @RequestParam(required = false) String title,
                       @RequestParam(required = false) Long testId,
                       @RequestParam(defaultValue = "pdf") String next,
                       RedirectAttributes ra) {
        try {
            List<AiQuestion> questions = aiService.parsePayload(payload);
            TestEntity test = aiService.save(me.getId(), id, questions, title, "append".equals(mode) ? testId : null);
            ra.addFlashAttribute("toastSuccess", questions.size() + " ta savol \"" + test.getTitle() + "\" testiga saqlandi.");
            return switch (next) {
                case "exam" -> "redirect:/exams?testId=" + test.getId();
                case "tests" -> "redirect:/tests";
                default -> "redirect:/generate?testId=" + test.getId();
            };
        } catch (AiGenerationException e) {
            ra.addFlashAttribute("toastError", e.getMessage());
            return "redirect:/ai/drafts/" + id;
        }
    }

    private void fillForm(AppUserPrincipal me, Model model) {
        model.addAttribute("pageTitle", "AI bilan savol yaratish");
        model.addAttribute("pageSubtitle", "Mavzu, matn yoki darslik bering. AI savollarni tayyorlaydi, siz tekshirib saqlaysiz.");
        model.addAttribute("aiQuota", aiService.quota(me.getId()));
        model.addAttribute("aiProps", aiService.properties());
        model.addAttribute("difficulties", AiDifficulty.values());
        model.addAttribute("languages", AiLanguage.values());
        model.addAttribute("recentDrafts", aiService.recentDrafts(me.getId()).stream().map(d -> Map.of(
            "id", d.getId(),
            "title", d.getTitle(),
            "saved", d.getStatus() == AiDraftEntity.Status.SAVED,
            "createdAt", DATE_TIME.format(d.getCreatedAt())
        )).toList());
    }

    private static Map<String, Object> defaults() {
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("source", "TOPIC");
        form.put("subject", null);
        form.put("topic", null);
        form.put("text", null);
        form.put("pages", null);
        form.put("grade", null);
        form.put("count", 10);
        form.put("difficulty", "MIXED");
        form.put("language", "UZ_LATN");
        form.put("deep", false);
        return form;
    }
}
