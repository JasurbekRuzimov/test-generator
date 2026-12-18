package uz.testgenerator;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import uz.testgenerator.domain.UserEntity;
import uz.testgenerator.repo.UserRepository;
import uz.testgenerator.security.AppUserPrincipal;
import uz.testgenerator.service.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OnboardingAndTemplatesTest {

    @Autowired MockMvc mvc;
    @Autowired UserService userService;
    @Autowired UserRepository userRepository;
    @Autowired TestFileParser parser;
    @Autowired TestImportService importService;
    @Autowired GenerationService generationService;

    @Test
    void newUserSeesTourUntilSkipped() throws Exception {
        UserEntity ali = userService.register("Ali Valiyev", "ali@example.com", "secret123");
        var asAli = user(AppUserPrincipal.of(ali));

        mvc.perform(get("/dashboard").with(asAli))
            .andExpect(content().string(containsString("x-data=\"tour\"")))
            .andExpect(content().string(containsString("1 daqiqalik tanishuv")));
        mvc.perform(get("/tests/import").with(asAli))
            .andExpect(content().string(containsString("Yo'riqnoma: testni 3 qadamda yuklang")));

        mvc.perform(post("/onboarding/tour/done").with(asAli).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(post("/onboarding/hints/import-guide/dismiss").with(asAli).with(csrf())).andExpect(status().isNoContent());

        mvc.perform(get("/dashboard").with(asAli))
            .andExpect(content().string(not(containsString("x-data=\"tour\""))));
        mvc.perform(get("/tests/import").with(asAli))
            .andExpect(content().string(not(containsString("Yo'riqnoma: testni 3 qadamda yuklang"))))
            .andExpect(content().string(containsString("Shablon fayllar")));

        // "?" menyusidan qayta boshlash
        mvc.perform(post("/onboarding/restart").with(asAli).with(csrf())).andExpect(redirectedUrl("/dashboard"));
        mvc.perform(get("/dashboard").with(asAli)).andExpect(content().string(containsString("x-data=\"tour\"")));

        mvc.perform(post("/onboarding/hints/unknown/dismiss").with(asAli).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/onboarding/tour/done").with(asAli)).andExpect(status().isForbidden()); // CSRF'siz
    }

    @Test
    void checklistTracksProgressAndGenerateHintsShowOnceTourIsDone() throws Exception {
        UserEntity ali = userService.register("Ali", "ali2@example.com", "secret123");
        var asAli = user(AppUserPrincipal.of(ali));
        var file = new MockMultipartFile("file", "t.xlsx", "application/octet-stream", new TemplateFileService().xlsx());
        var test = importService.importAndSave("Shablon", file, ali.getId());

        mvc.perform(get("/dashboard").with(asAli))
            .andExpect(content().string(containsString("Boshlash ro'yxati</h2>")))
            .andExpect(content().string(containsString("4 ta qadamdan 2 tasi bajarildi.")));

        // Tur tugamaguncha generatsiya maslahatlari chiqmaydi
        mvc.perform(get("/generate").with(asAli)).andExpect(content().string(not(containsString("Hammasini yashirish"))));
        mvc.perform(post("/onboarding/tour/done").with(asAli).with(csrf()));
        mvc.perform(get("/generate").with(asAli)).andExpect(content().string(containsString("Hammasini yashirish")));

        var gen = generationService.generate(ali.getId(), test.getId(), 5, 1, true, true, 1L);
        mvc.perform(get("/generations/" + gen.getId() + "/download/1").with(asAli)).andExpect(status().isOk());
        assertThat(userRepository.findById(ali.getId()).orElseThrow().isPdfDownloaded()).isTrue();

        // Hammasi bajarildi: ro'yxat yo'qoladi
        mvc.perform(get("/dashboard").with(asAli))
            .andExpect(content().string(not(containsString("Boshlash ro'yxati</h2>"))));
    }

    @Test
    void templatesAreDownloadableAndImportCleanly() throws Exception {
        byte[] docx = mvc.perform(get("/files/shablon.docx"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Disposition", containsString("examaker-shablon.docx")))
            .andReturn().getResponse().getContentAsByteArray();
        byte[] xlsx = mvc.perform(get("/files/shablon.xlsx"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();

        var fromDocx = parser.parse(new MockMultipartFile("file", "s.docx", null, docx));
        assertThat(fromDocx.errors()).isEmpty();
        assertThat(fromDocx.questions()).hasSize(TemplateFileService.SAMPLES.size());
        assertThat(fromDocx.questions().get(3).correctIndex()).isEqualTo(2);

        var fromXlsx = parser.parse(new MockMultipartFile("file", "s.xlsx", null, xlsx));
        assertThat(fromXlsx.errors()).isEmpty();
        assertThat(fromXlsx.questions()).hasSize(TemplateFileService.SAMPLES.size());
        assertThat(fromXlsx.questions().get(0).options()).containsExactly("Samarqand", "Toshkent", "Buxoro", "Xiva");
        assertThat(fromXlsx.questions().get(4).correctIndex()).isEqualTo(3);
    }

    @Test
    void xlsxErrorsPointToTheRow() throws Exception {
        try (var wb = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var sh = wb.createSheet();
            String[][] rows = {
                {"Savol", "A", "B", "C", "D", "Javob"},
                {"2+2?", "3", "4", "5", "6", "B"},
                {"Bo'sh variant", "1", "", "3", "4", "A"},
                {"Javobsiz", "1", "2", "3", "4", "E"},
            };
            for (int r = 0; r < rows.length; r++) {
                var row = sh.createRow(r);
                for (int c = 0; c < 6; c++) row.createCell(c).setCellValue(rows[r][c]);
            }
            wb.write(out);
            var parsed = parser.parseXlsx(new ByteArrayInputStream(out.toByteArray()));
            assertThat(parsed.questions()).hasSize(1);
            assertThat(parsed.errors()).containsExactly("3-qator: B varianti bo'sh.",
                "4-qator: \"Javob\" ustunida A, B, C yoki D bo'lishi kerak.");
        }
    }

    @Test
    void docxWithWordAutoLetterListIsRead() throws Exception {
        try (var doc = new XWPFDocument(); var out = new ByteArrayOutputStream()) {
            var abs = org.openxmlformats.schemas.wordprocessingml.x2006.main.CTAbstractNum.Factory.newInstance();
            abs.setAbstractNumId(java.math.BigInteger.ZERO);
            var lvl = abs.addNewLvl();
            lvl.setIlvl(java.math.BigInteger.ZERO);
            lvl.addNewNumFmt().setVal(org.openxmlformats.schemas.wordprocessingml.x2006.main.STNumberFormat.UPPER_LETTER);
            lvl.addNewLvlText().setVal("%1)");
            var numbering = doc.createNumbering();
            var absId = numbering.addAbstractNum(new org.apache.poi.xwpf.usermodel.XWPFAbstractNum(abs));
            var numId = numbering.addNum(absId);

            doc.createParagraph().createRun().setText("Mavzu: matematika");
            doc.createParagraph().createRun().setText("Q: 2+2?");
            for (String o : new String[]{"3", "4", "5", "6"}) {
                var p = doc.createParagraph();
                p.setNumID(numId);
                p.setNumILvl(java.math.BigInteger.ZERO);
                p.createRun().setText(o);
            }
            doc.createParagraph().createRun().setText("ANS: B");
            doc.write(out);

            var parsed = parser.parse(new MockMultipartFile("file", "w.docx", null, out.toByteArray()));
            assertThat(parsed.errors()).isEmpty();
            assertThat(parsed.questions()).singleElement()
                .satisfies(q -> assertThat(q.options()).containsExactly("3", "4", "5", "6"));
        }
    }

    @Test
    void txtHeadingBlocksAreIgnored() throws Exception {
        String txt = "Fizika, 9-sinf\n---\nQ: 1+1?\nA) 1\nB) 2\nC) 3\nD) 4\nANS: B\n";
        var parsed = parser.parse(new MockMultipartFile("file", "t.txt", null, txt.getBytes(StandardCharsets.UTF_8)));
        assertThat(parsed.errors()).isEmpty();
        assertThat(parsed.questions()).hasSize(1);
    }
}
