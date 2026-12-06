package com.campus.lostfound.service;

import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.model.EmailNotification;
import com.campus.lostfound.model.EmailStatus;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.ItemCategory;
import com.campus.lostfound.model.Match;
import com.campus.lostfound.model.ReportType;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.SmsNotification;
import com.campus.lostfound.model.SmsStatus;
import com.campus.lostfound.model.User;
import com.campus.lostfound.repository.EmailNotificationRepository;
import com.campus.lostfound.repository.ItemRepository;
import com.campus.lostfound.repository.SmsNotificationRepository;
import com.campus.lostfound.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailAndSmsNotificationServiceTest {

    @Mock
    private EmailNotificationRepository emailRepo;

    @Mock
    private SmsNotificationRepository smsRepo;

    @Mock
    private UserRepository userRepo;

    @Mock
    private ItemRepository itemRepo;

    @Mock
    private EmailDeliveryClient emailDeliveryClient;

    @Mock
    private SmsDeliveryClient smsDeliveryClient;

    @Test
    void highConfidenceMatchSendsExactEmailTemplateWithNoLogoAndRetriesOnTransientError() {
        EmailNotificationService service = new EmailNotificationService(
                emailRepo, userRepo, itemRepo, emailDeliveryClient,
                true, "brevo", "test-api-key", "noreply@bmsce.ac.in", "BMSCE FINDIT",
                "https://findit.bmsce.ac.in", 3, 0L
        );

        User student = new User("Aarav Sharma", "aarav.cs23@bmsce.ac.in", "hash", Role.STUDENT);
        student.setId("stu-1");

        Item lost = buildItem("lost-1", ReportType.LOST, "Casio fx-991EX Calculator",
                ItemCategory.BOOKS, "Reading Hall", LocalDate.of(2026, 4, 10), "stu-1");
        Item found = buildItem("found-1", ReportType.FOUND, "Casio Scientific Calculator",
                ItemCategory.BOOKS, "Library Circulation Desk", LocalDate.of(2026, 4, 11), "stu-2");

        Match match = new Match("lost-1", "found-1", 88, List.of("Score"));
        match.setId("match-100");

        when(emailRepo.findByMatchId("match-100")).thenReturn(Optional.empty());
        when(userRepo.findById("stu-1")).thenReturn(Optional.of(student));
        when(emailRepo.save(any(EmailNotification.class))).thenAnswer(inv -> {
            EmailNotification n = inv.getArgument(0);
            if (n.getId() == null) n.setId("email-1");
            return n;
        });

        // First call transient 5xx failure, second succeeds
        when(emailDeliveryClient.sendEmail(any()))
                .thenReturn(new EmailDeliveryClient.DeliveryResult(false, true, null, "HTTP 503"))
                .thenReturn(new EmailDeliveryClient.DeliveryResult(true, false, "brevo-msg-42", null));

        EmailNotification result = service.sendHighConfidenceMatchEmail(match, lost, found);

        assertThat(result).isNotNull();
        assertThat(result.getStatus()).isEqualTo(EmailStatus.SENT);
        assertThat(result.getAttemptCount()).isEqualTo(2);
        assertThat(result.getProviderMessageId()).isEqualTo("brevo-msg-42");

        ArgumentCaptor<EmailDeliveryClient.EmailPayload> captor = ArgumentCaptor.forClass(EmailDeliveryClient.EmailPayload.class);
        verify(emailDeliveryClient, times(2)).sendEmail(captor.capture());

        EmailDeliveryClient.EmailPayload payload = captor.getValue();
        assertThat(payload.subject()).isEqualTo("Possible Match Found for Your Lost Item \u2013 BMSCE FINDIT");
        assertThat(payload.toEmail()).isEqualTo("aarav.cs23@bmsce.ac.in");
        assertThat(payload.htmlContent())
                .contains("BMSCE FINDIT")
                .contains("Hello Aarav Sharma,")
                .contains("Casio fx-991EX Calculator")
                .contains("Library Circulation Desk")
                .contains("https://findit.bmsce.ac.in/login?next=/items/found-1")
                .contains("VIEW POSSIBLE MATCH")
                .doesNotContain("<img")
                .doesNotContain("campus-logo");
        assertThat(payload.textContent())
                .contains("BMSCE FINDIT")
                .contains("https://findit.bmsce.ac.in/login?next=/items/found-1")
                .contains("Ownership verification is required");
    }

    @Test
    void preventsDuplicateEmailAndTracksMissingConfigFailure() {
        EmailNotificationService unconfigured = new EmailNotificationService(
                emailRepo, userRepo, itemRepo, emailDeliveryClient,
                true, "resend", "", "noreply@bmsce.ac.in", "BMSCE FINDIT",
                "http://localhost:8080", 3, 0L
        );

        assertThat(unconfigured.isConfigured()).isFalse();
        assertThat(unconfigured.getConfigurationStatusMessage()).contains("EMAIL_API_KEY");

        User student = new User("Diya Rao", "diya@bmsce.ac.in", "hash", Role.STUDENT);
        student.setId("stu-2");
        Item lost = buildItem("l2", ReportType.LOST, "Blue Bottle", ItemCategory.OTHER, "Lawn", LocalDate.now(), "stu-2");
        Item found = buildItem("f2", ReportType.FOUND, "Blue Bottle", ItemCategory.OTHER, "Lawn", LocalDate.now(), "stu-3");
        Match match = new Match("l2", "f2", 90, List.of());
        match.setId("m-dup");

        when(emailRepo.findByMatchId("m-dup")).thenReturn(Optional.empty());
        when(userRepo.findById("stu-2")).thenReturn(Optional.of(student));
        when(emailRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        EmailNotification failed = unconfigured.sendHighConfidenceMatchEmail(match, lost, found);
        assertThat(failed.getStatus()).isEqualTo(EmailStatus.FAILED);
        assertThat(failed.getErrorMessage()).contains("EMAIL_API_KEY");
        verify(emailDeliveryClient, never()).sendEmail(any());

        // Duplicate prevention
        when(emailRepo.findByMatchId("m-dup")).thenReturn(Optional.of(failed));
        EmailNotification secondCall = unconfigured.sendHighConfidenceMatchEmail(match, lost, found);
        assertThat(secondCall).isSameAs(failed);
    }

    @Test
    void smsRespectsConsentVerificationAndIndianMobileNormalization() {
        SmsNotificationService smsService = new SmsNotificationService(
                smsRepo, userRepo, smsDeliveryClient,
                true, "msg91", "msg91-key", "BMSFND", "12071600000001",
                "", "", "", "https://findit.bmsce.ac.in", 3, 0L
        );

        assertThat(smsService.normalizeIndianMobile("9876543210")).isEqualTo("+919876543210");
        assertThat(smsService.normalizeIndianMobile("+91 98765-43210")).isEqualTo("+919876543210");
        assertThatThrownBy(() -> smsService.normalizeIndianMobile("12345"))
                .isInstanceOf(BadRequestException.class);

        Item lost = buildItem("l3", ReportType.LOST, "ID Card", ItemCategory.ID_CARDS, "PG Block", LocalDate.now(), "stu-3");
        Item found = buildItem("f3", ReportType.FOUND, "BMSCE ID Card", ItemCategory.ID_CARDS, "PG Block", LocalDate.now(), "stu-4");
        Match match = new Match("l3", "f3", 92, List.of());
        match.setId("m-sms");

        // User without consent/verified mobile -> skipped
        User noConsent = new User("Kiran", "kiran@bmsce.ac.in", "h", Role.STUDENT);
        noConsent.setId("stu-3");
        noConsent.setPhone("+919876543210");
        noConsent.setMobileVerified(true);
        noConsent.setSmsConsentGiven(false);
        noConsent.setSmsNotificationsEnabled(true);

        when(smsRepo.findByMatchId("m-sms")).thenReturn(Optional.empty());
        when(userRepo.findById("stu-3")).thenReturn(Optional.of(noConsent));
        assertThat(smsService.sendHighConfidenceMatchSms(match, lost, found)).isNull();
        verify(smsDeliveryClient, never()).sendSms(any());

        // User with verified mobile + consent + enabled -> delivered
        noConsent.setSmsConsentGiven(true);
        when(smsRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(smsDeliveryClient.sendSms(any()))
                .thenReturn(new SmsDeliveryClient.SmsDeliveryResult(true, false, "req-99", null));

        SmsNotification sent = smsService.sendHighConfidenceMatchSms(match, lost, found);
        assertThat(sent).isNotNull();
        assertThat(sent.getStatus()).isEqualTo(SmsStatus.SENT);
        assertThat(sent.getMessageBody())
                .contains("BMSCE FINDIT")
                .contains("ID Card")
                .contains("https://findit.bmsce.ac.in/login?next=/items/f3");
    }

    private Item buildItem(String id, ReportType type, String title, ItemCategory category,
                           String location, LocalDate date, String reportedBy) {
        Item item = new Item();
        item.setId(id);
        item.setReportType(type);
        item.setTitle(title);
        item.setCategory(category);
        item.setLocation(location);
        item.setReportDate(date);
        item.setReportedBy(reportedBy);
        return item;
    }
}
