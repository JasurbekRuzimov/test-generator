package uz.testgenerator;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import uz.testgenerator.domain.SheetTemplate;
import uz.testgenerator.domain.TestEntity;
import uz.testgenerator.domain.UserEntity;
import uz.testgenerator.repo.GenerationRepository;
import uz.testgenerator.repo.SheetSettingsRepository;
import uz.testgenerator.security.AppUserPrincipal;
import uz.testgenerator.service.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SheetTemplatesTest {

    @Autowired MockMvc mvc;
    @Autowired UserService userService;
    @Autowired TestImportService importService;
    @Autowired PlanService planService;
    @Autowired GenerationRepository generationRepository;
    @Autowired SheetSettingsRepository sheetSettingsRepository;

    UserEntity teacher;
    TestEntity test;
    RequestPostProcessor asTeacher;

    @BeforeEach
    void setUp() throws Exception {
        teacher = userService.register("Ustoz", "sheet@example.com", "secret123");
        var file = new MockMultipartFile("file", "t.xlsx", null, new TemplateFileService().xlsx());
        test = importService.importAndSave("Umumiy", file, teacher.getId());
        asTeacher = user(AppUserPrincipal.of(teacher));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder generate(String template) {
        return post("/generate").with(asTeacher).with(csrf())
            .param("testId", test.getId().toString())
            .param("questionCount", "3")
            .param("variantCount", "2")
            .param("template", template)
            .param("schoolName", "145-maktab")
            .param("fontSize", "11")
            .param("columns", "2")
            .param("optionLayout", "GRID")
            .param("_studentFields", "on").param("studentFields", "on")
            .param("_answerSheet", "on").param("answerSheet", "on")
            .param("_keyInVariant", "on")
            .param("_remember", "on").param("remember", "on");
    }

    @Test
    void generatePageShowsTemplatePickerAndPreviewPane() throws Exception {
        mvc.perform(get("/generate").with(asTeacher))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Varaq shabloni")))
            .andExpect(content().string(containsString("Ixcham 2 ustun")))
            .andExpect(content().string(containsString("Jonli ko'rinish")))
            .andExpect(content().string(containsString("/generate/thumbnail/olympiad")));
    }

    @Test
    void freeUserCannotGenerateWithProTemplate() throws Exception {
        mvc.perform(generate("MODERN"))
            .andExpect(redirectedUrl("/generate"))
            .andExpect(flash().attribute("toastError", containsString("faqat Pro")));
        assertThat(generationRepository.countByTestOwnerId(teacher.getId())).isZero();
    }

    @Test
    void freeTemplateIsGeneratedAndSettingsRememberedWithoutProExtras() throws Exception {
        mvc.perform(generate("COMPACT")).andExpect(status().is3xxRedirection());
        var gen = generationRepository.findAll().stream()
            .filter(g -> g.getTest().getId().equals(test.getId())).findFirst().orElseThrow();
        assertThat(gen.getTemplate()).isEqualTo(SheetTemplate.COMPACT);

        var saved = sheetSettingsRepository.findById(teacher.getId()).orElseThrow();
        assertThat(saved.getTemplate()).isEqualTo(SheetTemplate.COMPACT);
        assertThat(saved.getSchoolName()).isEqualTo("145-maktab");
        assertThat(saved.getFontSize()).isEqualTo(11);
        assertThat(saved.isAnswerSheet()).as("Free tarifda javoblar varaqasi o'chadi").isFalse();

        mvc.perform(get("/generate").with(asTeacher))
            .andExpect(content().string(containsString("value=\"145-maktab\"")))
            .andExpect(content().string(containsString("data-template=\"COMPACT\"")));
    }

    @Test
    void proUserGeneratesOlympiadAndDownloadsMergedPdfAndKey() throws Exception {
        planService.grantPro(teacher.getId(), 1);
        String location = mvc.perform(generate("OLYMPIAD"))
            .andExpect(status().is3xxRedirection())
            .andReturn().getResponse().getRedirectedUrl();
        String genId = location.substring(location.lastIndexOf('/') + 1);

        mvc.perform(get("/generations/" + genId).with(asTeacher))
            .andExpect(content().string(containsString("Olimpiada + javoblar varaqasi")));
        mvc.perform(get("/generations/" + genId + "/download/all").with(asTeacher))
            .andExpect(status().isOk())
            .andExpect(content().contentType("application/pdf"));
        mvc.perform(get("/generations/" + genId + "/download/key").with(asTeacher))
            .andExpect(status().isOk())
            .andExpect(content().contentType("application/pdf"));

        var other = userService.register("Boshqa", "other-sheet@example.com", "secret123");
        mvc.perform(get("/generations/" + genId + "/download/all").with(user(AppUserPrincipal.of(other))))
            .andExpect(status().isNotFound());
    }

    @Test
    void previewReturnsPageImageAndLabels() throws Exception {
        mvc.perform(post("/generate/preview").with(asTeacher).with(csrf())
                .param("testId", test.getId().toString())
                .param("questionCount", "3")
                .param("template", "OLYMPIAD")
                .param("page", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.image", startsWith("data:image/png;base64,")))
            .andExpect(jsonPath("$.page").value(1))
            .andExpect(jsonPath("$.labels", hasItem("Javoblar varaqasi")));

        var other = userService.register("Boshqa", "other-preview@example.com", "secret123");
        mvc.perform(post("/generate/preview").with(user(AppUserPrincipal.of(other))).with(csrf())
                .param("testId", test.getId().toString()))
            .andExpect(status().isBadRequest());
    }

    @Test
    void thumbnailsArePublicPngs() throws Exception {
        mvc.perform(get("/generate/thumbnail/modern").with(asTeacher))
            .andExpect(status().isOk())
            .andExpect(content().contentType("image/png"));
        mvc.perform(get("/generate/thumbnail/nope").with(asTeacher)).andExpect(status().isNotFound());
    }

    @Test
    void logoUploadIsProOnlyAndValidated() throws Exception {
        MockMultipartFile png = new MockMultipartFile("logo", "logo.png", "image/png", pngBytes());
        mvc.perform(multipart("/generate/logo").file(png).with(asTeacher).with(csrf()))
            .andExpect(status().isForbidden());

        planService.grantPro(teacher.getId(), 1);
        mvc.perform(multipart("/generate/logo")
                .file(new MockMultipartFile("logo", "x.png", "image/png", "not an image".getBytes()))
                .with(asTeacher).with(csrf()))
            .andExpect(status().isBadRequest());
        mvc.perform(multipart("/generate/logo").file(png).with(asTeacher).with(csrf()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ok").value(true));
        assertThat(sheetSettingsRepository.findById(teacher.getId()).orElseThrow().hasLogo()).isTrue();

        // Logo bilan Zamonaviy shablon chiziladi
        mvc.perform(generate("MODERN")).andExpect(status().is3xxRedirection());

        mvc.perform(post("/generate/logo/delete").with(asTeacher).with(csrf())).andExpect(status().isOk());
        assertThat(sheetSettingsRepository.findById(teacher.getId()).orElseThrow().hasLogo()).isFalse();
    }

    private static byte[] pngBytes() throws Exception {
        BufferedImage img = new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
