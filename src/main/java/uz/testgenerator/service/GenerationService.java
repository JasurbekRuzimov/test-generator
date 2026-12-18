package uz.testgenerator.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import uz.testgenerator.domain.GenerationEntity;
import uz.testgenerator.domain.GeneratedVariantEntity;
import uz.testgenerator.domain.QuestionEntity;
import uz.testgenerator.domain.SheetTemplate;
import uz.testgenerator.domain.TestEntity;
import uz.testgenerator.repo.GenerationRepository;
import uz.testgenerator.repo.GeneratedVariantRepository;
import uz.testgenerator.repo.TestRepository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

@Service
public class GenerationService {

    private final TestRepository testRepository;
    private final GenerationRepository generationRepository;
    private final GeneratedVariantRepository variantRepository;
    private final StorageService storageService;
    private final PdfRenderService pdfRenderService;
    private final PlanService planService;

    public GenerationService(TestRepository testRepository,
                             GenerationRepository generationRepository,
                             GeneratedVariantRepository variantRepository,
                             StorageService storageService,
                             PdfRenderService pdfRenderService,
                             PlanService planService) {
        this.planService = planService;
        this.testRepository = testRepository;
        this.generationRepository = generationRepository;
        this.variantRepository = variantRepository;
        this.storageService = storageService;
        this.pdfRenderService = pdfRenderService;
    }

    /** Klassik shablonning standart sozlamalari bilan. */
    @Transactional
    public GenerationEntity generate(Long ownerId,
                                     Long testId,
                                     int questionCount,
                                     int variantCount,
                                     boolean shuffleQuestions,
                                     boolean shuffleOptions,
                                     Long seed) throws IOException {
        return generate(ownerId, testId, questionCount, variantCount, shuffleQuestions, shuffleOptions, seed,
            SheetOptions.defaults(SheetTemplate.CLASSIC));
    }

    @Transactional
    public GenerationEntity generate(Long ownerId,
                                     Long testId,
                                     int questionCount,
                                     int variantCount,
                                     boolean shuffleQuestions,
                                     boolean shuffleOptions,
                                     Long seed,
                                     SheetOptions sheet) throws IOException {

        // Free tarif: oylik limit
        planService.checkGenerationAllowed(ownerId);

        TestEntity test = testRepository.findByIdAndOwnerId(testId, ownerId)
            .orElseThrow(() -> new NotFoundException("Test topilmadi: " + testId));

        int available = test.getQuestions().size();
        if (available == 0) throw new IllegalArgumentException("Testda savollar yo'q.");
        if (questionCount <= 0) throw new IllegalArgumentException("Savollar soni noto'g'ri.");
        if (variantCount <= 0) throw new IllegalArgumentException("Variantlar soni noto'g'ri.");

        int qCount = Math.min(questionCount, available);

        Long usedSeed = (seed != null) ? seed : Instant.now().toEpochMilli();

        GenerationEntity gen = new GenerationEntity(test, qCount, variantCount, shuffleQuestions, shuffleOptions, usedSeed);
        gen.setTemplate(sheet.template());
        gen = generationRepository.save(gen);

        Path genDir = storageService.resolve("gen-" + gen.getId());
        Files.createDirectories(genDir);

        for (int v = 1; v <= variantCount; v++) {
            Random random = new Random(usedSeed + v);
            List<QuestionEntity> picked = pick(test, qCount, shuffleQuestions, random);
            var questions = PdfRenderService.prepare(picked, shuffleOptions, random);

            var render = pdfRenderService.renderVariantPdf(test.getTitle(), v, variantCount, questions, sheet);
            String fileName = "variant-" + v + ".pdf";
            Path out = genDir.resolve(fileName).normalize();
            Files.write(out, render.pdfBytes());

            GeneratedVariantEntity variant = new GeneratedVariantEntity(gen, v, out.toString(), render.answerKeyText());
            variantRepository.save(variant);
        }

        return gen;
    }

    /**
     * Jonli ko'rinish uchun bitta namuna variant (generatsiya limitini sarflamaydi, hech narsa saqlamaydi).
     * Savollar soni 60 tagacha cheklanadi, toki ko'rinish tez chizilsin.
     */
    @Transactional(readOnly = true)
    public PdfRenderService.RenderResult previewVariant(Long ownerId, Long testId, int questionCount,
                                                       int variantCount, boolean shuffleOptions, SheetOptions sheet) {
        TestEntity test = testRepository.findByIdAndOwnerId(testId, ownerId)
            .orElseThrow(() -> new NotFoundException("Test topilmadi: " + testId));
        int available = test.getQuestions().size();
        if (available == 0) throw new IllegalArgumentException("Testda savollar yo'q.");
        int qCount = Math.max(1, Math.min(Math.min(questionCount, available), 60));
        Random random = new Random(42);
        var questions = PdfRenderService.prepare(pick(test, qCount, true, random), shuffleOptions, random);
        return pdfRenderService.renderVariantPdf(test.getTitle(), 1, Math.max(1, variantCount), questions, sheet);
    }

