package com.example.api.notification;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

/** Looks up the active transport for a channel type. */
@Component
public class NotificationChannelRegistry {

    private final Map<NotificationChannelType, NotificationChannel> channels =
            new EnumMap<>(NotificationChannelType.class);

    public NotificationChannelRegistry(List<NotificationChannel> availableChannels) {
        for (NotificationChannel channel : availableChannels) {
            channels.put(channel.type(), channel);
        }
    }

    public Optional<NotificationChannel> active(NotificationChannelType type) {
        NotificationChannel channel = channels.get(type);
        return channel != null && channel.enabled() ? Optional.of(channel) : Optional.empty();
    }

    public boolean isEnabled(NotificationChannelType type) {
        // The in-app inbox is stored in the database and needs no transport.
        if (type == NotificationChannelType.IN_APP) {
            return true;
        }
        return active(type).isPresent();
    }

    public List<NotificationChannelType> available() {
        List<NotificationChannelType> result = new ArrayList<>();
        for (NotificationChannelType type : NotificationChannelType.values()) {
            if (isEnabled(type)) {
                result.add(type);
            }
        }
        return result;
    }
}
