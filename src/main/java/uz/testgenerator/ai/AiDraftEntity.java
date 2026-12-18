package uz.testgenerator.ai;

import jakarta.persistence.*;
import uz.testgenerator.domain.TestEntity;
import uz.testgenerator.domain.UserEntity;

import java.time.Instant;

/** AI tuzgan savollar qoralamasi. O'qituvchi tekshirib "Testga saqlash" bosguncha testga aylanmaydi. */
@Entity
@Table(name = "ai_drafts")
public class AiDraftEntity {

    public enum Status { READY, SAVED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private UserEntity owner;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AiSource source;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(length = 100)
    private String grade;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AiDifficulty difficulty;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AiLanguage language;

    @Column(nullable = false)
    private boolean deep;

    @Column(name = "prompt_text", columnDefinition = "text")
    private String promptText;

    @Column(name = "questions_json", nullable = false, columnDefinition = "text")
    private String questionsJson;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status = Status.READY;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "saved_test_id")
    private TestEntity savedTest;

    @Column(nullable = false)
    private int regenerations;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected AiDraftEntity() {}

    public AiDraftEntity(UserEntity owner, AiSource source, String title, String grade, AiDifficulty difficulty,
                         AiLanguage language, boolean deep, String promptText, String questionsJson) {
        this.owner = owner;
        this.source = source;
        this.title = title;
        this.grade = grade;
        this.difficulty = difficulty;
        this.language = language;
        this.deep = deep;
        this.promptText = promptText;
        this.questionsJson = questionsJson;
    }

    public Long getId() { return id; }
    public UserEntity getOwner() { return owner; }
    public AiSource getSource() { return source; }
    public String getTitle() { return title; }
    public String getGrade() { return grade; }
    public AiDifficulty getDifficulty() { return difficulty; }
    public AiLanguage getLanguage() { return language; }
    public boolean isDeep() { return deep; }
    public String getPromptText() { return promptText; }
    public String getQuestionsJson() { return questionsJson; }
    public void setQuestionsJson(String questionsJson) { this.questionsJson = questionsJson; }
    public Status getStatus() { return status; }
    public TestEntity getSavedTest() { return savedTest; }
    public int getRegenerations() { return regenerations; }
    public void incrementRegenerations() { this.regenerations++; }
    public Instant getCreatedAt() { return createdAt; }

    public void markSaved(TestEntity test) {
        this.status = Status.SAVED;
        this.savedTest = test;
    }
}
