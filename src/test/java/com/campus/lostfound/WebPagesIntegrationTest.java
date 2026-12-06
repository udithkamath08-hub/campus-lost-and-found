package com.campus.lostfound;

import com.campus.lostfound.model.Claim;
import com.campus.lostfound.model.ClaimStatus;
import com.campus.lostfound.model.CustodyType;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.ItemCategory;
import com.campus.lostfound.model.ItemStatus;
import com.campus.lostfound.model.ReportType;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.repository.ClaimRepository;
import com.campus.lostfound.repository.ItemRepository;
import com.campus.lostfound.repository.UserRepository;
import com.campus.lostfound.security.CustomUserDetails;
import com.campus.lostfound.service.QRCodeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WebPagesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private ClaimRepository claimRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private QRCodeService qrCodeService;

    private User student;
    private User faculty;
    private User admin;
    private Item foundItem;

    @BeforeEach
    void setUp() {
        claimRepository.deleteAll();
        itemRepository.deleteAll();
        userRepository.deleteAll();

        student = new User("Student One", "student1.cs23@bmsce.ac.in",
                passwordEncoder.encode("Pass12345"), Role.STUDENT);
        student.setUsn("1BM23CS111");
        student = userRepository.save(student);

        faculty = new User("Faculty One", "faculty1@bmsce.ac.in",
                passwordEncoder.encode("Pass12345"), Role.FACULTY);
        faculty.setEmployeeId("FAC111");
        faculty = userRepository.save(faculty);

        admin = userRepository.save(new User("Admin One", "admin1@bmsce.ac.in",
                passwordEncoder.encode("Pass12345"), Role.ADMIN));

        foundItem = new Item();
        foundItem.setReportCode("FND-WEB01");
        foundItem.setTitle("Texas Instruments Calculator");
        foundItem.setDescription("Black graphing calculator");
        foundItem.setCategory(ItemCategory.ELECTRONICS);
        foundItem.setReportType(ReportType.FOUND);
        foundItem.setLocation("Science Hall");
        foundItem.setReportDate(LocalDate.now());
        foundItem.setCustodyType(CustodyType.CAMPUS_SECURITY);
        foundItem.setReportedBy(faculty.getId());
        foundItem.setReportedByName(faculty.getName());
        foundItem.setStatus(ItemStatus.OPEN);
        foundItem = itemRepository.save(foundItem);
    }

    @Test
    void publicPagesRenderCleanlyWithPlainTextBmsceFinditAndNoLogosAnywhere() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BMSCE FINDIT")))
                .andExpect(content().string(containsString("Lost something? Find it.")))
                .andExpect(content().string(not(containsString("campus-logo"))))
                .andExpect(content().string(not(containsString("brand-logo"))))
                .andExpect(content().string(not(containsString("rel=\"icon\""))));

        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BMSCE FINDIT")))
                .andExpect(content().string(not(containsString("campus-logo"))));

        String registerHtml = mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Student Registration")))
                .andExpect(content().string(containsString("Faculty Registration")))
                .andExpect(content().string(not(containsString("id=\"usn\""))))
                .andExpect(content().string(not(containsString("University Seat Number"))))
                .andExpect(content().string(not(containsString("campus-logo"))))
                .andReturn().getResponse().getContentAsString().replaceAll("\\s+", " ");
        assertThat(registerHtml).contains(
                "Welcome to BMSCE FINDIT. This platform is exclusively available to verified BMSCE students and faculty members. Please register using your official institutional credentials.");

        mockMvc.perform(get("/verify-email")).andExpect(status().isOk());
        mockMvc.perform(get("/browse")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/items/" + foundItem.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Texas Instruments Calculator")));
    }

    @Test
    void studentAndFacultyPagesRenderCleanlyWithNoLogos() throws Exception {
        CustomUserDetails studentDetails = new CustomUserDetails(student);
        String studentDashHtml = mockMvc.perform(get("/dashboard").with(user(studentDetails)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BMSCE FINDIT")))
                .andExpect(content().string(not(containsString("campus-logo"))))
                .andReturn().getResponse().getContentAsString().replaceAll("\\s+", " ");
        assertThat(studentDashHtml).contains("STUDENT PORTAL");
        mockMvc.perform(get("/report-lost").with(user(studentDetails))).andExpect(status().isOk());
        mockMvc.perform(get("/report-found").with(user(studentDetails))).andExpect(status().isOk());
        mockMvc.perform(get("/matches").with(user(studentDetails))).andExpect(status().isOk());
        mockMvc.perform(get("/my-reports").with(user(studentDetails))).andExpect(status().isOk());
        mockMvc.perform(get("/my-claims").with(user(studentDetails))).andExpect(status().isOk());
        mockMvc.perform(get("/notifications").with(user(studentDetails))).andExpect(status().isOk());
        mockMvc.perform(get("/profile").with(user(studentDetails)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("SMS Notifications (ON/OFF)")));

        CustomUserDetails facultyDetails = new CustomUserDetails(faculty);
        String facultyDashHtml = mockMvc.perform(get("/dashboard").with(user(facultyDetails)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("campus-logo"))))
                .andReturn().getResponse().getContentAsString().replaceAll("\\s+", " ");
        assertThat(facultyDashHtml).contains("FACULTY PORTAL");
    }

    @Test
    void adminMatchLogsAndQrVerificationPagesRenderCleanly() throws Exception {
        CustomUserDetails adminDetails = new CustomUserDetails(admin);
        QRCodeService.GeneratedQrResult qrResult = qrCodeService.generateQrForFoundItem(foundItem.getId());

        mockMvc.perform(get("/admin/dashboard").with(user(adminDetails)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BMSCE FINDIT")))
                .andExpect(content().string(not(containsString("campus-logo"))));
        mockMvc.perform(get("/admin/claims").with(user(adminDetails))).andExpect(status().isOk());
        mockMvc.perform(get("/admin/matches").with(user(adminDetails))).andExpect(status().isOk());
        mockMvc.perform(get("/admin/emails").with(user(adminDetails))).andExpect(status().isOk());
        mockMvc.perform(get("/admin/reports").with(user(adminDetails))).andExpect(status().isOk());
        mockMvc.perform(get("/admin/users").with(user(adminDetails))).andExpect(status().isOk());
        mockMvc.perform(get("/admin/qr").with(user(adminDetails))).andExpect(status().isOk());

        mockMvc.perform(get("/verify/" + qrResult.rawToken()).with(user(adminDetails)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("FND-WEB01")))
                .andExpect(content().string(containsString("VALID")));

        Claim claim = new Claim();
        claim.setItemId(foundItem.getId());
        claim.setClaimantId(student.getId());
        claim.setClaimantName(student.getName());
        claim.setProofDescription("Serial number matches my TI-84 calculator.");
        claim.setStatus(ClaimStatus.PENDING);
        claim = claimRepository.save(claim);

        mockMvc.perform(get("/admin/claims/" + claim.getId()).with(user(adminDetails)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString("Approve Claim")));
    }
}
