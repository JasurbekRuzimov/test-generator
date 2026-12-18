package uz.testgenerator.domain;

import jakarta.persistence.*;

import java.time.Instant;

/** Pro uchun to'lov. Hozircha faqat MANUAL (admin beradi); Click/Payme shu jadvaldan foydalanadi. */
@Entity
@Table(name = "payments")
public class PaymentEntity {

    public enum Provider { MANUAL, CLICK, PAYME }
    public enum Status { PENDING, PAID, CANCELLED, FAILED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private UserEntity user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Provider provider;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @Column(nullable = false)
    private int months;

    @Column(name = "amount_uzs", nullable = false)
    private long amountUzs;

    /** To'lov tizimidagi tranzaksiya id'si. */
    private String externalId;

    @Column(length = 500)
    private String note;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant paidAt;

    protected PaymentEntity() {}

    public PaymentEntity(UserEntity user, Provider provider, int months, long amountUzs, String note) {
        this.user = user;
        this.provider = provider;
        this.months = months;
        this.amountUzs = amountUzs;
        this.note = note;
    }

    public void markPaid(Instant now, String externalId) {
        this.status = Status.PAID;
        this.paidAt = now;
        if (externalId != null) this.externalId = externalId;
    }

    public void setStatus(Status status) { this.status = status; }

    public Long getId() { return id; }
    public UserEntity getUser() { return user; }
    public Provider getProvider() { return provider; }
    public Status getStatus() { return status; }
    public int getMonths() { return months; }
    public long getAmountUzs() { return amountUzs; }
    public String getExternalId() { return externalId; }
    public String getNote() { return note; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getPaidAt() { return paidAt; }
}
