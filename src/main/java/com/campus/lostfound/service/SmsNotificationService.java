package com.campus.lostfound.service;

import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.exception.ResourceNotFoundException;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.Match;
import com.campus.lostfound.model.SmsNotification;
import com.campus.lostfound.model.SmsStatus;
import com.campus.lostfound.model.User;
import com.campus.lostfound.repository.SmsNotificationRepository;
import com.campus.lostfound.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class SmsNotificationService {

    private static final Logger log = LoggerFactory.getLogger(SmsNotificationService.class);
    private static final Pattern INDIAN_MOBILE_PATTERN = Pattern.compile("^\\+91[6-9]\\d{9}$");

    private final SmsNotificationRepository smsRepository;
    private final UserRepository userRepository;
    private final SmsDeliveryClient deliveryClient;

    private final boolean smsEnabled;
    private final String provider;
    private final String apiKey;
    private final String senderId;
    private final String dltTemplateId;
    private final String twilioAccountSid;
    private final String twilioAuthToken;
    private final String twilioFromNumber;
    private final String baseUrl;
    private final int maxRetries;
    private final long retryBackoffMs;

    public SmsNotificationService(
            SmsNotificationRepository smsRepository,
            UserRepository userRepository,
            SmsDeliveryClient deliveryClient,
            @Value("${app.sms.enabled:true}") boolean smsEnabled,
            @Value("${app.sms.provider:msg91}") String provider,
            @Value("${app.sms.api-key:}") String apiKey,
            @Value("${app.sms.sender-id:BMSFND}") String senderId,
            @Value("${app.sms.dlt-template-id:}") String dltTemplateId,
            @Value("${app.sms.twilio.account-sid:}") String twilioAccountSid,
            @Value("${app.sms.twilio.auth-token:}") String twilioAuthToken,
            @Value("${app.sms.twilio.from-number:}") String twilioFromNumber,
            @Value("${app.base-url:http://localhost:8080}") String baseUrl,
            @Value("${app.sms.max-retries:3}") int maxRetries,
            @Value("${app.sms.retry-backoff-ms:300}") long retryBackoffMs) {
        this.smsRepository = smsRepository;
        this.userRepository = userRepository;
        this.deliveryClient = deliveryClient;
        this.smsEnabled = smsEnabled;
        this.provider = provider != null ? provider.trim().toLowerCase(Locale.ROOT) : "msg91";
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.senderId = senderId != null ? senderId.trim() : "BMSFND";
        this.dltTemplateId = dltTemplateId != null ? dltTemplateId.trim() : "";
        this.twilioAccountSid = twilioAccountSid != null ? twilioAccountSid.trim() : "";
        this.twilioAuthToken = twilioAuthToken != null ? twilioAuthToken.trim() : "";
        this.twilioFromNumber = twilioFromNumber != null ? twilioFromNumber.trim() : "";
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.maxRetries = Math.max(1, maxRetries);
        this.retryBackoffMs = Math.max(0L, retryBackoffMs);
    }

    public boolean isConfigured() {
        if (!smsEnabled) {
            return false;
        }
        if ("twilio".equals(provider)) {
            return !twilioAccountSid.isBlank() && !twilioAuthToken.isBlank() && !twilioFromNumber.isBlank();
        }
        return !apiKey.isBlank() && !dltTemplateId.isBlank();
    }

    public String getConfigurationStatusMessage() {
        if (!smsEnabled) {
            return "SMS notifications are disabled (SMS_ENABLED=false).";
        }
        if (!isConfigured()) {
            return "SMS delivery is not configured. Set SMS_API_KEY + SMS_DLT_TEMPLATE_ID (MSG91) "
                    + "or TWILIO_ACCOUNT_SID + TWILIO_AUTH_TOKEN + TWILIO_FROM_NUMBER (Twilio) in environment variables.";
        }
        return "Configured (" + provider.toUpperCase(Locale.ROOT) + " transactional SMS).";
    }

    public String normalizeIndianMobile(String rawPhone) {
        if (rawPhone == null || rawPhone.isBlank()) {
            throw new BadRequestException("Mobile number is required.");
        }
        String digits = rawPhone.replaceAll("[\\s\\-()]+", "");
        if (digits.startsWith("0") && digits.length() == 11) {
            digits = "+91" + digits.substring(1);
        } else if (digits.length() == 10) {
            digits = "+91" + digits;
        } else if (digits.startsWith("91") && digits.length() == 12) {
            digits = "+" + digits;
        }
        if (!INDIAN_MOBILE_PATTERN.matcher(digits).matches()) {
            throw new BadRequestException("Please enter a valid 10-digit Indian mobile number (e.g., +919876543210).");
        }
        return digits;
    }

    public SmsNotification sendHighConfidenceMatchSms(Match match, Item lostItem, Item foundItem) {
        if (match == null || match.getId() == null || lostItem == null || foundItem == null) {
            return null;
        }
        SmsNotification existing = smsRepository.findByMatchId(match.getId()).orElse(null);
        if (existing != null) {
            return existing;
        }

        User recipient = userRepository.findById(lostItem.getReportedBy()).orElse(null);
        if (recipient == null
                || !recipient.isSmsNotificationsEnabled()
                || !recipient.isMobileVerified()
                || !recipient.isSmsConsentGiven()
                || recipient.getPhone() == null
                || recipient.getPhone().isBlank()) {
            return null;
        }

        String portalLink = baseUrl + "/login?next=/items/" + foundItem.getId();
        String messageBody = buildMatchSmsContent(lostItem.getTitle(), portalLink);

        SmsNotification record = new SmsNotification();
        record.setMatchId(match.getId());
        record.setLostItemId(lostItem.getId());
        record.setFoundItemId(foundItem.getId());
        record.setLostItemTitle(lostItem.getTitle());
        record.setRecipientUserId(recipient.getId());
        record.setRecipientMobile(recipient.getPhone());
        record.setMessageBody(messageBody);
        record.setStatus(SmsStatus.PENDING);
        record.setProvider(provider.toUpperCase(Locale.ROOT));

        try {
            record = smsRepository.save(record);
        } catch (DuplicateKeyException ex) {
            return smsRepository.findByMatchId(match.getId()).orElse(null);
        }

        return attemptDelivery(record);
    }

    public boolean sendTransactionalOtpSms(String mobileNumber, String otpCode) {
        if (!isConfigured()) {
            log.warn("Cannot send mobile OTP SMS: {}", getConfigurationStatusMessage());
            return false;
        }
        String text = "BMSCE FINDIT: Your mobile verification OTP is " + otpCode + ". Valid for 10 minutes. Do not share it.";
        SmsDeliveryClient.SmsDeliveryResult result = deliveryClient.sendSms(new SmsDeliveryClient.SmsPayload(
                provider, apiKey, senderId, dltTemplateId,
                twilioAccountSid, twilioAuthToken, twilioFromNumber,
                mobileNumber, text
        ));
        if (!result.success()) {
            log.warn("Mobile OTP SMS delivery failed for {}: {}", mobileNumber, result.errorMessage());
        }
        return result.success();
    }

    public SmsNotification retrySmsNotification(String smsId) {
        SmsNotification record = smsRepository.findById(smsId)
                .orElseThrow(() -> new ResourceNotFoundException("SMS notification record not found."));
        if (record.getStatus() == SmsStatus.SENT) {
            throw new BadRequestException("This SMS notification has already been sent.");
        }
        record.setStatus(SmsStatus.PENDING);
        record.setErrorMessage(null);
        record = smsRepository.save(record);
        return attemptDelivery(record);
    }

    public List<SmsNotification> getAllSmsLogs() {
        return smsRepository.findAllByOrderByCreatedAtDesc();
    }

    public long countByStatus(SmsStatus status) {
        return smsRepository.countByStatus(status);
    }

    public String buildMatchSmsContent(String itemTitle, String portalLink) {
        return "BMSCE FINDIT: A possible match has been found for your lost " + itemTitle
                + ". Sign in to your account to review the details and submit a claim. " + portalLink;
    }

    private SmsNotification attemptDelivery(SmsNotification record) {
        if (!isConfigured()) {
            String msg = getConfigurationStatusMessage();
            log.warn("SMS deferred/failed for match {}: {}", record.getMatchId(), msg);
            record.setStatus(SmsStatus.FAILED);
            record.setErrorMessage(msg);
            record.setLastAttemptAt(Instant.now());
            return smsRepository.save(record);
        }

        SmsDeliveryClient.SmsPayload payload = new SmsDeliveryClient.SmsPayload(
                provider, apiKey, senderId, dltTemplateId,
                twilioAccountSid, twilioAuthToken, twilioFromNumber,
                record.getRecipientMobile(), record.getMessageBody()
        );

        SmsDeliveryClient.SmsDeliveryResult lastResult = null;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            record.setAttemptCount(record.getAttemptCount() + 1);
            record.setLastAttemptAt(Instant.now());
            SmsDeliveryClient.SmsDeliveryResult result = deliveryClient.sendSms(payload);
            lastResult = result;

            if (result.success()) {
                record.setStatus(SmsStatus.SENT);
                record.setProviderMessageId(result.providerMessageId());
                record.setErrorMessage(null);
                record.setSentAt(Instant.now());
                return smsRepository.save(record);
            }

            log.warn("SMS attempt {}/{} failed for match {}: {}", attempt, maxRetries, record.getMatchId(), result.errorMessage());
            if (!result.retryable() || attempt == maxRetries) {
                break;
            }
            sleepBackoff(attempt);
        }

        record.setStatus(SmsStatus.FAILED);
        record.setErrorMessage(lastResult != null ? lastResult.errorMessage() : "SMS delivery failed.");
        return smsRepository.save(record);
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
