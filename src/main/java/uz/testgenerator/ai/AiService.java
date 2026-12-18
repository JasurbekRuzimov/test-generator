package uz.testgenerator.ai;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import uz.testgenerator.domain.OptionEntity;
import uz.testgenerator.domain.QuestionEntity;
import uz.testgenerator.domain.TestEntity;
import uz.testgenerator.domain.UserEntity;
import uz.testgenerator.repo.QuestionRepository;
import uz.testgenerator.repo.TestRepository;
import uz.testgenerator.repo.UserRepository;
import uz.testgenerator.service.NotFoundException;
import uz.testgenerator.service.PlanService;

import java.io.IOException;
import java.util.*;

/**
 * AI bilan savol yaratish: oylik limitlar, so'rov matnini tuzish, qoralama va uni testga saqlash.
 *
 * <p>Oqim: forma → {@link #generate} (qoralama) → o'qituvchi tekshiradi/tahrirlaydi → {@link #save} (oddiy test).
 * Saqlangan test import qilingan testdek ishlaydi: PDF variantlar va onlayn imtihon.
 */
@Service
public class AiService {

    private static final List<AiRequestEntity.Kind> COUNTED = List.of(AiRequestEntity.Kind.GENERATE, AiRequestEntity.Kind.MORE);
    private static final int MORE_COUNT = 5;
    private static final int MAX_SAVE = 300;
    private static final double SIMILARITY = 0.75;

    private final AiProperties props;
    private final AiQuestionGenerator generator;
    private final AiDraftRepository draftRepository;
    private final AiRequestRepository requestRepository;
    private final UserRepository userRepository;
    private final TestRepository testRepository;
    private final QuestionRepository questionRepository;
    private final PlanService planService;
    private final ObjectMapper objectMapper;

    public AiService(AiProperties props, AiQuestionGenerator generator, AiDraftRepository draftRepository,
                     AiRequestRepository requestRepository, UserRepository userRepository, TestRepository testRepository,
                     QuestionRepository questionRepository, PlanService planService, ObjectMapper objectMapper) {
        this.props = props;
        this.generator = generator;
        this.draftRepository = draftRepository;
        this.requestRepository = requestRepository;
        this.userRepository = userRepository;
        this.testRepository = testRepository;
        this.questionRepository = questionRepository;
        this.planService = planService;
        this.objectMapper = objectMapper;
    }

    public AiProperties properties() { return props; }

    // ---------------------------------------------------------------- limitlar

    /** Joriy oydagi AI limiti. {@code configured=false}: API kaliti yo'q, AI o'chiq. */
    public record AiQuota(boolean configured, boolean pro, long used, int limit, long deepUsed, int deepLimit, int maxQuestions) {
        public long remaining() { return Math.max(0, limit - used); }
        public boolean limitReached() { return remaining() <= 0; }
        public long deepRemaining() { return Math.max(0, deepLimit - deepUsed); }
        public boolean fileAllowed() { return pro; }
        public boolean deepAllowed() { return pro && deepRemaining() > 0; }
        public int usedPercent() { return limit == 0 ? 100 : (int) Math.min(100, used * 100 / limit); }
        public int deepPercent() { return deepLimit == 0 ? 100 : (int) Math.min(100, deepUsed * 100 / deepLimit); }
    }

    @Transactional(readOnly = true)
    public AiQuota quota(Long userId) {
        boolean pro = planService.isPro(userId);
        var from = planService.startOfMonth();
        long used = requestRepository.countByOwnerIdAndKindInAndCreatedAtGreaterThanEqual(userId, COUNTED, from);
        long deepUsed = requestRepository.countByOwnerIdAndKindInAndDeepTrueAndCreatedAtGreaterThanEqual(userId, COUNTED, from);
        return new AiQuota(generator.isConfigured(), pro, used,
            pro ? props.proRequestsPerMonth() : props.freeRequestsPerMonth(),
            deepUsed, pro ? props.proDeepPerMonth() : 0,
            pro ? props.proMaxQuestions() : props.freeMaxQuestions());
    }

