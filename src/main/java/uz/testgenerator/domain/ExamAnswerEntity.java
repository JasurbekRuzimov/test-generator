package uz.testgenerator.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "exam_answers")
public class ExamAnswerEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "participant_id")
    private ExamParticipantEntity participant;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    /** Asl variant indeksi (0..3), aralashtirishdan qat'i nazar. */
    @Column(nullable = false)
    private int selectedIndex;

    @Column(nullable = false)
    private boolean correct;

    @Column(nullable = false)
    private Instant answeredAt = Instant.now();

    protected ExamAnswerEntity() {}

    public ExamAnswerEntity(ExamParticipantEntity participant, Long questionId, int selectedIndex, boolean correct) {
        this.participant = participant;
        this.questionId = questionId;
        this.selectedIndex = selectedIndex;
        this.correct = correct;
    }

    public void change(int selectedIndex, boolean correct) {
        this.selectedIndex = selectedIndex;
        this.correct = correct;
        this.answeredAt = Instant.now();
    }

    public Long getId() { return id; }
    public ExamParticipantEntity getParticipant() { return participant; }
    public Long getQuestionId() { return questionId; }
    public int getSelectedIndex() { return selectedIndex; }
    public boolean isCorrect() { return correct; }
    public Instant getAnsweredAt() { return answeredAt; }
}
