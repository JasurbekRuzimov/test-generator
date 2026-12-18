package uz.testgenerator.domain;

import jakarta.persistence.*;

import java.time.Duration;
import java.time.Instant;

@Entity
@Table(name = "exams")
public class ExamEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private UserEntity owner;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "test_id")
    private TestEntity test;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, length = 6)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExamStatus status = ExamStatus.LOBBY;

    @Column(nullable = false)
    private int questionCount;

    @Column(nullable = false)
    private int durationMinutes;

    @Column(nullable = false)
    private boolean shuffleQuestions;

    @Column(nullable = false)
    private boolean shuffleOptions;

    @Column(nullable = false)
    private int maxViolations;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant startedAt;

    private Instant finishedAt;

    protected ExamEntity() {}

    public ExamEntity(UserEntity owner, TestEntity test, String title, String code, int questionCount,
                      int durationMinutes, boolean shuffleQuestions, boolean shuffleOptions, int maxViolations) {
        this.owner = owner;
        this.test = test;
        this.title = title;
        this.code = code;
        this.questionCount = questionCount;
        this.durationMinutes = durationMinutes;
        this.shuffleQuestions = shuffleQuestions;
        this.shuffleOptions = shuffleOptions;
        this.maxViolations = maxViolations;
    }

    /** Test tugashi kerak bo'lgan vaqt (boshlanmagan bo'lsa null). */
    public Instant getDeadline() {
        return startedAt == null ? null : startedAt.plus(Duration.ofMinutes(durationMinutes));
    }

    public boolean isExpired(Instant now) {
        return status == ExamStatus.LIVE && getDeadline() != null && !now.isBefore(getDeadline());
    }

    public void start(Instant now) {
        this.status = ExamStatus.LIVE;
        this.startedAt = now;
    }

    public void finish(Instant now) {
        this.status = ExamStatus.FINISHED;
        this.finishedAt = now;
    }

    public Long getId() { return id; }
    public UserEntity getOwner() { return owner; }
    public TestEntity getTest() { return test; }
    public String getTitle() { return title; }
    public String getCode() { return code; }
    public ExamStatus getStatus() { return status; }
    public int getQuestionCount() { return questionCount; }
    public int getDurationMinutes() { return durationMinutes; }
    public boolean isShuffleQuestions() { return shuffleQuestions; }
    public boolean isShuffleOptions() { return shuffleOptions; }
    public int getMaxViolations() { return maxViolations; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
}
