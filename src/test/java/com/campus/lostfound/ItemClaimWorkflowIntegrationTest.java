package com.campus.lostfound;

import com.campus.lostfound.dto.ClaimDecisionRequest;
import com.campus.lostfound.dto.ClaimRequest;
import com.campus.lostfound.dto.ItemRequest;
import com.campus.lostfound.model.AuditLog;
import com.campus.lostfound.model.Claim;
import com.campus.lostfound.model.ClaimStatus;
import com.campus.lostfound.model.CustodyType;
import com.campus.lostfound.model.EmailNotification;
import com.campus.lostfound.model.EmailStatus;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.ItemCategory;
import com.campus.lostfound.model.ItemStatus;
import com.campus.lostfound.model.Notification;
import com.campus.lostfound.model.NotificationType;
import com.campus.lostfound.model.ReportType;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.SmsNotification;
import com.campus.lostfound.model.User;
import com.campus.lostfound.repository.AuditLogRepository;
import com.campus.lostfound.repository.ClaimRepository;
import com.campus.lostfound.repository.EmailNotificationRepository;
import com.campus.lostfound.repository.ItemRepository;
import com.campus.lostfound.repository.MatchRepository;
import com.campus.lostfound.repository.NotificationRepository;
import com.campus.lostfound.repository.SmsNotificationRepository;
import com.campus.lostfound.repository.UserRepository;
import com.campus.lostfound.security.CustomUserDetails;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ItemClaimWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private ClaimRepository claimRepository;

    @Autowired
    private MatchRepository matchRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private EmailNotificationRepository emailNotificationRepository;

    @Autowired
    private SmsNotificationRepository smsNotificationRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User lostReporter;
    private User finder;
    private User securityStaff;

    @BeforeEach
    void setUp() {
        auditLogRepository.deleteAll();
        smsNotificationRepository.deleteAll();
        emailNotificationRepository.deleteAll();
        notificationRepository.deleteAll();
        matchRepository.deleteAll();
        claimRepository.deleteAll();
        itemRepository.deleteAll();
        userRepository.deleteAll();

        lostReporter = new User("Alice Lost", "alice.cs23@bmsce.ac.in",
                passwordEncoder.encode("Pass12345"), Role.STUDENT);
        lostReporter.setUsn("1BM23CS010");
        lostReporter.setDepartment("CSE");
        lostReporter.setAcademicYear("3rd Year");
        lostReporter.setPhone("+919876543210");
        lostReporter.setMobileVerified(true);
        lostReporter.setSmsConsentGiven(true);
        lostReporter.setSmsNotificationsEnabled(true);
        lostReporter = userRepository.save(lostReporter);

        finder = new User("Dr. Bob Finder", "bob.me@bmsce.ac.in",
                passwordEncoder.encode("Pass12345"), Role.FACULTY);
        finder.setEmployeeId("EMP010");
        finder.setDepartment("ME");
        finder = userRepository.save(finder);

        securityStaff = new User("BMSCE Security", "security@bmsce.ac.in",
                passwordEncoder.encode("SecPass123"), Role.CAMPUS_SECURITY);
        securityStaff = userRepository.save(securityStaff);
    }

    @Test
    void fullEndToEndLostFoundMatchEmailSmsClaimHandoverOtpAndRecoveryWorkflow() throws Exception {
        // 1. Alice reports a lost Black Laptop Bag
        ItemRequest lostReq = new ItemRequest();
        lostReq.setTitle("Black Dell Laptop Bag");
        lostReq.setCategory(ItemCategory.BAGS);
        lostReq.setReportType(ReportType.LOST);
        lostReq.setLocation("Main Library Reading Room");
        lostReq.setReportDate(LocalDate.now());
        lostReq.setDescription("Black Dell laptop bag with BMSCE stickers and red zipper.");
        lostReq.setPrivateIdentifyingInfo("Has my physics notebook inside.");

        MvcResult lostRes = mockMvc.perform(post("/api/items")
                        .with(user(new CustomUserDetails(lostReporter)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lostReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("OPEN"))
                .andReturn();

        String lostItemId = objectMapper.readTree(lostRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // Non-owner cannot modify Alice's report
        lostReq.setTitle("Tampered Title");
        mockMvc.perform(put("/api/items/" + lostItemId)
                        .with(user(new CustomUserDetails(finder)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lostReq)))
                .andExpect(status().isForbidden());

        // 2. Finder reports a found Black Dell Laptop Bag -> triggers HIGH confidence match, Email & SMS logs
        ItemRequest foundReq = new ItemRequest();
        foundReq.setTitle("Black Dell Laptop Bag");
        foundReq.setCategory(ItemCategory.BAGS);
        foundReq.setReportType(ReportType.FOUND);
        foundReq.setLocation("Main Library Reading Hall");
        foundReq.setReportDate(LocalDate.now());
        foundReq.setDescription("Black Dell laptop bag with BMSCE stickers and red zipper found.");
        foundReq.setCustodyType(CustodyType.CAMPUS_SECURITY);

        MvcResult foundRes = mockMvc.perform(post("/api/items")
                        .with(user(new CustomUserDetails(finder)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(foundReq)))
                .andExpect(status().isCreated())
                .andReturn();

        String foundItemId = objectMapper.readTree(foundRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // Smart match, In-app notification, Email log, and SMS log recorded (no duplicate notifications)
        mockMvc.perform(get("/api/items/" + lostItemId + "/matches")
                        .with(user(new CustomUserDetails(lostReporter))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].foundItemId").value(foundItemId));

        List<Notification> aliceNotifications = notificationRepository.findByUserIdOrderByCreatedAtDesc(lostReporter.getId());
        assertThat(aliceNotifications).hasSize(1);
        assertThat(aliceNotifications.get(0).getNotificationType()).isEqualTo(NotificationType.MATCH_FOUND);

        List<EmailNotification> emailLogs = emailNotificationRepository.findAllByOrderByCreatedAtDesc();
        assertThat(emailLogs).hasSize(1);
        assertThat(emailLogs.get(0).getRecipientEmail()).isEqualTo("alice.cs23@bmsce.ac.in");
        assertThat(emailLogs.get(0).getSubject()).contains("BMSCE FINDIT");
        assertThat(emailLogs.get(0).getStatus()).isEqualTo(EmailStatus.FAILED); // EMAIL_API_KEY not configured in test env

        List<SmsNotification> smsLogs = smsNotificationRepository.findAllByOrderByCreatedAtDesc();
        assertThat(smsLogs).hasSize(1);
        assertThat(smsLogs.get(0).getRecipientMobile()).isEqualTo("+919876543210");

        // Signing in with ?next=/items/{foundItemId} from email link redirects straight to the matched item
        mockMvc.perform(formLogin("/login")
                        .user("email", "alice.cs23@bmsce.ac.in")
                        .password("Pass12345")
                        .loginProcessingUrl("/login?next=/items/" + foundItemId))
                .andExpect(status().is3xxRedirection());

        // Mark notification read
        mockMvc.perform(patch("/api/notifications/" + aliceNotifications.get(0).getId() + "/read")
                        .with(user(new CustomUserDetails(lostReporter)))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true));

        // 3. Alice submits an ownership claim on the found item
        ClaimRequest claimReq = new ClaimRequest();
        claimReq.setItemId(foundItemId);
        claimReq.setProofDescription("This is my black Dell laptop bag with physics notebook inside.");
        claimReq.setPrivateIdentifyingDetails("Physics notebook has my name Alice CS010 on page 1.");

        MvcResult claimRes = mockMvc.perform(post("/api/claims")
                        .with(user(new CustomUserDetails(lostReporter)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(claimReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn();

        String claimId = objectMapper.readTree(claimRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        assertThat(itemRepository.findById(foundItemId).orElseThrow().getStatus()).isEqualTo(ItemStatus.CLAIMED);

        // Non-staff cannot approve claim
        mockMvc.perform(post("/api/admin/claims/" + claimId + "/approve")
                        .with(user(new CustomUserDetails(finder)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // 4. Security generates downloadable QR code PNG
        mockMvc.perform(get("/api/items/" + foundItemId + "/qr")
                        .with(user(new CustomUserDetails(securityStaff))))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG));

        // 5. Security approves claim -> generates Handover OTP notification
        ClaimDecisionRequest approveReq = new ClaimDecisionRequest();
        approveReq.setAdminRemarks("Notebook matched inside bag.");

        mockMvc.perform(post("/api/admin/claims/" + claimId + "/approve")
                        .with(user(new CustomUserDetails(securityStaff)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(approveReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        Notification handoverNotif = notificationRepository.findByUserIdOrderByCreatedAtDesc(lostReporter.getId())
                .stream()
                .filter(n -> n.getNotificationType() == NotificationType.CLAIM_APPROVED)
                .findFirst()
                .orElseThrow();
        Matcher otpMatcher = Pattern.compile("(\\d{6})").matcher(handoverNotif.getMessage());
        assertThat(otpMatcher.find()).isTrue();
        String handoverOtp = otpMatcher.group(1);

        // Wrong handover OTP must be rejected and logged to AuditLog
        mockMvc.perform(post("/api/admin/claims/" + claimId + "/verify-handover")
                        .with(user(new CustomUserDetails(securityStaff)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "handoverOtp", "000000",
                                "remarks", "Bad attempt"
                        ))))
                .andExpect(status().isBadRequest());

        List<AuditLog> failedAudits = auditLogRepository.findTop50ByFailureEventTrueOrderByCreatedAtDesc();
        assertThat(failedAudits).anyMatch(a -> "HANDOVER_OTP_FAILED".equals(a.getEventType()));

        // Valid handover OTP completes return and marks item RECOVERED
        mockMvc.perform(post("/api/admin/claims/" + claimId + "/verify-handover")
                        .with(user(new CustomUserDetails(securityStaff)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "handoverOtp", handoverOtp,
                                "remarks", "Student ID & Handover OTP verified."
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        assertThat(itemRepository.findById(foundItemId).orElseThrow().getStatus()).isEqualTo(ItemStatus.RECOVERED);
    }

    @Test
    void adminRejectClaimWithReasonReopensItem() throws Exception {
        Item found = new Item();
        found.setReportCode("FND-REJ1");
        found.setTitle("AirPods Case");
        found.setDescription("White wireless earbud case");
        found.setCategory(ItemCategory.ELECTRONICS);
        found.setReportType(ReportType.FOUND);
        found.setLocation("Cafeteria");
        found.setReportDate(LocalDate.now());
        found.setReportedBy(finder.getId());
        found.setReportedByName(finder.getName());
        found.setStatus(ItemStatus.CLAIMED);
        found = itemRepository.save(found);

        Claim claim = new Claim();
        claim.setItemId(found.getId());
        claim.setClaimantId(lostReporter.getId());
        claim.setClaimantName(lostReporter.getName());
        claim.setProofDescription("I think it might be mine.");
        claim.setStatus(ClaimStatus.PENDING);
        claim = claimRepository.save(claim);

        ClaimDecisionRequest rejectReq = new ClaimDecisionRequest();
        rejectReq.setAdminRemarks("Serial number did not match.");

        mockMvc.perform(post("/api/admin/claims/" + claim.getId() + "/reject")
                        .with(user(new CustomUserDetails(securityStaff)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rejectReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        assertThat(itemRepository.findById(found.getId()).orElseThrow().getStatus()).isEqualTo(ItemStatus.OPEN);
    }

    @Test
    void nextUrlRedirectAfterLoginWorksForMatchedItemLink() throws Exception {
        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "alice.cs23@bmsce.ac.in")
                        .param("password", "Pass12345")
                        .param("next", "/items/sample-item-123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/items/sample-item-123"));
    }
}
