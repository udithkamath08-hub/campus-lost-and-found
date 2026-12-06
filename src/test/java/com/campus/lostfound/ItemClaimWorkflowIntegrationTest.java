package com.campus.lostfound;

import com.campus.lostfound.dto.ClaimDecisionRequest;
import com.campus.lostfound.dto.ClaimRequest;
import com.campus.lostfound.dto.ItemRequest;
import com.campus.lostfound.model.Claim;
import com.campus.lostfound.model.ClaimStatus;
import com.campus.lostfound.model.CustodyType;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.ItemCategory;
import com.campus.lostfound.model.ItemStatus;
import com.campus.lostfound.model.Notification;
import com.campus.lostfound.model.ReportType;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.repository.ClaimRepository;
import com.campus.lostfound.repository.ItemRepository;
import com.campus.lostfound.repository.MatchRepository;
import com.campus.lostfound.repository.NotificationRepository;
import com.campus.lostfound.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
    private PasswordEncoder passwordEncoder;

    private User lostReporter;
    private User finder;
    private User admin;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        matchRepository.deleteAll();
        claimRepository.deleteAll();
        itemRepository.deleteAll();
        userRepository.deleteAll();

        lostReporter = userRepository.save(new User("Alice Lost", "alice@campus.edu",
                passwordEncoder.encode("Pass12345"), Role.STUDENT));
        finder = userRepository.save(new User("Bob Finder", "bob@campus.edu",
                passwordEncoder.encode("Pass12345"), Role.FACULTY));
        admin = userRepository.save(new User("Admin Staff", "admin@campus.edu",
                passwordEncoder.encode("Admin12345"), Role.ADMIN));
    }

    @Test
    void fullEndToEndLostFoundMatchClaimQrAndRecoveryWorkflow() throws Exception {
        // 1. Alice reports a lost Black Laptop Bag
        ItemRequest lostReq = new ItemRequest();
        lostReq.setTitle("Black Laptop Bag");
        lostReq.setCategory(ItemCategory.BAGS);
        lostReq.setReportType(ReportType.LOST);
        lostReq.setLocation("College Library");
        lostReq.setReportDate(LocalDate.now());
        lostReq.setDescription("Black bag with college stickers and red zipper.");
        lostReq.setPrivateIdentifyingInfo("Has my physics notebook inside.");

        MvcResult lostRes = mockMvc.perform(post("/api/items")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(lostReporter)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lostReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("OPEN"))
                .andReturn();

        String lostItemId = objectMapper.readTree(lostRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // 2. Bob cannot modify Alice's report
        lostReq.setTitle("Tampered Title");
        mockMvc.perform(put("/api/items/" + lostItemId)
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(finder)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lostReq)))
                .andExpect(status().isForbidden());

        // 3. Bob reports a found Laptop Bag -> Smart Matching triggers automatically & notifies Alice!
        ItemRequest foundReq = new ItemRequest();
        foundReq.setTitle("Laptop Bag");
        foundReq.setCategory(ItemCategory.BAGS);
        foundReq.setReportType(ReportType.FOUND);
        foundReq.setLocation("College Library");
        foundReq.setReportDate(LocalDate.now());
        foundReq.setDescription("Black laptop bag with stickers.");
        foundReq.setCustodyType(CustodyType.CAMPUS_SECURITY);

        MvcResult foundRes = mockMvc.perform(post("/api/items")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(finder)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(foundReq)))
                .andExpect(status().isCreated())
                .andReturn();

        String foundItemId = objectMapper.readTree(foundRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // Search endpoint finds the bag
        mockMvc.perform(get("/api/items")
                        .param("keyword", "Laptop")
                        .param("category", "BAGS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        // Non-owner cannot query smart matches for Alice's report
        mockMvc.perform(get("/api/items/" + lostItemId + "/matches")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(finder))))
                .andExpect(status().isForbidden());

        // Matches endpoint returns strong match for owner
        mockMvc.perform(get("/api/items/" + lostItemId + "/matches")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(lostReporter))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].foundItemId").value(foundItemId));

        // Alice received match notification
        List<Notification> aliceNotifications = notificationRepository.findByUserIdOrderByCreatedAtDesc(lostReporter.getId());
        assertThat(aliceNotifications).isNotEmpty();

        // Mark notification read
        mockMvc.perform(patch("/api/notifications/" + aliceNotifications.get(0).getId() + "/read")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(lostReporter)))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true));

        // 4. Alice submits an ownership claim on the found item
        ClaimRequest claimReq = new ClaimRequest();
        claimReq.setItemId(foundItemId);
        claimReq.setProofDescription("This is my Dell laptop bag with physics notebook inside.");
        claimReq.setPrivateIdentifyingDetails("Physics notebook has my name Alice on page 1.");

        MvcResult claimRes = mockMvc.perform(post("/api/claims")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(lostReporter)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(claimReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn();

        String claimId = objectMapper.readTree(claimRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // Item must NOT be RECOVERED immediately upon claim submission
        Item claimedItem = itemRepository.findById(foundItemId).orElseThrow();
        assertThat(claimedItem.getStatus()).isEqualTo(ItemStatus.CLAIMED);

        // Duplicate active claim is rejected
        mockMvc.perform(post("/api/claims")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(lostReporter)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(claimReq)))
                .andExpect(status().isConflict());

        // Non-admin cannot approve claim
        mockMvc.perform(post("/api/admin/claims/" + claimId + "/approve")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(finder)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // 5. Admin generates downloadable QR code PNG
        mockMvc.perform(get("/api/items/" + foundItemId + "/qr")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(admin))))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG));

        // 6. Admin approves claim and confirms return -> item becomes RECOVERED
        ClaimDecisionRequest approveReq = new ClaimDecisionRequest();
        approveReq.setAdminRemarks("Notebook matched inside bag.");

        mockMvc.perform(post("/api/admin/claims/" + claimId + "/approve")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(admin)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(approveReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(post("/api/admin/claims/" + claimId + "/complete")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(admin)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(approveReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        Item recoveredItem = itemRepository.findById(foundItemId).orElseThrow();
        assertThat(recoveredItem.getStatus()).isEqualTo(ItemStatus.RECOVERED);

        // 7. Admin dashboard reflects real MongoDB counts
        mockMvc.perform(get("/api/admin/dashboard")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(admin))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalUsers").value(3))
                .andExpect(jsonPath("$.data.recoveredItems").value(1));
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
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(admin)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rejectReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        Item reopened = itemRepository.findById(found.getId()).orElseThrow();
        assertThat(reopened.getStatus()).isEqualTo(ItemStatus.OPEN);
    }

    @Test
    void completingApprovedClaimAutomaticallyClosesCompetingPendingClaims() throws Exception {
        User otherStudent = userRepository.save(new User("Carol Claimant", "carol@campus.edu",
                passwordEncoder.encode("Pass12345"), Role.STUDENT));

        Item found = new Item();
        found.setReportCode("FND-COMP1");
        found.setTitle("Mechanical Keyboard");
        found.setDescription("Compact 65% mechanical keyboard");
        found.setCategory(ItemCategory.ELECTRONICS);
        found.setReportType(ReportType.FOUND);
        found.setLocation("CS Lab");
        found.setReportDate(LocalDate.now());
        found.setReportedBy(finder.getId());
        found.setReportedByName(finder.getName());
        found.setStatus(ItemStatus.CLAIMED);
        found = itemRepository.save(found);

        Claim approvedClaim = new Claim();
        approvedClaim.setItemId(found.getId());
        approvedClaim.setClaimantId(lostReporter.getId());
        approvedClaim.setClaimantName(lostReporter.getName());
        approvedClaim.setProofDescription("Keychron K6 with brown switches and orange ESC key.");
        approvedClaim.setStatus(ClaimStatus.APPROVED);
        approvedClaim = claimRepository.save(approvedClaim);

        Claim competingClaim = new Claim();
        competingClaim.setItemId(found.getId());
        competingClaim.setClaimantId(otherStudent.getId());
        competingClaim.setClaimantName(otherStudent.getName());
        competingClaim.setProofDescription("Might be my keyboard from CS Lab.");
        competingClaim.setStatus(ClaimStatus.PENDING);
        competingClaim = claimRepository.save(competingClaim);

        mockMvc.perform(post("/api/admin/claims/" + approvedClaim.getId() + "/complete")
                        .with(user(new com.campus.lostfound.security.CustomUserDetails(admin)))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        Claim closedCompeting = claimRepository.findById(competingClaim.getId()).orElseThrow();
        assertThat(closedCompeting.getStatus()).isEqualTo(ClaimStatus.REJECTED);
        assertThat(itemRepository.findById(found.getId()).orElseThrow().getStatus()).isEqualTo(ItemStatus.RECOVERED);
    }
}
