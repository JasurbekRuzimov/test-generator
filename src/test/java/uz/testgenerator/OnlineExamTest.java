package uz.testgenerator;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import uz.testgenerator.domain.*;
import uz.testgenerator.repo.ExamParticipantRepository;
import uz.testgenerator.repo.UserRepository;
import uz.testgenerator.security.AppUserPrincipal;
import uz.testgenerator.service.*;

import java.io.ByteArrayInputStream;
import java.time.ZoneId;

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
class OnlineExamTest {

    @Autowired MockMvc mvc;
    @Autowired UserService userService;
    @Autowired UserRepository userRepository;
    @Autowired TestImportService importService;
    @Autowired ExamService examService;
    @Autowired ExamParticipantRepository participantRepository;

    UserEntity teacher;
    TestEntity test;

    @BeforeEach
    void setUp() throws Exception {
        teacher = userService.register("Ustoz", "ustoz@example.com", "secret123");
        var file = new MockMultipartFile("file", "t.xlsx", null, new TemplateFileService().xlsx());
        test = importService.importAndSave("Umumiy bilim", file, teacher.getId());
    }

    private void makePro() {
        teacher.setPlan(Plan.PRO);
        userRepository.flush();
    }

    @Test
    void onlineExamIsProOnly() throws Exception {
        var asTeacher = user(AppUserPrincipal.of(teacher));
        mvc.perform(get("/exams").with(asTeacher))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Pro tarifga o")));
        mvc.perform(post("/exams").with(asTeacher).with(csrf()).param("testId", test.getId().toString()))
            .andExpect(redirectedUrl("/exams"));
        assertThatThrownBy(() -> examService.create(teacher.getId(), test.getId(), null, 5, 10, true, true))
            .isInstanceOf(PlanService.ProRequiredException.class);
    }

