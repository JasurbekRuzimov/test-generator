package uz.testgenerator.web;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import uz.testgenerator.security.AppUserPrincipal;
import uz.testgenerator.service.GenerationService;
import uz.testgenerator.service.OnboardingService;

import java.nio.file.Path;

@Controller
@RequestMapping("/generations/{genId}/variants")
public class FileDownloadController {

    private final GenerationService generationService;
    private final OnboardingService onboardingService;

    public FileDownloadController(GenerationService generationService, OnboardingService onboardingService) {
        this.generationService = generationService;
        this.onboardingService = onboardingService;
    }

    @GetMapping("/{variantId}/download")
    @ResponseBody
    public ResponseEntity<Resource> download(@PathVariable Long genId, @PathVariable Long variantId,
                                             @AuthenticationPrincipal AppUserPrincipal me) {
        Path path = generationService.getVariantFile(genId, variantId, me.getId());
        Resource resource = new FileSystemResource(path);
        onboardingService.markPdfDownloaded(me.getId());

        String filename = path.getFileName().toString();

        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_PDF)
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
            .body(resource);
    }
}
