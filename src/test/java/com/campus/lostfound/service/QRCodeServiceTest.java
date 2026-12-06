package com.campus.lostfound.service;

import com.campus.lostfound.dto.QrVerificationResponse;
import com.campus.lostfound.model.CustodyType;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.ItemCategory;
import com.campus.lostfound.model.ItemStatus;
import com.campus.lostfound.model.ReportType;
import com.campus.lostfound.repository.ItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QRCodeServiceTest {

    @Mock
    private ItemRepository itemRepository;

    private QRCodeService qrCodeService;

    @BeforeEach
    void setUp() {
        qrCodeService = new QRCodeService(itemRepository, "http://localhost:8080", 72);
    }

    private Item buildFoundItem() {
        Item item = new Item();
        item.setId("item-1");
        item.setReportCode("FND-ABC123");
        item.setTitle("Blue Backpack");
        item.setCategory(ItemCategory.BAGS);
        item.setReportType(ReportType.FOUND);
        item.setLocation("Main Library");
        item.setReportDate(LocalDate.now());
        item.setCustodyType(CustodyType.CAMPUS_SECURITY);
        item.setStatus(ItemStatus.OPEN);
        return item;
    }

    @Test
    void generateQrStoresOnlyTokenHashAndProducesValidPng() {
        Item foundItem = buildFoundItem();
        when(itemRepository.findById("item-1")).thenReturn(Optional.of(foundItem));
        when(itemRepository.save(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));

        QRCodeService.GeneratedQrResult result = qrCodeService.generateQrForFoundItem("item-1");

        assertThat(result.rawToken()).isNotBlank();
        assertThat(result.verificationUrl()).isEqualTo("http://localhost:8080/verify/" + result.rawToken());
        assertThat(result.pngBytes()).startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');

        ArgumentCaptor<Item> captor = ArgumentCaptor.forClass(Item.class);
        verify(itemRepository).save(captor.capture());
        Item saved = captor.getValue();

        assertThat(saved.isQrEligible()).isTrue();
        assertThat(saved.isQrRevoked()).isFalse();
        assertThat(saved.getQrTokenHash()).isEqualTo(qrCodeService.hashToken(result.rawToken()));
        assertThat(saved.getQrTokenHash()).isNotEqualTo(result.rawToken());
    }

    @Test
    void validateValidTokenReturnsLimitedItemDetails() {
        Item foundItem = buildFoundItem();
        String rawToken = qrCodeService.generateSecureToken();
        foundItem.setQrEligible(true);
        foundItem.setQrRevoked(false);
        foundItem.setQrTokenHash(qrCodeService.hashToken(rawToken));
        foundItem.setQrTokenExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS));

        when(itemRepository.findByQrTokenHash(qrCodeService.hashToken(rawToken)))
                .thenReturn(Optional.of(foundItem));

        QrVerificationResponse response = qrCodeService.validateToken(rawToken);

        assertThat(response.isValid()).isTrue();
        assertThat(response.getVerificationStatus()).isEqualTo("VALID");
        assertThat(response.getReportCode()).isEqualTo("FND-ABC123");
        assertThat(response.getItemTitle()).isEqualTo("Blue Backpack");
    }

    @Test
    void validateInvalidTokenIsRejected() {
        when(itemRepository.findByQrTokenHash(any())).thenReturn(Optional.empty());

        QrVerificationResponse response = qrCodeService.validateToken("fake-tampered-token");

        assertThat(response.isValid()).isFalse();
        assertThat(response.getVerificationStatus()).isEqualTo("INVALID");
    }

    @Test
    void validateExpiredTokenIsRejected() {
        Item foundItem = buildFoundItem();
        String rawToken = qrCodeService.generateSecureToken();
        foundItem.setQrEligible(true);
        foundItem.setQrRevoked(false);
        foundItem.setQrTokenHash(qrCodeService.hashToken(rawToken));
        foundItem.setQrTokenExpiresAt(Instant.now().minus(1, ChronoUnit.HOURS));

        when(itemRepository.findByQrTokenHash(qrCodeService.hashToken(rawToken)))
                .thenReturn(Optional.of(foundItem));

        QrVerificationResponse response = qrCodeService.validateToken(rawToken);

        assertThat(response.isValid()).isFalse();
        assertThat(response.getVerificationStatus()).isEqualTo("EXPIRED");
    }

    @Test
    void validateRevokedTokenIsRejected() {
        Item foundItem = buildFoundItem();
        String rawToken = qrCodeService.generateSecureToken();
        foundItem.setQrEligible(false);
        foundItem.setQrRevoked(true);
        foundItem.setQrTokenHash(qrCodeService.hashToken(rawToken));
        foundItem.setQrTokenExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS));

        when(itemRepository.findByQrTokenHash(qrCodeService.hashToken(rawToken)))
                .thenReturn(Optional.of(foundItem));

        QrVerificationResponse response = qrCodeService.validateToken(rawToken);

        assertThat(response.isValid()).isFalse();
        assertThat(response.getVerificationStatus()).isEqualTo("REVOKED");
    }
}
