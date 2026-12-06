package com.campus.lostfound.service;

import com.campus.lostfound.dto.QrVerificationResponse;
import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.exception.ResourceNotFoundException;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.ItemStatus;
import com.campus.lostfound.model.ReportType;
import com.campus.lostfound.repository.ItemRepository;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

@Service
public class QRCodeService {

    private static final int QR_SIZE = 320;
    private final SecureRandom secureRandom = new SecureRandom();

    private final ItemRepository itemRepository;
    private final String baseUrl;
    private final long expirationHours;

    public QRCodeService(
            ItemRepository itemRepository,
            @Value("${app.base-url:http://localhost:8080}") String baseUrl,
            @Value("${app.qr.expiration-hours:72}") long expirationHours) {
        this.itemRepository = itemRepository;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.expirationHours = expirationHours;
    }

    public Item markEligible(String itemId, boolean eligible) {
        Item item = findFoundItem(itemId);
        item.setQrEligible(eligible);
        if (!eligible) {
            item.setQrRevoked(true);
        }
        return itemRepository.save(item);
    }

    public GeneratedQrResult generateQrForFoundItem(String itemId) {
        Item item = findFoundItem(itemId);
        if (item.getStatus() == ItemStatus.REMOVED) {
            throw new BadRequestException("Cannot generate a QR code for a removed report.");
        }
        if (!item.isQrEligible()) {
            item.setQrEligible(true);
        }

        String rawToken = generateSecureToken();
        String tokenHash = hashToken(rawToken);
        Instant expiresAt = Instant.now().plus(expirationHours, ChronoUnit.HOURS);

        item.setQrTokenHash(tokenHash);
        item.setQrTokenExpiresAt(expiresAt);
        item.setQrRevoked(false);
        itemRepository.save(item);

        String verificationUrl = baseUrl + "/verify/" + rawToken;
        byte[] pngBytes = renderQrCodePng(verificationUrl);

        return new GeneratedQrResult(item.getReportCode(), rawToken, verificationUrl, expiresAt, pngBytes);
    }

    public void revokeQrToken(String itemId) {
        Item item = findFoundItem(itemId);
        item.setQrRevoked(true);
        item.setQrEligible(false);
        itemRepository.save(item);
    }

    public QrVerificationResponse validateToken(String rawToken) {
        QrVerificationResponse response = new QrVerificationResponse();
        if (rawToken == null || rawToken.isBlank()) {
            response.setValid(false);
            response.setVerificationStatus("INVALID");
            response.setMessage("Verification token is missing.");
            return response;
        }

        String tokenHash = hashToken(rawToken.trim());
        Item item = itemRepository.findByQrTokenHash(tokenHash).orElse(null);

        if (item == null) {
            response.setValid(false);
            response.setVerificationStatus("INVALID");
            response.setMessage("Invalid QR verification token. No matching found-item record exists.");
            return response;
        }

        if (item.isQrRevoked() || !item.isQrEligible()) {
            response.setValid(false);
            response.setVerificationStatus("REVOKED");
            response.setMessage("This QR verification token has been revoked by administration.");
            response.setReportCode(item.getReportCode());
            return response;
        }

        if (item.getQrTokenExpiresAt() == null || item.getQrTokenExpiresAt().isBefore(Instant.now())) {
            response.setValid(false);
            response.setVerificationStatus("EXPIRED");
            response.setMessage("This QR verification token has expired. Please generate a new QR code.");
            response.setReportCode(item.getReportCode());
            response.setExpiresAt(item.getQrTokenExpiresAt());
            return response;
        }

        response.setValid(true);
        response.setVerificationStatus("VALID");
        response.setMessage("Valid item tag verified. Confirm claimant ownership evidence before releasing the item.");
        response.setItemId(item.getId());
        response.setReportCode(item.getReportCode());
        response.setItemTitle(item.getTitle());
        response.setCategory(item.getCategory() != null ? item.getCategory().getDisplayName() : "Other");
        response.setLocation(item.getLocation());
        response.setReportDate(item.getReportDate());
        response.setCustodyType(item.getCustodyType() != null ? item.getCustodyType().getDisplayName() : "N/A");
        response.setItemStatus(item.getStatus() != null ? item.getStatus().name() : "OPEN");
        response.setExpiresAt(item.getQrTokenExpiresAt());
        return response;
    }

    public String generateSecureToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm not available", ex);
        }
    }

    public byte[] renderQrCodePng(String content) {
        try {
            QRCodeWriter writer = new QRCodeWriter();
            Map<EncodeHintType, Object> hints = Map.of(
                    EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M,
                    EncodeHintType.MARGIN, 2
            );
            BitMatrix bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, QR_SIZE, QR_SIZE, hints);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", out);
            return out.toByteArray();
        } catch (WriterException | IOException ex) {
            throw new IllegalStateException("Failed to generate QR code PNG", ex);
        }
    }

    private Item findFoundItem(String itemId) {
        Item item = itemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Item report not found."));
        if (item.getReportType() != ReportType.FOUND) {
            throw new BadRequestException("QR verification codes can only be generated for FOUND item reports.");
        }
        return item;
    }

    public record GeneratedQrResult(
            String reportCode,
            String rawToken,
            String verificationUrl,
            Instant expiresAt,
            byte[] pngBytes) {
    }
}
