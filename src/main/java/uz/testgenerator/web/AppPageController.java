package uz.testgenerator.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import uz.testgenerator.repo.GenerationRepository;
import uz.testgenerator.repo.TestRepository;
import uz.testgenerator.security.AppUserPrincipal;
import uz.testgenerator.domain.SheetTemplate;
import uz.testgenerator.service.GenerationService;
import uz.testgenerator.service.SheetForm;
import uz.testgenerator.service.SheetOptions;
import uz.testgenerator.service.SheetSettingsService;
import uz.testgenerator.service.OnboardingService;
import uz.testgenerator.service.TemplateFileService;
import uz.testgenerator.service.TestImportService;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/** Tizimga kirgan foydalanuvchi sahifalari. Har kim faqat o'z testlari va generatsiyalarini ko'radi. */
@Controller
public class AppPageController {

    private static final DateTimeFormatter DATE_TIME =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private static final String IMPORT_SUBTITLE = "Word, Excel yoki TXT fayl yuklang";

    private final TestRepository testRepository;
    private final GenerationRepository generationRepository;
    private final TestImportService importService;
    private final GenerationService generationService;
    private final OnboardingService onboardingService;
    private final SheetSettingsService sheetSettingsService;

    public AppPageController(TestRepository testRepository,
                             GenerationRepository generationRepository,
                             TestImportService importService,
                             GenerationService generationService,
                             OnboardingService onboardingService,
                             SheetSettingsService sheetSettingsService) {
        this.sheetSettingsService = sheetSettingsService;
        this.testRepository = testRepository;
        this.generationRepository = generationRepository;
        this.importService = importService;
        this.generationService = generationService;
        this.onboardingService = onboardingService;
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal AppUserPrincipal me, Model model) {
        model.addAttribute("pageTitle", "Salom, " + me.getFirstName() + "!");
        model.addAttribute("pageSubtitle", "Bugun qanday test tayyorlaymiz?");

        model.addAttribute("stats", Map.of(
            "tests", testRepository.countByOwnerId(me.getId()),
            "generations", generationRepository.countByTestOwnerId(me.getId()),
            "variants", generationRepository.sumVariantsByOwnerId(me.getId())
        ));

        var recent = generationRepository.findTop10ByTestOwnerIdOrderByCreatedAtDesc(me.getId()).stream().map(g -> Map.of(
            "id", g.getId(),
            "testTitle", g.getTest().getTitle(),
            "variants", g.getVariantCount(),
            "status", g.getStatus(),
            "createdAt", DATE_TIME.format(g.getCreatedAt())
        )).toList();

        model.addAttribute("recentGenerations", recent);
        return "dashboard";
    }

    @GetMapping("/tests")
    public String tests(@AuthenticationPrincipal AppUserPrincipal me, Model model) {
        model.addAttribute("pageTitle", "Testlarim");
        model.addAttribute("pageSubtitle", "Siz import qilgan testlar");

        var list = testRepository.findAllWithQuestionCount(me.getId()).stream().map(row -> Map.of(
            "id", (Long) row[0],
            "title", (String) row[1],
            "createdAt", DATE_TIME.format((Instant) row[2]),
            "questionCount", (Long) row[3]
        )).toList();

        model.addAttribute("tests", list);
        return "tests";
    }

    @ModelAttribute("templateSamples")
    public java.util.List<TemplateFileService.Sample> templateSamples() {
        return TemplateFileService.SAMPLES;
    }

    @GetMapping("/tests/import")
    public String importTest(Model model) {
        model.addAttribute("pageTitle", "Test import qilish");
        model.addAttribute("pageSubtitle", IMPORT_SUBTITLE);
        return "import-test";
    }

    @PostMapping("/tests/import")
    public String doImport(@AuthenticationPrincipal AppUserPrincipal me,
                           @RequestParam("title") String title,
                           @RequestParam("file") MultipartFile file,
                           Model model,
                           RedirectAttributes ra) throws IOException {

        model.addAttribute("pageTitle", "Test import qilish");
        model.addAttribute("pageSubtitle", IMPORT_SUBTITLE);
        model.addAttribute("title", title);

        if (file == null || file.isEmpty()) {
            model.addAttribute("errorMessage", "Fayl tanlanmadi.");
            return "import-test";
        }

        var preview = importService.preview(file);
        model.addAttribute("preview", preview);

        if (!preview.errors().isEmpty()) {
            model.addAttribute("errorMessage", "Faylda xatolar bor. Pastdagi ro'yxatni tekshiring.");
            return "import-test";
        }

        var saved = importService.importAndSave(title, file, me.getId());
        ra.addFlashAttribute("toastSuccess", "\"" + saved.getTitle() + "\" testi saqlandi.");
        return "redirect:/tests";
    }

