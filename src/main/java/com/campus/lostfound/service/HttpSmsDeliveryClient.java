package com.campus.lostfound.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class HttpSmsDeliveryClient implements SmsDeliveryClient {

    private static final URI MSG91_ENDPOINT = URI.create("https://control.msg91.com/api/v5/flow/");

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public HttpSmsDeliveryClient(ObjectMapper objectMapper) {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.objectMapper = objectMapper;
    }

    @Override
    public SmsDeliveryResult sendSms(SmsPayload payload) {
        String provider = payload.provider() == null ? "msg91" : payload.provider().trim().toLowerCase(Locale.ROOT);
        try {
            HttpRequest request = "twilio".equals(provider)
                    ? buildTwilioRequest(payload)
                    : buildMsg91Request(payload);

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return new SmsDeliveryResult(true, false, extractMessageId(response.body()), null);
            }
            boolean retryable = status == 429 || status >= 500;
            return new SmsDeliveryResult(false, retryable, null,
                    "SMS Provider HTTP " + status + ": " + truncate(response.body(), 200));
        } catch (IOException ex) {
            return new SmsDeliveryResult(false, true, null, "Network I/O error: " + ex.getMessage());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new SmsDeliveryResult(false, true, null, "SMS delivery interrupted.");
        }
    }

    private HttpRequest buildMsg91Request(SmsPayload payload) throws IOException {
        String digits = payload.toMobile().replaceAll("[^0-9]", "");
        Map<String, Object> body = Map.of(
                "template_id", payload.dltTemplateId() != null ? payload.dltTemplateId() : "",
                "sender", payload.senderId() != null ? payload.senderId() : "BMSFND",
                "short_url", "0",
                "recipients", List.of(Map.of(
                        "mobiles", digits,
                        "message", payload.messageBody()
                ))
        );
        String json = objectMapper.writeValueAsString(body);
        return HttpRequest.newBuilder(MSG91_ENDPOINT)
                .timeout(Duration.ofSeconds(15))
                .header("accept", "application/json")
                .header("content-type", "application/json")
                .header("authkey", payload.apiKey())
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
    }

    private HttpRequest buildTwilioRequest(SmsPayload payload) {
        URI endpoint = URI.create("https://api.twilio.com/2010-04-01/Accounts/"
                + payload.twilioAccountSid() + "/Messages.json");
        String credentials = Base64.getEncoder().encodeToString(
                (payload.twilioAccountSid() + ":" + payload.twilioAuthToken()).getBytes(StandardCharsets.UTF_8));
        String formBody = "To=" + urlEnc(payload.toMobile())
                + "&From=" + urlEnc(payload.twilioFromNumber())
                + "&Body=" + urlEnc(payload.messageBody());
        return HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Basic " + credentials)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formBody))
                .build();
    }

    private String urlEnc(String s) {
        return URLEncoder.encode(s != null ? s : "", StandardCharsets.UTF_8);
    }

    private String extractMessageId(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(responseBody);
            if (node.hasNonNull("request_id")) {
                return node.get("request_id").asText();
            }
            if (node.hasNonNull("sid")) {
                return node.get("sid").asText();
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        String sanitized = s.replaceAll("[\\r\\n]+", " ").trim();
        return sanitized.length() <= max ? sanitized : sanitized.substring(0, max) + "...";
    }
}
