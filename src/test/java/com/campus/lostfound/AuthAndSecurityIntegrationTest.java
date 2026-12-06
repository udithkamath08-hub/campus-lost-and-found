package com.campus.lostfound;

import com.campus.lostfound.dto.RegisterRequest;
import com.campus.lostfound.model.OtpPurpose;
import com.campus.lostfound.model.OtpVerification;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.repository.AuditLogRepository;
import com.campus.lostfound.repository.AuthorizedDirectoryRepository;
import com.campus.lostfound.repository.OtpVerificationRepository;
import com.campus.lostfound.repository.UserRepository;
import com.campus.lostfound.service.InstitutionalDirectoryService;
import com.campus.lostfound.service.OtpService;
import com.campus.lostfound.service.RateLimitingService;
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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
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
    private AuthorizedDirectoryRepository directoryRepository;

    @Autowired
    private OtpVerificationRepository otpRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private InstitutionalDirectoryService directoryService;

    @Autowired
    private OtpService otpService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User admin;
    private User security;

    @BeforeEach
    void setUp() {
        auditLogRepository.deleteAll();
        otpRepository.deleteAll();
        directoryRepository.deleteAll();
        userRepository.deleteAll();

        User student = new User("Alice Student", "alice.cs23@bmsce.ac.in",
                passwordEncoder.encode("StudentPass123"), Role.STUDENT);
        student.setUsn("1BM23CS001");
        student.setDepartment("CSE");
        student.setAcademicYear("3rd Year");

        User faculty = new User("Dr. Bob Faculty", "bob.ece@bmsce.ac.in",
                passwordEncoder.encode("FacultyPass123"), Role.FACULTY);
        faculty.setEmployeeId("EMP001");
        faculty.setDepartment("ECE");

        admin = new User("BMSCE Admin", "admin@bmsce.ac.in",
                passwordEncoder.encode("AdminPass123"), Role.ADMIN);

        security = new User("Campus Security", "security@bmsce.ac.in",
                passwordEncoder.encode("SecurityPass123"), Role.CAMPUS_SECURITY);

        User suspended = new User("Suspended User", "suspended.me23@bmsce.ac.in",
                passwordEncoder.encode("SuspPass123"), Role.STUDENT);
        suspended.setUsn("1BM23ME099");
        suspended.setEnabled(false);

        userRepository.save(student);
        userRepository.save(faculty);
        userRepository.save(admin);
        userRepository.save(security);
        userRepository.save(suspended);
    }

    @Test
    void rejectsOutsiderEmailDomainWithExactRestrictionMessage() throws Exception {
        RegisterRequest outsider = new RegisterRequest();
        outsider.setName("External Visitor");
        outsider.setEmail("outsider@gmail.com");
        outsider.setPassword("SecurePass123");
        outsider.setConfirmPassword("SecurePass123");
        outsider.setRole(Role.STUDENT);
        outsider.setDepartment("CSE");
        outsider.setAcademicYear("2nd Year");

        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(outsider)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(InstitutionalDirectoryService.RESTRICTED_ACCESS_MSG));
    }

    @Test
    void studentRegistrationWorksWithoutUsnRequiresEmailOtpAndSupportsMultipleStudents() throws Exception {
        directoryService.addDirectoryEntry(Role.STUDENT, null,
                "charlie.cs23@bmsce.ac.in", "Charlie Parker", "CSE");

        RegisterRequest req = new RegisterRequest();
        req.setName("Charlie Parker");
        req.setEmail("charlie.cs23@bmsce.ac.in");
        req.setPassword("SecurePass123");
        req.setConfirmPassword("SecurePass123");
        req.setRole(Role.STUDENT);
        req.setDepartment("CSE");
        req.setAcademicYear("3rd Year");

        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.approvalStatus").value("PENDING_EMAIL_OTP"));

        User saved = userRepository.findByEmail("charlie.cs23@bmsce.ac.in").orElseThrow();
        assertThat(saved.getUsn()).isNull();
        assertThat(passwordEncoder.matches("SecurePass123", saved.getPassword())).isTrue();
        assertThat(saved.isEmailVerified()).isFalse();

        // Unverified student MUST NOT log in
        mockMvc.perform(formLogin("/login").user("email", "charlie.cs23@bmsce.ac.in").password("SecurePass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?unverified=true"));

        // Duplicate email registration must fail with 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isConflict());

        // Second student registering WITHOUT USN (not in directory) also succeeds -> PENDING_ADMIN_APPROVAL after OTP
        RegisterRequest secondStudent = new RegisterRequest();
        secondStudent.setName("Meera Iyer");
        secondStudent.setEmail("meera.ec23@bmsce.ac.in");
        secondStudent.setPassword("SecurePass123");
        secondStudent.setConfirmPassword("SecurePass123");
        secondStudent.setRole(Role.STUDENT);
        secondStudent.setDepartment("ECE");
        secondStudent.setAcademicYear("2nd Year");

        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(secondStudent)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.approvalStatus").value("PENDING_EMAIL_OTP"));

        User savedMeera = userRepository.findByEmail("meera.ec23@bmsce.ac.in").orElseThrow();
        assertThat(savedMeera.getUsn()).isNull();
        OtpVerification meeraOtp = otpRepository.findTopByUserIdAndPurposeOrderByCreatedAtDesc(
                savedMeera.getId(), OtpPurpose.EMAIL_VERIFICATION).orElseThrow();
        meeraOtp.setOtpHash(otpService.hashCode("556677"));
        otpRepository.save(meeraOtp);

        mockMvc.perform(post("/api/auth/verify-email-otp")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "meera.ec23@bmsce.ac.in",
                                "otp", "556677"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.emailVerified").value(true))
                .andExpect(jsonPath("$.data.approvalStatus").value("PENDING_ADMIN_APPROVAL"));

        // Admin-assisted student verification -> login succeeds
        mockMvc.perform(post("/api/admin/users/" + savedMeera.getId() + "/approve")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(admin)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remarks\":\"Verified BMSCE student via admin review.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approvalStatus").value("APPROVED"));

        mockMvc.perform(formLogin("/login").user("email", "meera.ec23@bmsce.ac.in").password("SecurePass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        // Verify directory student's email OTP -> auto-APPROVED -> login succeeds
        OtpVerification otp = otpRepository.findTopByUserIdAndPurposeOrderByCreatedAtDesc(
                saved.getId(), OtpPurpose.EMAIL_VERIFICATION).orElseThrow();
        otp.setOtpHash(otpService.hashCode("246810"));
        otpRepository.save(otp);

        mockMvc.perform(post("/api/auth/verify-email-otp")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "charlie.cs23@bmsce.ac.in",
                                "otp", "246810"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.emailVerified").value(true))
                .andExpect(jsonPath("$.data.directoryVerified").value(true))
                .andExpect(jsonPath("$.data.approvalStatus").value("APPROVED"));

        mockMvc.perform(formLogin("/login").user("email", "charlie.cs23@bmsce.ac.in").password("SecurePass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    void studentWebFormSignupWithoutUsnThenOtpVerificationAndLoginSucceeds() throws Exception {
        directoryService.addDirectoryEntry(Role.STUDENT, null,
                "rohan.ise24@bmsce.ac.in", "Rohan Kulkarni", "ISE");

        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("role", "STUDENT")
                        .param("name", "Rohan Kulkarni")
                        .param("email", "rohan.ise24@bmsce.ac.in")
                        .param("department", "ISE")
                        .param("academicYear", "2nd Year")
                        .param("password", "RohanPass123")
                        .param("confirmPassword", "RohanPass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/verify-email?email=rohan.ise24@bmsce.ac.in"));

        User rohan = userRepository.findByEmail("rohan.ise24@bmsce.ac.in").orElseThrow();
        OtpVerification otp = otpRepository.findTopByUserIdAndPurposeOrderByCreatedAtDesc(
                rohan.getId(), OtpPurpose.EMAIL_VERIFICATION).orElseThrow();
        otp.setOtpHash(otpService.hashCode("778899"));
        otpRepository.save(otp);

        mockMvc.perform(post("/verify-email")
                        .with(csrf())
                        .param("email", "rohan.ise24@bmsce.ac.in")
                        .param("otp", "778899"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?verified=true"));

        mockMvc.perform(formLogin("/login")
                        .user("email", "rohan.ise24@bmsce.ac.in")
                        .password("RohanPass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    void facultyNotInDirectoryRequiresAdminManualApprovalBeforeLogin() throws Exception {
        RegisterRequest facReq = new RegisterRequest();
        facReq.setName("Prof. Ananya Rao");
        facReq.setEmail("ananya.ise@bmsce.ac.in");
        facReq.setPassword("FacultyPass123");
        facReq.setConfirmPassword("FacultyPass123");
        facReq.setRole(Role.FACULTY);
        facReq.setEmployeeId("FAC202");
        facReq.setDepartment("ISE");

        mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(facReq)))
                .andExpect(status().isCreated());

        User saved = userRepository.findByEmail("ananya.ise@bmsce.ac.in").orElseThrow();
        OtpVerification otp = otpRepository.findTopByUserIdAndPurposeOrderByCreatedAtDesc(
                saved.getId(), OtpPurpose.EMAIL_VERIFICATION).orElseThrow();
        otp.setOtpHash(otpService.hashCode("112233"));
        otpRepository.save(otp);

        mockMvc.perform(post("/api/auth/verify-email-otp")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "ananya.ise@bmsce.ac.in",
                                "otp", "112233"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approvalStatus").value("PENDING_ADMIN_APPROVAL"));

        // Blocked until Admin approves
        mockMvc.perform(formLogin("/login").user("email", "ananya.ise@bmsce.ac.in").password("FacultyPass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?pending_approval=true"));

        // Admin approves
        mockMvc.perform(post("/api/admin/users/" + saved.getId() + "/approve")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(admin)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remarks\":\"Verified against HR faculty roster.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approvalStatus").value("APPROVED"));

        mockMvc.perform(formLogin("/login").user("email", "ananya.ise@bmsce.ac.in").password("FacultyPass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    void rejectsSelfRegistrationAsAdminOrCampusSecurityAndEnforcesRoleAccess() throws Exception {
        for (Role restricted : new Role[]{Role.ADMIN, Role.CAMPUS_SECURITY}) {
            RegisterRequest req = new RegisterRequest();
            req.setName("Sneaky User");
            req.setEmail("sneaky" + restricted.name() + "@bmsce.ac.in");
            req.setPassword("SecurePass123");
            req.setConfirmPassword("SecurePass123");
            req.setRole(restricted);
            req.setDepartment("Security");

            mockMvc.perform(post("/api/auth/register")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isForbidden());
        }

        // CAMPUS_SECURITY can inspect claims & admin dashboard, but NOT manage users
        mockMvc.perform(get("/api/admin/claims")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(security))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/users")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(security))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/users")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(security))))
                .andExpect(status().isForbidden());
    }

    @Test
    void otpExpiryAndRateLimitingWorkCorrectly() throws Exception {
        User bob = userRepository.findByEmail("bob.ece@bmsce.ac.in").orElseThrow();
        OtpVerification expiredOtp = new OtpVerification();
        expiredOtp.setUserId(bob.getId());
        expiredOtp.setTarget(bob.getEmail());
        expiredOtp.setPurpose(OtpPurpose.EMAIL_VERIFICATION);
        expiredOtp.setOtpHash(otpService.hashCode("999888"));
        expiredOtp.setExpiresAt(Instant.now().minus(5, ChronoUnit.MINUTES));
        otpRepository.save(expiredOtp);

        mockMvc.perform(post("/api/auth/verify-email-otp")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", bob.getEmail(),
                                "otp", "999888"
                        ))))
                .andExpect(status().isBadRequest());

        RateLimitingService localLimiter = new RateLimitingService(true, 2, 300);
        localLimiter.checkLimit("10.0.0.50");
        localLimiter.checkLimit("10.0.0.50");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> localLimiter.checkLimit("10.0.0.50"))
                .isInstanceOf(com.campus.lostfound.exception.RateLimitExceededException.class);
    }

    @Test
    void loginRedirectsToSafeNextUrlAfterEmailMatchSignInAndBlocksSuspendedUsers() throws Exception {
        mockMvc.perform(formLogin("/login")
                        .user("email", "alice.cs23@bmsce.ac.in")
                        .password("StudentPass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        mockMvc.perform(formLogin("/login")
                        .user("email", "suspended.me23@bmsce.ac.in")
                        .password("SuspPass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?disabled=true"));
    }

    @Test
    void unauthenticatedApiCallsReturn401AndStudentCannotAccessAdminRoutes() throws Exception {
        mockMvc.perform(get("/api/admin/dashboard")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/claims/my")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithUserDetails("alice.cs23@bmsce.ac.in")
    void studentCannotAccessAdminRoutes() throws Exception {
        mockMvc.perform(get("/admin/dashboard")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/dashboard")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/emails")).andExpect(status().isForbidden());
    }

    @Test
    void legacyNonInstitutionalAdminEmailStillLogsInCleanly() throws Exception {
        User legacyAdmin = new User();
        legacyAdmin.setName("Udith Admin");
        legacyAdmin.setEmail("udithkamath08@gmail.com");
        legacyAdmin.setPassword(passwordEncoder.encode("AdminPass123"));
        legacyAdmin.setRole(Role.ADMIN);
        legacyAdmin.setEnabled(true);
        // Simulate pre-upgrade MongoDB document where emailVerified was not yet set
        legacyAdmin.setEmailVerified(false);
        userRepository.save(legacyAdmin);

        mockMvc.perform(formLogin("/login")
                        .user("email", "udithkamath08@gmail.com")
                        .password("AdminPass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/dashboard"));
    }
}
