package uz.testgenerator.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "users")
public class UserEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Login uchun ishlatiladi. Email bilan ro'yxatdan o'tganlarda email bilan bir xil. */
    @Column(nullable = false, unique = true, length = 100)
    private String username;

    @Column(unique = true)
    private String email;

    @Column(nullable = false, length = 150)
    private String fullName;

    /** Faqat Google orqali kirganlarda null bo'ladi. */
    @Column(length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.USER;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AuthProvider provider = AuthProvider.LOCAL;

    /** Google akkauntining "sub" identifikatori. */
    @Column(unique = true)
    private String googleSub;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** Birinchi kirishdagi tanishuv turi tugatilgan yoki o'tkazib yuborilgan. */
    @Column(name = "onboarding_tour_done", nullable = false)
    private boolean onboardingTourDone = false;

    /** Yopilgan yo'riqnomalar kalitlari, vergul bilan ajratilgan. */
    @Column(name = "dismissed_hints", nullable = false, length = 500)
    private String dismissedHints = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Plan plan = Plan.FREE;

    /** Pro tugash vaqti. Pro bo'lib, null bo'lsa: muddatsiz. */
    private Instant proUntil;

    /** Kamida bitta PDF yuklab olingan ("Boshlash ro'yxati" uchun). */
    @Column(name = "pdf_downloaded", nullable = false)
    private boolean pdfDownloaded = false;

    public UserEntity() {}

    public UserEntity(String username, String email, String fullName, String passwordHash, Role role, AuthProvider provider) {
        this.username = username;
        this.email = email;
        this.fullName = fullName;
        this.passwordHash = passwordHash;
        this.role = role;
        this.provider = provider;
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public AuthProvider getProvider() { return provider; }
    public String getGoogleSub() { return googleSub; }
    public void setGoogleSub(String googleSub) { this.googleSub = googleSub; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public Instant getCreatedAt() { return createdAt; }
    public boolean isAdmin() { return role == Role.ADMIN; }
    public boolean isOnboardingTourDone() { return onboardingTourDone; }
    public void setOnboardingTourDone(boolean onboardingTourDone) { this.onboardingTourDone = onboardingTourDone; }
    public String getDismissedHints() { return dismissedHints; }
    public void setDismissedHints(String dismissedHints) { this.dismissedHints = dismissedHints; }
    public Instant getProUntil() { return proUntil; }
    public void setProUntil(Instant proUntil) { this.proUntil = proUntil; }
    public Plan getPlan() { return plan; }
    public void setPlan(Plan plan) { this.plan = plan; }
    public boolean isPdfDownloaded() { return pdfDownloaded; }
    public void setPdfDownloaded(boolean pdfDownloaded) { this.pdfDownloaded = pdfDownloaded; }
}
