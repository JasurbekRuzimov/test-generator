package uz.testgenerator.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/** Imtihonga ism bilan qo'shilgan talaba (login qilmaydi, token orqali taniladi). */
@Entity
@Table(name = "exam_participants")
public class ExamParticipantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "exam_id")
    private ExamEntity exam;

    @Column(nullable = false, unique = true, length = 64)
    private String token;

    @Column(nullable = false, length = 100)
    private String name;

    /** JOINED yoki FINISHED. */
    @Column(nullable = false, length = 20)
    private String status = "JOINED";

    /** Talabaga chiqadigan savollar tartibi: "12,5,9". */
    @Column(nullable = false, columnDefinition = "text")
    private String questionOrder;

    /** Har savol uchun variantlar tartibi (asl indekslar): "2031;0123;...". */
    @Column(nullable = false, columnDefinition = "text")
    private String optionOrders;

    @Column(nullable = false)
    private int correctCount;

    @Column(nullable = false)
    private int answeredCount;

    @Column(nullable = false)
    private int violations;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private FinishReason finishReason;

    @Column(nullable = false)
    private Instant joinedAt = Instant.now();

    private Instant finishedAt;

    protected ExamParticipantEntity() {}

    public ExamParticipantEntity(ExamEntity exam, String token, String name, String questionOrder, String optionOrders) {
        this.exam = exam;
        this.token = token;
        this.name = name;
        this.questionOrder = questionOrder;
        this.optionOrders = optionOrders;
    }

    public List<Long> questionIds() {
        return Arrays.stream(questionOrder.split(",")).filter(s -> !s.isBlank()).map(Long::valueOf).toList();
    }

    /** i-savol uchun: ekrandagi o'rin -> asl variant indeksi. */
    public int[] optionOrder(int questionPosition) {
        String perm = optionOrders.split(";")[questionPosition];
        return perm.chars().map(c -> c - '0').toArray();
    }

    public boolean isFinished() { return "FINISHED".equals(status); }

    public void finish(FinishReason reason, Instant now) {
        if (isFinished()) return;
        this.status = "FINISHED";
        this.finishReason = reason;
        this.finishedAt = now;
    }

    public void setScore(int answered, int correct) {
        this.answeredCount = answered;
        this.correctCount = correct;
    }

    public int addViolation() { return ++violations; }

    public Long getId() { return id; }
    public ExamEntity getExam() { return exam; }
    public String getToken() { return token; }
    public String getName() { return name; }
    public String getStatus() { return status; }
    public int getCorrectCount() { return correctCount; }
    public int getAnsweredCount() { return answeredCount; }
    public int getViolations() { return violations; }
    public FinishReason getFinishReason() { return finishReason; }
    public Instant getJoinedAt() { return joinedAt; }
    public Instant getFinishedAt() { return finishedAt; }
}
