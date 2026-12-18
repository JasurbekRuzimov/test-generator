package uz.testgenerator.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.testgenerator.domain.*;
import uz.testgenerator.repo.*;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Onlayn imtihon: o'qituvchi imtihon ochadi va 6 xonali kod beradi, talabalar faqat ism bilan
 * qo'shiladi. Har talabaga savollar va variantlar alohida aralashtiriladi, to'g'ri javoblar
 * brauzerga yuborilmaydi. Anti-cheating: to'liq ekrandan chiqish yoki oynani almashtirish
 * {@code maxViolations} marta bo'lsa, talabaning testi avtomatik yakunlanadi.
 */
@Service
public class ExamService {

    private static final List<ExamStatus> OPEN = List.of(ExamStatus.LOBBY, ExamStatus.LIVE);

    private final ExamRepository examRepository;
    private final ExamParticipantRepository participantRepository;
    private final ExamAnswerRepository answerRepository;
    private final ExamEventRepository eventRepository;
    private final TestRepository testRepository;
    private final UserRepository userRepository;
    private final PlanService planService;
    private final SecureRandom random = new SecureRandom();

    private final int maxParticipants;
    private final int defaultMaxViolations;

    public ExamService(ExamRepository examRepository,
                       ExamParticipantRepository participantRepository,
                       ExamAnswerRepository answerRepository,
                       ExamEventRepository eventRepository,
                       TestRepository testRepository,
                       UserRepository userRepository,
                       PlanService planService,
                       @Value("${app.exam.max-participants:300}") int maxParticipants,
                       @Value("${app.exam.max-violations:3}") int defaultMaxViolations) {
        this.examRepository = examRepository;
        this.participantRepository = participantRepository;
        this.answerRepository = answerRepository;
        this.eventRepository = eventRepository;
        this.testRepository = testRepository;
        this.userRepository = userRepository;
        this.planService = planService;
        this.maxParticipants = maxParticipants;
        this.defaultMaxViolations = defaultMaxViolations;
    }

    public int defaultMaxViolations() { return defaultMaxViolations; }
    public int maxParticipants() { return maxParticipants; }

    // ------------------------------------------------------------------ O'qituvchi

    @Transactional
    public ExamEntity create(Long ownerId, Long testId, String title, int questionCount, int durationMinutes,
                             boolean shuffleQuestions, boolean shuffleOptions) {
        planService.requirePro(ownerId);
        TestEntity test = testRepository.findByIdAndOwnerId(testId, ownerId)
            .orElseThrow(() -> new NotFoundException("Test topilmadi"));
        int total = test.getQuestions().size();
        if (total == 0) throw new IllegalArgumentException("Testda savollar yo'q.");
        int count = Math.max(1, Math.min(questionCount, total));
        int duration = Math.max(1, Math.min(durationMinutes, 300));
        String name = (title == null || title.isBlank()) ? test.getTitle() : title.trim();

        ExamEntity exam = new ExamEntity(userRepository.getReferenceById(ownerId), test, name, newCode(),
            count, duration, shuffleQuestions, shuffleOptions, defaultMaxViolations);
        return examRepository.save(exam);
    }

    /** Hozir ochiq imtihonlar orasida takrorlanmaydigan 6 xonali kod. */
    private String newCode() {
        for (int i = 0; i < 50; i++) {
            String code = String.valueOf(100_000 + random.nextInt(900_000));
            if (!examRepository.existsByCodeAndStatusIn(code, OPEN)) return code;
        }
        throw new IllegalStateException("Bo'sh kod topilmadi, qayta urinib ko'ring.");
    }

    @Transactional(readOnly = true)
    public List<ExamEntity> listForOwner(Long ownerId) {
        return examRepository.findAllByOwner(ownerId);
    }

    @Transactional(readOnly = true)
    public Map<Long, Long> participantCounts(List<ExamEntity> exams) {
        if (exams.isEmpty()) return Map.of();
        return participantRepository.countByExamIds(exams.stream().map(ExamEntity::getId).toList()).stream()
            .collect(Collectors.toMap(r -> (Long) r[0], r -> (Long) r[1]));
    }

    @Transactional
    public ExamEntity get(Long examId, Long ownerId) {
        ExamEntity exam = examRepository.findByIdAndOwnerId(examId, ownerId)
            .orElseThrow(() -> new NotFoundException("Imtihon topilmadi"));
        expireIfNeeded(exam, Instant.now());
        return exam;
    }

