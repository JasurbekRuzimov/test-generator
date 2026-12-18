package uz.testgenerator.ai;

import jakarta.persistence.*;
import uz.testgenerator.domain.UserEntity;

import java.time.Instant;

/** Har bir AI chaqiruvi: oylik limit va xarajatni kuzatish uchun. */
@Entity
@Table(name = "ai_requests")
public class AiRequestEntity {

    /** GENERATE va MORE oylik limitga kiradi, REGENERATE (bitta savolni qayta yaratish) kirmaydi. */
    public enum Kind { GENERATE, MORE, REGENERATE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private UserEntity owner;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "draft_id")
    private AiDraftEntity draft;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Kind kind;

    @Column(nullable = false)
    private boolean deep;

    @Column(nullable = false, length = 60)
    private String model;

    @Column(name = "input_tokens", nullable = false)
    private long inputTokens;

    @Column(name = "output_tokens", nullable = false)
    private long outputTokens;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected AiRequestEntity() {}

    public AiRequestEntity(UserEntity owner, AiDraftEntity draft, Kind kind, boolean deep, String model,
                           long inputTokens, long outputTokens) {
        this.owner = owner;
        this.draft = draft;
        this.kind = kind;
        this.deep = deep;
        this.model = model;
        this.inputTokens = inputTokens;
        this.outputTokens = outputTokens;
    }

    public Long getId() { return id; }
    public Kind getKind() { return kind; }
    public boolean isDeep() { return deep; }
    public String getModel() { return model; }
    public long getInputTokens() { return inputTokens; }
    public long getOutputTokens() { return outputTokens; }
    public Instant getCreatedAt() { return createdAt; }
}
