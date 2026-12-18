package uz.testgenerator.web;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import uz.testgenerator.domain.SheetTemplate;
import uz.testgenerator.security.AppUserPrincipal;
import uz.testgenerator.service.*;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/** Varaq shablonlari: jonli ko'rinish, shablon rasmlari, logo va qo'shimcha yuklab olishlar. */
@RestController
public class SheetController {

    private final SheetSettingsService sheetSettingsService;
    private final SheetPreviewService previewService;
    private final GenerationService generationService;
    private final OnboardingService onboardingService;

    public SheetController(SheetSettingsService sheetSettingsService,
                           SheetPreviewService previewService,
                           GenerationService generationService,
                           OnboardingService onboardingService) {
        this.sheetSettingsService = sheetSettingsService;
        this.previewService = previewService;
        this.generationService = generationService;
        this.onboardingService = onboardingService;
    }

    /** Generate formasidagi joriy sozlamalar bilan 1-variantning tanlangan sahifasi (PNG, base64). */
    @PostMapping("/generate/preview")
    public ResponseEntity<Map<String, Object>> preview(@AuthenticationPrincipal AppUserPrincipal me,
                                                       @RequestParam("testId") Long testId,
                                                       @RequestParam(value = "questionCount", defaultValue = "20") int questionCount,
                                                       @RequestParam(value = "variantCount", defaultValue = "4") int variantCount,
                                                       @RequestParam(value = "shuffleOptions", defaultValue = "false") boolean shuffleOptions,
                                                       @RequestParam(value = "page", defaultValue = "0") int page,
                                                       @ModelAttribute("sheet") SheetForm sheetForm) {
        Map<String, Object> body = new LinkedHashMap<>();
        try {
            SheetOptions options = sheetSettingsService.toOptions(me.getId(), sheetForm, true);
            var render = generationService.previewVariant(me.getId(), testId, questionCount, variantCount,
                shuffleOptions, options);
            var preview = previewService.preview(render, page, 130);
            body.put("image", preview.dataUrl());
            body.put("page", preview.page());
            body.put("pageCount", preview.pageCount());
            body.put("labels", preview.labels());
            return ResponseEntity.ok(body);
        } catch (IllegalArgumentException | NotFoundException e) {
            body.put("error", e.getMessage());
            return ResponseEntity.badRequest().body(body);
        }
    }

    @GetMapping(value = "/generate/thumbnail/{template}", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> thumbnail(@PathVariable("template") String template) {
        SheetTemplate t;
        try {
            t = SheetTemplate.valueOf(template.toUpperCase());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
            .cacheControl(CacheControl.maxAge(Duration.ofDays(1)))
            .body(previewService.thumbnail(t));
    }

    @PostMapping("/generate/logo")
    public ResponseEntity<Map<String, Object>> uploadLogo(@AuthenticationPrincipal AppUserPrincipal me,
                                                          @RequestParam("logo") MultipartFile logo) {
        try {
            sheetSettingsService.uploadLogo(me.getId(), logo);
            return ResponseEntity.ok(Map.of("ok", true, "name", logo.getOriginalFilename() == null ? "logo" : logo.getOriginalFilename()));
        } catch (PlanService.ProRequiredException e) {
            return ResponseEntity.status(403).body(Map.of("ok", false, "error", "Logo faqat Pro tarifda."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", e.getMessage()));
        } catch (java.io.IOException e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", "Faylni o'qib bo'lmadi."));
        }
    }

    @PostMapping("/generate/logo/delete")
    public Map<String, Object> deleteLogo(@AuthenticationPrincipal AppUserPrincipal me) {
        sheetSettingsService.deleteLogo(me.getId());
        return Map.of("ok", true);
    }

    @GetMapping("/generations/{genId}/download/all")
    public ResponseEntity<byte[]> downloadAll(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long genId) {
        byte[] pdf = generationService.loadAllVariantsPdf(genId, me.getId());
        onboardingService.markPdfDownloaded(me.getId());
        return pdf(pdf, "generation-" + genId + "-barcha-variantlar.pdf");
    }

    @GetMapping("/generations/{genId}/download/key")
    public ResponseEntity<byte[]> downloadKey(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long genId) {
        return pdf(generationService.renderAnswerKeyPdf(genId, me.getId()), "generation-" + genId + "-javoblar-kaliti.pdf");
    }

    private static ResponseEntity<byte[]> pdf(byte[] bytes, String fileName) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(bytes);
    }
}
