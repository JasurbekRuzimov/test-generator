package uz.testgenerator;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import uz.testgenerator.domain.UserEntity;
import uz.testgenerator.repo.UserRepository;
import uz.testgenerator.security.AppUserPrincipal;
import uz.testgenerator.service.GenerationService;
import uz.testgenerator.service.TestImportService;
import uz.testgenerator.service.UserService;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SignUpAndOwnershipTest {

    private static final String SAMPLE = """
        Q: 2 + 2 = ?
        A) 3
        B) 4
        C) 5
        D) 6
        ANS: B
        ---
        Q: Java'da massiv indeksi qayerdan boshlanadi?
        A) 1
        B) 0
        C) -1
        D) 2
        ANS: B
        ---
        """;

    @Autowired MockMvc mvc;
    @Autowired UserService userService;
    @Autowired UserRepository userRepository;
    @Autowired TestImportService importService;
    @Autowired GenerationService generationService;

    @Test
    void landingAndAuthPagesArePublic() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Bepul boshlash")));
        mvc.perform(get("/login")).andExpect(status().isOk());
        mvc.perform(get("/register")).andExpect(status().isOk());
        mvc.perform(get("/privacy")).andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Maxfiylik siyosati")));
        mvc.perform(get("/terms")).andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Foydalanish shartlari")));
        mvc.perform(get("/dashboard")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void registerCreatesUserAndLogsIn() throws Exception {
        var result = mvc.perform(post("/register").with(csrf())
                .param("fullName", "Ali Valiyev")
                .param("email", "Ali@Example.com")
                .param("password", "secret123"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/dashboard?welcome=true"))
            .andExpect(authenticated().withUsername("ali@example.com"))
            .andReturn();

        UserEntity saved = userRepository.findByEmailIgnoreCase("ali@example.com").orElseThrow();
        assertThat(saved.getFullName()).isEqualTo("Ali Valiyev");
        assertThat(saved.getPasswordHash()).isNotEqualTo("secret123");

        // Sessiya saqlangan: keyingi so'rovda dashboard ochiladi
        var session = (MockHttpSession) result.getRequest().getSession();
        mvc.perform(get("/dashboard").session(session))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Salom, Ali!")));

        // Email bilan login ham ishlaydi
        mvc.perform(formLogin("/login").user("ali@example.com").password("secret123"))
            .andExpect(authenticated());
    }

    @Test
    void registerRejectsDuplicateEmailAndShortPassword() throws Exception {
        userService.register("Bor User", "taken@example.com", "secret123");

        mvc.perform(post("/register").with(csrf())
                .param("fullName", "Boshqa")
                .param("email", "TAKEN@example.com")
                .param("password", "123"))
            .andExpect(status().isOk())
            .andExpect(view().name("auth/register"))
            .andExpect(model().attributeHasFieldErrors("form", "email", "password"))
            .andExpect(unauthenticated());

        assertThat(userRepository.count()).isEqualTo(2); // admin + taken
    }

    @Test
    void usersSeeOnlyTheirOwnTestsAndGenerations() throws Exception {
        UserEntity alice = userService.register("Alice", "alice@example.com", "secret123");
        UserEntity bob = userService.register("Bob", "bob@example.com", "secret123");

        var file = new MockMultipartFile("file", "t.txt", "text/plain", SAMPLE.getBytes(StandardCharsets.UTF_8));
        var test = importService.importAndSave("Alice testi", file, alice.getId());
        var gen = generationService.generate(alice.getId(), test.getId(), 2, 2, true, true, 42L);

        var asAlice = user(AppUserPrincipal.of(alice));
        var asBob = user(AppUserPrincipal.of(bob));

        mvc.perform(get("/tests").with(asAlice))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Alice testi")));
        mvc.perform(get("/tests").with(asBob))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Alice testi"))));

        mvc.perform(get("/generations/" + gen.getId()).with(asAlice)).andExpect(status().isOk());
        mvc.perform(get("/generations/" + gen.getId()).with(asBob)).andExpect(status().isNotFound());
        mvc.perform(get("/generations/" + gen.getId() + "/download/1").with(asAlice))
            .andExpect(status().isOk()).andExpect(content().contentType("application/pdf"));
        mvc.perform(get("/generations/" + gen.getId() + "/download/1").with(asBob)).andExpect(status().isNotFound());

        // Bob Alice'ning testidan generatsiya qila olmaydi
        mvc.perform(post("/generate").with(asBob).with(csrf())
                .param("testId", test.getId().toString())
                .param("questionCount", "2")
                .param("variantCount", "1"))
            .andExpect(status().isNotFound());
    }

    @Test
    void adminPagesAreForAdminsOnlyAndBlockedUsersCannotLogIn() throws Exception {
        UserEntity alice = userService.register("Alice", "alice@example.com", "secret123");
        UserEntity admin = userRepository.findByUsernameIgnoreCase("admin").orElseThrow();

        mvc.perform(get("/admin/users").with(user(AppUserPrincipal.of(alice)))).andExpect(status().isForbidden());
        mvc.perform(get("/admin/users").with(user(AppUserPrincipal.of(admin))))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("alice@example.com")));

        mvc.perform(post("/admin/users/" + alice.getId() + "/block").with(user(AppUserPrincipal.of(admin))).with(csrf()))
            .andExpect(status().is3xxRedirection());

        mvc.perform(formLogin("/login").user("alice@example.com").password("secret123"))
            .andExpect(unauthenticated())
            .andExpect(redirectedUrl("/login?blocked=true"));

        // Seed qilingan admin login qila oladi
        mvc.perform(formLogin("/login").user("admin").password("admin123")).andExpect(authenticated());
    }
}
