package com.campus.lostfound.service;

import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.model.OtpPurpose;
import com.campus.lostfound.model.OtpVerification;
import com.campus.lostfound.repository.OtpVerificationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;

@Service
public class OtpService {

    private static final int MAX_ATTEMPTS = 5;
    private final SecureRandom secureRandom = new SecureRandom();

    private final OtpVerificationRepository otpRepository;
    private final AuditLogService auditLogService;
    private final long expirationMinutes;
    private final int maxResends;

    public OtpService(
            OtpVerificationRepository otpRepository,
            AuditLogService auditLogService,
            @Value("${app.otp.expiration-minutes:10}") long expirationMinutes,
            @Value("${app.otp.max-resends:3}") int maxResends) {
        this.otpRepository = otpRepository;
        this.auditLogService = auditLogService;
        this.expirationMinutes = Math.max(1, expirationMinutes);
        this.maxResends = Math.max(1, maxResends);
    }

    public String issueOtp(String userId, String target, OtpPurpose purpose) {
        OtpVerification latest = otpRepository.findTopByUserIdAndPurposeOrderByCreatedAtDesc(userId, purpose)
                .orElse(null);

        int nextResendCount = 0;
        if (latest != null && !latest.isVerified()
                && latest.getCreatedAt() != null
                && latest.getCreatedAt().isAfter(Instant.now().minus(1, ChronoUnit.HOURS))) {
            if (latest.getResendCount() >= maxResends) {
                throw new BadRequestException("OTP resend limit reached (" + maxResends + " per hour). Please wait before requesting another code.");
            }
            nextResendCount = latest.getResendCount() + 1;
        }

        String rawOtp = generateNumericOtp();
        OtpVerification otp = new OtpVerification();
        otp.setUserId(userId);
        otp.setTarget(target.trim().toLowerCase());
        otp.setPurpose(purpose);
        otp.setOtpHash(hashCode(rawOtp));
        otp.setExpiresAt(Instant.now().plus(expirationMinutes, ChronoUnit.MINUTES));
        otp.setResendCount(nextResendCount);
        otp.setLastSentAt(Instant.now());
        otp.setVerified(false);
        otpRepository.save(otp);
        return rawOtp;
    }

    public void verifyOtp(String userId, String target, OtpPurpose purpose, String submittedCode) {
        if (submittedCode == null || submittedCode.isBlank()) {
            throw new BadRequestException("OTP code is required.");
        }

        OtpVerification latest = otpRepository.findTopByUserIdAndPurposeOrderByCreatedAtDesc(userId, purpose)
                .orElseThrow(() -> new BadRequestException("No active OTP found. Please request a new verification code."));

        if (latest.isVerified()) {
            throw new BadRequestException("This OTP has already been used.");
        }
        if (latest.getExpiresAt().isBefore(Instant.now())) {
            auditLogService.record("OTP_EXPIRED", userId, target, latest.getId(),
                    "Expired " + purpose + " OTP attempt", true);
            throw new BadRequestException("Verification OTP has expired. Please request a new code.");
        }
        if (latest.getFailedAttempts() >= MAX_ATTEMPTS) {
            auditLogService.record("OTP_LOCKED", userId, target, latest.getId(),
                    "Exceeded max OTP attempts for " + purpose, true);
            throw new BadRequestException("Too many invalid OTP attempts. Please request a new OTP.");
        }
        if (!latest.getTarget().equalsIgnoreCase(target.trim())) {
            throw new BadRequestException("OTP target mismatch.");
        }

        String candidateHash = hashCode(submittedCode.trim());
        if (!MessageDigest.isEqual(
                candidateHash.getBytes(StandardCharsets.UTF_8),
                latest.getOtpHash().getBytes(StandardCharsets.UTF_8))) {
            latest.setFailedAttempts(latest.getFailedAttempts() + 1);
            otpRepository.save(latest);
            auditLogService.record("OTP_INVALID", userId, target, latest.getId(),
                    "Invalid " + purpose + " OTP entered (attempt " + latest.getFailedAttempts() + ")", true);
            throw new BadRequestException("Invalid OTP code. Please check and try again.");
        }

        latest.setVerified(true);
        otpRepository.save(latest);
    }

    public String generateNumericOtp() {
        int code = 100000 + secureRandom.nextInt(900000);
        return String.valueOf(code);
    }

    public String hashCode(String rawOtp) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(rawOtp.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