    private void checkCounted(AiQuota q, boolean deep) {
        if (!q.configured()) throw new AiGenerationException("AI hali ulanmagan. Administrator ANTHROPIC_API_KEY ni sozlashi kerak.");
        if (q.limitReached()) {
            throw new AiGenerationException(q.pro()
                ? "Bu oylik " + q.limit() + " ta AI so'rov tugadi. Keyingi oyda yangilanadi."
                : "Free tarifda oyiga " + q.limit() + " ta AI so'rov mumkin va ular tugadi. Pro tarifda oyiga " + props.proRequestsPerMonth() + " ta.");
        }
        if (deep && !q.pro()) throw new AiGenerationException("Chuqur rejim faqat Pro tarifda.");
        if (deep && q.deepRemaining() <= 0) throw new AiGenerationException("Bu oylik " + q.deepLimit() + " ta chuqur rejim so'rovi tugadi. Oddiy rejimda yaratib ko'ring.");
    }

    // ---------------------------------------------------------------- yaratish

    public record GenerateCommand(AiSource source, String subject, String topic, String text, MultipartFile file,
                                  String pages, String grade, int count, AiDifficulty difficulty, AiLanguage language,
                                  boolean deep) {}

    @Transactional
    public AiDraftEntity generate(Long userId, GenerateCommand c) throws IOException {
        AiQuota quota = quota(userId);
        checkCounted(quota, c.deep());
        if (c.count() < 1 || c.count() > quota.maxQuestions()) {
            throw new AiGenerationException("Savollar soni 1 dan " + quota.maxQuestions() + " gacha bo'lishi kerak"
                + (quota.pro() ? "." : " (Free tarif). Pro'da " + props.proMaxQuestions() + " tagacha."));
        }

        String subject = clean(c.subject(), 120);
        String grade = clean(c.grade(), 100);
        StringBuilder context = new StringBuilder();
        if (subject != null) context.append("Subject: ").append(subject).append('\n');
        if (grade != null) context.append("Grade / level: ").append(grade).append('\n');
        context.append("Difficulty: ").append(c.difficulty().promptName()).append('\n');
        context.append("Language of questions and options: ").append(c.language().promptName()).append('\n');

        String title;
        AiQuestionGenerator.Attachment attachment = null;
        switch (c.source()) {
            case TOPIC -> {
                String topic = clean(c.topic(), 1000);
                if (topic == null) throw new AiGenerationException("Mavzuni yozing.");
                context.append("Topic: ").append(topic).append('\n');
                title = join(subject, shorten(topic, 80));
            }
            case TEXT -> {
                String text = c.text() == null ? "" : c.text().strip();
                if (text.length() < 100) throw new AiGenerationException("Matn juda qisqa. Kamida bir-ikki xatboshi qo'ying.");
                if (text.length() > props.maxTextChars()) {
                    throw new AiGenerationException("Matn " + props.maxTextChars() + " belgidan oshmasligi kerak (hozir " + text.length() + ").");
                }
                appendSource(context, text, null);
                title = join(subject, shorten(firstLine(text), 60));
            }
            case FILE -> {
                if (!quota.fileAllowed()) throw new AiGenerationException("Darslik yoki PDF'dan savol yaratish Pro tarifda mavjud.");
                if (c.file() == null || c.file().isEmpty()) throw new AiGenerationException("Fayl tanlanmadi.");
                var prepared = AiSourceFiles.prepare(c.file(), c.pages(), props.maxPdfPages(), props.maxTextChars());
                String focus = clean(c.topic(), 300);
                if (prepared.text() != null) {
                    appendSource(context, prepared.text(), focus);
                } else {
                    attachment = prepared.attachment();
                    context.append("Source: use only the attached ")
                        .append(attachment.mediaType().startsWith("image/") ? "image" : "document").append(".\n");
                    if (focus != null) context.append("Focus on this chapter or topic: ").append(focus).append('\n');
                }
                title = join(subject, focus != null ? focus : prepared.label());
            }
            default -> throw new IllegalArgumentException("Noma'lum manba");
        }

        String userText = context + "\nWrite exactly " + c.count() + " questions.";
        var result = generator.generate(new AiQuestionGenerator.Request(c.deep(), userText, attachment, c.count()));

        UserEntity owner = user(userId);
        List<AiQuestion> questions = markSimilar(userId, sanitize(result.questions(), c.count(), List.of()));
        if (questions.isEmpty()) {
            requestRepository.save(new AiRequestEntity(owner, null, AiRequestEntity.Kind.GENERATE, c.deep(),
                result.model(), result.inputTokens(), result.outputTokens()));
            throw new AiGenerationException("AI yaroqli savol tuza olmadi. Mavzuni aniqroq yozib, qayta urinib ko'ring.");
        }

        // Fayldan (PDF/rasm) yaratilganda fayl saqlanmaydi: qayta yaratishda mavzu va mavjud savollar ishlatiladi.
        String stored = attachment == null ? context.toString()
            : context + "The original source was a textbook section titled: " + title + "\n";
        AiDraftEntity draft = draftRepository.save(new AiDraftEntity(owner, c.source(), shorten(title, 290), grade,
            c.difficulty(), c.language(), c.deep(), stored, write(questions)));
        requestRepository.save(new AiRequestEntity(owner, draft, AiRequestEntity.Kind.GENERATE, c.deep(),
            result.model(), result.inputTokens(), result.outputTokens()));
        return draft;
    }

