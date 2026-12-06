package com.campus.lostfound.service;

public interface EmailDeliveryClient {

        DeliveryResult sendEmail(EmailPayload payload);

        record EmailPayload(
                        String provider,
                        String apiKey,
                        String fromEmail,
                        String fromName,
                        String toEmail,
                        String toName,
                        String subject,
                        String htmlContent,
                        String textContent) {
        }

        record DeliveryResult(
                        boolean success,
                        boolean retryable,
                        String providerMessageId,
                        String errorMessage) {
        }
}
