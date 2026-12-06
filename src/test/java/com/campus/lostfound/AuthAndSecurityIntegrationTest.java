package com.campus.lostfound;

import com.campus.lostfound.dto.RegisterRequest;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();

        User student = new User("Alice Student", "alice@campus.edu",
                passwordEncoder.encode("StudentPass123"), Role.STUDENT);
        User faculty = new User("Dr. Bob Faculty", "bob@campus.edu",
                passwordEncoder.encode("FacultyPass123"), Role.FACULTY);
        User admin = new User("Campus Admin", "admin@campus.edu",
                passwordEncoder.encode("AdminPass123"), Role.ADMIN);
        User suspended = new User("Suspended User", "suspended@campus.edu",
                passwordEncoder.encode("SuspPass123"), Role.STUDENT);
        suspended.setEnabled(false);

        userRepository.save(student);
        userRepository.save(faculty);
        userRepository.save(admin);
        userRepository.save(suspended);
    }

    @Test
    void registersStudentWithBCryptHashedPasswordAndRejectsDuplicateEmail() throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setName("Charlie Parker");
        req.setEmail("charlie@campus.edu");
        req.setPassword("SecurePass123");
        req.setConfirmPassword("SecurePass123");
        req.setRole(Role.STUDENT);
        req.setDepartment("Physics");

        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());

        User saved = userRepository.findByEmail("charlie@campus.edu").orElseThrow();
        assertThat(saved.getPassword()).isNotEqualTo("SecurePass123");
        assertThat(passwordEncoder.matches("SecurePass123", saved.getPassword())).isTrue();

        // Duplicate registration must fail with 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsSelfRegistrationAsAdmin() throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setName("Sneaky Admin");
        req.setEmail("sneaky@campus.edu");
        req.setPassword("SecurePass123");
        req.setConfirmPassword("SecurePass123");
        req.setRole(Role.ADMIN);

        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    void loginSucceedsForValidUserAndRejectsInvalidOrSuspendedUsers() throws Exception {
        mockMvc.perform(formLogin("/login").user("email", "alice@campus.edu").password("StudentPass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        mockMvc.perform(formLogin("/login").user("email", "admin@campus.edu").password("AdminPass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/dashboard"));

        mockMvc.perform(formLogin("/login").user("email", "alice@campus.edu").password("WrongPassword"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error=true"));

        mockMvc.perform(formLogin("/login").user("email", "suspended@campus.edu").password("SuspPass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?disabled=true"));
    }

    @Test
    void unauthenticatedApiCallsReturn401InsteadOfLoginRedirect() throws Exception {
        mockMvc.perform(get("/api/admin/dashboard")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/claims/my")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithUserDetails("alice@campus.edu")
    void studentCannotAccessAdminRoutes() throws Exception {
        mockMvc.perform(get("/admin/dashboard")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/dashboard"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
        mockMvc.perform(get("/api/admin/claims")).andExpect(status().isForbidden());
        mockMvc.perform(get("/verify/sometoken")).andExpect(status().isForbidden());
    }

    @Test
    @WithUserDetails("bob@campus.edu")
    void facultyCannotAccessAdminRoutes() throws Exception {
        mockMvc.perform(get("/admin/users")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users")).andExpect(status().isForbidden());
    }

    @Test
    @WithUserDetails("admin@campus.edu")
    void adminCanAccessAdminDashboardAndApi() throws Exception {
        mockMvc.perform(get("/admin/dashboard")).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/dashboard")).andExpect(status().isOk());
    }
}
