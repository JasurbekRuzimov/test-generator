package uz.testgenerator.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import uz.testgenerator.domain.SheetSettingsEntity;
import uz.testgenerator.domain.SheetTemplate;
import uz.testgenerator.repo.SheetSettingsRepository;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Set;

/**
 * O'qituvchining varaq sozlamalari: eslab qolish, logo va Free/Pro cheklovlari.
 * Free: Klassik va Ixcham shablonlar; Pro: barcha shablonlar, logo, rang, javoblar varaqasi.
 */
@Service
public class SheetSettingsService {

    public static final long MAX_LOGO_BYTES = 2L * 1024 * 1024;
    private static final Set<String> LOGO_TYPES = Set.of("image/png", "image/jpeg");

    private final SheetSettingsRepository repository;
    private final PlanService planService;

    public SheetSettingsService(SheetSettingsRepository repository, PlanService planService) {
        this.repository = repository;
        this.planService = planService;
    }

    /** Saqlangan sozlamalar yoki (birinchi marta) standart sozlamalar. Bazaga yozmaydi. */
    @Transactional(readOnly = true)
    public SheetSettingsEntity load(Long userId) {
        return repository.findById(userId).orElseGet(() -> new SheetSettingsEntity(userId));
    }

    /**
     * Formani chizish sozlamalariga aylantiradi. Free foydalanuvchi Pro shablonni tanlasa
     * {@link TemplateLockedException}; Pro imkoniyatlari (logo, rang, javoblar varaqasi) Free'da o'chadi.
     *
     * @param forPreview jonli ko'rinish uchun: Pro shablonni Free foydalanuvchiga ham ko'rsatamiz
     */
    @Transactional(readOnly = true)
    public SheetOptions toOptions(Long userId, SheetForm f, boolean forPreview) {
        boolean pro = planService.isPro(userId);
        SheetTemplate t = f.getTemplate() == null ? SheetTemplate.CLASSIC : f.getTemplate();
        if (t.isPro() && !pro && !forPreview) {
            throw new TemplateLockedException(t);
        }
        SheetSettingsEntity saved = repository.findById(userId).orElse(null);
        byte[] logo = saved != null && saved.hasLogo() ? saved.getLogo() : null;
        SheetOptions o = new SheetOptions(t, trim(f.getSchoolName(), 200), trim(f.getSheetTitle(), 200),
            trim(f.getClassName(), 100), trim(f.getTeacher(), 100), trim(f.getDuration(), 50), f.getFontSize(),
            f.getColumns(), f.getOptionLayout(), f.isStudentFields(), f.isAnswerSheet(), f.isKeyInVariant(),
            f.getAccentColor(), t == SheetTemplate.MODERN ? logo : null);
        return pro ? o : o.withoutProFeatures();
    }

    /** "Shu sozlamalarni eslab qolish" belgilangan bo'lsa, generatsiyadan keyin chaqiriladi. */
    @Transactional
    public void save(Long userId, SheetOptions o) {
        SheetSettingsEntity s = repository.findById(userId).orElseGet(() -> new SheetSettingsEntity(userId));
        s.setTemplate(o.template());
        s.setSchoolName(o.schoolName());
        s.setSheetTitle(o.title());
        s.setClassName(o.className());
        s.setTeacher(o.teacher());
        s.setDuration(o.duration());
        s.setFontSize(o.fontSize());
        s.setColumns(o.columns());
        s.setOptionLayout(o.optionLayout());
        s.setStudentFields(o.studentFields());
        s.setAnswerSheet(o.answerSheet());
        s.setKeyInVariant(o.keyInVariant());
        s.setAccentColor(o.accentColor());
        s.touch();
        repository.save(s);
    }

    /** Maktab logosi (faqat Pro): PNG yoki JPG, 2 MB gacha. */
    @Transactional
    public void uploadLogo(Long userId, MultipartFile file) throws IOException {
        planService.requirePro(userId);
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Logo fayli tanlanmadi.");
        if (file.getSize() > MAX_LOGO_BYTES) throw new IllegalArgumentException("Logo 2 MB dan katta bo'lmasin.");
        String type = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        byte[] bytes = file.getBytes();
        if (!LOGO_TYPES.contains(type) || ImageIO.read(new ByteArrayInputStream(bytes)) == null) {
            throw new IllegalArgumentException("Logo PNG yoki JPG rasm bo'lishi kerak.");
        }
        SheetSettingsEntity s = repository.findById(userId).orElseGet(() -> new SheetSettingsEntity(userId));
        s.setLogo(bytes, type);
        s.touch();
        repository.save(s);
    }

    @Transactional
    public void deleteLogo(Long userId) {
        repository.findById(userId).ifPresent(s -> {
            s.setLogo(null, null);
            s.touch();
        });
    }

    private static String trim(String s, int max) {
        if (s == null || s.isBlank()) return null;
        String t = s.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    public static class TemplateLockedException extends RuntimeException {
        public TemplateLockedException(SheetTemplate t) {
            super("\"" + t.getTitle() + "\" shabloni faqat Pro tarifda mavjud.");
        }
    }
}
