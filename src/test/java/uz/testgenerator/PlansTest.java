package uz.testgenerator;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import uz.testgenerator.domain.PaymentEntity;
import uz.testgenerator.domain.Plan;
import uz.testgenerator.domain.TestEntity;
import uz.testgenerator.domain.UserEntity;
import uz.testgenerator.payment.PaymentService;
import uz.testgenerator.repo.PaymentRepository;
import uz.testgenerator.repo.UserRepository;
import uz.testgenerator.security.AppUserPrincipal;
import uz.testgenerator.service.*;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PlansTest {

    @Autowired MockMvc mvc;
    @Autowired UserService userService;
    @Autowired UserRepository userRepository;
    @Autowired TestImportService importService;
    @Autowired GenerationService generationService;
    @Autowired PlanService planService;
    @Autowired PaymentService paymentService;
    @Autowired PaymentRepository paymentRepository;

    UserEntity teacher;
    TestEntity test;

    @BeforeEach
    void setUp() throws Exception {
        teacher = userService.register("Ustoz", "ustoz@example.com", "secret123");
        var file = new MockMultipartFile("file", "t.xlsx", null, new TemplateFileService().xlsx());
        test = importService.importAndSave("Umumiy", file, teacher.getId());
    }

    private void generate() throws Exception {
        generationService.generate(teacher.getId(), test.getId(), 2, 1, false, false, 1L);
    }

    @Test
    void freePlanAllowsFifteenGenerationsPerMonth() throws Exception {
        for (int i = 0; i < 15; i++) generate();
        assertThat(planService.info(teacher.getId()).remaining()).isZero();
        assertThatThrownBy(this::generate).isInstanceOf(PlanService.GenerationLimitException.class);

        var asTeacher = user(AppUserPrincipal.of(teacher));
        mvc.perform(post("/generate").with(asTeacher).with(csrf())
                .param("testId", test.getId().toString()).param("questionCount", "2").param("variantCount", "1"))
            .andExpect(redirectedUrl("/generate"))
            .andExpect(flash().attribute("toastError", containsString("15 ta generatsiya")));
        mvc.perform(get("/generate").with(asTeacher))
            .andExpect(content().string(containsString("bepul generatsiya tugadi")));

        // Pro'da cheklov yo'q
        paymentService.grantManually(teacher.getId(), 1, null);
        generate();
        assertThat(planService.info(teacher.getId()).pro()).isTrue();
    }

    @Test
    void adminGrantsAndRevokesProAndPaymentIsRecorded() throws Exception {
        UserEntity admin = userRepository.findByUsernameIgnoreCase("admin").orElseThrow();
        var asAdmin = user(AppUserPrincipal.of(admin));

        mvc.perform(post("/admin/users/" + teacher.getId() + "/pro").with(asAdmin).with(csrf()).param("months", "1"))
            .andExpect(redirectedUrl("/admin/users"));
        UserEntity u = userRepository.findById(teacher.getId()).orElseThrow();
        assertThat(u.getPlan()).isEqualTo(Plan.PRO);
        assertThat(Duration.between(Instant.now(), u.getProUntil()).toDays()).isBetween(27L, 31L);
        assertThat(paymentRepository.findByUserIdOrderByCreatedAtDesc(teacher.getId()))
            .singleElement()
            .satisfies(p -> {
                assertThat(p.getProvider()).isEqualTo(PaymentEntity.Provider.MANUAL);
                assertThat(p.getStatus()).isEqualTo(PaymentEntity.Status.PAID);
                assertThat(p.getAmountUzs()).isEqualTo(49_000);
            });

        // Uzaytirish amaldagi muddat oxiridan hisoblanadi
        Instant firstUntil = u.getProUntil();
        mvc.perform(post("/admin/users/" + teacher.getId() + "/pro").with(asAdmin).with(csrf()).param("months", "3"));
        assertThat(userRepository.findById(teacher.getId()).orElseThrow().getProUntil()).isAfter(firstUntil.plus(Duration.ofDays(85)));

        mvc.perform(get("/admin/users").with(asAdmin))
            .andExpect(content().string(containsString("Pro foydalanuvchilar")));

        // Pro bo'lgach onlayn imtihon ochiladi
        mvc.perform(get("/exams").with(user(AppUserPrincipal.of(teacher))))
            .andExpect(content().string(containsString("Yangi imtihon")));

        mvc.perform(post("/admin/users/" + teacher.getId() + "/pro/revoke").with(asAdmin).with(csrf()));
        assertThat(planService.isPro(teacher.getId())).isFalse();

        // Oddiy foydalanuvchi Pro bera olmaydi
        mvc.perform(post("/admin/users/" + teacher.getId() + "/pro").with(user(AppUserPrincipal.of(teacher))).with(csrf()).param("months", "12"))
            .andExpect(status().isForbidden());
    }

    @Test
    void expiredProFallsBackToFreeAndPaymentsAreIdempotent() {
        planService.grantPro(teacher.getId(), 1);
        userRepository.findById(teacher.getId()).orElseThrow().setProUntil(Instant.now().minusSeconds(60));
        assertThat(planService.isPro(teacher.getId())).isFalse();

        var pending = paymentService.createPending(teacher.getId(), PaymentEntity.Provider.CLICK, 1);
        paymentService.markPaid(pending.getId(), "click-123");
        Instant until = userRepository.findById(teacher.getId()).orElseThrow().getProUntil();
        paymentService.markPaid(pending.getId(), "click-123");
        assertThat(userRepository.findById(teacher.getId()).orElseThrow().getProUntil()).isEqualTo(until);
        assertThat(planService.isPro(teacher.getId())).isTrue();
    }

    @Test
    void pricingIsShownOnLandingAndPricingPage() throws Exception {
        mvc.perform(get("/")).andExpect(content().string(containsString("49 000")));
        mvc.perform(get("/pricing")).andExpect(redirectedUrl("/#tariflar"));
        mvc.perform(get("/pricing").with(user(AppUserPrincipal.of(teacher))))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Joriy tarif")))
            .andExpect(content().string(containsString("Click · tez orada")));
        mvc.perform(get("/dashboard").with(user(AppUserPrincipal.of(teacher))))
            .andExpect(content().string(containsString("0 / 15")));
    }
}
