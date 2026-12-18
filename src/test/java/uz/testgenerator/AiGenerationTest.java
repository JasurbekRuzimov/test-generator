package uz.testgenerator;

import com.lowagie.text.Document;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.PdfWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import uz.testgenerator.ai.*;
import uz.testgenerator.domain.TestEntity;
import uz.testgenerator.domain.UserEntity;
import uz.testgenerator.payment.PaymentService;
import uz.testgenerator.repo.TestRepository;
import uz.testgenerator.security.AppUserPrincipal;
import uz.testgenerator.service.TemplateFileService;
import uz.testgenerator.service.TestImportService;
import uz.testgenerator.service.UserService;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AiGenerationTest {

    /** Haqiqiy API o'rniga: so'rovlarni yozib oladi va oldindan berilgan savollarni qaytaradi. */
    static class FakeGenerator implements AiQuestionGenerator {
        boolean configured = true;
        final List<Request> requests = new ArrayList<>();

        @Override public boolean isConfigured() { return configured; }

        @Override
        public Result generate(Request request) {
            requests.add(request);
            List<RawQuestion> out = new ArrayList<>();
            int n = requests.size();
            for (int i = 0; i < request.questionCount(); i++) {
                String text = i == 0 ? "Fotosintez qayerda sodir bo'ladi?"
                    : "Hujayraning " + n + "-" + i + " organoidi qanday vazifani bajaradi?";
                out.add(new RawQuestion(text,
                    List.of("Mitoxondriya " + i, "Xloroplast " + i, "Ribosoma " + i, "Yadro " + i), 1, "easy"));
            }
            // Noto'g'ri tuzilgan savol: 3 ta variant, tashlab yuborilishi kerak
            out.add(new RawQuestion("Buzuq savol", List.of("a", "b", "c"), 0, "easy"));
            return new Result(out, request.deep() ? "claude-sonnet-5-5" : "claude-haiku-5-5", 1000, 2000);
        }
    }

    @TestConfiguration
    static class Config {
        @Bean @Primary
        FakeGenerator fakeGenerator() { return new FakeGenerator(); }
    }

    @Autowired MockMvc mvc;
    @Autowired UserService userService;
    @Autowired AiService aiService;
    @Autowired FakeGenerator fake;
    @Autowired PaymentService paymentService;
    @Autowired TestImportService importService;
    @Autowired TestRepository testRepository;
    @Autowired AiDraftRepository draftRepository;

    UserEntity teacher;
    RequestPostProcessor asTeacher;

    @BeforeEach
    void setUp() {
        fake.requests.clear();
        fake.configured = true;
        teacher = userService.register("Ustoz", "ai-ustoz@example.com", "secret123");
        asTeacher = user(AppUserPrincipal.of(teacher));
    }

    private AiService.GenerateCommand topic(int count) {
        return new AiService.GenerateCommand(AiSource.TOPIC, "Biologiya", "Fotosintez", null, null, null, "7-sinf",
            count, AiDifficulty.MIXED, AiLanguage.UZ_LATN, false);
    }

    @Test
    void generatesDraftFromTopicAndShowsItForReview() throws Exception {
        mvc.perform(get("/ai").with(asTeacher))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Savollarni yaratish")))
            .andExpect(content().string(containsString("0 / 3")));

        String location = mvc.perform(post("/ai/generate").with(asTeacher).with(csrf())
                .param("source", "TOPIC").param("subject", "Biologiya").param("topic", "Fotosintez")
                .param("count", "5").param("difficulty", "MIXED").param("language", "UZ_LATN"))
            .andExpect(status().is3xxRedirection())
            .andReturn().getResponse().getRedirectedUrl();
        assertThat(location).startsWith("/ai/drafts/");

        var request = fake.requests.get(0);
        assertThat(request.deep()).isFalse();
        assertThat(request.userText()).contains("Topic: Fotosintez", "Subject: Biologiya", "Uzbek in the Latin script", "exactly 5 questions");

        AiDraftEntity draft = draftRepository.findAll().get(0);
        List<AiQuestion> questions = aiService.questions(draft);
        assertThat(questions).hasSize(5).allSatisfy(q -> {
            assertThat(q.options()).hasSize(4);
            assertThat(q.correct()).isEqualTo(1);
        });

        mvc.perform(get(location).with(asTeacher))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Savollarni tekshiring")))
            .andExpect(content().string(containsString("Xloroplast 0")))
            .andExpect(content().string(not(containsString("Buzuq savol"))));

        assertThat(aiService.quota(teacher.getId()).used()).isEqualTo(1);
    }

    @Test
    void freePlanHasMonthlyLimitAndNoFilesOrDeepMode() throws Exception {
        for (int i = 0; i < 3; i++) aiService.generate(teacher.getId(), topic(2));
        assertThat(aiService.quota(teacher.getId()).limitReached()).isTrue();
        assertThatThrownBy(() -> aiService.generate(teacher.getId(), topic(2)))
            .isInstanceOf(AiGenerationException.class).hasMessageContaining("3 ta AI so'rov");

        mvc.perform(post("/ai/generate").with(asTeacher).with(csrf()).param("source", "TOPIC").param("topic", "X").param("count", "2"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("3 ta AI so&#39;rov")));

        UserEntity other = userService.register("Boshqa", "ai-other@example.com", "secret123");
        assertThatThrownBy(() -> aiService.generate(other.getId(), topic(21)))
            .hasMessageContaining("20 gacha");
        assertThatThrownBy(() -> aiService.generate(other.getId(), new AiService.GenerateCommand(AiSource.TOPIC, null, "X",
            null, null, null, null, 5, AiDifficulty.EASY, AiLanguage.RU, true)))
            .hasMessageContaining("Chuqur rejim faqat Pro");
        var pdf = new MockMultipartFile("file", "kitob.pdf", "application/pdf", pdf(3));
        assertThatThrownBy(() -> aiService.generate(other.getId(), new AiService.GenerateCommand(AiSource.FILE, null, null,
            null, pdf, null, null, 5, AiDifficulty.EASY, AiLanguage.EN, false)))
            .hasMessageContaining("Pro tarifda");
        assertThat(fake.requests).hasSize(3);
    }

    @Test
    void proCanUseDeepModeAndPdfPageRange() throws Exception {
        paymentService.grantManually(teacher.getId(), 1, null);
        var pdf = new MockMultipartFile("file", "kitob.pdf", "application/pdf", pdf(5));

        var draft = aiService.generate(teacher.getId(), new AiService.GenerateCommand(AiSource.FILE, "Biologiya", "Qon aylanish",
            null, pdf, "2-4", null, 30, AiDifficulty.HARD, AiLanguage.UZ_CYRL, true));

        var request = fake.requests.get(0);
        assertThat(request.deep()).isTrue();
        assertThat(request.attachment().mediaType()).isEqualTo("application/pdf");
        assertThat(new PdfReader(request.attachment().data()).getNumberOfPages()).isEqualTo(3);
        assertThat(request.userText()).contains("attached document", "Qon aylanish", "Cyrillic");
        assertThat(draft.getTitle()).isEqualTo("Biologiya · Qon aylanish");

        var quota = aiService.quota(teacher.getId());
        assertThat(quota.deepUsed()).isEqualTo(1);
        assertThat(quota.limit()).isEqualTo(100);

        assertThatThrownBy(() -> aiService.generate(teacher.getId(), new AiService.GenerateCommand(AiSource.FILE, null, null,
            null, pdf, "4-9", null, 5, AiDifficulty.EASY, AiLanguage.EN, false)))
            .hasMessageContaining("5 bet bor");
    }

    @Test
    void savesReviewedQuestionsAsNewTestAndThenOpensGeneration() throws Exception {
        var draft = aiService.generate(teacher.getId(), topic(3));
        String payload = """
            [{"text":"Tahrirlangan savol?","options":["A1","B1","C1","D1"],"correct":3,"difficulty":"hard"},
             {"text":"Ikkinchi savol?","options":["A2","B2","C2","D2"],"correct":0,"difficulty":"easy"}]""";

        mvc.perform(post("/ai/drafts/" + draft.getId() + "/save").with(asTeacher).with(csrf())
                .param("payload", payload).param("mode", "new").param("title", "Fotosintez (AI)").param("next", "pdf"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrlPattern("/generate?testId=*"))
            .andExpect(flash().attribute("toastSuccess", containsString("2 ta savol")));

        TestEntity test = testRepository.findAll().stream().filter(t -> t.getTitle().equals("Fotosintez (AI)")).findFirst().orElseThrow();
        assertThat(test.getOwner().getId()).isEqualTo(teacher.getId());
        assertThat(test.getQuestions()).hasSize(2);
        assertThat(test.getQuestions().get(0).getCorrectIndex()).isEqualTo(3);
        assertThat(test.getQuestions().get(0).getOptions()).extracting("text").containsExactly("A1", "B1", "C1", "D1");

        assertThat(draftRepository.findById(draft.getId()).orElseThrow().getStatus()).isEqualTo(AiDraftEntity.Status.SAVED);
        mvc.perform(post("/ai/drafts/" + draft.getId() + "/save").with(asTeacher).with(csrf())
                .param("payload", payload).param("title", "Yana"))
            .andExpect(flash().attribute("toastError", containsString("allaqachon")));
    }

    @Test
    void appendsToExistingTestAndRejectsOtherUsersTests() throws Exception {
        var file = new MockMultipartFile("file", "t.xlsx", null, new TemplateFileService().xlsx());
        TestEntity existing = importService.importAndSave("Biologiya 7-sinf", file, teacher.getId());
        int before = existing.getQuestions().size();
        var draft = aiService.generate(teacher.getId(), topic(2));

        aiService.save(teacher.getId(), draft.getId(), aiService.questions(draft), null, existing.getId());
        assertThat(testRepository.findById(existing.getId()).orElseThrow().getQuestions()).hasSize(before + 2);

        UserEntity other = userService.register("Boshqa", "ai-other2@example.com", "secret123");
        var otherDraft = aiService.generate(other.getId(), topic(1));
        assertThatThrownBy(() -> aiService.save(other.getId(), otherDraft.getId(), aiService.questions(otherDraft), null, existing.getId()))
            .hasMessageContaining("Test topilmadi");
        // Boshqa foydalanuvchining qoralamasi ko'rinmaydi
        mvc.perform(get("/ai/drafts/" + otherDraft.getId()).with(asTeacher)).andExpect(status().isNotFound());
    }

    @Test
    void moreCountsTowardLimitButSingleRegenerationDoesNot() throws Exception {
        var draft = aiService.generate(teacher.getId(), topic(2));

        mvc.perform(post("/ai/drafts/" + draft.getId() + "/regenerate").with(asTeacher).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Savol\",\"hint\":\"harder\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.question.options.length()").value(4));
        assertThat(fake.requests.get(1).userText()).contains("harder", "already exist");
        assertThat(aiService.quota(teacher.getId()).used()).isEqualTo(1);

        mvc.perform(post("/ai/drafts/" + draft.getId() + "/more").with(asTeacher).with(csrf()))
            .andExpect(status().isOk())
            // 5 tadan bittasi qoralamadagi savolni takrorlaydi va tashlab yuboriladi
            .andExpect(jsonPath("$.questions.length()").value(4));
        assertThat(aiService.quota(teacher.getId()).used()).isEqualTo(2);
        assertThat(aiService.questions(draftRepository.findById(draft.getId()).orElseThrow())).hasSize(6);

        aiService.generate(teacher.getId(), topic(1));
        mvc.perform(post("/ai/drafts/" + draft.getId() + "/more").with(asTeacher).with(csrf()))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.error").value(containsString("3 ta AI so'rov")));
    }

    @Test
    void warnsAboutQuestionsSimilarToTeachersExistingOnes() throws Exception {
        var file = new MockMultipartFile("file", "t.txt", "text/plain",
            "Q: Fotosintez qayerda sodir bo‘ladi?\nA) a\nB) b\nC) c\nD) d\nANS: B\n".getBytes());
        importService.importAndSave("Eski test", file, teacher.getId());

        var draft = aiService.generate(teacher.getId(), topic(2));
        var questions = aiService.questions(draft);
        assertThat(questions.get(0).similarTo()).isEqualTo("Eski test");
        assertThat(questions.get(1).similarTo()).isNull();
    }

    @Test
    void showsNotConnectedNoticeWithoutApiKey() throws Exception {
        fake.configured = false;
        mvc.perform(get("/ai").with(asTeacher))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("AI hali ulanmagan")));
        assertThatThrownBy(() -> aiService.generate(teacher.getId(), topic(2))).hasMessageContaining("ANTHROPIC_API_KEY");
    }

    @Test
    void landingAndPricingMentionAi() throws Exception {
        mvc.perform(get("/"))
            .andExpect(content().string(containsString("AI test tuzib beradi")))
            .andExpect(content().string(containsString("oyiga <span>3</span> ta so'rov")));
        mvc.perform(get("/dashboard").with(asTeacher))
            .andExpect(content().string(containsString("AI bilan yaratish")));
    }

    private static byte[] pdf(int pages) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document();
        PdfWriter.getInstance(doc, out);
        doc.open();
        for (int i = 1; i <= pages; i++) {
            doc.add(new Paragraph("Bet " + i));
            if (i < pages) doc.newPage();
        }
        doc.close();
        return out.toByteArray();
    }
}
