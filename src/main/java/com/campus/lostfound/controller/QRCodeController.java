package com.campus.lostfound.controller;

import com.campus.lostfound.dto.QrVerificationResponse;
import com.campus.lostfound.service.QRCodeService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class QRCodeController {

    private final QRCodeService qrCodeService;

    public QRCodeController(QRCodeService qrCodeService) {
        this.qrCodeService = qrCodeService;
    }

    @GetMapping("/verify/{token}")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAMPUS_SECURITY')")
    public String verifyQrToken(@PathVariable String token, Model model) {
        QrVerificationResponse verification = qrCodeService.validateToken(token);
        model.addAttribute("verification", verification);
        return "qr/verify";
    }

    @GetMapping("/api/items/{id}/qr")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAMPUS_SECURITY')")
    public ResponseEntity<byte[]> generateAndDownloadQr(
            @PathVariable String id,
            @RequestParam(value = "download", defaultValue = "true") boolean download) {
        QRCodeService.GeneratedQrResult qrResult = qrCodeService.generateQrForFoundItem(id);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_PNG);
        if (download) {
            headers.setContentDisposition(
                    ContentDisposition.attachment()
                            .filename("qr-" + qrResult.reportCode() + ".png")
                            .build());
        } else {
            headers.setContentDisposition(ContentDisposition.inline().build());
        }
        headers.setCacheControl("no-store, no-cache, must-revalidate");
        return ResponseEntity.ok().headers(headers).body(qrResult.pngBytes());
    }
}