    @Test
    void fullExamFlowWithRankingAndAnalysis() throws Exception {
        makePro();
        ExamEntity exam = examService.create(teacher.getId(), test.getId(), "Oraliq", 5, 10, true, true);
        assertThat(exam.getCode()).matches("\\d{6}");
        assertThat(exam.getStatus()).isEqualTo(ExamStatus.LOBBY);

        // Talabalar login qilmasdan qo'shiladi
        String aziz = joinToken(exam.getCode(), "Aziz Toshev");
        String laylo = joinToken(exam.getCode(), "Laylo Karimova");

        // Boshlanmaguncha savollar berilmaydi
        assertThat(examService.questions(aziz)).isEmpty();
        examService.start(exam.getId(), teacher.getId());

        var qs = examService.questions(aziz);
        assertThat(qs).hasSize(5);
        // To'g'ri javob brauzerga yuborilmaydi
        mvc.perform(get("/play/" + aziz + "/questions"))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("correct"))));

        // Aziz hammasiga to'g'ri javob beradi, Laylo bittasiga
        answerAll(aziz, true);
        var layloQs = examService.questions(laylo);
        answer(laylo, layloQs.get(0).id(), true);

        mvc.perform(post("/play/" + aziz + "/submit").with(csrf()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.finished").value(true))
            .andExpect(jsonPath("$.correct").value(5));

        examService.finish(exam.getId(), teacher.getId());
        var view = examService.live(exam.getId(), teacher.getId(), ZoneId.of("Asia/Tashkent"));
        assertThat(view.status()).isEqualTo(ExamStatus.FINISHED);
        assertThat(view.ranking()).extracting(ExamService.RankRow::name).containsExactly("Aziz Toshev", "Laylo Karimova");
        assertThat(view.ranking().get(0).percent()).isEqualTo(100);
        assertThat(view.ranking().get(1).finishReason()).isEqualTo(FinishReason.CLOSED);
        assertThat(view.questions()).isNotEmpty();

        // Talaba o'z o'rnini ko'radi
        assertThat(examService.state(laylo).rank()).isEqualTo(2);

        // Kod bir martalik: tugagan imtihonga qo'shilib bo'lmaydi
        assertThatThrownBy(() -> examService.join(exam.getCode(), "Kech qolgan"))
            .isInstanceOf(ExamService.JoinException.class);

        // Excel eksport
        byte[] xlsx = mvc.perform(get("/exams/" + exam.getId() + "/results.xlsx").with(user(AppUserPrincipal.of(teacher))))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertThat(wb.getSheet("Natijalar").getRow(3).getCell(1).getStringCellValue()).isEqualTo("Aziz Toshev");
            assertThat(wb.getSheet("Savollar tahlili")).isNotNull();
        }
    }

    @Test
    void threeViolationsFinishTheTestAndTeacherSeesIt() throws Exception {
        makePro();
        ExamEntity exam = examService.create(teacher.getId(), test.getId(), null, 5, 10, false, false);
        String token = joinToken(exam.getCode(), "Sardor");
        examService.start(exam.getId(), teacher.getId());

        mvc.perform(post("/play/" + token + "/event").with(csrf()).param("type", "COPY_ATTEMPT"))
            .andExpect(jsonPath("$.violations").value(0));
        examService.event(token, ExamEventType.FULLSCREEN_EXIT);
        examService.event(token, ExamEventType.TAB_HIDDEN);
        mvc.perform(post("/play/" + token + "/event").with(csrf()).param("type", "FULLSCREEN_EXIT"))
            .andExpect(jsonPath("$.finished").value(true))
            .andExpect(jsonPath("$.finishReason").value("VIOLATIONS"));

        // Yakunlangandan keyin javob qabul qilinmaydi
        long qid = test.getQuestions().get(0).getId();
        examService.answer(token, qid, 0);
        assertThat(participantRepository.findByToken(token).orElseThrow().getAnsweredCount()).isZero();

        var view = examService.live(exam.getId(), teacher.getId(), ZoneId.systemDefault());
        assertThat(view.ranking().get(0).finishReason()).isEqualTo(FinishReason.VIOLATIONS);
        assertThat(view.alerts()).hasSize(3);

        mvc.perform(get("/exams/" + exam.getId() + "/live").with(user(AppUserPrincipal.of(teacher))))
            .andExpect(jsonPath("$.ranking[0].finishReason").value("VIOLATIONS"))
            .andExpect(jsonPath("$.alerts.length()").value(3));
    }

    @Test
    void joinValidatesCodeAndNameAndOthersCannotSeeExam() throws Exception {
        makePro();
        ExamEntity exam = examService.create(teacher.getId(), test.getId(), null, 5, 10, true, true);

        mvc.perform(get("/join")).andExpect(status().isOk()).andExpect(content().string(containsString("Imtihonga kirish")));
        mvc.perform(post("/join").with(csrf()).param("code", "12345").param("name", "Ali"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("6 ta raqamdan")));
        mvc.perform(post("/join").with(csrf()).param("code", exam.getCode()).param("name", " "))
            .andExpect(content().string(containsString("Ism va familiyangizni")));
        mvc.perform(post("/join").with(csrf()).param("code", exam.getCode()).param("name", "Ali Valiyev"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrlPattern("/play/*"));

        UserEntity other = userService.register("Boshqa", "boshqa@example.com", "secret123");
        other.setPlan(Plan.PRO);
        mvc.perform(get("/exams/" + exam.getId()).with(user(AppUserPrincipal.of(other)))).andExpect(status().isNotFound());
        mvc.perform(get("/exams/" + exam.getId()).with(user(AppUserPrincipal.of(teacher))))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString(exam.getCode().substring(0, 3))));
    }

    private String joinToken(String code, String name) {
        return examService.join(code, name).getToken();
    }

    private void answerAll(String token, boolean correct) {
        for (var q : examService.questions(token)) answer(token, q.id(), correct);
    }

    /** Ekrandagi qaysi variant to'g'riligini topib, to'g'ri yoki noto'g'ri javob beradi. */
    private void answer(String token, long questionId, boolean correct) {
        var p = participantRepository.findByToken(token).orElseThrow();
        int pos = p.questionIds().indexOf(questionId);
        int[] perm = p.optionOrder(pos);
        int correctOriginal = test.getQuestions().stream().filter(q -> q.getId() == questionId).findFirst().orElseThrow().getCorrectIndex();
        for (int d = 0; d < perm.length; d++) {
            if ((perm[d] == correctOriginal) == correct) {
                examService.answer(token, questionId, d);
                return;
            }
        }
    }
}