    @Transactional
    public void start(Long examId, Long ownerId) {
        ExamEntity exam = get(examId, ownerId);
        if (exam.getStatus() != ExamStatus.LOBBY) throw new IllegalArgumentException("Imtihon allaqachon boshlangan.");
        exam.start(Instant.now());
    }

    @Transactional
    public void finish(Long examId, Long ownerId) {
        ExamEntity exam = get(examId, ownerId);
        if (exam.getStatus() != ExamStatus.FINISHED) closeExam(exam, FinishReason.CLOSED, Instant.now());
    }

    private void closeExam(ExamEntity exam, FinishReason reason, Instant now) {
        exam.finish(now);
        for (ExamParticipantEntity p : participantRepository.findByExamIdOrderByJoinedAtAsc(exam.getId())) {
            p.finish(reason, now);
        }
    }

    private void expireIfNeeded(ExamEntity exam, Instant now) {
        if (exam.isExpired(now)) closeExam(exam, FinishReason.TIME_UP, exam.getDeadline());
    }

    /** Vaqti tugagan imtihonlarni yopadi (hech kim sahifani ochmagan bo'lsa ham). */
    @Scheduled(fixedDelayString = "${app.exam.expire-check-ms:30000}")
    @Transactional
    public void closeExpiredExams() {
        Instant now = Instant.now();
        examRepository.findByStatus(ExamStatus.LIVE).forEach(e -> expireIfNeeded(e, now));
    }

    // ------------------------------------------------------------------ Talaba

    public static class JoinException extends RuntimeException {
        public JoinException(String message) { super(message); }
    }

    @Transactional
    public ExamParticipantEntity join(String code, String name) {
        String c = code == null ? "" : code.replaceAll("\\s", "");
        String n = name == null ? "" : name.trim().replaceAll("\\s+", " ");
        if (!c.matches("\\d{6}")) throw new JoinException("Kod 6 ta raqamdan iborat bo'lishi kerak.");
        if (n.length() < 2) throw new JoinException("Ism va familiyangizni kiriting.");
        if (n.length() > 100) n = n.substring(0, 100);

        ExamEntity exam = examRepository.findFirstByCodeAndStatusIn(c, OPEN)
            .orElseThrow(() -> new JoinException("Bunday kodli ochiq imtihon topilmadi."));
        expireIfNeeded(exam, Instant.now());
        if (exam.getStatus() == ExamStatus.FINISHED) throw new JoinException("Bu imtihon tugagan.");
        if (participantRepository.countByExamId(exam.getId()) >= maxParticipants) {
            throw new JoinException("Imtihon to'lgan: ko'pi bilan " + maxParticipants + " ta talaba.");
        }

        List<QuestionEntity> questions = new ArrayList<>(exam.getTest().getQuestions());
        if (exam.isShuffleQuestions()) Collections.shuffle(questions, random);
        questions = questions.subList(0, Math.min(exam.getQuestionCount(), questions.size()));

        String order = questions.stream().map(q -> q.getId().toString()).collect(Collectors.joining(","));
        String options = questions.stream().map(q -> {
            List<Integer> perm = new ArrayList<>();
            for (int i = 0; i < q.getOptions().size(); i++) perm.add(i);
            if (exam.isShuffleOptions()) Collections.shuffle(perm, random);
            return perm.stream().map(String::valueOf).collect(Collectors.joining());
        }).collect(Collectors.joining(";"));

        String token = UUID.randomUUID().toString().replace("-", "") + Long.toHexString(random.nextLong());
        return participantRepository.save(new ExamParticipantEntity(exam, token, n, order, options));
    }

    private ExamParticipantEntity participant(String token) {
        ExamParticipantEntity p = participantRepository.findByToken(token)
            .orElseThrow(() -> new NotFoundException("Sessiya topilmadi"));
        expireIfNeeded(p.getExam(), Instant.now());
        return p;
    }

    public record StudentState(String examTitle, String name, ExamStatus examStatus, boolean finished,
                               FinishReason finishReason, Long remainingSeconds, int questionCount,
                               int answered, int violations, int maxViolations,
                               Integer correct, Integer rank, Integer participants) {}

