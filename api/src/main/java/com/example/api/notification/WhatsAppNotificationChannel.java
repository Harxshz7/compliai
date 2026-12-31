package com.example.api.notification;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Meta WhatsApp Cloud API adapter. The bean only exists when
 * {@code app.notifications.whatsapp.enabled=true}; otherwise the dispatcher
 * marks WhatsApp deliveries as SKIPPED.
 */
@Component
@ConditionalOnProperty(prefix = "app.notifications.whatsapp", name = "enabled", havingValue = "true")
public class WhatsAppNotificationChannel implements NotificationChannel {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppNotificationChannel.class);

    private final RestClient restClient;
    private final String accessToken;
    private final String phoneNumberId;
    private final String apiVersion;
    private final String baseUrl;

    public WhatsAppNotificationChannel(RestClient.Builder restClientBuilder,
            @Value("${app.notifications.whatsapp.access-token:}") String accessToken,
            @Value("${app.notifications.whatsapp.phone-number-id:}") String phoneNumberId,
            @Value("${app.notifications.whatsapp.api-version:v20.0}") String apiVersion,
            @Value("${app.notifications.whatsapp.base-url:https://graph.facebook.com}") String baseUrl) {
        this.restClient = restClientBuilder.build();
        this.accessToken = accessToken;
        this.phoneNumberId = phoneNumberId;
        this.apiVersion = apiVersion;
        this.baseUrl = baseUrl;
    }

    @Override
    public NotificationChannelType type() {
        return NotificationChannelType.WHATSAPP;
    }

    @Override
    public boolean enabled() {
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public ChannelResult send(NotificationMessage message) {
        if (accessToken == null || accessToken.isBlank()
                || phoneNumberId == null || phoneNumberId.isBlank()) {
            return ChannelResult.failed("WhatsApp channel is not configured");
        }
        String to = normalizePhone(message.recipientPhone());
        if (to == null) {
            return ChannelResult.failed("Recipient has no phone number");
        }

        String text = message.subject() + "\n\n" + message.body();
        if (message.linkUrl() != null) {
            text = text + "\n\n" + message.linkUrl();
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("messaging_product", "whatsapp");
        payload.put("recipient_type", "individual");
        payload.put("to", to);
        payload.put("type", "text");
        payload.put("text", Map.of("preview_url", true, "body", text));

        try {
            String url = baseUrl.replaceAll("/+$", "") + "/" + apiVersion
                    + "/" + phoneNumberId + "/messages";
            Map<String, Object> response = restClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", "Bearer " + accessToken)
                    .body(payload)
                    .retrieve()
                    .body(Map.class);
            String providerId = null;
            if (response != null && response.get("messages") instanceof List<?> messages
                    && !messages.isEmpty() && messages.get(0) instanceof Map<?, ?> first) {
                Object id = first.get("id");
                providerId = id == null ? null : id.toString();
            }
            return ChannelResult.sent(providerId);
        } catch (Exception ex) {
            log.warn("WhatsApp delivery to {} failed: {}", to, ex.getMessage());
            return ChannelResult.failed(ex.getMessage());
        }
    }

    private static String normalizePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String digits = phone.replaceAll("[^0-9]", "");
        return digits.isEmpty() ? null : digits;
    }
}
