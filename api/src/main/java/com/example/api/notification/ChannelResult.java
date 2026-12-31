package com.example.api.notification;

/** Outcome of one channel send attempt. */
public record ChannelResult(boolean success, String providerMessageId, String error) {

    public static ChannelResult sent(String providerMessageId) {
        return new ChannelResult(true, providerMessageId, null);
    }

    public static ChannelResult failed(String error) {
        return new ChannelResult(false, null, error == null || error.isBlank()
                ? "Channel delivery failed"
                : error);
    }
}
