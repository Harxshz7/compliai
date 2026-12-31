package com.example.api.notification;

/** Lifecycle of one channel delivery. */
public enum DeliveryStatus {
    PENDING,
    SENT,
    RETRYING,
    FAILED,
    SKIPPED
}