    /** "Yana 5 ta qo'shish": oylik limitga kiradi. Yangi savollarni qaytaradi va qoralamaga qo'shadi. */
    @Transactional
    public List<AiQuestion> more(Long userId, Long draftId) {
        AiDraftEntity draft = draft(userId, draftId);
        requireEditable(draft);
        AiQuota quota = quota(userId);
        checkCounted(quota, draft.isDeep());

        List<AiQuestion> existing = questions(draft);
        if (existing.size() + MORE_COUNT > MAX_SAVE) throw new AiGenerationException("Bitta qoralamada " + MAX_SAVE + " tagacha savol bo'ladi.");
        String userText = draft.getPromptText() + avoid(existing) + "\nWrite exactly " + MORE_COUNT + " new questions.";
        var result = generator.generate(new AiQuestionGenerator.Request(draft.isDeep(), userText, null, MORE_COUNT));
        List<AiQuestion> added = markSimilar(userId, sanitize(result.questions(), MORE_COUNT, existing));

        List<AiQuestion> all = new ArrayList<>(existing);
        all.addAll(added);
        draft.setQuestionsJson(write(all));
        requestRepository.save(new AiRequestEntity(draft.getOwner(), draft, AiRequestEntity.Kind.MORE, draft.isDeep(),
            result.model(), result.inputTokens(), result.outputTokens()));
        if (added.isEmpty()) throw new AiGenerationException("AI yangi savol topa olmadi. Qayta urinib ko'ring.");
        return added;
    }

    /**
     * Bitta savolni qayta yaratish. Oylik limitga kirmaydi, lekin bitta qoralamada
     * {@code app.ai.max-regenerations-per-draft} martagacha. Har doim oddiy (tez) model ishlatiladi.
     *
     * @param hint easier / harder / other
     */
    @Transactional
    public AiQuestion regenerate(Long userId, Long draftId, String currentText, String hint) {
        AiDraftEntity draft = draft(userId, draftId);
        requireEditable(draft);
        if (!generator.isConfigured()) throw new AiGenerationException("AI hali ulanmagan.");
        if (draft.getRegenerations() >= props.maxRegenerationsPerDraft()) {
            throw new AiGenerationException("Bu qoralamada savollarni qayta yaratish limiti (" + props.maxRegenerationsPerDraft() + " ta) tugadi.");
        }
        String current = currentText == null ? "" : shorten(currentText.strip(), 1000);
        String instruction = switch (hint == null ? "" : hint) {
            case "easier" -> "Rewrite this question to be easier, testing the same idea: \"" + current + "\".";
            case "harder" -> "Rewrite this question to be harder, testing the same idea in more depth: \"" + current + "\".";
            default -> "Write one different question to replace this one: \"" + current + "\".";
        };
        List<AiQuestion> existing = questions(draft);
        String userText = draft.getPromptText() + avoid(existing) + "\n" + instruction + "\nWrite exactly 1 question.";
        var result = generator.generate(new AiQuestionGenerator.Request(false, userText, null, 1));
        draft.incrementRegenerations();
        requestRepository.save(new AiRequestEntity(draft.getOwner(), draft, AiRequestEntity.Kind.REGENERATE, false,
            result.model(), result.inputTokens(), result.outputTokens()));
        List<AiQuestion> one = markSimilar(userId, sanitize(result.questions(), 1, List.of()));
        if (one.isEmpty()) throw new AiGenerationException("AI yangi savol tuza olmadi. Qayta urinib ko'ring.");
        return one.get(0);
    }

