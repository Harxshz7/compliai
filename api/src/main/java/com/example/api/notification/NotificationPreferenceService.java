package com.example.api.notification;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.api.security.AuthenticatedUser;
import com.example.api.user.AppUser;
import com.example.api.user.AppUserRepository;

/** Reads and updates per-user notification preferences. */
@Service
public class NotificationPreferenceService {

    private final NotificationPreferenceRepository preferenceRepository;
    private final AppUserRepository appUserRepository;
    private final NotificationChannelRegistry channelRegistry;

    public NotificationPreferenceService(NotificationPreferenceRepository preferenceRepository,
            AppUserRepository appUserRepository,
            NotificationChannelRegistry channelRegistry) {
        this.preferenceRepository = preferenceRepository;
        this.appUserRepository = appUserRepository;
        this.channelRegistry = channelRegistry;
    }

    /** Default state when the user has no stored row for the pair. */
    public static boolean defaultEnabled(NotificationChannelType channel) {
        return channel != NotificationChannelType.WHATSAPP;
    }

    @Transactional(readOnly = true)
    public boolean isEnabled(UUID tenantId, UUID userId, NotificationEventType eventType,
            NotificationChannelType channel) {
        return preferenceRepository
                .findByTenantIdAndUserIdAndEventTypeAndChannel(
                        tenantId, userId, eventType.name(), channel.name())
                .map(NotificationPreference::getEnabled)
                .orElseGet(() -> defaultEnabled(channel));
    }

    @Transactional(readOnly = true)
    public NotificationPreferencesResponse getPreferences(AuthenticatedUser actor) {
        AppUser user = appUserRepository.findByIdAndTenantId(actor.userId(), actor.tenantId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        return buildResponse(user);
    }

    @Transactional
    public NotificationPreferencesResponse updatePreferences(AuthenticatedUser actor,
            NotificationPreferencesRequest request) {
        AppUser user = appUserRepository.findByIdAndTenantId(actor.userId(), actor.tenantId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        if (request != null && request.phone() != null) {
            String phone = request.phone().trim();
            if (phone.isEmpty()) {
                user.setPhone(null);
            } else {
                String digits = phone.replaceAll("[^0-9]", "");
                if (digits.length() < 7 || digits.length() > 15 || !phone.matches("[+0-9 ()-]+")) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid phone number");
                }
                user.setPhone(phone);
            }
            appUserRepository.save(user);
        }

        if (request != null && request.preferences() != null) {
            for (NotificationPreferenceItem item : request.preferences()) {
                if (item == null) {
                    continue;
                }
                NotificationEventType eventType;
                NotificationChannelType channel;
                try {
                    eventType = NotificationEventType.parse(item.eventType());
                    channel = NotificationChannelType.parse(item.channel());
                } catch (IllegalArgumentException ex) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
                }
                NotificationPreference preference = preferenceRepository
                        .findByTenantIdAndUserIdAndEventTypeAndChannel(
                                actor.tenantId(), actor.userId(), eventType.name(), channel.name())
                        .orElseGet(() -> {
                            NotificationPreference created = new NotificationPreference();
                            created.setTenantId(actor.tenantId());
                            created.setUserId(actor.userId());
                            created.setEventType(eventType.name());
                            created.setChannel(channel.name());
                            return created;
                        });
                preference.setEnabled(Boolean.valueOf(item.enabled()));
                preferenceRepository.save(preference);
            }
        }
        return buildResponse(user);
    }

    private NotificationPreferencesResponse buildResponse(AppUser user) {
        List<NotificationPreferenceItem> items = new ArrayList<>();
        for (NotificationEventType eventType : NotificationEventType.values()) {
            for (NotificationChannelType channel : NotificationChannelType.values()) {
                boolean enabled = preferenceRepository
                        .findByTenantIdAndUserIdAndEventTypeAndChannel(
                                user.getTenantId(), user.getId(), eventType.name(), channel.name())
                        .map(NotificationPreference::getEnabled)
                        .orElseGet(() -> defaultEnabled(channel));
                items.add(new NotificationPreferenceItem(eventType.name(), channel.name(), enabled));
            }
        }
        return new NotificationPreferencesResponse(
                user.getPhone(),
                items,
                channelRegistry.available().stream().map(Enum::name).toList());
    }

    public record NotificationPreferenceItem(String eventType, String channel, boolean enabled) {
    }

    public record NotificationPreferencesResponse(
            String phone,
            List<NotificationPreferenceItem> preferences,
            List<String> availableChannels) {
    }

    public record NotificationPreferencesRequest(
            String phone,
            List<NotificationPreferenceItem> preferences) {
    }
}
