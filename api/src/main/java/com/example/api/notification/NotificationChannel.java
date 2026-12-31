package com.example.api.notification;

/** A transport that can deliver a notification. */
public interface NotificationChannel {

    NotificationChannelType type();

    /** False when the channel is turned off by a feature flag. */
    boolean enabled();

    ChannelResult send(NotificationMessage message);
}