    @Transactional
    public StudentState state(String token) {
        ExamParticipantEntity p = participant(token);
        ExamEntity exam = p.getExam();
        Long remaining = exam.getStatus() == ExamStatus.LIVE
            ? Math.max(0, Duration.between(Instant.now(), exam.getDeadline()).toSeconds()) : null;

        // Natija talabaga o'z testi tugagach ko'rsatiladi, o'rni esa butun imtihon tugagach.
        Integer correct = p.isFinished() ? p.getCorrectCount() : null;
        Integer rank = null, total = null;
        if (exam.getStatus() == ExamStatus.FINISHED) {
            List<ExamParticipantEntity> ranking = ranking(participantRepository.findByExamIdOrderByJoinedAtAsc(exam.getId()));
            rank = ranking.indexOf(p) + 1;
            total = ranking.size();
        }
        return new StudentState(exam.getTitle(), p.getName(), exam.getStatus(), p.isFinished(), p.getFinishReason(),
            remaining, p.questionIds().size(), p.getAnsweredCount(), p.getViolations(), exam.getMaxViolations(),
            correct, rank, total);
    }

    public record StudentQuestion(long id, int no, String text, List<String> options, Integer selected) {}

    /** Talabaga savollar: o'z tartibida, to'g'ri javobsiz. Faqat imtihon ketayotganda. */
    @Transactional(readOnly = true)
    public List<StudentQuestion> questions(String token) {
        ExamParticipantEntity p = participant(token);
        if (p.getExam().getStatus() != ExamStatus.LIVE || p.isFinished()) return List.of();

        List<Long> ids = p.questionIds();
        Map<Long, QuestionEntity> byId = p.getExam().getTest().getQuestions().stream()
            .collect(Collectors.toMap(QuestionEntity::getId, Function.identity()));
        Map<Long, Integer> answers = answerRepository.findByParticipantId(p.getId()).stream()
            .collect(Collectors.toMap(ExamAnswerEntity::getQuestionId, ExamAnswerEntity::getSelectedIndex));

        List<StudentQuestion> out = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            QuestionEntity q = byId.get(ids.get(i));
            if (q == null) continue;
            int[] perm = p.optionOrder(i);
            List<String> opts = new ArrayList<>();
            Integer selected = null;
            for (int d = 0; d < perm.length; d++) {
                opts.add(q.getOptions().get(perm[d]).getText());
                if (answers.containsKey(q.getId()) && answers.get(q.getId()) == perm[d]) selected = d;
            }
            out.add(new StudentQuestion(q.getId(), i + 1, q.getText(), opts, selected));
        }
        return out;
    }

    /** Javobni saqlaydi (o'zgartirish mumkin). {@code displayIndex}: ekrandagi o'rin. */
    @Transactional
    public StudentState answer(String token, long questionId, int displayIndex) {
        ExamParticipantEntity p = participant(token);
        ExamEntity exam = p.getExam();
        if (exam.getStatus() != ExamStatus.LIVE || p.isFinished()) return state(token);

        int pos = p.questionIds().indexOf(questionId);
        if (pos < 0) throw new NotFoundException("Savol topilmadi");
        int[] perm = p.optionOrder(pos);
        if (displayIndex < 0 || displayIndex >= perm.length) throw new IllegalArgumentException("Noto'g'ri variant.");
        int original = perm[displayIndex];

        QuestionEntity q = exam.getTest().getQuestions().stream()
            .filter(x -> x.getId() == questionId).findFirst().orElseThrow();
        boolean correct = q.getCorrectIndex() == original;

        answerRepository.findByParticipantIdAndQuestionId(p.getId(), questionId).ifPresentOrElse(
            a -> a.change(original, correct),
            () -> answerRepository.save(new ExamAnswerEntity(p, questionId, original, correct)));
        answerRepository.flush();

        List<ExamAnswerEntity> all = answerRepository.findByParticipantId(p.getId());
        p.setScore(all.size(), (int) all.stream().filter(ExamAnswerEntity::isCorrect).count());
        return state(token);
    }

    /** Anti-cheating hodisasi. Chegaraga yetsa, test avtomatik yakunlanadi va o'qituvchiga ko'rinadi. */
    @Transactional
    public StudentState event(String token, ExamEventType type) {
        ExamParticipantEntity p = participant(token);
        if (p.getExam().getStatus() != ExamStatus.LIVE || p.isFinished()) return state(token);
        eventRepository.save(new ExamEventEntity(p, type));
        if (type.isViolation() && p.addViolation() >= p.getExam().getMaxViolations()) {
            p.finish(FinishReason.VIOLATIONS, Instant.now());
        }
        return state(token);
    }

    @Transactional
    public StudentState submit(String token) {
        ExamParticipantEntity p = participant(token);
        if (p.getExam().getStatus() == ExamStatus.LIVE) p.finish(FinishReason.SUBMITTED, Instant.now());
        return state(token);
    }

    // ------------------------------------------------------------------ Natijalar

    /** Reyting: to'g'ri javoblar ko'pi, teng bo'lsa ertaroq tugatgan, keyin ism. */
    public static List<ExamParticipantEntity> ranking(List<ExamParticipantEntity> list) {
        return list.stream().sorted(Comparator
                .comparingInt(ExamParticipantEntity::getCorrectCount).reversed()
                .thenComparing(ExamParticipantEntity::getFinishedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(ExamParticipantEntity::getName, String.CASE_INSENSITIVE_ORDER))
            .toList();
    }

    public record RankRow(int rank, long id, String name, int correct, int answered, int total, int percent,
                          int violations, boolean finished, FinishReason finishReason, String finishedAt) {}

    public record QuestionStat(int no, long questionId, String text, int answered, int correct, int percent,
                               String correctOption, List<Integer> optionCounts) {}

    public record Alert(long participantId, String name, String type, String at) {}

    public record LiveView(ExamStatus status, Long remainingSeconds, int joined, int finished,
                           List<RankRow> ranking, List<QuestionStat> questions, List<Alert> alerts) {}

    @Transactional
    public LiveView live(Long examId, Long ownerId, java.time.ZoneId zone) {
        ExamEntity exam = get(examId, ownerId);
        var fmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss").withZone(zone);
        List<ExamParticipantEntity> ps = ranking(participantRepository.findByExamIdOrderByJoinedAtAsc(examId));
        int total = exam.getQuestionCount();

        List<RankRow> rows = new ArrayList<>();
        for (int i = 0; i < ps.size(); i++) {
            ExamParticipantEntity p = ps.get(i);
            int qn = p.questionIds().size();
            rows.add(new RankRow(i + 1, p.getId(), p.getName(), p.getCorrectCount(), p.getAnsweredCount(), qn,
                qn == 0 ? 0 : Math.round(100f * p.getCorrectCount() / qn), p.getViolations(), p.isFinished(),
                p.getFinishReason(), p.getFinishedAt() == null ? null : fmt.format(p.getFinishedAt())));
        }

        // Savollar tahlili: qaysi savolda ko'p xato qilingan
        Map<Long, List<ExamAnswerEntity>> byQuestion = answerRepository.findByExamId(examId).stream()
            .collect(Collectors.groupingBy(ExamAnswerEntity::getQuestionId));
        List<QuestionStat> stats = new ArrayList<>();
        List<QuestionEntity> qs = exam.getTest().getQuestions();
        for (int i = 0; i < qs.size(); i++) {
            QuestionEntity q = qs.get(i);
            List<ExamAnswerEntity> as = byQuestion.getOrDefault(q.getId(), List.of());
            if (as.isEmpty()) continue;
            int correct = (int) as.stream().filter(ExamAnswerEntity::isCorrect).count();
            List<Integer> counts = new ArrayList<>(List.of(0, 0, 0, 0));
            as.forEach(a -> { if (a.getSelectedIndex() < 4) counts.set(a.getSelectedIndex(), counts.get(a.getSelectedIndex()) + 1); });
            stats.add(new QuestionStat(i + 1, q.getId(), q.getText(), as.size(), correct,
                Math.round(100f * correct / as.size()), String.valueOf((char) ('A' + q.getCorrectIndex())), counts));
        }
        stats.sort(Comparator.comparingInt(QuestionStat::percent).thenComparingInt(QuestionStat::no));

        List<Alert> alerts = eventRepository.findByExamId(examId).stream()
            .filter(e -> e.getType().isViolation())
            .limit(50)
            .map(e -> new Alert(e.getParticipant().getId(), e.getParticipant().getName(), e.getType().name(),
                fmt.format(e.getCreatedAt())))
            .toList();

        Long remaining = exam.getStatus() == ExamStatus.LIVE
            ? Math.max(0, Duration.between(Instant.now(), exam.getDeadline()).toSeconds()) : null;
        int finished = (int) ps.stream().filter(ExamParticipantEntity::isFinished).count();
        return new LiveView(exam.getStatus(), remaining, ps.size(), finished, rows, stats, alerts);
    }
}