    // ---------------------------------------------------------------- saqlash

    /**
     * Tekshirilgan savollarni saqlaydi: yangi test ({@code appendToTestId == null}) yoki mavjud testga qo'shadi.
     */
    @Transactional
    public TestEntity save(Long userId, Long draftId, List<AiQuestion> payload, String title, Long appendToTestId) {
        AiDraftEntity draft = draft(userId, draftId);
        requireEditable(draft);
        List<AiQuestion> valid = validateForSave(payload);

        TestEntity test;
        if (appendToTestId != null) {
            test = testRepository.findById(appendToTestId)
                .filter(t -> t.getOwner() != null && t.getOwner().getId().equals(userId))
                .orElseThrow(() -> new NotFoundException("Test topilmadi"));
        } else {
            String name = clean(title, 200);
            if (name == null) throw new AiGenerationException("Test nomini yozing.");
            test = new TestEntity(name, user(userId));
        }
        for (AiQuestion q : valid) {
            QuestionEntity qe = new QuestionEntity(q.text(), q.correct());
            for (int i = 0; i < 4; i++) qe.addOption(new OptionEntity(q.options().get(i), i));
            test.addQuestion(qe);
        }
        test = testRepository.save(test);
        draft.setQuestionsJson(write(valid));
        draft.markSaved(test);
        return test;
    }

    private List<AiQuestion> validateForSave(List<AiQuestion> payload) {
        if (payload == null || payload.isEmpty()) throw new AiGenerationException("Kamida bitta savolni tanlang.");
        if (payload.size() > MAX_SAVE) throw new AiGenerationException("Bir martada " + MAX_SAVE + " tagacha savol saqlanadi.");
        List<AiQuestion> out = new ArrayList<>();
        int n = 0;
        for (AiQuestion q : payload) {
            n++;
            String text = clean(q.text(), 2000);
            if (text == null) throw new AiGenerationException(n + "-savol matni bo'sh.");
            if (q.options() == null || q.options().size() != 4) throw new AiGenerationException(n + "-savolda 4 ta javob varianti bo'lishi kerak.");
            List<String> opts = new ArrayList<>();
            for (String o : q.options()) {
                String t = clean(o, 500);
                if (t == null) throw new AiGenerationException(n + "-savolda bo'sh javob varianti bor.");
                opts.add(t);
            }
            if (q.correct() < 0 || q.correct() > 3) throw new AiGenerationException(n + "-savolda to'g'ri javob belgilanmagan.");
            out.add(new AiQuestion(text, opts, q.correct(), normalizeLevel(q.difficulty()), null));
        }
        return out;
    }

    // ---------------------------------------------------------------- qoralama

    @Transactional(readOnly = true)
    public AiDraftEntity draft(Long userId, Long draftId) {
        return draftRepository.findByIdAndOwnerId(draftId, userId).orElseThrow(() -> new NotFoundException("Qoralama topilmadi"));
    }

    @Transactional(readOnly = true)
    public List<AiDraftEntity> recentDrafts(Long userId) {
        return draftRepository.findTop10ByOwnerIdOrderByCreatedAtDesc(userId);
    }

    public List<AiQuestion> questions(AiDraftEntity draft) {
        try {
            return objectMapper.readValue(draft.getQuestionsJson(), new TypeReference<>() {});
        } catch (IOException e) {
            throw new IllegalStateException("Qoralamani o'qib bo'lmadi", e);
        }
    }

    public List<AiQuestion> parsePayload(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (IOException e) {
            throw new AiGenerationException("Savollarni o'qib bo'lmadi. Sahifani yangilab, qayta urinib ko'ring.");
        }
    }

    private static void requireEditable(AiDraftEntity draft) {
        if (draft.getStatus() == AiDraftEntity.Status.SAVED) throw new AiGenerationException("Bu savollar allaqachon testga saqlangan.");
    }

    // ---------------------------------------------------------------- yordamchilar