    private static List<QuestionEntity> pick(TestEntity test, int count, boolean shuffle, Random random) {
        List<QuestionEntity> qs = new ArrayList<>(test.getQuestions());
        if (shuffle) {
            for (int i = qs.size() - 1; i > 0; i--) {
                int k = random.nextInt(i + 1);
                QuestionEntity tmp = qs.get(i);
                qs.set(i, qs.get(k));
                qs.set(k, tmp);
            }
        }
        return qs.subList(0, count);
    }

    /** Barcha variantlar bitta PDF'da: hammasini bir yo'la chop etish uchun. */
    @Transactional(readOnly = true)
    public byte[] loadAllVariantsPdf(Long genId, Long ownerId) {
        getGeneration(genId, ownerId);
        List<byte[]> pdfs = new ArrayList<>();
        for (GeneratedVariantEntity v : variantRepository.findByGenerationIdOrderByVariantNoAsc(genId)) {
            pdfs.add(loadVariantPdf(genId, v.getVariantNo(), ownerId));
        }
        if (pdfs.isEmpty()) throw new NotFoundException("Variantlar topilmadi: " + genId);
        return pdfRenderService.merge(pdfs);
    }

    /** Barcha variantlarning javob kaliti bitta jadvalda (faqat o'qituvchi uchun). */
    @Transactional(readOnly = true)
    public byte[] renderAnswerKeyPdf(Long genId, Long ownerId) {
        GenerationEntity gen = getGeneration(genId, ownerId);
        Map<Integer, String> keys = new LinkedHashMap<>();
        for (GeneratedVariantEntity v : variantRepository.findByGenerationIdOrderByVariantNoAsc(genId)) {
            keys.put(v.getVariantNo(), v.getAnswerKeyText());
        }
        return pdfRenderService.renderAnswerKeyPdf(gen.getTest().getTitle(), keys);
    }

    public List<GeneratedVariantEntity> getVariants(Long generationId, Long ownerId) {
        getGeneration(generationId, ownerId);
        return variantRepository.findByGenerationIdOrderByVariantNoAsc(generationId);
    }

    /** Generatsiyani qaytaradi, faqat u shu foydalanuvchiga tegishli bo'lsa. */
    public GenerationEntity getGeneration(Long id, Long ownerId) {
        return generationRepository.findById(id)
            .filter(g -> g.getTest().getOwner() != null && g.getTest().getOwner().getId().equals(ownerId))
            .orElseThrow(() -> new NotFoundException("Generatsiya topilmadi: " + id));
    }

    @Transactional(readOnly = true)
    public byte[] loadVariantPdf(Long genId, int variantNo, Long ownerId) {
        getGeneration(genId, ownerId);
        GeneratedVariantEntity v = variantRepository
            .findByGenerationIdAndVariantNo(genId, variantNo)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Variant topilmadi: genId=" + genId + ", variantNo=" + variantNo
            ));

        String pdfPath = v.getPdfPath();
        if (pdfPath == null || pdfPath.isBlank()) {
            throw new ResponseStatusException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "PDF path saqlanmagan: genId=" + genId + ", variantNo=" + variantNo
            );
        }

        try {
            Path path = Path.of(pdfPath).normalize();
            if (!Files.exists(path)) {
                throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "PDF fayl topilmadi: " + pdfPath
                );
            }
            return Files.readAllBytes(path);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (IOException e) {
            throw new ResponseStatusException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "PDF o‘qishda xatolik: " + e.getMessage()
            );
        }
    }


    public Path getVariantFile(Long generationId, Long variantId, Long ownerId) {
        getGeneration(generationId, ownerId);
        GeneratedVariantEntity v = variantRepository.findById(variantId)
            .orElseThrow(() -> new IllegalArgumentException("Variant topilmadi: " + variantId));
        if (!v.getGeneration().getId().equals(generationId)) {
            throw new IllegalArgumentException("Variant generation ga tegishli emas.");
        }
        return Path.of(v.getPdfPath());
    }
}
