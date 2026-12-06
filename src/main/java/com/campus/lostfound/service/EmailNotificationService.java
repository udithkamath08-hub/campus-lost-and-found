package com.campus.lostfound.service;

import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.exception.ResourceNotFoundException;
import com.campus.lostfound.model.EmailNotification;
import com.campus.lostfound.model.EmailStatus;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.Match;
import com.campus.lostfound.model.User;
import com.campus.lostfound.repository.EmailNotificationRepository;
import com.campus.lostfound.repository.ItemRepository;
import com.campus.lostfound.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class EmailNotificationService {

    public static final String MATCH_EMAIL_SUBJECT = "Possible Match Found for Your Lost Item \u2013 BMSCE FINDIT";

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationService.class);

    private final EmailNotificationRepository emailNotificationRepository;
    private final UserRepository userRepository;
    private final ItemRepository itemRepository;
    private final EmailDeliveryClient deliveryClient;

    private final boolean emailEnabled;
    private final String provider;
    private final String apiKey;
    private final String fromEmail;
    private final String fromName;
    private final String baseUrl;
    private final int maxRetries;
    private final long retryBackoffMs;

    public EmailNotificationService(
            EmailNotificationRepository emailNotificationRepository,
            UserRepository userRepository,
            ItemRepository itemRepository,
            EmailDeliveryClient deliveryClient,
            @Value("${app.email.enabled:true}") boolean emailEnabled,
            @Value("${app.email.provider:brevo}") String provider,
            @Value("${app.email.api-key:}") String apiKey,
            @Value("${app.email.from:}") String fromEmail,
            @Value("${app.email.from-name:BMSCE FINDIT}") String fromName,
            @Value("${app.base-url:http://localhost:8080}") String baseUrl,
            @Value("${app.email.max-retries:3}") int maxRetries,
            @Value("${app.email.retry-backoff-ms:300}") long retryBackoffMs) {
        this.emailNotificationRepository = emailNotificationRepository;
        this.userRepository = userRepository;
        this.itemRepository = itemRepository;
        this.deliveryClient = deliveryClient;
        this.emailEnabled = emailEnabled;
        this.provider = provider != null ? provider.trim().toLowerCase(Locale.ROOT) : "brevo";
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.fromEmail = fromEmail != null ? fromEmail.trim() : "";
        this.fromName = fromName != null && !fromName.isBlank() ? fromName.trim() : "BMSCE FINDIT";
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.maxRetries = Math.max(1, maxRetries);
        this.retryBackoffMs = Math.max(0L, retryBackoffMs);
    }

    public boolean isConfigured() {
        return emailEnabled && !apiKey.isBlank() && !fromEmail.isBlank();
    }

    public String getConfigurationStatusMessage() {
        if (!emailEnabled) {
            return "Automatic email notifications are disabled (EMAIL_ENABLED=false).";
        }
        if (apiKey.isBlank() || fromEmail.isBlank()) {
            return "Email delivery is not configured. Set EMAIL_API_KEY and EMAIL_FROM environment variables "
                    + "(supports Brevo or Resend via EMAIL_PROVIDER) to send automatic match emails.";
        }
        return "Configured (" + provider.toUpperCase(Locale.ROOT) + " sender: " + fromEmail + ").";
    }

    public EmailNotification sendHighConfidenceMatchEmail(Match match, Item lostItem, Item foundItem) {
        if (match == null || match.getId() == null || lostItem == null || foundItem == null) {
            return null;
        }

        EmailNotification existing = emailNotificationRepository.findByMatchId(match.getId()).orElse(null);
        if (existing != null) {
            return existing;
        }

        User recipient = userRepository.findById(lostItem.getReportedBy()).orElse(null);
        if (recipient == null
                || !recipient.isEmailNotificationsEnabled()
                || recipient.getEmail() == null
                || recipient.getEmail().isBlank()) {
            return null;
        }

        EmailNotification record = new EmailNotification();
        record.setMatchId(match.getId());
        record.setLostItemId(lostItem.getId());
        record.setFoundItemId(foundItem.getId());
        record.setLostItemTitle(lostItem.getTitle());
        record.setFoundLocation(foundItem.getLocation());
        record.setRecipientUserId(recipient.getId());
        record.setRecipientEmail(recipient.getEmail());
        record.setRecipientName(recipient.getName());
        record.setSubject(MATCH_EMAIL_SUBJECT);
        record.setStatus(EmailStatus.PENDING);
        record.setProvider(provider.toUpperCase(Locale.ROOT));
        record.setAttemptCount(0);

        try {
            record = emailNotificationRepository.save(record);
        } catch (DuplicateKeyException ex) {
            return emailNotificationRepository.findByMatchId(match.getId()).orElse(null);
        }

        return attemptDelivery(record, recipient, lostItem, foundItem);
    }

    public EmailNotification retryEmailNotification(String emailNotificationId) {
        EmailNotification record = emailNotificationRepository.findById(emailNotificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Email notification record not found."));
        if (record.getStatus() == EmailStatus.SENT) {
            throw new BadRequestException("This email notification has already been sent.");
        }

        User recipient = userRepository.findById(record.getRecipientUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Recipient account not found."));
        Item lostItem = itemRepository.findById(record.getLostItemId())
                .orElseThrow(() -> new ResourceNotFoundException("Lost item report not found."));
        Item foundItem = itemRepository.findById(record.getFoundItemId())
                .orElseThrow(() -> new ResourceNotFoundException("Found item report not found."));

        record.setStatus(EmailStatus.PENDING);
        record.setErrorMessage(null);
        record = emailNotificationRepository.save(record);
        return attemptDelivery(record, recipient, lostItem, foundItem);
    }

    public boolean sendVerificationOtpEmail(User user, String otpCode) {
        if (!isConfigured() || user == null || user.getEmail() == null) {
            log.warn("Verification OTP email skipped (email provider not configured) for {}",
                    user != null ? user.getEmail() : "unknown");
            return false;
        }
        String subject = "Email Verification OTP \u2013 BMSCE FINDIT";
        String safeName = HtmlUtils.htmlEscape(user.getName() != null ? user.getName() : "Member");
        String safeOtp = HtmlUtils.htmlEscape(otpCode);
        String html = """
                <!DOCTYPE html><html><body style="font-family:Arial,sans-serif;background:#F5F7FA;padding:24px;color:#182230;">
                <div style="max-width:560px;margin:0 auto;background:#FFFFFF;border:1px solid #E2E8F0;border-radius:10px;overflow:hidden;">
                  <div style="background:#101827;padding:18px 24px;color:#FFFFFF;font-size:18px;font-weight:700;">BMSCE FINDIT</div>
                  <div style="padding:24px;">
                    <p>Hello %s,</p>
                    <p>Use this one-time verification code to verify your institutional email on <strong>BMSCE FINDIT</strong>:</p>
                    <p style="font-size:26px;font-weight:700;letter-spacing:4px;color:#2457C5;margin:18px 0;">%s</p>
                    <p style="font-size:13px;color:#64748B;">This OTP expires in 10 minutes. Do not share it with anyone.</p>
                    <p>Regards,<br><strong>BMSCE FINDIT Team</strong></p>
                  </div>
                </div></body></html>
                """.formatted(safeName, safeOtp);
        String text = "BMSCE FINDIT\n\nHello " + user.getName() + ",\n\nYour email verification OTP is: "
                + otpCode + "\nThis code expires in 10 minutes.\n\nRegards,\nBMSCE FINDIT Team";

        EmailDeliveryClient.DeliveryResult res = deliveryClient.sendEmail(new EmailDeliveryClient.EmailPayload(
                provider, apiKey, fromEmail, fromName,
                user.getEmail(), user.getName(), subject, html, text
        ));
        if (!res.success()) {
            log.warn("Failed to deliver verification OTP email to {}: {}", user.getEmail(), res.errorMessage());
        }
        return res.success();
    }

    public boolean sendHandoverOtpEmail(User claimant, Item item, String otpCode) {
        if (!isConfigured() || claimant == null || claimant.getEmail() == null) {
            return false;
        }
        String subject = "Item Handover Verification OTP \u2013 BMSCE FINDIT";
        String safeName = HtmlUtils.htmlEscape(claimant.getName());
        String safeItem = HtmlUtils.htmlEscape(item.getTitle() + " (" + item.getReportCode() + ")");
        String safeOtp = HtmlUtils.htmlEscape(otpCode);
        String html = """
                <!DOCTYPE html><html><body style="font-family:Arial,sans-serif;background:#F5F7FA;padding:24px;color:#182230;">
                <div style="max-width:560px;margin:0 auto;background:#FFFFFF;border:1px solid #E2E8F0;border-radius:10px;overflow:hidden;">
                  <div style="background:#101827;padding:18px 24px;color:#FFFFFF;font-size:18px;font-weight:700;">BMSCE FINDIT</div>
                  <div style="padding:24px;">
                    <p>Hello %s,</p>
                    <p>Your ownership claim for <strong>%s</strong> has been approved.</p>
                    <p>Present this one-time handover OTP to Campus Security / Administration during pickup:</p>
                    <p style="font-size:26px;font-weight:700;letter-spacing:4px;color:#16865A;margin:18px 0;">%s</p>
                    <p style="font-size:13px;color:#64748B;">This handover OTP expires in 24 hours.</p>
                    <p>Regards,<br><strong>BMSCE FINDIT Team</strong></p>
                  </div>
                </div></body></html>
                """.formatted(safeName, safeItem, safeOtp);
        String text = "BMSCE FINDIT\n\nHello " + claimant.getName() + ",\n\nYour claim for " + item.getTitle()
                + " is approved. Your one-time handover OTP is: " + otpCode + "\n\nRegards,\nBMSCE FINDIT Team";

        EmailDeliveryClient.DeliveryResult res = deliveryClient.sendEmail(new EmailDeliveryClient.EmailPayload(
                provider, apiKey, fromEmail, fromName,
                claimant.getEmail(), claimant.getName(), subject, html, text
        ));
        return res.success();
    }

    public List<EmailNotification> getAllEmailLogs() {
        return emailNotificationRepository.findAllByOrderByCreatedAtDesc();
    }

    public long countByStatus(EmailStatus status) {
        return emailNotificationRepository.countByStatus(status);
    }

    private EmailNotification attemptDelivery(EmailNotification record, User recipient, Item lostItem, Item foundItem) {
        if (!isConfigured()) {
            String msg = getConfigurationStatusMessage();
            log.warn("Match email deferred/failed for match {} ({}): {}", record.getMatchId(), recipient.getEmail(), msg);
            record.setStatus(EmailStatus.FAILED);
            record.setErrorMessage(msg);
            record.setLastAttemptAt(Instant.now());
            return emailNotificationRepository.save(record);
        }

        String actionUrl = buildMatchActionUrl(foundItem.getId());
        String htmlBody = buildHtmlEmail(recipient.getName(), lostItem, foundItem, actionUrl);
        String textBody = buildPlainTextEmail(recipient.getName(), lostItem, foundItem, actionUrl);

        EmailDeliveryClient.EmailPayload payload = new EmailDeliveryClient.EmailPayload(
                provider, apiKey, fromEmail, fromName,
                recipient.getEmail(), recipient.getName(),
                MATCH_EMAIL_SUBJECT, htmlBody, textBody
        );

        EmailDeliveryClient.DeliveryResult lastResult = null;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            record.setAttemptCount(record.getAttemptCount() + 1);
            record.setLastAttemptAt(Instant.now());

            lastResult = deliveryClient.sendEmail(payload);
            if (lastResult.success()) {
                record.setStatus(EmailStatus.SENT);
                record.setProviderMessageId(lastResult.providerMessageId());
                record.setErrorMessage(null);
                record.setSentAt(Instant.now());
                return emailNotificationRepository.save(record);
            }

            log.warn("Email attempt {}/{} failed for match {} (recipient={}): {}",
                    attempt, maxRetries, record.getMatchId(), recipient.getEmail(), lastResult.errorMessage());

            if (!lastResult.retryable() || attempt == maxRetries) {
                break;
            }
            sleepBackoff(attempt);
        }

        record.setStatus(EmailStatus.FAILED);
        record.setErrorMessage(lastResult != null ? lastResult.errorMessage() : "Email delivery failed.");
        return emailNotificationRepository.save(record);
    }

    public String buildMatchActionUrl(String foundItemId) {
        return baseUrl + "/login?next=/items/" + foundItemId;
    }

    public String buildPlainTextEmail(String studentName, Item lostItem, Item foundItem, String actionUrl) {
        String category = lostItem.getCategory() != null ? lostItem.getCategory().getDisplayName() : "Other";
        String foundDate = foundItem.getReportDate() != null ? foundItem.getReportDate().toString() : "N/A";
        return """
                BMSCE FINDIT

                Hello %s,

                Good news!

                Someone has reported finding an item that may match your lost-item report on BMSCE FINDIT.

                Your Lost Item: %s
                Category: %s
                Possible Found Location: %s
                Found Report Date: %s

                Please sign in to your BMSCE FINDIT account to review the possible match and submit an ownership claim if you believe this is your item.

                VIEW POSSIBLE MATCH:
                %s

                Please note that this is only a potential match. Ownership verification is required before the item can be returned.

                Regards,
                BMSCE FINDIT Team
                """.formatted(
                studentName != null ? studentName : "Student",
                lostItem.getTitle(),
                category,
                foundItem.getLocation(),
                foundDate,
                actionUrl
        );
    }

    public String buildHtmlEmail(String studentName, Item lostItem, Item foundItem, String actionUrl) {
        String safeName = HtmlUtils.htmlEscape(studentName != null ? studentName : "Student");
        String safeTitle = HtmlUtils.htmlEscape(lostItem.getTitle() != null ? lostItem.getTitle() : "");
        String safeCategory = HtmlUtils.htmlEscape(
                lostItem.getCategory() != null ? lostItem.getCategory().getDisplayName() : "Other");
        String safeLocation = HtmlUtils.htmlEscape(foundItem.getLocation() != null ? foundItem.getLocation() : "");
        String safeDate = HtmlUtils.htmlEscape(
                foundItem.getReportDate() != null ? foundItem.getReportDate().toString() : "N/A");
        String safeUrl = HtmlUtils.htmlEscape(actionUrl);

        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>BMSCE FINDIT</title>
                </head>
                <body style="margin:0;padding:0;background-color:#F5F7FA;font-family:Arial,Helvetica,sans-serif;color:#182230;">
                  <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="background-color:#F5F7FA;padding:24px 12px;">
                    <tr>
                      <td align="center">
                        <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="max-width:600px;background-color:#FFFFFF;border:1px solid #E2E8F0;border-radius:10px;overflow:hidden;">
                          <tr>
                            <td style="background-color:#101827;padding:20px 24px;">
                              <h1 style="margin:0;font-size:20px;font-weight:700;letter-spacing:0.5px;color:#FFFFFF;">BMSCE FINDIT</h1>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:24px;font-size:15px;line-height:1.6;color:#182230;">
                              <p style="margin:0 0 12px;">Hello %s,</p>
                              <p style="margin:0 0 12px;font-weight:700;color:#16865A;">Good news!</p>
                              <p style="margin:0 0 16px;">Someone has reported finding an item that may match your lost-item report on <strong>BMSCE FINDIT</strong>.</p>
                              <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="background-color:#F8FAFC;border:1px solid #E2E8F0;border-radius:8px;margin:0 0 18px;">
                                <tr>
                                  <td style="padding:14px 16px;font-size:14px;line-height:1.6;">
                                    <div><strong>Your Lost Item:</strong> %s</div>
                                    <div><strong>Category:</strong> %s</div>
                                    <div><strong>Possible Found Location:</strong> %s</div>
                                    <div><strong>Found Report Date:</strong> %s</div>
                                  </td>
                                </tr>
                              </table>
                              <p style="margin:0 0 20px;">Please sign in to your BMSCE FINDIT account to review the possible match and submit an ownership claim if you believe this is your item.</p>
                              <table role="presentation" cellspacing="0" cellpadding="0" style="margin:0 0 20px;">
                                <tr>
                                  <td style="background-color:#2457C5;border-radius:6px;">
                                    <a href="%s" style="display:inline-block;padding:12px 22px;font-size:14px;font-weight:700;color:#FFFFFF;text-decoration:none;">VIEW POSSIBLE MATCH</a>
                                  </td>
                                </tr>
                              </table>
                              <p style="margin:0 0 12px;font-size:13px;color:#64748B;">If the button does not work, copy and open this link:<br><a href="%s" style="color:#2457C5;word-break:break-all;">%s</a></p>
                              <p style="margin:0 0 18px;padding:12px;background-color:#FFFBEB;border:1px solid #FDE68A;border-radius:6px;font-size:13px;color:#92400E;">Please note that this is only a potential match. Ownership verification is required before the item can be returned.</p>
                              <p style="margin:0;">Regards,<br><strong>BMSCE FINDIT Team</strong></p>
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(
                safeName, safeTitle, safeCategory, safeLocation, safeDate, safeUrl, safeUrl, safeUrl
        );
    }

    private void sleepBackoff(int attempt) {
        if (retryBackoffMs <= 0) {
            return;
        }
        try {
            Thread.sleep(retryBackoffMs * attempt);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
