package com.campus.lostfound.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class HttpEmailDeliveryClient implements EmailDeliveryClient {

    private static final URI BREVO_ENDPOINT = URI.create("https://api.brevo.com/v3/smtp/email");
    private static final URI RESEND_ENDPOINT = URI.create("https://api.resend.com/emails");

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public HttpEmailDeliveryClient(ObjectMapper objectMapper) {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.objectMapper = objectMapper;
    }

    @Override
    public DeliveryResult sendEmail(EmailPayload payload) {
        String normalizedProvider = payload.provider() == null
                ? "brevo"
                : payload.provider().trim().toLowerCase(Locale.ROOT);

        try {
            HttpRequest request = "resend".equals(normalizedProvider)
                    ? buildResendRequest(payload)
                    : buildBrevoRequest(payload);

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();

            if (status >= 200 && status < 300) {
                return new DeliveryResult(true, false, extractMessageId(response.body()), null);
            }

            boolean retryable = status == 429 || status >= 500;
            String safeErr = "Provider HTTP " + status + ": " + truncate(response.body(), 200);
            return new DeliveryResult(false, retryable, null, safeErr);
        } catch (IOException ex) {
            return new DeliveryResult(false, true, null, "Network I/O error: " + ex.getMessage());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new DeliveryResult(false, true, null, "Email delivery interrupted.");
        }
    }

    private HttpRequest buildBrevoRequest(EmailPayload payload) throws IOException {
        Map<String, Object> body = Map.of(
                "sender", Map.of("name", payload.fromName(), "email", payload.fromEmail()),
                "to", List.of(Map.of("email", payload.toEmail(), "name", payload.toName())),
                "subject", payload.subject(),
                "htmlContent", payload.htmlContent(),
                "textContent", payload.textContent()
        );
        String json = objectMapper.writeValueAsString(body);
        return HttpRequest.newBuilder(BREVO_ENDPOINT)
                .timeout(Duration.ofSeconds(15))
                .header("accept", "application/json")
                .header("content-type", "application/json")
                .header("api-key", payload.apiKey())
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
    }

    private HttpRequest buildResendRequest(EmailPayload payload) throws IOException {
        String fromHeader = payload.fromName() + " <" + payload.fromEmail() + ">";
        Map<String, Object> body = Map.of(
                "from", fromHeader,
                "to", List.of(payload.toEmail()),
                "subject", payload.subject(),
                "html", payload.htmlContent(),
                "text", payload.textContent()
        );
        String json = objectMapper.writeValueAsString(body);
        return HttpRequest.newBuilder(RESEND_ENDPOINT)
                .timeout(Duration.ofSeconds(15))
                .header("accept", "application/json")
                .header("content-type", "application/json")
                .header("Authorization", "Bearer " + payload.apiKey())
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
    }

    private String extractMessageId(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(responseBody);
            if (node.hasNonNull("messageId")) {
                return node.get("messageId").asText();
            }
            if (node.hasNonNull("id")) {
                return node.get("id").asText();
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
