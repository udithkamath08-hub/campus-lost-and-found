package com.campus.lostfound.service;

public interface SmsDeliveryClient {

    SmsDeliveryResult sendSms(SmsPayload payload);

    record SmsPayload(
            String provider,
            String apiKey,
            String senderId,
            String dltTemplateId,
            String twilioAccountSid,
            String twilioAuthToken,
            String twilioFromNumber,
            String toMobile,
            String messageBody) {
    }

    record SmsDeliveryResult(
            boolean success,
            boolean retryable,
            String providerMessageId,
            String errorMessage) {
    }
}
