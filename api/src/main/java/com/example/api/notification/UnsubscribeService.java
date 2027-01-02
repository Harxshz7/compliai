package com.example.api.notification;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates and resolves email unsubscribe tokens. Clicking the link turns off
 * EMAIL for the event type in the link (or for all event types when the link
 * has no event type).
 */
@Service
public class UnsubscribeService {

    private final UnsubscribeTokenRepository tokenRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final String publicBaseUrl;
    private final SecureRandom random = new SecureRandom();

    public UnsubscribeService(UnsubscribeTokenRepository tokenRepository,
            NotificationPreferenceRepository preferenceRepository,
            @Value("${app.notifications.public-base-url:http://localhost:8080}") String publicBaseUrl) {
        this.tokenRepository = tokenRepository;
        this.preferenceRepository = preferenceRepository;
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
    }

    @Transactional
    public String unsubscribeUrl(UUID tenantId, UUID userId, NotificationEventType eventType) {
        UnsubscribeToken token = tokenRepository.findByUserIdAndTenantId(userId, tenantId)
                .orElseGet(() -> createToken(tenantId, userId));
        return publicBaseUrl + "/notifications/unsubscribe?token=" + token.getToken()
                + "&eventType=" + eventType.name();
    }

    private UnsubscribeToken createToken(UUID tenantId, UUID userId) {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        tokenRepository.insertIfAbsent(HexFormat.of().formatHex(bytes), tenantId, userId);
        return tokenRepository.findByUserIdAndTenantId(userId, tenantId)
                .orElseThrow(() -> new IllegalStateException("Could not create unsubscribe token"));
    }

    /**
     * Applies an unsubscribe link. Returns the affected user id, or empty when
     * the token is unknown.
     */
    @Transactional
    public Optional<UUID> unsubscribe(String token, String eventTypeRaw) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        Optional<UnsubscribeToken> found = tokenRepository.findById(token.trim());
        if (found.isEmpty()) {
            return Optional.empty();
        }
        UnsubscribeToken entry = found.get();
        NotificationEventType eventType = null;
        if (eventTypeRaw != null && !eventTypeRaw.isBlank()) {
            try {
                eventType = NotificationEventType.parse(eventTypeRaw);
            } catch (IllegalArgumentException ex) {
                return Optional.empty();
            }
        }
        if (eventType != null) {
            setEmailPreference(entry, eventType);
        } else {
            for (NotificationEventType type : NotificationEventType.values()) {
                setEmailPreference(entry, type);
            }
        }
        return Optional.of(entry.getUserId());
    }

    private void setEmailPreference(UnsubscribeToken entry, NotificationEventType eventType) {
        NotificationPreference preference = preferenceRepository
                .findByTenantIdAndUserIdAndEventTypeAndChannel(
                        entry.getTenantId(), entry.getUserId(),
                        eventType.name(), NotificationChannelType.EMAIL.name())
                .orElseGet(() -> {
                    NotificationPreference created = new NotificationPreference();
                    created.setTenantId(entry.getTenantId());
                    created.setUserId(entry.getUserId());
                    created.setEventType(eventType.name());
                    created.setChannel(NotificationChannelType.EMAIL.name());
                    return created;
                });
        preference.setEnabled(false);
        preferenceRepository.save(preference);
    }

}
