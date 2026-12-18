package uz.testgenerator.domain;

import jakarta.persistence.*;

import java.time.Instant;

/** Anti-cheating jurnali: to'liq ekrandan chiqish, oynani almashtirish va h.k. */
@Entity
@Table(name = "exam_events")
public class ExamEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "participant_id")
    private ExamParticipantEntity participant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ExamEventType type;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected ExamEventEntity() {}

    public ExamEventEntity(ExamParticipantEntity participant, ExamEventType type) {
        this.participant = participant;
        this.type = type;
    }

    public Long getId() { return id; }
    public ExamParticipantEntity getParticipant() { return participant; }
    public ExamEventType getType() { return type; }
    public Instant getCreatedAt() { return createdAt; }
}