    @GetMapping("/generate")
    public String generate(@AuthenticationPrincipal AppUserPrincipal me,
                           @RequestParam(value = "testId", required = false) Long selectedTestId,
                           Model model) {
        model.addAttribute("pageTitle", "PDF generatsiya");
        model.addAttribute("pageSubtitle", "Test tanlang va variantlar yarating");

        var tests = testRepository.findAllWithQuestionCount(me.getId()).stream().map(row -> Map.of(
            "id", (Long) row[0],
            "title", (String) row[1],
            "questionCount", (Long) row[3]
        )).toList();

        model.addAttribute("tests", tests);
        model.addAttribute("selectedTestId", selectedTestId);
        addSheetModel(me, model);
        return "generate";
    }

    @PostMapping("/generate")
    public String doGenerate(@AuthenticationPrincipal AppUserPrincipal me,
                             @RequestParam("testId") Long testId,
                             @RequestParam("questionCount") int questionCount,
                             @RequestParam("variantCount") int variantCount,
                             @RequestParam(value = "shuffleQuestions", defaultValue = "false") boolean shuffleQuestions,
                             @RequestParam(value = "shuffleOptions", defaultValue = "false") boolean shuffleOptions,
                             @RequestParam(value = "seed", required = false) String seed,
                             @ModelAttribute("sheet") SheetForm sheetForm,
                             RedirectAttributes ra) throws IOException {

        Long parsedSeed = null;
        if (seed != null && !seed.isBlank()) {
            try {
                parsedSeed = Long.parseLong(seed.trim());
            } catch (NumberFormatException ignored) {
                // Noto'g'ri seed: tasodifiy seed ishlatiladi
            }
        }

        uz.testgenerator.domain.GenerationEntity gen;
        try {
            SheetOptions sheet = sheetSettingsService.toOptions(me.getId(), sheetForm, false);
            gen = generationService.generate(me.getId(), testId, questionCount, variantCount,
                shuffleQuestions, shuffleOptions, parsedSeed, sheet);
            if (sheetForm.isRemember()) sheetSettingsService.save(me.getId(), sheet);
        } catch (uz.testgenerator.service.PlanService.GenerationLimitException
                 | SheetSettingsService.TemplateLockedException ex) {
            ra.addFlashAttribute("toastError", ex.getMessage());
            return "redirect:/generate";
        }
        ra.addFlashAttribute("toastSuccess", "Generatsiya tayyor: " + gen.getVariantCount() + " ta variant.");
        return "redirect:/generations/" + gen.getId();
    }

    private void addSheetModel(AppUserPrincipal me, Model model) {
        var saved = sheetSettingsService.load(me.getId());
        model.addAttribute("sheet", SheetForm.from(saved));
        model.addAttribute("sheetHasLogo", saved.hasLogo());
        model.addAttribute("sheetTemplates", SheetTemplate.values());
        model.addAttribute("optionLayouts", SheetTemplate.OptionLayout.values());
        model.addAttribute("fontSizes", SheetOptions.FONT_SIZES);
        model.addAttribute("accentColors", SheetOptions.ACCENT_COLORS);
    }

    @GetMapping("/generations/{id}")
    public String generationDetails(@AuthenticationPrincipal AppUserPrincipal me,
                                    @PathVariable("id") Long id, Model model) {
        var gen = generationService.getGeneration(id, me.getId());
        var variants = generationService.getVariants(id, me.getId()).stream().map(v -> Map.of(
            "id", v.getId(),
            "no", v.getVariantNo(),
            "answerKey", v.getAnswerKeyText()
        )).toList();

        model.addAttribute("pageTitle", "Generatsiya #" + id);
        model.addAttribute("pageSubtitle", gen.getTest().getTitle());
        model.addAttribute("gen", gen);
        model.addAttribute("createdAt", DATE_TIME.format(gen.getCreatedAt()));
        model.addAttribute("templateTitle", gen.getTemplate() == null ? "Klassik (eski)" : gen.getTemplate().getTitle());
        model.addAttribute("variants", variants);
        return "generation-details";
    }

    @GetMapping("/generations/{genId}/download/{variantNo}")
    public ResponseEntity<byte[]> downloadVariantPdf(@AuthenticationPrincipal AppUserPrincipal me,
                                                     @PathVariable Long genId,
                                                     @PathVariable int variantNo) {
        byte[] pdf = generationService.loadVariantPdf(genId, variantNo, me.getId());
        onboardingService.markPdfDownloaded(me.getId());

        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"generation-" + genId + "-variant-" + variantNo + ".pdf\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf);
    }
}
