package uz.testgenerator.web;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import uz.testgenerator.domain.ExamEntity;
import uz.testgenerator.repo.TestRepository;
import uz.testgenerator.security.AppUserPrincipal;
import uz.testgenerator.service.ExamExportService;
import uz.testgenerator.service.ExamService;
import uz.testgenerator.service.PlanService;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/** O'qituvchi: onlayn imtihon ochish, jonli kuzatish va natijalar (faqat Pro). */
@Controller
@RequestMapping("/exams")
public class ExamController {

    private static final ZoneId ZONE = ZoneId.systemDefault();
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZONE);

    private final ExamService examService;
    private final ExamExportService exportService;
    private final PlanService planService;
    private final TestRepository testRepository;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    public ExamController(ExamService examService, ExamExportService exportService,
                          PlanService planService, TestRepository testRepository,
                          com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.examService = examService;
        this.exportService = exportService;
        this.planService = planService;
        this.testRepository = testRepository;
    }

    @GetMapping
    public String list(@AuthenticationPrincipal AppUserPrincipal me,
                       @RequestParam(value = "testId", required = false) Long selectedTestId,
                       Model model) {
        model.addAttribute("selectedTestId", selectedTestId);
        model.addAttribute("pageTitle", "Onlayn imtihon");
        model.addAttribute("pageSubtitle", "Talabalar kod va ism bilan qo'shiladi, natijalar jonli chiqadi");
        boolean pro = planService.isPro(me.getId());
        model.addAttribute("pro", pro);
        model.addAttribute("maxViolations", examService.defaultMaxViolations());
        model.addAttribute("maxParticipants", examService.maxParticipants());
        if (!pro) return "exams/list";

        model.addAttribute("tests", testRepository.findAllWithQuestionCount(me.getId()).stream().map(row -> Map.of(
            "id", (Long) row[0], "title", (String) row[1], "questionCount", (Long) row[3])).toList());

        var exams = examService.listForOwner(me.getId());
        var counts = examService.participantCounts(exams);
        model.addAttribute("exams", exams.stream().map(e -> Map.of(
            "id", e.getId(),
            "title", e.getTitle(),
            "testTitle", e.getTest().getTitle(),
            "code", e.getCode(),
            "status", e.getStatus().name(),
            "participants", counts.getOrDefault(e.getId(), 0L),
            "createdAt", DATE_TIME.format(e.getCreatedAt())
        )).toList());
        return "exams/list";
    }

    @PostMapping
    public String create(@AuthenticationPrincipal AppUserPrincipal me,
                         @RequestParam Long testId,
                         @RequestParam(required = false) String title,
                         @RequestParam(defaultValue = "20") int questionCount,
                         @RequestParam(defaultValue = "30") int durationMinutes,
                         @RequestParam(defaultValue = "false") boolean shuffleQuestions,
                         @RequestParam(defaultValue = "false") boolean shuffleOptions) {
        ExamEntity exam = examService.create(me.getId(), testId, title, questionCount, durationMinutes,
            shuffleQuestions, shuffleOptions);
        return "redirect:/exams/" + exam.getId();
    }

    @GetMapping("/{id}")
    public String live(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id, Model model) {
        planService.requirePro(me.getId());
        ExamEntity exam = examService.get(id, me.getId());
        model.addAttribute("pageTitle", exam.getTitle());
        model.addAttribute("pageSubtitle", exam.getTest().getTitle() + " · " + exam.getQuestionCount()
            + " ta savol · " + exam.getDurationMinutes() + " daqiqa");
        model.addAttribute("exam", exam);
        var view = examService.live(id, me.getId(), ZONE);
        model.addAttribute("view", view);
        try {
            model.addAttribute("viewJson", objectMapper.writeValueAsString(view));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        model.addAttribute("joinUrl", ServletUriComponentsBuilder.fromCurrentContextPath().path("/join").toUriString());
        return "exams/live";
    }

    @GetMapping(value = "/{id}/live", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ExamService.LiveView liveJson(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) {
        planService.requirePro(me.getId());
        return examService.live(id, me.getId(), ZONE);
    }

    @PostMapping("/{id}/start")
    public String start(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id, RedirectAttributes ra) {
        planService.requirePro(me.getId());
        examService.start(id, me.getId());
        ra.addFlashAttribute("toastSuccess", "Imtihon boshlandi. Talabalar ekranida savollar chiqdi.");
        return "redirect:/exams/" + id;
    }

    @PostMapping("/{id}/finish")
    public String finish(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id, RedirectAttributes ra) {
        planService.requirePro(me.getId());
        examService.finish(id, me.getId());
        ra.addFlashAttribute("toastSuccess", "Imtihon yakunlandi. Natijalar saqlandi.");
        return "redirect:/exams/" + id;
    }

    @GetMapping("/{id}/results.xlsx")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) {
        planService.requirePro(me.getId());
        ExamEntity exam = examService.get(id, me.getId());
        byte[] body = exportService.export(exam, examService.live(id, me.getId(), ZONE));
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename("imtihon-" + id + "-natijalar.xlsx").build().toString())
            .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
            .body(body);
    }
}