    /** AI javobidan faqat to'g'ri tuzilgan savollarni oladi: matn bor, 4 ta har xil variant, to'g'ri javob 0..3. */
    static List<AiQuestion> sanitize(List<AiQuestionGenerator.RawQuestion> raw, int limit, List<AiQuestion> existing) {
        Set<String> seen = new HashSet<>();
        existing.forEach(q -> seen.add(normalize(q.text())));
        List<AiQuestion> out = new ArrayList<>();
        for (var r : raw) {
            if (out.size() >= limit) break;
            String text = clean(r.text(), 2000);
            if (text == null || r.options() == null || r.options().size() != 4) continue;
            if (r.correctIndex() < 0 || r.correctIndex() > 3) continue;
            List<String> opts = r.options().stream().map(o -> clean(o, 500)).toList();
            if (opts.stream().anyMatch(Objects::isNull)) continue;
            if (opts.stream().map(AiService::normalize).distinct().count() < 4) continue;
            if (!seen.add(normalize(text))) continue;
            out.add(new AiQuestion(text, new ArrayList<>(opts), r.correctIndex(), normalizeLevel(r.difficulty()), null));
        }
        return out;
    }

    /** O'qituvchining mavjud testlarida juda o'xshash savol bo'lsa, ogohlantirish uchun test nomini qo'yadi. */
    private List<AiQuestion> markSimilar(Long userId, List<AiQuestion> questions) {
        if (questions.isEmpty()) return questions;
        List<Object[]> rows = questionRepository.findTextsWithTestTitleByOwnerId(userId);
        List<Map.Entry<Set<String>, String>> known = new ArrayList<>();
        for (Object[] row : rows) {
            Set<String> words = words((String) row[0]);
            if (words.size() >= 3) known.add(Map.entry(words, (String) row[1]));
        }
        List<AiQuestion> out = new ArrayList<>();
        for (AiQuestion q : questions) {
            Set<String> w = words(q.text());
            String match = null;
            if (w.size() >= 3) {
                for (var k : known) {
                    if (jaccard(w, k.getKey()) >= SIMILARITY) { match = k.getValue(); break; }
                }
            }
            out.add(match != null ? q.withSimilarTo(match) : q);
        }
        return out;
    }

    static Set<String> words(String text) {
        Set<String> set = new HashSet<>();
        for (String w : normalize(text).split(" ")) if (w.length() >= 3) set.add(w);
        return set;
    }

    static double jaccard(Set<String> a, Set<String> b) {
        Set<String> inter = new HashSet<>(a);
        inter.retainAll(b);
        Set<String> union = new HashSet<>(a);
        union.addAll(b);
        return union.isEmpty() ? 0 : (double) inter.size() / union.size();
    }

    static String normalize(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT)
            .replaceAll("[‘’ʻʼ`´]", "'")
            .replaceAll("[^\\p{L}\\p{N}']+", " ")
            .strip();
    }

    private static String avoid(List<AiQuestion> existing) {
        if (existing.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("\nThese questions already exist. Do not repeat them or test the same facts:\n");
        int i = 0;
        for (AiQuestion q : existing) {
            if (++i > 80) break;
            sb.append("- ").append(shorten(q.text(), 200)).append('\n');
        }
        return sb.toString();
    }

    private static void appendSource(StringBuilder context, String text, String focus) {
        if (focus != null) context.append("Focus on this chapter or topic: ").append(focus).append('\n');
        context.append("Source: use only facts from this text.\n<source>\n").append(text).append("\n</source>\n");
    }

    private static String normalizeLevel(String level) {
        if (level == null) return "medium";
        String l = level.toLowerCase(Locale.ROOT);
        return l.equals("easy") || l.equals("hard") ? l : "medium";
    }

    private static String clean(String s, int max) {
        if (s == null) return null;
        String t = s.strip();
        if (t.isEmpty()) return null;
        return t.length() > max ? t.substring(0, max) : t;
    }

    private static String shorten(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max - 1).strip() + "…";
    }

    private static String firstLine(String text) {
        int nl = text.indexOf('\n');
        return nl > 0 ? text.substring(0, nl) : text;
    }

    private static String join(String subject, String rest) {
        if (subject == null) return rest == null ? "AI savollar" : rest;
        return rest == null ? subject : subject + " · " + rest;
    }

    private UserEntity user(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new NotFoundException("Foydalanuvchi topilmadi"));
    }

    private String write(List<AiQuestion> questions) {
        try {
            return objectMapper.writeValueAsString(questions);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
